package com.deep.musicplayer.ui.components

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.ui.theme.Motion
import com.deep.musicplayer.ui.theme.rememberReduceMotion

enum class BackgroundEffect {
    Theme,
    Gradient,
    Glow
}

/**
 * 4-Layer Stack Blueprint for Glossy Material You UI:
 * • Layer 1 (Bottom): 64x64 Low-Cost Bilinear Upscaled Album Artwork
 * • Layer 2: Blur Effect Layer (smooth, deep blur)
 * • Layer 3: Adaptive Tint Overlay / Contrast Guard (Milky barrier for Light, Dark scrim for Dark)
 * • Layer 4 (Top): UI Typography and Controls (Dynamic adaptive text colors)
 */
@Composable
fun AmbientBackground(
    effect: BackgroundEffect,
    artworkUrl: String?,
    modifier: Modifier = Modifier
) {
    val isDark = true
    val cs = MaterialTheme.colorScheme
    val reduceMotion = rememberReduceMotion()

    val context = LocalContext.current
    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val screenOn by remember(powerManager) { derivedStateOf { powerManager?.isInteractive ?: true } }

    val overlayTint = if (isDark) {
        Color.Black.copy(alpha = 0.30f)
    } else {
        Color.White.copy(alpha = 0.68f)
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (effect) {
            BackgroundEffect.Theme -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(cs.surfaceContainerHigh)
                )
            }
            BackgroundEffect.Gradient -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    cs.primaryContainer,
                                    cs.tertiaryContainer,
                                    cs.surface
                                )
                            )
                        )
                )
            }
            BackgroundEffect.Glow -> {
                if (!reduceMotion || !screenOn) {
                    Crossfade(
                        targetState = artworkUrl,
                        modifier = Modifier.fillMaxSize(),
                        animationSpec = Motion.fade(600),
                        label = "ambientArtwork"
                    ) { url ->
                        if (!url.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(url)
                                    .size(64, 64)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(20.dp) else Modifier)
                                    .alpha(if (isDark) 0.85f else 0.75f)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                cs.primary.copy(alpha = 0.5f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }
                    }
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artworkUrl)
                            .size(64, 64)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (isDark) 0.55f else 0.45f)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(overlayTint)
                )
            }
        }
    }
}
