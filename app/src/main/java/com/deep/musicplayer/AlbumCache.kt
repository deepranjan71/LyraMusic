package com.deep.musicplayer

import androidx.annotation.Keep
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory track cache for Albums & Playlists.
 * Prevents re-fetching tracklists when the user re-opens an album or navigates back.
 */
@Keep
object AlbumCache {
    private val map: ConcurrentHashMap<String, List<Track>> = ConcurrentHashMap<String, List<Track>>()

    fun getTracks(albumId: String): List<Track>? = map[albumId]

    fun putTracks(albumId: String, tracks: List<Track>): Unit {
        if (albumId.isNotEmpty() && tracks.size > 0) {
            map[albumId] = tracks
        }
    }

    fun clear(): Unit {
        map.clear()
    }
}
