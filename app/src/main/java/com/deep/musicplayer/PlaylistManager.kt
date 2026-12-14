package com.deep.musicplayer

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

@Keep
data class Playlist(
    @SerializedName("id") val id: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("artist") val artist: String = "Playlist",
    @SerializedName("coverUrl") val coverUrl: String = "",
    @SerializedName("tracks") val tracks: List<Track> = emptyList(),
    @SerializedName("createdAt") val createdAt: Long = System.currentTimeMillis()
)

object PlaylistManager {
    private const val TAG = "PlaylistManager"
    private const val PREF_NAME = "user_playlists_prefs"
    private const val KEY_PLAYLISTS = "playlists_list"

    var playlists = mutableStateOf<List<Playlist>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadPlaylists()
    }

    private fun loadPlaylists() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_PLAYLISTS, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Playlist>::class.java)
                    val sanitized = array?.map { p ->
                        val safeId = (p.id as String?).orEmpty()
                        val safeTitle = (p.title as String?).orEmpty()
                        val safeArtist = (p.artist as String?).orEmpty().ifBlank { "Playlist" }
                        val safeCover = (p.coverUrl as String?).orEmpty()
                        val safeTracks = (p.tracks as List<Track>?) ?: emptyList()
                        p.copy(
                            id = safeId,
                            title = safeTitle,
                            artist = safeArtist,
                            coverUrl = safeCover,
                            tracks = safeTracks
                        )
                    } ?: emptyList()
                    playlists.value = sanitized
                    Log.d(TAG, "Successfully loaded ${playlists.value.size} user playlists from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading user playlists: ${e.message}", e)
                    playlists.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(playlists.value)
                prefs.edit().putString(KEY_PLAYLISTS, json).commit()
                Log.d(TAG, "Successfully committed ${playlists.value.size} user playlists to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting user playlists: ${e.message}", e)
            }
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

    fun createPlaylistWithTracks(title: String, tracks: List<Track>): Playlist? {
        if (title.isBlank()) return null
        val newPlaylist = Playlist(
            id = "user_playlist_${System.currentTimeMillis()}",
            title = title.trim(),
            tracks = tracks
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
            val safeTracks = (p.tracks as List<Track>?) ?: emptyList()
            if (safeTracks.none { it.id == track.id }) {
                val updatedTracks = safeTracks.toMutableList().apply { add(track) }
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
            val safeTracks = (p.tracks as List<Track>?) ?: emptyList()
            val updatedTracks = safeTracks.filter { it.id != trackId }
            current[index] = p.copy(tracks = updatedTracks)
            playlists.value = current
            persist()
        }
    }

    fun syncFromYouTube(albums: List<Album>) {
        if (albums.isEmpty()) return
        val current = playlists.value.toMutableList()

        albums.forEach { alb ->
            val idx = current.indexOfFirst {
                val safeTitle = (it.title as String?).orEmpty()
                it.id == alb.id || safeTitle.equals(alb.title, ignoreCase = true)
            }
            if (idx != -1) {
                val existingCover = (current[idx].coverUrl as String?).orEmpty()
                val existingTracks = (current[idx].tracks as List<Track>?) ?: emptyList()
                current[idx] = current[idx].copy(
                    title = alb.title,
                    artist = alb.artist,
                    coverUrl = alb.coverUrl.ifBlank { existingCover },
                    tracks = if (alb.tracks.isNotEmpty()) alb.tracks else existingTracks
                )
            } else {
                current.add(
                    Playlist(
                        id = alb.id,
                        title = alb.title,
                        artist = alb.artist,
                        coverUrl = alb.coverUrl,
                        tracks = alb.tracks,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
        playlists.value = current
        persist()
    }

    fun replaceSpotifyPlaylists(albums: List<Album>) {
        val current = playlists.value
        val existingById = current.associateBy { it.id }
        val refreshed = albums
            .filter { it.id.startsWith("spotify_") && it.id != "spotify_liked" }
            .distinctBy { it.id }
            .map { album ->
                val existing = existingById[album.id]
                Playlist(
                    id = album.id,
                    title = album.title,
                    artist = album.artist.ifBlank { existing?.artist ?: "Spotify" },
                    coverUrl = album.coverUrl.ifBlank { existing?.coverUrl.orEmpty() },
                    tracks = album.tracks.ifEmpty { existing?.tracks.orEmpty() },
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
            }
        val retained = current.filter {
            !it.id.startsWith("spotify_") || it.id == "spotify_liked"
        }
        playlists.value = (refreshed + retained).distinctBy { it.id }
        persist()
    }
}

fun Playlist.toAlbum(): Album {
    val safeTracks = (tracks as List<Track>?) ?: emptyList()
    val safeArtist = (artist as String?).orEmpty().ifBlank { "Playlist" }
    val safeCover = (coverUrl as String?).orEmpty().ifBlank { safeTracks.firstOrNull()?.thumbnailUrl.orEmpty() }
    return Album(
        id = (id as String?).orEmpty(),
        title = (title as String?).orEmpty(),
        artist = safeArtist,
        coverUrl = safeCover,
        year = if (safeTracks.isNotEmpty()) "${safeTracks.size} songs" else "Playlist",
        tracks = safeTracks
    )
}
