package com.deep.musicplayer.ui.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.deep.musicplayer.LyricDisplayMode
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.lyrics.SyllableLyricLine
import com.deep.musicplayer.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun AppleMusicSyncedLyricsView(
    lyrics: List<SyllableLyricLine>,
    currentPositionMs: Long = 0L,
    positionProvider: () -> Long = { currentPositionMs },
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Color.White
) {
    val listState = rememberLazyListState()
    val isGlowMode = SettingsManager.lyricDisplayMode == LyricDisplayMode.GLOW

    val activeIndex by remember(lyrics) {
        derivedStateOf {
            val pos = positionProvider()
            val idx = lyrics.indexOfLast { pos >= it.lineStartMs }
            if (idx == -1) 0 else idx
        }
    }

    // Auto-scroll with dead-zone, intentional short lag and physical spring
    LaunchedEffect(activeIndex) {
        if (lyrics.isEmpty() || activeIndex !in lyrics.indices) return@LaunchedEffect
        delay(55)

        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == activeIndex } ?: run {
            listState.animateScrollToItem(
                index = activeIndex,
                scrollOffset = -info.viewportSize.height / 3
            )
            return@LaunchedEffect
        }

        val center = info.viewportStartOffset + info.viewportSize.height / 2
        val itemCenter = item.offset + item.size / 2
        val delta = itemCenter - center

        // Gently re-center only if line has drifted past 12% of the viewport height
        if (abs(delta) > info.viewportSize.height * 0.12f) {
            listState.animateScrollBy(
                value = delta.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 220f
                )
            )
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 180.dp, bottom = 240.dp),
        modifier = modifier.fillMaxSize()
    ) {
        itemsIndexed(lyrics, key = { index, item -> "${item.lineStartMs}_$index" }) { index, line ->
            val isActive = index == activeIndex
            val distance = abs(index - activeIndex)
            val focus = when (distance) {
                0 -> 1f
                1 -> 0.55f
                2 -> 0.32f
                else -> 0.18f
            }

            val targetScale = lerp(0.97f, 1.045f, focus)
            val scale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = Motion.lyricFocus(),
                label = "focusScale"
            )

            val targetAlpha = lerp(0.18f, 1f, focus)
            val alpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = Motion.lyricCascade(),
                label = "focusAlpha"
            )

            if (isGlowMode) {
                // 1. Syllable/Word-by-word Glowing Apple Music line
                AppleMusicSyllableLine(
                    line = line,
                    currentPositionMs = positionProvider(),
                    positionProvider = positionProvider,
                    isActiveLine = isActive,
                    lineScale = scale,
                    lineAlpha = alpha,
                    activeColor = Color.White,
                    accentGlowColor = Color.White.copy(alpha = 0.85f),
                    onLineClick = { onSeek(line.lineStartMs) }
                )
            } else {
                // 2. Classic Line-by-Line Highlight
                ClassicLyricLine(
                    text = line.fullText,
                    isActive = isActive,
                    lineScale = scale,
                    lineAlpha = alpha,
                    onLineClick = { onSeek(line.lineStartMs) }
                )
            }
        }
    }
}

/** Standard Apple Music line-by-line highlight (No syllable sweep) */
@Composable
fun ClassicLyricLine(
    text: String,
    isActive: Boolean,
    lineScale: Float? = null,
    lineAlpha: Float? = null,
    onLineClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val defaultScale by animateFloatAsState(
        targetValue = if (isActive) 1.045f else 0.985f,
        animationSpec = Motion.lyricFocus(),
        label = "classicScale"
    )
    val scale = lineScale ?: defaultScale

    val defaultAlpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0.22f,
        animationSpec = Motion.lyricCascade(),
        label = "classicAlpha"
    )
    val alpha = lineAlpha ?: defaultAlpha

    val textColor by animateColorAsState(
        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.22f),
        animationSpec = Motion.lyricCascade(),
        label = "classicColor"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin(0.06f, 0.5f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onLineClick
            )
            .padding(vertical = 12.dp, horizontal = 24.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 38.sp
        )
    }
}
