package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object SettingsManager {
    private const val PREFS_NAME = "lyra_settings_prefs"
    private const val KEY_AUDIO_SOURCE = "preferred_audio_source"
    private const val KEY_AUDIO_QUALITY = "preferred_audio_quality"

    private lateinit var prefs: SharedPreferences

    var preferredSource by mutableStateOf("Auto Hybrid (JioSaavn + YouTube)")
    var preferredQuality by mutableStateOf("High (320 kbps)")

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        preferredSource = prefs.getString(KEY_AUDIO_SOURCE, "Auto Hybrid (JioSaavn + YouTube)") ?: "Auto Hybrid (JioSaavn + YouTube)"
        preferredQuality = prefs.getString(KEY_AUDIO_QUALITY, "High (320 kbps)") ?: "High (320 kbps)"
    }

    fun updateSource(source: String) {
        preferredSource = source
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_AUDIO_SOURCE, source).apply()
        }
    }

    fun updateQuality(quality: String) {
        preferredQuality = quality
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_AUDIO_QUALITY, quality).apply()
        }
    }
}