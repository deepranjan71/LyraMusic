package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.deep.musicplayer.SettingsManager

/**
 * Ultra-cheap GPU radial glow over pure #000000 AMOLED black.
 * Gives every glass bar, card, and bottom sheet live color to refract
 * with near-zero frame cost (single Canvas draw pass, no bitmap blur).
 */
@Composable
fun AmbientGlassCanvas(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val topGlow by animateColorAsState(
        targetValue = primaryColor.copy(alpha = if (SettingsManager.isPureAmoledMode) 0.24f else 0.34f),
        animationSpec = tween(900),
        label = "ambientTop"
    )
    val bottomGlow by animateColorAsState(
        targetValue = secondaryColor.copy(alpha = if (SettingsManager.isPureAmoledMode) 0.18f else 0.28f),
        animationSpec = tween(900),
        label = "ambientBottom"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!SettingsManager.isReduceEffectsEnabled) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Top-left artwork aura (catches top bar & search pill glass)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlow, Color.Transparent),
                        center = Offset(size.width * 0.18f, size.height * 0.10f),
                        radius = size.width * 0.95f
                    ),
                    radius = size.width * 0.95f,
                    center = Offset(size.width * 0.18f, size.height * 0.10f)
                )
                // Bottom-right aura (refract through FoldingTabBar & Mini-Player dock)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(bottomGlow, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.88f),
                        radius = size.width * 0.85f
                    ),
                    radius = size.width * 0.85f,
                    center = Offset(size.width * 0.85f, size.height * 0.88f)
                )
            }
        }
    }
}
