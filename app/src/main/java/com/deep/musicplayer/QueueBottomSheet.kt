package com.deep.musicplayer

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.ui.applemusic.GlassDialogSurface
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.automix.AutomixCompatibilityAnalyzer
import com.deep.musicplayer.automix.AutomixEngine
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.ui.graphics.vector.ImageVector
import com.deep.musicplayer.automix.LyricLinkStore
import com.deep.musicplayer.ui.applemusic.QueueUndoToast
import com.deep.musicplayer.ui.applemusic.SongMenuActions
import com.deep.musicplayer.ui.applemusic.SongMenuContext
import com.deep.musicplayer.ui.applemusic.SongMenuHost
import com.deep.musicplayer.ui.applemusic.SwipeableGlassQueueRow
import com.deep.musicplayer.ui.applemusic.rememberSongMenuState
import com.deep.musicplayer.ui.applemusic.shareTrack
import com.deep.musicplayer.ui.component.PlayingIndicatorBox
import com.deep.musicplayer.ui.theme.SpatialFlowColors
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * FluidQueueOverlay - Apple Music Style Ultra-Fluid Queue Sheet Overlay
 * Provides 100% smooth, non-jittery opening/closing entrance animations,
 * interactive real-time swipe-down finger tracking, and spring physics snapback.
 */
@Composable
fun FluidQueueOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fluidQueueDragOffset"
    )

    val fadeOutFactor = (1f - (animatedOffset / 800f)).coerceIn(0f, 1f)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(
                durationMillis = 480,
                easing = CubicBezierEasing(0.18f, 0.90f, 0.20f, 1.0f)
            )
        ) + fadeIn(
            animationSpec = tween(380)
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(
                durationMillis = 420,
                easing = CubicBezierEasing(0.40f, 0.0f, 0.20f, 1.0f)
            )
        ) + fadeOut(
            animationSpec = tween(300)
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f * fadeOutFactor))
                .offset { IntOffset(0, animatedOffset.roundToInt()) }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            if (dragAmount > 0f || dragOffset > 0f) {
                                dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                            }
                        },
                        onDragEnd = {
                            val thresholdPx = with(density) { 140.dp.toPx() }
                            if (dragOffset > thresholdPx) {
                                onDismiss()
                            }
                            dragOffset = 0f
                        },
                        onDragCancel = {
                            dragOffset = 0f
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    onTrackSelected: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    FluidQueueOverlay(
        visible = true,
        onDismiss = onDismiss
    ) {
        QueueSheetContent(
            onTrackSelected = onTrackSelected,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun QueueSheetContent(
    onTrackSelected: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val songMenuState = rememberSongMenuState()
    val queue = QueueManager.currentQueue
    val currentIndex = QueueManager.currentIndex
    val currentPlayingId = remember(currentIndex, queue) { queue.getOrNull(currentIndex)?.id }
    val currentTrack = QueueManager.currentTrack

    var isQueueLocked by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var sleepTimerValue by remember { mutableFloatStateOf(30f) }

    val mutableQueue = remember { mutableStateListOf<Track>() }
    LaunchedEffect(queue) {
        mutableQueue.clear()
        mutableQueue.addAll(queue)
    }

    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val lazyListState = rememberLazyListState()

    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        dragInfo = (dragInfo?.first ?: from.index) to to.index
        mutableQueue.add(to.index, mutableQueue.removeAt(from.index))
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                val safeFrom = from.coerceIn(0, queue.lastIndex)
                val safeTo = to.coerceIn(0, queue.lastIndex)
                if (safeFrom != safeTo) {
                    QueueManager.moveItem(safeFrom, safeTo)
                }
                dragInfo = null
            }
        }
    }

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = currentTrack?.thumbnailUrl.orEmpty()
    )

    val totalQueueDurationMs = remember(queue) {
        mutableQueue.sumOf { it.durationMs }
    }

    fun removeTrackById(id: String) {
        val idx = QueueManager.currentQueue.indexOfFirst { it.id == id }
        if (idx >= 0) QueueManager.removeAt(idx)
    }

    val isLiked = currentTrack?.let { LikedSongsManager.isLiked(it) } ?: false

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(
                Brush.verticalGradient(
                    listOf(
                        dominantColors.primary.copy(alpha = 0.55f),
                        dominantColors.secondary.copy(alpha = 0.75f),
                        Color.Black.copy(alpha = 0.92f)
                    )
                )
            )
    ) {
        // Top Current Song Header
        InlineQueueHeader(
            songCount = mutableQueue.size,
            totalDurationMs = totalQueueDurationMs,
            isLocked = isQueueLocked,
            isShuffleOn = QueueManager.isShuffleEnabled,
            repeatMode = QueueManager.repeatMode,
            isAutoplayOn = QueueManager.isAutoplayEnabled,
            hasUpcoming = QueueManager.currentIndex < mutableQueue.size - 1,
            onToggleLock = {
                isQueueLocked = !isQueueLocked
                Toast.makeText(context, if (isQueueLocked) "Queue locked" else "Queue unlocked", Toast.LENGTH_SHORT).show()
            },
            onOpenSleepTimer = { showSleepTimerDialog = true },
            onToggleShuffle = { QueueManager.toggleShuffle() },
            onToggleRepeat = { QueueManager.cycleRepeatMode() },
            onToggleAutoplay = { QueueManager.isAutoplayEnabled = !QueueManager.isAutoplayEnabled },
            onClearUpcoming = {
                QueueManager.clearUpcoming()
                Toast.makeText(context, "Upcoming songs cleared", Toast.LENGTH_SHORT).show()
            },
            onSaveAsPlaylist = {
                val name = "Queue " + SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date())
                val created = PlaylistManager.createPlaylistWithTracks(name, QueueManager.currentQueue)
                Toast.makeText(
                    context,
                    if (created != null) "Saved as \"$name\"" else "Couldn't save playlist",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSortDjMix = {
                if (QueueManager.optimizeUpcomingQueueForAutomix()) {
                    Toast.makeText(context, "⚡ Queue sorted by DJ BPM & Key compatibility!", Toast.LENGTH_SHORT).show()
                }
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Queue Track List
        if (mutableQueue.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "No songs in queue", color = Color.White.copy(alpha = 0.7f))
            }
        } else {
            LazyColumn(
                state = lazyListState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(
                    items = mutableQueue,
                    key = { _, track -> track.id }
                ) { index, track ->
                    ReorderableItem(
                        state = reorderableState,
                        key = track.id,
                        modifier = Modifier.animateItem()
                    ) { isDragging ->
                        val isActive = track.id == currentPlayingId
                        val dismissBoxState = rememberSwipeToDismissBoxState(
                            positionalThreshold = { totalDistance -> totalDistance * 0.35f }
                        )
                        var processedDismiss by remember { mutableStateOf(false) }

                        LaunchedEffect(dismissBoxState.currentValue) {
                            val dv = dismissBoxState.currentValue
                            if (!processedDismiss && (dv == SwipeToDismissBoxValue.StartToEnd || dv == SwipeToDismissBoxValue.EndToStart)) {
                                if (!isQueueLocked) {
                                    processedDismiss = true
                                    removeTrackById(track.id)
                                }
                            }
                        }

                        val trackRow: @Composable () -> Unit = {
                            LyraQueueTrackCard(
                                track = track,
                                isPlayingNow = isActive,
                                isDragging = isDragging,
                                isLocked = isQueueLocked,
                                onClick = { onTrackSelected(track) },
                                dragHandleModifier = Modifier.draggableHandle(),
                                onRemove = {
                                    if (!isQueueLocked) {
                                        removeTrackById(track.id)
                                    } else {
                                        Toast.makeText(context, "Queue is locked", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onMore = { songMenuState.show(track) },
                                activeAccentColor = dominantColors.accent
                            )
                        }

                        if (isActive || isQueueLocked) {
                            trackRow()
                        } else {
                            SwipeToDismissBox(
                                state = dismissBoxState,
                                backgroundContent = {
                                    val bgAnimColor by animateColorAsState(
                                        targetValue = when (dismissBoxState.targetValue) {
                                            SwipeToDismissBoxValue.Settled -> Color.Transparent
                                            else -> SpatialFlowColors.AccentNeutral.copy(alpha = 0.85f)
                                        },
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessLow
                                        ),
                                        label = "swipeBgColor"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(vertical = 2.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(bgAnimColor),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        val iconAlpha by animateFloatAsState(
                                            targetValue = if (dismissBoxState.targetValue != SwipeToDismissBoxValue.Settled) 1f else 0f,
                                            label = "iconAlpha"
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Remove",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .padding(end = 20.dp)
                                                .alpha(iconAlpha)
                                        )
                                    }
                                },
                                content = { trackRow() }
                            )
                        }
                    }
                }
            }
        }
    }

    SongMenuHost(
        state = songMenuState,
        actions = SongMenuActions(
            onPlayNext = { trk ->
                QueueManager.addNext(trk)
                Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
            },
            onPlayLast = { trk ->
                QueueManager.addTrack(trk)
                Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
            },
            onAddToLibrary = { trk -> LikedSongsManager.toggleLike(trk) },
            onToggleFavorite = { trk -> LikedSongsManager.toggleLike(trk) },
            onToggleDownload = { trk -> downloadTrackToDevice(context, trk) },
            onShare = { trk -> shareTrack(context, trk) }
        ),
        contextFor = { trk ->
            SongMenuContext(
                inLibrary = LikedSongsManager.isLiked(trk),
                isFavorite = LikedSongsManager.isLiked(trk),
                isDownloaded = DownloadedSongsManager.isDownloaded(trk)
            )
        }
    )

    if (showSleepTimerDialog) {
        GlassSleepTimerDialog(
            initialMinutes = sleepTimerValue,
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}

private fun formatQueueDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return if (min >= 60) {
        val hrs = min / 60
        val remMin = min % 60
        "${hrs}h ${remMin}m"
    } else {
        String.format(Locale.getDefault(), "%d:%02d", min, sec)
    }
}

private val QueueHeaderTitleStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 18.sp,
    lineHeight = 22.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.3).sp,
)

private val QueueHeaderSubStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = (-0.1).sp,
)

private val QueuePillTextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 12.5.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = (-0.15).sp,
)

private val QueueTrackTitleStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 14.5.sp,
    lineHeight = 18.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = (-0.25).sp,
)

private val QueueTrackSubStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 12.5.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Normal,
    letterSpacing = (-0.15).sp,
)

/**
 * Refined Liquid Glass Header for InlineQueueContent.
 * Keeps Transparent root so LiquidGlassQueueOverlay's live Haze blur shines behind every card.
 */
@Composable
fun GlassQueueHeaderSection(
    trackCount: Int,
    remainingDurationText: String,
    accent: Color,
    isLocked: Boolean,
    hasSleepTimer: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: Int, // 0 = off, 1 = all, 2 = one
    isAutoplayEnabled: Boolean,
    onToggleLock: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onClearClick: () -> Unit,
    onSavePlaylistClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Row 1: "Playing Next" + Lock / Sleep Timer glass circles
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Playing Next",
                    color = Color.White,
                    style = QueueHeaderTitleStyle,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = "$trackCount tracks • $remainingDurationText",
                    color = Color.White.copy(alpha = 0.62f),
                    style = QueueHeaderSubStyle,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassQueueIconButton(
                    icon = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    description = "Lock queue",
                    active = isLocked,
                    accent = accent,
                    onClick = onToggleLock,
                )
                GlassQueueIconButton(
                    icon = Icons.Rounded.Bedtime,
                    description = "Sleep timer",
                    active = hasSleepTimer,
                    accent = accent,
                    onClick = onSleepTimerClick,
                )
            }
        }

        // Row 2: Shuffle | Repeat | Autoplay glass pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassQueueTogglePill(
                icon = Icons.Rounded.Shuffle,
                label = "Shuffle",
                active = isShuffleEnabled,
                accent = accent,
                onClick = onToggleShuffle,
                modifier = Modifier.weight(1f),
            )
            GlassQueueTogglePill(
                icon = if (repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                label = if (repeatMode == 2) "Repeat 1" else "Repeat",
                active = repeatMode != 0,
                accent = accent,
                onClick = onCycleRepeat,
                modifier = Modifier.weight(1f),
            )
            GlassQueueTogglePill(
                icon = Icons.Rounded.AllInclusive,
                label = "Autoplay",
                active = isAutoplayEnabled,
                accent = accent,
                onClick = onToggleAutoplay,
                modifier = Modifier.weight(1.08f),
            )
        }

        // Row 3: Compact Clear & Save Playlist glass chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassQueueMiniChip(
                icon = Icons.Rounded.ClearAll,
                label = "Clear",
                onClick = onClearClick,
            )
            GlassQueueMiniChip(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Save Playlist",
                onClick = onSavePlaylistClick,
            )
        }
    }
}

/**
 * Separate Liquid Glass bordered card for EVERY queue track.
 * - Distinct rounded glass capsule with directional specular rim on all tracks
 * - Active track glows with soft accent glass fill + brighter top border
 * - Clean layout: 46dp cover + tight SansSerif text + single ≡ drag handle
 */
@Composable
fun GlassQueueTrackCard(
    track: Track,
    isCurrent: Boolean,
    isDragging: Boolean,
    accent: Color,
    dragHandleModifier: Modifier,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val durationText = remember(track.durationMs) {
        if (track.durationMs > 0L) formatQueueDuration(track.durationMs) else ""
    }
    val subtitle = remember(track.artist, durationText) {
        val cleanArtist = track.artist.replace(", ", " & ")
        if (durationText.isNotEmpty()) "$cleanArtist • $durationText" else cleanArtist
    }

    val cardFill = remember(isCurrent, isDragging, accent) {
        when {
            isDragging -> Brush.linearGradient(
                listOf(
                    accent.copy(alpha = 0.28f),
                    Color(0xFF26242C).copy(alpha = 0.92f),
                )
            )
            isCurrent -> Brush.horizontalGradient(
                listOf(
                    accent.copy(alpha = 0.34f),
                    accent.copy(alpha = 0.16f),
                )
            )
            else -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.085f),
                    Color.White.copy(alpha = 0.045f),
                )
            )
        }
    }

    val borderBrush = remember(isCurrent, isDragging, accent) {
        when {
            isDragging -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.55f),
                    accent.copy(alpha = 0.45f),
                )
            )
            isCurrent -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.46f),
                    accent.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.16f),
                )
            )
            else -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.22f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.12f),
                )
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Color(0xFF0E0E14).copy(alpha = if (isCurrent || isDragging) 0.52f else 0.42f))
            .background(cardFill)
            .border(
                width = if (isCurrent || isDragging) 1.dp else 0.75.dp,
                brush = borderBrush,
                shape = cardShape,
            )
            .clickable(enabled = !isDragging, onClick = onClick)
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 46dp Rounded Cover with subtle inner glass border
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.6.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Now playing",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        // Crisp, Narrow-Tracked SansSerif Title & Artist
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = Color.White,
                style = QueueTrackTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = if (isCurrent) Color.White.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.60f),
                style = QueueTrackSubStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(4.dp))

        // Single Clean Drag Handle wired to your working reorder modifier
        Box(
            modifier = Modifier
                .size(42.dp)
                .then(dragHandleModifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "Drag to reorder",
                tint = if (isDragging) Color.White else Color.White.copy(alpha = 0.56f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun GlassQueueIconButton(
    icon: ImageVector,
    description: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (active) accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.10f))
            .border(
                width = 0.75.dp,
                color = if (active) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.20f),
                shape = CircleShape,
            )
            .bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun GlassQueueTogglePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(if (active) accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f))
            .border(
                width = 0.8.dp,
                color = if (active) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.18f),
                shape = CircleShape,
            )
            .bouncyClick(onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = Color.White,
            style = QueuePillTextStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GlassQueueMiniChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.7.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .bouncyClick(onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.90f),
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
        )
    }
}

/**
 * InlineQueueContent - the queue as it appears INSIDE the Now Playing screen
 * (Apple Music style). No separate page / sheet: the player shrinks the artwork into the
 * header row and drops this list into the space the artwork used to take.
 *
 * Put it inside a container that has a nestedScroll connection (NowPlayingScreen does) and
 * scrolling it will fold the seek bar / transport away so the list expands smoothly.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun InlineQueueContent(
    onTrackSelected: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val songMenuState = rememberSongMenuState()
    val queue = QueueManager.currentQueue
    val currentIndex = QueueManager.currentIndex
    val currentPlayingId = remember(currentIndex, queue) { queue.getOrNull(currentIndex)?.id }
    val currentTrack = QueueManager.currentTrack

    var isQueueLocked by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var sleepTimerValue by remember { mutableFloatStateOf(30f) }

    val mutableQueue = remember { mutableStateListOf<Track>().apply { addAll(queue) } }
    LaunchedEffect(queue) {
        mutableQueue.clear()
        mutableQueue.addAll(queue)
    }

    fun removeTrackById(id: String) {
        val idx = QueueManager.currentQueue.indexOfFirst { it.id == id }
        if (idx >= 0) QueueManager.removeAt(idx)
    }

    // The header is the first LazyColumn item, so reorder indices are shifted by this
    val headerCount = 1
    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val lazyListState = rememberLazyListState()

    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        val f = from.index - headerCount
        val t = to.index - headerCount
        if (f in mutableQueue.indices && t in mutableQueue.indices) {
            dragInfo = (dragInfo?.first ?: f) to t
            mutableQueue.add(t, mutableQueue.removeAt(f))
        }
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                val safeFrom = from.coerceIn(0, queue.lastIndex)
                val safeTo = to.coerceIn(0, queue.lastIndex)
                if (safeFrom != safeTo) {
                    QueueManager.moveItem(safeFrom, safeTo)
                }
                dragInfo = null
            }
        }
    }

    // Start with the playing song at the top; scroll up to reveal history + options
    LaunchedEffect(Unit) {
        if (currentIndex in 1 until mutableQueue.size) {
            lazyListState.scrollToItem(headerCount + currentIndex)
        }
    }

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = currentTrack?.thumbnailUrl.orEmpty()
    )
    val totalQueueDurationMs = remember(queue) { mutableQueue.sumOf { it.durationMs } }

    var pendingUndo by remember { mutableStateOf<RemovedQueueItem?>(null) }
    var restoreRevision by remember { mutableIntStateOf(0) }
    val listScope = rememberCoroutineScope()

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (pendingUndo != null) 88.dp else 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "queue_header") {
                GlassQueueHeaderSection(
                    trackCount = mutableQueue.size,
                    remainingDurationText = formatQueueDuration(totalQueueDurationMs),
                    accent = dominantColors.accent,
                    isLocked = isQueueLocked,
                    hasSleepTimer = SleepTimerManager.isTimerRunning,
                    isShuffleEnabled = QueueManager.isShuffleEnabled,
                    repeatMode = QueueManager.repeatMode,
                    isAutoplayEnabled = QueueManager.isAutoplayEnabled,
                    onToggleLock = {
                        isQueueLocked = !isQueueLocked
                        Toast.makeText(context, if (isQueueLocked) "Queue locked" else "Queue unlocked", Toast.LENGTH_SHORT).show()
                    },
                    onSleepTimerClick = { showSleepTimerDialog = true },
                    onToggleShuffle = { QueueManager.toggleShuffle() },
                    onCycleRepeat = { QueueManager.cycleRepeatMode() },
                    onToggleAutoplay = { QueueManager.isAutoplayEnabled = !QueueManager.isAutoplayEnabled },
                    onClearClick = {
                        QueueManager.clearUpcoming()
                        Toast.makeText(context, "Upcoming songs cleared", Toast.LENGTH_SHORT).show()
                    },
                    onSavePlaylistClick = {
                        val name = "Queue " + SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date())
                        val created = PlaylistManager.createPlaylistWithTracks(name, QueueManager.currentQueue)
                        Toast.makeText(
                            context,
                            if (created != null) "Saved as \"$name\"" else "Couldn't save playlist",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                )
            }

            if (mutableQueue.isEmpty()) {
                item(key = "queue_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No songs in queue", color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            itemsIndexed(
                items = mutableQueue,
                key = { _, track -> track.id },
                contentType = { _, _ -> "queue_track_card" },
            ) { index, track ->
                ReorderableItem(state = reorderableState, key = track.id) { isDragging ->
                    val isActive = track.id == currentPlayingId

                    SwipeableGlassQueueRow(
                        itemKey = track.id,
                        track = track,
                        isCurrent = isActive,
                        isDragging = isDragging,
                        isAnyDragging = reorderableState.isAnyItemDragging,
                        canSwipeRemove = !isQueueLocked && (index != currentIndex || mutableQueue.size > 1),
                        restoreRevision = restoreRevision,
                        accent = dominantColors.accent,
                        dragHandleModifier = if (isQueueLocked) Modifier else Modifier.draggableHandle(),
                        onClick = { onTrackSelected(track) },
                        onSwipedToRemove = {
                            val snapshot = QueueManager.removeTrackAtWithSnapshot(index)
                            if (snapshot != null) {
                                pendingUndo = snapshot
                                if (snapshot.wasCurrent) {
                                    val next = QueueManager.currentTrack
                                    if (next != null) onTrackSelected(next)
                                }
                            }
                        },
                    )
                }
            }
        }

        QueueUndoToast(
            pending = pendingUndo,
            accent = dominantColors.accent,
            onUndo = { item ->
                pendingUndo = null
                val restoredAt = QueueManager.restoreTrack(item)
                restoreRevision++
                listScope.launch {
                    val visible = lazyListState.layoutInfo.visibleItemsInfo.any { it.index == (headerCount + restoredAt) }
                    if (!visible) lazyListState.animateScrollToItem(headerCount + restoredAt)
                }
            },
            onTimeout = { expiredToken ->
                if (pendingUndo?.token == expiredToken) {
                    pendingUndo = null
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        )
    }

    SongMenuHost(
        state = songMenuState,
        actions = SongMenuActions(
            onPlayNext = { trk ->
                QueueManager.addNext(trk)
                Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
            },
            onPlayLast = { trk ->
                QueueManager.addTrack(trk)
                Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
            },
            onAddToLibrary = { trk -> LikedSongsManager.toggleLike(trk) },
            onToggleFavorite = { trk -> LikedSongsManager.toggleLike(trk) },
            onToggleDownload = { trk -> downloadTrackToDevice(context, trk) },
            onShare = { trk -> shareTrack(context, trk) }
        ),
        contextFor = { trk ->
            SongMenuContext(
                inLibrary = LikedSongsManager.isLiked(trk),
                isFavorite = LikedSongsManager.isLiked(trk),
                isDownloaded = DownloadedSongsManager.isDownloaded(trk)
            )
        }
    )

    if (showSleepTimerDialog) {
        GlassSleepTimerDialog(
            initialMinutes = sleepTimerValue,
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}

@Composable
private fun RowScope.QueueToggleChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .weight(1f)
            .height(36.dp)
            .appGlass(
                shape = RoundedCornerShape(16.dp),
                tier = if (active) GlassTier.ACCENT else GlassTier.SUBTLE,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = QueuePillTextStyle,
            color = Color.White
        )
    }
}

@Composable
private fun LyraQueueTrackCard(
    track: Track,
    isPlayingNow: Boolean,
    isDragging: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit,
    dragHandleModifier: Modifier,
    onRemove: () -> Unit,
    onMore: () -> Unit = {},
    activeAccentColor: Color
) {
    val rowShape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isPlayingNow || isDragging) 12.dp else 4.dp,
                vertical = 1.5.dp,
            )
            .clip(rowShape)
            .background(
                when {
                    isDragging -> Color(0xFF28252B).copy(alpha = 0.96f)
                    isPlayingNow -> activeAccentColor.copy(alpha = 0.22f)
                    else -> Color.Transparent
                }
            )
            .then(
                if (isDragging) Modifier.border(0.8.dp, Color.White.copy(alpha = 0.22f), rowShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(
                start = if (isPlayingNow || isDragging) 10.dp else 16.dp,
                end = if (isPlayingNow || isDragging) 6.dp else 12.dp,
                top = 7.dp,
                bottom = 7.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isPlayingNow) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Now playing",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isPlayingNow) activeAccentColor else Color.White,
                style = QueueTrackTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val automixTag = remember(track.id, SettingsManager.isAutomixEnabled) {
                if (SettingsManager.isAutomixEnabled) {
                    val analysis = AutomixEngine.getOrEstimateAnalysis(track)
                    val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(analysis.key) ?: analysis.key
                    "${analysis.bpm.toInt()} BPM • $camelot"
                } else null
            }
            val subtitleText = remember(track.artist, track.durationMs, automixTag) {
                val cleanArtist = track.artist.replace(", ", " & ")
                when {
                    automixTag != null -> "$cleanArtist • $automixTag"
                    track.durationMs > 0L -> "$cleanArtist • ${formatQueueDuration(track.durationMs)}"
                    else -> cleanArtist
                }
            }
            Text(
                text = subtitleText,
                color = if (isPlayingNow) activeAccentColor.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.56f),
                style = QueueTrackSubStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(6.dp))

        if (!isLocked) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(dragHandleModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Reorder",
                    tint = Color.White.copy(alpha = if (isDragging) 1f else 0.48f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun InlineQueueHeader(
    songCount: Int,
    totalDurationMs: Long,
    isLocked: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    isAutoplayOn: Boolean,
    hasUpcoming: Boolean,
    onToggleLock: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onClearUpcoming: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onSortDjMix: () -> Unit
) {
    val accent = LocalAppGlassAccent.current

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Playing Next",
                    color = Color.White,
                    style = QueueHeaderTitleStyle,
                )
                Text(
                    text = "$songCount tracks • ${formatQueueDuration(totalDurationMs)}",
                    color = Color.White.copy(alpha = 0.56f),
                    style = QueueHeaderSubStyle,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = if (isLocked) GlassTier.ACCENT else GlassTier.SUBTLE,
                            sampleBackdrop = false
                        )
                        .bouncyClick(onToggleLock),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = "Lock Queue",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = if (SleepTimerManager.isTimerRunning) GlassTier.ACCENT else GlassTier.SUBTLE,
                            sampleBackdrop = false
                        )
                        .bouncyClick(onOpenSleepTimer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = "Sleep Timer",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueToggleChip(Icons.Default.Shuffle, "Shuffle", isShuffleOn, onToggleShuffle)
            QueueToggleChip(
                if (repeatMode == 2) Icons.Default.RepeatOne else Icons.Default.Repeat,
                when (repeatMode) { 2 -> "One"; 1 -> "All"; else -> "Repeat" },
                repeatMode > 0,
                onToggleRepeat
            )
            QueueToggleChip(Icons.Default.AllInclusive, "Autoplay", isAutoplayOn, onToggleAutoplay)
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasUpcoming && !isLocked) {
                GlassPill(
                    selected = false,
                    onClick = onClearUpcoming,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Clear", color = Color.White.copy(alpha = 0.85f), style = QueuePillTextStyle)
                }
            }
            GlassPill(
                selected = false,
                onClick = onSaveAsPlaylist,
                modifier = Modifier.height(30.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text("Save Playlist", color = Color.White.copy(alpha = 0.88f), style = QueuePillTextStyle)
            }
            if (SettingsManager.isAutomixEnabled && hasUpcoming && !LyricLinkStore.isActive) {
                GlassPill(
                    selected = true,
                    onClick = onSortDjMix,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Sort DJ Mix", color = Color.White, style = QueuePillTextStyle)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** Shared Liquid Glass Sleep Timer Dialog (replaces both opaque AlertDialogs in QueueBottomSheet.kt). */
@Composable
private fun GlassSleepTimerDialog(
    initialMinutes: Float,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableFloatStateOf(initialMinutes) }
    val accent = LocalAppGlassAccent.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text("Sleep Timer", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "${minutes.roundToInt()} Minutes",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = minutes,
                onValueChange = { minutes = it },
                valueRange = 5f..120f,
                steps = (120 - 5) / 5 - 1,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = accent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    if (SleepTimerManager.isTimerRunning) SleepTimerManager.stopTimer()
                    onDismiss()
                }) {
                    Text(if (SleepTimerManager.isTimerRunning) "Stop Timer" else "Cancel", color = Color.White.copy(alpha = 0.70f))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        SleepTimerManager.startTimer(minutes.roundToInt())
                        onDismiss()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) {
                    Text("Start Timer", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
