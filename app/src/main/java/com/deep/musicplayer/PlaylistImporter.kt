package com.deep.musicplayer

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PlaylistImporter - Imports Spotify, YouTube, or Custom Playlist Links into Lyra
 */
object PlaylistImporter {
    private const val TAG = "PlaylistImporter"

    data class ImportResult(
        val success: Boolean,
        val playlistTitle: String,
        val trackCount: Int,
        val errorMessage: String? = null
    )

    suspend fun importFromUrl(urlOrQuery: String): ImportResult = withContext(Dispatchers.IO) {
        val input = urlOrQuery.trim()
        if (input.isBlank()) {
            return@withContext ImportResult(false, "", 0, "URL or Query cannot be empty")
        }

        try {
            // 1. YouTube Playlist Link (e.g. https://www.youtube.com/playlist?list=PLxxxx...)
            if (input.contains("list=")) {
                val listId = input.substringAfter("list=").substringBefore("&")
                if (listId.isNotBlank()) {
                    val details = YouTubeRepository.getPlaylistDetails(listId)
                    if (details != null && details.tracks.isNotEmpty()) {
                        val created = PlaylistManager.createPlaylist(details.title.ifBlank { "Imported Playlist" })
                        if (created != null) {
                            for (trk in details.tracks) {
                                PlaylistManager.addTrackToPlaylist(created.id, trk)
                            }
                            return@withContext ImportResult(true, details.title, details.tracks.size)
                        }
                    }
                }
            }

            // 2. Spotify or Query Import via YouTube Search
            val cleanQuery = input
                .replace("https://open.spotify.com/playlist/", "Spotify Playlist ")
                .replace("https://music.youtube.com/playlist?list=", "")
                .substringBefore("?")
                .replace("_", " ")

            val searchResults = YouTubeRepository.searchPlaylists(cleanQuery)
            val firstPlaylist = searchResults.firstOrNull()

            if (firstPlaylist != null) {
                val details = YouTubeRepository.getPlaylistDetails(firstPlaylist.id)
                if (details != null && details.tracks.isNotEmpty()) {
                    val created = PlaylistManager.createPlaylist(details.title)
                    if (created != null) {
                        for (trk in details.tracks) {
                            PlaylistManager.addTrackToPlaylist(created.id, trk)
                        }
                        return@withContext ImportResult(true, details.title, details.tracks.size)
                    }
                }
            }

            // 3. Fallback: Search as Track List
            val tracks = YouTubeRepository.search(cleanQuery)
            if (tracks.isNotEmpty()) {
                val title = cleanQuery.take(30).capitalize() + " Playlist"
                val created = PlaylistManager.createPlaylist(title)
                if (created != null) {
                    for (trk in tracks.take(20)) {
                        PlaylistManager.addTrackToPlaylist(created.id, trk)
                    }
                    return@withContext ImportResult(true, title, tracks.take(20).size)
                }
            }

            ImportResult(false, "", 0, "No tracks found for link or query")
        } catch (e: Exception) {
            Log.e(TAG, "Import error: ${e.message}", e)
            ImportResult(false, "", 0, e.message ?: "Failed to import playlist")
        }
    }

    suspend fun importPlaylistFromUrl(urlOrQuery: String): Album? = withContext(Dispatchers.IO) {
        val res = importFromUrl(urlOrQuery)
        if (res.success) {
            PlaylistManager.playlists.value.firstOrNull { it.title == res.playlistTitle }?.toAlbum()
        } else null
    }
}
