package com.deep.musicplayer

import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class YouTubeRadioQueue(
    val startingTrack: Track
) : Queue {
    override val title: String = "${startingTrack.title} Radio"
    override val preloadTrack: Track = startingTrack

    override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
        val radioTracks = InnerTubeEngine.getRadioTracks(startingTrack.id)
        val combined = if (radioTracks.isNotEmpty()) {
            (listOf(startingTrack) + radioTracks.filter { it.id != startingTrack.id }).distinctBy { it.id }
        } else {
            RecommendationEngine.generateArtistRadio(startingTrack.artist)
        }
        Queue.Status(
            title = title,
            tracks = combined,
            startIndex = 0
        )
    }

    override fun hasNextPage(): Boolean = true

    override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {
        val nextRadio = InnerTubeEngine.getRadioTracks(startingTrack.id)
        if (nextRadio.isNotEmpty()) nextRadio.shuffled() else RecommendationEngine.getPersonalizedSuggestions()
    }
}
