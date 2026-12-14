package com.deep.musicplayer.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * HeldItem - Holds title, subtitle, and artwork URL of a long-pressed item
 */
@Stable
data class HeldItem(
    val title: String,
    val subtitle: String,
    val artworkUrl: String?
)

/**
 * LongPressOrigin - Singleton recording long-press item info for lifted context menus
 */
object LongPressOrigin {
    private var held: HeldItem? = null
    private var recordedAt = 0L
    private const val FRESH_NANOS = 2_000_000_000L // 2.0s

    fun record(title: String, subtitle: String, artworkUrl: String?) {
        held = HeldItem(title, subtitle, artworkUrl)
        recordedAt = System.nanoTime()
    }

    /** Returns consumed HeldItem if fresh, or null otherwise. */
    fun consume(): HeldItem? {
        val item = held?.takeIf { System.nanoTime() - recordedAt < FRESH_NANOS }
        held = null
        return item
    }
}

/**
 * longPressMenuClickable - 100% Reliable Long-Press Gesture Clickable with Haptic Feedback & Item Record
 */
fun Modifier.longPressMenuClickable(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    enabled: Boolean = true
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    if (!enabled) return@composed this

    this.pointerInput(title, subtitle, artworkUrl, onLongClick) {
        detectTapGestures(
            onLongPress = {
                if (onLongClick != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    LongPressOrigin.record(title, subtitle, artworkUrl)
                    onLongClick()
                }
            },
            onTap = {
                onClick()
            }
        )
    }
}
