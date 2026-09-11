package com.deep.musicplayer

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object DownloadedSongsManager {
    private const val PREF_NAME = "downloaded_songs_prefs"
    private const val KEY_DOWNLOADED = "downloaded_tracks_list"

    var downloadedTracks = mutableStateOf<List<Track>>(emptyList())
        private set

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        loadDownloadedSongs()
    }

    private fun loadDownloadedSongs() {
        appContext?.let {
            val prefs = it.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_DOWNLOADED, null)
            if (json != null) {
                try {
                    val type = object : TypeToken<List<Track>>() {}.type
                    downloadedTracks.value = Gson().fromJson(json, type)
                } catch (e: Exception) {
                    downloadedTracks.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let {
            val prefs = it.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val gson = Gson()
            prefs.edit().putString(KEY_DOWNLOADED, gson.toJson(downloadedTracks.value)).apply()
        }
    }

    fun isDownloaded(track: Track): Boolean {
        return downloadedTracks.value.any { it.id == track.id }
    }

    fun addDownloadedTrack(track: Track) {
        val current = downloadedTracks.value.toMutableList()
        if (current.none { it.id == track.id }) {
            current.add(0, track)
            downloadedTracks.value = current
            persist()
        }
    }
}
