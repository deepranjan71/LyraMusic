package com.deep.musicplayer

object EmptyQueue : Queue {
    override val title: String? = null
    override val preloadTrack: Track? = null

    override suspend fun getInitialStatus(): Queue.Status {
        return Queue.Status(title = null, tracks = emptyList(), startIndex = -1)
    }

    override fun hasNextPage(): Boolean = false

    override suspend fun nextPage(): List<Track> = emptyList()
}
