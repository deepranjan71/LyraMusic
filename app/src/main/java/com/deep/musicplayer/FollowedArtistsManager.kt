package com.deep.musicplayer

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson

object FollowedArtistsManager {
    private const val TAG = "FollowedArtistsManager"
    private const val PREF_NAME = "followed_artists_prefs"
    private const val KEY_FOLLOWED = "followed_artists_list"

    var followedArtists = mutableStateOf<List<Artist>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadFollowedArtists()
    }

    private fun loadFollowedArtists() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_FOLLOWED, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Artist>::class.java)
                    followedArtists.value = array?.toList() ?: emptyList()
                    Log.d(TAG, "Successfully loaded ${followedArtists.value.size} followed artists from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading followed artists: ${e.message}", e)
                    followedArtists.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(followedArtists.value)
                prefs.edit().putString(KEY_FOLLOWED, json).commit()
                Log.d(TAG, "Successfully committed ${followedArtists.value.size} followed artists to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting followed artists: ${e.message}", e)
            }
        }
    }

    fun isFollowed(artistName: String): Boolean {
        return followedArtists.value.any { it.name.equals(artistName, ignoreCase = true) }
    }

    fun toggleFollow(artist: Artist) {
        val current = followedArtists.value.toMutableList()
        if (current.any { it.name.equals(artist.name, ignoreCase = true) }) {
            current.removeAll { it.name.equals(artist.name, ignoreCase = true) }
        } else {
            current.add(0, artist)
        }
        followedArtists.value = current
        persist()
    }
}
