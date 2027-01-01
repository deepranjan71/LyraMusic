package com.deep.musicplayer.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.MainActivity
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

enum class VideoScaleMode(
    val shortLabel: String,
    val title: String,
    val subtitle: String,
) {
    FIT("Fit", "Original (Fit)", "Full video frame with zero crop or skew"),
    FILL("Fill", "Zoom to Fill", "Fills screen cleanly with true aspect ratio"),
    CINEMA_ZOOM("Zoom", "Cinema Zoom (1.3×)", "Removes baked-in black bars on widescreen MVs"),
    RATIO_16_9("16:9", "16:9 Widescreen", "Locks frame to 16:9 proportion"),
    RATIO_4_3("4:3", "4:3 Classic", "Locks frame to 4:3 proportion"),
    STRETCH("Stretch", "Stretch to Screen", "Stretches video to exact screen edges"),
}

@OptIn(UnstableApi::class)
@Composable
fun LoopingVideoCanvas(
    artworkUrl: Any?,
    candidates: List<ResolvedVideoCanvas>,
    selectedQuality: ResolvedVideoCanvas? = null,
    isPlaying: Boolean,
    isVisible: Boolean,
    isInPip: Boolean = false,
    blurArtwork: Boolean = false,
    audioPositionProvider: () -> Long = { 0L },
    scaleMode: VideoScaleMode = VideoScaleMode.FILL,
    onStatusChanged: (String) -> Unit = {},
    onRequestRefreshStreams: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppForeground by remember { mutableStateOf(true) }

    val hostActivity = remember(context) { context.findHostActivity() as? MainActivity }
    val isActivityPip = isInPip || hostActivity?.isInPipMode == true || (hostActivity?.isInPictureInPictureMode == true)

    var candidateIndex by remember(candidates, selectedQuality?.url) { mutableIntStateOf(0) }
    var refreshTriggeredForUrl by remember(candidates, selectedQuality?.url) { mutableStateOf<String?>(null) }

    val orderedCandidates = remember(candidates, selectedQuality) {
        if (selectedQuality != null) {
            listOf(selectedQuality) + candidates.filter { it.url != selectedQuality.url }
        } else {
            candidates
        }
    }
    val activeCanvas = orderedCandidates.getOrNull(candidateIndex)
    var firstFrameReady by remember(activeCanvas?.url) { mutableStateOf(false) }

    // Smoothly animate blur ON when Video is enabled, and cleanly to 0.dp (sharp) when disabled
    val artworkBlurRadius by animateDpAsState(
        targetValue = if (blurArtwork) 28.dp else 0.dp,
        animationSpec = tween(durationMillis = 280),
        label = "artworkBlurRadius",
    )
    // Subtle dark veil only while blurred behind video so letterboxed MVs stand out cleanly
    val blurredDimAlpha by animateFloatAsState(
        targetValue = if (blurArtwork) 0.36f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "blurredDimAlpha",
    )

    val useLegacyLowResBlur = blurArtwork && Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val artworkRequest = remember(artworkUrl, useLegacyLowResBlur) {
        ImageRequest.Builder(context)
            .data(artworkUrl)
            .apply {
                if (useLegacyLowResBlur) size(32)
            }
            .crossfade(220)
            .build()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isAppForeground = true
                Lifecycle.Event.ON_PAUSE -> isAppForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldPlayVideo = activeCanvas != null && isPlaying && isVisible && (isAppForeground || isActivityPip)

    val videoAlpha by animateFloatAsState(
        targetValue = if (firstFrameReady && activeCanvas != null) 1f else 0f,
        animationSpec = tween(380),
        label = "canvasVideoFade",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // 1. Background Album Art: Sharp when Video is OFF, softly blurred when Video is ON
        AsyncImage(
            model = artworkRequest,
            contentDescription = "Album artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (artworkBlurRadius > 0.dp) {
                        Modifier.blur(
                            radius = artworkBlurRadius,
                            edgeTreatment = BlurredEdgeTreatment.Rectangle,
                        )
                    } else {
                        Modifier
                    }
                ),
        )

        if (blurredDimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = blurredDimAlpha)),
            )
        }

        // 2. Fresh TextureView + Dedicated Muted ExoPlayer
        if (activeCanvas != null) {
            key(activeCanvas.url) {
                val isHlsStream = activeCanvas.isHls || activeCanvas.url.contains(".m3u8", ignoreCase = true)
                val exoPlayer = remember(activeCanvas.url) {
                    val explicitUa = activeCanvas.headers["User-Agent"]
                    val extraHeaders = activeCanvas.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

                    val baseHttpFactory = DefaultHttpDataSource.Factory()
                        .setAllowCrossProtocolRedirects(true)
                        .setConnectTimeoutMs(8_000)
                        .setReadTimeoutMs(10_000)
                        .apply {
                            if (!explicitUa.isNullOrBlank()) {
                                setUserAgent(explicitUa)
                            }
                            if (extraHeaders.isNotEmpty()) {
                                setDefaultRequestProperties(extraHeaders)
                            }
                        }

                    val refreshId = activeCanvas.videoId ?: candidates.firstOrNull { !it.videoId.isNullOrBlank() }?.videoId
                    val httpFactory = DataSource.Factory {
                        if (activeCanvas.isNativeCanvas || isHlsStream) {
                            baseHttpFactory.createDataSource()
                        } else {
                            ChunkedRangeDataSource(
                                upstream = baseHttpFactory.createDataSource(),
                                chunkSize = ChunkedRangeDataSource.DEFAULT_CHUNK_SIZE_BYTES,
                                onRefreshStream = if (!refreshId.isNullOrBlank()) { failedUrl ->
                                    val targetItag = runCatching { Uri.parse(failedUrl).getQueryParameter("itag") }.getOrNull()
                                    runBlocking(Dispatchers.IO) {
                                        val cands = InnerTubeEngine.resolveVideoDetailsWithKind(refreshId)
                                            ?.streams
                                            .orEmpty()
                                            .filterNot { it.url.contains(".m3u8", ignoreCase = true) }

                                        val exact = if (!targetItag.isNullOrBlank()) {
                                            cands.firstOrNull {
                                                runCatching { Uri.parse(it.url).getQueryParameter("itag") }.getOrNull() == targetItag
                                            }
                                        } else {
                                            cands.firstOrNull()
                                        }
                                        exact?.let { RefreshedVideoStream(url = it.url, headers = it.headers) }
                                    }
                                } else null
                            )
                        }
                    }

                    val videoLoadControl = DefaultLoadControl.Builder()
                        .setBufferDurationsMs(
                            /* minBufferMs = */ 20_000,
                            /* maxBufferMs = */ 45_000,
                            /* bufferForPlaybackMs = */ 1_500,
                            /* bufferForPlaybackAfterRebufferMs = */ 3_000,
                        )
                        .build()

                    ExoPlayer.Builder(context)
                        .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
                        .setLoadControl(videoLoadControl)
                        .build()
                        .apply {
                            setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
                            volume = 0f
                            trackSelectionParameters = trackSelectionParameters
                                .buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                                .build()
                            repeatMode = if (activeCanvas.isFullMusicVideo) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
                            videoScalingMode = C.VIDEO_SCALING_MODE_DEFAULT
                            val mediaItem = MediaItem.Builder()
                                .setUri(activeCanvas.url)
                                .apply {
                                    if (isHlsStream) setMimeType(MimeTypes.APPLICATION_M3U8)
                                }
                                .build()
                            setMediaItem(mediaItem)
                        }
                }

                // Registered first so Compose disposes it last (after removeListener & clearVideoTextureView).
                DisposableEffect(exoPlayer) {
                    onDispose {
                        runCatching {
                            exoPlayer.stop()
                            exoPlayer.clearVideoSurface()
                            exoPlayer.release()
                        }
                    }
                }

                val latestPlayer by rememberUpdatedState(exoPlayer)
                val latestScaleMode by rememberUpdatedState(scaleMode)
                var boundTextureView by remember { mutableStateOf<TextureView?>(null) }
                var initialAudioSynced by remember(activeCanvas.url) { mutableStateOf(false) }

                DisposableEffect(exoPlayer, boundTextureView) {
                    val tv = boundTextureView
                    if (tv != null) {
                        exoPlayer.setVideoTextureView(tv)
                        applyVideoMatrix(tv, exoPlayer.videoSize, latestScaleMode)
                    }
                    onDispose {
                        if (tv != null) {
                            exoPlayer.clearVideoTextureView(tv)
                        }
                    }
                }

                LaunchedEffect(scaleMode, boundTextureView, exoPlayer) {
                    val tv = boundTextureView ?: return@LaunchedEffect
                    applyVideoMatrix(tv, exoPlayer.videoSize, scaleMode)
                }

                DisposableEffect(exoPlayer, activeCanvas.url) {
                    onStatusChanged("Buffering ${activeCanvas.sourceLabel}")
                    val listener = object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY &&
                                activeCanvas.isFullMusicVideo &&
                                !initialAudioSynced
                            ) {
                                initialAudioSynced = true
                                val target = audioPositionProvider()
                                val dur = exoPlayer.duration
                                if (target > 2_000L && dur != C.TIME_UNSET && target < dur - 1_500L) {
                                    exoPlayer.seekTo(target)
                                }
                            }
                        }

                        override fun onRenderedFirstFrame() {
                            firstFrameReady = true
                            onStatusChanged(activeCanvas.sourceLabel)
                            boundTextureView?.let { tv ->
                                applyVideoMatrix(tv, latestPlayer.videoSize, latestScaleMode)
                            }
                        }

                        override fun onVideoSizeChanged(videoSize: VideoSize) {
                            boundTextureView?.let { tv ->
                                if (videoSize.width > 0 && videoSize.height > 0) {
                                    applyVideoMatrix(tv, videoSize, latestScaleMode)
                                }
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            val httpCause = generateSequence<Throwable>(error) { it.cause }
                                .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
                                .firstOrNull()
                            val detail = httpCause?.let { "HTTP ${it.responseCode}" } ?: error.errorCodeName
                            Log.w("LoopingVideoCanvas", "Video error on ${activeCanvas.sourceLabel}: $detail")

                            if ((httpCause?.responseCode == 403 || httpCause?.responseCode == 410) &&
                                refreshTriggeredForUrl != activeCanvas.url &&
                                onRequestRefreshStreams != null
                            ) {
                                refreshTriggeredForUrl = activeCanvas.url
                                onStatusChanged("Refreshing...")
                                onRequestRefreshStreams()
                                return
                            }

                            firstFrameReady = false
                            if (candidateIndex + 1 < orderedCandidates.size) {
                                onStatusChanged("Switching...")
                                candidateIndex += 1
                            } else {
                                onStatusChanged("Video: $detail")
                            }
                        }
                    }

                    exoPlayer.addListener(listener)
                    onDispose {
                        exoPlayer.removeListener(listener)
                    }
                }

                val playbackSpeed = SettingsManager.playbackSpeed
                val playbackPitch = SettingsManager.playbackPitch
                LaunchedEffect(exoPlayer, playbackSpeed, playbackPitch) {
                    exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed, playbackPitch)
                }

                LaunchedEffect(exoPlayer, shouldPlayVideo) {
                    Log.d("VideoDebug", "State -> url=${activeCanvas.url.take(60)} shouldPlay=$shouldPlayVideo state=${exoPlayer.playbackState}")
                    exoPlayer.playWhenReady = shouldPlayVideo
                    if (shouldPlayVideo && (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playbackState == Player.STATE_ENDED)) {
                        exoPlayer.prepare()
                    }
                }

                // Loop 14-second highlight slice for full YouTube music videos OR Sync full Music Video
                LaunchedEffect(exoPlayer, activeCanvas.url, activeCanvas.isFullMusicVideo, shouldPlayVideo) {
                    if (activeCanvas.isNativeCanvas || !shouldPlayVideo) return@LaunchedEffect

                    if (activeCanvas.isFullMusicVideo) {
                        var lastSeekMs = 0L
                        while (true) {
                            val isReady = exoPlayer.playbackState == Player.STATE_READY
                            val dur = exoPlayer.duration
                            val now = System.currentTimeMillis()

                            if (isReady && exoPlayer.isPlaying && dur != C.TIME_UNSET && (now - lastSeekMs) > 1_200L) {
                                val audioPos = audioPositionProvider()
                                if (audioPos in 0L..(dur - 1_000L)) {
                                    val drift = Math.abs(exoPlayer.currentPosition - audioPos)
                                    if (drift > 450L) {
                                        exoPlayer.seekTo(audioPos)
                                        lastSeekMs = now
                                    }
                                }
                            }
                            delay(300L)
                        }
                    } else {
                        var sought = false
                        while (true) {
                            val dur = exoPlayer.duration
                            if (dur != C.TIME_UNSET && dur > 20_000L) {
                                val start = when {
                                    activeCanvas.loopStartMs in 5_000L..(dur - 15_000L) -> activeCanvas.loopStartMs
                                    else -> (dur * 0.25).toLong().coerceAtLeast(12_000L)
                                }
                                val end = (start + activeCanvas.loopDurationMs).coerceAtMost(dur - 2_000L)
                                if (!sought) {
                                    sought = true
                                    exoPlayer.seekTo(start)
                                } else if (exoPlayer.currentPosition >= end || exoPlayer.currentPosition < start - 2_000L) {
                                    exoPlayer.seekTo(start)
                                }
                            }
                            delay(400L)
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = false
                            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                                applyVideoMatrix(v as TextureView, latestPlayer.videoSize, latestScaleMode)
                            }
                            boundTextureView = this
                        }
                    },
                    update = { tv ->
                        if (boundTextureView !== tv) boundTextureView = tv
                        applyVideoMatrix(tv, latestPlayer.videoSize, latestScaleMode)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = videoAlpha },
                )
            }
        }
    }
}

private fun applyVideoMatrix(
    view: TextureView,
    videoSize: VideoSize,
    mode: VideoScaleMode,
) {
    val viewW = view.width.toFloat()
    val viewH = view.height.toFloat()
    if (viewW <= 0f || viewH <= 0f) return

    if (mode == VideoScaleMode.STRETCH) {
        view.setTransform(Matrix())
        view.invalidate()
        return
    }

    if (videoSize.width <= 0 || videoSize.height <= 0) return

    val pixelRatio = videoSize.pixelWidthHeightRatio.takeIf { it.isFinite() && it > 0f } ?: 1f
    val naturalRatio = if (videoSize.unappliedRotationDegrees % 180 != 0) {
        videoSize.height.toFloat() / (videoSize.width.toFloat() * pixelRatio)
    } else {
        (videoSize.width.toFloat() * pixelRatio) / videoSize.height.toFloat()
    }
    if (!naturalRatio.isFinite() || naturalRatio <= 0f) return

    val viewRatio = viewW / viewH
    var scaleX = 1f
    var scaleY = 1f

    fun fitRatio(targetRatio: Float) {
        if (targetRatio > viewRatio) {
            scaleX = 1f
            scaleY = viewRatio / targetRatio
        } else {
            scaleX = targetRatio / viewRatio
            scaleY = 1f
        }
    }

    when (mode) {
        VideoScaleMode.FIT -> fitRatio(naturalRatio)

        VideoScaleMode.FILL -> {
            if (naturalRatio > viewRatio) {
                scaleX = naturalRatio / viewRatio
                scaleY = 1f
            } else {
                scaleX = 1f
                scaleY = viewRatio / naturalRatio
            }
        }

        VideoScaleMode.CINEMA_ZOOM -> {
            fitRatio(naturalRatio)
            scaleX *= 1.32f
            scaleY *= 1.32f
        }

        VideoScaleMode.RATIO_16_9 -> fitRatio(16f / 9f)
        VideoScaleMode.RATIO_4_3 -> fitRatio(4f / 3f)
        VideoScaleMode.STRETCH -> Unit
    }

    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
    }
    view.setTransform(matrix)
    view.invalidate()
}

private fun Context.findHostActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
