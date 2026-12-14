package com.deep.musicplayer.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ArcProgressBarWide(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.15f),
    activeColor: Color = Color.White,
    dotColor: Color = Color.White
) {
    val progress = remember(positionMs, durationMs) {
        if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    }
    val startAngle = 200f
    val sweepAngle = -160f

    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val activeProgress = if (isDragging) dragProgress else progress

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(onPress = { offset ->
                    isDragging = true
                    val center = Offset(size.width / 2f, size.height + 80.dp.toPx())
                    val frac = arcFraction(offset, center, startAngle, sweepAngle)
                    dragProgress = frac
                    onSeek((frac * durationMs).toLong())
                    tryAwaitRelease()
                    isDragging = false
                    onSeekFinished()
                })
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val center = Offset(size.width / 2f, size.height + 80.dp.toPx())
                        dragProgress = arcFraction(offset, center, startAngle, sweepAngle)
                        onSeek((dragProgress * durationMs).toLong())
                    },
                    onDrag = { change, _ ->
                        val center = Offset(size.width / 2f, size.height + 80.dp.toPx())
                        dragProgress = arcFraction(change.position, center, startAngle, sweepAngle)
                        onSeek((dragProgress * durationMs).toLong())
                    },
                    onDragEnd = {
                        isDragging = false
                        onSeekFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerX = w / 2f
            val centerY = h + 80.dp.toPx()
            val center = Offset(centerX, centerY)
            val radius = w * 0.52f
            val sw = 3.dp.toPx()
            val topLeft = Offset(centerX - radius, centerY - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // Inactive track
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )

            // Active progress
            val activeSweep = sweepAngle * activeProgress
            if (activeProgress > 0.001f) {
                drawArc(
                    color = activeColor,
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }

            // Scrubber dot
            val dotDeg = startAngle + activeSweep
            val dotRad = Math.toRadians(dotDeg.toDouble())
            val dotX = center.x + radius * cos(dotRad).toFloat()
            val dotY = center.y + radius * sin(dotRad).toFloat()
            val dot = Offset(dotX, dotY)

            // Glow ring around dot
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        dotColor.copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    center = dot,
                    radius = 16.dp.toPx()
                ),
                center = dot,
                radius = 16.dp.toPx()
            )

            // Solid dot core
            drawCircle(color = dotColor, radius = 6.dp.toPx(), center = dot)

            // White inner highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.7f),
                radius = 2.5.dp.toPx(),
                center = dot
            )
        }
    }
}

private fun arcFraction(
    offset: Offset,
    center: Offset,
    startAngle: Float,
    sweepAngle: Float
): Float {
    val dx = offset.x - center.x
    val dy = offset.y - center.y
    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    if (deg < 0f) deg += 360f

    val absSweep = abs(sweepAngle)
    var relative = startAngle - deg
    if (relative < 0f) relative += 360f

    return if (relative > absSweep) {
        if (relative - absSweep > (360f - absSweep) / 2f) 0f else 1f
    } else {
        (relative / absSweep).coerceIn(0f, 1f)
    }
}
