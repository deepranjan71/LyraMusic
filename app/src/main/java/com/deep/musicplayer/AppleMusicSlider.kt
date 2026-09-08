package com.deep.musicplayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
fun AppleMusicSlider(
    currentValue: Float,
    totalValue: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.25f)
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val safeTotal = totalValue.coerceAtLeast(1f)
    val progressFraction = (dragFraction ?: (currentValue / safeTotal)).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(safeTotal) {
                detectTapGestures(
                    onPress = { offset ->
                        isDragging = true
                        val newFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragFraction = newFraction
                        tryAwaitRelease()
                        onSeek(newFraction * safeTotal)
                        dragFraction = null
                        isDragging = false
                    }
                )
            }
            .pointerInput(safeTotal) {
                detectDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val newFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragFraction = newFraction
                    },
                    onDragEnd = {
                        dragFraction?.let { onSeek(it * safeTotal) }
                        dragFraction = null
                        isDragging = false
                    },
                    onDragCancel = {
                        dragFraction = null
                        isDragging = false
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height
            val trackH = 8.dp.toPx()
            val topY = (canvasHeight - trackH) / 2f

            // 1. Inactive Background Track (thick capsule)
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(0f, topY),
                size = Size(canvasWidth, trackH),
                cornerRadius = CornerRadius(trackH / 2, trackH / 2)
            )

            // 2. Active Played Track (thick capsule with rounded end, NO THUMB CIRCLE!)
            val activeWidth = (canvasWidth * progressFraction).coerceIn(0f, canvasWidth)
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, topY),
                    size = Size(activeWidth, trackH),
                    cornerRadius = CornerRadius(trackH / 2, trackH / 2)
                )
            }
        }
    }
}