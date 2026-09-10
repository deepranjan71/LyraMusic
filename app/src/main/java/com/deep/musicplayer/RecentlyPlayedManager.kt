package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateListOf
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object RecentlyPlayedManager {
    private const val PREFS_NAME = "lyra_recently_played_prefs"
    private const val KEY_RECENT_TRACKS = "recently_played_tracks"
    private const val MAX_RECENT_TRACKS = 30

    private lateinit var prefs: SharedPreferences
    private val gson = Gson()

    val recentlyPlayedTracks = mutableStateListOf<Track>()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        loadFromPrefs()
    }

    private fun loadFromPrefs() {
        if (!::prefs.isInitialized) return
        val json = prefs.getString(KEY_RECENT_TRACKS, null)
        if (!json.isNullOrBlank()) {
            try {
                val type = object : TypeToken<List<Track>>() {}.type
                val loaded: List<Track> = gson.fromJson(json, type) ?: emptyList()
                recentlyPlayedTracks.clear()
                recentlyPlayedTracks.addAll(loaded)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun saveToPrefs() {
        if (!::prefs.isInitialized) return
        try {
            val json = gson.toJson(recentlyPlayedTracks.toList())
            prefs.edit().putString(KEY_RECENT_TRACKS, json).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun addTrack(track: Track) {
        // Remove existing instance if present to move it to top
        recentlyPlayedTracks.removeAll { it.id == track.id }
        recentlyPlayedTracks.add(0, track)

        // Trim to max capacity
        if (recentlyPlayedTracks.size > MAX_RECENT_TRACKS) {
            recentlyPlayedTracks.removeAt(recentlyPlayedTracks.size - 1)
        }
        saveToPrefs()
    }

    fun clearHistory() {
        recentlyPlayedTracks.clear()
        saveToPrefs()
    }
}