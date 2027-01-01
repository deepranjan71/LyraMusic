package com.deep.musicplayer.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight top-gradient scrim overlay for status bar dissolution.
 * Eliminates full-screen offscreen buffer allocation and extra render passes during scrolling.
 */
fun Modifier.statusBarDissolve(
    extraFadeHeight: Dp = 28.dp,
    enabled: Boolean = true,
    scrimColor: Color = Color.Black
): Modifier = composed {
    if (!enabled) return@composed this

    val density = LocalDensity.current
    val statusBarPx = WindowInsets.statusBars.getTop(density).toFloat()
    val totalFadePx = statusBarPx + with(density) { extraFadeHeight.toPx() }

    if (totalFadePx <= 0f) return@composed this

    this.drawWithCache {
        val scrimBrush = Brush.verticalGradient(
            colors = listOf(
                scrimColor,
                scrimColor.copy(alpha = 0.85f),
                Color.Transparent
            ),
            startY = 0f,
            endY = totalFadePx
        )
        onDrawWithContent {
            drawContent()
            drawRect(brush = scrimBrush, size = Size(size.width, totalFadePx))
        }
    }
}
