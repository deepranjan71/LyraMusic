package com.deep.musicplayer.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Cohesive motion language for Apple Music / iOS feel across all screens & components.
 *
 *  - [iosSpring]   : iOS spring math (stiffness = (2π / response)²)
 *  - [smooth]      : content settling into place (response = 0.50s, damping = 1.00)
 *  - [snappy]      : direct touch response (response = 0.50s, damping = 0.85)
 *  - [bouncy]      : physical feedback (response = 0.50s, damping = 0.70)
 *  - [interactive] : real-time finger tracking (response = 0.15s, damping = 0.86)
 *  - [fade]        : cross-fades
 */
object Motion {
    fun <T> iosSpring(response: Float, damping: Float): FiniteAnimationSpec<T> {
        val stiffness = (2.0 * Math.PI / response).let { (it * it).toFloat() }
        return spring(dampingRatio = damping, stiffness = stiffness)
    }

    fun <T> snappy(): FiniteAnimationSpec<T> = iosSpring(0.50f, 0.85f)

    fun <T> smooth(): FiniteAnimationSpec<T> = iosSpring(0.50f, 1.00f)

    fun <T> bouncy(): FiniteAnimationSpec<T> = iosSpring(0.50f, 0.70f)

    fun <T> interactive(): FiniteAnimationSpec<T> = iosSpring(0.15f, 0.86f)

    fun <T> springOffset(dampingRatio: Float = 0.55f, stiffness: Float = 220f): FiniteAnimationSpec<T> =
        spring(dampingRatio = dampingRatio, stiffness = stiffness)

    fun <T> autoScroll(): FiniteAnimationSpec<T> = iosSpring(0.45f, 0.90f)

    fun <T> fade(durationMs: Int = 380): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMs, easing = FastOutSlowInEasing)

    /** Active lyric line scale / lift / alpha */
    fun <T> lyricFocus(): FiniteAnimationSpec<T> = iosSpring(0.48f, 0.87f)

    /** Character / syllable playhead */
    fun <T> lyricPlayhead(): FiniteAnimationSpec<T> =
        tween(durationMillis = 80, easing = FastOutSlowInEasing)

    /** Neighbouring line cascade */
    fun <T> lyricCascade(): FiniteAnimationSpec<T> = iosSpring(0.52f, 0.90f)
}

/** True when the user has turned system animations off (Developer options / Remove animations). */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}
