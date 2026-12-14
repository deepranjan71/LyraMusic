package com.deep.musicplayer

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson

object LikedSongsManager {
    private const val TAG = "LikedSongsManager"
    private const val PREF_NAME = "liked_songs_prefs"
    private const val KEY_LIKED = "liked_tracks_list"

    var likedTracks = mutableStateOf<List<Track>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadLikedSongs()
    }

    private fun loadLikedSongs() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_LIKED, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Track>::class.java)
                    likedTracks.value = array?.toList() ?: emptyList()
                    Log.d(TAG, "Successfully loaded ${likedTracks.value.size} liked tracks from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading liked tracks: ${e.message}", e)
                    likedTracks.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(likedTracks.value)
                prefs.edit().putString(KEY_LIKED, json).commit()
                Log.d(TAG, "Successfully committed ${likedTracks.value.size} liked tracks to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting liked tracks: ${e.message}", e)
            }
        }
    }

    fun isLiked(track: Track): Boolean {
        return likedTracks.value.any { it.id == track.id }
    }

    fun toggleLike(track: Track) {
        val current = likedTracks.value.toMutableList()
        if (current.any { it.id == track.id }) {
            current.removeAll { it.id == track.id }
        } else {
            current.add(0, track)
        }
        likedTracks.value = current
        persist()
    }

    fun syncFromYouTube(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val current = likedTracks.value.toMutableList()
        val existingIds = current.map { it.id }.toSet()
        val newTracks = tracks.filter { it.id !in existingIds }
        if (newTracks.isNotEmpty()) {
            current.addAll(0, newTracks)
            likedTracks.value = current
            persist()
        }
    }
}
