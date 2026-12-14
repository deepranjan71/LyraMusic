package com.deep.musicplayer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Player color extraction system for generating vibrant gradients from album artwork
 */
object PlayerColorExtractor {

    suspend fun extractGradientColors(
        palette: Palette,
        fallbackColor: Int
    ): List<Color> = withContext(Dispatchers.Default) {
        val vibrantColor = palette.vibrantSwatch?.rgb?.let { Color(it) }
        val darkVibrantColor = palette.darkVibrantSwatch?.rgb?.let { Color(it) }
        val lightVibrantColor = palette.lightVibrantSwatch?.rgb?.let { Color(it) }
        val dominantColor = palette.dominantSwatch?.rgb?.let { Color(it) }
        val mutedColor = palette.mutedSwatch?.rgb?.let { Color(it) }
        val darkMutedColor = palette.darkMutedSwatch?.rgb?.let { Color(it) }
        val lightMutedColor = palette.lightMutedSwatch?.rgb?.let { Color(it) }

        val availableColors = mutableListOf<Color>()

        fun addIfUnique(color: Color?, enhancement: Float) {
            if (color != null && !isSimilarToAny(color, availableColors)) {
                availableColors.add(enhanceColorVividness(color, enhancement))
            }
        }

        addIfUnique(vibrantColor, 1.3f)
        addIfUnique(lightVibrantColor, 1.25f)
        addIfUnique(darkVibrantColor, 1.2f)
        addIfUnique(dominantColor, 1.1f)
        addIfUnique(mutedColor, 1.0f)
        addIfUnique(darkMutedColor, 0.9f)
        addIfUnique(lightMutedColor, 1.0f)

        val fallbackSeed = Color(fallbackColor).takeUnless { isNearGray(it) } ?: DefaultThemeColor
        val seed = availableColors.firstOrNull() ?: fallbackSeed

        val targets = listOf(25f, -25f, 55f, -55f, 120f, -120f, 180f, 150f, -150f)
        val valueTargets = floatArrayOf(0.82f, 0.74f, 0.68f, 0.6f, 0.86f, 0.7f)

        run {
            val baseCandidates = (availableColors.toList() + seed).distinct()
            var baseIndex = 0
            var targetIndex = 0

            while (availableColors.size < 6) {
                val baseColor = baseCandidates[baseIndex % baseCandidates.size]
                val hueShiftDegrees = targets[targetIndex % targets.size]
                val valueTarget = valueTargets[availableColors.size % valueTargets.size]

                val derived = tuneColorForMesh(
                    hueShift(baseColor, hueShiftDegrees),
                    saturationMin = 0.62f,
                    saturationBoost = 1.08f,
                    valueTarget = valueTarget,
                    valueMin = 0.38f,
                    valueMax = 0.9f
                )

                if (!isSimilarToAny(derived, availableColors)) {
                    availableColors.add(derived)
                }

                baseIndex++
                targetIndex++

                if (baseIndex > 40) break
            }
        }

        if (availableColors.isEmpty()) {
            availableColors.add(tuneColorForMesh(fallbackSeed, 0.62f, 1.08f, 0.75f, 0.38f, 0.9f))
        }

        return@withContext availableColors
    }

    private fun enhanceColorVividness(color: Color, saturationFactor: Float = 1.4f): Color {
        val argb = color.toArgb()
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(argb, hsv)

        hsv[1] = (hsv[1] * saturationFactor).coerceAtMost(1.0f)
        hsv[1] = hsv[1].coerceAtLeast(0.55f)
        hsv[2] = (hsv[2] * 1.02f).coerceIn(0.32f, 0.88f)

        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun isSimilarColor(color1: Color?, color2: Color?): Boolean {
        if (color1 == null || color2 == null) return false

        val hsv1 = FloatArray(3)
        val hsv2 = FloatArray(3)
        android.graphics.Color.colorToHSV(color1.toArgb(), hsv1)
        android.graphics.Color.colorToHSV(color2.toArgb(), hsv2)

        val hueDiffRaw = abs(hsv1[0] - hsv2[0])
        val hueDiff = min(hueDiffRaw, 360f - hueDiffRaw)
        val satDiff = abs(hsv1[1] - hsv2[1])
        val valueDiff = abs(hsv1[2] - hsv2[2])

        if (hueDiff < 12f && satDiff < 0.12f && valueDiff < 0.12f) return true

        val threshold = 28
        val r1 = (color1.red * 255).toInt()
        val g1 = (color1.green * 255).toInt()
        val b1 = (color1.blue * 255).toInt()

        val r2 = (color2.red * 255).toInt()
        val g2 = (color2.green * 255).toInt()
        val b2 = (color2.blue * 255).toInt()

        return abs(r1 - r2) < threshold &&
                abs(g1 - g2) < threshold &&
                abs(b1 - b2) < threshold
    }

    private fun isSimilarToAny(color: Color, colors: List<Color>): Boolean {
        return colors.any { isSimilarColor(color, it) }
    }

    private fun hueShift(color: Color, degrees: Float): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hsv[0] = ((hsv[0] + degrees) % 360f + 360f) % 360f
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun tuneColorForMesh(
        color: Color,
        saturationMin: Float,
        saturationBoost: Float,
        valueTarget: Float,
        valueMin: Float,
        valueMax: Float
    ): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hsv[1] = (max(hsv[1], saturationMin) * saturationBoost).coerceIn(0f, 1f)
        hsv[2] = (hsv[2] * 0.85f + valueTarget * 0.15f).coerceIn(valueMin, valueMax)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun isNearGray(color: Color): Boolean {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        return hsv[1] < 0.08f || hsv[2] < 0.08f
    }
}
