package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PersonalizedMixQueue(
    override val title: String = "My Supermix"
) : Queue {
    override val preloadTrack: Track? = null

    override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
        val suggestions = RecommendationEngine.getPersonalizedSuggestions()
        Queue.Status(
            title = title,
            tracks = suggestions,
            startIndex = 0
        )
    }

    override fun hasNextPage(): Boolean = true

    override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {
        RecommendationEngine.getPersonalizedSuggestions().shuffled()
    }
}
