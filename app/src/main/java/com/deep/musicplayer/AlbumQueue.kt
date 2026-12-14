package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AlbumQueue(
    val albumTitle: String,
    val albumTracks: List<Track>,
    val startIndex: Int = 0,
    val artistName: String = ""
) : Queue {
    override val title: String = albumTitle
    override val preloadTrack: Track? = albumTracks.getOrNull(startIndex)

    override suspend fun getInitialStatus(): Queue.Status {
        return Queue.Status(
            title = albumTitle,
            tracks = albumTracks,
            startIndex = startIndex.coerceIn(0, (albumTracks.size - 1).coerceAtLeast(0))
        )
    }

    override fun hasNextPage(): Boolean = true

    override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {
        val artist = artistName.ifBlank { albumTracks.firstOrNull()?.artist.orEmpty() }
        if (artist.isNotBlank()) {
            RecommendationEngine.generateArtistRadio(artist)
        } else {
            emptyList()
        }
    }
}
