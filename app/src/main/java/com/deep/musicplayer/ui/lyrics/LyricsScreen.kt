package com.deep.musicplayer.ui.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import android.os.Build
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import com.deep.musicplayer.lyrics.EnhancedLrcParser
import com.deep.musicplayer.lyrics.SyllableLyricLine
import com.deep.musicplayer.lyrics.WordTimestamp
import com.deep.musicplayer.ui.theme.Motion
import com.deep.musicplayer.ui.theme.rememberReduceMotion
import kotlin.math.abs
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.deep.musicplayer.GeminiLLMManager
import com.deep.musicplayer.LyricsMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.LrcLine
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.LyricsSkeletonScreen
import com.deep.musicplayer.Track
import com.deep.musicplayer.rememberDominantColors
import com.deep.musicplayer.rememberHighResTrackArt
import kotlinx.coroutines.launch

@Composable
fun LyricsScreen(
    track: Track,
    currentPositionMs: Long = 0L,
    positionProvider: () -> Long = { currentPositionMs },
    totalDurationMs: Long = track.durationMs,
    isPlaying: Boolean = false,
    onPlayPause: () -> Unit = {},
    onSeekTo: (Long) -> Unit,
    onClose: () -> Unit = {},
    onMoreOptions: () -> Unit = {},
    onDismiss: () -> Unit = onClose,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val reduceMotion = rememberReduceMotion()

    var lines by remember { mutableStateOf<List<LrcLine>>(emptyList()) }
    var syllableLines by remember { mutableStateOf<List<SyllableLyricLine>>(emptyList()) }
    var plainLyrics by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    var mode by remember { mutableStateOf(LyricsMode.ORIGINAL) }
    var sub by remember { mutableStateOf<List<String>?>(null) }
    var subError by remember { mutableStateOf<String?>(null) }

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = track.thumbnailUrl
    )

    val highResArtState = rememberHighResTrackArt(track)
    val displayArtworkUrl = highResArtState.value ?: track.thumbnailUrl

    LaunchedEffect(track.id) {
        isLoading = true
        val rawLrc = LyricsRepository.getRawLrcContent(
            title = track.title,
            artist = track.artist,
            durationSec = (track.durationMs / 1000L).toInt()
        )
        if (!rawLrc.isNullOrBlank()) {
            syllableLines = EnhancedLrcParser.parse(rawLrc)
        }
        lines = LyricsRepository.getSyncedLyrics(
            title = track.title,
            artist = track.artist,
            durationSec = (track.durationMs / 1000L).toInt()
        )
        if (syllableLines.isEmpty() && lines.isNotEmpty()) {
            syllableLines = lines.map { line ->
                SyllableLyricLine(
                    lineStartMs = line.timestampMs,
                    lineEndMs = line.timestampMs + 3500L,
                    words = listOf(WordTimestamp(line.text, line.timestampMs, line.timestampMs + 3500L))
                )
            }
        }
        plainLyrics = if (syllableLines.isEmpty() && lines.isEmpty()) {
            LyricsRepository.getPlainLyrics(
                title = track.title,
                artist = track.artist,
                durationSec = (track.durationMs / 1000L).toInt()
            )
        } else null
        isLoading = false
    }

    LaunchedEffect(lines, mode) {
        sub = null
        subError = null
        if (mode == LyricsMode.ORIGINAL || lines.isEmpty()) return@LaunchedEffect
        if (GeminiLLMManager.apiKey.isBlank()) {
            subError = "Add a Gemini API key in Settings for AI lyrics"
            return@LaunchedEffect
        }
        sub = LyricsRepository.getRewritten(track.title, track.artist, lines, mode)
        if (sub == null) subError = "Couldn't load AI lyrics right now"
    }

    val activeIndex by remember(currentPositionMs, lines) {
        derivedStateOf {
            if (lines.isEmpty()) -1
            else {
                val idx = lines.indexOfLast { it.timestampMs <= currentPositionMs + 300L }
                if (idx == -1) 0 else idx
            }
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && !listState.isScrollInProgress) {
            coroutineScope.launch {
                listState.animateScrollToItem(
                    index = (activeIndex - 2).coerceAtLeast(0)
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Full-bleed Blurred Background Cover
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur(90.dp)
                .alpha(0.40f)
        )

        // Gradient Backdrop Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            dominantColors.primary.copy(alpha = 0.5f),
                            dominantColors.background.copy(alpha = 0.85f),
                            Color.Black.copy(alpha = 0.95f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            // Header Row: Apple Music Mini Album Art + Track Title & Artist
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.1f))
                    ) {
                        AsyncImage(
                            model = displayArtworkUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = track.artist,
                            fontSize = 14.sp,
                            color = Color.White.copy(alpha = 0.70f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                ) {
                    LyricsSkeletonScreen()
                }
            } else if (syllableLines.isNotEmpty()) {
                AppleMusicSyncedLyricsView(
                    lyrics = syllableLines,
                    currentPositionMs = positionProvider(),
                    positionProvider = positionProvider,
                    onSeek = onSeekTo,
                    accentColor = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else if (lines.isEmpty()) {
                val plainText = plainLyrics
                if (!plainText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 16.dp, horizontal = 8.dp)
                        ) {
                            Text(
                                text = plainText,
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 32.sp
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No lyrics available",
                            color = Color.White.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 20.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    itemsIndexed(lines, key = { _, line -> line.timestampMs }) { index, line ->
                        val distance = if (activeIndex < 0) 0 else abs(index - activeIndex)
                        val isActive = distance == 0
                        // While the user scrolls, show every line clearly (like Apple Music)
                        val scrolling = listState.isScrollInProgress
                        val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reduceMotion

                        val alphaAnim by animateFloatAsState(
                            targetValue = when {
                                isActive -> 1f
                                scrolling -> 0.6f
                                distance == 1 -> 0.62f
                                distance == 2 -> 0.46f
                                else -> 0.34f
                            },
                            animationSpec = Motion.smooth(),
                            label = "lyricAlpha"
                        )
                        val scaleAnim by animateFloatAsState(
                            targetValue = if (isActive) 1.04f else 0.97f,
                            animationSpec = Motion.smooth(),
                            label = "lyricScale"
                        )
                        // Blur radius in dp: sharp on active line, limit GPU blur pass to within ±3 lines
                        val blurAnim by animateFloatAsState(
                            targetValue = if (!canBlur || isActive || scrolling || distance > 3) 0f
                            else distance * 1.4f,
                            animationSpec = Motion.smooth(),
                            label = "lyricBlur"
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = alphaAnim
                                    scaleX = scaleAnim
                                    scaleY = scaleAnim
                                    // Scale from the left edge so lines grow in place instead of drifting
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    renderEffect = if (blurAnim > 0.05f) {
                                        val px = blurAnim * density
                                        BlurEffect(px, px, TileMode.Decal)
                                    } else null
                                }
                                .clickable {
                                    onSeekTo(line.timestampMs)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = line.text,
                                fontSize = if (isActive) 26.sp else 22.sp,
                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                color = if (isActive) dominantColors.accent else Color.White
                            )
                            sub?.getOrNull(index)
                                ?.takeIf { it.isNotBlank() && !it.equals(line.text, ignoreCase = true) }
                                ?.let { subLine ->
                                    Text(
                                        text = subLine,
                                        fontSize = if (isActive) 17.sp else 15.sp,
                                        color = Color.White.copy(alpha = 0.75f),
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                        }
                    }
                }
            }
        }
    }
}
