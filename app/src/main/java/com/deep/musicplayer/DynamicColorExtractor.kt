package com.deep.musicplayer

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.deep.musicplayer.ui.theme.PlayerBackgroundColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DominantColors(
    val primary: Color = Color(0xFFFA2D48),
    val secondary: Color = Color(0xFF23252E),
    val accent: Color = Color(0xFFFF2D55),
    val artistTextColor: Color = Color(0xFFFFB4A9),
    val background: Color = Color(0xFF0F0D1B)
)

@Composable
fun rememberDominantColors(
    context: Context,
    artworkUri: String,
    defaultColors: DominantColors = DominantColors()
): DominantColors {
    val isSystemDark = true
    var rawColors by remember { mutableStateOf(defaultColors) }

    LaunchedEffect(artworkUri, isSystemDark) {
        if (artworkUri.isBlank()) {
            rawColors = defaultColors
            return@LaunchedEffect
        }

        withContext(Dispatchers.IO) {
            try {
                val resolvedUri = when {
                    artworkUri.startsWith("ytid://") -> {
                        val videoId = artworkUri.removePrefix("ytid://")
                        "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                    }
                    else -> artworkUri
                }

                val imageLoader = context.imageLoader
                val request = ImageRequest.Builder(context)
                    .data(resolvedUri)
                    .size(128, 128)
                    .allowHardware(false)
                    .build()

                val result = (imageLoader.execute(request) as? SuccessResult)?.drawable
                val bitmap: Bitmap? = result?.toBitmap(config = Bitmap.Config.ARGB_8888)

                if (bitmap != null) {
                    val palette = Palette.from(bitmap)
                        .maximumColorCount(32)
                        .generate()

                    val majoritySwatch = palette.swatches.maxByOrNull { it.population }
                    val vibrantSwatch = palette.vibrantSwatch
                    val lightVibrantSwatch = palette.lightVibrantSwatch
                    val darkVibrantSwatch = palette.darkVibrantSwatch
                    val dominantSwatch = palette.dominantSwatch
                    val mutedSwatch = palette.mutedSwatch
                    val darkMutedSwatch = palette.darkMutedSwatch

                    // 1. Primary: Majority color (highest pixel count) from artwork
                    val primaryRgb = majoritySwatch?.rgb
                        ?: dominantSwatch?.rgb
                        ?: vibrantSwatch?.rgb
                        ?: 0xFFFA2D48.toInt()
                    val primaryColor = Color(primaryRgb)

                    // 2. Secondary: Dark Vibrant or Dark Muted color
                    val secondaryRgb = darkVibrantSwatch?.rgb
                        ?: darkMutedSwatch?.rgb
                        ?: mutedSwatch?.rgb
                        ?: PlayerBackgroundColorUtils.darkenColor(primaryColor, 0.5f).toArgb()
                    val secondaryColor = Color(secondaryRgb)

                    // 3. Accent: Vibrant / Light Vibrant color for controls & buttons
                    val accentRgb = lightVibrantSwatch?.rgb
                        ?: vibrantSwatch?.rgb
                        ?: dominantSwatch?.rgb
                        ?: primaryRgb
                    val accentColor = Color(accentRgb)

                    // 4. Artist Text Color: Bright, vivid color preserving the artwork's exact hue
                    val textRgb = lightVibrantSwatch?.rgb
                        ?: vibrantSwatch?.rgb
                        ?: dominantSwatch?.rgb
                        ?: primaryRgb

                    fun Color.toBrightVibrantText(): Color {
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV(this.toArgb(), hsv)
                        hsv[1] = hsv[1].coerceAtLeast(0.35f) // Preserve original hue & saturation
                        hsv[2] = hsv[2].coerceAtLeast(0.85f) // High brightness for crisp readability
                        return Color(android.graphics.Color.HSVToColor(hsv))
                    }

                    val artistTextColor = Color(textRgb).toBrightVibrantText()

                    // 5. Deep Background color
                    val bgRgb = darkMutedSwatch?.rgb
                        ?: darkVibrantSwatch?.rgb
                        ?: PlayerBackgroundColorUtils.darkenColor(secondaryColor, 0.35f).toArgb()
                    val backgroundColor = PlayerBackgroundColorUtils.darkenColor(Color(bgRgb), 0.5f)

                    rawColors = DominantColors(
                        primary = primaryColor,
                        secondary = secondaryColor,
                        accent = accentColor,
                        artistTextColor = artistTextColor,
                        background = backgroundColor
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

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
    val animatedAccent by animateColorAsState(
        targetValue = rawColors.accent,
        animationSpec = tween(durationMillis = 600),
        label = "accentColor"
    )
    val animatedArtistText by animateColorAsState(
        targetValue = rawColors.artistTextColor,
        animationSpec = tween(durationMillis = 600),
        label = "artistTextColor"
    )

    return DominantColors(
        primary = animatedPrimary,
        secondary = animatedSecondary,
        accent = animatedAccent,
        artistTextColor = animatedArtistText,
        background = rawColors.background
    )
}
