package com.deep.musicplayer

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson

object LikedAlbumsManager {
    private const val TAG = "LikedAlbumsManager"
    private const val PREF_NAME = "liked_albums_prefs"
    private const val KEY_LIKED = "liked_albums_list"

    var likedAlbums = mutableStateOf<List<Album>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadLikedAlbums()
    }

    private fun loadLikedAlbums() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_LIKED, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Album>::class.java)
                    likedAlbums.value = array?.toList() ?: emptyList()
                    Log.d(TAG, "Successfully loaded ${likedAlbums.value.size} liked albums from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading liked albums: ${e.message}", e)
                    likedAlbums.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(likedAlbums.value)
                prefs.edit().putString(KEY_LIKED, json).commit()
                Log.d(TAG, "Successfully committed ${likedAlbums.value.size} liked albums to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting liked albums: ${e.message}", e)
            }
        }
    }

    fun isLiked(album: Album): Boolean {
        return likedAlbums.value.any { it.id == album.id }
    }

    fun toggleLike(album: Album) {
        val current = likedAlbums.value.toMutableList()
        if (current.any { it.id == album.id }) {
            current.removeAll { it.id == album.id }
        } else {
            current.add(0, album)
        }
        likedAlbums.value = current
        persist()
    }
}
