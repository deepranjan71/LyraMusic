package com.deep.musicplayer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * SyncedLyricsView - Apple Music Live Synced Karaoke Lyrics View
 * Features auto-centering scroll physics, active line scale & glow, tap-to-seek, and live sync offset controls.
 */
@Composable
fun SyncedLyricsView(
    track: Track?,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit
) {
    var lyricsLines by remember(track?.id) { mutableStateOf<List<LrcLine>>(emptyList()) }
    var isLoading by remember(track?.id) { mutableStateOf(true) }
    var hasSearched by remember(track?.id) { mutableStateOf(false) }
    var lyricsOffsetMs by remember(track?.id) { mutableLongStateOf(0L) }

    val listState = rememberLazyListState()

    LaunchedEffect(track?.id) {
        if (track == null || track.title.isBlank()) {
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        lyricsLines = LyricsRepository.getSyncedLyrics(track.title, track.artist)
        isLoading = false
        hasSearched = true
    }

    val adjustedPositionMs = currentPositionMs + lyricsOffsetMs

    // Active lyric line index based on current playback time + offset
    val activeIndex = remember(adjustedPositionMs, lyricsLines) {
        if (lyricsLines.isEmpty()) -1
        else {
            val index = lyricsLines.indexOfLast { adjustedPositionMs >= it.timestampMs }
            if (index == -1) 0 else index
        }
    }

    // Auto-scroll active lyric line smoothly to center of screen
    LaunchedEffect(activeIndex) {
        if (activeIndex in lyricsLines.indices) {
            listState.animateScrollToItem(
                index = activeIndex,
                scrollOffset = -180
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (lyricsLines.isNotEmpty() && !isLoading) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { lyricsOffsetMs -= 500L },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                ) {
                    Text("-0.5s", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = "Sync Offset: ${String.format(Locale.US, "%.1fs", lyricsOffsetMs / 1000f)}",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.width(12.dp))

                IconButton(
                    onClick = { lyricsOffsetMs += 500L },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                ) {
                    Text("+0.5s", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Loading synced karaoke lyrics...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                }
            }
            lyricsLines.isEmpty() && hasSearched -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No synced lyrics found for this track.",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            }
            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    itemsIndexed(
                        items = lyricsLines,
                        key = { index, line -> "lrc_${line.timestampMs}_$index" }
                    ) { index, line ->
                        val isActive = index == activeIndex
                        val scale by animateFloatAsState(
                            targetValue = if (isActive) 1.08f else 0.98f,
                            animationSpec = tween(300),
                            label = "lyricsScale"
                        )
                        val color by animateColorAsState(
                            targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.35f),
                            animationSpec = tween(300),
                            label = "lyricsColor"
                        )

                        Text(
                            text = line.text,
                            fontSize = if (isActive) 28.sp else 22.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                            color = color,
                            lineHeight = 36.sp,
                            modifier = Modifier
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    shadowElevation = if (isActive) 16f else 0f
                                }
                                .clickable { onSeekTo(line.timestampMs) }
                                .padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
