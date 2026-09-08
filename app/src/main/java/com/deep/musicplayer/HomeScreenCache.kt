package com.deep.musicplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object HomeScreenCache {
    var featuredAlbums by mutableStateOf<List<Album>>(emptyList())
    var spotifyPlaylists by mutableStateOf<List<Album>>(emptyList())
    var trendingTracks by mutableStateOf<List<Track>>(emptyList())
    var isInitialized by mutableStateOf(false)

    suspend fun refresh() = withContext(Dispatchers.IO) {
        try {
            val albums = MusicRepository.getFeaturedAlbums()
            val playlists = SpotifyRepository.getFeaturedPlaylists()
            val tracks = MusicRepository.getTrendingTracks()

            withContext(Dispatchers.Main) {
                featuredAlbums = albums
                spotifyPlaylists = playlists
                trendingTracks = tracks
                isInitialized = true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}