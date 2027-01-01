package com.deep.musicplayer.ui.player

import androidx.media3.common.MediaItem
import com.deep.musicplayer.YouTubeRepository
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class Song(
    val videoId: String,
    val title: String,
    val artist: String,
    val isVideo: Boolean = true
)

object MusicOnlyPlayback {
    fun showsPicture(videoId: String): Boolean = true
}

data class MusicVideoQualityUi(
    val held: Int? = null,
    val heights: List<Int> = emptyList(),
    val activeHeight: Int? = null
)

object InnerTubeXResolver {
    val sessionGeneration = MutableStateFlow(0)
    fun onVideoRefused() {}

    class VideoStream(
        val url: String,
        val aspect: Float = 16f/9f,
        val heights: List<Int> = listOf(720, 1080),
        val height: Int = 720,
        val profileId: String = "web",
        val headers: Map<String, String> = emptyMap()
    )

    suspend fun extractVideo(videoId: String, cap: Int, skip: Set<String>, ageRestricted: Boolean = false): VideoStream? =
        withContext(Dispatchers.IO) {
            YouTubeRepository.resolveVideoWithNewPipe(videoId, cap)?.let { return@withContext it }

            val resolved = InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = "ANDROID_VR", maxHeight = cap)
                ?: InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER", maxHeight = cap)
                ?: InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = "IOS", maxHeight = cap)
                ?: InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = "WEB", maxHeight = cap)
            if (resolved == null || resolved.url.isBlank()) return@withContext null
            VideoStream(
                url = resolved.url,
                aspect = 16f/9f,
                heights = listOf(360, 480, 720, 1080),
                height = resolved.height.takeIf { it > 0 } ?: cap,
                profileId = resolved.clientName,
                headers = resolved.headers
            )
        }
}

fun MediaItem.toSong(): Song {
    val id = mediaId.removePrefix("yt_").removePrefix("ytid://")
    val title = mediaMetadata.title?.toString().orEmpty()
    val artist = mediaMetadata.artist?.toString().orEmpty()
    return Song(videoId = id, title = title, artist = artist, isVideo = true)
}
