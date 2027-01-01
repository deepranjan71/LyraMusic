@file:OptIn(ExperimentalFoundationApi::class, UnstableApi::class)

package com.deep.musicplayer.ui.applemusic

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.AppleMusicSlider
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.MainActivity
import com.deep.musicplayer.PlaybackQualityManager
import com.deep.musicplayer.PlaybackService
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import com.deep.musicplayer.ui.player.LoopingVideoCanvas
import com.deep.musicplayer.ui.player.PlayerVisualMode
import com.deep.musicplayer.ui.player.ResolvedVideoCanvas
import com.deep.musicplayer.ui.player.VideoCanvasResolver
import com.deep.musicplayer.ui.player.VideoScaleMode
import com.deep.musicplayer.ui.player.rememberDynamicPlayerColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FullScreenCanvasPlayer(
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    isSheetVisible: Boolean = true,
    isQueueOpen: Boolean = false,
    queueProgressProvider: () -> Float = { 0f },
    onQueueDrag: (Float) -> Unit = {},
    onQueueDragEnd: (Float) -> Unit = {},
    queueContent: @Composable ColumnScope.() -> Unit = {},
    onDislike: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val playerHaze = remember { HazeState() }
    val bigArt = (ui.art as? String).hiRes(1080) ?: ui.art

    // Instant zero-latency mount on frame 0 when queue opens or is dragging
    val isQueueMounted by remember { derivedStateOf { isQueueOpen || queueProgressProvider() > 0f } }

    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topSafePadding = cutoutTop.coerceAtLeast(24.dp)

    val videoModeEnabled = SettingsManager.isVideoModeEnabled
    val canvasEnabled = SettingsManager.isImmersivePlayerArtwork

    val visualMode = remember(videoModeEnabled, canvasEnabled) {
        when {
            videoModeEnabled -> PlayerVisualMode.VIDEO
            canvasEnabled -> PlayerVisualMode.SPOTIFY_CANVAS
            else -> PlayerVisualMode.ALBUM_ART
        }
    }

    var canvasCandidates by remember(ui.trackId, visualMode) {
        mutableStateOf<List<ResolvedVideoCanvas>>(emptyList())
    }
    var isPlayingFullVideo by remember(ui.trackId, visualMode) { mutableStateOf(false) }
    var canvasStatus by remember(ui.trackId, visualMode) {
        mutableStateOf(
            when (visualMode) {
                PlayerVisualMode.VIDEO -> "Loading Video..."
                PlayerVisualMode.SPOTIFY_CANVAS -> "Spotify Canvas"
                PlayerVisualMode.ALBUM_ART -> "Album Art"
            }
        )
    }
    var showQualityPicker by remember { mutableStateOf(false) }
    var showScaleModePicker by remember { mutableStateOf(false) }
    var showDspSheet by remember { mutableStateOf(false) }
    var videoRefreshNonce by remember(ui.trackId) { mutableIntStateOf(0) }
    var selectedQualityUrl by remember(ui.trackId) { mutableStateOf<String?>(null) }

    val availableVideoQualities = remember(canvasCandidates) {
        canvasCandidates.filter { it.isFullMusicVideo }
    }

    val preferredHeight = SettingsManager.preferredVideoQualityHeight
    val activeVideoQuality = remember(availableVideoQualities, selectedQualityUrl, preferredHeight) {
        if (availableVideoQualities.isEmpty()) return@remember null
        selectedQualityUrl?.let { url ->
            availableVideoQualities.firstOrNull { it.url == url }
        } ?: when (preferredHeight) {
            0 -> availableVideoQualities.firstOrNull { it.isHls }
                ?: availableVideoQualities.firstOrNull { it.qualityHeight <= 1080 }
                ?: availableVideoQualities.first()
            else -> availableVideoQualities.firstOrNull { it.qualityHeight == preferredHeight }
                ?: availableVideoQualities
                    .filter { !it.isHls && it.qualityHeight > 0 }
                    .minByOrNull { Math.abs(it.qualityHeight - preferredHeight) }
                ?: availableVideoQualities.first()
        }
    }

    var bestPartMs by remember(ui.trackId) { mutableLongStateOf(0L) }
    var hapticsEnabled by remember { mutableStateOf(true) }
    var isDisliked by remember(ui.trackId) { mutableStateOf(false) }
    var displayArtist by remember(ui.trackId, ui.artist) { mutableStateOf(ui.artist) }
    var fitToScreen by remember { mutableStateOf(false) }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var landscapeFitMode by remember { mutableStateOf(true) }
    var portraitCleanView by remember { mutableStateOf(false) }

    val activeVideoScaleMode = if (isLandscape) {
        SettingsManager.landscapeVideoScaleMode
    } else {
        SettingsManager.portraitVideoScaleMode
    }

    fun setLandscapeMode(landscape: Boolean) {
        val activity = context.findHostActivity() ?: return
        activity.requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        }
    }

    BackHandler(enabled = isLandscape) {
        setLandscapeMode(false)
    }

    val view = LocalView.current
    DisposableEffect(isLandscape, view) {
        val window = context.findHostActivity()?.window
        if (window != null && isLandscape) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null && isLandscape) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.navigationBars())
                if (!isSheetVisible) {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }
        }
    }

    LaunchedEffect(isSheetVisible) {
        if (!isSheetVisible) {
            val activity = context.findHostActivity()
            if (activity != null && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    LaunchedEffect(videoModeEnabled, isLandscape) {
        if (!videoModeEnabled && isLandscape) {
            setLandscapeMode(false)
        }
    }

    // Lightweight 16x16 artwork sample used as a luminous color-bloom backing inside the feathered glass
    val softBloomRequest = remember(ui.art) {
        ImageRequest.Builder(context)
            .data(ui.art)
            .size(16)
            .crossfade(300)
            .build()
    }

    // Upgrade single-artist YouTube credits (e.g. "Khan" -> "Khan & Noor & Yaani Karnawat")
    LaunchedEffect(ui.trackId) {
        if (ui.trackId.startsWith("yt_") && !ui.artist.contains("&") && !ui.artist.contains(",")) {
            val full = InnerTubeEngine.fetchFullArtistCredits(ui.trackId)
            if (!full.isNullOrBlank() && full.length > displayArtist.length) {
                displayArtist = full
            }
        }
    }

    var syncedLyricsLines by remember(ui.trackId) { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }

    LaunchedEffect(ui.trackId, ui.title, ui.artist) {
        val lines = withContext(Dispatchers.IO) {
            runCatching { LyricsRepository.getSyncedLyrics(ui.title, ui.artist) }.getOrDefault(emptyList())
        }
        syncedLyricsLines = lines.map { it.timestampMs to it.text }
        bestPartMs = withContext(Dispatchers.IO) {
            val trk = QueueManager.currentTrack ?: Track(
                id = ui.trackId,
                title = ui.title,
                artist = ui.artist,
                thumbnailUrl = ui.art?.toString().orEmpty(),
                durationMs = ui.durationMs,
            )
            BestPartCalculator.resolveAndCalculate(trk, lines).startMs
        }
    }

    val hostActivity = remember(context) { context.findHostActivity() as? MainActivity }
    val isInPip = hostActivity?.isInPipMode == true
    val canAutoEnterPip = videoModeEnabled && isPlayingFullVideo && ui.isPlaying && isSheetVisible

    LaunchedEffect(canAutoEnterPip) {
        hostActivity?.updatePipParams(canAutoEnterPip)
    }

    LaunchedEffect(ui.trackId, visualMode, videoRefreshNonce) {
        if (ui.trackId.isBlank() || visualMode == PlayerVisualMode.ALBUM_ART) {
            canvasCandidates = emptyList()
            isPlayingFullVideo = false
            canvasStatus = "Album Art"
            return@LaunchedEffect
        }

        canvasStatus = if (visualMode == PlayerVisualMode.VIDEO) "Loading Video..." else "Finding Canvas..."

        val outcome = VideoCanvasResolver.resolveWithDiagnostics(
            trackId = ui.trackId,
            title = ui.title,
            artist = ui.artist,
            bestPartMs = bestPartMs,
            visualMode = visualMode,
            allowCanvasFallback = canvasEnabled,
        )
        isPlayingFullVideo = outcome.autoVideoModeActive
        canvasCandidates = outcome.candidates
        if (outcome.candidates.isEmpty()) {
            canvasStatus = outcome.debugSummary
        }
    }

    val hasActiveVisualMedia = isPlayingFullVideo ||
        (canvasEnabled && canvasCandidates.any { it.isNativeCanvas || it.url.isNotBlank() })

    LaunchedEffect(hasActiveVisualMedia) {
        if (!hasActiveVisualMedia && portraitCleanView) {
            portraitCleanView = false
        }
    }

    // Derive whether to show the centered sharp rounded-square cover card
    val showCenteredArtCard = !hasActiveVisualMedia && !isLandscape && !isInPip

    val isLightPalette = remember(seed) {
        val chroma = maxOf(seed.red, seed.green, seed.blue) - minOf(seed.red, seed.green, seed.blue)
        chroma > 0.14f && seed.luminance() > 0.55f
    }

        val glassTintTarget = remember(seed, isLightPalette) {
        if (isLightPalette) seed.shade(0.62f, 0.38f) else Color(0xFF0A0A0E)
    }
    val glassTint by animateColorAsState(glassTintTarget, tween(500), label = "canvasGlassTint")

    val primaryInk by animateColorAsState(
        targetValue = if (isLightPalette) Color(0xFF141414) else Color.White,
        animationSpec = tween(400),
        label = "primaryInk",
    )
    val chipFill = if (isLightPalette) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.14f)
    val chipBorder = if (isLightPalette) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.18f)
    val transportSideFill = if (isLightPalette) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.16f)
    val playPillFill by animateColorAsState(
        targetValue = if (isLightPalette) seed.shade(0.42f, 0.72f) else Color.White,
        animationSpec = tween(450),
        label = "playPillFill",
    )
    val playPillIconTint = if (isLightPalette) Color.White else Color.Black

    val density = LocalDensity.current
    var containerHeightPx by remember { mutableFloatStateOf(1f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .pointerInput(ui.trackId) {
                val touchSlop = viewConfiguration.touchSlop
                val velocityThresholdPx = with(density) { 550.dp.toPx() }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var axis = DragAxis.NONE
                    var totalDx = 0f
                    var totalDy = 0f
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break

                        val delta = change.positionChange()
                        totalDx += delta.x
                        totalDy += delta.y
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        // 1. Lock axis once past touchSlop (strict 1.6x bias prevents diagonal leaks)
                        if (axis == DragAxis.NONE) {
                            val absX = abs(totalDx)
                            val absY = abs(totalDy)
                            if (absX > touchSlop || absY > touchSlop) {
                                axis = when {
                                    absY > absX * 1.6f -> DragAxis.VERTICAL
                                    absX > absY * 1.2f -> DragAxis.HORIZONTAL
                                    else -> DragAxis.NONE
                                }
                            }
                        }

                        // 2. Drive 1:1 finger movement on the locked axis
                        when (axis) {
                            DragAxis.VERTICAL -> {
                                change.consume()
                                val deltaFraction = delta.y / containerHeightPx
                                onQueueDrag(deltaFraction)
                            }
                            DragAxis.HORIZONTAL -> {
                                // Only allow song swipe when queue is closed
                                if (queueProgressProvider() < 0.05f) {
                                    change.consume()
                                }
                            }
                            DragAxis.NONE -> Unit
                        }
                    }

                    // 3. On finger release: settle using BOTH position and velocity
                    val velocity = velocityTracker.calculateVelocity()
                    when (axis) {
                        DragAxis.VERTICAL -> {
                            val isUpwardSwipe = totalDy < -40f || velocity.y < -300f
                            val effectiveVelocity = if (isUpwardSwipe) -1500f else if (totalDy > 40f || velocity.y > 300f) 1500f else velocity.y
                            onQueueDragEnd(effectiveVelocity)
                        }
                        DragAxis.HORIZONTAL -> {
                            val skipThresholdPx = with(density) { 90.dp.toPx() }
                            if (totalDx < -skipThresholdPx || velocity.x < -velocityThresholdPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                actions.onNext()
                            } else if (totalDx > skipThresholdPx || velocity.x > velocityThresholdPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                actions.onPrevious()
                            }
                        }
                        DragAxis.NONE -> Unit
                    }
                }
            }
    ) {
        // 1. VISUAL STAGE BACKGROUND (Captured by playerHaze)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(hasActiveVisualMedia) {
                    detectTapGestures {
                        if (hasActiveVisualMedia) {
                            portraitCleanView = !portraitCleanView
                        }
                    }
                }
                .graphicsLayer {
                    val p = queueProgressProvider().coerceIn(0f, 1f)
                    val scale = 1f - (0.055f * p)
                    scaleX = scale
                    scaleY = scale
                }
                .haze(playerHaze)
        ) {
            if (!hasActiveVisualMedia) {
                // 1. Edge-to-edge Fullscreen Artwork (100% height)
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(bigArt)
                        .crossfade(300)
                        .build(),
                    contentDescription = ui.title,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )

                // 2. Seamless Multi-Stop Color Melt (art dissolves into extracted backdrop)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.00f to Color.Black.copy(alpha = 0.55f),
                                    0.28f to Color.Transparent,
                                    0.58f to Color.Black.copy(alpha = 0.30f),
                                    0.82f to Color.Black.copy(alpha = 0.85f),
                                    1.00f to Color.Black
                                )
                            )
                        )
                )
            } else {
                DarkAlbumArtBackdrop(seed = seed)
            }

            // Mount LoopingVideoCanvas only when Video or Spotify Canvas is active
            AnimatedVisibility(
                visible = hasActiveVisualMedia,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.fillMaxSize(),
            ) {
                LoopingVideoCanvas(
                    artworkUrl = bigArt,
                    candidates = canvasCandidates,
                    selectedQuality = if (isPlayingFullVideo) activeVideoQuality else null,
                    isPlaying = ui.isPlaying,
                    isVisible = isSheetVisible,
                    isInPip = isInPip,
                    blurArtwork = videoModeEnabled,
                    audioPositionProvider = ui.positionProvider,
                    scaleMode = when {
                        isInPip -> VideoScaleMode.FIT
                        isPlayingFullVideo -> activeVideoScaleMode
                        else -> VideoScaleMode.FILL
                    },
                    onStatusChanged = { canvasStatus = it },
                    onRequestRefreshStreams = { videoRefreshNonce++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (!isInPip && !isLandscape) {
            AnimatedVisibility(
                visible = !portraitCleanView,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!showCenteredArtCard) {
                        // Soft frosted color-bloom masked cleanly via DstIn (for full-bleed video/canvas)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0.00f to Color.Transparent,
                                            0.50f to Color.Transparent,
                                            0.62f to Color.Black.copy(alpha = 0.25f),
                                            0.76f to Color.Black.copy(alpha = 0.65f),
                                            0.90f to Color.Black.copy(alpha = 0.88f),
                                            1.00f to Color.Black,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                        ) {
                            if (videoModeEnabled) {
                                AsyncImage(
                                    model = softBloomRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(if (isLightPalette) 0.42f else 0.34f),
                                )
                            }
                        }

                        // Smooth smoky glass tint
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.00f to Color.Transparent,
                                        0.48f to Color.Transparent,
                                        0.60f to glassTint.copy(alpha = 0.22f),
                                        0.72f to glassTint.copy(alpha = 0.52f),
                                        0.85f to glassTint.copy(alpha = 0.78f),
                                        1.00f to glassTint.copy(alpha = 0.92f),
                                    )
                                )
                        )
                    }

                    // Top readability vignette
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.32f),
                                    1.0f to Color.Transparent,
                                )
                            )
                    )

                    // PLAYER CHROME LAYER — Top Bar, Middle Stage Artwork, and Lower Controls Stack
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = queueProgressProvider().coerceIn(0f, 1f)
                                alpha = (1f - p * 2.3f).coerceIn(0f, 1f)
                                val scale = 1f - (0.04f * p)
                                scaleX = scale
                                scaleY = scale
                                translationY = p * 24.dp.toPx()
                            }
                    ) {
                        // Top Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = topSafePadding + 10.dp, start = 18.dp, end = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TopCanvasCircleButton(
                                icon = Icons.Rounded.KeyboardArrowDown,
                                description = "Collapse player",
                                haze = playerHaze,
                                onClick = actions.onCollapse,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (videoModeEnabled && (isPlayingFullVideo || availableVideoQualities.isNotEmpty())) {
                                    TopCanvasCircleButton(
                                        icon = Icons.Rounded.Fullscreen,
                                        description = "Full landscape video",
                                        haze = playerHaze,
                                        onClick = { setLandscapeMode(true) },
                                    )
                                }
                                TopCanvasCircleButton(
                                    icon = Icons.Rounded.MoreVert,
                                    description = "More options",
                                    haze = playerHaze,
                                    onClick = actions.onMore,
                                )
                            }
                        }

                        // Middle Stage: Flexible Spacer for edge-to-edge artwork
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )

                        // Lower Controls Pinned
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(bottom = 20.dp),
                        ) {
                            // 1. Bigger Title & Artist
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp),
                            ) {
                                Text(
                                    text = ui.title,
                                    color = primaryInk,
                                    fontSize = 32.sp,
                                    lineHeight = 36.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = (-0.6).sp,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(),
                                )
                                Spacer(Modifier.height(6.dp))
                                val formattedArtist = remember(displayArtist) {
                                    displayArtist.replace(", ", " & ")
                                }
                                Text(
                                    text = formattedArtist,
                                    color = primaryInk.copy(alpha = 0.86f),
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { actions.onArtistClick(displayArtist) },
                                )
                            }

                            Spacer(Modifier.height(18.dp))

                            // Action Pills Row
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                item(key = "like_dislike_split") {
                                    val leftPillShape = RoundedCornerShape(
                                        topStart = 21.dp, bottomStart = 21.dp,
                                        topEnd = 6.dp, bottomEnd = 6.dp
                                    )
                                    val rightPillShape = RoundedCornerShape(
                                        topStart = 6.dp, bottomStart = 6.dp,
                                        topEnd = 21.dp, bottomEnd = 21.dp
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .height(42.dp)
                                                .appGlass(shape = leftPillShape, tier = GlassTier.CHROME, haze = playerHaze, sampleBackdrop = true)
                                                .background(chipFill, leftPillShape)
                                                .border(0.75.dp, chipBorder, leftPillShape)
                                                .clickable {
                                                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    isDisliked = false
                                                    actions.onToggleFavorite()
                                                }
                                                .padding(horizontal = 15.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (ui.isFavorite) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                                contentDescription = "Like",
                                                tint = primaryInk,
                                                modifier = Modifier.size(19.dp),
                                            )
                                            Text(
                                                text = if (ui.isFavorite) "Liked" else "Like",
                                                color = primaryInk,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .height(42.dp)
                                                .appGlass(shape = rightPillShape, tier = GlassTier.CHROME, haze = playerHaze, sampleBackdrop = true)
                                                .background(chipFill, rightPillShape)
                                                .border(0.75.dp, chipBorder, rightPillShape)
                                                .clickable {
                                                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    isDisliked = !isDisliked
                                                    onDislike()
                                                }
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                                                contentDescription = "Dislike",
                                                tint = primaryInk,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }

                                item(key = "chip_video") {
                                    CanvasActionPill(
                                        icon = if (videoModeEnabled) Icons.Rounded.OndemandVideo else Icons.Rounded.PlayCircleOutline,
                                        label = if (videoModeEnabled) {
                                            canvasStatus.ifBlank { if (isPlayingFullVideo) "Video Active" else "Video ON" }
                                        } else {
                                            "Video OFF"
                                        },
                                        ink = if (videoModeEnabled) Color.Black else primaryInk,
                                        fill = if (videoModeEnabled) Color.White else chipFill,
                                        border = if (videoModeEnabled) Color.White else chipBorder,
                                        haze = playerHaze,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            SettingsManager.toggleVideoMode(!videoModeEnabled)
                                        },
                                    )
                                }

                                item(key = "chip_lyrics") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.Lyrics,
                                        label = "Lyrics",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = actions.onLyrics,
                                    )
                                }

                                item(key = "chip_queue") {
                                    CanvasActionPill(
                                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                        label = "Queue",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = actions.onQueue,
                                    )
                                }

                                item(key = "chip_best_part") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.AutoAwesome,
                                        label = "Best Part",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = { actions.onSeek(if (bestPartMs > 0L) bestPartMs else 30_000L) },
                                    )
                                }

                                item(key = "chip_audio_dsp") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.Tune,
                                        label = "Audio DSP",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = { showDspSheet = true },
                                    )
                                }

                                item(key = "chip_eq") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.GraphicEq,
                                        label = "EQ",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = actions.onEqualizer,
                                    )
                                }

                                item(key = "chip_output") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.Speaker,
                                        label = "Output",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = {
                                            val intent = Intent("com.android.settings.panel.action.MEDIA_OUTPUT").apply {
                                                putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)
                                            }
                                            runCatching { context.startActivity(intent) }
                                        },
                                    )
                                }

                                item(key = "chip_canvas") {
                                    CanvasActionPill(
                                        icon = if (canvasEnabled) Icons.Rounded.Movie else Icons.Rounded.Image,
                                        label = when {
                                            videoModeEnabled && isPlayingFullVideo -> "Video Active"
                                            canvasEnabled -> if (canvasStatus.contains("Canvas", ignoreCase = true)) canvasStatus else "Canvas On"
                                            else -> "Canvas Off"
                                        },
                                        ink = primaryInk,
                                        fill = if (canvasEnabled && !videoModeEnabled) chipFill else chipFill.copy(alpha = 0.08f),
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            SettingsManager.toggleImmersivePlayerArtwork(!canvasEnabled)
                                        },
                                    )
                                }

                                if (isPlayingFullVideo) {
                                    item(key = "chip_video_scale") {
                                        CanvasActionPill(
                                            icon = Icons.Rounded.AspectRatio,
                                            label = activeVideoScaleMode.shortLabel,
                                            ink = primaryInk,
                                            fill = chipFill,
                                            border = chipBorder,
                                            haze = playerHaze,
                                            onClick = { showScaleModePicker = true },
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(16.dp))

                            CanvasScrubberBlock(
                                trackId = ui.trackId,
                                positionProvider = ui.positionProvider,
                                durationMs = ui.durationMs,
                                activeTrackColor = if (isLightPalette) playPillFill else Color.White,
                                inactiveTrackColor = primaryInk.copy(alpha = 0.24f),
                                ink = primaryInk,
                                codecFill = chipFill,
                                onSeek = actions.onSeek,
                                modifier = Modifier.padding(horizontal = 22.dp),
                            )

                            Spacer(Modifier.height(18.dp))

                            // 3. Taller Stadium Transport Pills with Larger Icons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(74.dp)
                                        .appGlass(shape = CircleShape, tier = GlassTier.CHROME, haze = playerHaze, sampleBackdrop = true)
                                        .background(transportSideFill, CircleShape)
                                        .border(0.75.dp, chipBorder, CircleShape)
                                        .bouncyClick {
                                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            actions.onPrevious()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastRewind,
                                        contentDescription = "Previous",
                                        tint = primaryInk,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1.22f)
                                        .height(74.dp)
                                        .clip(CircleShape)
                                        .background(playPillFill)
                                        .bouncyClick {
                                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            actions.onPlayPause()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (ui.isPlaying) "Pause" else "Play",
                                        tint = playPillIconTint,
                                        modifier = Modifier.size(44.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(74.dp)
                                        .appGlass(shape = CircleShape, tier = GlassTier.CHROME, haze = playerHaze, sampleBackdrop = true)
                                        .background(transportSideFill, CircleShape)
                                        .border(0.75.dp, chipBorder, CircleShape)
                                        .bouncyClick {
                                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            actions.onNext()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastForward,
                                        contentDescription = "Next",
                                        tint = primaryInk,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isInPip && isLandscape) {
            LandscapeVideoHud(
                title = ui.title,
                artist = displayArtist,
                durationMs = ui.durationMs,
                positionProvider = ui.positionProvider,
                isPlaying = ui.isPlaying,
                onPlayPauseClick = actions.onPlayPause,
                onNextClick = actions.onNext,
                onPrevClick = actions.onPrevious,
                onSeek = actions.onSeek,
                onCloseClick = { setLandscapeMode(false) },
                scaleMode = activeVideoScaleMode,
                onScaleModeClick = { showScaleModePicker = true },
                qualityLabel = if (videoModeEnabled && availableVideoQualities.isNotEmpty()) (activeVideoQuality?.qualityLabel ?: "Quality") else null,
                onQualityClick = { showQualityPicker = true },
                syncedLines = syncedLyricsLines,
                onSetPlaybackSpeed = { speed ->
                    SettingsManager.updatePlaybackParameters(speed, SettingsManager.playbackPitch)
                }
            )
        }

        if (showQualityPicker && availableVideoQualities.isNotEmpty()) {
            VideoQualityPickerOverlay(
                qualities = availableVideoQualities,
                activeQuality = activeVideoQuality,
                onSelectQuality = { chosen ->
                    selectedQualityUrl = chosen.url
                    SettingsManager.updatePreferredVideoQualityHeight(if (chosen.isHls) 0 else chosen.qualityHeight)
                },
                onDismiss = { showQualityPicker = false },
            )
        }

        if (showScaleModePicker && isPlayingFullVideo) {
            VideoScaleModePickerOverlay(
                activeMode = activeVideoScaleMode,
                onSelectMode = { chosen ->
                    SettingsManager.setVideoScaleMode(isLandscape = isLandscape, mode = chosen)
                },
                onDismiss = { showScaleModePicker = false },
            )
        }

        if (showDspSheet) {
            AudioDspAndCacheSheet(
                accent = seed,
                onApplyDspLive = {
                    @Suppress("OPT_IN_USAGE")
                    PlaybackService.applyLiveAudioDsp()
                },
                onOpenEqualizer = actions.onEqualizer,
                onDismiss = { showDspSheet = false },
            )
        }

        // 5. LIQUID GLASS QUEUE OVERLAY
        if (isQueueMounted) {
            LiquidGlassQueueOverlay(
                ui = ui,
                displayArtist = displayArtist,
                seed = seed,
                haze = playerHaze,
                topSafePadding = topSafePadding,
                progressProvider = queueProgressProvider,
                onDragFraction = onQueueDrag,
                onDragEnd = onQueueDragEnd,
                onPlayPause = actions.onPlayPause,
                onClose = actions.onQueue,
                queueContent = {
                    Column { queueContent() }
                },
            )
        }
    }
}

@Composable
private fun DarkAlbumArtBackdrop(
    seed: Color,
    modifier: Modifier = Modifier,
) {
    val topGlow = remember(seed) { seed.shade(0.28f, 0.34f) }
    val midTone = remember(seed) { seed.shade(0.11f, 0.18f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.00f to topGlow,
                    0.38f to midTone,
                    0.74f to Color(0xFF07070A),
                    1.00f to Color.Black,
                )
            )
    ) {
        // Subtle radial color lift behind the centered cover art
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        0.0f to seed.copy(alpha = 0.24f),
                        0.55f to seed.copy(alpha = 0.06f),
                        1.0f to Color.Transparent,
                    )
                )
        )
    }
}

@Composable
private fun CenteredSharpArtworkCard(
    artworkUrl: Any?,
    contentDescription: String,
    seed: Color,
    isPlaying: Boolean,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val cardShape = RoundedCornerShape(24.dp)

    // Kept unkeyed on trackId so the throw-out -> spring-in transition finishes cleanly when the track swaps
    val offsetX = remember { Animatable(0f) }
    val cardAlpha = remember { Animatable(1f) }
    var cardWidthPx by remember { mutableFloatStateOf(900f) }
    var isCommittingSkip by remember { mutableStateOf(false) }

    val latestOnNext by rememberUpdatedState(onSwipeNext)
    val latestOnPrev by rememberUpdatedState(onSwipePrevious)

    // Apple Music-inspired play/pause spring scale on GPU layer
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.87f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 320f,
            visibilityThreshold = 0.001f,
        ),
        label = "centeredArtPlayScale",
    )

    val sharpRequest = remember(artworkUrl) {
        ImageRequest.Builder(context)
            .data(artworkUrl)
            .crossfade(220)
            .build()
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle directional glass skip badges peeking behind the artwork as you pull
        SwipeSkipEdgeBadge(
            icon = Icons.Rounded.SkipPrevious,
            isRightEdge = false,
            progressProvider = {
                val w = cardWidthPx.coerceAtLeast(1f)
                (offsetX.value / (w * 0.28f)).coerceIn(0f, 1.15f)
            },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp),
        )

        SwipeSkipEdgeBadge(
            icon = Icons.Rounded.SkipNext,
            isRightEdge = true,
            progressProvider = {
                val w = cardWidthPx.coerceAtLeast(1f)
                (-offsetX.value / (w * 0.28f)).coerceIn(0f, 1.15f)
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
        )

        val artSizeDp = (LocalConfiguration.current.screenWidthDp.dp - 36.dp).coerceIn(280.dp, 356.dp)

        // Swipable Sharp Cover Card
        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .widthIn(max = artSizeDp)
                .aspectRatio(1f)
                .onSizeChanged { if (it.width > 0) cardWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    val tracker = VelocityTracker()
                    var crossedThreshold = false

                    detectHorizontalDragGestures(
                        onDragStart = {
                            if (isCommittingSkip) return@detectHorizontalDragGestures
                            tracker.resetTracking()
                            crossedThreshold = false
                            scope.launch {
                                offsetX.stop()
                                cardAlpha.snapTo(1f)
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (isCommittingSkip) return@detectHorizontalDragGestures
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)

                            val w = cardWidthPx.coerceAtLeast(1f)
                            // Gentle rubber-band resistance past 42% card width
                            val resistance = if (abs(offsetX.value) > w * 0.42f) 0.45f else 1f
                            val nextX = (offsetX.value + dragAmount * resistance)
                                .coerceIn(-w * 0.78f, w * 0.78f)

                            val nowCrossed = abs(nextX) >= w * 0.26f
                            if (nowCrossed && !crossedThreshold) {
                                crossedThreshold = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (!nowCrossed && crossedThreshold) {
                                crossedThreshold = false
                            }

                            scope.launch { offsetX.snapTo(nextX) }
                        },
                        onDragEnd = {
                            if (isCommittingSkip) return@detectHorizontalDragGestures
                            val vx = tracker.calculateVelocity().x
                            val w = cardWidthPx.coerceAtLeast(1f)
                            val distThreshold = w * 0.26f
                            val velThreshold = 850f

                            val goNext = offsetX.value < -distThreshold ||
                                (vx < -velThreshold && offsetX.value < -w * 0.08f)
                            val goPrev = offsetX.value > distThreshold ||
                                (vx > velThreshold && offsetX.value > w * 0.08f)

                            if (goNext || goPrev) {
                                val exitDir = if (goNext) -1f else 1f
                                scope.launch {
                                    isCommittingSkip = true
                                    try {
                                        // 1. Throw current cover off-screen smoothly
                                        val fadeOutJob = launch {
                                            cardAlpha.animateTo(0f, tween(135, easing = FastOutLinearInEasing))
                                        }
                                        offsetX.animateTo(
                                            targetValue = exitDir * w * 1.12f,
                                            animationSpec = tween(145, easing = FastOutLinearInEasing),
                                        )
                                        fadeOutJob.join()

                                        // 2. Trigger skip while off-screen
                                        if (goNext) latestOnNext() else latestOnPrev()

                                        // 3. Stage incoming cover slightly from the opposite side and spring to center
                                        offsetX.snapTo(-exitDir * w * 0.36f)
                                        val fadeInJob = launch {
                                            cardAlpha.animateTo(1f, tween(200))
                                        }
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.80f,
                                                stiffness = 340f,
                                                visibilityThreshold = 0.5f,
                                            ),
                                        )
                                        fadeInJob.join()
                                    } finally {
                                        isCommittingSkip = false
                                    }
                                }
                            } else {
                                // Elastic snap back to center on cancelled swipe
                                scope.launch {
                                    cardAlpha.snapTo(1f)
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.72f,
                                            stiffness = 420f,
                                            visibilityThreshold = 0.5f,
                                        ),
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            if (isCommittingSkip) return@detectHorizontalDragGestures
                            scope.launch {
                                cardAlpha.snapTo(1f)
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = 420f,
                                    ),
                                )
                            }
                        },
                    )
                }
                .graphicsLayer {
                    val w = cardWidthPx.coerceAtLeast(1f)
                    val dragFraction = (offsetX.value / w).coerceIn(-1.2f, 1.2f)
                    val dragScale = 1f - (abs(dragFraction) * 0.065f).coerceAtMost(0.08f)

                    translationX = offsetX.value
                    rotationZ = dragFraction * 5.2f
                    scaleX = playScale * dragScale
                    scaleY = playScale * dragScale
                    alpha = (cardAlpha.value * (1f - (abs(dragFraction) * 0.28f))).coerceIn(0f, 1f)
                }
                .shadow(
                    elevation = if (isPlaying) 28.dp else 14.dp,
                    shape = cardShape,
                    ambientColor = seed.copy(alpha = 0.55f),
                    spotColor = Color.Black.copy(alpha = 0.85f),
                )
                .clip(cardShape)
                .background(Color(0xFF141418))
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.06f),
                        )
                    ),
                    shape = cardShape,
                ),
        ) {
            AsyncImage(
                model = sharpRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SwipeSkipEdgeBadge(
    icon: ImageVector,
    isRightEdge: Boolean,
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .graphicsLayer {
                val p = progressProvider()
                val armed = p >= 1f
                alpha = ((p - 0.12f) / 0.88f).coerceIn(0f, 1f)
                val s = if (armed) 1.08f else (0.72f + 0.28f * p.coerceIn(0f, 1f))
                scaleX = s
                scaleY = s
                translationX = (if (isRightEdge) 10.dp.toPx() else -10.dp.toPx()) * (1f - p.coerceIn(0f, 1f))
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .border(0.8.dp, Color.White.copy(alpha = 0.34f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = if (isRightEdge) "Next track" else "Previous track",
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TopCanvasCircleButton(
    icon: ImageVector,
    description: String,
    haze: HazeState,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .appGlass(shape = CircleShape, tier = GlassTier.CHROME, haze = haze, sampleBackdrop = false)
            .background(Color.Black.copy(alpha = 0.24f), CircleShape)
            .border(0.85.dp, Color.White.copy(alpha = 0.30f), CircleShape)
            .bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(25.dp),
        )
    }
}

@Composable
private fun CanvasActionPill(
    icon: ImageVector,
    label: String,
    ink: Color,
    fill: Color,
    border: Color,
    haze: HazeState,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(42.dp)
            .appGlass(shape = CircleShape, tier = GlassTier.CHROME, haze = haze, sampleBackdrop = true)
            .background(fill, CircleShape)
            .border(0.75.dp, border, CircleShape)
            .bouncyClick(onClick)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = ink, modifier = Modifier.size(16.dp))
        Text(text = label, color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun CanvasScrubberBlock(
    trackId: String,
    positionProvider: () -> Long,
    durationMs: Long,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    ink: Color,
    codecFill: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxDurationLong = durationMs.coerceAtLeast(0L)
    val safeDuration = maxDurationLong.coerceAtLeast(1L).toFloat()
    val currentPosMs = positionProvider().coerceIn(0L, maxDurationLong)
    val codecLabel = remember(PlaybackQualityManager.currentBitrateText) {
        val raw = PlaybackQualityManager.currentBitrateText
        when {
            raw.contains("OPUS", ignoreCase = true) -> "OPUS"
            raw.contains("FLAC", ignoreCase = true) -> "FLAC"
            raw.contains("MP3", ignoreCase = true) -> "MP3"
            else -> "AAC"
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        AppleMusicSlider(
            currentValue = currentPosMs.toFloat().coerceIn(0f, safeDuration),
            totalValue = safeDuration,
            onSeek = { targetMs -> onSeek(targetMs.toLong().coerceIn(0L, maxDurationLong)) },
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp),
            activeColor = activeTrackColor,
            inactiveColor = inactiveTrackColor,
        )

        Spacer(Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatCanvasTime(currentPosMs),
                color = ink.copy(alpha = 0.88f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(codecFill)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.HighQuality,
                    contentDescription = null,
                    tint = ink.copy(alpha = 0.90f),
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = codecLabel,
                    color = ink.copy(alpha = 0.92f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    text = "-" + formatCanvasTime((durationMs - currentPosMs).coerceAtLeast(0L)),
                    color = ink.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun formatCanvasTime(ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
}

fun Context.findHostActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

private enum class DragAxis { NONE, HORIZONTAL, VERTICAL }
