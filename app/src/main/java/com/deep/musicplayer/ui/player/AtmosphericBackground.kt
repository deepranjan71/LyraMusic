package com.deep.musicplayer.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * AtmosphericBackground - Fluid Animated Color Mesh Background
 */
@Composable
fun AtmosphericBackground(
    primaryColor: Color = Color(0xFFFA2D48),
    secondaryColor: Color = Color(0xFF1B1C22),
    modifier: Modifier = Modifier
) {
    val animatedPrimary by animateColorAsState(
        targetValue = primaryColor,
        animationSpec = tween(1000),
        label = "animPrimary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = secondaryColor,
        animationSpec = tween(1000),
        label = "animSecondary"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        animatedPrimary.copy(alpha = 0.50f),
                        animatedSecondary.copy(alpha = 0.85f),
                        Color(0xFF0A0A0C)
                    )
                )
            )
    )
}
