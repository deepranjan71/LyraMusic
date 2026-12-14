package com.deep.musicplayer.ui.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.lyrics.SyllableLyricLine
import com.deep.musicplayer.ui.theme.Motion
import kotlin.math.abs

@Composable
fun AppleMusicSyllableLine(
    line: SyllableLyricLine,
    currentPositionMs: Long = 0L,
    positionProvider: () -> Long = { currentPositionMs },
    isActiveLine: Boolean,
    onLineClick: () -> Unit,
    modifier: Modifier = Modifier,
    lineScale: Float? = null,
    lineAlpha: Float? = null,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.28f),
    accentGlowColor: Color = Color.White.copy(alpha = 0.85f),
    fontSize: TextUnit = 28.sp,
    lineHeight: TextUnit = 38.sp,
    paddingVertical: Dp = 12.dp,
    paddingHorizontal: Dp = 24.dp
) {
    val density = LocalDensity.current
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    // Line focus animation: physical soft spring
    val defaultScale by animateFloatAsState(
        targetValue = if (isActiveLine) 1.045f else 1.0f,
        animationSpec = Motion.lyricFocus(),
        label = "lineScale"
    )
    val scale = lineScale ?: defaultScale

    val defaultAlpha by animateFloatAsState(
        targetValue = if (isActiveLine) 1f else 0.28f,
        animationSpec = Motion.lyricCascade(),
        label = "lineAlpha"
    )
    val alpha = lineAlpha ?: defaultAlpha

    val tracking by animateFloatAsState(
        targetValue = if (isActiveLine) 0.3f else 0f,
        animationSpec = Motion.lyricFocus(),
        label = "tracking"
    )

    val liftDp by animateFloatAsState(
        targetValue = if (isActiveLine) -3.5f else 0f,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = 380f
        ),
        label = "lift"
    )

    val currentPos = if (isActiveLine) positionProvider() else currentPositionMs

    val rawCharProgress = if (isActiveLine) {
        calculateCharacterProgress(line, currentPos)
    } else if (currentPos >= line.lineEndMs) {
        line.fullText.length.toFloat()
    } else {
        0f
    }

    // Lock playhead smoothly: snap micro updates to remove frame lag, short ease on seeks / line jumps
    val animatedCharProgress = remember { Animatable(0f) }
    LaunchedEffect(rawCharProgress, isActiveLine) {
        if (!isActiveLine) {
            animatedCharProgress.snapTo(rawCharProgress)
            return@LaunchedEffect
        }
        val delta = abs(rawCharProgress - animatedCharProgress.value)
        if (delta < 0.4f) {
            animatedCharProgress.snapTo(rawCharProgress)
        } else {
            animatedCharProgress.animateTo(
                rawCharProgress,
                animationSpec = tween(90, easing = FastOutSlowInEasing)
            )
        }
    }

    val charProgress = (animatedCharProgress.value + if (isActiveLine) 0.35f else 0f).coerceAtMost(line.fullText.length.toFloat())

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                translationY = with(density) { liftDp.dp.toPx() }
                transformOrigin = TransformOrigin(0.06f, 0.5f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onLineClick
            )
            .padding(vertical = paddingVertical, horizontal = paddingHorizontal)
    ) {
        // --- LAYER 1: BASE DIM TEXT (Always readable, never covered by rectangles) ---
        Text(
            text = line.fullText,
            color = if (isActiveLine) inactiveColor else inactiveColor.copy(alpha = 0.40f),
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            lineHeight = lineHeight,
            letterSpacing = tracking.sp,
            onTextLayout = { textLayoutResult = it },
            modifier = Modifier.fillMaxWidth()
        )

        // --- LAYER 2: ILLUMINATED GLOW TEXT (Clipped to sung character boundaries) ---
        if (isActiveLine && charProgress > 0f) {
            Text(
                text = line.fullText,
                color = activeColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                lineHeight = lineHeight,
                letterSpacing = tracking.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    // Isolate into an offscreen graphics layer so blend modes do not affect the background
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        val layout = textLayoutResult ?: return@drawWithContent
                        val textLength = layout.layoutInput.text.length
                        if (textLength == 0) return@drawWithContent

                        val wholeChar = charProgress.toInt().coerceIn(0, textLength - 1)
                        val fraction = (charProgress - wholeChar).coerceIn(0f, 1f)

                        val activeLineIndex = layout.getLineForOffset(wholeChar)
                        val charBox = layout.getBoundingBox(wholeChar)
                        val sweepX = charBox.left + (charBox.width * fraction)

                        // 1. Draw the illuminated white text only up to the current sweep position
                        for (lineIdx in 0..activeLineIndex) {
                            val lineTop = layout.getLineTop(lineIdx)
                            val lineBottom = layout.getLineBottom(lineIdx)
                            val rightEdge = if (lineIdx == activeLineIndex) sweepX else layout.getLineRight(lineIdx)

                            clipRect(
                                left = 0f,
                                top = lineTop,
                                right = rightEdge,
                                bottom = lineBottom
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        }

                        // 2. Apple Music Leading Edge Glow: Soft, wider playhead halo
                        if (sweepX > 4f) {
                            val featherPx = 42.dp.toPx()
                            val glowAlpha = 0.42f
                            val lineTop = layout.getLineTop(activeLineIndex)
                            val lineBottom = layout.getLineBottom(activeLineIndex)

                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Transparent,
                                        0.35f to accentGlowColor.copy(alpha = glowAlpha * 0.4f),
                                        0.70f to Color.White.copy(alpha = glowAlpha),
                                        1.00f to Color.Transparent
                                    ),
                                    startX = (sweepX - featherPx).coerceAtLeast(0f),
                                    endX = sweepX + featherPx * 0.35f
                                ),
                                topLeft = Offset((sweepX - featherPx).coerceAtLeast(0f), lineTop),
                                size = Size(featherPx * 1.35f, lineBottom - lineTop),
                                blendMode = BlendMode.SrcAtop // Strictly confines color to the text shapes
                            )
                        }
                    }
            )
        }
    }
}

private fun calculateCharacterProgress(line: SyllableLyricLine, currentPositionMs: Long): Float {
    if (currentPositionMs < line.lineStartMs) return 0f
    if (currentPositionMs >= line.lineEndMs) return line.fullText.length.toFloat()

    var runningCharCount = 0
    for (word in line.words) {
        val wordLength = word.word.length
        if (currentPositionMs in word.startMs..word.endMs) {
            val duration = (word.endMs - word.startMs).coerceAtLeast(1L).toFloat()
            val progress = (currentPositionMs - word.startMs).toFloat() / duration
            return runningCharCount + (wordLength * progress.coerceIn(0f, 1f))
        } else if (currentPositionMs > word.endMs) {
            runningCharCount += wordLength + 1 // +1 accounts for the space between words
        }
    }
    return runningCharCount.toFloat()
}
