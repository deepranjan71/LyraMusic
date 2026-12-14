package com.deep.musicplayer.tv.ui

import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.Track

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvPlayerScreen(
    currentTrack: Track?,
    isPlaying: Boolean,
    currentPositionMs: Long,
    totalDurationMs: Long,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isShuffle by remember { mutableStateOf(false) }
    var isRepeat by remember { mutableStateOf(false) }
    var showQueueDrawer by remember { mutableStateOf(false) }

    val upNextList = remember(currentTrack) {
        val q = QueueManager.currentQueue
        val idx = QueueManager.currentIndex
        q.drop((idx + 1).coerceAtLeast(0)).take(6)
    }

    val progressFraction = if (totalDurationMs > 0) {
        (currentPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val remainingMs = (totalDurationMs - currentPositionMs).coerceAtLeast(0L)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SpotifyTvColors.Background)
    ) {
        // 1. Dynamic Ambient Blurred Background Artwork (Spotify TV Style)
        if (!currentTrack?.thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = currentTrack?.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(120.dp)
            )
        }

        // Dark Vignette Radial Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            SpotifyTvColors.Background.copy(alpha = 0.55f),
                            SpotifyTvColors.Background.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        // ===== MAIN CONTENT CONTAINER =====
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            // --- MID SECTION: Album Art & Large Track Info (Matches Image 2) ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Square Artwork Box
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    colors = SurfaceDefaults.colors(containerColor = SpotifyTvColors.CardBackground),
                    modifier = Modifier
                        .size(150.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (!currentTrack?.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = currentTrack?.thumbnailUrl,
                                contentDescription = currentTrack?.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.3f),
                                modifier = Modifier.size(64.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(28.dp))

                // Track Title & Artist Info
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTrack?.title ?: "No track playing",
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = currentTrack?.artist ?: "Select a song to start listening",
                        fontSize = 18.sp,
                        color = SpotifyTvColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // --- BOTTOM SECTION: Scrubber & Control Buttons (Matches Image 2) ---
            Column(modifier = Modifier.fillMaxWidth()) {
                var isScrubberFocused by remember { mutableStateOf(false) }

                // Interactive Wide Scrubber Line
                Surface(
                    onClick = onPlayPause,
                    shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(6.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        focusedContainerColor = Color.White.copy(alpha = 0.06f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .onFocusChanged { isScrubberFocused = it.isFocused }
                        .onKeyEvent { keyEvent ->
                            if (keyEvent.type == KeyEventType.KeyDown) {
                                when (keyEvent.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                                        onSeekTo((currentPositionMs - 10_000L).coerceAtLeast(0L))
                                        true
                                    }
                                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                        onSeekTo((currentPositionMs + 10_000L).coerceAtMost(totalDurationMs))
                                        true
                                    }
                                    else -> false
                                }
                            } else false
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isScrubberFocused) 8.dp else 4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.20f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progressFraction)
                                    .fillMaxHeight()
                                    .background(if (isScrubberFocused) SpotifyTvColors.GreenPrimary else Color.White)
                            )
                        }
                    }
                }

                // Time Labels Row (00:43 on Left, -03:14 on Right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime(currentPositionMs),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Text(
                        text = "-${formatTime(remainingMs)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Playback Controls Row (Matches Image 2 Bottom Row)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Controls Group (Play/Pause, Previous, Next, Shuffle, Repeat)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Large Play/Pause Button (Spotify TV Style: White Circle, Black Icon)
                        Surface(
                            onClick = onPlayPause,
                            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = Color.White,
                                focusedContainerColor = SpotifyTvColors.GreenPrimary,
                                contentColor = Color.Black,
                                focusedContentColor = Color.Black
                            ),
                            modifier = Modifier.size(60.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        // Previous Track Button
                        Surface(
                            onClick = onPrevious,
                            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = SpotifyTvColors.SurfacePill,
                                focusedContainerColor = Color.White,
                                contentColor = Color.White,
                                focusedContentColor = Color.Black
                            ),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.SkipPrevious, "Previous", modifier = Modifier.size(24.dp))
                            }
                        }

                        // Next Track Button
                        Surface(
                            onClick = onNext,
                            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = SpotifyTvColors.SurfacePill,
                                focusedContainerColor = Color.White,
                                contentColor = Color.White,
                                focusedContentColor = Color.Black
                            ),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.SkipNext, "Next", modifier = Modifier.size(24.dp))
                            }
                        }

                        // Shuffle Button
                        Surface(
                            onClick = {
                                isShuffle = !isShuffle
                                Toast.makeText(context, if (isShuffle) "Shuffle On" else "Shuffle Off", Toast.LENGTH_SHORT).show()
                            },
                            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = if (isShuffle) SpotifyTvColors.GreenPrimary else SpotifyTvColors.SurfacePill,
                                focusedContainerColor = Color.White,
                                contentColor = if (isShuffle) Color.Black else Color.White,
                                focusedContentColor = Color.Black
                            ),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Shuffle, "Shuffle", modifier = Modifier.size(20.dp))
                            }
                        }

                        // Repeat Button
                        Surface(
                            onClick = {
                                isRepeat = !isRepeat
                                Toast.makeText(context, if (isRepeat) "Repeat On" else "Repeat Off", Toast.LENGTH_SHORT).show()
                            },
                            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = if (isRepeat) SpotifyTvColors.GreenPrimary else SpotifyTvColors.SurfacePill,
                                focusedContainerColor = Color.White,
                                contentColor = if (isRepeat) Color.Black else Color.White,
                                focusedContentColor = Color.Black
                            ),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Repeat, "Repeat", modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    // Right Controls Group: "Queue" & "Dark Mode" Pill Buttons (Matches Image 2)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Queue Pill Button
                        Surface(
                            onClick = { showQueueDrawer = !showQueueDrawer },
                            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(20.dp)),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = if (showQueueDrawer) SpotifyTvColors.GreenPrimary else SpotifyTvColors.SurfacePill,
                                focusedContainerColor = Color.White,
                                contentColor = if (showQueueDrawer) Color.Black else Color.White,
                                focusedContentColor = Color.Black
                            ),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QueueMusic,
                                    contentDescription = "Queue",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Queue",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Dark Mode / Lyrics Pill Button
                        Surface(
                            onClick = {
                                Toast.makeText(context, "Dark Mode Active", Toast.LENGTH_SHORT).show()
                            },
                            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(20.dp)),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = SpotifyTvColors.SurfacePill,
                                focusedContainerColor = Color.White,
                                contentColor = Color.White,
                                focusedContentColor = Color.Black
                            ),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NightsStay,
                                    contentDescription = "Dark Mode",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Dark Mode",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Optional Up Next Queue Overlay Drawer
        if (showQueueDrawer && upNextList.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(360.dp)
                    .background(SpotifyTvColors.CardBackground.copy(alpha = 0.95f))
                    .padding(24.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "UP NEXT QUEUE",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = SpotifyTvColors.GreenPrimary,
                            letterSpacing = 1.sp
                        )

                        Surface(
                            onClick = { showQueueDrawer = false },
                            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                            colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Close, "Close", tint = Color.White)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(upNextList) { idx, nextTrack ->
                            Surface(
                                onClick = { onSelectQueueIndex(QueueManager.currentIndex + 1 + idx) },
                                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = SpotifyTvColors.SurfacePill,
                                    focusedContainerColor = SpotifyTvColors.SurfacePillFocused
                                ),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)
                                ) {
                                    AsyncImage(
                                        model = nextTrack.thumbnailUrl,
                                        contentDescription = null,
                                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(6.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = nextTrack.title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = nextTrack.artist,
                                            fontSize = 11.sp,
                                            color = SpotifyTvColors.TextSecondary,
                                            maxLines = 1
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

private fun formatTime(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format("%02d:%02d", min, sec)
}
