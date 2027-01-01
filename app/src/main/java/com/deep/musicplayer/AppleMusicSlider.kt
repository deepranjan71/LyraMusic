package com.deep.musicplayer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.ui.theme.Motion
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Apple Music iOS Capsule Slider - Used for both Progress Scrubber and System Volume
 * Features bouncy expansion physics, drag haptics, rounded capsule track, and floating glass time bubble tooltip.
 */
@Composable
fun AppleMusicSlider(
    currentValue: Float,
    totalValue: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    isWavy: Boolean = false,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.22f)
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var isDragging by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var containerWidthPx by remember { mutableFloatStateOf(1f) }
    var tooltipWidthPx by remember { mutableFloatStateOf(with(density) { 56.dp.toPx() }) }
    var lastHapticTime by remember { mutableLongStateOf(0L) }

    val wavePhaseState = if (isWavy && isPlaying) {
        val waveTransition = rememberInfiniteTransition(label = "waveTransition")
        waveTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wavePhase"
        )
    } else {
        null
    }

    val touched = isDragging || isPressed
    val trackHeightDp = animateFloatAsState(
        targetValue = if (touched) 9f else 5.5f,
        animationSpec = Motion.bouncy(),
        label = "seekTrackHeight"
    )
    val thumbRadiusDp = animateFloatAsState(
        targetValue = if (touched) 10f else 6f,
        animationSpec = Motion.bouncy(),
        label = "seekThumbRadius"
    )

    val safeTotal = totalValue.coerceAtLeast(1f)
    val latestSafeTotal by rememberUpdatedState(safeTotal)
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestHaptic by rememberUpdatedState(haptic)
    val progressFraction = (dragFraction ?: (currentValue / safeTotal)).coerceIn(0f, 1f)

    val currentMs = (progressFraction * safeTotal).toLong()
    val elapsedText = remember(currentMs) {
        val totalSec = (currentMs / 1000).coerceAtLeast(0)
        val m = totalSec / 60
        val s = totalSec % 60
        String.format(Locale.US, "%02d:%02d", m, s)
    }

    val showTimeTooltip = touched && safeTotal > 30f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    containerWidthPx = width
                    isPressed = true
                    isDragging = false
                    var currentFraction = (down.position.x / width).coerceIn(0f, 1f)
                    dragFraction = currentFraction
                    latestHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                    val pointerId = down.id
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        if (change.position != down.position) {
                            isDragging = true
                        }
                        val nextFraction = (change.position.x / width).coerceIn(0f, 1f)
                        if (nextFraction != currentFraction) {
                            currentFraction = nextFraction
                            dragFraction = nextFraction
                            val now = System.currentTimeMillis()
                            if (now - lastHapticTime > 40L) {
                                lastHapticTime = now
                                latestHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        change.consume()
                    }

                    if (!cancelled) {
                        latestOnSeek(currentFraction * latestSafeTotal)
                    }
                    dragFraction = null
                    isPressed = false
                    isDragging = false
                }
            }
    ) {
        // Floating Glass Time Tooltip Bubble while dragging progress
        AnimatedVisibility(
            visible = showTimeTooltip,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Box(
                modifier = Modifier
                    .onSizeChanged { if (it.width > 0) tooltipWidthPx = it.width.toFloat() }
                    .offset {
                        val maxX = (containerWidthPx - tooltipWidthPx).coerceAtLeast(0f)
                        val targetX = (containerWidthPx * progressFraction - tooltipWidthPx / 2f).coerceIn(0f, maxX)
                        IntOffset(targetX.roundToInt(), -38.dp.roundToPx())
                    }
                    .shadow(8.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E1E22))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = elapsedText,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Canvas(modifier = Modifier.matchParentSize()) {
            containerWidthPx = size.width
            val canvasWidth = size.width
            val centerY = size.height / 2f
            val trackHeight = trackHeightDp.value.dp.toPx()
            val thumbRadius = thumbRadiusDp.value.dp.toPx()

            val activeWidth = (canvasWidth * progressFraction).coerceIn(0f, canvasWidth)

            // 1. Inactive Track Line
            drawLine(
                color = inactiveColor,
                start = Offset(0f, centerY),
                end = Offset(canvasWidth, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            // 2. Active Track Line (Straight or Wavy)
            if (activeWidth > 0f) {
                if (isWavy && isPlaying) {
                    val waveLength = 24.dp.toPx()
                    val waveAmplitude = 3.5f.dp.toPx()
                    val phase = wavePhaseState?.value ?: 0f
                    val wavePath = Path().apply {
                        moveTo(0f, centerY)
                        var x = 0f
                        val halfWavelength = waveLength / 2f
                        while (x < activeWidth) {
                            val nextX = (x + halfWavelength).coerceAtMost(activeWidth)
                            val controlX = x + (nextX - x) / 2f
                            val currentAmp = sin((x / waveLength) * 2 * Math.PI + phase).toFloat() * waveAmplitude
                            val controlY = centerY + currentAmp
                            quadraticTo(controlX, controlY, nextX, centerY)
                            x = nextX
                        }
                    }

                    drawPath(
                        path = wavePath,
                        color = activeColor,
                        style = Stroke(width = trackHeight, cap = StrokeCap.Round)
                    )
                } else {
                    drawLine(
                        color = activeColor,
                        start = Offset(0f, centerY),
                        end = Offset(activeWidth, centerY),
                        strokeWidth = trackHeight,
                        cap = StrokeCap.Round
                    )
                }

                // 3. Thumb Handle
                drawCircle(
                    color = activeColor,
                    radius = thumbRadius,
                    center = Offset(activeWidth, centerY)
                )
            }
        }
    }
}
