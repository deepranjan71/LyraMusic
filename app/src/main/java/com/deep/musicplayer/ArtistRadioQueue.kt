package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ArtistRadioQueue(
    val artistName: String,
    val initialTrack: Track? = null
) : Queue {
    override val title: String = "$artistName Radio"
    override val preloadTrack: Track? = initialTrack

    override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
        val radioTracks = RecommendationEngine.generateArtistRadio(artistName)
        val combined = if (initialTrack != null) {
            (listOf(initialTrack) + radioTracks.filter { it.id != initialTrack.id }).distinctBy { it.id }
        } else {
            radioTracks
        }
        Queue.Status(
            title = title,
            tracks = combined,
            startIndex = 0
        )
    }

    override fun hasNextPage(): Boolean = true

    override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {
        val radioTracks = RecommendationEngine.generateArtistRadio(artistName)
        radioTracks.shuffled()
    }
}
