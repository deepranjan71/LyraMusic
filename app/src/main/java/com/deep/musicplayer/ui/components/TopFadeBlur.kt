package com.deep.musicplayer.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.SettingsManager
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeChild

@Composable
fun topBarHeight(): Dp {
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.getTop(density)
    return with(density) { topInset.toDp() } + 24.dp
}

@Composable
fun TopFadeBlur(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    if (!SettingsManager.isLiquidGlassPlayer || SettingsManager.isReduceEffectsEnabled) return

    val fadeZoneHeight = topBarHeight()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(fadeZoneHeight)
            .hazeChild(
                state = hazeState,
                style = HazeStyle(
                    tint = Color.Black.copy(alpha = 0.25f),
                    blurRadius = 24.dp,
                    noiseFactor = 0f
                )
            )
    )
}

fun Modifier.statusBarEdgeFade(
    fadeHeight: Dp,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    return this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.55f to Color.Black.copy(alpha = 0.35f),
                    1.0f to Color.Black,
                    startY = 0f,
                    endY = fadeHeight.toPx()
                ),
                blendMode = BlendMode.DstIn
            )
        }
}
