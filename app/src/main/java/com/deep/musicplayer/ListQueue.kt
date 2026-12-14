package com.deep.musicplayer

class ListQueue(
    override val title: String? = null,
    val tracks: List<Track>,
    val startIndex: Int = 0,
    val positionMs: Long = 0L
) : Queue {
    override val preloadTrack: Track?
        get() = tracks.getOrNull(startIndex)

    override suspend fun getInitialStatus(): Queue.Status {
        return Queue.Status(
            title = title,
            tracks = tracks,
            startIndex = startIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0)),
            positionMs = positionMs
        )
    }

    override fun hasNextPage(): Boolean = false

    override suspend fun nextPage(): List<Track> {
        throw UnsupportedOperationException("ListQueue does not support paginated loading")
    }
}
