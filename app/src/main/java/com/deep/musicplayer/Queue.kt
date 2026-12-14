package com.deep.musicplayer

interface Queue {
    val title: String?
    val preloadTrack: Track?
        get() = null

    suspend fun getInitialStatus(): Status

    fun hasNextPage(): Boolean

    suspend fun nextPage(): List<Track>

    data class Status(
        val title: String?,
        val tracks: List<Track>,
        val startIndex: Int = 0,
        val positionMs: Long = 0L
    ) {
        fun filterSafe(): Status {
            return copy(tracks = ContentSanitizer.filterSafeTracks(tracks))
        }
    }
}

fun List<Track>.filterSafeTracks(): List<Track> {
    return ContentSanitizer.filterSafeTracks(this)
}
