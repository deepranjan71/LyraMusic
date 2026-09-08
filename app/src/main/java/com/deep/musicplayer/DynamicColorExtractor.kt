package com.deep.musicplayer

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DominantColors(
    val primary: Color = Color(0xFF23252E),
    val secondary: Color = Color(0xFF14151B),
    val background: Color = Color(0xFF090A0C)
)

@Composable
fun rememberDominantColors(
    context: Context,
    artworkUri: String,
    defaultColors: DominantColors = DominantColors()
): DominantColors {
    var rawColors by remember { mutableStateOf(defaultColors) }

    LaunchedEffect(artworkUri) {
        if (artworkUri.isBlank()) {
            rawColors = defaultColors
            return@LaunchedEffect
        }

        withContext(Dispatchers.IO) {
            try {
                val imageLoader = ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .allowHardware(false) // Required for Palette software bitmap access
                    .build()

                val result = (imageLoader.execute(request) as? SuccessResult)?.drawable
                val bitmap: Bitmap? = result?.toBitmap(config = Bitmap.Config.ARGB_8888)

                if (bitmap != null) {
                    val palette = Palette.from(bitmap)
                        .maximumColorCount(16)
                        .generate()

                    // Extract colors with sensible fallbacks
                    val dominantSwatch = palette.dominantSwatch
                    val vibrantDarkSwatch = palette.darkVibrantSwatch
                    val mutedDarkSwatch = palette.darkMutedSwatch

                    val primaryInt = vibrantDarkSwatch?.rgb
                        ?: dominantSwatch?.rgb
                        ?: 0xFF23252E.toInt()

                    val secondaryInt = mutedDarkSwatch?.rgb
                        ?: dominantSwatch?.rgb
                        ?: 0xFF14151B.toInt()

                    rawColors = DominantColors(
                        primary = Color(primaryInt),
                        secondary = Color(secondaryInt),
                        background = Color(0xFF090A0C)
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Smooth transition animations when the song changes
    val animatedPrimary by animateColorAsState(
        targetValue = rawColors.primary,
        animationSpec = tween(durationMillis = 600),
        label = "primaryGradient"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = rawColors.secondary,
        animationSpec = tween(durationMillis = 600),
        label = "secondaryGradient"
    )

    return DominantColors(
        primary = animatedPrimary,
        secondary = animatedSecondary,
        background = rawColors.background
    )
}