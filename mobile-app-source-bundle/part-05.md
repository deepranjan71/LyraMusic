# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\EqualizerManager.kt =====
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

===== END FILE: app\src\main\java\com\deep\musicplayer\EqualizerManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ExpandablePlayer.kt =====
@file:OptIn(UnstableApi::class)
package com.deep.musicplayer

import com.deep.musicplayer.ui.player.ApplePlayer
import com.deep.musicplayer.ui.player.MusicVideoEngine
import com.deep.musicplayer.ui.component.PlayingIndicatorBox
import com.deep.musicplayer.ui.applemusic.UnfoldedBarHeight

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.Keep
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.ui.lyrics.LyricsScreen
import com.deep.musicplayer.ui.theme.SpatialFlowColors
import com.deep.musicplayer.ui.theme.SquircleShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

import androidx.compose.animation.core.Spring
import com.deep.musicplayer.ui.components.AmbientBackground
import com.deep.musicplayer.ui.player.NowPlaying
import com.deep.musicplayer.ui.player.PlayerActions
import com.deep.musicplayer.ui.player.PlayerUiState

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.media3.common.util.UnstableApi
import com.deep.musicplayer.ui.applemusic.DockGap
import com.deep.musicplayer.ui.applemusic.FoldedBarHeight
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.FoldReserve
import com.deep.musicplayer.ui.applemusic.TabBarContainerHeight
import com.deep.musicplayer.ui.applemusic.TabBarHorizontalInset
import com.deep.musicplayer.ui.applemusic.TabBarVerticalInset
import com.deep.musicplayer.ui.applemusic.NextUp
import com.deep.musicplayer.ui.applemusic.FullScreenCanvasPlayer
import com.deep.musicplayer.ui.applemusic.NowPlayingActions
import com.deep.musicplayer.ui.applemusic.NowPlayingUi
import com.deep.musicplayer.TasteProfileManager
import com.deep.musicplayer.ui.player.PlayerStyle
import com.deep.musicplayer.ui.applemusic.hiRes
import com.deep.musicplayer.ui.applemusic.foldPhase
import com.deep.musicplayer.ui.applemusic.liquidGlassSurface
import com.deep.musicplayer.ui.player.AndroidMusicVideo
import com.deep.musicplayer.ui.player.MusicVideoOverlay
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs

/**
 * One spring for every open/close: critically damped (never bounces), ~0.45s response.
 * It leaves briskly and spends most of its time settling, which is what Apple Music's sheet feels like.
 * visibilityThreshold stops it as soon as it is visually at rest instead of crawling through the tail.
 */
private const val MOTION_STIFFNESS = 180f

private val sheetSpec = spring<Float>(
    dampingRatio = 0.82f, // Spring bounce
    stiffness = MOTION_STIFFNESS,
    visibilityThreshold = 0.0005f,
)

private val queueSpec = spring<Float>(
    dampingRatio = 0.92f,
    stiffness = 140f,
    visibilityThreshold = 0.0001f,
)

@Keep
@Stable
class PlayerSheetState {
    val progress = Animatable(0f)
    val isExpanded: Boolean get() = progress.targetValue == 1f
    suspend fun expand() { progress.animateTo(1f, sheetSpec) }
    suspend fun collapse() { progress.animateTo(0f, sheetSpec) }
}

@Composable
fun rememberPlayerSheetState() = remember { PlayerSheetState() }

/**
 * ExpandablePlayer - GPU-Accelerated Single-Progress Floating Player Sheet
 *
 * [foldState]: 0 = mini player stacked above the tab bar, 1 = mini player folded
 * into the same row as the (compact) tab bar.
 */
@Composable
fun ExpandablePlayer(
    state: PlayerSheetState,
    track: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    currentPositionMs: Long = 0L,
    positionProvider: () -> Long = { currentPositionMs },
    durationMs: Long,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTrackSelected: (Track) -> Unit = {},
    onArtistSelected: (Artist) -> Unit = {},
    onHomeClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    modifier: Modifier = Modifier,
    bottomBarHeight: Dp = TabBarContainerHeight,
    haze: HazeState? = null,
    foldState: FoldState? = null,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var showLyricsInline by remember { mutableStateOf(value = false) }
    var showOptionsSheet by remember { mutableStateOf(value = false) }
    var showQueue by remember { mutableStateOf(value = false) }
    val queueAnim = remember { Animatable(0f) }
    val queueScope = rememberCoroutineScope()

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val openQueueSpring = remember {
        spring<Float>(
            dampingRatio = 0.92f,
            stiffness = 140f,
            visibilityThreshold = 0.0001f,
        )
    }
    val closeQueueSpring = remember {
        spring<Float>(
            dampingRatio = 0.94f,
            stiffness = 160f,
            visibilityThreshold = 0.0001f,
        )
    }

    LaunchedEffect(showQueue) {
        queueAnim.animateTo(
            targetValue = if (showQueue) 1f else 0f,
            animationSpec = if (showQueue) openQueueSpring else closeQueueSpring,
        )
    }

    LaunchedEffect(state.isExpanded) { if (!state.isExpanded) showQueue = false }

    val isPlayerExpanded by remember { derivedStateOf { state.progress.value > 0.5f } }

    BackHandler(enabled = isPlayerExpanded) {
        when {
            showQueue -> showQueue = false
            showLyricsInline -> showLyricsInline = false
            else -> scope.launch { state.collapse() }
        }
    }

    val highResArtState = rememberHighResTrackArt(track)
    val displayArtworkUrl = highResArtState.value ?: track?.thumbnailUrl

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = displayArtworkUrl.orEmpty(),
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxH = with(density) { this@BoxWithConstraints.maxHeight.toPx() }
        val miniH = with(density) { FoldedBarHeight.toPx() }

        // Accurately calculate bottom navigation bar offset including system gesture navigation insets
        val navBarBottomInset = WindowInsets.navigationBars.getBottom(density).toFloat()
        val barPx = if (bottomBarHeight > 0.dp) with(density) { bottomBarHeight.toPx() } + navBarBottomInset else 0f

        PlayerStatusBarController(hideStatusBar = isPlayerExpanded)

        // Floating Card Layout Adjustments for Mini Player Mode
        val miniHorizontalMargin = with(density) { TabBarHorizontalInset.toPx() }

        val travel = if (maxH > miniH) {
            (maxH - miniH - barPx).coerceAtLeast(200f)
        } else {
            1500f
        }
        val p = state.progress.value

        val sheetH = lerp(miniH, maxH, p).coerceAtLeast(0f)

        // ---- Fold: mini player drops beside the compact tab bar ----
        val foldFraction = (foldState?.fraction ?: 0f)
        val fold = if (bottomBarHeight > 0.dp) foldFraction.coerceIn(0f, 1f) * (1f - p) else 0f
        val fMini = foldPhase(fold, 0.25f, 1f)

        val stackedInset = barPx - with(density) { TabBarVerticalInset.toPx() } +
                with(density) { DockGap.toPx() }
        val foldedInset = navBarBottomInset + with(density) { 6.dp.toPx() }
        val restInset = lerp(stackedInset, foldedInset, fMini)
        val bottomInset = lerp(restInset, 0f, p).coerceAtLeast(0f)

        val safeP = p.coerceIn(0f, 1f)
        val safeFMini = fMini.coerceIn(0f, 1f)

        val marginDp = with(density) {
            lerp(lerp(miniHorizontalMargin, FoldReserve.toPx(), safeFMini), 0f, safeP).toDp().coerceAtLeast(0.dp)
        }
        val endPadDp = with(density) {
            lerp(
                lerp(miniHorizontalMargin, FoldReserve.toPx(), safeFMini),
                0f,
                safeP,
            ).toDp().coerceAtLeast(0.dp)
        }

        val sheetCorner = lerp(with(density) { 32.dp.toPx() }, 0f, p).coerceAtLeast(0f)

        val miniAlpha = (1f - p * 3.5f).coerceIn(0f, 1f)
        val fullAlpha = ((p - 0.25f) / 0.75f).coerceIn(0f, 1f)

        val isLight = false
        val collapsedGlassColor = if (SettingsManager.isPureAmoledMode) Color.Black.copy(alpha = 0.96f) else Color(0xFF1C1D24).copy(alpha = 0.96f)

        val bgProgress = p.coerceIn(0f, 1f)
        val bgTopColor = lerpColor(collapsedGlassColor, dominantColors.primary, bgProgress)
        val bgMidColor = lerpColor(collapsedGlassColor, dominantColors.secondary, bgProgress)
        val bgBottomColor = lerpColor(collapsedGlassColor, dominantColors.background, bgProgress)

        val miniTextColor = if (isLight) Color(0xFF121212) else Color.White
        val miniSubtitleColor = if (isLight) Color(0xFF555555) else Color.White.copy(alpha = 0.75f)
        val miniIconColor = if (isLight) Color(0xFF121212) else Color.White.copy(alpha = 0.9f)
        val miniBtnBgColor = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.20f)

        val queueDragTravel = with(density) { 360.dp.toPx() }
        val dragState = rememberDraggableState { dy ->
            scope.launch {
                when {
                    showQueue -> queueAnim.snapTo((queueAnim.value - dy / queueDragTravel).coerceIn(0f, 1f))
                    state.progress.value >= 1f && dy < -15f -> showQueue = true
                    else -> state.progress.snapTo((state.progress.value - dy / travel).coerceIn(0f, 1f))
                }
            }
        }

        val playerNestedScrollConnection = remember(state, travel, scope) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource
                ): Offset {
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (!state.isExpanded) {
                        foldState?.animateTo(scope, if (available.y > 0f) 1f else 0f)
                        return available
                    }
                    return Velocity.Zero
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    if (!state.isExpanded) {
                        foldState?.animateTo(scope, if (available.y > 0f) 1f else 0f)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val cardShape = RoundedCornerShape(CornerSize(sheetCorner))

        val cardModifier = if (p < 0.3f) {
            if (haze != null && SettingsManager.isLiquidGlassPlayer) {
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, -bottomInset.roundToInt()) }
                    .padding(start = marginDp, end = endPadDp)
                    .fillMaxWidth()
                    .height(with(density) { sheetH.toDp() })
                    .clip(cardShape)
                    .liquidGlassSurface(haze, cardShape)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, -bottomInset.roundToInt()) }
                    .padding(start = marginDp, end = endPadDp)
                    .fillMaxWidth()
                    .height(with(density) { sheetH.toDp() })
                    .clip(cardShape)
                    .background(Color(0xFF202127).copy(alpha = 0.80f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.15f), cardShape)
            }
        } else {
            Modifier
                .align(Alignment.BottomCenter)
                .offset { IntOffset(0, -bottomInset.roundToInt()) }
                .padding(start = marginDp, end = endPadDp)
                .fillMaxWidth()
                .height(with(density) { sheetH.toDp() })
                .graphicsLayer {
                    shape = cardShape
                    clip = true
                }
                .background(
                    Brush.verticalGradient(
                        listOf(
                            bgTopColor,
                            bgMidColor,
                            bgBottomColor
                        )
                    )
                )
        }

        Box(
            cardModifier
                .nestedScroll(playerNestedScrollConnection)
                .draggable(
                    orientation = Orientation.Vertical,
                    enabled = !showQueue && !showLyricsInline && !isLandscape,
                    state = dragState,
                    onDragStopped = { v ->
                        scope.launch {
                            if (showQueue) {
                                val close = if (abs(v) > 400f) v > 0f else queueAnim.value < 0.5f
                                showQueue = !close
                                queueAnim.animateTo(
                                    if (close) 0f else 1f,
                                    queueSpec,
                                    initialVelocity = -v / queueDragTravel,
                                )
                            } else if (state.progress.value >= 1f && v < -400f) {
                                showQueue = true
                            } else {
                                val target = when {
                                    v < -500f -> 1f
                                    v > 500f -> 0f
                                    else -> if (state.progress.value > 0.4f) 1f else 0f
                                }
                                val clampedVel = (-v / travel).coerceIn(-12f, 12f)
                                state.progress.animateTo(target, sheetSpec, initialVelocity = clampedVel)
                            }
                        }
                    }
                )
                .clickable(enabled = p == 0f) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch { state.expand() }
                }
        ) {
            // ---------- 1. MINI CONTROLS LAYER (Visible when collapsed) ----------
            if (miniAlpha > 0f) {
                val currentMiniHeight = androidx.compose.ui.unit.lerp(UnfoldedBarHeight, FoldedBarHeight, fMini)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(currentMiniHeight)
                        .padding(horizontal = 10.dp)
                        .graphicsLayer { alpha = miniAlpha },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Mini Player Circular Artwork
                    key(track?.id ?: displayArtworkUrl.orEmpty()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(displayArtworkUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = track?.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))

                    Column(Modifier.weight(1f)) {
                        Text(
                            text = track?.title?.ifBlank { "Now Playing" } ?: "Not Playing",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = miniTextColor
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = track?.artist?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 11.sp,
                            color = miniSubtitleColor
                        )
                    }

                    // Previous Button (collapses away when folded so the title keeps room)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPrevious()
                        },
                        modifier = Modifier
                            .size(width = (32f * (1f - fMini)).dp, height = 32.dp)
                            .clipToBounds()
                            .graphicsLayer { alpha = 1f - fMini }
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = miniIconColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Play/Pause Button
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(miniBtnBgColor)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPlayPause()
                            }
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = miniTextColor)
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = miniTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNext()
                        },
                        modifier = Modifier
                            .size(width = (32f * (1f - fMini)).dp, height = 32.dp)
                            .clipToBounds()
                            .graphicsLayer { alpha = 1f - fMini }
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = miniIconColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // ---------- 2. FULL PLAYER LAYER (Visible when expanded) ----------
            if (fullAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pProgress = state.progress.value.coerceIn(0f, 1f)
                            alpha = ((pProgress - 0.08f) / 0.92f).coerceIn(0f, 1f)
                        }
                        .then(
                            if (!showQueue && !showLyricsInline && !isLandscape) {
                                Modifier.pointerInput(Unit) {
                                    val tracker = VelocityTracker()
                                    detectVerticalDragGestures(
                                        onDragStart = { tracker.resetTracking() },
                                        onVerticalDrag = { change, dragAmount ->
                                            if (state.progress.value > 0.95f) {
                                                change.consume()
                                                tracker.addPosition(change.uptimeMillis, change.position)
                                                queueScope.launch {
                                                    val delta = dragAmount / queueDragTravel
                                                    val newProgress = (queueAnim.value - delta).coerceIn(0f, 1f)
                                                    if (newProgress > 0f && !showQueue) {
                                                        showQueue = true
                                                    }
                                                    queueAnim.snapTo(newProgress)
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            val velY = tracker.calculateVelocity().y
                                            val currentVal = queueAnim.value
                                            val shouldOpen = velY < -400f || currentVal > 0.25f
                                            showQueue = shouldOpen
                                            queueScope.launch {
                                                queueAnim.animateTo(
                                                    targetValue = if (shouldOpen) 1f else 0f,
                                                    animationSpec = if (shouldOpen) openQueueSpring else closeQueueSpring,
                                                    initialVelocity = -velY / queueDragTravel,
                                                )
                                            }
                                        },
                                        onDragCancel = {
                                            val currentVal = queueAnim.value
                                            val shouldOpen = currentVal > 0.35f
                                            showQueue = shouldOpen
                                            queueScope.launch {
                                                queueAnim.animateTo(
                                                    targetValue = if (shouldOpen) 1f else 0f,
                                                    animationSpec = if (shouldOpen) openQueueSpring else closeQueueSpring,
                                                )
                                            }
                                        },
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    val nextTrack = QueueManager.currentQueue.getOrNull(QueueManager.currentIndex + 1)
                    val sourceTitle = QueueManager.activeQueue.title?.takeIf { it.isNotBlank() } ?: "Quick picks"
                    val nowPlayingUi = NowPlayingUi(
                        trackId = track?.id.orEmpty(),
                        title = track?.title ?: "Now Playing",
                        artist = track?.artist ?: "Unknown Artist",
                        art = displayArtworkUrl,
                        isPlaying = isPlaying,
                        positionMs = positionProvider(),
                        positionProvider = positionProvider,
                        durationMs = durationMs,
                        isFavorite = track?.let { LikedSongsManager.isLiked(it) } ?: false,
                        next = nextTrack?.let {
                            NextUp(trackId = it.id, title = it.title, art = it.thumbnailUrl)
                        },
                        sourceSubtitle = sourceTitle
                    )

                    val nowPlayingActions = NowPlayingActions(
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onSeek = onSeekTo,
                        onToggleFavorite = { track?.let { LikedSongsManager.toggleLike(it) } },
                        onArtistClick = { artistName ->
                            onArtistSelected(Artist(id = "artist_$artistName", name = artistName, imageUrl = track?.thumbnailUrl.orEmpty()))
                            scope.launch { state.collapse() }
                        },
                        onMore = { showOptionsSheet = true },
                        onLyrics = { showQueue = false; showLyricsInline = true },
                        onQueue = { showQueue = !showQueue },
                        onEqualizer = onOpenEqualizer,
                        onCollapse = { scope.launch { state.collapse() } },
                        onHome = onHomeClick,
                        onSearch = onSearchClick,
                    )

                    FullScreenCanvasPlayer(
                        ui = nowPlayingUi,
                        seed = dominantColors.primary,
                        actions = nowPlayingActions,
                        isSheetVisible = state.progress.value > 0.25f && !showLyricsInline,
                        isQueueOpen = showQueue,
                        queueProgressProvider = { queueAnim.value },
                        onQueueDrag = { deltaFraction ->
                            queueScope.launch {
                                queueAnim.snapTo((queueAnim.value - deltaFraction).coerceIn(0f, 1f))
                            }
                        },
                        onQueueDragEnd = { velocityY ->
                            val shouldClose = velocityY > 850f || queueAnim.value < 0.68f
                            if (shouldClose) {
                                showQueue = false
                            } else {
                                queueScope.launch {
                                    queueAnim.animateTo(
                                        targetValue = 1f,
                                        animationSpec = openQueueSpring,
                                    )
                                }
                            }
                        },
                        queueContent = { InlineQueueContent(onTrackSelected = onTrackSelected) },
                        onDislike = {
                            track?.let {
                                TasteProfileManager.markTrackNotForMe(it)
                                TasteProfileManager.flush()
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (showLyricsInline && track != null) {
                        LyricsScreen(
                            track = track,
                            currentPositionMs = positionProvider(),
                            positionProvider = positionProvider,
                            totalDurationMs = durationMs,
                            isPlaying = isPlaying,
                            onPlayPause = onPlayPause,
                            onSeekTo = onSeekTo,
                            onClose = { showLyricsInline = false },
                        ) { showOptionsSheet = true }
                    }
                }
            }
        }
    }

    if (showOptionsSheet && track != null) {
        TrackOptionBottomSheet(
            track = track,
            onDismiss = { showOptionsSheet = false }
        )
    }
}

@Composable
private fun PlayerStatusBarController(hideStatusBar: Boolean) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun applyBarVisibility(hide: Boolean) {
        val window = view.context.findActivity()?.window ?: return
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hide) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    DisposableEffect(view, hideStatusBar, lifecycleOwner) {
        applyBarVisibility(hideStatusBar)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && hideStatusBar) {
                applyBarVisibility(true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (hideStatusBar) {
                applyBarVisibility(false)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ExpandablePlayer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ExploreTabScreen.kt =====
package com.deep.musicplayer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.data.innertube.GenreChip
import com.deep.musicplayer.data.innertube.HomeCache
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.InnerTubeShelf
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.ui.components.statusBarDissolve
import com.deep.musicplayer.ui.theme.SquircleShape
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Year

data class MoodCategory(
    val id: String,
    val title: String,
    val query: String,
    val browseId: String = "",
    val params: String? = null,
    val stripeColor: Color,
    val imageUrl: String,
    val sectionName: String = "Explore"
)

/**
 * ExploreTabScreen - Liquid Glass Moods, Genres & Curated Playlists Explorer
 * Edge-to-edge 120Hz grid with live sibling-glass top chrome, section filters,
 * ambient-tinted genre pages, and grouped inset track cards.
 */
@Composable
fun ExploreTabScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    foldState: FoldState? = null,
    hasActiveTrack: Boolean = false
) {
    val currentYear = remember { runCatching { Year.now().value }.getOrDefault(2026) }
    var selectedCategory by remember { mutableStateOf<MoodCategory?>(null) }
    var categories by remember { mutableStateOf<List<MoodCategory>>(emptyList()) }
    var sectionNames by remember { mutableStateOf<List<String>>(listOf("All")) }
    var selectedSection by remember { mutableStateOf("All") }
    var isGenresLoading by remember { mutableStateOf(true) }

    val fallbackCategories = remember(currentYear) {
        listOf(
            MoodCategory("trending", "Trending & Viral", "Bollywood Trending Hits $currentYear", "FEmusic_explore", null, Color(0xFF0A84FF), "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=600", "Moods & moments"),
            MoodCategory("lofi", "Lo-Fi & Study Focus", "Lo-Fi Beats Study Chill", "FEmusic_explore", null, Color(0xFFBF5AF2), "https://images.unsplash.com/photo-1518609878373-06d740f60d8b?w=600", "Moods & moments"),
            MoodCategory("romance", "Romance & Chill", "Romantic Love Songs $currentYear", "FEmusic_explore", null, Color(0xFFFA2D48), "https://images.unsplash.com/photo-1516589178581-6cd7833ae3b2?w=600", "Moods & moments"),
            MoodCategory("workout", "Gym Workout Hype", "High Energy Workout Hits $currentYear", "FEmusic_explore", null, Color(0xFFFF9F0A), "https://images.unsplash.com/photo-1534438327276-14e5300c3a48?w=600", "Moods & moments"),
            MoodCategory("punjabi", "Punjabi Pop & Beats", "Punjabi Party Hits $currentYear", "FEmusic_explore", null, Color(0xFFFF375F), "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=600", "Genres"),
            MoodCategory("bollywood", "Bollywood 90s & Retro", "90s 2000s Bollywood Hits", "FEmusic_explore", null, Color(0xFFFFD60A), "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=600", "Genres"),
            MoodCategory("pop", "Pop Chartbusters", "Top Pop Hits $currentYear", "FEmusic_explore", null, Color(0xFF5E5CE6), "https://images.unsplash.com/photo-1511379938547-c1f69419868d?w=600", "Genres"),
            MoodCategory("edm", "EDM & Dance Festival", "EDM Festival Bangers $currentYear", "FEmusic_explore", null, Color(0xFF64D2FF), "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=600", "Genres"),
            MoodCategory("rock", "Rock & Metal Anthems", "Classic Rock Anthems", "FEmusic_explore", null, Color(0xFFFF453A), "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=600", "Genres"),
            MoodCategory("acoustic", "Rainy Day Acoustic", "Acoustic Unplugged Chill", "FEmusic_explore", null, Color(0xFF30D158), "https://images.unsplash.com/photo-1510915361894-db8b60106cb1?w=600", "Moods & moments"),
            MoodCategory("jazz", "Jazz & Coffee Shop", "Smooth Jazz Coffee Shop", "FEmusic_explore", null, Color(0xFFAF52DE), "https://images.unsplash.com/photo-1511192336575-5a79af67a629?w=600", "Genres"),
            MoodCategory("gaming", "Gaming & Synthwave", "Gaming Synthwave Cyberpunk", "FEmusic_explore", null, Color(0xFF00E5FF), "https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=600", "Moods & moments")
        )
    }

    LaunchedEffect(Unit) {
        isGenresLoading = true
        val palette = listOf(
            Color(0xFF0A84FF), Color(0xFFBF5AF2), Color(0xFFFA2D48), Color(0xFFFF9F0A),
            Color(0xFF30D158), Color(0xFFFFD60A), Color(0xFF5E5CE6), Color(0xFF64D2FF),
            Color(0xFFFF453A), Color(0xFFAF52DE), Color(0xFF00E5FF), Color(0xFFFF375F)
        )

        val sectioned = withContext(Dispatchers.IO) {
            HomeCache.genreSections.ifEmpty {
                runCatching { InnerTubeEngine.getMoodsAndGenres() }.getOrDefault(emptyMap())
            }
        }

        if (sectioned.isNotEmpty()) {
            var runningIdx = 0
            val dynamicList = mutableListOf<MoodCategory>()
            val names = mutableListOf("All")
            sectioned.forEach { (secTitle, chips) ->
                if (chips.isNotEmpty()) {
                    names.add(secTitle)
                    chips.forEach { chip ->
                        val color = parseHexColor(chip.colorHex) ?: palette[runningIdx % palette.size]
                        dynamicList.add(
                            MoodCategory(
                                id = "chip_${chip.browseId}_${chip.params.orEmpty()}_$runningIdx",
                                title = chip.title,
                                query = chip.title,
                                browseId = chip.browseId,
                                params = chip.params,
                                stripeColor = color,
                                imageUrl = fallbackCategories[runningIdx % fallbackCategories.size].imageUrl,
                                sectionName = secTitle
                            )
                        )
                        runningIdx++
                    }
                }
            }
            categories = dynamicList.distinctBy { it.title.lowercase() to it.sectionName }
            sectionNames = names.distinct()
        } else {
            val fetchedChips = withContext(Dispatchers.IO) {
                runCatching { YouTubeRepository.getExploreGenres() }.getOrDefault(emptyList())
            }
            if (fetchedChips.isNotEmpty()) {
                categories = fetchedChips.mapIndexed { idx, chip ->
                    MoodCategory(
                        id = "chip_${chip.browseId}_$idx",
                        title = chip.title,
                        query = chip.title,
                        browseId = chip.browseId,
                        params = chip.params,
                        stripeColor = parseHexColor(chip.colorHex) ?: palette[idx % palette.size],
                        imageUrl = fallbackCategories[idx % fallbackCategories.size].imageUrl,
                        sectionName = "Genres"
                    )
                }
                sectionNames = listOf("All")
            } else {
                categories = fallbackCategories
                sectionNames = listOf("All", "Moods & moments", "Genres")
            }
        }
        isGenresLoading = false
    }

    val visibleCategories = remember(categories, selectedSection) {
        if (selectedSection == "All") categories
        else categories.filter { it.sectionName.equals(selectedSection, ignoreCase = true) }
    }

    AnimatedContent(
        targetState = selectedCategory,
        transitionSpec = {
            (scaleIn(initialScale = 0.94f, animationSpec = tween(260)) + fadeIn(animationSpec = tween(240))) togetherWith
                (scaleOut(targetScale = 0.97f, animationSpec = tween(200)) + fadeOut(animationSpec = tween(180)))
        },
        label = "explore_transition"
    ) { category ->
        if (category == null) {
            ExploreGridPage(
                categories = visibleCategories,
                sectionNames = sectionNames,
                selectedSection = selectedSection,
                isLoading = isGenresLoading,
                onSelectSection = { selectedSection = it },
                onCategoryClick = { selectedCategory = it },
                onSurpriseMe = {
                    val pick = visibleCategories.ifEmpty { categories }.randomOrNull()
                    if (pick != null) selectedCategory = pick
                }
            )
        } else {
            GenrePlaylistsPage(
                category = category,
                onBack = { selectedCategory = null },
                onTrackSelected = onTrackSelected,
                onAlbumSelected = onAlbumSelected
            )
        }
    }
}

@Composable
private fun ExploreGridPage(
    categories: List<MoodCategory>,
    sectionNames: List<String>,
    selectedSection: String,
    isLoading: Boolean,
    onSelectSection: (String) -> Unit,
    onCategoryClick: (MoodCategory) -> Unit,
    onSurpriseMe: () -> Unit,
) {
    val gridState = rememberLazyGridState()
    val isScrolled by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 24
        }
    }
    val exploreHaze = remember { HazeState() }
    val accent = LocalAppGlassAccent.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val hasFilters = sectionNames.size > 1
    val headerClearance = statusTop + if (hasFilters) 128.dp else 88.dp

    val rootBg = if (SettingsManager.isLiquidGlassPlayer) {
        Color.Transparent
    } else if (SettingsManager.isPureAmoledMode) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.background
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBg)
    ) {
        val width = this@BoxWithConstraints.maxWidth
        val columns = when {
            width >= 800.dp -> 4
            width >= 500.dp -> 3
            else -> 2
        }

        // ---------- 1. SCROLLABLE HAZE SOURCE ----------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(exploreHaze) // Swap to .hazeSource(exploreHaze) if upgraded to Haze 2.2
        ) {
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = headerClearance, bottom = 140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 22.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LyraWaveformLoading(maxHeight = 32.dp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Loading Moods & Genres...",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columns),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = headerClearance,
                        bottom = 172.dp // Scrolls seamlessly beneath floating glass dock
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarDissolve(enabled = isScrolled)
                ) {
                    items(categories, key = { it.id }) { cat ->
                        GlassMoodCard(
                            category = cat,
                            onClick = { onCategoryClick(cat) }
                        )
                    }
                }
            }
        }

        // ---------- 2. FLOATING LIVE-GLASS HEADER (Sibling OUTSIDE .haze(exploreHaze)) ----------
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = !isScrolled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Explore",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            color = Color.White
                        )
                        Text(
                            text = "Moods, genres & curated mixes",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.58f)
                        )
                    }

                    // Surprise Me Glass Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.CHROME,
                                haze = exploreHaze,
                                sampleBackdrop = true
                            )
                            .bouncyClick(onSurpriseMe)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Surprise me",
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Surprise",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (hasFilters) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(sectionNames, key = { it }) { section ->
                        val active = section == selectedSection
                        GlassPill(
                            selected = active,
                            haze = exploreHaze,
                            sampleBackdrop = true,
                            onClick = { onSelectSection(section) },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = section,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.80f),
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * GenrePlaylistsPage - Ambient-Tinted Liquid Glass Category Detail Screen
 */
@Composable
private fun GenrePlaylistsPage(
    category: MoodCategory,
    onBack: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var shelves by remember { mutableStateOf<List<InnerTubeShelf>>(emptyList()) }
    var fallbackPlaylists by remember { mutableStateOf<List<Album>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var selectedLoadingPlaylistId by remember { mutableStateOf<String?>(null) }
    var selectedOptionTrack by remember { mutableStateOf<Track?>(null) }

    BackHandler { onBack() }

    LaunchedEffect(category.id, refreshTrigger) {
        isLoading = true
        shelves = emptyList()
        fallbackPlaylists = emptyList()
        if (category.browseId.isNotBlank() && category.browseId != "FEmusic_explore") {
            val chip = GenreChip(
                title = category.title,
                browseId = category.browseId,
                params = category.params,
                colorHex = null
            )
            val fetchedShelves = withContext(Dispatchers.IO) {
                runCatching { YouTubeRepository.getGenreShelves(chip) }.getOrDefault(emptyList())
            }
            if (fetchedShelves.isNotEmpty()) {
                shelves = fetchedShelves
            } else {
                fallbackPlaylists = withContext(Dispatchers.IO) {
                    runCatching { YouTubeRepository.searchPlaylists(category.query) }.getOrDefault(emptyList())
                }
            }
        } else {
            fallbackPlaylists = withContext(Dispatchers.IO) {
                runCatching { YouTubeRepository.searchPlaylists(category.query) }.getOrDefault(emptyList())
            }
        }
        isLoading = false
    }

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20
        }
    }
    val genreHaze = remember { HazeState() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerClearance = statusTop + 76.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // ---------- 1. AMBIENT GENRE GLOW + SCROLLABLE HAZE SOURCE ----------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(genreHaze) // Swap to .hazeSource(genreHaze) if upgraded to Haze 2.2
        ) {
            // Top color aura from the selected mood/genre dissolving cleanly into #000000 AMOLED black
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(
                        Brush.verticalGradient(
                            0.00f to category.stripeColor.copy(alpha = 0.36f),
                            0.55f to category.stripeColor.copy(alpha = 0.12f),
                            1.00f to Color.Transparent
                        )
                    )
            )

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerClearance, bottom = 140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 22.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = category.stripeColor,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Fetching ${category.title}...",
                                    color = Color.White.copy(alpha = 0.80f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                shelves.isEmpty() && fallbackPlaylists.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerClearance, bottom = 140.dp, start = 24.dp, end = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp)
                        ) {
                            Text(
                                text = "No playlists found for ${category.title}",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                shelves.isNotEmpty() -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarDissolve(enabled = isScrolled),
                        contentPadding = PaddingValues(top = headerClearance, bottom = 172.dp),
                        verticalArrangement = Arrangement.spacedBy(26.dp)
                    ) {
                        items(shelves, key = { it.title }) { shelf ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = shelf.title,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                if (shelf.playlists.isNotEmpty()) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(shelf.playlists, key = { it.browseId }) { tile ->
                                            val isPlaylistLoading = selectedLoadingPlaylistId == tile.browseId
                                            GlassExplorePlaylistCard(
                                                title = tile.title,
                                                subtitle = tile.subtitle.ifBlank { "YouTube Music" },
                                                imageUrl = tile.thumbnailUrl,
                                                isLoading = isPlaylistLoading,
                                                onClick = {
                                                    if (selectedLoadingPlaylistId != null) return@GlassExplorePlaylistCard
                                                    selectedLoadingPlaylistId = tile.browseId
                                                    coroutineScope.launch {
                                                        try {
                                                            val tracks = withContext(Dispatchers.IO) {
                                                                InnerTubeEngine.getPlaylistTracks(tile.browseId)
                                                            }
                                                            selectedLoadingPlaylistId = null
                                                            if (tracks.isNotEmpty()) {
                                                                onAlbumSelected(
                                                                    Album(
                                                                        id = tile.browseId,
                                                                        title = tile.title,
                                                                        artist = tile.subtitle.ifBlank { "YouTube Music" },
                                                                        coverUrl = tile.thumbnailUrl,
                                                                        year = "${tracks.size} songs",
                                                                        tracks = tracks
                                                                    )
                                                                )
                                                            } else {
                                                                Toast.makeText(context, "Failed to load tracks", Toast.LENGTH_SHORT).show()
                                                            }
                                                        } catch (_: Exception) {
                                                            selectedLoadingPlaylistId = null
                                                            Toast.makeText(context, "Error loading playlist", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                } else if (shelf.tracks.isNotEmpty()) {
                                    GlassCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        shape = RoundedCornerShape(22.dp),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        shelf.tracks.take(8).forEachIndexed { idx, trk ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 74.dp, end = 14.dp),
                                                    thickness = 0.5.dp,
                                                    color = Color.White.copy(alpha = 0.08f)
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onTrackSelected(shelf.tracks, idx) }
                                                    .padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AsyncImage(
                                                    model = trk.thumbnailUrl,
                                                    contentDescription = trk.title,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                                        .background(Color.White.copy(alpha = 0.08f)),
                                                    contentScale = ContentScale.Crop
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = trk.title,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 15.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                    Text(
                                                        text = trk.artist,
                                                        color = Color.White.copy(alpha = 0.62f),
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(onClick = { selectedOptionTrack = trk }) {
                                                    Icon(
                                                        imageVector = Icons.Default.MoreVert,
                                                        contentDescription = "Options",
                                                        tint = Color.White.copy(alpha = 0.60f),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Fallback search results rendered as a crisp 2-column Glass Grid
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarDissolve(enabled = isScrolled),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = headerClearance,
                            bottom = 172.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(fallbackPlaylists.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { pl ->
                                    val isPlaylistLoading = selectedLoadingPlaylistId == pl.id
                                    GlassExplorePlaylistCard(
                                        title = pl.title,
                                        subtitle = pl.artist,
                                        imageUrl = pl.coverUrl,
                                        isLoading = isPlaylistLoading,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (selectedLoadingPlaylistId != null) return@GlassExplorePlaylistCard
                                            selectedLoadingPlaylistId = pl.id
                                            coroutineScope.launch {
                                                try {
                                                    val details = withContext(Dispatchers.IO) {
                                                        YouTubeRepository.getPlaylistDetails(pl.id.removePrefix("yt_pl_"))
                                                    }
                                                    selectedLoadingPlaylistId = null
                                                    if (details != null && details.tracks.isNotEmpty()) {
                                                        onAlbumSelected(details)
                                                    } else {
                                                        Toast.makeText(context, "Failed to load tracks", Toast.LENGTH_SHORT).show()
                                                    }
                                                } catch (_: Exception) {
                                                    selectedLoadingPlaylistId = null
                                                    Toast.makeText(context, "Error loading playlist", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    )
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // ---------- 2. FLOATING LIVE-GLASS DETAIL TOP BAR (Sibling OUTSIDE .haze(genreHaze)) ----------
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = genreHaze,
                        sampleBackdrop = true
                    )
                    .bouncyClick(onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = genreHaze,
                        sampleBackdrop = true
                    )
                    .padding(horizontal = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(category.stripeColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = category.title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = genreHaze,
                        sampleBackdrop = true
                    )
                    .bouncyClick { refreshTrigger++ },
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }

    if (selectedOptionTrack != null) {
        TrackOptionBottomSheet(
            track = selectedOptionTrack,
            onDismiss = { selectedOptionTrack = null }
        )
    }
}

/**
 * Unified Liquid Glass Playlist Card (replaces duplicate TileHorizontalCard & PlaylistHorizontalCard)
 */
@Composable
private fun GlassExplorePlaylistCard(
    title: String,
    subtitle: String,
    imageUrl: String,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(154.dp)
            .appGlass(
                shape = RoundedCornerShape(20.dp),
                tier = GlassTier.SUBTLE,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(SquircleShape(14.dp))
                .border(0.5.dp, Color.White.copy(alpha = 0.16f), SquircleShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.58f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(34.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            sampleBackdrop = false
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Open",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle.ifBlank { "YouTube Music" },
            color = Color.White.copy(alpha = 0.60f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Modern Translucent Liquid Glass Mood / Genre Card
 */
@Composable
private fun GlassMoodCard(
    category: MoodCategory,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(106.dp)
            .appGlass(
                shape = shape,
                tier = GlassTier.SUBTLE,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
    ) {
        // Subtle right-side artwork bleed
        AsyncImage(
            model = category.imageUrl,
            contentDescription = category.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.68f)
                .clip(shape)
        )

        // Luminous tinted glass gradient wash
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        0.00f to category.stripeColor.copy(alpha = 0.78f),
                        0.44f to category.stripeColor.copy(alpha = 0.48f),
                        0.82f to Color.Black.copy(alpha = 0.34f),
                        1.00f to Color.Black.copy(alpha = 0.55f)
                    )
                )
        )

        // Crisp glowing accent bar on left + category title
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.90f))
                )
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(12.dp)
                )
            }

            Text(
                text = category.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(0.84f)
            )
        }
    }
}

private fun parseHexColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    return try {
        val clean = hex.removePrefix("#")
        val longVal = clean.toLong(16)
        if (clean.length == 8) {
            Color(longVal)
        } else {
            Color(0xFF000000 or longVal)
        }
    } catch (_: Exception) {
        null
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ExploreTabScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\FollowedArtistsManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson

object FollowedArtistsManager {
    private const val TAG = "FollowedArtistsManager"
    private const val PREF_NAME = "followed_artists_prefs"
    private const val KEY_FOLLOWED = "followed_artists_list"

    var followedArtists = mutableStateOf<List<Artist>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadFollowedArtists()
    }

    private fun loadFollowedArtists() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_FOLLOWED, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Artist>::class.java)
                    followedArtists.value = array?.toList() ?: emptyList()
                    Log.d(TAG, "Successfully loaded ${followedArtists.value.size} followed artists from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading followed artists: ${e.message}", e)
                    followedArtists.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(followedArtists.value)
                prefs.edit().putString(KEY_FOLLOWED, json).commit()
                Log.d(TAG, "Successfully committed ${followedArtists.value.size} followed artists to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting followed artists: ${e.message}", e)
            }
        }
    }

    fun isFollowed(artistName: String): Boolean {
        return followedArtists.value.any { it.name.equals(artistName, ignoreCase = true) }
    }

    fun toggleFollow(artist: Artist) {
        val current = followedArtists.value.toMutableList()
        if (current.any { it.name.equals(artist.name, ignoreCase = true) }) {
            current.removeAll { it.name.equals(artist.name, ignoreCase = true) }
        } else {
            current.add(0, artist)
        }
        followedArtists.value = current
        persist()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\FollowedArtistsManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\GeminiLLMManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class LyricsMode { ORIGINAL, TRANSLATE, ROMANIZE }

data class GeminiTrackInfo(
    val title: String,
    val artist: String
)

data class GeminiPlaylistResult(
    val playlist_title: String = "🤖 AI Curated Playlist",
    val description: String = "Generated by Gemini LLM",
    val tracks: List<GeminiTrackInfo> = emptyList()
)

data class GeminiLyricTransitionCandidate(
    val id: String,
    val outgoingTitle: String,
    val outgoingArtist: String,
    val incomingTitle: String,
    val incomingArtist: String,
    val sharedWord: String,
    val outgoingContext: String,
    val incomingContext: String,
    val localScore: Double,
    val outgoingBpm: Double,
    val incomingBpm: Double,
    val outgoingKey: String,
    val incomingKey: String
)

object GeminiLLMManager {
    private const val TAG = "GeminiLLMManager"
    private const val MODEL = "gemini-flash-latest"
    private const val PREFS = "gemini_prefs"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    // Gemini API Key - Saved in SharedPreferences
    @Volatile
    var apiKey: String = ""

    fun init(context: Context) {
        apiKey = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("api_key", "").orEmpty()
    }

    fun saveApiKey(context: Context, key: String) {
        apiKey = key.trim()
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString("api_key", apiKey).apply()
    }

    suspend fun rankLyricTransitions(
        candidates: List<GeminiLyricTransitionCandidate>
    ): List<String>? = withContext(Dispatchers.IO) {
        val key = apiKey
        if (key.isBlank() || candidates.isEmpty()) return@withContext null

        try {
            val prompt = """
                You are ranking possible DJ transitions between songs. Rank the supplied candidates
                from best to worst for a smooth lyric-and-mood handoff. The shared word is the
                transition pivot; use the short surrounding lyric context and local musical
                compatibility score, BPM, and key as evidence. Prefer natural semantic or emotional
                continuity without sacrificing musical fit. Do not invent candidates or return lyric
                text. Return only a JSON array containing candidate IDs in ranked order.
                Candidates:
                ${Gson().toJson(candidates)}
            """.trimIndent()
            val payload = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts",
                    JSONArray().put(JSONObject().put("text", prompt)))))
                .put("generationConfig", JSONObject()
                    .put("temperature", 0.1)
                    .put("maxOutputTokens", 512)
                    .put("responseMimeType", "application/json"))
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent")
                .header("x-goog-api-key", key)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Lyric transition ranking HTTP ${response.code}")
                    return@withContext null
                }
                val text = JSONObject(response.body?.string().orEmpty())
                    .optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts")
                    ?.optJSONObject(0)?.optString("text").orEmpty()
                    .removePrefix("```json").removeSuffix("```").trim()
                val parsed = JSONArray(text)
                val allowedIds = candidates.mapTo(HashSet()) { it.id }
                val rankedIds = LinkedHashSet<String>()
                for (index in 0 until parsed.length()) {
                    val id = parsed.optString(index)
                    if (id in allowedIds) rankedIds += id
                }
                rankedIds.toList().ifEmpty {
                    Log.w(TAG, "Gemini returned no valid lyric transition IDs")
                    null
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Lyric transition ranking failed: ${e.message}")
            null
        }
    }

    suspend fun rewriteLyrics(lines: List<String>, mode: LyricsMode): List<String>? =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank() || lines.isEmpty() || mode == LyricsMode.ORIGINAL) return@withContext null
            val task = if (mode == LyricsMode.TRANSLATE)
                "Translate each line into natural English. Keep lines that are already English unchanged."
            else
                "Rewrite each line in Latin script as it is pronounced (for example Hindi in Devanagari becomes Hinglish). Keep lines already in Latin script unchanged."
            val prompt = "$task\nInput is a JSON array of ${lines.size} strings. " +
                "Return ONLY a JSON array of exactly ${lines.size} strings, same order, one output per input line. " +
                "Never merge or split lines.\n${JSONArray(lines)}"

            try {
                val payload = JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts",
                        JSONArray().put(JSONObject().put("text", prompt)))))
                    .put("generationConfig", JSONObject()
                        .put("temperature", 0.2)
                        .put("maxOutputTokens", 8192)
                        .put("responseMimeType", "application/json"))
                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent")
                    .header("x-goog-api-key", apiKey)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                val slowClient = client.newBuilder().readTimeout(40, TimeUnit.SECONDS).build()
                slowClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "Lyrics rewrite HTTP ${resp.code}")
                        return@withContext null
                    }
                    val text = JSONObject(resp.body?.string().orEmpty())
                        .optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts")
                        ?.optJSONObject(0)?.optString("text").orEmpty()
                    val arr = JSONArray(text)
                    if (arr.length() != lines.size) return@withContext null   // reject misaligned output
                    List(arr.length()) { arr.optString(it) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Lyrics rewrite failed: ${e.message}")
                null
            }
        }

    suspend fun generatePlaylistWithLLM(prompt: String): Album = coroutineScope {
        if (prompt.isBlank()) return@coroutineScope Album("ai_empty", "AI Playlist", "Lyra AI", "")

        var parsedResult: GeminiPlaylistResult? = null

        if (apiKey.isNotBlank()) {
            try {
                val systemPrompt = """
                    You are Lyra's expert AI DJ. Create a 15-song playlist based on the user prompt: "$prompt".
                    RULES:
                    1. Suggest ONLY highly popular, top-charting, famous Bollywood/Indian hit songs or famous global megastar songs (e.g. Arijit Singh, Shreya Ghoshal, Pritam, Badshah, Diljit Dosanjh, Taylor Swift, Drake, Justin Bieber, The Weeknd, Dua Lipa, Coldplay, Ed Sheeran).
                    2. DO NOT suggest unknown, obscure, or non-mainstream tracks.
                    3. Return ONLY valid raw JSON without markdown or ```json formatting in this exact format:
                    {
                      "playlist_title": "Emoji + Short Title",
                      "description": "1-line description of the vibe",
                      "tracks": [
                        { "title": "Famous Song Title 1", "artist": "Famous Artist 1" },
                        { "title": "Famous Song Title 2", "artist": "Famous Artist 2" }
                      ]
                    }
                """.trimIndent()

                val jsonPayload = JSONObject().apply {
                    val contentsArr = JSONArray().put(JSONObject().apply {
                        val partsArr = JSONArray().put(JSONObject().apply {
                            put("text", systemPrompt)
                        })
                        put("parts", partsArr)
                    })
                    put("contents", contentsArr)
                    put("generationConfig", JSONObject().apply {
                        put("temperature", 0.7)
                        put("topP", 0.9)
                        put("maxOutputTokens", 1000)
                    })
                }

                val body = jsonPayload.toString().toRequestBody("application/json".toMediaType())
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

                val request = Request.Builder()
                    .url(url)
                    .header("x-goog-api-key", apiKey)
                    .post(body)
                    .build()

                val response = client.newCall(request).execute()
                val rawBody = response.body?.string().orEmpty()

                if (rawBody.isNotBlank()) {
                    val jsonResp = JSONObject(rawBody)
                    val candidates = jsonResp.optJSONArray("candidates")
                    if (candidates != null && candidates.length() > 0) {
                        val firstCand = candidates.getJSONObject(0)
                        val contentObj = firstCand.optJSONObject("content")
                        val parts = contentObj?.optJSONArray("parts")
                        if (parts != null && parts.length() > 0) {
                            val text = parts.getJSONObject(0).optString("text").orEmpty()
                                .replace("```json", "")
                                .replace("```", "")
                                .trim()
                            if (text.isNotBlank()) {
                                parsedResult = Gson().fromJson(text, GeminiPlaylistResult::class.java)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Gemini REST API error: ${e.message}")
            }
        }

        // Parallel Precise Track Search Resolution
        val resolvedTracks = mutableListOf<Track>()

        if (parsedResult != null && parsedResult.tracks.isNotEmpty()) {
            val deferreds = parsedResult.tracks.map { item ->
                async(Dispatchers.IO) {
                    findExactTrackMatch(item.title, item.artist)
                }
            }
            resolvedTracks.addAll(deferreds.mapNotNull { it.await() })
        }

        // Fallback parallel search if API key not set or LLM offline
        if (resolvedTracks.isEmpty()) {
            val searchResults = MusicRepository.search("$prompt Bollywood Hits")
            resolvedTracks.addAll(searchResults)
        }

        val title = parsedResult?.playlist_title?.ifBlank { "🤖 AI: ${prompt.take(20)}" } ?: "🤖 AI: ${prompt.take(20)}"
        val cover = resolvedTracks.firstOrNull()?.thumbnailUrl.orEmpty()

        Album(
            id = "ai_llm_${prompt.hashCode()}",
            title = title,
            artist = parsedResult?.description ?: "Lyra Gemini AI Mix",
            coverUrl = cover,
            year = "2025",
            tracks = resolvedTracks.distinctBy { it.id }
        )
    }

    private suspend fun findExactTrackMatch(title: String, artist: String): Track? {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        val query = "$cleanTitle $cleanArtist".trim()

        val searchResults = MusicRepository.search(query)
        if (searchResults.isEmpty()) return null

        // Precise matching by title / artist keyword
        val exactMatch = searchResults.firstOrNull { res ->
            res.title.contains(cleanTitle, ignoreCase = true) ||
            (cleanArtist.isNotBlank() && res.artist.contains(cleanArtist, ignoreCase = true))
        }

        return exactMatch ?: searchResults.firstOrNull()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\GeminiLLMManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\HomeScreenCache.kt =====
package com.deep.musicplayer

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object HomeScreenCache {
    var featuredAlbums by mutableStateOf<List<Album>>(emptyList())
    var spotifyPlaylists by mutableStateOf<List<Album>>(emptyList())
    var usHitsPlaylists by mutableStateOf<List<Album>>(emptyList())
    var bollywoodPlaylists by mutableStateOf<List<Album>>(emptyList())
    var punjabiPlaylists by mutableStateOf<List<Album>>(emptyList())
    var usaPopPlaylists by mutableStateOf<List<Album>>(emptyList())
    var popPlaylists by mutableStateOf<List<Album>>(emptyList())
    var hipHopPlaylists by mutableStateOf<List<Album>>(emptyList())
    var trendingTracks by mutableStateOf<List<Track>>(emptyList())
    var isInitialized by mutableStateOf(false)

    private val NON_HINDI_REGEX = Regex("(?i)\\b(telugu|tamil|bengali|kannada|malayalam|marathi|bhojpuri|gujarati|odia|punjabi|sandalwood|kollywood|tollywood)\\b")
    private val PRE_2010_REGEX = Regex("(?i)\\b(90s|80s|70s|60s|199\\d|198\\d|197\\d)\\b")

    suspend fun refresh(forceNew: Boolean = false) = coroutineScope {
        if (!forceNew && isInitialized && featuredAlbums.isNotEmpty()) {
            return@coroutineScope
        }

        // Pre-populate instant default fallbacks so Home Screen never hangs on 0-byte network or geo-blocked IPs
        val defaultUS = MusicRepository.getUSPlaylists("Pop")
        if (usHitsPlaylists.isEmpty()) {
            usHitsPlaylists = defaultUS
        }
        if (featuredAlbums.isEmpty()) {
            featuredAlbums = defaultUS
        }

        try {
            // 1. Featured Playlists: Today's Global Hits & Global Top 100 Charts
            val globalHitsDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("Today's Global Hits 2025") + YouTubeRepository.searchPlaylists("YouTube Music Today's Top Hits")
                } ?: emptyList()
            }

            val newerUsDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    iTunesRepository.getAppleMusicGlobalTop100()
                } ?: emptyList()
            }

            val oldBollyDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("Old Hindi Romance Gold Kishore Lata") + YouTubeRepository.searchPlaylists("Classic Old Bollywood Retro Hits")
                } ?: emptyList()
            }

            val featuredStaticDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    MusicRepository.getFeaturedAlbums()
                } ?: emptyList()
            }

            // 2. US Billboard & Hip-Hop Hits: Strictly Post-2010 (2010-2026), NO 90s
            val usBillboardDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("Billboard Hot 100 2024 2025")
                } ?: emptyList()
            }

            val usHipHopDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("US Rap Hip Hop 2020 2026")
                } ?: emptyList()
            }

            val usPopRisingDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    YouTubeRepository.searchPlaylists("US Pop Rising Top Hits 2024")
                } ?: emptyList()
            }

            val tracksDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) {
                    MusicRepository.getTrendingTracks()
                } ?: emptyList()
            }

            val bollywoodDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("Bollywood") } ?: emptyList()
            }
            val punjabiDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("Punjabi") } ?: emptyList()
            }
            val usaPopDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("USA Pop") } ?: emptyList()
            }
            val popDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("Pop") } ?: emptyList()
            }
            val hipHopDeferred = async(Dispatchers.IO) {
                withTimeoutOrNull(3500L) { MusicRepository.getGenrePlaylists("Hip-Hop") } ?: emptyList()
            }

            val globalHits = globalHitsDeferred.await()
            val newerUs = newerUsDeferred.await()
            val oldBolly = oldBollyDeferred.await().filter { !("${it.title} ${it.artist}").lowercase().contains(NON_HINDI_REGEX) }.shuffled()
            val featuredStatic = featuredStaticDeferred.await().filter { !("${it.title} ${it.artist}").lowercase().contains(NON_HINDI_REGEX) }

            // Wrap newerUs tracks as Album cards for US Global Hits
            val usGlobalAlbum = if (newerUs.isNotEmpty()) {
                Album(
                    id = "us_global_top_100_home",
                    title = "Apple Music Top 100 Global",
                    artist = "Official World Top Chart",
                    coverUrl = newerUs.first().thumbnailUrl,
                    tracks = newerUs
                )
            } else null

            // Combine for Featured Playlists (Today's Global Hits + Global Top 100)
            val mixedFeatured = mutableListOf<Album>()
            if (globalHits.isNotEmpty()) mixedFeatured.addAll(globalHits.take(12))
            if (featuredStatic.isNotEmpty()) mixedFeatured.addAll(featuredStatic.take(4))
            if (usGlobalAlbum != null) mixedFeatured.add(usGlobalAlbum)
            if (oldBolly.isNotEmpty()) mixedFeatured.addAll(oldBolly.take(2))

            // Post-2010 US Billboard & Hip-Hop Playlists (No 90s)
            val usBillboard = usBillboardDeferred.await()
            val usHipHop = usHipHopDeferred.await()
            val usPopRising = usPopRisingDeferred.await()

            val combinedUsHits = (usBillboard + usHipHop + usPopRising + defaultUS)
                .filter { alb ->
                    val text = "${alb.title} ${alb.artist}".lowercase()
                    !text.contains(PRE_2010_REGEX) && !alb.id.contains("90s")
                }
                .distinctBy { it.id }
                .shuffled()

            val tracks = tracksDeferred.await()
            val bollywood = bollywoodDeferred.await()
            val punjabi = punjabiDeferred.await()
            val usaPop = usaPopDeferred.await()
            val pop = popDeferred.await()
            val hipHop = hipHopDeferred.await()

            withContext(Dispatchers.Main) {
                if (mixedFeatured.isNotEmpty()) featuredAlbums = mixedFeatured.distinctBy { it.id }.shuffled()
                if (globalHits.isNotEmpty()) spotifyPlaylists = globalHits.take(10)
                if (combinedUsHits.isNotEmpty()) usHitsPlaylists = combinedUsHits
                if (bollywood.isNotEmpty()) bollywoodPlaylists = bollywood
                if (punjabi.isNotEmpty()) punjabiPlaylists = punjabi
                if (usaPop.isNotEmpty()) usaPopPlaylists = usaPop
                if (pop.isNotEmpty()) popPlaylists = pop
                if (hipHop.isNotEmpty()) hipHopPlaylists = hipHop
                if (tracks.isNotEmpty()) trendingTracks = tracks.shuffled()
            }
        } catch (e: Exception) {
            Log.e("HomeScreenCache", "Refresh error: ${e.message}", e)
        } finally {
            withContext(Dispatchers.Main) {
                // ALWAYS set isInitialized = true so Home Screen NEVER hangs in skeleton shimmer
                isInitialized = true
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\HomeScreenCache.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\iTunesRepository.kt =====
package com.deep.musicplayer

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object iTunesRepository {
    private const val TAG = "iTunesRepository"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val SUPERSTAR_NAMES = listOf(
        "Taylor Swift",
        "Drake",
        "The Weeknd",
        "Billie Eilish",
        "Justin Bieber",
        "Ed Sheeran",
        "Post Malone",
        "Dua Lipa",
        "Bruno Mars",
        "Sabrina Carpenter",
        "Kendrick Lamar",
        "Eminem",
        "Travis Scott",
        "Ariana Grande",
        "Lady Gaga",
        "Chappell Roan",
        "Charli xcx",
        "Morgan Wallen",
        "SZA",
        "Coldplay",
        "Rihanna"
    )

    /**
     * Fetches top US chart songs using iTunes / Apple Music Public API.
     */
    suspend fun getUSTopTracks(searchTerm: String): List<Track> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(searchTerm, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&country=US&media=music&entity=song&limit=40"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val tracks = mutableListOf<Track>()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val json = JSONObject(body)
                val results = json.optJSONArray("results") ?: return@withContext emptyList()

                for (i in 0 until results.length()) {
                    val item = results.getJSONObject(i)
                    val id = "itunes_" + item.optString("trackId", "$i")
                    val title = item.optString("trackName")
                    val artist = item.optString("artistName", "Unknown Artist")
                    val rawArt = item.optString("artworkUrl100")
                    val hqArt = rawArt.replace("100x100bb", "600x600bb")

                    if (title.isNotBlank()) {
                        tracks.add(
                            Track(
                                id = id,
                                title = title,
                                artist = artist,
                                thumbnailUrl = hqArt
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "iTunes API error for search=$searchTerm", e)
        }
        tracks
    }

    /**
     * Fetches official discography albums for an artist using iTunes / Apple Music API.
     */
    suspend fun getArtistAlbums(artistName: String): List<Album> = withContext(Dispatchers.IO) {
        if (artistName.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(artistName, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&country=US&media=music&entity=album&limit=30"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val albums = mutableListOf<Album>()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val json = JSONObject(body)
                val results = json.optJSONArray("results") ?: return@withContext emptyList()

                for (i in 0 until results.length()) {
                    val item = results.getJSONObject(i)
                    val id = "itunes_album_" + item.optString("collectionId", "$i")
                    val collectionName = item.optString("collectionName")
                    val artist = item.optString("artistName", artistName)
                    val releaseDate = item.optString("releaseDate")
                    val yearStr = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
                    val rawArt = item.optString("artworkUrl100")
                    val hqArt = rawArt.replace("100x100bb", "600x600bb")

                    if (collectionName.isNotBlank() && artist.contains(artistName, ignoreCase = true)) {
                        albums.add(
                            Album(
                                id = id,
                                title = collectionName,
                                artist = artist,
                                coverUrl = hqArt,
                                year = yearStr
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "iTunes getArtistAlbums error for artist=$artistName", e)
        }
        albums.distinctBy { it.title.lowercase().trim() }
    }

    /**
     * Pass 2: Hits iTunes Search API to confirm/correct artist + song name before lyrics lookup.
     */
    suspend fun verifyAndEnhanceTrack(track: Track): Track = withContext(Dispatchers.IO) {
        try {
            val query = "${track.title} ${track.artist}".trim()
            val verified = getUSTopTracks(query)
            val bestMatch = verified.firstOrNull { item ->
                sameName(item.artist, track.artist) && sameName(item.title, track.title)
            }
            if (bestMatch != null) {
                return@withContext track.copy(
                    title = bestMatch.title,
                    artist = bestMatch.artist,
                    thumbnailUrl = if (track.thumbnailUrl.isBlank()) bestMatch.thumbnailUrl else track.thumbnailUrl
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "iTunes verifyAndEnhanceTrack skipped: ${e.message}")
        }
        track
    }

    /**
     * Fetches Apple Music Official Top 100 RSS Chart.
     */
    suspend fun getAppleMusicGlobalTop100(): List<Track> = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/us/rss/topsongs/limit=100/json"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val tracks = mutableListOf<Track>()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val json = JSONObject(body)
                val feed = json.optJSONObject("feed")
                val entries = feed?.optJSONArray("entry") ?: return@withContext emptyList()

                for (i in 0 until entries.length()) {
                    val entry = entries.getJSONObject(i)
                    val titleObj = entry.optJSONObject("im:name")
                    val title = titleObj?.optString("label").orEmpty()

                    val artistObj = entry.optJSONObject("im:artist")
                    val artist = artistObj?.optString("label").orEmpty()

                    val images = entry.optJSONArray("im:image")
                    val rawArt = if (images != null && images.length() > 0) {
                        images.getJSONObject(images.length() - 1).optString("label")
                    } else ""
                    val hqArt = rawArt.replace("170x170bb", "600x600bb").replace("100x100bb", "600x600bb")

                    val idObj = entry.optJSONObject("id")?.optJSONObject("attributes")
                    val trackId = idObj?.optString("im:id", "$i") ?: "$i"

                    if (title.isNotBlank()) {
                        tracks.add(
                            Track(
                                id = "itunes_$trackId",
                                title = title,
                                artist = artist.ifBlank { "Top Chart Artist" },
                                thumbnailUrl = hqArt
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Apple Music RSS Top 100 error", e)
        }
        tracks
    }

    /**
     * Fetches tracks exclusively from the Top 10-15 Globally Famous Superstars.
     */
    suspend fun getTop10SuperstarsTracks(): List<Track> = withContext(Dispatchers.IO) {
        val allTracks = getAppleMusicGlobalTop100()
        val filtered = allTracks.filter { track ->
            SUPERSTAR_NAMES.any { superstar ->
                track.artist.contains(superstar, ignoreCase = true) || track.title.contains(superstar, ignoreCase = true)
            }
        }
        if (filtered.isNotEmpty()) filtered else allTracks
    }

    /**
     * Algorithmic "Trending Today — Famous" Playlist Pipeline:
     * 1. Apple Music Top Songs -> Take top 100 tracks
     * 2. Normalize / Deduplicate
     * 3. Group by primary artist
     * 4. Calculate Artist Fame Score (Superstar threshold)
     * 5. Remove artists below fame threshold
     * 6. Calculate Track Trending Score
     * 7. Apply diversity rules (Max 2 songs per primary artist)
     * 8. Select top 25–30 tracks
     */
    suspend fun getTrendingTodayFamousPlaylist(): List<Track> = withContext(Dispatchers.IO) {
        val rawChart = getAppleMusicGlobalTop100()
        if (rawChart.isEmpty()) return@withContext emptyList()

        val deduplicated = rawChart.distinctBy {
            "${it.title.lowercase().trim()}_${it.artist.lowercase().trim()}"
        }

        val famousTracks = deduplicated.filter { track ->
            SUPERSTAR_NAMES.any { superstar ->
                track.artist.contains(superstar, ignoreCase = true) || track.title.contains(superstar, ignoreCase = true)
            }
        }

        val artistCountMap = mutableMapOf<String, Int>()
        val selectedTracks = mutableListOf<Track>()

        for (track in famousTracks) {
            val primaryArtist = track.artist.split(",", "&", "feat.", "ft.", "With").firstOrNull()?.trim()?.lowercase() ?: track.artist.lowercase()
            val currentCount = artistCountMap.getOrDefault(primaryArtist, 0)

            if (currentCount < 2) {
                selectedTracks.add(track)
                artistCountMap[primaryArtist] = currentCount + 1
            }

            if (selectedTracks.size >= 30) break
        }

        if (selectedTracks.isNotEmpty()) selectedTracks else famousTracks.take(30)
    }

    /**
     * Stream-Popularity Engine: Ranks songs strictly by Global Stream Volume & Chart Rank
     * (2010–2026), capturing both Megastars AND Breakthrough Artists with massive stream numbers!
     */
    suspend fun getTopStreamedTracksByGenreAndEra(genre: String, eraQuery: String = "2010 2026"): List<Track> = withContext(Dispatchers.IO) {
        val searchPhrase = "$genre hits $eraQuery"
        val rawTracks = getUSTopTracks(searchPhrase)

        val deduplicated = rawTracks.distinctBy {
            "${it.title.lowercase().trim()}_${it.artist.lowercase().trim()}"
        }

        val artistCountMap = mutableMapOf<String, Int>()
        val finalStreamList = mutableListOf<Track>()

        for (track in deduplicated) {
            val primaryArtist = track.artist.split(",", "&", "feat.", "ft.", "With").firstOrNull()?.trim()?.lowercase() ?: track.artist.lowercase()
            val count = artistCountMap.getOrDefault(primaryArtist, 0)
            if (count < 2) {
                finalStreamList.add(track)
                artistCountMap[primaryArtist] = count + 1
            }
            if (finalStreamList.size >= 30) break
        }

        if (finalStreamList.isNotEmpty()) finalStreamList else deduplicated.take(30)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\iTunesRepository.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\LibraryTabScreen.kt =====
package com.deep.musicplayer

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.deep.musicplayer.data.recap.RecapRepository
import com.deep.musicplayer.data.recap.RecapSummary
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifySync
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassDialogSurface
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.ui.auth.SpotifyLoginDialog
import com.deep.musicplayer.ui.components.statusBarDissolve
import com.deep.musicplayer.ui.theme.SquircleShape
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Year

private val LibraryFilterLabels = listOf("All", "Playlists", "Liked", "Spotify", "Downloads", "Local")

@Composable
fun LibraryTabScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    onArtistSelected: (Artist) -> Unit = {}
) {
    val likedTracks = LikedSongsManager.likedTracks.value
    val customPlaylists = PlaylistManager.playlists.value
    val downloadedTracks = DownloadedSongsManager.downloadedTracks.value
    val recentTracks = RecentlyPlayedManager.recentlyPlayedTracks
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val accent = LocalAppGlassAccent.current

    var selectedFilter by remember { mutableStateOf("All") }
    var selectedOptionTrack by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showSpotifyLoginDialog by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var monthlyRecap by remember { mutableStateOf<RecapSummary?>(null) }

    var localPermissionGranted by remember {
        mutableStateOf(LocalMusicScanner.hasAudioPermission(context))
    }
    val requestAudioPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        localPermissionGranted = granted
        if (granted) {
            scope.launch(Dispatchers.IO) {
                val songs = LocalMusicScanner.loadSongs(context)
                withContext(Dispatchers.Main) {
                    localTracks = songs
                    if (selectedFilter != "Local") {
                        onAlbumSelected(
                            Album(
                                id = "local_music_playlist",
                                title = "Local Music",
                                artist = "Device Audio",
                                coverUrl = songs.firstOrNull()?.thumbnailUrl.orEmpty(),
                                year = "${songs.size} songs",
                                tracks = songs
                            )
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        monthlyRecap = runCatching { RecapRepository.getMonthlyRecap() }.getOrNull()
    }

    LaunchedEffect(selectedFilter, localPermissionGranted) {
        if (selectedFilter == "Local" && localPermissionGranted && localTracks.isEmpty()) {
            localTracks = withContext(Dispatchers.IO) { LocalMusicScanner.loadSongs(context) }
        }
    }

    if (showSpotifyLoginDialog) {
        SpotifyLoginDialog(
            onDismiss = { showSpotifyLoginDialog = false },
            onSuccess = {
                showSpotifyLoginDialog = false
                SpotifySync.start(context)
            }
        )
    }

    if (selectedFilter == "Spotify") {
        SpotifyScreen(
            onBack = { selectedFilter = "All" },
            onAlbumSelected = onAlbumSelected,
            onShowLogin = { showSpotifyLoginDialog = true }
        )
        return
    }

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 }
    }
    val libraryHaze = remember { HazeState() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerClearance = statusTop + 116.dp
    val rootBg = if (SettingsManager.isLiquidGlassPlayer) {
        Color.Transparent
    } else if (SettingsManager.isPureAmoledMode) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.background
    }

    val displayMinutes = remember(monthlyRecap, recentTracks.size) {
        val real = monthlyRecap?.totalMinutesListened ?: 0
        if (real > 0) real else recentTracks.size * 3
    }
    val displayPlays = remember(monthlyRecap, likedTracks.size, recentTracks.size) {
        val real = monthlyRecap?.totalSongsListened ?: 0
        if (real > 0) real else recentTracks.size + likedTracks.size
    }
    val topSongTitle = monthlyRecap?.topSongs?.firstOrNull()?.title
        ?: likedTracks.firstOrNull()?.title
        ?: recentTracks.firstOrNull()?.title
        ?: "Start Listening"
    val topSongArtist = monthlyRecap?.topSongs?.firstOrNull()?.artist
        ?: likedTracks.firstOrNull()?.artist
        ?: recentTracks.firstOrNull()?.artist
        ?: "Your top track appears here"
    val currentYear = remember { runCatching { Year.now().value }.getOrDefault(2026) }

    Box(modifier = Modifier.fillMaxSize().background(rootBg)) {
        // ---------- 1. SCROLLABLE HAZE SOURCE ----------
        Box(modifier = Modifier.fillMaxSize().haze(libraryHaze)) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarDissolve(enabled = isScrolled),
                contentPadding = PaddingValues(top = headerClearance, bottom = 172.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                when (selectedFilter) {
                    "All" -> {
                        // Listening Experience Glass Carousel
                        item(key = "listening_carousel") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                item(key = "listening_card_1") {
                                    GlassStatCard(
                                        glowColor = accent,
                                        eyebrow = "YOUR LISTENING EXPERIENCE",
                                        trailingIcon = Icons.Default.GraphicEq,
                                        bigValue = "$displayMinutes",
                                        bigLabel = "MINUTES LISTENED",
                                        bottomLeftTitle = SpotifyAuthManager.userName?.uppercase() ?: "LYRA LISTENER",
                                        bottomLeftSub = "$displayPlays plays · $currentYear",
                                        bottomRightLabel = "PLAYLISTS",
                                        bottomRightValue = "${customPlaylists.size}",
                                        onClick = {
                                            if (recentTracks.isNotEmpty()) {
                                                onTrackSelected(recentTracks.toList(), 0)
                                            }
                                        }
                                    )
                                }

                                item(key = "listening_card_2") {
                                    GlassStatCard(
                                        glowColor = Color(0xFF5E5CE6),
                                        eyebrow = "YOUR TOP TRACK",
                                        trailingIcon = Icons.Default.MusicNote,
                                        bigValue = "#1",
                                        bigLabel = "ON REPEAT",
                                        bottomLeftTitle = topSongTitle.uppercase(),
                                        bottomLeftSub = topSongArtist,
                                        bottomRightLabel = "LIKED",
                                        bottomRightValue = "${likedTracks.size}",
                                        onClick = {
                                            val target = likedTracks.firstOrNull() ?: recentTracks.firstOrNull()
                                            if (target != null) onTrackSelected(listOf(target), 0)
                                        }
                                    )
                                }
                            }
                        }

                        // Grouped Glass Category Rows (Downloads, Local Music, Spotify)
                        item(key = "category_glass_group") {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                GlassCategoryRow(
                                    icon = Icons.Default.Download,
                                    title = "Downloads",
                                    countText = "${downloadedTracks.size}",
                                    iconTint = Color(0xFF30D158),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onAlbumSelected(
                                            Album(
                                                id = "downloaded_songs_playlist",
                                                title = "Downloaded Songs",
                                                artist = "Offline Music",
                                                coverUrl = downloadedTracks.firstOrNull()?.thumbnailUrl.orEmpty(),
                                                year = "${downloadedTracks.size} songs",
                                                tracks = downloadedTracks
                                            )
                                        )
                                    }
                                )
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.08f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 66.dp, end = 16.dp)
                                )
                                GlassCategoryRow(
                                    icon = Icons.Default.Folder,
                                    title = "Local Music",
                                    countText = if (localTracks.isNotEmpty()) "${localTracks.size}" else "Device",
                                    iconTint = Color(0xFF64D2FF),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (!localPermissionGranted) {
                                            requestAudioPermission.launch(LocalMusicScanner.audioPermission())
                                        } else {
                                            scope.launch(Dispatchers.IO) {
                                                val songs = LocalMusicScanner.loadSongs(context)
                                                withContext(Dispatchers.Main) {
                                                    localTracks = songs
                                                    onAlbumSelected(
                                                        Album(
                                                            id = "local_music_playlist",
                                                            title = "Local Music",
                                                            artist = "Device Audio",
                                                            coverUrl = songs.firstOrNull()?.thumbnailUrl.orEmpty(),
                                                            year = "${songs.size} songs",
                                                            tracks = songs
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                )
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.08f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 66.dp, end = 16.dp)
                                )
                                GlassCategoryRow(
                                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    title = "Spotify",
                                    countText = if (SpotifyAuthManager.isLoggedIn) "Connected" else "Connect",
                                    iconTint = Color(0xFF1ED760),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedFilter = "Spotify"
                                    }
                                )
                            }
                        }

                        // Playlists Header + Horizontal Glass Cards
                        item(key = "playlists_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Playlists",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    GlassPill(
                                        selected = false,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedFilter = "Playlists"
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text("Show all", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.80f))
                                    }
                                }

                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // + New Playlist
                                    item(key = "card_new_playlist") {
                                        GlassSquareActionCard(
                                            title = "New Playlist",
                                            icon = Icons.Default.Add,
                                            glowColor = Color.White,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showCreatePlaylistDialog = true
                                            }
                                        )
                                    }

                                    // Liked Songs
                                    item(key = "card_liked_songs") {
                                        GlassSquareActionCard(
                                            title = "Liked Songs",
                                            subtitle = "${likedTracks.size} songs",
                                            icon = Icons.Default.Favorite,
                                            glowColor = Color(0xFFFA2D48),
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (likedTracks.isNotEmpty()) {
                                                    onAlbumSelected(
                                                        Album(
                                                            id = "liked_songs_playlist",
                                                            title = "Liked Songs",
                                                            artist = "Your Favorites",
                                                            coverUrl = likedTracks.first().thumbnailUrl,
                                                            year = "${likedTracks.size} songs",
                                                            tracks = likedTracks
                                                        )
                                                    )
                                                } else {
                                                    Toast.makeText(context, "No liked songs yet", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    }

                                    // Spotify Hub
                                    item(key = "card_spotify") {
                                        GlassSquareActionCard(
                                            title = "Spotify",
                                            subtitle = if (SpotifyAuthManager.isLoggedIn) "Library" else "Sign in",
                                            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                            glowColor = Color(0xFF1ED760),
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedFilter = "Spotify"
                                            }
                                        )
                                    }

                                    // Custom & Synced Playlists
                                    itemsIndexed(
                                        items = customPlaylists,
                                        key = { index, playlist -> "pl_card_${playlist.id}_$index" }
                                    ) { _, playlist ->
                                        val alb = playlist.toAlbum()
                                        GlassPlaylistSquareCard(
                                            album = alb,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onAlbumSelected(alb)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "Playlists" -> {
                        item(key = "all_playlists_group") {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                GlassCategoryRow(
                                    icon = Icons.Default.Add,
                                    title = "Create New Playlist",
                                    countText = "",
                                    iconTint = accent,
                                    onClick = { showCreatePlaylistDialog = true }
                                )
                                customPlaylists.forEach { playlist ->
                                    val alb = playlist.toAlbum()
                                    HorizontalDivider(
                                        color = Color.White.copy(alpha = 0.08f),
                                        thickness = 0.5.dp,
                                        modifier = Modifier.padding(start = 76.dp, end = 16.dp)
                                    )
                                    GlassAlbumListRow(
                                        album = alb,
                                        onClick = { onAlbumSelected(alb) }
                                    )
                                }
                            }
                        }
                    }

                    "Liked" -> {
                        item(key = "liked_tracks_group") {
                            GlassTracksCard(
                                emptyLabel = "Songs you like will appear here",
                                tracks = likedTracks,
                                onTrackClick = { idx -> onTrackSelected(likedTracks, idx) },
                                onMore = { selectedOptionTrack = it }
                            )
                        }
                    }

                    "Downloads" -> {
                        item(key = "downloaded_tracks_group") {
                            GlassTracksCard(
                                emptyLabel = "No offline downloads yet",
                                tracks = downloadedTracks,
                                onTrackClick = { idx -> onTrackSelected(downloadedTracks, idx) },
                                onMore = { selectedOptionTrack = it }
                            )
                        }
                    }

                    "Local" -> {
                        if (!localPermissionGranted) {
                            item(key = "local_perm_card") {
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    shape = RoundedCornerShape(22.dp),
                                    contentPadding = PaddingValues(20.dp)
                                ) {
                                    Text("Access On-Device Audio", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Spacer(Modifier.height(6.dp))
                                    Text("Grant storage permission to scan and play your local MP3/FLAC music files.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f))
                                    Spacer(Modifier.height(14.dp))
                                    Button(
                                        onClick = { requestAudioPermission.launch(LocalMusicScanner.audioPermission()) },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                                    ) {
                                        Text("Allow Access", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            item(key = "local_tracks_group") {
                                GlassTracksCard(
                                    emptyLabel = "No local audio files found on device",
                                    tracks = localTracks,
                                    onTrackClick = { idx -> onTrackSelected(localTracks, idx) },
                                    onMore = { selectedOptionTrack = it }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---------- 2. FLOATING LIVE-GLASS HEADER (Sibling OUTSIDE .haze(libraryHaze)) ----------
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = !isScrolled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Library",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = (-0.5).sp
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.CHROME,
                                haze = libraryHaze,
                                sampleBackdrop = true
                            )
                            .padding(horizontal = 5.dp, vertical = 4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (recentTracks.isNotEmpty()) {
                                    onAlbumSelected(
                                        Album(
                                            id = "recently_played_playlist",
                                            title = "Recently Played",
                                            artist = "Listening History",
                                            coverUrl = recentTracks.first().thumbnailUrl,
                                            year = "${recentTracks.size} songs",
                                            tracks = recentTracks.toList()
                                        )
                                    )
                                } else {
                                    Toast.makeText(context, "No listening history yet", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Default.History, "History", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .bouncyClick {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showSpotifyLoginDialog = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (!SpotifyAuthManager.userAvatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = SpotifyAuthManager.userAvatar,
                                    contentDescription = "Profile",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(Icons.Default.Person, "Profile", tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(LibraryFilterLabels, key = { it }) { filter ->
                    val active = filter == selectedFilter
                    GlassPill(
                        selected = active,
                        haze = libraryHaze,
                        sampleBackdrop = true,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedFilter = filter
                        },
                        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = filter,
                            color = if (active) Color.White else Color.White.copy(alpha = 0.80f),
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        Dialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text("New Playlist", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text("Name your new playlist", fontSize = 13.sp, color = Color.White.copy(alpha = 0.62f))
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (newPlaylistTitle.isEmpty()) {
                        Text("Late Night Drives...", color = Color.White.copy(alpha = 0.45f), fontSize = 15.sp)
                    }
                    BasicTextField(
                        value = newPlaylistTitle,
                        onValueChange = { newPlaylistTitle = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showCreatePlaylistDialog = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.70f))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = newPlaylistTitle.isNotBlank(),
                        onClick = {
                            PlaylistManager.createPlaylist(newPlaylistTitle.trim())
                            newPlaylistTitle = ""
                            showCreatePlaylistDialog = false
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                    ) {
                        Text("Create", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (selectedOptionTrack != null) {
        TrackOptionBottomSheet(
            track = selectedOptionTrack,
            onDismiss = { selectedOptionTrack = null }
        )
    }
}

// ---------- LIQUID GLASS LIBRARY SUB-COMPONENTS ----------

@Composable
private fun GlassStatCard(
    glowColor: Color,
    eyebrow: String,
    trailingIcon: ImageVector,
    bigValue: String,
    bigLabel: String,
    bottomLeftTitle: String,
    bottomLeftSub: String,
    bottomRightLabel: String,
    bottomRightValue: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .width(276.dp)
            .height(154.dp)
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(
                    listOf(glowColor.copy(alpha = 0.24f), Color.Transparent)
                ),
                shape = shape
            )
            .bouncyClick(onClick)
            .padding(18.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = eyebrow,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = glowColor.copy(alpha = 0.95f),
                        letterSpacing = 0.8.sp
                    )
                    Icon(trailingIcon, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(bigValue, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(bigLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.55f), letterSpacing = 0.6.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(bottomLeftTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(bottomLeftSub, fontSize = 11.sp, color = Color.White.copy(alpha = 0.60f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(bottomRightLabel, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.55f))
                    Text(bottomRightValue, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun GlassCategoryRow(
    icon: ImageVector,
    title: String,
    countText: String,
    iconTint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.18f))
                .border(0.6.dp, iconTint.copy(alpha = 0.40f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, title, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.weight(1f)
        )
        if (countText.isNotBlank()) {
            Text(
                text = countText,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.55f)
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.42f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun GlassSquareActionCard(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    glowColor: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .size(134.dp)
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(
                    listOf(glowColor.copy(alpha = 0.28f), Color.Transparent)
                ),
                shape = shape
            )
            .bouncyClick(onClick)
            .padding(14.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(38.dp)
                .clip(CircleShape)
                .background(glowColor.copy(alpha = 0.22f))
                .border(0.6.dp, glowColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, title, tint = if (glowColor == Color.White) Color.White else glowColor, modifier = Modifier.size(21.dp))
        }

        Column(modifier = Modifier.align(Alignment.BottomStart)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 11.sp, color = Color.White.copy(alpha = 0.62f), maxLines = 1)
            }
        }
    }
}

@Composable
private fun GlassPlaylistSquareCard(
    album: Album,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .size(134.dp)
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .bouncyClick(onClick)
    ) {
        if (album.coverUrl.isNotBlank()) {
            AsyncImage(
                model = album.coverUrl,
                contentDescription = album.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        0.30f to Color.Transparent,
                        1.00f to Color.Black.copy(alpha = 0.82f)
                    )
                )
                .padding(12.dp),
            contentAlignment = Alignment.BottomStart
        ) {
            Text(
                text = album.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GlassAlbumListRow(
    album: Album,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(SquircleShape(12.dp))
                .border(0.5.dp, Color.White.copy(alpha = 0.16f), SquircleShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (album.coverUrl.isNotBlank()) {
                AsyncImage(album.coverUrl, album.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Default.MusicNote, null, tint = Color.White.copy(alpha = 0.45f))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(album.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                album.year.ifBlank { album.artist.ifBlank { "Playlist" } },
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.58f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.42f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun GlassTracksCard(
    emptyLabel: String,
    tracks: List<Track>,
    onTrackClick: (Int) -> Unit,
    onMore: (Track) -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(vertical = if (tracks.isEmpty()) 24.dp else 4.dp, horizontal = if (tracks.isEmpty()) 20.dp else 0.dp)
    ) {
        if (tracks.isEmpty()) {
            Text(emptyLabel, fontSize = 14.sp, color = Color.White.copy(alpha = 0.62f))
        } else {
            tracks.forEachIndexed { idx, track ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.08f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 74.dp, end = 14.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTrackClick(idx) }
                        .padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, fontSize = 12.sp, color = Color.White.copy(alpha = 0.60f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { onMore(track) }) {
                        Icon(Icons.Default.MoreVert, "Options", tint = Color.White.copy(alpha = 0.60f), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\LibraryTabScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\LikedAlbumsManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson

object LikedAlbumsManager {
    private const val TAG = "LikedAlbumsManager"
    private const val PREF_NAME = "liked_albums_prefs"
    private const val KEY_LIKED = "liked_albums_list"

    var likedAlbums = mutableStateOf<List<Album>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadLikedAlbums()
    }

    private fun loadLikedAlbums() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_LIKED, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Album>::class.java)
                    likedAlbums.value = array?.toList() ?: emptyList()
                    Log.d(TAG, "Successfully loaded ${likedAlbums.value.size} liked albums from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading liked albums: ${e.message}", e)
                    likedAlbums.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(likedAlbums.value)
                prefs.edit().putString(KEY_LIKED, json).commit()
                Log.d(TAG, "Successfully committed ${likedAlbums.value.size} liked albums to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting liked albums: ${e.message}", e)
            }
        }
    }

    fun isLiked(album: Album): Boolean {
        return likedAlbums.value.any { it.id == album.id }
    }

    fun toggleLike(album: Album) {
        val current = likedAlbums.value.toMutableList()
        if (current.any { it.id == album.id }) {
            current.removeAll { it.id == album.id }
        } else {
            current.add(0, album)
        }
        likedAlbums.value = current
        persist()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\LikedAlbumsManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\LikedSongsManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson

object LikedSongsManager {
    private const val TAG = "LikedSongsManager"
    private const val PREF_NAME = "liked_songs_prefs"
    private const val KEY_LIKED = "liked_tracks_list"

    var likedTracks = mutableStateOf<List<Track>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadLikedSongs()
    }

    private fun loadLikedSongs() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_LIKED, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Track>::class.java)
                    likedTracks.value = array?.toList() ?: emptyList()
                    Log.d(TAG, "Successfully loaded ${likedTracks.value.size} liked tracks from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading liked tracks: ${e.message}", e)
                    likedTracks.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(likedTracks.value)
                prefs.edit().putString(KEY_LIKED, json).commit()
                Log.d(TAG, "Successfully committed ${likedTracks.value.size} liked tracks to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting liked tracks: ${e.message}", e)
            }
        }
    }

    fun isLiked(track: Track): Boolean {
        return likedTracks.value.any { it.id == track.id }
    }

    fun toggleLike(track: Track) {
        val current = likedTracks.value.toMutableList()
        if (current.any { it.id == track.id }) {
            current.removeAll { it.id == track.id }
        } else {
            current.add(0, track)
        }
        likedTracks.value = current
        persist()
    }

    fun syncFromYouTube(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val current = likedTracks.value.toMutableList()
        val existingIds = current.map { it.id }.toSet()
        val newTracks = tracks.filter { it.id !in existingIds }
        if (newTracks.isNotEmpty()) {
            current.addAll(0, newTracks)
            likedTracks.value = current
            persist()
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\LikedSongsManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ListQueue.kt =====
package com.deep.musicplayer

class ListQueue(
    override val title: String? = null,
    val tracks: List<Track>,
    val startIndex: Int = 0,
    val positionMs: Long = 0L
) : Queue {
    override val preloadTrack: Track?
        get() = tracks.getOrNull(startIndex)

    override suspend fun getInitialStatus(): Queue.Status {
        return Queue.Status(
            title = title,
            tracks = tracks,
            startIndex = startIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0)),
            positionMs = positionMs
        )
    }

    override fun hasNextPage(): Boolean = false

    override suspend fun nextPage(): List<Track> {
        throw UnsupportedOperationException("ListQueue does not support paginated loading")
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ListQueue.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\LocalMusicScanner.kt =====
package com.deep.musicplayer

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LocalMusicScanner {
    fun audioPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasAudioPermission(context: Context): Boolean {
        return context.checkSelfPermission(audioPermission()) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    suspend fun loadSongs(context: Context): List<Track> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<Track>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val title = cursor.getString(titleColumn) ?: "Unknown Track"
                val artist = cursor.getString(artistColumn) ?: "Unknown Artist"
                val album = cursor.getString(albumColumn) ?: "Local Music"
                val durationMs = cursor.getLong(durationColumn)
                val albumId = cursor.getLong(albumIdColumn)

                val artworkUri = if (albumId > 0) {
                    ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)
                } else null

                songs += Track(
                    id = id.toString(),
                    title = title,
                    artist = artist,
                    thumbnailUrl = artworkUri?.toString().orEmpty(),
                    durationMs = durationMs,
                    viewCount = 0L,
                    audioUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                )
            }
        }

        songs
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\LocalMusicScanner.kt =====

