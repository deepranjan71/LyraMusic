package com.deep.musicplayer.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.SettingsManager
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeChild

/**
 * iOS 27 Liquid Glass Surface:
 * Ultra-low base tint (0.05f) + top rim specular highlight + bottom ambient occlusion shade.
 */
@Composable
fun Modifier.appleGlassSurface(
    haze: HazeState,
    shape: Shape = CircleShape,
    blurRadius: Dp = 28.dp
): Modifier {
    val baseTint = if (SettingsManager.isPureAmoledMode) Color.Black.copy(alpha = 0.45f) else Color(0xFF141418).copy(alpha = 0.45f)

    return this
        .clip(shape)
        .hazeChild(
            state = haze,
            shape = shape,
            style = HazeStyle(
                tint = baseTint,
                blurRadius = blurRadius,
                noiseFactor = 0.015f
            )
        )
        // Hairline frosted outer stroke
        .border(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.15f)
                )
            ),
            shape = shape
        )
        // Specular top light & soft inner shade
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)

            // 1. Top Specular Glare (Light catching the top bevel)
            drawOutline(
                outline = outline,
                brush = Brush.verticalGradient(
                    0.00f to Color.White.copy(alpha = 0.45f),
                    0.15f to Color.Transparent
                ),
                style = Stroke(width = 1.2.dp.toPx())
            )

            // 2. Bottom Inner Depth Shadow
            drawOutline(
                outline = outline,
                brush = Brush.verticalGradient(
                    0.65f to Color.Transparent,
                    1.00f to Color.Black.copy(alpha = 0.14f)
                )
            )
        }
}
