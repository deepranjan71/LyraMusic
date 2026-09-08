package com.deep.musicplayer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SyncedLyricsView(
    track: Track?,
    currentPositionMs: Long,
    onSeekTo: (Long) -> Unit
) {
    var lyricsLines by remember(track?.id) { mutableStateOf<List<LrcLine>>(emptyList()) }
    var isLoading by remember(track?.id) { mutableStateOf(true) }
    var hasSearched by remember(track?.id) { mutableStateOf(false) }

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

    // Active lyric line index based on current playback time
    val activeIndex = remember(currentPositionMs, lyricsLines) {
        if (lyricsLines.isEmpty()) -1
        else {
            val index = lyricsLines.indexOfLast { currentPositionMs >= it.timestampMs }
            if (index == -1) 0 else index
        }
    }

    // Auto-scroll to active line smoothly
    LaunchedEffect(activeIndex) {
        if (activeIndex in lyricsLines.indices) {
            listState.animateScrollToItem(
                index = activeIndex,
                scrollOffset = -150
            )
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                itemsIndexed(
                    items = lyricsLines,
                    key = { index, line -> "lrc_${line.timestampMs}_$index" }
                ) { index, line ->
                    val isActive = index == activeIndex
                    val scale by animateFloatAsState(
                        targetValue = if (isActive) 1.08f else 1.0f,
                        animationSpec = tween(300),
                        label = "lyricsScale"
                    )
                    val color by animateColorAsState(
                        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.4f),
                        animationSpec = tween(300),
                        label = "lyricsColor"
                    )

                    Text(
                        text = line.text,
                        fontSize = if (isActive) 26.sp else 20.sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                        color = color,
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clickable { onSeekTo(line.timestampMs) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}