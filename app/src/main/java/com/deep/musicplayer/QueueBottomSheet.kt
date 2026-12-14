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
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.automix.AutomixCompatibilityAnalyzer
import com.deep.musicplayer.automix.AutomixEngine
import androidx.compose.material.icons.rounded.MoreVert
import com.deep.musicplayer.automix.LyricLinkStore
import com.deep.musicplayer.ui.applemusic.SongMenuActions
import com.deep.musicplayer.ui.applemusic.SongMenuContext
import com.deep.musicplayer.ui.applemusic.SongMenuHost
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

    val totalQueueDurationMs = remember(mutableQueue.size) {
        mutableQueue.sumOf { it.durationMs }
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
        LyraQueueHeader(
            currentTrack = currentTrack,
            isLiked = isLiked,
            isLocked = isQueueLocked,
            songCount = mutableQueue.size,
            totalDurationMs = totalQueueDurationMs,
            isShuffleOn = QueueManager.isShuffleEnabled,
            repeatMode = QueueManager.repeatMode,
            isAutoplayOn = QueueManager.isAutoplayEnabled,
            onToggleLike = { currentTrack?.let { LikedSongsManager.toggleLike(it) } },
            onToggleLock = {
                isQueueLocked = !isQueueLocked
                Toast.makeText(context, if (isQueueLocked) "Queue locked" else "Queue unlocked", Toast.LENGTH_SHORT).show()
            },
            onToggleShuffle = { QueueManager.toggleShuffle() },
            onToggleRepeat = { QueueManager.cycleRepeatMode() },
            onToggleAutoplay = { QueueManager.isAutoplayEnabled = !QueueManager.isAutoplayEnabled },
            onOpenSleepTimer = { showSleepTimerDialog = true },
            onDismiss = onDismiss
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Queue actions
        if (mutableQueue.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val hasUpcoming = QueueManager.currentIndex < mutableQueue.size - 1
                TextButton(
                    enabled = hasUpcoming && !isQueueLocked,
                    onClick = {
                        QueueManager.clearUpcoming()
                        Toast.makeText(context, "Upcoming songs cleared", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Clear upcoming", color = Color.White.copy(alpha = if (hasUpcoming && !isQueueLocked) 0.9f else 0.4f))
                }
                TextButton(
                    onClick = {
                        val name = "Queue " + SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
                            .format(Date())
                        val created = PlaylistManager.createPlaylistWithTracks(name, QueueManager.currentQueue)
                        Toast.makeText(
                            context,
                            if (created != null) "Saved as \"$name\"" else "Couldn't save playlist",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Text("Save as playlist", color = Color.White.copy(alpha = 0.9f))
                }
                if (SettingsManager.isAutomixEnabled && hasUpcoming && !LyricLinkStore.isActive) {
                    TextButton(
                        onClick = {
                            if (QueueManager.optimizeUpcomingQueueForAutomix()) {
                                Toast.makeText(context, "⚡ Queue sorted by DJ BPM & Key compatibility!", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Text("⚡ Sort DJ Mix", color = Color(0xFF00E676))
                    }
                }
            }
        }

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
                                    QueueManager.removeAt(index)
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
                                        QueueManager.removeAt(index)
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
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("Sleep Timer", fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${sleepTimerValue.roundToInt()} Minutes",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Slider(
                        value = sleepTimerValue,
                        onValueChange = { sleepTimerValue = it },
                        valueRange = 5f..120f,
                        steps = (120 - 5) / 5 - 1,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        SleepTimerManager.startTimer(sleepTimerValue.roundToInt())
                        showSleepTimerDialog = false
                    }
                ) { Text("Start Timer") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        SleepTimerManager.stopTimer()
                        showSleepTimerDialog = false
                    }
                ) { Text(if (SleepTimerManager.isTimerRunning) "Stop Timer" else "Cancel") }
            }
        )
    }
}

/**
 * Lyra Queue Current Song Header with Connected Toggle Controls
 */
@Composable
private fun LyraQueueHeader(
    currentTrack: Track?,
    isLiked: Boolean,
    isLocked: Boolean,
    songCount: Int,
    totalDurationMs: Long,
    isShuffleOn: Boolean,
    repeatMode: Int,
    isAutoplayOn: Boolean,
    onToggleLike: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Drag Handle Pill
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 44.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.35f))
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Top Song Card Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AsyncImage(
                model = currentTrack?.thumbnailUrl.orEmpty(),
                contentDescription = currentTrack?.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.DarkGray)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = currentTrack?.title?.ifBlank { "Now Playing" } ?: "Not Playing",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color.White
                )
                Text(
                    text = currentTrack?.artist?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }

            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Like",
                    tint = if (isLiked) SpatialFlowColors.AccentNeutral else Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Dismiss",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Middle Status Pill Row: Lock, Sleep Timer, Song Count & Total Duration
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleLock,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = "Lock Queue",
                        tint = if (isLocked) SpatialFlowColors.AccentNeutral else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onOpenSleepTimer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = "Sleep Timer",
                        tint = if (SleepTimerManager.isTimerRunning) SpatialFlowColors.AccentNeutral else Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = "$songCount tracks • ${formatQueueDuration(totalDurationMs)}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.padding(end = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Connected Toggle Control Buttons (Shuffle, Repeat, Autoplay)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val activeColor = SpatialFlowColors.AccentNeutral
            val inactiveColor = Color.White.copy(alpha = 0.12f)

            // Shuffle Button
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggleShuffle() },
                color = if (isShuffleOn) activeColor else inactiveColor
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Shuffle",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            // Repeat Button
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggleRepeat() },
                color = if (repeatMode > 0) activeColor else inactiveColor
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (repeatMode) {
                            2 -> Icons.Default.RepeatOne
                            else -> Icons.Default.Repeat
                        },
                        contentDescription = "Repeat",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (repeatMode) {
                            2 -> "One"
                            1 -> "All"
                            else -> "Repeat"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            // Autoplay Button
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onToggleAutoplay() },
                color = if (isAutoplayOn) activeColor else inactiveColor
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AllInclusive,
                        contentDescription = "Autoplay",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Autoplay",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // "Up Next" Section Subtitle
        Text(
            text = "Up Next",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Autoplay similar songs when queue ends",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.55f)
        )

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.1f), thickness = 1.dp)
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
    val activeBg = activeAccentColor
        .copy(alpha = 1f)
        .let { c ->
            Color(
                red = c.red * 0.35f,
                green = c.green * 0.35f,
                blue = c.blue * 0.35f,
                alpha = 0.72f
            )
        }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isPlayingNow -> activeBg
                isDragging -> Color.White.copy(alpha = 0.14f)
                else -> Color.Transparent
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                if (isPlayingNow) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        PlayingIndicatorBox(
                            isActive = true,
                            isPlaying = true,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isPlayingNow) FontWeight.Bold else FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee()
                )
                Spacer(modifier = Modifier.height(2.dp))
                val automixTag = remember(track.id, SettingsManager.isAutomixEnabled) {
                    if (SettingsManager.isAutomixEnabled) {
                        val analysis = AutomixEngine.getOrEstimateAnalysis(track)
                        val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(analysis.key) ?: analysis.key
                        "${analysis.bpm.toInt()} BPM • $camelot"
                    } else null
                }
                Text(
                    text = if (automixTag != null) "${track.artist}  •  ⚡ $automixTag" else track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = if (isPlayingNow) 0.85f else 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee()
                )
            }

            if (!isLocked) {
                val iconTint = Color.White.copy(alpha = 0.55f)

                IconButton(onClick = onMore, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Options",
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove",
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))

                IconButton(
                    onClick = {},
                    modifier = dragHandleModifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Drag to reorder",
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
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
    val totalQueueDurationMs = remember(mutableQueue.size) { mutableQueue.sumOf { it.durationMs } }

    LazyColumn(
        state = lazyListState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "queue_header") {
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
            key = { _, track -> track.id }
        ) { index, track ->
            ReorderableItem(state = reorderableState, key = track.id) { isDragging ->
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
                            QueueManager.removeAt(index)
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
                            if (!isQueueLocked) QueueManager.removeAt(index)
                            else Toast.makeText(context, "Queue is locked", Toast.LENGTH_SHORT).show()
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
                                    modifier = Modifier.padding(end = 20.dp).alpha(iconAlpha)
                                )
                            }
                        },
                        content = { trackRow() }
                    )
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
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("Sleep Timer", fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${sleepTimerValue.roundToInt()} Minutes",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Slider(
                        value = sleepTimerValue,
                        onValueChange = { sleepTimerValue = it },
                        valueRange = 5f..120f,
                        steps = (120 - 5) / 5 - 1,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    SleepTimerManager.startTimer(sleepTimerValue.roundToInt())
                    showSleepTimerDialog = false
                }) { Text("Start Timer") }
            },
            dismissButton = {
                TextButton(onClick = {
                    SleepTimerManager.stopTimer()
                    showSleepTimerDialog = false
                }) { Text(if (SleepTimerManager.isTimerRunning) "Stop Timer" else "Cancel") }
            }
        )
    }
}

/** Compact "Playing Next" header: title + stats, lock / sleep timer, shuffle / repeat / autoplay, list actions. */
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
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Playing Next",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    "$songCount tracks • ${formatQueueDuration(totalDurationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
            IconButton(onClick = onToggleLock, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = "Lock Queue",
                    tint = if (isLocked) SpatialFlowColors.AccentNeutral else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onOpenSleepTimer, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Default.Bedtime,
                    contentDescription = "Sleep Timer",
                    tint = if (SleepTimerManager.isTimerRunning) SpatialFlowColors.AccentNeutral else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            QueueToggleChip(Icons.Default.Shuffle, "Shuffle", isShuffleOn, onToggleShuffle)
            QueueToggleChip(
                if (repeatMode == 2) Icons.Default.RepeatOne else Icons.Default.Repeat,
                when (repeatMode) { 2 -> "One"; 1 -> "All"; else -> "Repeat" },
                repeatMode > 0,
                onToggleRepeat
            )
            QueueToggleChip(Icons.Default.AllInclusive, "Autoplay", isAutoplayOn, onToggleAutoplay)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(enabled = hasUpcoming && !isLocked, onClick = onClearUpcoming) {
                Text("Clear upcoming", color = Color.White.copy(alpha = if (hasUpcoming && !isLocked) 0.9f else 0.4f))
            }
            TextButton(onClick = onSaveAsPlaylist) {
                Text("Save as playlist", color = Color.White.copy(alpha = 0.9f))
            }
            if (SettingsManager.isAutomixEnabled && hasUpcoming && !LyricLinkStore.isActive) {
                TextButton(onClick = onSortDjMix) {
                    Text("⚡ Sort DJ Mix", color = Color(0xFF00E676))
                }
            }
        }
    }
}

@Composable
private fun RowScope.QueueToggleChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .weight(1f)
            .height(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        color = if (active) SpatialFlowColors.AccentNeutral else Color.White.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
