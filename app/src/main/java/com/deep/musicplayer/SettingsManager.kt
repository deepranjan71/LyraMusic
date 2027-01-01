package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import com.deep.musicplayer.ui.components.BackgroundEffect
import com.deep.musicplayer.ui.player.PlayerStyle
import com.deep.musicplayer.ui.player.VideoScaleMode

enum class LyricDisplayMode {
    GLOW,    // Syllable/word-by-word glowing illumination
    CLASSIC  // Traditional line-by-line highlight
}

enum class LyricSourceProvider(val label: String) {
    AUTO("Auto (Best Match)"),
    LRCLIB("LRCLIB (Time-Synced)"),
    KUGOU("KuGou (Karaoke Word-Sync)"),
    YT_MUSIC("YouTube Music Native")
}

object SettingsManager {
    private const val PREFS_NAME = "lyra_settings_prefs"
    private const val KEY_AUDIO_QUALITY = "preferred_audio_quality"
    private const val KEY_PURE_AMOLED = "pure_amoled_mode"
    private const val KEY_ALBUM_ART_STYLE = "album_art_style"
    private const val KEY_PLAYER_STYLE = "player_style_v1_v10"
    private const val KEY_BACKGROUND_EFFECT = "background_effect_style"
    private const val KEY_STREAM_CLIENT = "stream_client_source"
    private const val KEY_CROSSFADE_ENABLED = "crossfade_enabled"
    private const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
    private const val KEY_AUTOMIX_ENABLED = "automix_enabled"
    private const val KEY_SKIP_SILENCE = "skip_silence"
    private const val KEY_EQUALIZER_ENABLED = "equalizer_enabled"
    private const val KEY_SLEEP_TIMER_MINUTES = "sleep_timer_minutes"
    private const val KEY_VIZUALIZER_ENABLED = "visualizer_enabled"
    private const val KEY_DYNAMIC_COLOR_SURFACES = "dynamic_color_surfaces"
    private const val KEY_IMMERSIVE_PLAYER_ARTWORK = "immersive_player_artwork"
    private const val KEY_PREFER_OFFICIAL_ARTWORK = "prefer_official_artwork"
    private const val KEY_LIQUID_GLASS_PLAYER = "liquid_glass_player"
    private const val KEY_HANDOFF_FRACTION = "hand off fraction"
    private const val KEY_FALLBACK_FADE_MS = "fallback_fade_ms"
    private const val KEY_AUTOMIX_PENDING_THRESHOLD_MS = "automix_pending_threshold_ms"
    private const val KEY_DEBUG_AUTOMIX_LOGS = "debug_automix_logs"
    private const val KEY_WIFI_ONLY = "wifi_only_streaming"
    private const val KEY_NETWORK_QUALITY_MONITOR = "network_quality_monitor"
    private const val KEY_PER_SOURCE_BANDWIDTH_KBPS = "per_source_bandwidth_kbps"
    private const val KEY_CONTENT_REGION = "content_country_code"
    private const val KEY_STATS_FOR_NERDS = "stats_for_nerds"
    private const val KEY_PREFER_YTMUSIC_STUDIO_AUDIO = "prefer_ytmusic_studio_audio"
    private const val KEY_MUSIC_VIDEO = "music_video_enabled"
    private const val KEY_VIDEO_MAX_HEIGHT = "music_video_max_height"
    private const val KEY_AUTO_VIDEO_MODE = "auto_video_mode_enabled"

    var musicVideoEnabled by mutableStateOf(true)
    var musicVideoMaxHeight by mutableIntStateOf(720)
    var isAutoVideoModeEnabled by mutableStateOf(true)

    fun updateMusicVideoEnabled(enabled: Boolean) {
        musicVideoEnabled = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_MUSIC_VIDEO, enabled).apply()
    }

    fun updateMusicVideoMaxHeight(height: Int) {
        musicVideoMaxHeight = height
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_VIDEO_MAX_HEIGHT, height).apply()
    }

    fun toggleAutoVideoMode(enabled: Boolean) {
        isAutoVideoModeEnabled = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_AUTO_VIDEO_MODE, enabled).apply()
    }

    private lateinit var prefs: SharedPreferences

    private var _contentRegionState = mutableStateOf("US")
    var contentRegion: String
        get() = _contentRegionState.value
        set(value) {
            _contentRegionState.value = value
            if (::prefs.isInitialized) prefs.edit().putString(KEY_CONTENT_REGION, value).apply()
        }

    val availableRegions = listOf(
        "US" to "Global / United States",
        "GB" to "United Kingdom",
        "CA" to "Canada",
        "AU" to "Australia",
        "IN" to "India",
        "JP" to "Japan",
        "KR" to "South Korea"
    )

    private var _lyricDisplayModeState = mutableStateOf(LyricDisplayMode.GLOW)
    var lyricDisplayMode: LyricDisplayMode
        get() = _lyricDisplayModeState.value
        set(value) {
            _lyricDisplayModeState.value = value
            if (::prefs.isInitialized) prefs.edit().putString("lyric_display_mode", value.name).apply()
        }

    private var _preferredLyricProviderState = mutableStateOf(LyricSourceProvider.AUTO)
    var preferredLyricProvider: LyricSourceProvider
        get() = _preferredLyricProviderState.value
        set(value) {
            _preferredLyricProviderState.value = value
            if (::prefs.isInitialized) prefs.edit().putString("lyric_source_provider", value.name).apply()
        }

    var preferredQuality by mutableStateOf("Fast Seeking (M4A AAC)")
    var isPureAmoledMode by mutableStateOf(false)
    var albumArtStyle by mutableStateOf("Static Rounded Square")
    var playerStyle by mutableStateOf(PlayerStyle.V8)
    var backgroundEffect by mutableStateOf(BackgroundEffect.Glow)
    var streamClient by mutableStateOf("IOS")
    var isCrossfadeEnabled by mutableStateOf(false)
    var crossfadeDurationSec by mutableIntStateOf(12)
    var isAutomixEnabled by mutableStateOf(false)
    var skipSilence by mutableStateOf(false)
    var isVizualizerEnabled by mutableStateOf(false)
    var isDynamicColorSurfaces by mutableStateOf(true)
    var isImmersivePlayerArtwork by mutableStateOf(false)
    var isVideoModeEnabled by mutableStateOf(false)
        private set
    var preferredVideoQualityHeight by mutableIntStateOf(0)
        private set
    var portraitVideoScaleMode by mutableStateOf(VideoScaleMode.FIT)
        private set
    var landscapeVideoScaleMode by mutableStateOf(VideoScaleMode.FIT)
        private set

    var crossfadeSeconds by mutableFloatStateOf(0f)
        private set
    var automixBestPartEnabled by mutableStateOf(false)
        private set
    var loudnessNormEnabled by mutableStateOf(false)
        private set
    var targetLoudnessBoostDb by mutableFloatStateOf(3.0f)
        private set
    var skipSilenceEnabled by mutableStateOf(false)
        private set
    var streamCacheLimitMb by mutableIntStateOf(1024)
        private set
    var isLiquidGlassPlayer by mutableStateOf(false)
    var sleepTimerMinutes by mutableIntStateOf(0)
    var handoffFraction by mutableFloatStateOf(0.88f)
    var fallbackFadeTimeoutMs by mutableIntStateOf(800)
    var automixPendingThresholdMs by mutableIntStateOf(30_000)
    var debugAutomixLogs by mutableStateOf(false)

    var isWifiOnlyStreaming by mutableStateOf(false)
    var networkQualityMonitor by mutableStateOf(true)
    var isReduceEffectsEnabled by mutableStateOf(false)
    var isPreferOfficialArtwork by mutableStateOf(true)
    var isStatsForNerdsEnabled by mutableStateOf(false)
    var isPreferYtMusicStudioAudio by mutableStateOf(true)

    fun isBatterySaverOn(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isPowerSaveMode == true
    }

    // Feature 4: per-source bandwidth cap in kbps, 0 means no limit
    var perSourceBandwidthKbps by mutableIntStateOf(0)

    var playbackSpeed by mutableFloatStateOf(1.0f)
    var playbackPitch by mutableFloatStateOf(1.0f)

    @OptIn(UnstableApi::class)
    fun updatePlaybackParameters(speed: Float, pitch: Float) {
        playbackSpeed = speed.coerceIn(0.25f, 2.0f)
        playbackPitch = pitch.coerceIn(0.25f, 2.0f)
        PlaybackService.applyPlaybackParameters(playbackSpeed, playbackPitch)
    }

    fun togglePureAmoledMode(enabled: Boolean) {
        isPureAmoledMode = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_PURE_AMOLED, enabled).apply()
    }

    fun updatePreferredQuality(quality: String) {
        preferredQuality = quality
        if (::prefs.isInitialized) prefs.edit().putString(KEY_AUDIO_QUALITY, quality).apply()
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _contentRegionState.value = prefs.getString(KEY_CONTENT_REGION, "US") ?: "US"

        val modeStr = prefs.getString("lyric_display_mode", LyricDisplayMode.GLOW.name) ?: LyricDisplayMode.GLOW.name
        _lyricDisplayModeState.value = runCatching { LyricDisplayMode.valueOf(modeStr) }.getOrDefault(LyricDisplayMode.GLOW)

        val providerStr = prefs.getString("lyric_source_provider", LyricSourceProvider.AUTO.name) ?: LyricSourceProvider.AUTO.name
        _preferredLyricProviderState.value = runCatching { LyricSourceProvider.valueOf(providerStr) }.getOrDefault(LyricSourceProvider.AUTO)

        preferredQuality = prefs.getString(KEY_AUDIO_QUALITY, "Fast Seeking (M4A AAC)") ?: "Fast Seeking (M4A AAC)"
        isPureAmoledMode = prefs.getBoolean(KEY_PURE_AMOLED, false)
        albumArtStyle = prefs.getString(KEY_ALBUM_ART_STYLE, "Static Rounded Square") ?: "Static Rounded Square"
        streamClient = prefs.getString(KEY_STREAM_CLIENT, "IOS") ?: "IOS"
        isCrossfadeEnabled = prefs.getBoolean(KEY_CROSSFADE_ENABLED, false)
        crossfadeDurationSec = prefs.getInt(KEY_CROSSFADE_SECONDS, 12).coerceIn(4, 16)
        // Crossfade is no longer a separate mode; Automix is the only switch.
        isCrossfadeEnabled = false
        isAutomixEnabled = prefs.getBoolean(KEY_AUTOMIX_ENABLED, false)
        skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        isVizualizerEnabled = prefs.getBoolean(KEY_VIZUALIZER_ENABLED, false)
        isDynamicColorSurfaces = prefs.getBoolean(KEY_DYNAMIC_COLOR_SURFACES, true)
        isImmersivePlayerArtwork = prefs.getBoolean(KEY_IMMERSIVE_PLAYER_ARTWORK, false)
        isVideoModeEnabled = prefs.getBoolean("player_video_mode_enabled", false)
        preferredVideoQualityHeight = prefs.getInt("preferred_video_quality_height", 0)
        portraitVideoScaleMode = prefs.getString("portrait_video_scale_mode", null)
            ?.let { runCatching { VideoScaleMode.valueOf(it) }.getOrNull() }
            ?: VideoScaleMode.FIT
        landscapeVideoScaleMode = prefs.getString("landscape_video_scale_mode", null)
            ?.let { runCatching { VideoScaleMode.valueOf(it) }.getOrNull() }
            ?: VideoScaleMode.FIT
        crossfadeSeconds = prefs.getFloat("dsp_crossfade_sec", 0f)
        automixBestPartEnabled = prefs.getBoolean("dsp_automix_best_part", false)
        loudnessNormEnabled = prefs.getBoolean("dsp_loudness_norm", false)
        targetLoudnessBoostDb = prefs.getFloat("dsp_loudness_boost_db", 3.0f)
        skipSilenceEnabled = prefs.getBoolean("dsp_skip_silence", false)
        streamCacheLimitMb = prefs.getInt("cache_limit_mb", 1024)
        isLiquidGlassPlayer = prefs.getBoolean(KEY_LIQUID_GLASS_PLAYER, false)
        sleepTimerMinutes = prefs.getInt(KEY_SLEEP_TIMER_MINUTES, 0).coerceIn(0, 120)
        handoffFraction = prefs.getFloat(KEY_HANDOFF_FRACTION, 0.88f).coerceIn(0.5f, 1.0f)
        fallbackFadeTimeoutMs = prefs.getInt(KEY_FALLBACK_FADE_MS, 800).coerceIn(100, 5000)
        automixPendingThresholdMs = prefs.getInt(KEY_AUTOMIX_PENDING_THRESHOLD_MS, 30_000).coerceIn(5000, 300_000)
        debugAutomixLogs = prefs.getBoolean(KEY_DEBUG_AUTOMIX_LOGS, false)
        isWifiOnlyStreaming = prefs.getBoolean(KEY_WIFI_ONLY, false)
        networkQualityMonitor = prefs.getBoolean(KEY_NETWORK_QUALITY_MONITOR, true)
        perSourceBandwidthKbps = prefs.getInt(KEY_PER_SOURCE_BANDWIDTH_KBPS, 0)
        isReduceEffectsEnabled = prefs.getBoolean("reduce_effects", false)
        isPreferOfficialArtwork = prefs.getBoolean(KEY_PREFER_OFFICIAL_ARTWORK, true)
        isStatsForNerdsEnabled = prefs.getBoolean(KEY_STATS_FOR_NERDS, false)
        isPreferYtMusicStudioAudio = prefs.getBoolean(KEY_PREFER_YTMUSIC_STUDIO_AUDIO, true)
        musicVideoEnabled = prefs.getBoolean(KEY_MUSIC_VIDEO, true)
        musicVideoMaxHeight = prefs.getInt(KEY_VIDEO_MAX_HEIGHT, 720)
        isAutoVideoModeEnabled = prefs.getBoolean(KEY_AUTO_VIDEO_MODE, true)

        val styleStr = prefs.getString(KEY_PLAYER_STYLE, PlayerStyle.V8.name) ?: PlayerStyle.V8.name
        playerStyle = runCatching { PlayerStyle.valueOf(styleStr) }.getOrDefault(PlayerStyle.V8)

        val bgStr = prefs.getString(KEY_BACKGROUND_EFFECT, BackgroundEffect.Glow.name) ?: BackgroundEffect.Glow.name
        backgroundEffect = runCatching { BackgroundEffect.valueOf(bgStr) }.getOrDefault(BackgroundEffect.Glow)
    }

    fun toggleCrossfade(enabled: Boolean) {
        isCrossfadeEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_CROSSFADE_ENABLED, enabled).apply()
        }
    }

    @OptIn(UnstableApi::class)
    fun toggleAutomix(enabled: Boolean) {
        isAutomixEnabled = enabled
        if (!enabled) {
            isCrossfadeEnabled = false
            if (::prefs.isInitialized) {
                prefs.edit().putBoolean(KEY_CROSSFADE_ENABLED, false).apply()
            }
        }
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_AUTOMIX_ENABLED, enabled).apply()
        }
        PlaybackService.refreshSkipSilence()
    }

    @OptIn(UnstableApi::class)
    fun toggleSkipSilence(enabled: Boolean) {
        skipSilence = enabled
        skipSilenceEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_SKIP_SILENCE, enabled)
                .putBoolean("dsp_skip_silence", enabled).apply()
        }
        PlaybackService.refreshSkipSilence()
    }

    fun updateCrossfadeDuration(seconds: Int) {
        crossfadeDurationSec = seconds.coerceIn(4, 16)
        if (::prefs.isInitialized) {
            prefs.edit().putInt(KEY_CROSSFADE_SECONDS, crossfadeDurationSec).apply()
        }
    }

    fun updateStreamClient(client: String) {
        streamClient = client
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_STREAM_CLIENT, client).apply()
        }
    }

    // Feature 3 & 8 toggle helpers
    fun toggleWifiOnlyStreaming(enabled: Boolean) {
        isWifiOnlyStreaming = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
    }

    fun toggleNetworkQualityMonitor(enabled: Boolean) {
        networkQualityMonitor = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_NETWORK_QUALITY_MONITOR, enabled).apply()
    }

    // Feature 4: Per-source bandwidth throttle, 0 = no cap
    fun updatePerSourceBandwidthKbps(kbps: Int) {
        perSourceBandwidthKbps = kbps.coerceAtLeast(0)
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_PER_SOURCE_BANDWIDTH_KBPS, kbps).apply()
    }

    fun updateQuality(quality: String) {
        preferredQuality = quality
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_AUDIO_QUALITY, quality).apply()
        }
    }

    fun togglePureAmoled(enabled: Boolean) {
        isPureAmoledMode = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PURE_AMOLED, enabled).apply()
        }
    }

    fun updateAlbumArtStyle(style: String) {
        albumArtStyle = style
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_ALBUM_ART_STYLE, style).apply()
        }
    }

    fun updatePlayerStyle(style: PlayerStyle) {
        playerStyle = style
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_PLAYER_STYLE, style.name).apply()
        }
    }

    fun updateBackgroundEffect(effect: BackgroundEffect) {
        backgroundEffect = effect
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_BACKGROUND_EFFECT, effect.name).apply()
        }
    }

    fun toggleVizualizer(enabled: Boolean) {
        isVizualizerEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_VIZUALIZER_ENABLED, enabled).apply()
        }
    }

    fun toggleDynamicColorSurfaces(enabled: Boolean) {
        isDynamicColorSurfaces = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_DYNAMIC_COLOR_SURFACES, enabled).apply()
        }
    }

    fun toggleReduceEffects(enabled: Boolean) {
        isReduceEffectsEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("reduce_effects", enabled).apply()
        }
    }

    fun toggleImmersivePlayerArtwork(enabled: Boolean) {
        isImmersivePlayerArtwork = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_IMMERSIVE_PLAYER_ARTWORK, enabled).apply()
        }
    }

    fun toggleVideoMode(enabled: Boolean) {
        isVideoModeEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("player_video_mode_enabled", enabled).apply()
        }
    }

    @JvmName("updateCrossfadeSec")
    fun setCrossfadeSeconds(seconds: Float) {
        crossfadeSeconds = seconds.coerceIn(0f, 12f)
        if (::prefs.isInitialized) prefs.edit().putFloat("dsp_crossfade_sec", crossfadeSeconds).apply()
    }

    @JvmName("updateAutomixBestPart")
    fun toggleAutomixBestPart(enabled: Boolean) {
        automixBestPartEnabled = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean("dsp_automix_best_part", enabled).apply()
    }

    @JvmName("updateLoudnessNorm")
    fun toggleLoudnessNorm(enabled: Boolean) {
        loudnessNormEnabled = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean("dsp_loudness_norm", enabled).apply()
    }

    @JvmName("updateTargetLoudnessBoostDb")
    fun setTargetLoudnessBoostDb(db: Float) {
        targetLoudnessBoostDb = db.coerceIn(0f, 8f)
        if (::prefs.isInitialized) prefs.edit().putFloat("dsp_loudness_boost_db", targetLoudnessBoostDb).apply()
    }

    @JvmName("updatePlaybackSpeedVal")
    fun setPlaybackSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 2.0f)
        if (::prefs.isInitialized) prefs.edit().putFloat("dsp_playback_speed", playbackSpeed).apply()
    }

    @JvmName("updatePlaybackPitchVal")
    fun setPlaybackPitch(pitch: Float) {
        playbackPitch = pitch.coerceIn(0.5f, 2.0f)
        if (::prefs.isInitialized) prefs.edit().putFloat("dsp_playback_pitch", playbackPitch).apply()
    }

    fun resetSpeedAndPitch() {
        setPlaybackSpeed(1.0f)
        setPlaybackPitch(1.0f)
    }

    @JvmName("updateStreamCacheLimitMbVal")
    fun setStreamCacheLimitMb(limitMb: Int) {
        streamCacheLimitMb = limitMb.coerceIn(256, 8192)
        if (::prefs.isInitialized) prefs.edit().putInt("cache_limit_mb", streamCacheLimitMb).apply()
    }

    fun updatePreferredVideoQualityHeight(height: Int) {
        preferredVideoQualityHeight = height.coerceAtLeast(0)
        if (::prefs.isInitialized) {
            prefs.edit().putInt("preferred_video_quality_height", preferredVideoQualityHeight).apply()
        }
    }

    fun setVideoScaleMode(isLandscape: Boolean, mode: VideoScaleMode) {
        if (isLandscape) {
            landscapeVideoScaleMode = mode
            if (::prefs.isInitialized) prefs.edit().putString("landscape_video_scale_mode", mode.name).apply()
        } else {
            portraitVideoScaleMode = mode
            if (::prefs.isInitialized) prefs.edit().putString("portrait_video_scale_mode", mode.name).apply()
        }
    }

    fun togglePreferOfficialArtwork(enabled: Boolean) {
        isPreferOfficialArtwork = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PREFER_OFFICIAL_ARTWORK, enabled).apply()
        }
    }

    fun toggleLiquidGlassPlayer(enabled: Boolean) {
        isLiquidGlassPlayer = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_LIQUID_GLASS_PLAYER, enabled).apply()
        }
    }

    fun toggleStatsForNerds(enabled: Boolean) {
        isStatsForNerdsEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_STATS_FOR_NERDS, enabled).apply()
        }
    }

    fun togglePreferYtMusicStudioAudio(enabled: Boolean) {
        isPreferYtMusicStudioAudio = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PREFER_YTMUSIC_STUDIO_AUDIO, enabled).apply()
        }
    }

    fun updateSleepTimerMinutes(minutes: Int) {
        sleepTimerMinutes = minutes.coerceIn(0, 120)
        if (::prefs.isInitialized) {
            prefs.edit().putInt(KEY_SLEEP_TIMER_MINUTES, minutes).apply()
        }
    }

    fun updateHandoffFraction(fraction: Float) {
        handoffFraction = fraction.coerceIn(0.5f, 1.0f)
        if (::prefs.isInitialized) {
            prefs.edit().putFloat(KEY_HANDOFF_FRACTION, handoffFraction).apply()
        }
    }

    fun updateFallbackFadeTimeoutMs(ms: Int) {
        fallbackFadeTimeoutMs = ms.coerceIn(100, 5000)
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_FALLBACK_FADE_MS, fallbackFadeTimeoutMs).apply()
    }

    fun updateAutomixPendingThresholdMs(ms: Int) {
        automixPendingThresholdMs = ms.coerceIn(5000, 300_000)
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_AUTOMIX_PENDING_THRESHOLD_MS, automixPendingThresholdMs).apply()
    }

    fun updateDebugAutomixLogs(enabled: Boolean) {
        debugAutomixLogs = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_DEBUG_AUTOMIX_LOGS, debugAutomixLogs).apply()
    }
}
