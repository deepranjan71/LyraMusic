package com.deep.musicplayer.ui.applemusic

import com.deep.musicplayer.cleanYouTubeArt

data class NextUp(val trackId: String, val title: String, val art: Any?)

data class NowPlayingUi(
    val trackId: String,
    val title: String,
    val artist: String,
    val art: Any?,
    val isPlaying: Boolean,
    val positionMs: Long = 0L,
    val durationMs: Long,
    val isFavorite: Boolean = false,
    val next: NextUp? = null,
    val sourceSubtitle: String = "Quick picks",
    val positionProvider: () -> Long = { positionMs },
)

data class NowPlayingActions(
    val onPlayPause: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onSeek: (Long) -> Unit = {},
    val onToggleFavorite: () -> Unit = {},
    val onArtistClick: (String) -> Unit = {},
    val onMore: () -> Unit = {},
    val onLyrics: () -> Unit = {},
    val onDevices: () -> Unit = {},
    val onQueue: () -> Unit = {},
    val onEqualizer: () -> Unit = {},
    val onCollapse: () -> Unit = {},
    val onHome: () -> Unit = {},
    val onSearch: () -> Unit = {},
)

/**
 * Ask YouTube Music's image CDN for a bigger square instead of the tiny default.
 */
fun String?.hiRes(px: Int = 1200): String? {
    if (this == null) return null
    return cleanYouTubeArt(this, px) ?: this
}
