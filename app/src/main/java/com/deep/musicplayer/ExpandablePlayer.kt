@file:OptIn(UnstableApi::class)
package com.deep.musicplayer

import com.deep.musicplayer.ui.player.ApplePlayer
import com.deep.musicplayer.ui.player.MusicVideoEngine
import com.deep.musicplayer.ui.component.PlayingIndicatorBox
import com.deep.musicplayer.ui.applemusic.UnfoldedBarHeight

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.Keep
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.ui.lyrics.LyricsScreen
import com.deep.musicplayer.ui.theme.SpatialFlowColors
import com.deep.musicplayer.ui.theme.SquircleShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

import androidx.compose.animation.core.Spring
import com.deep.musicplayer.ui.components.AmbientBackground
import com.deep.musicplayer.ui.player.NowPlaying
import com.deep.musicplayer.ui.player.PlayerActions
import com.deep.musicplayer.ui.player.PlayerUiState

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.media3.common.util.UnstableApi
import com.deep.musicplayer.ui.applemusic.DockGap
import com.deep.musicplayer.ui.applemusic.FoldedBarHeight
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.FoldReserve
import com.deep.musicplayer.ui.applemusic.TabBarContainerHeight
import com.deep.musicplayer.ui.applemusic.TabBarHorizontalInset
import com.deep.musicplayer.ui.applemusic.TabBarVerticalInset
import com.deep.musicplayer.ui.applemusic.NextUp
import com.deep.musicplayer.ui.applemusic.NowPlayingActions
import com.deep.musicplayer.ui.applemusic.NowPlayingScreen
import com.deep.musicplayer.ui.applemusic.NowPlayingUi
import com.deep.musicplayer.ui.player.PlayerStyle
import com.deep.musicplayer.ui.applemusic.hiRes
import com.deep.musicplayer.ui.applemusic.foldPhase
import com.deep.musicplayer.ui.applemusic.liquidGlassSurface
import com.deep.musicplayer.ui.player.AndroidMusicVideo
import com.deep.musicplayer.ui.player.MusicVideoOverlay
import dev.chrisbanes.haze.HazeState

/**
 * One spring for every open/close: critically damped (never bounces), ~0.45s response.
 * It leaves briskly and spends most of its time settling, which is what Apple Music's sheet feels like.
 * visibilityThreshold stops it as soon as it is visually at rest instead of crawling through the tail.
 */
private const val MOTION_STIFFNESS = 180f

private val sheetSpec = spring<Float>(
    dampingRatio = 0.82f, // Spring bounce
    stiffness = MOTION_STIFFNESS,
    visibilityThreshold = 0.0005f,
)

private val queueSpec = spring<Float>(
    dampingRatio = 0.82f, // Spring bounce
    stiffness = MOTION_STIFFNESS,
    visibilityThreshold = 0.0005f,
)

@Keep
@Stable
class PlayerSheetState {
    val progress = Animatable(0f)
    val isExpanded: Boolean get() = progress.targetValue == 1f
    suspend fun expand() { progress.animateTo(1f, sheetSpec) }
    suspend fun collapse() { progress.animateTo(0f, sheetSpec) }
}

@Composable
fun rememberPlayerSheetState() = remember { PlayerSheetState() }

/**
 * ExpandablePlayer - GPU-Accelerated Single-Progress Floating Player Sheet
 *
 * [foldState]: 0 = mini player stacked above the tab bar, 1 = mini player folded
 * into the same row as the (compact) tab bar.
 */
@Composable
fun ExpandablePlayer(
    state: PlayerSheetState,
    track: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    currentPositionMs: Long = 0L,
    positionProvider: () -> Long = { currentPositionMs },
    durationMs: Long,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTrackSelected: (Track) -> Unit = {},
    onArtistSelected: (Artist) -> Unit = {},
    onHomeClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    modifier: Modifier = Modifier,
    bottomBarHeight: Dp = TabBarContainerHeight,
    haze: HazeState? = null,
    foldState: FoldState? = null,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val sharedArtworkPlaybackScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.84f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
        label = "sharedArtworkPlaybackScale",
    )

    var showLyricsInline by remember { mutableStateOf(value = false) }
    var showOptionsSheet by remember { mutableStateOf(value = false) }
    // Queue is now shown INSIDE the player (art shrinks into the header, list takes its place)
    var showQueue by remember { mutableStateOf(value = false) }
    // Animatable (not animateFloatAsState) so the finger can drive it and a release can hand its
    // speed to the spring. Re-targeting mid-flight keeps the current velocity, so tapping Queue
    // while it is still closing turns it straight around from where it is.
    val queueAnim = remember { Animatable(0f) }
    val queueProgress = queueAnim.value
    LaunchedEffect(showQueue, state.isExpanded) {
        queueAnim.animateTo(if (showQueue && state.isExpanded) 1f else 0f, queueSpec)
    }
    // Window position of the small-artwork slot in the queue header, and of the card itself
    var queueArtSlot by remember { mutableStateOf(Offset.Unspecified) }
    var cardOriginRoot by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(state.isExpanded) { if (!state.isExpanded) showQueue = false }
    var isShuffleOn by remember { mutableStateOf(false) }
    var isRepeatOn by remember { mutableStateOf(false) }

    var downloadStatus by remember(track) {
        mutableStateOf<DownloadStatus>(
            if (track != null && DownloadedSongsManager.isDownloaded(track)) {
                DownloadStatus.Completed
            } else {
                DownloadStatus.Idle
            }
        )
    }

    BackHandler(enabled = state.isExpanded || showQueue) {
        when {
            showQueue -> showQueue = false
            showLyricsInline -> showLyricsInline = false
            else -> scope.launch { state.collapse() }
        }
    }

    val highResArtState = rememberHighResTrackArt(track)
    val displayArtworkUrl = highResArtState.value ?: track?.thumbnailUrl

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = displayArtworkUrl.orEmpty(),
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = with(density) { this@BoxWithConstraints.maxWidth.toPx() }
        val maxH = with(density) { this@BoxWithConstraints.maxHeight.toPx() }
        val miniH = with(density) { FoldedBarHeight.toPx() }

        // Accurately calculate bottom navigation bar offset including system gesture navigation insets
        val navBarBottomInset = WindowInsets.navigationBars.getBottom(density).toFloat()
        val barPx = if (bottomBarHeight > 0.dp) with(density) { bottomBarHeight.toPx() } + navBarBottomInset else 0f

        val topInset = WindowInsets.statusBars.getTop(density).toFloat()

        // Floating Card Layout Adjustments for Mini Player Mode
        val miniArt = with(density) { 40.dp.toPx() }
        val miniHorizontalMargin = with(density) { TabBarHorizontalInset.toPx() }
        val miniArtX = with(density) { 10.dp.toPx() } + miniHorizontalMargin
        val miniArtY = (miniH - miniArt) / 2f
        val immersiveArtwork = SettingsManager.isImmersivePlayerArtwork
        val useSharedArtwork = track?.thumbnailUrl?.isNotBlank() == true && !immersiveArtwork

        val travel = if (maxH > miniH) {
            (maxH - miniH - barPx).coerceAtLeast(200f)
        } else {
            1500f
        }
        val p = state.progress.value

        val sheetH = lerp(miniH, maxH, p).coerceAtLeast(0f)

        // ---- Fold: mini player drops beside the compact tab bar ----
        // foldState.fraction is read here, so this scope recomposes while the fold animates.
        val foldFraction = (foldState?.fraction ?: 0f)
        val fold = if (bottomBarHeight > 0.dp) foldFraction.coerceIn(0f, 1f) * (1f - p) else 0f
        val fMini = foldPhase(fold, 0.25f, 1f)      // was 0.35f, 1f

        val stackedInset = barPx - with(density) { TabBarVerticalInset.toPx() } +
                with(density) { DockGap.toPx() }
        val foldedInset = navBarBottomInset + with(density) { 6.dp.toPx() } // same baseline as tab bar
        val restInset = lerp(stackedInset, foldedInset, fMini)
        val bottomInset = lerp(restInset, 0f, p).coerceAtLeast(0f)

        val safeP = p.coerceIn(0f, 1f)
        val safeFMini = fMini.coerceIn(0f, 1f)

        val marginDp = with(density) {
            lerp(lerp(miniHorizontalMargin, FoldReserve.toPx(), safeFMini), 0f, safeP).toDp().coerceAtLeast(0.dp)
        }
        val marginPx = with(density) { marginDp.toPx() }
        val endPadDp = with(density) {
            lerp(
                lerp(miniHorizontalMargin, FoldReserve.toPx(), safeFMini),
                0f,
                safeP,
            ).toDp().coerceAtLeast(0.dp)
        }
        // ------------------------------------------------------------

        val cardTop = maxH - bottomInset - sheetH
        val availablePlayerHeight = maxH - topInset - navBarBottomInset -
                with(density) { 480.dp.toPx() }
        val sharedArtSize = minOf(
            (maxW - with(density) { 40.dp.toPx() }).coerceAtLeast(0f),
            availablePlayerHeight.coerceAtLeast(0f),
        ).coerceAtLeast(miniArt)
        val sharedArtX = (maxW - sharedArtSize) / 2f
        val sharedArtY = topInset + with(density) { 54.dp.toPx() }
        val sharedArtScale = lerp(miniArt / sharedArtSize, 1f, p) *
                lerp(1f, sharedArtworkPlaybackScale, p)
        val sharedArtGlobalX = lerp(miniArtX, sharedArtX, p)
        val sharedArtGlobalY = lerp(
            maxH - bottomInset - miniH + miniArtY,
            sharedArtY,
            p,
        )
        val sharedArtLocalX = sharedArtGlobalX - marginPx
        val sharedArtLocalY = sharedArtGlobalY - cardTop
        val sharedArtTargetLocalX = sharedArtX - marginPx
        val sharedArtTargetLocalY = sharedArtY - cardTop

        // ---- Queue morph: big artwork -> small thumbnail slot in the title row ----
        val qP = queueProgress.coerceIn(0f, 1f)
        val queueSlotPx = with(density) { 56.dp.toPx() }
        val qBlend = if (queueArtSlot.isSpecified) qP else 0f
        val slotCenterX = queueArtSlot.x - cardOriginRoot.x + queueSlotPx * qP / 2f
        val slotCenterY = queueArtSlot.y - cardOriginRoot.y + queueSlotPx * qP / 2f
        val artCenterX = if (qBlend > 0f) lerp(sharedArtLocalX + sharedArtSize / 2f, slotCenterX, qBlend) else sharedArtLocalX + sharedArtSize / 2f
        val artCenterY = if (qBlend > 0f) lerp(sharedArtLocalY + sharedArtSize / 2f, slotCenterY, qBlend) else sharedArtLocalY + sharedArtSize / 2f
        val artScale = lerp(sharedArtScale, queueSlotPx / sharedArtSize, qBlend)

        val sheetCorner = lerp(with(density) { 32.dp.toPx() }, 0f, p).coerceAtLeast(0f)

        val miniAlpha = (1f - p * 3.5f).coerceIn(0f, 1f)
        val fullAlpha = ((p - 0.25f) / 0.75f).coerceIn(0f, 1f)

        val isLight = false
        val collapsedGlassColor = if (SettingsManager.isPureAmoledMode) Color.Black.copy(alpha = 0.96f) else Color(0xFF1C1D24).copy(alpha = 0.96f)

        val bgProgress = p.coerceIn(0f, 1f)
        val bgTopColor = lerpColor(collapsedGlassColor, dominantColors.primary, bgProgress)
        val bgMidColor = lerpColor(collapsedGlassColor, dominantColors.secondary, bgProgress)
        val bgBottomColor = lerpColor(collapsedGlassColor, dominantColors.background, bgProgress)

        val miniTextColor = if (isLight) Color(0xFF121212) else Color.White
        val miniSubtitleColor = if (isLight) Color(0xFF555555) else Color.White.copy(alpha = 0.75f)
        val miniIconColor = if (isLight) Color(0xFF121212) else Color.White.copy(alpha = 0.9f)
        val miniBtnBgColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.20f)

        val queueDragTravel = with(density) { 360.dp.toPx() }
        val dragState = rememberDraggableState { dy ->
            scope.launch {
                when {
                    // queue open: the sheet stays put and the queue follows the finger (see onDragStopped)
                    showQueue -> queueAnim.snapTo((queueAnim.value - dy / queueDragTravel).coerceIn(0f, 1f))
                    state.progress.value >= 1f && dy < -15f -> showQueue = true
                    else -> state.progress.snapTo((state.progress.value - dy / travel).coerceIn(0f, 1f))
                }
            }
        }

        val playerNestedScrollConnection = remember(state, travel, scope) {
            object : NestedScrollConnection {
                // Apple Music iOS 27 style:
                // During scroll, let content move over/under the player naturally (no per-frame shrink).
                // After scroll ends (fling), spring the fold to merged (swipe down) or separated (swipe up).
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    return Offset.Zero
                }

                // Fold only matters for the collapsed mini player; when the sheet is expanded the
                // inline queue list must keep its own fling, so never consume velocity here.
                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (!state.isExpanded) {
                        foldState?.animateTo(scope, if (available.y > 0f) 1f else 0f)
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    if (!state.isExpanded) {
                        foldState?.animateTo(scope, if (available.y > 0f) 1f else 0f)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val cardShape = RoundedCornerShape(CornerSize(sheetCorner))

        val cardModifier = if (p < 0.3f) {
            if (haze != null && SettingsManager.isLiquidGlassPlayer) {
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, -bottomInset.roundToInt()) }
                    .padding(start = marginDp, end = endPadDp)
                    .fillMaxWidth()
                    .height(with(density) { sheetH.toDp() })
                    .clip(cardShape)
                    .liquidGlassSurface(haze, cardShape)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, -bottomInset.roundToInt()) }
                    .padding(start = marginDp, end = endPadDp)
                    .fillMaxWidth()
                    .height(with(density) { sheetH.toDp() })
                    .clip(cardShape)
                    .background(Color(0xFF202127).copy(alpha = 0.80f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.15f), cardShape)
            }
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .offset { IntOffset(0, -bottomInset.roundToInt()) }
                .padding(start = marginDp, end = endPadDp)
                .fillMaxWidth()
                .height(with(density) { sheetH.toDp() })
                .graphicsLayer {
                    shape = cardShape
                    clip = true
                }
                .background(
                    Brush.verticalGradient(
                        listOf(
                            bgTopColor,
                            bgMidColor,
                            bgBottomColor
                        )
                    )
                )
        }

        Box(
            cardModifier
                .onGloballyPositioned { cardOriginRoot = it.positionInRoot() }
                .nestedScroll(playerNestedScrollConnection)
                .draggable(
                    orientation = Orientation.Vertical,
                    state = dragState,
                    onDragStopped = { v ->
                        scope.launch {
                            if (showQueue) {
                                // Flick down closes, a flick up keeps it; otherwise wherever the finger left it.
                                val close = if (kotlin.math.abs(v) > 400f) v > 0f else queueAnim.value < 0.5f
                                showQueue = !close
                                // The finger's own speed goes into the spring so it carries on as it was moving.
                                queueAnim.animateTo(
                                    if (close) 0f else 1f,
                                    queueSpec,
                                    initialVelocity = -v / queueDragTravel,
                                )
                            } else if (state.progress.value >= 1f && v < -400f) {
                                showQueue = true
                            } else {
                                val target = when {
                                    v < -500f -> 1f
                                    v > 500f -> 0f
                                    else -> if (state.progress.value > 0.4f) 1f else 0f
                                }
                                val clampedVel = (-v / travel).coerceIn(-12f, 12f)
                                state.progress.animateTo(target, sheetSpec, initialVelocity = clampedVel)
                            }
                        }
                    }
                )
                .clickable(enabled = p == 0f) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch { state.expand() }
                }
        ) {
            // ---------- 1. MINI CONTROLS LAYER (Visible when collapsed) ----------
            if (miniAlpha > 0f) {
                val currentMiniHeight = androidx.compose.ui.unit.lerp(UnfoldedBarHeight, FoldedBarHeight, fMini)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(currentMiniHeight)
                        .padding(horizontal = 10.dp)
                        .graphicsLayer { alpha = miniAlpha },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Mini Player Circular Artwork
                    if (useSharedArtwork) {
                        Spacer(Modifier.size(40.dp))
                    } else {
                        key(track?.id ?: displayArtworkUrl.orEmpty()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(displayArtworkUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = track?.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            text = track?.title?.ifBlank { "Now Playing" } ?: "Not Playing",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = miniTextColor
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = track?.artist?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            color = miniSubtitleColor
                        )
                    }

                    // Previous Button (collapses away when folded so the title keeps room)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevious()
                        },
                        modifier = Modifier
                            .size(width = (32f * (1f - fMini)).dp, height = 32.dp)
                            .clipToBounds()
                            .graphicsLayer { alpha = 1f - fMini }
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = miniIconColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Play/Pause Button
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(miniBtnBgColor)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPlayPause()
                            }
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = miniTextColor)
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = miniTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        },
                        modifier = Modifier
                            .size(width = (32f * (1f - fMini)).dp, height = 32.dp)
                            .clipToBounds()
                            .graphicsLayer { alpha = 1f - fMini }
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = miniIconColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

            }

            // ---------- 2. FULL PLAYER LAYER (Visible when expanded) ----------
            if (fullAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = fullAlpha }
                ) {
                    // Immersive Blurred Artwork Backdrop with Bottom Half Blur/Gradient Fade
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(displayArtworkUrl)
                                .size(48, 48)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(alpha = 0.55f)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Black.copy(alpha = 0.55f),
                                            Color.Black.copy(alpha = 0.90f),
                                            Color.Black
                                        ),
                                        startY = 0f,
                                        endY = Float.POSITIVE_INFINITY
                                    )
                                )
                        )
                    }

                    if (showLyricsInline && track != null) {
                        LyricsScreen(
                            track = track,
                            currentPositionMs = positionProvider(),
                            positionProvider = positionProvider,
                            totalDurationMs = durationMs,
                            isPlaying = isPlaying,
                            onPlayPause = onPlayPause,
                            onSeekTo = onSeekTo,
                            onClose = { showLyricsInline = false },
                        ) { showOptionsSheet = true }
                    } else {
                    val nextTrack = QueueManager.currentQueue.getOrNull(QueueManager.currentIndex + 1)
                    val sourceTitle = QueueManager.activeQueue.title?.takeIf { it.isNotBlank() } ?: "Quick picks"
                    val nowPlayingUi = NowPlayingUi(
                        trackId = track?.id.orEmpty(),
                        title = track?.title ?: "Now Playing",
                        artist = track?.artist ?: "Unknown Artist",
                        art = displayArtworkUrl,
                        isPlaying = isPlaying,
                        positionMs = positionProvider(),
                        positionProvider = positionProvider,
                        durationMs = durationMs,
                        isFavorite = track?.let { LikedSongsManager.isLiked(it) } ?: false,
                        next = nextTrack?.let {
                            NextUp(trackId = it.id, title = it.title, art = it.thumbnailUrl)
                        },
                        sourceSubtitle = sourceTitle
                    )

                    val nowPlayingActions = NowPlayingActions(
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onSeek = onSeekTo,
                        onToggleFavorite = { track?.let { LikedSongsManager.toggleLike(it) } },
                        onArtistClick = { artistName ->
                            onArtistSelected(Artist(id = "artist_$artistName", name = artistName, imageUrl = track?.thumbnailUrl.orEmpty()))
                            scope.launch { state.collapse() }
                        },
                        onMore = { showOptionsSheet = true },
                        onLyrics = { showQueue = false; showLyricsInline = true },
                        onQueue = { showQueue = !showQueue },
                        onEqualizer = onOpenEqualizer,
                        onCollapse = { scope.launch { state.collapse() } },
                        onHome = onHomeClick,
                        onSearch = onSearchClick,
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = fullAlpha }
                    ) {
                        NowPlayingScreen(
                            ui = nowPlayingUi,
                            seed = dominantColors.primary,
                            actions = nowPlayingActions,
                            immersiveArtwork = immersiveArtwork,
                            sharedArtwork = useSharedArtwork,
                            queueProgress = queueProgress,
                            onQueueArtSlot = { queueArtSlot = it },
                            queueContent = {
                                InlineQueueContent(onTrackSelected = onTrackSelected)
                            },
                        )
                    }
                  }
                }

                if (useSharedArtwork && !showLyricsInline) {
                    val videoId = remember(track?.id) { MusicVideoEngine.cleanVideoId(track?.id.orEmpty()) }
                    val wantVideo = SettingsManager.musicVideoEnabled &&
                        MusicVideoEngine.isVideoCapable(track?.id.orEmpty())

                    key(track?.id ?: displayArtworkUrl.orEmpty()) {
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        sharedArtTargetLocalX.roundToInt(),
                                        sharedArtTargetLocalY.roundToInt(),
                                    )
                                }
                                .size(with(density) { sharedArtSize.toDp() })
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                                    scaleX = artScale
                                    scaleY = artScale
                                    translationX = artCenterX - sharedArtTargetLocalX - sharedArtSize / 2f
                                    translationY = artCenterY - sharedArtTargetLocalY - sharedArtSize / 2f
                                    val visibleCorner = with(density) { lerp(lerp(20.dp.toPx(), 18.dp.toPx(), p), 10.dp.toPx(), qBlend) }
                                    shape = RoundedCornerShape(
                                        with(density) {
                                            (visibleCorner / artScale)
                                                .coerceAtMost(sharedArtSize / 2f)
                                                .toDp()
                                        }
                                    )
                                    clip = true
                                }
                        ) {
                            if (wantVideo) {
                                AndroidMusicVideo(
                                    videoId = videoId,
                                    fit = true,
                                    onRenderedChanged = {},
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (p > 0.9f) {
                                    MusicVideoOverlay(
                                        videoId = videoId,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(displayArtworkUrl?.hiRes(900) ?: displayArtworkUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = track?.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOptionsSheet && track != null) {
        TrackOptionBottomSheet(
            track = track,
            onDismiss = { showOptionsSheet = false }
        )
    }
}
