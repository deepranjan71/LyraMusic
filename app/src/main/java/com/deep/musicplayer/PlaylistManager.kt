package com.deep.musicplayer

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class Playlist(
    val id: String,
    val title: String,
    val tracks: List<Track> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

object PlaylistManager {
    private const val PREF_NAME = "user_playlists_prefs"
    private const val KEY_PLAYLISTS = "playlists_list"

    var playlists = mutableStateOf<List<Playlist>>(emptyList())
        private set

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        loadPlaylists()
    }

    private fun loadPlaylists() {
        appContext?.let {
            val prefs = it.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_PLAYLISTS, null)
            if (json != null) {
                try {
                    val type = object : TypeToken<List<Playlist>>() {}.type
                    playlists.value = Gson().fromJson(json, type)
                } catch (e: Exception) {
                    playlists.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let {
            val prefs = it.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val gson = Gson()
            prefs.edit().putString(KEY_PLAYLISTS, gson.toJson(playlists.value)).apply()
        }
    }

    fun createPlaylist(title: String): Playlist? {
        if (title.isBlank()) return null
        val newPlaylist = Playlist(
            id = "user_playlist_${System.currentTimeMillis()}",
            title = title.trim()
        )
        val current = playlists.value.toMutableList()
        current.add(0, newPlaylist)
        playlists.value = current
        persist()
        return newPlaylist
    }

    fun deletePlaylist(playlistId: String) {
        val current = playlists.value.toMutableList()
        current.removeAll { it.id == playlistId }
        playlists.value = current
        persist()
    }

    fun addTrackToPlaylist(playlistId: String, track: Track): Boolean {
        val current = playlists.value.toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            val p = current[index]
            if (p.tracks.none { it.id == track.id }) {
                val updatedTracks = p.tracks.toMutableList().apply { add(track) }
                current[index] = p.copy(tracks = updatedTracks)
                playlists.value = current
                persist()
                return true
            }
        }
        return false
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        val current = playlists.value.toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            val p = current[index]
            val updatedTracks = p.tracks.filter { it.id != trackId }
            current[index] = p.copy(tracks = updatedTracks)
            playlists.value = current
            persist()
        }
    }
}