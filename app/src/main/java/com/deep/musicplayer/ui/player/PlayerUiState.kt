package com.deep.musicplayer.ui.player

import com.deep.musicplayer.Track

data class PlayerUiState(
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isLiked: Boolean = false,
    val isDownloaded: Boolean = false,
    val isShuffleOn: Boolean = false,
    val repeatMode: Int = 0,
    val canSkipPrevious: Boolean = true,
    val canSkipNext: Boolean = true
)

interface PlayerActions {
    fun playPause()
    fun next()
    fun prev()
    fun seek(ms: Long)
    fun toggleShuffle()
    fun cycleRepeat()
    fun toggleLike()
    fun download()
    fun addToPlaylist()
    fun openLyrics()
    fun openQueue()
    fun collapse()
}
