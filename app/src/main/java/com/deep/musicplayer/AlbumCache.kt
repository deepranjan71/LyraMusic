package com.deep.musicplayer

import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory track cache for Albums & Playlists.
 * Prevents re-fetching tracklists when the user re-opens an album or navigates back.
 */
object AlbumCache {
    private val cache = ConcurrentHashMap<String, List<Track>>()

    fun getTracks(albumId: String): List<Track>? {
        return cache[albumId]
    }

    fun putTracks(albumId: String, tracks: List<Track>) {
        if (albumId.isNotBlank() && tracks.isNotEmpty()) {
            cache[albumId] = tracks
        }
    }

    fun clear() {
        cache.clear()
    }
}
