package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import androidx.annotation.Keep
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

@Keep
data class AutoEqProfile(
    val name: String,
    val brand: String,
    val bandLevels: List<Int>, // 10 bands in dB (-15 to +15)
    val bassBoost: Int,        // 0..1000
    val virtualizer: Int       // 0..1000
)

object EqualizerManager {
    private const val TAG = "EqualizerManager"
    private const val PREFS_NAME = "lyra_equalizer_settings"
    private const val KEY_EQ_ENABLED = "eq_enabled"
    private const val KEY_EQ_PRESET = "eq_preset"
    private const val KEY_EQ_BANDS = "eq_bands"
    private const val KEY_EQ_BASS = "eq_bass"
    private const val KEY_EQ_VIRTUAL = "eq_virtual"
    private const val KEY_EQ_LOUDNESS = "eq_loudness"
    private const val KEY_EQ_LOUDNESS_GAIN = "eq_loudness_gain"
    private const val KEY_EQ_CONTROL_MODE = "eq_control_mode"
    private const val KEY_EQ_TONE_X = "eq_tone_x"
    private const val KEY_EQ_TONE_Y = "eq_tone_y"
    private const val KEY_EQ_TONE_FOCUSED = "eq_tone_focused"

    private var preferences: SharedPreferences? = null

    var isEnabled by mutableStateOf(false)
    var isLoudnessNormalizationEnabled by mutableStateOf(false)
    var loudnessGainMb by mutableIntStateOf(200)

    var controlMode by mutableStateOf("BANDS") // "TONE" or "BANDS"
    var toneX by mutableFloatStateOf(0f)
    var toneY by mutableFloatStateOf(0f)
    var isToneFocused by mutableStateOf(false)

    var selectedPreset by mutableStateOf("Flat / Reference")
    private val presetUsageCount = mutableMapOf<String, Int>()

    fun recordPresetUsage(presetName: String) {
        presetUsageCount[presetName] = (presetUsageCount[presetName] ?: 0) + 1
    }

    var bassBoostStrength by mutableStateOf(0)     // 0 to 1000
    var virtualizerStrength by mutableStateOf(0)   // 0 to 1000

    var bandLevels by mutableStateOf(listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)) // 10 bands in dB (-15 to +15)
    val bandFrequencies = listOf("20", "50", "100", "250", "500", "1K", "2K", "5K", "10K", "20K")

    private val bandFrequencyHz = listOf(20f, 50f, 100f, 250f, 500f, 1000f, 2000f, 5000f, 10000f, 20000f)
    private var isCompareBypassed = false

    fun init(context: Context) {
        if (preferences != null) return
        preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prefs = preferences ?: return

        isEnabled = prefs.getBoolean(KEY_EQ_ENABLED, false)
        selectedPreset = prefs.getString(KEY_EQ_PRESET, "Flat / Reference") ?: "Flat / Reference"
        bassBoostStrength = prefs.getInt(KEY_EQ_BASS, 0)
        virtualizerStrength = prefs.getInt(KEY_EQ_VIRTUAL, 0)
        isLoudnessNormalizationEnabled = prefs.getBoolean(KEY_EQ_LOUDNESS, false)
        loudnessGainMb = prefs.getInt(KEY_EQ_LOUDNESS_GAIN, 200)
        controlMode = prefs.getString(KEY_EQ_CONTROL_MODE, "BANDS") ?: "BANDS"
        toneX = prefs.getFloat(KEY_EQ_TONE_X, 0f)
        toneY = prefs.getFloat(KEY_EQ_TONE_Y, 0f)
        isToneFocused = prefs.getBoolean(KEY_EQ_TONE_FOCUSED, false)

        val bandsStr = prefs.getString(KEY_EQ_BANDS, null)
        if (!bandsStr.isNullOrBlank()) {
            val loaded = bandsStr.split(",").mapNotNull { it.trim().toIntOrNull() }
            if (loaded.size == 10) {
                bandLevels = loaded
            }
        }
    }

    private fun saveState() {
        preferences?.edit()?.apply {
            putBoolean(KEY_EQ_ENABLED, isEnabled)
            putString(KEY_EQ_PRESET, selectedPreset)
            putString(KEY_EQ_BANDS, bandLevels.joinToString(","))
            putInt(KEY_EQ_BASS, bassBoostStrength)
            putInt(KEY_EQ_VIRTUAL, virtualizerStrength)
            putBoolean(KEY_EQ_LOUDNESS, isLoudnessNormalizationEnabled)
            putInt(KEY_EQ_LOUDNESS_GAIN, loudnessGainMb)
            putString(KEY_EQ_CONTROL_MODE, controlMode)
            putFloat(KEY_EQ_TONE_X, toneX)
            putFloat(KEY_EQ_TONE_Y, toneY)
            putBoolean(KEY_EQ_TONE_FOCUSED, isToneFocused)
            apply()
        }
    }

    val autoEqProfiles: List<AutoEqProfile> = listOf(
        AutoEqProfile("Flat / Reference", "Studio", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 0),
        AutoEqProfile("Ref Neutral (:3)", "Audiophile", listOf(2, 4, 3, 1, 0, 1, 3, 5, 4, 2), 500, 200),
        AutoEqProfile("Bass Boost (Extreme)", "Club", listOf(8, 7, 5, 2, 0, -1, 1, 2, 3, 4), 1000, 400),
        AutoEqProfile("Electronic / EDM", "Dance", listOf(6, 5, 3, 0, -2, 2, 4, 6, 5, 4), 800, 300),
        AutoEqProfile("Rock / Metal", "Guitar", listOf(5, 4, 2, 0, 1, 3, 5, 6, 5, 4), 600, 200),
        AutoEqProfile("Pop / Commercial", "Radio", listOf(3, 4, 2, 0, -1, 1, 3, 4, 3, 2), 500, 200),
        AutoEqProfile("Hip-Hop / Rap", "Bass", listOf(7, 6, 4, 1, 0, 1, 3, 4, 4, 3), 900, 250),
        AutoEqProfile("Classical / Acoustic", "Live", listOf(1, 2, 3, 2, 1, 0, 1, 2, 3, 2), 0, 100),
        AutoEqProfile("Vocal / Podcast", "Speech", listOf(-2, -1, 1, 4, 5, 4, 2, 0, -1, -2), 0, 0),
        AutoEqProfile("Sony WH-1000XM5", "Sony", listOf(5, 6, 4, 1, 0, 2, 3, 5, 4, 3), 700, 200),
        AutoEqProfile("Apple AirPods Pro 2", "Apple", listOf(4, 3, 2, -1, 0, 2, 2, 4, 3, 2), 400, 300),
        AutoEqProfile("Sennheiser HD 600", "Sennheiser", listOf(2, 2, 1, 0, 0, 1, 2, 3, 2, 1), 100, 100),
        AutoEqProfile("Harman Target IEM 2024", "Audiophile", listOf(6, 7, 4, 0, -1, 2, 3, 6, 5, 4), 600, 250),

        AutoEqProfile("Lo-Fi Chill", "Chill", listOf(3, 2, 1, 0, 1, 2, 3, 4, 3, 2), 200, 100),
        AutoEqProfile("Jazz Night", "Jazz", listOf(2, 1, 3, 4, 5, 3, 1, 0, -1, -2), 100, 200),
        AutoEqProfile("Workout Pump", "Gym", listOf(8, 6, 4, 2, 0, 2, 4, 6, 5, 4), 1000, 300),
        AutoEqProfile("Gaming Focus", "Game", listOf(4, 3, 2, 0, 1, 3, 5, 6, 5, 4), 300, 400),
        AutoEqProfile("Movie Theater", "Cinema", listOf(5, 4, 3, 1, 0, 1, 2, 3, 4, 5), 600, 200),
        AutoEqProfile("ASMR Whisper", "Soft", listOf(-3, -2, 0, 2, 4, 3, 1, 0, -1, -2), 0, 0),
        AutoEqProfile("Vintage Vinyl", "Retro", listOf(3, 2, 1, -1, 0, 2, 3, 4, 3, 2), 200, 150),
        AutoEqProfile("Metal Blast", "Metal", listOf(7, 5, 3, 0, -2, 2, 5, 7, 6, 5), 800, 200),
        AutoEqProfile("Country Roads", "Americana", listOf(2, 3, 4, 3, 1, 0, 1, 2, 3, 2), 400, 100),
        AutoEqProfile("Reggae Vibes", "Caribbean", listOf(3, 2, 0, -2, 0, 2, 3, 4, 3, 2), 300, 200),
        AutoEqProfile("Sleep Sounds", "Sleep", listOf(-4, -4, -3, -2, -1, 0, 1, 0, -1, -2), 0, 0),
        AutoEqProfile("Focus & Study", "Productivity", listOf(1, 0, 1, 2, 3, 2, 1, 0, 1, 0), 100, 100),

        AutoEqProfile("Bose QC45", "Bose", listOf(4, 3, 2, 0, 1, 2, 3, 4, 3, 2), 500, 200),
        AutoEqProfile("Audio-Technica M50x", "Audio-Technica", listOf(5, 4, 2, 0, -1, 1, 3, 5, 4, 3), 600, 200),
        AutoEqProfile("AKG K702", "AKG", listOf(3, 2, 1, 0, 1, 2, 3, 4, 3, 2), 200, 150),
        AutoEqProfile("Sennheiser HD 650", "Sennheiser", listOf(2, 1, 0, 1, 2, 1, 0, 1, 2, 1), 150, 100),
    ) + extraAutoEqProfiles

    fun reset() {
        bandLevels = listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        bassBoostStrength = 0
        virtualizerStrength = 0
        selectedPreset = "Flat / Reference"
        applyAllSettings()
        saveState()
    }

    private var activeSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    @OptIn(UnstableApi::class)
    fun attachToAudioSession(audioSessionId: Int) {
        val targetSession = if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) audioSessionId else 0
        if (activeSessionId == targetSession && equalizer != null) {
            applyAllSettings()
            return
        }

        release()
        activeSessionId = targetSession

        try {
            try {
                equalizer = Equalizer(0, targetSession).apply {
                    enabled = isEnabled
                }
            } catch (e: Exception) {
                Log.w(TAG, "Equalizer session $targetSession failed, attempting fallback to session 0: ${e.message}")
                equalizer = Equalizer(0, 0).apply {
                    enabled = isEnabled
                }
            }

            try {
                bassBoost = BassBoost(0, targetSession).apply {
                    enabled = isEnabled
                    setStrength(bassBoostStrength.toShort())
                }
            } catch (e: Exception) {
                runCatching {
                    bassBoost = BassBoost(0, 0).apply {
                        enabled = isEnabled
                        setStrength(bassBoostStrength.toShort())
                    }
                }
            }

            try {
                virtualizer = Virtualizer(0, targetSession).apply {
                    enabled = isEnabled
                    setStrength(virtualizerStrength.toShort())
                }
            } catch (e: Exception) {
                runCatching {
                    virtualizer = Virtualizer(0, 0).apply {
                        enabled = isEnabled
                        setStrength(virtualizerStrength.toShort())
                    }
                }
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                    loudnessEnhancer = LoudnessEnhancer(targetSession).apply {
                        enabled = isEnabled && isLoudnessNormalizationEnabled
                        setTargetGain(loudnessGainMb)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LoudnessEnhancer unsupported: ${e.message}")
            }

            applyAllSettings()
            Log.d(TAG, "Attached Equalizer effects to audioSessionId: $targetSession (enabled=$isEnabled)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach Equalizer to audioSessionId $targetSession: ${e.message}")
        }
    }

    private fun levelAtHz(hz: Float): Float {
        val levels = bandLevels
        val freqs = bandFrequencyHz
        if (levels.size != freqs.size) return 0f
        if (hz <= freqs.first()) return levels.first().toFloat()
        if (hz >= freqs.last()) return levels.last().toFloat()
        val i = freqs.indexOfLast { it <= hz }.coerceIn(0, freqs.size - 2)
        val f0 = ln(freqs[i])
        val f1 = ln(freqs[i + 1])
        val t = ((ln(hz) - f0) / (f1 - f0)).coerceIn(0f, 1f)
        return levels[i] + (levels[i + 1] - levels[i]) * t
    }

    fun applyAllSettings() {
        try {
            val effectsEnabled = isEnabled && !isCompareBypassed
            equalizer?.enabled = effectsEnabled
            bassBoost?.enabled = effectsEnabled
            virtualizer?.enabled = effectsEnabled

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                    loudnessEnhancer?.enabled = effectsEnabled && isLoudnessNormalizationEnabled
                    if (effectsEnabled && isLoudnessNormalizationEnabled) {
                        loudnessEnhancer?.setTargetGain(loudnessGainMb)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "LoudnessEnhancer apply error: ${e.message}")
            }

            if (effectsEnabled) {
                equalizer?.let { eq ->
                    try {
                        val range = eq.bandLevelRange
                        val minMb = range[0].toInt()
                        val maxMb = range[1].toInt()
                        val bandCount = eq.numberOfBands.toInt()
                        val target = (0 until bandCount).map { band ->
                            levelAtHz(eq.getCenterFreq(band.toShort()) / 1000f) // milliHz → Hz
                        }
                        for (band in 0 until bandCount) {
                            val mb = (target[band] * 100f).roundToInt().coerceIn(minMb, maxMb)
                            eq.setBandLevel(band.toShort(), mb.toShort())
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Band apply error: ${e.message}")
                    }
                }

                try {
                    bassBoost?.setStrength(bassBoostStrength.toShort())
                } catch (e: Exception) {
                    Log.w(TAG, "BassBoost strength error: ${e.message}")
                }

                try {
                    virtualizer?.setStrength(virtualizerStrength.toShort())
                } catch (e: Exception) {
                    Log.w(TAG, "Virtualizer strength error: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "applyAllSettings error: ${e.message}")
        }
    }

    fun toggleEnable(enable: Boolean) {
        isEnabled = enable
        applyAllSettings()
        EqStudioDsp.syncWithMasterEnable()
        saveState()
    }

    fun setCompareBypass(bypass: Boolean) {
        isCompareBypassed = bypass
        applyAllSettings()
    }

    fun toggleLoudnessNormalization(enable: Boolean) {
        isLoudnessNormalizationEnabled = enable
        applyAllSettings()
        saveState()
    }

    fun calculateToneCurve(x: Float, y: Float, focused: Boolean): List<Int> {
        val last = bandFrequencies.lastIndex.coerceAtLeast(1)
        return bandFrequencies.indices.map { index ->
            val position = index / last.toFloat() * 2f - 1f
            val tilt = x * position
            val contourWeight = if (focused) {
                exp(-(position * position) / 0.18f)
            } else {
                1f - abs(position)
            }
            (tilt + y * contourWeight).roundToInt().coerceIn(-15, 15)
        }
    }

    fun setTone(x: Float, y: Float, focused: Boolean) {
        toneX = x
        toneY = y
        isToneFocused = focused
        controlMode = "TONE"
        bandLevels = calculateToneCurve(x, y, focused)
        selectedPreset = "Custom Tone"
        applyAllSettings()
        saveState()
    }

    fun setBand(bandIndex: Int, levelDb: Int) {
        val current = bandLevels.toMutableList()
        if (bandIndex in current.indices) {
            current[bandIndex] = levelDb.coerceIn(-15, 15)
            bandLevels = current
            selectedPreset = "Custom"
            if (controlMode != "CURVE") controlMode = "BANDS"
            applyAllSettings()
            saveState()
        }
    }

    fun setBands(levels: List<Int>) {
        if (levels.size != bandLevels.size) return
        bandLevels = levels.map { it.coerceIn(-15, 15) }
        selectedPreset = "Custom"
        if (controlMode != "CURVE") controlMode = "BANDS"
        applyAllSettings()
        saveState()
    }

    fun setBass(strength: Int) {
        bassBoostStrength = strength.coerceIn(0, 1000)
        applyAllSettings()
        saveState()
    }

    fun setVirtual(strength: Int) {
        virtualizerStrength = strength.coerceIn(0, 1000)
        applyAllSettings()
        saveState()
    }

    fun applyPreset(presetName: String) {
        val profile = autoEqProfiles.firstOrNull { it.name == presetName } ?: return
        selectedPreset = profile.name
        controlMode = "BANDS"
        bandLevels = if (profile.bandLevels.size == 10) {
            profile.bandLevels
        } else {
            val old = profile.bandLevels
            listOf(
                old.getOrElse(0) { 0 }, old.getOrElse(0) { 0 },
                old.getOrElse(1) { 0 }, old.getOrElse(1) { 0 },
                old.getOrElse(2) { 0 }, old.getOrElse(2) { 0 },
                old.getOrElse(3) { 0 }, old.getOrElse(3) { 0 },
                old.getOrElse(4) { 0 }, old.getOrElse(4) { 0 }
            )
        }
        bassBoostStrength = (profile.bassBoost / 4).coerceIn(0, 300)
        virtualizerStrength = if (profile.brand == "Spatial") (profile.virtualizer / 2).coerceIn(0, 450) else 0
        applyAllSettings()
        saveState()
        recordPresetUsage(presetName)
    }

    fun suggestPreset(recentTracks: List<Track>): String {
        if (recentTracks.isEmpty()) return selectedPreset

        val recent = recentTracks.take(15).map { "${it.artist} ${it.title}".lowercase() }

        val genreKeywords = mapOf(
            "Electronic / EDM" to listOf("remix", "edm", "house", "techno", "trance", "bass", "drop", "dj", "electro"),
            "Techno / House" to listOf("techno", "house", "deep house", "club mix", "extended mix"),
            "Hip-Hop / Rap" to listOf("rap", "hip-hop", "hip hop", "boom bap", "freestyle", "cypher"),
            "Trap / Drill" to listOf("trap", "drill", "808", "phonk"),
            "Rock / Metal" to listOf("rock", "band", "guitar", "punk", "grunge"),
            "Pop / Commercial" to listOf("pop", "dance", "hits", "radio"),
            "Classical / Acoustic" to listOf("symphony", "concerto", "piano", "acoustic", "orchestra", "violin"),
            "Vocal / Podcast" to listOf("podcast", "interview", "speech", "talk", "radio show"),
            "Lo-Fi Chill" to listOf("lo-fi", "lofi", "chill", "relax", "study", "beats"),
            "Jazz Night" to listOf("jazz", "blues", "saxophone", "trumpet", "trio", "quartet")
        )

        for ((preset, keywords) in genreKeywords) {
            if (recent.any { trackStr -> keywords.any { kw -> trackStr.contains(kw) } }) {
                return preset
            }
        }

        val topUsed = presetUsageCount.maxByOrNull { it.value }?.key
        return topUsed ?: "Ref Neutral (:3)"
    }

    fun release() {
        try {
            equalizer?.release()
            bassBoost?.release()
            virtualizer?.release()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                loudnessEnhancer?.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "release error: ${e.message}")
        }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        activeSessionId = 0
    }
}
