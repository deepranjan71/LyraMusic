package com.deep.musicplayer.data.innertube

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.ContentSanitizer
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.RecentlyPlayedManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.recap.RecapRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.TreeMap

/**
 * One row on the home screen, independent of where it came from
 * (YouTube Music's own personalised feed, our taste profile, a mood page...).
 */
data class PersonalSection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val kind: Kind = Kind.TILES,
    val tracks: List<Track> = emptyList(),
    val tiles: List<PlaylistTile> = emptyList()
) {
    enum class Kind { TRACKS, CHART, TILES, ARTISTS }
}

private val CHART_TITLE = Regex("(?i)\\b(top|trending|chart|hot|viral)\\b")

/** Classifies a raw InnerTube shelf into a section the UI knows how to draw. */
fun InnerTubeShelf.toPersonalSection(prefix: String, subtitle: String = ""): PersonalSection? {
    val kind = when {
        tracks.isNotEmpty() && playlists.isEmpty() ->
            if (CHART_TITLE.containsMatchIn(title)) PersonalSection.Kind.CHART else PersonalSection.Kind.TRACKS
        playlists.isNotEmpty() && playlists.all { it.browseId.startsWith("UC") } -> PersonalSection.Kind.ARTISTS
        playlists.isNotEmpty() && tracks.isEmpty() -> PersonalSection.Kind.TILES
        tracks.size >= playlists.size -> PersonalSection.Kind.TRACKS
        else -> PersonalSection.Kind.TILES
    }
    val wantsTracks = kind == PersonalSection.Kind.TRACKS || kind == PersonalSection.Kind.CHART
    val safeTracks = if (wantsTracks) ContentSanitizer.filterSafeTracks(tracks).take(24) else emptyList()
    val tiles = if (wantsTracks) emptyList() else playlists.take(20)
    if (safeTracks.isEmpty() && tiles.isEmpty()) return null
    return PersonalSection(
        id = "${prefix}_${title.lowercase().trim()}",
        title = title,
        subtitle = subtitle,
        kind = kind,
        tracks = safeTracks,
        tiles = tiles
    )
}

/**
 * Everything on Home that is about *you*, as opposed to what is trending globally (HomeCache):
 *  - YouTube Music's own personalised feed (Listen again, Mixed for you, Albums for you...)
 *  - "Your top artists" built from your real listening history
 *  - "Because you listened to X" mixes seeded from your most played songs
 *  - New releases, and mood/genre browsing driven by the chips at the top of Home
 */
object PersonalHome {
    private const val TAG = "PersonalHome"
    private const val MAX_AGE_MS = 20 * 60 * 1000L
    private const val FILE_NAME = "personal_home_v1.json"

    // Slot order = on-screen order. The official feed moves up once the user is signed in.
    private const val SLOT_ARTISTS = 10
    private const val SLOT_MIXES = 11
    private const val SLOT_FEED_SIGNED_IN = 20
    private const val SLOT_NEW_RELEASES = 45
    private const val SLOT_FEED_ANONYMOUS = 50

    var sections by mutableStateOf<List<PersonalSection>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set

    var selectedMood by mutableStateOf<String?>(null)
        private set
    var moodSections by mutableStateOf<List<PersonalSection>>(emptyList())
        private set
    var isMoodLoading by mutableStateOf(false)
        private set

    @Volatile private var loadedAtMs = 0L
    @Volatile private var loadedLoggedIn: Boolean? = null
    private var restored = false
    private var file: File? = null
    private val mutex = Mutex()
    private val lock = Any()
    private val parts = TreeMap<Int, List<PersonalSection>>()

    fun init(context: Context) {
        file = File(context.applicationContext.filesDir, FILE_NAME)
    }

    fun isStale(): Boolean = System.currentTimeMillis() - loadedAtMs > MAX_AGE_MS

    suspend fun load(force: Boolean = false) {
        mutex.withLock {
            if (!restored) {
                restored = true
                withContext(Dispatchers.IO) { safe { restoreFromDisk() } }
            }
            val loggedIn = InnerTubeCookieManager.isLoggedIn
            val loginChanged = loadedLoggedIn != null && loadedLoggedIn != loggedIn
            if (!force && !loginChanged && !isStale()) return@withLock

            isLoading = true
            try {
                synchronized(lock) {
                    // Login state changed since the last run: drop the feed we no longer want
                    parts.remove(if (loggedIn) SLOT_FEED_ANONYMOUS else SLOT_FEED_SIGNED_IN)
                }
                val feedSlot = if (loggedIn) SLOT_FEED_SIGNED_IN else SLOT_FEED_ANONYMOUS

                withContext(Dispatchers.IO) {
                    coroutineScope {
                        launch { safe { loadTaste() } }
                        launch { safe { loadOfficialFeed(feedSlot) } }
                        launch { safe { loadNewReleases() } }
                    }
                    safe { saveToDisk() }
                }
                loadedAtMs = System.currentTimeMillis()
                loadedLoggedIn = loggedIn
            } finally {
                isLoading = false
            }
        }
    }

    // ---------------- mood chips ----------------

    suspend fun selectMood(chip: GenreChip?) {
        if (chip == null) {
            selectedMood = null
            moodSections = emptyList()
            isMoodLoading = false
            return
        }
        selectedMood = chip.title
        moodSections = emptyList()
        isMoodLoading = true
        try {
            val shelves = withTimeoutOrNull(8000L) { InnerTubeEngine.getGenreShelves(chip) } ?: emptyList()
            if (selectedMood == chip.title) {
                moodSections = shelves.mapNotNull { it.toPersonalSection("mood_${chip.title}") }
            }
        } finally {
            if (selectedMood == chip.title) isMoodLoading = false
        }
    }

    // ---------------- loaders ----------------

    /**
     * YouTube Music's own Home feed. This is the real personalisation engine: Listen again, Mixed for you,
     * Albums for you, Similar to..., Quick picks. It works signed-out too (generic but fresh).
     */
    private suspend fun loadOfficialFeed(slot: Int) {
        val acc = mutableListOf<InnerTubeShelf>()
        InnerTubeEngine.streamShelves("FEmusic_home", maxPages = 3, allowPersonalShelves = true) { page ->
            acc += page
            val signedIn = InnerTubeCookieManager.isLoggedIn
            publish(slot, acc.mapNotNull {
                it.toPersonalSection("feed", if (signedIn) "Picked for you by YouTube Music" else "From YouTube Music")
            })
        }
    }

    private suspend fun loadNewReleases() {
        val acc = mutableListOf<InnerTubeShelf>()
        // strict mode on purpose: the vintage filter drops old re-issues posing as new drops
        InnerTubeEngine.streamShelves("FEmusic_new_releases", maxPages = 1) { acc += it }
        publish(SLOT_NEW_RELEASES, acc.take(2).mapNotNull { it.toPersonalSection("new", "Fresh this week") })
    }

    /** "Your top artists" + "Because you listened to ..." built from the real listening log. */
    private suspend fun loadTaste() = coroutineScope {
        val monthly = try {
            RecapRepository.getMonthlyRecap()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        val recent = RecentlyPlayedManager.recentlyPlayedTracks.toList()
        val liked = LikedSongsManager.likedTracks.value.toList()

        val recapArtists = monthly?.topArtists?.map { it.artistName }.orEmpty()
        val localArtists = (recent + liked)
            .map { it.artist }
            .filter(::isRealArtist)
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.map { it.key }

        val artists = (recapArtists + localArtists)
            .map(::primaryArtist)
            .filter(::isRealArtist)
            .distinctBy { it.lowercase() }
            .take(8)

        if (artists.isEmpty()) return@coroutineScope

        val seedPool: List<Track> = monthly?.topSongs.orEmpty()
            .map { Track(it.trackId, it.title, it.artist, it.thumbnailUrl) } + recent + liked
        val recentIds = recent.map { it.id }.toSet()

        // 1) Top artists row
        val artistRow = arrayOfNulls<PlaylistTile>(artists.size)
        val artistJobs = artists.mapIndexed { i, name ->
            launch {
                safe {
                    val found = withTimeoutOrNull(6000L) { InnerTubeEngine.searchArtists(name).firstOrNull() }
                    if (found != null) {
                        artistRow[i] = PlaylistTile(found.name, "Artist", found.browseId, found.thumbnailUrl.orEmpty())
                        publish(SLOT_ARTISTS, listOf(
                            PersonalSection(
                                id = "taste_artists",
                                title = "Your top artists",
                                subtitle = "Based on what you play",
                                kind = PersonalSection.Kind.ARTISTS,
                                tiles = artistRow.filterNotNull()
                            )
                        ))
                    }
                }
            }
        }

        // 2) Because you listened to X (radio seeded by a song you actually play)
        val mixes = arrayOfNulls<PersonalSection>(3)
        val mixJobs = artists.take(3).mapIndexed { i, name ->
            launch {
                safe {
                    val seed = seedPool.firstOrNull { primaryArtist(it.artist).equals(name, true) && it.id.startsWith("yt_") }
                        ?: withTimeoutOrNull(6000L) { InnerTubeEngine.searchSongs(name).firstOrNull() }
                        ?: return@safe
                    val radio = withTimeoutOrNull(8000L) { InnerTubeEngine.getRadioTracks(seed.id) } ?: emptyList()
                    val tracks = ContentSanitizer.filterSafeTracks(radio)
                        .filter { it.id != seed.id && it.id !in recentIds }
                        .distinctBy { it.id }
                        .take(20)
                    if (tracks.size >= 4) {
                        mixes[i] = PersonalSection(
                            id = "taste_mix_${name.lowercase()}",
                            title = "Because you listened to $name",
                            subtitle = "Your mix",
                            kind = PersonalSection.Kind.TRACKS,
                            tracks = tracks
                        )
                        publish(SLOT_MIXES, mixes.filterNotNull())
                    }
                }
            }
        }
        (artistJobs + mixJobs).forEach { it.join() }
    }

    // ---------------- helpers ----------------

    private fun isRealArtist(name: String): Boolean {
        val n = name.trim()
        return n.isNotBlank() && !n.equals("Unknown Artist", true) &&
                !n.equals("Various Artists", true) && !n.equals("YouTube Music", true)
    }

    private fun primaryArtist(raw: String): String =
        raw.split(",", "&", " feat.", " ft.", " x ", " X ").first()
            .removeSuffix(" - Topic").trim()

    private val uiScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    /** Slots keep the on-screen order stable no matter which request finishes first. */
    private fun publish(slot: Int, list: List<PersonalSection>) {
        val snapshot = synchronized(lock) {
            parts[slot] = list
            flatten()
        }
        uiScope.launch { sections = snapshot }
    }

    private fun flatten(): List<PersonalSection> {
        val seenIds = HashSet<String>()
        val seenTiles = HashSet<String>()
        return parts.values.flatten().mapNotNull { s ->
            if (!seenIds.add(s.id)) return@mapNotNull null
            val tiles = s.tiles.filter { seenTiles.add(it.browseId) }
            val count = if (s.tracks.isNotEmpty()) s.tracks.size else tiles.size
            if (count < 3) null else s.copy(tiles = tiles)
        }
    }

    private suspend fun safe(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Personal home step failed: ${e.message}", e)
        }
    }

    // ---------------- disk cache (instant first paint) ----------------

    private fun trackJson(t: Track) = JSONObject()
        .put("id", t.id).put("title", t.title).put("artist", t.artist).put("thumb", t.thumbnailUrl)

    private fun tileJson(t: PlaylistTile) = JSONObject()
        .put("title", t.title).put("subtitle", t.subtitle).put("browseId", t.browseId).put("thumb", t.thumbnailUrl)

    private fun sectionJson(s: PersonalSection) = JSONObject()
        .put("id", s.id).put("title", s.title).put("subtitle", s.subtitle).put("kind", s.kind.name)
        .put("tracks", JSONArray(s.tracks.map(::trackJson)))
        .put("tiles", JSONArray(s.tiles.map(::tileJson)))

    private fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> =
        if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

    private fun sectionFromJson(o: JSONObject) = PersonalSection(
        id = o.optString("id"),
        title = o.optString("title"),
        subtitle = o.optString("subtitle"),
        kind = runCatching { PersonalSection.Kind.valueOf(o.optString("kind")) }.getOrDefault(PersonalSection.Kind.TILES),
        tracks = o.optJSONArray("tracks").mapObjects {
            Track(it.optString("id"), it.optString("title"), it.optString("artist"), it.optString("thumb"))
        },
        tiles = o.optJSONArray("tiles").mapObjects {
            PlaylistTile(it.optString("title"), it.optString("subtitle"), it.optString("browseId"), it.optString("thumb"))
        }
    )

    private fun saveToDisk() {
        val target = file ?: return
        val root = JSONObject().put("savedAt", System.currentTimeMillis())
            .put("loggedIn", InnerTubeCookieManager.isLoggedIn)
        val slotsJson = JSONObject()
        synchronized(lock) {
            parts.forEach { (slot, list) -> slotsJson.put(slot.toString(), JSONArray(list.map(::sectionJson))) }
        }
        root.put("slots", slotsJson)
        val tmp = File(target.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(target)
    }

    private fun restoreFromDisk() {
        val src = file?.takeIf { it.exists() } ?: return
        val root = JSONObject(src.readText())
        val slotsJson = root.optJSONObject("slots") ?: return
        synchronized(lock) {
            slotsJson.keys().forEach { key ->
                parts[key.toInt()] = slotsJson.getJSONArray(key).mapObjects(::sectionFromJson)
            }
            sections = flatten()
        }
        loadedAtMs = root.optLong("savedAt", 0L)
        if (root.has("loggedIn")) loadedLoggedIn = root.optBoolean("loggedIn")
    }
}
