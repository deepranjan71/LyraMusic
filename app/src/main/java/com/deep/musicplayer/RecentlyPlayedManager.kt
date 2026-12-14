package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import com.google.gson.Gson

object RecentlyPlayedManager {
    private const val TAG = "RecentlyPlayedManager"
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
                val array = gson.fromJson(json, Array<Track>::class.java)
                val loaded = array?.toList() ?: emptyList()
                recentlyPlayedTracks.clear()
                recentlyPlayedTracks.addAll(loaded)
                Log.d(TAG, "Successfully loaded ${recentlyPlayedTracks.size} recently played tracks from disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error loading recently played tracks: ${e.message}", e)
            }
        }
    }

    private fun saveToPrefs() {
        if (!::prefs.isInitialized) return
        try {
            val json = gson.toJson(recentlyPlayedTracks.toList())
            prefs.edit().putString(KEY_RECENT_TRACKS, json).commit()
            Log.d(TAG, "Successfully committed ${recentlyPlayedTracks.size} recently played tracks to disk")
        } catch (e: Exception) {
            Log.e(TAG, "Error saving recently played tracks: ${e.message}", e)
        }
    }

    fun addTrack(track: Track) {
        recentlyPlayedTracks.removeAll { it.id == track.id }
        recentlyPlayedTracks.add(0, track)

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
