package com.deep.musicplayer.ui.components

import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage

@OptIn(UnstableApi::class)
@Composable
fun AppleMusicAnimatedArtwork(
    staticArtworkUrl: String?,
    videoCanvasUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp)
) {
    val context = LocalContext.current
    var isVideoReady by remember(videoCanvasUrl) { mutableStateOf(false) }

    // Crossfade between static cover and animated canvas once the video is actually ready
    val videoAlpha by animateFloatAsState(
        targetValue = if (isVideoReady && !videoCanvasUrl.isNullOrBlank()) 1f else 0f,
        animationSpec = tween(durationMillis = 600),
        label = "canvasCrossfade"
    )

    // Dedicated lightweight, muted video decoder for canvas animations
    val canvasPlayer = remember(videoCanvasUrl) {
        if (videoCanvasUrl.isNullOrBlank()) null
        else {
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(1000, 3000, 500, 1000)
                .build()

            ExoPlayer.Builder(context)
                .setLoadControl(loadControl)
                .build().apply {
                    repeatMode = Player.REPEAT_MODE_ONE // Seamless infinite loop
                    volume = 0f                         // Mute audio completely
                    playWhenReady = isPlaying
                    // Mute and disable audio tracks to avoid consuming audio tracks or battery
                    trackSelectionParameters = trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                        .build()

                    setMediaItem(MediaItem.fromUri(Uri.parse(videoCanvasUrl)))
                    prepare()
                }
        }
    }

    // Sync loop playback state with track playback
    LaunchedEffect(isPlaying, canvasPlayer) {
        canvasPlayer?.playWhenReady = isPlaying
    }

    // Handle first frame ready listener and lifecycle cleanup
    DisposableEffect(canvasPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isVideoReady = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    canvasPlayer?.seekTo(0)
                    canvasPlayer?.play()
                }
            }
        }

        canvasPlayer?.addListener(listener)

        onDispose {
            canvasPlayer?.removeListener(listener)
            canvasPlayer?.release()
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(Color(0xFF1E1E24))
    ) {
        // 1. Static Image Fallback (Shown immediately while the canvas buffers)
        AsyncImage(
            model = staticArtworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Looping Video Surface
        if (!videoCanvasUrl.isNullOrBlank() && canvasPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        canvasPlayer.setVideoTextureView(this)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = videoAlpha }
            )
        }
    }
}
