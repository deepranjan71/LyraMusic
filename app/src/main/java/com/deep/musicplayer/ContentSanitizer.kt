package com.deep.musicplayer

import android.util.Log

/**
 * ContentSanitizer - Strictly filters out explicit, adult 18+, inappropriate titles and explicit thumbnail posters.
 */
object ContentSanitizer {
    private const val TAG = "ContentSanitizer"

    // Regex matching adult/explicit/18+ title and artist keywords
    private val EXPLICIT_ADULT_REGEX = Regex(
        "(?i)\\b(18\\+|nsfw|adult|explicit|sex|sexy|hot|dirty|bikini|bhabhi|kamariya|item song|uncensored|nude|seduct|xX|xxx|erotic|boobs|ass|booty|lust|sensual hot|desi hot|bhojpuri hot|hot romance|stage show hot)\\b"
    )

    // Regex matching explicit thumbnail URLs
    private val EXPLICIT_THUMB_REGEX = Regex(
        "(?i)(18plus|adult|sexy|bikini|hot_stage|nsfw|uncensored)"
    )

    fun isSafeTrack(track: Track): Boolean {
        val text = "${track.title} ${track.artist}".lowercase()
        if (EXPLICIT_ADULT_REGEX.containsMatchIn(text)) {
            Log.d(TAG, "Filtered explicit/adult track: '${track.title}' by '${track.artist}'")
            return false
        }
        if (EXPLICIT_THUMB_REGEX.containsMatchIn(track.thumbnailUrl)) {
            Log.d(TAG, "Filtered track with explicit thumbnail: '${track.title}'")
            return false
        }
        return true
    }

    fun isSafeAlbum(album: Album): Boolean {
        val text = "${album.title} ${album.artist}".lowercase()
        if (EXPLICIT_ADULT_REGEX.containsMatchIn(text)) {
            Log.d(TAG, "Filtered explicit/adult album: '${album.title}'")
            return false
        }
        if (EXPLICIT_THUMB_REGEX.containsMatchIn(album.coverUrl)) {
            Log.d(TAG, "Filtered album with explicit cover: '${album.title}'")
            return false
        }
        return true
    }

    fun filterSafeTracks(tracks: List<Track>): List<Track> {
        return tracks.filter { isSafeTrack(it) }
    }

    fun filterSafeAlbums(albums: List<Album>): List<Album> {
        return albums.filter { isSafeAlbum(it) }
    }
}
