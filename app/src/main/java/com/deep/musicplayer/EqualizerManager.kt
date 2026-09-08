package com.deep.musicplayer

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object EqualizerManager {
    private const val TAG = "EqualizerManager"

    var isEnabled by mutableStateOf(true)
    var selectedPreset by mutableStateOf("Bass Heavy")
    var bassBoostStrength by mutableStateOf(600) // 0 to 1000
    var virtualizerStrength by mutableStateOf(300) // 0 to 1000

    var bandLevels by mutableStateOf(listOf(6, 4, 1, 3, 5)) // 5 bands in dB (-15 to +15)

    private var activeSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId == 0) return
        if (activeSessionId == audioSessionId && equalizer != null) {
            applyAllSettings()
            return
        }

        release()
        activeSessionId = audioSessionId

        try {
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = isEnabled
            }

            try {
                bassBoost = BassBoost(0, audioSessionId).apply {
                    enabled = isEnabled
                    setStrength(bassBoostStrength.toShort())
                }
            } catch (e: Exception) {
                Log.w(TAG, "BassBoost unsupported on device/session: ${e.message}")
            }

            try {
                virtualizer = Virtualizer(0, audioSessionId).apply {
                    enabled = isEnabled
                    setStrength(virtualizerStrength.toShort())
                }
            } catch (e: Exception) {
                Log.w(TAG, "Virtualizer unsupported on device/session: ${e.message}")
            }

            applyAllSettings()
            Log.d(TAG, "Successfully attached Equalizer to audioSessionId: $audioSessionId")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach Equalizer to audioSessionId $audioSessionId: ${e.message}")
        }
    }

    fun applyAllSettings() {
        try {
            equalizer?.enabled = isEnabled
            bassBoost?.enabled = isEnabled
            virtualizer?.enabled = isEnabled

            if (isEnabled) {
                // Apply band levels
                bandLevels.forEachIndexed { index, levelDb ->
                    try {
                        val minMilli = equalizer?.bandLevelRange?.get(0) ?: -1500
                        val maxMilli = equalizer?.bandLevelRange?.get(1) ?: 1500
                        val milliB = (levelDb * 100).coerceIn(minMilli.toInt(), maxMilli.toInt()).toShort()
                        equalizer?.setBandLevel(index.toShort(), milliB)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                // Apply Bass Boost
                try {
                    bassBoost?.setStrength(bassBoostStrength.toShort())
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                // Apply Virtualizer
                try {
                    virtualizer?.setStrength(virtualizerStrength.toShort())
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "applyAllSettings error: ${e.message}")
        }
    }

    fun toggleEnable(enable: Boolean) {
        isEnabled = enable
        applyAllSettings()
    }

    fun setBand(bandIndex: Int, levelDb: Int) {
        val current = bandLevels.toMutableList()
        if (bandIndex in current.indices) {
            current[bandIndex] = levelDb.coerceIn(-15, 15)
            bandLevels = current
            applyAllSettings()
        }
    }

    fun setBass(strength: Int) {
        bassBoostStrength = strength.coerceIn(0, 1000)
        applyAllSettings()
    }

    fun setVirtual(strength: Int) {
        virtualizerStrength = strength.coerceIn(0, 1000)
        applyAllSettings()
    }

    fun applyPreset(presetName: String) {
        selectedPreset = presetName
        when (presetName) {
            "Flat" -> {
                bandLevels = listOf(0, 0, 0, 0, 0)
                bassBoostStrength = 0
                virtualizerStrength = 0
            }
            "Bass Heavy" -> {
                bandLevels = listOf(8, 5, 2, 0, -2)
                bassBoostStrength = 800
                virtualizerStrength = 200
            }
            "Pop" -> {
                bandLevels = listOf(-1, 2, 5, 3, -1)
                bassBoostStrength = 300
                virtualizerStrength = 300
            }
            "Rock" -> {
                bandLevels = listOf(5, 3, -1, 3, 5)
                bassBoostStrength = 400
                virtualizerStrength = 300
            }
            "Jazz" -> {
                bandLevels = listOf(3, 2, 1, 2, 4)
                bassBoostStrength = 200
                virtualizerStrength = 400
            }
            "Vocal Boost" -> {
                bandLevels = listOf(-2, 1, 6, 4, 1)
                bassBoostStrength = 100
                virtualizerStrength = 200
            }
        }
        applyAllSettings()
    }

    fun release() {
        try {
            equalizer?.release()
            bassBoost?.release()
            virtualizer?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        equalizer = null
        bassBoost = null
        virtualizer = null
        activeSessionId = 0
    }
}