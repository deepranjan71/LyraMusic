package com.deep.musicplayer.ui.theme

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ColorEngine {
    private val cache = LruCache<String, Int>(50)

    suspend fun extractSeedColor(trackId: String, bitmap: Bitmap?): Color = withContext(Dispatchers.Default) {
        if (bitmap == null) return@withContext Color(0xFFFA233B)
        val cached = cache.get(trackId)
        if (cached != null) return@withContext Color(cached)

        val palette = Palette.from(bitmap).maximumColorCount(16).generate()
        val majoritySwatch = palette.swatches.maxByOrNull { it.population }
        val seedInt = majoritySwatch?.rgb
            ?: palette.getDominantColor(
                palette.getVibrantColor(
                    palette.getMutedColor(0xFFFA233B.toInt())
                )
            )
        cache.put(trackId, seedInt)
        Color(seedInt)
    }
}

@Composable
fun ColorScheme.animated(): ColorScheme {
    val spec = spring<Color>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessLow
    )

    @Composable
    fun Color.a(): Color = animateColorAsState(this, spec, label = "colorAnim").value

    return copy(
        primary = primary.a(),
        onPrimary = onPrimary.a(),
        primaryContainer = primaryContainer.a(),
        onPrimaryContainer = onPrimaryContainer.a(),
        secondary = secondary.a(),
        onSecondary = onSecondary.a(),
        secondaryContainer = secondaryContainer.a(),
        onSecondaryContainer = onSecondaryContainer.a(),
        tertiary = tertiary.a(),
        onTertiary = onTertiary.a(),
        surface = surface.a(),
        onSurface = onSurface.a(),
        surfaceContainer = surfaceContainer.a(),
        surfaceContainerHigh = surfaceContainerHigh.a(),
        background = background.a(),
        onBackground = onBackground.a()
    )
}
