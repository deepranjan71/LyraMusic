package com.deep.musicplayer.data.innertube

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.Album
import com.deep.musicplayer.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

object YouTubeLibrarySyncManager {
    var isSyncing by mutableStateOf(false)
        private set
    var ytPlaylists by mutableStateOf<List<Album>>(emptyList())
        private set
    var ytLikedSongs by mutableStateOf<List<Track>>(emptyList())
        private set

    val isLoggedIn: Boolean
        get() = !InnerTubeEngine.cookie.isNullOrBlank()

    suspend fun syncIfLoggedIn(force: Boolean = false) {
        if (!isLoggedIn) {
            ytPlaylists = emptyList()
            ytLikedSongs = emptyList()
            return
        }
        if (!force && ytPlaylists.isNotEmpty()) return

        isSyncing = true
        try {
            coroutineScope {
                val playlistsDeferred = async(Dispatchers.IO) {
                    runCatching { InnerTubeEngine.fetchUserPlaylists() }.getOrDefault(emptyList())
                }
                val likedDeferred = async(Dispatchers.IO) {
                    runCatching { InnerTubeEngine.fetchUserLikedSongs() }.getOrDefault(emptyList())
                }
                ytPlaylists = playlistsDeferred.await()
                    .filterNot { it.id == "LM" || it.title.equals("Your Likes", ignoreCase = true) }
                    .distinctBy { it.id }
                ytLikedSongs = likedDeferred.await()
            }
        } finally {
            isSyncing = false
        }
    }
}
