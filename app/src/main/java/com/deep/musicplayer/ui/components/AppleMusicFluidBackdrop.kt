package com.deep.musicplayer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.ui.applemusic.shade

/**
 * Lighter, vibrant, glossy liquid glass backdrop for the Now Playing player screen.
 * Avoids dark black tones by sampling and blending the track's dominant & secondary artwork colors
 * into a luminous, silky 60dp blurred color wash.
 */
@Composable
fun AppleMusicFluidBackdrop(
    dominantColor: Color,
    secondaryColor: Color = dominantColor,
    modifier: Modifier = Modifier
) {
    val animColor1 by animateColorAsState(dominantColor, tween(900), label = "c1")
    val animColor2 by animateColorAsState(secondaryColor, tween(900), label = "c2")

    // Slow ambient drift animation
    val infiniteTransition = rememberInfiniteTransition(label = "meshDrift")
    val driftX by infiniteTransition.animateFloat(
        initialValue = -0.12f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftX"
    )
    val driftY by infiniteTransition.animateFloat(
        initialValue = -0.10f,
        targetValue = 0.10f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftY"
    )

    // Base tone: rich, luminous, semi-vibrant color wash (no pitch black!)
    val baseTone = animColor1.shade(0.35f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseTone)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
        ) {
            val w = size.width
            val h = size.height
            val maxRadius = maxOf(w, h) * 1.35f

            // Full-screen Top-Left dominant ambient glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animColor1.copy(alpha = 0.75f),
                        animColor2.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.35f + driftX), h * (0.25f + driftY)),
                    radius = maxRadius
                )
            )

            // Full-screen Bottom-Right secondary ambient glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animColor2.copy(alpha = 0.60f),
                        animColor1.copy(alpha = 0.30f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.75f - driftX), h * (0.65f - driftY)),
                    radius = maxRadius
                )
            )

            // Bottom-Center subtle accent pool
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animColor1.copy(alpha = 0.50f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.50f + driftX), h * (0.92f)),
                    radius = maxRadius * 0.8f
                )
            )
        }

        // Light contrast barrier (preserves text readability over bright artwork without turning black)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.10f),
                        0.45f to Color.Black.copy(alpha = 0.18f),
                        1.00f to Color.Black.copy(alpha = 0.38f)
                    )
                )
        )
    }
}
