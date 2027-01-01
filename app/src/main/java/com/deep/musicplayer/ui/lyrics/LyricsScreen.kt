package com.deep.musicplayer.ui.lyrics

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.GeminiLLMManager
import com.deep.musicplayer.LrcLine
import com.deep.musicplayer.LyricsMode
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.LyricsSkeletonScreen
import com.deep.musicplayer.Track
import com.deep.musicplayer.lyrics.EnhancedLrcParser
import com.deep.musicplayer.lyrics.SyllableLyricLine
import com.deep.musicplayer.lyrics.WordTimestamp
import com.deep.musicplayer.rememberDominantColors
import com.deep.musicplayer.rememberHighResTrackArt
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.ui.theme.Motion
import com.deep.musicplayer.ui.theme.rememberReduceMotion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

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
    val lyricsHaze = remember { HazeState() }

    var lines by remember(track.id) { mutableStateOf<List<LrcLine>>(emptyList()) }
    var syllableLines by remember(track.id) { mutableStateOf<List<SyllableLyricLine>>(emptyList()) }
    var plainLyrics by remember(track.id) { mutableStateOf<String?>(null) }
    var isLoading by remember(track.id) { mutableStateOf(true) }

    var mode by remember(track.id) { mutableStateOf(LyricsMode.ORIGINAL) }
    var sub by remember(track.id) { mutableStateOf<List<String>?>(null) }
    var isLoadingSub by remember(track.id) { mutableStateOf(false) }
    var subError by remember(track.id) { mutableStateOf<String?>(null) }

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = track.thumbnailUrl
    )
    val highResArtState = rememberHighResTrackArt(track)
    val displayArtworkUrl = highResArtState.value ?: track.thumbnailUrl

    val backdropRequest = remember(track.thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(track.thumbnailUrl)
            .size(64)
            .crossfade(300)
            .build()
    }

    LaunchedEffect(track.id) {
        isLoading = true
        lines = emptyList()
        syllableLines = emptyList()
        plainLyrics = null

        val durationSec = (track.durationMs / 1000L).toInt()
        val fetched = withContext(Dispatchers.IO) {
            val rawLrc = runCatching {
                LyricsRepository.getRawLrcContent(track.title, track.artist, durationSec)
            }.getOrNull()
            val parsedSyllables =
                if (!rawLrc.isNullOrBlank()) EnhancedLrcParser.parse(rawLrc) else emptyList()
            val synced = runCatching {
                LyricsRepository.getSyncedLyrics(track.title, track.artist, durationSec)
            }.getOrDefault(emptyList())

            val finalSyllables = if (parsedSyllables.isEmpty() && synced.isNotEmpty()) {
                synced.mapIndexed { idx, line ->
                    val nextTs = synced.getOrNull(idx + 1)?.timestampMs ?: (line.timestampMs + 3500L)
                    val endTs = nextTs.coerceIn(line.timestampMs + 600L, line.timestampMs + 6000L)
                    SyllableLyricLine(
                        lineStartMs = line.timestampMs,
                        lineEndMs = endTs,
                        words = listOf(WordTimestamp(line.text, line.timestampMs, endTs))
                    )
                }
            } else {
                parsedSyllables
            }

            val plain = if (finalSyllables.isEmpty() && synced.isEmpty()) {
                runCatching {
                    LyricsRepository.getPlainLyrics(track.title, track.artist, durationSec)
                }.getOrNull()
            } else null

            Triple(synced, finalSyllables, plain)
        }

        lines = fetched.first
        syllableLines = fetched.second
        plainLyrics = fetched.third
        isLoading = false
    }

    LaunchedEffect(track.id, lines, mode) {
        sub = null
        subError = null
        if (mode == LyricsMode.ORIGINAL || lines.isEmpty()) {
            isLoadingSub = false
            return@LaunchedEffect
        }
        if (GeminiLLMManager.apiKey.isBlank()) {
            isLoadingSub = false
            subError = "Add a Gemini API key in Settings for AI lyrics"
            return@LaunchedEffect
        }
        isLoadingSub = true
        val rewritten = withContext(Dispatchers.IO) {
            runCatching {
                LyricsRepository.getRewritten(track.title, track.artist, lines, mode)
            }.getOrNull()
        }
        isLoadingSub = false
        if (rewritten == null) {
            subError = "Couldn't load AI lyrics right now"
        } else {
            sub = rewritten
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val showModeBar = lines.isNotEmpty() && LyricsMode.entries.size > 1
    val topClearance = statusTop + if (showModeBar) 124.dp else 82.dp
    val bottomClearance = navBottom + 96.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(lyricsHaze)
        ) {
            AsyncImage(
                model = backdropRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(48.dp)
                    .alpha(0.42f)
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to dominantColors.primary.copy(alpha = 0.42f),
                            0.55f to dominantColors.background.copy(alpha = 0.80f),
                            1.00f to Color.Black.copy(alpha = 0.96f)
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.14f to Color.Black,
                                0.86f to Color.Black,
                                1.00f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            ) {
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topClearance, bottom = bottomClearance)
                        ) {
                            LyricsSkeletonScreen()
                        }
                    }

                    mode != LyricsMode.ORIGINAL && !sub.isNullOrEmpty() && lines.isNotEmpty() -> {
                        SyncedLrcLyricsList(
                            lines = lines,
                            subtitles = sub,
                            positionProvider = positionProvider,
                            accentColor = dominantColors.accent,
                            onSeekTo = onSeekTo,
                            contentPadding = PaddingValues(
                                top = topClearance + 12.dp,
                                bottom = bottomClearance + 40.dp
                            ),
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    syllableLines.isNotEmpty() -> {
                        IsolatedSyllableLyricsHost(
                            syllableLines = syllableLines,
                            positionProvider = positionProvider,
                            onSeekTo = onSeekTo,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topClearance, bottom = bottomClearance)
                        )
                    }

                    lines.isNotEmpty() -> {
                        SyncedLrcLyricsList(
                            lines = lines,
                            subtitles = sub,
                            positionProvider = positionProvider,
                            accentColor = dominantColors.accent,
                            onSeekTo = onSeekTo,
                            contentPadding = PaddingValues(
                                top = topClearance + 12.dp,
                                bottom = bottomClearance + 40.dp
                            ),
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    !plainLyrics.isNullOrBlank() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    top = topClearance + 12.dp,
                                    bottom = bottomClearance + 32.dp
                                )
                        ) {
                            Text(
                                text = plainLyrics.orEmpty(),
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 34.sp
                            )
                        }
                    }

                    else -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            GlassCard(
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 20.dp)
                            ) {
                                Text(
                                    text = "No lyrics available for this track",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .appGlass(
                            shape = RoundedCornerShape(22.dp),
                            tier = GlassTier.CHROME,
                            haze = lyricsHaze,
                            sampleBackdrop = true
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    AsyncImage(
                        model = displayArtworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                0.6.dp,
                                Color.White.copy(alpha = 0.24f),
                                RoundedCornerShape(10.dp)
                            )
                            .background(Color.White.copy(alpha = 0.10f))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = lyricsHaze,
                            sampleBackdrop = true
                        )
                        .bouncyClick(onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close lyrics",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (showModeBar) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LyricsMode.entries, key = { it.name }) { option ->
                        val active = option == mode
                        val label = remember(option) {
                            option.name.lowercase()
                                .replace('_', ' ')
                                .replaceFirstChar { it.uppercase() }
                        }
                        GlassPill(
                            selected = active,
                            haze = lyricsHaze,
                            sampleBackdrop = true,
                            onClick = { mode = option },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            if (option != LyricsMode.ORIGINAL) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = if (active) 1f else 0.72f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = label,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isLoadingSub || subError != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = lyricsHaze,
                            sampleBackdrop = true
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    if (isLoadingSub) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Text(
                            "Generating AI lyrics...",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp
                        )
                    } else if (subError != null) {
                        Text(
                            subError.orEmpty(),
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = lyricsHaze,
                        sampleBackdrop = true
                    )
                    .bouncyClick(onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = lyricsHaze,
                        sampleBackdrop = true
                    )
                    .bouncyClick(onMoreOptions),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "More options",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun IsolatedSyllableLyricsHost(
    syllableLines: List<SyllableLyricLine>,
    positionProvider: () -> Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppleMusicSyncedLyricsView(
        lyrics = syllableLines,
        currentPositionMs = positionProvider(),
        positionProvider = positionProvider,
        onSeek = onSeekTo,
        accentColor = Color.White,
        modifier = modifier
    )
}

@Composable
private fun SyncedLrcLyricsList(
    lines: List<LrcLine>,
    subtitles: List<String>?,
    positionProvider: () -> Long,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val reduceMotion = rememberReduceMotion()
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reduceMotion

    val activeIndex by remember(lines, positionProvider) {
        derivedStateOf {
            if (lines.isEmpty()) -1
            else {
                val pos = positionProvider()
                val idx = lines.indexOfLast { it.timestampMs <= pos + 300L }
                if (idx == -1) 0 else idx
            }
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem(index = (activeIndex - 2).coerceAtLeast(0))
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = modifier
    ) {
        itemsIndexed(lines, key = { idx, line -> "${line.timestampMs}_$idx" }) { index, line ->
            val distance = if (activeIndex < 0) 0 else abs(index - activeIndex)
            val isActive = distance == 0
            val scrolling = listState.isScrollInProgress

            val alphaAnim by animateFloatAsState(
                targetValue = when {
                    isActive -> 1f
                    scrolling -> 0.65f
                    distance == 1 -> 0.58f
                    distance == 2 -> 0.42f
                    else -> 0.28f
                },
                animationSpec = Motion.smooth(),
                label = "lyricAlpha"
            )
            val scaleAnim by animateFloatAsState(
                targetValue = if (isActive) 1.04f else 0.97f,
                animationSpec = Motion.smooth(),
                label = "lyricScale"
            )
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
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        renderEffect = if (blurAnim > 0.05f) {
                            val px = blurAnim * density
                            BlurEffect(px, px, TileMode.Decal)
                        } else null
                    }
                    .clickable { onSeekTo(line.timestampMs) }
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    text = line.text,
                    fontSize = if (isActive) 26.sp else 22.sp,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                    lineHeight = if (isActive) 34.sp else 30.sp,
                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.85f)
                )
                subtitles?.getOrNull(index)
                    ?.takeIf { it.isNotBlank() && !it.equals(line.text, ignoreCase = true) }
                    ?.let { subLine ->
                        Text(
                            text = subLine,
                            fontSize = if (isActive) 17.sp else 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isActive) accentColor.copy(alpha = 0.95f)
                            else Color.White.copy(alpha = 0.68f),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
            }
        }
    }
}
