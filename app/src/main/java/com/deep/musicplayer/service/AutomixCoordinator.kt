package com.deep.musicplayer.service

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.deep.musicplayer.SettingsManager

@OptIn(UnstableApi::class)
object AutomixCoordinator {
    fun isAutomixActive(): Boolean = SettingsManager.isAutomixEnabled

    fun calculateCrossfadeDurationMs(): Long {
        return (SettingsManager.crossfadeDurationSec * 1000L).coerceAtLeast(1000L)
    }

    fun getPendingThresholdMs(): Long {
        return SettingsManager.automixPendingThresholdMs.toLong().coerceAtLeast(5000L)
    }
}
