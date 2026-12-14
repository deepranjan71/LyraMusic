package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class TasteProfileSnapshot(
    val tracks: List<TasteTrack>,
    val searches: List<TasteSearch>,
    val dislikedTrackIds: Set<String>,
    val hiddenArtists: Set<String>,
)

data class TasteTrack(
    val track: Track,
    val listenedMs: Long = 0L,
    val searchSelections: Int = 0,
    val searchQueries: List<String> = emptyList(),
    val skippedCount: Int = 0,
    val completedCount: Int = 0,
    val lastPlayedAt: Long = 0L,
)

data class TasteSearch(
    val query: String,
    val count: Int = 0,
    val lastSearchedAt: Long = 0L,
)

private data class TasteProfileData(
    val tracks: MutableMap<String, TasteTrack> = mutableMapOf(),
    val searches: MutableMap<String, TasteSearch> = mutableMapOf(),
    var dislikedTrackIds: MutableSet<String>? = mutableSetOf(),
    var hiddenArtists: MutableSet<String>? = mutableSetOf(),
)

object TasteProfileManager {
    private const val TAG = "TasteProfileManager"
    private const val PREFS_NAME = "lyra_taste_profile"
    private const val KEY_PROFILE = "profile"
    private const val MAX_TRACKS = 300
    private const val MAX_SEARCHES = 30
    private const val SAVE_INTERVAL_MS = 15_000L
    private const val LISTENING_REVISION_MS = 30_000L

    private val lock = Any()
    private val gson = Gson()
    private var preferences: SharedPreferences? = null
    private var profile = TasteProfileData()
    private var lastSaveAt = 0L
    private val listenedSinceRevision = mutableMapOf<String, Long>()

    var revision by mutableIntStateOf(0)
        private set

    fun init(context: Context) = synchronized(lock) {
        if (preferences != null) return@synchronized
        preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = preferences?.getString(KEY_PROFILE, null)
        if (!json.isNullOrBlank()) {
            try {
                val type = object : TypeToken<TasteProfileData>() {}.type
                profile = gson.fromJson<TasteProfileData>(json, type) ?: TasteProfileData()
                profile.dislikedTrackIds = profile.dislikedTrackIds ?: mutableSetOf()
                profile.hiddenArtists = profile.hiddenArtists ?: mutableSetOf()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load local taste profile", e)
                profile = TasteProfileData()
            }
        }
    }

    fun recordSearch(query: String) = synchronized(lock) {
        val normalized = query.trim().replace(Regex("\\s+"), " ")
        if (normalized.isBlank()) return@synchronized
        val key = normalized.lowercase()
        val previous = profile.searches[key]
        val now = System.currentTimeMillis()
        if (previous != null && now - previous.lastSearchedAt < 30_000L) return@synchronized
        profile.searches[key] = TasteSearch(
            query = normalized,
            count = (previous?.count ?: 0) + 1,
            lastSearchedAt = now,
        )
        trimSearches()
        persist()
        revision++
    }

    fun recordSearchSelection(query: String, track: Track) = synchronized(lock) {
        if (track.id.isBlank()) return@synchronized
        val previous = profile.tracks[track.id]
        profile.tracks[track.id] = TasteTrack(
            track = track,
            listenedMs = previous?.listenedMs ?: 0L,
            searchSelections = (previous?.searchSelections ?: 0) + 1,
            searchQueries = (previous?.searchQueries.orEmpty() + query.trim())
                .filter(String::isNotBlank)
                .distinct()
                .takeLast(5),
            skippedCount = previous?.skippedCount ?: 0,
            completedCount = previous?.completedCount ?: 0,
            lastPlayedAt = previous?.lastPlayedAt ?: 0L,
        )
        trimTracks()
        persist()
        revision++
    }

    fun recordTrackStarted(track: Track) = synchronized(lock) {
        if (track.id.isBlank()) return@synchronized
        val previous = profile.tracks[track.id]
        profile.tracks[track.id] = previous?.copy(
            track = track,
            lastPlayedAt = System.currentTimeMillis(),
        ) ?: TasteTrack(track = track, lastPlayedAt = System.currentTimeMillis())
        trimTracks()
        persist()
        revision++
    }

    fun recordListeningTime(track: Track, elapsedMs: Long) = synchronized(lock) {
        if (track.id.isBlank() || elapsedMs !in 1..3_000) return@synchronized
        val previous = profile.tracks[track.id]
        profile.tracks[track.id] = TasteTrack(
            track = track,
            listenedMs = (previous?.listenedMs ?: 0L) + elapsedMs,
            searchSelections = previous?.searchSelections ?: 0,
            searchQueries = previous?.searchQueries.orEmpty(),
            skippedCount = previous?.skippedCount ?: 0,
            completedCount = previous?.completedCount ?: 0,
            lastPlayedAt = System.currentTimeMillis(),
        )
        val sinceRevision = (listenedSinceRevision[track.id] ?: 0L) + elapsedMs
        if (sinceRevision >= LISTENING_REVISION_MS) {
            listenedSinceRevision[track.id] = sinceRevision % LISTENING_REVISION_MS
            revision++
        } else {
            listenedSinceRevision[track.id] = sinceRevision
        }
        persistIfDue()
    }

    fun flush() = synchronized(lock) { persist() }

    fun markTrackNotForMe(track: Track) = synchronized(lock) {
        if (track.id.isBlank()) return@synchronized
        profile.dislikedTrackIds = (profile.dislikedTrackIds ?: mutableSetOf()).apply { add(track.id) }
        persist()
        revision++
    }

    fun hideArtist(artist: String) = synchronized(lock) {
        val normalized = artist.trim()
        if (normalized.isBlank()) return@synchronized
        profile.hiddenArtists = (profile.hiddenArtists ?: mutableSetOf()).apply { add(normalized.lowercase()) }
        persist()
        revision++
    }

    fun recordTrackOutcome(track: Track, listenedMs: Long, furthestPositionMs: Long, durationMs: Long) =
        synchronized(lock) {
            if (track.id.isBlank() || durationMs <= 0L || listenedMs < 3_000L) return@synchronized
            val previous = profile.tracks[track.id]
            val completed = furthestPositionMs >= durationMs * 0.9 && listenedMs >= durationMs * 0.6
            val skipped = !completed && furthestPositionMs < durationMs * 0.5
            if (!completed && !skipped) return@synchronized
            profile.tracks[track.id] = TasteTrack(
                track = track,
                listenedMs = previous?.listenedMs ?: 0L,
                searchSelections = previous?.searchSelections ?: 0,
                searchQueries = previous?.searchQueries.orEmpty(),
                skippedCount = (previous?.skippedCount ?: 0) + if (skipped) 1 else 0,
                completedCount = (previous?.completedCount ?: 0) + if (completed) 1 else 0,
                lastPlayedAt = System.currentTimeMillis(),
            )
            persist()
            revision++
        }

    fun snapshot(): TasteProfileSnapshot = synchronized(lock) {
        TasteProfileSnapshot(
            tracks = profile.tracks.values.toList(),
            searches = profile.searches.values.toList(),
            dislikedTrackIds = profile.dislikedTrackIds.orEmpty().toSet(),
            hiddenArtists = profile.hiddenArtists.orEmpty().toSet(),
        )
    }

    private fun trimTracks() {
        if (profile.tracks.size > MAX_TRACKS) {
            val keep = profile.tracks.values
                .sortedByDescending { it.lastPlayedAt }
                .take(MAX_TRACKS)
                .associateBy { it.track.id }
            profile.tracks.clear()
            profile.tracks.putAll(keep)
        }
    }

    private fun trimSearches() {
        if (profile.searches.size > MAX_SEARCHES) {
            val keep = profile.searches.values
                .sortedByDescending { it.lastSearchedAt }
                .take(MAX_SEARCHES)
                .associateBy { it.query.lowercase() }
            profile.searches.clear()
            profile.searches.putAll(keep)
        }
    }

    private fun persistIfDue() {
        if (System.currentTimeMillis() - lastSaveAt >= SAVE_INTERVAL_MS) persist()
    }

    private fun persist() {
        val prefs = preferences ?: return
        prefs.edit().putString(KEY_PROFILE, gson.toJson(profile)).apply()
        lastSaveAt = System.currentTimeMillis()
    }
}
