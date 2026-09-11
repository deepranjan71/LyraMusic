package com.deep.musicplayer

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

sealed interface DownloadStatus {
    object Idle : DownloadStatus
    data class Downloading(val progress: Float) : DownloadStatus
    object Completed : DownloadStatus
}

@Composable
fun AppleMusicPlayerSheet(
    track: Track?,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTrackSelectFromQueue: (Int) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsInline by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var sheetDragOffset by remember { mutableFloatStateOf(0f) }

    var downloadStatus by remember(track) {
        mutableStateOf<DownloadStatus>(
            if (track != null && DownloadedSongsManager.isDownloaded(track)) {
                DownloadStatus.Completed
            } else {
                DownloadStatus.Idle
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            downloadStatus = DownloadStatus.Downloading(0.15f)
            coroutineScope.launch {
                track?.let { trk ->
                    downloadTrackToDevice(context, trk)
                    DownloadedSongsManager.addDownloadedTrack(trk)
                }
                for (p in listOf(0.35f, 0.65f, 0.9f, 1.0f)) {
                    delay(500L)
                    downloadStatus = DownloadStatus.Downloading(p)
                }
                downloadStatus = DownloadStatus.Completed
            }
        } else {
            Toast.makeText(context, "Storage permission is required to download songs", Toast.LENGTH_LONG).show()
            downloadStatus = DownloadStatus.Idle
        }
    }

    // BackHandler to close Queue first if open
    if (showQueueSheet) {
        BackHandler {
            showQueueSheet = false
        }
    }

    // Controls offset shift when Lyrics mode is active
    val controlsShiftPadding by animateDpAsState(
        targetValue = if (showLyricsInline) 16.dp else 0.dp,
        animationSpec = tween(350),
        label = "controlsShiftPadding"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, sheetDragOffset.roundToInt()) }
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF261316),
                        Color(0xFF150A0C),
                        Color.Black
                    )
                )
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { },
                    onDragEnd = {
                        if (sheetDragOffset > 150f) {
                            onClose()
                        } else if (sheetDragOffset < -150f) {
                            showQueueSheet = true
                            sheetDragOffset = 0f
                        } else {
                            sheetDragOffset = 0f
                        }
                    },
                    onDragCancel = {
                        sheetDragOffset = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        sheetDragOffset = sheetDragOffset + dragAmount
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                if (!showLyricsInline) {
                    // --- NORMAL ARTWORK MODE ---
                    // 1. Top Header Bar (Now Playing + Cast & Queue)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Collapse",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Text(
                            text = "Now Playing",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.85f)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { /* Cast */ },
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.15f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cast,
                                    contentDescription = "Cast",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { showQueueSheet = true },
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.15f))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.List,
                                    contentDescription = "Queue",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // 2. Large Album Artwork
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .shadow(24.dp, RoundedCornerShape(20.dp), clip = false)
                    ) {
                        AsyncImage(
                            model = track?.thumbnailUrl,
                            contentDescription = track?.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { showLyricsInline = true }
                        )
                    }

                    // 3. Track Title, Artist & Heart / Like Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = track?.title ?: "Not Playing",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track?.artist ?: "Unknown Artist",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val isTrackLiked = track?.let { LikedSongsManager.isLiked(it) } ?: false
                        IconButton(
                            onClick = { track?.let { LikedSongsManager.toggleLike(it) } },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = if (isTrackLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Like",
                                tint = if (isTrackLiked) Color(0xFFFF2D55) else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                } else {
                    // --- FULL-SCREEN LYRICS MODE (No minimize, No 3-dot) ---
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(top = 12.dp, bottom = 8.dp)
                    ) {
                        SyncedLyricsView(
                            track = track,
                            currentPositionMs = currentPositionMs,
                            onSeekTo = onSeekTo
                        )
                    }

                    // Compact Song Row in Lyrics Mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = track?.thumbnailUrl,
                            contentDescription = track?.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showLyricsInline = false }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track?.title ?: "Not Playing",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track?.artist ?: "Unknown Artist",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { showLyricsInline = false },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.15f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AspectRatio,
                                    contentDescription = "Show Artwork",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            val isTrackLiked = track?.let { LikedSongsManager.isLiked(it) } ?: false
                            IconButton(
                                onClick = { track?.let { LikedSongsManager.toggleLike(it) } },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.15f))
                            ) {
                                Icon(
                                    imageVector = if (isTrackLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Like",
                                    tint = if (isTrackLiked) Color(0xFFFF2D55) else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Three Pill Action Buttons (Lyrics, Save, Downloaded)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Lyrics Pill Button
                    Button(
                        onClick = { showLyricsInline = !showLyricsInline },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = "Lyrics",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Lyrics", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    // Save Pill Button
                    Button(
                        onClick = { showOptionsSheet = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.15f)),
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlaylistAdd,
                            contentDescription = "Save",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Save", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    // Download Pill Button
                    Box(
                        modifier = Modifier
                            .width(140.dp)
                            .height(38.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                when (downloadStatus) {
                                    is DownloadStatus.Completed -> Color(0xFFE5C585)
                                    else -> Color.White.copy(alpha = 0.15f)
                                }
                            )
                            .clickable {
                                if (track != null && DownloadedSongsManager.isDownloaded(track)) {
                                    Toast.makeText(context, "Song already downloaded", Toast.LENGTH_SHORT).show()
                                    return@clickable
                                }
                                if (downloadStatus is DownloadStatus.Idle) {
                                    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        Manifest.permission.READ_MEDIA_AUDIO
                                    } else {
                                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                                    }

                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
                                        downloadStatus = DownloadStatus.Downloading(0.15f)
                                        coroutineScope.launch {
                                            track?.let { trk ->
                                                downloadTrackToDevice(context, trk)
                                                DownloadedSongsManager.addDownloadedTrack(trk)
                                            }
                                            for (p in listOf(0.35f, 0.65f, 0.9f, 1.0f)) {
                                                delay(500L)
                                                downloadStatus = DownloadStatus.Downloading(p)
                                            }
                                            downloadStatus = DownloadStatus.Completed
                                        }
                                    } else {
                                        permissionLauncher.launch(permission)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (downloadStatus is DownloadStatus.Downloading) {
                            val prog = (downloadStatus as DownloadStatus.Downloading).progress
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .fillMaxHeight()
                                    .fillMaxWidth(prog)
                                    .background(Color(0xFFC75B5B).copy(alpha = 0.9f))
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(
                                imageVector = when (downloadStatus) {
                                    is DownloadStatus.Completed -> Icons.Default.CheckCircle
                                    else -> Icons.Default.Download
                                },
                                contentDescription = "Download",
                                tint = if (downloadStatus is DownloadStatus.Completed) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when (downloadStatus) {
                                    is DownloadStatus.Downloading -> "${( (downloadStatus as DownloadStatus.Downloading).progress * 100 ).toInt()}%"
                                    is DownloadStatus.Completed -> "Downloaded"
                                    else -> "Download"
                                },
                                color = if (downloadStatus is DownloadStatus.Completed) Color.Black else Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (downloadStatus is DownloadStatus.Completed) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                // 5. Progress Bar & Audio Quality Info Badge
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = controlsShiftPadding)
                ) {
                    AppleMusicSlider(
                        currentValue = currentPositionMs.toFloat(),
                        totalValue = durationMs.toFloat(),
                        onSeek = { newPos -> onSeekTo(newPos.toLong()) },
                        activeColor = Color.White,
                        inactiveColor = Color.White.copy(alpha = 0.25f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatPlayerTime(currentPositionMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.7f)
                        )

                        // Audio Quality Pill Badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "44.1 kHz • 320 kbps • MP3",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }

                        Text(
                            text = formatPlayerTime(durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }

                // 6. Transport Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Previous Button (Soft Peach Circle)
                    IconButton(
                        onClick = onPrevious,
                        enabled = hasPrevious,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFB3BA).copy(alpha = if (hasPrevious) 1f else 0.4f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            modifier = Modifier.size(36.dp),
                            tint = Color.Black.copy(alpha = 0.85f)
                        )
                    }

                    // Play/Pause Button (Soft Gold / Beige Pill)
                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(Color(0xFFE5C585))
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            modifier = Modifier.size(46.dp),
                            tint = Color.Black.copy(alpha = 0.85f)
                        )
                    }

                    // Next Button (Soft Peach Circle)
                    IconButton(
                        onClick = onNext,
                        enabled = hasNext,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFB3BA).copy(alpha = if (hasNext) 1f else 0.4f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            modifier = Modifier.size(36.dp),
                            tint = Color.Black.copy(alpha = 0.85f)
                        )
                    }
                }

                // 7. Bottom Up Arrow to Open Queue
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp, top = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = { showQueueSheet = true },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowUp,
                            contentDescription = "Open Queue",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }

        // 8. Animated Queue Overlay Sheet (Smooth Pull-Down to Close)
        AnimatedVisibility(
            visible = showQueueSheet,
            enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(350)) + fadeIn(animationSpec = tween(350)),
            exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(400)) + fadeOut(animationSpec = tween(400))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF161213))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    if (dragAmount > 30f) {
                                        showQueueSheet = false
                                    }
                                }
                            )
                        }
                ) {
                    // Top drag pill handle
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(40.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.4f))
                        )
                    }

                    // Header Row ("Next up", track count, Library button)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Next up",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${QueueManager.currentQueue.size} tracks lined up.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.6f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .clickable { showQueueSheet = false }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "Library",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Library",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Queue Track Items List
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(QueueManager.currentQueue) { index, qTrack ->
                            val isCurrent = index == QueueManager.currentIndex
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isCurrent) Color(0xFF3E2D2F) else Color.White.copy(alpha = 0.08f)
                                ),
                                shape = RoundedCornerShape(16.dp),
                                onClick = {
                                    onTrackSelectFromQueue(index)
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DragIndicator,
                                        contentDescription = "Reorder",
                                        tint = Color.White.copy(alpha = 0.5f),
                                        modifier = Modifier.size(20.dp)
                                    )

                                    Spacer(modifier = Modifier.width(8.dp))

                                    AsyncImage(
                                        model = qTrack.thumbnailUrl,
                                        contentDescription = qTrack.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = qTrack.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = qTrack.artist.ifBlank { "<unknown>" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.65f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isCurrent) {
                                            Icon(
                                                imageVector = Icons.Default.GraphicEq,
                                                contentDescription = "Playing",
                                                tint = Color(0xFFE5C585),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { showOptionsSheet = true },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.MoreVert,
                                                contentDescription = "Options",
                                                tint = Color.White.copy(alpha = 0.8f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Options / Track Options Bottom Sheet
    if (showOptionsSheet && track != null) {
        TrackOptionBottomSheet(
            track = track,
            onDismiss = { showOptionsSheet = false }
        )
    }
}

private fun downloadTrackToDevice(context: Context, track: Track) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val streamUrl = MusicRepository.resolveStreamForTrack(track)
            if (!streamUrl.isNullOrEmpty()) {
                val url = URL(streamUrl)
                val connection = url.openConnection() as HttpURLConnection
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                connection.connect()

                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    val fileName = "${track.title} - ${track.artist}.mp3".replace(Regex("[\\\\/:*?\"<>|]"), "")

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val resolver = context.contentResolver
                        val contentValues = ContentValues().apply {
                            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Lyra")
                        }
                        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, contentValues)
                        if (uri != null) {
                            resolver.openOutputStream(uri)?.use { output ->
                                connection.inputStream.use { input ->
                                    input.copyTo(output)
                                }
                            }
                        }
                    } else {
                        val lyraDir = File(Environment.getExternalStorageDirectory(), "Music/Lyra")
                        if (!lyraDir.exists()) lyraDir.mkdirs()
                        val file = File(lyraDir, fileName)
                        connection.inputStream.use { input ->
                            FileOutputStream(file).use { output ->
                                input.copyTo(output)
                            }
                        }
                    }

                    DownloadedSongsManager.addDownloadedTrack(track)

                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Saved to Music/Lyra successfully!", Toast.LENGTH_LONG).show()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Download error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

private fun formatPlayerTime(millis: Long): String {
    val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(millis.coerceAtLeast(0L))
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}
