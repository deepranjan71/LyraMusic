package com.deep.musicplayer

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object LikedSongsManager {
    private const val PREF_NAME = "liked_songs_prefs"
    private const val KEY_LIKED = "liked_tracks_list"

    var likedTracks = mutableStateOf<List<Track>>(emptyList())
        private set

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        loadLikedSongs()
    }

    private fun loadLikedSongs() {
        appContext?.let {
            val prefs = it.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_LIKED, null)
            if (json != null) {
                try {
                    val type = object : TypeToken<List<Track>>() {}.type
                    likedTracks.value = Gson().fromJson(json, type)
                } catch (e: Exception) {
                    likedTracks.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let {
            val prefs = it.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val gson = Gson()
            prefs.edit().putString(KEY_LIKED, gson.toJson(likedTracks.value)).apply()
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
}