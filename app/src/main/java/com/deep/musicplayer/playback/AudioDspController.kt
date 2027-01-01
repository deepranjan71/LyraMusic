package com.deep.musicplayer.playback

import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@UnstableApi
class AudioDspController(private val scope: CoroutineScope) {
    private var enhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = -1
    private var currentGainMb: Int = 0
    private var driftResetJob: Job? = null

    fun attachOrUpdate(
        player: ExoPlayer,
        loudnessEnabled: Boolean,
        boostDb: Float,
        skipSilence: Boolean,
        speed: Float,
        pitch: Float,
    ) {
        // 1. Skip Silence & Speed/Pitch
        player.skipSilenceEnabled = skipSilence
        player.playbackParameters = PlaybackParameters(
            speed.coerceIn(0.5f, 2.0f),
            pitch.coerceIn(0.5f, 2.0f),
        )

        // 2. LoudnessEnhancer bound to active ExoPlayer audioSessionId (100 mB = 1 dB)
        val sessionId = player.audioSessionId
        if (sessionId <= 0) return

        if (attachedSessionId != sessionId) {
            releaseEnhancer()
            runCatching {
                enhancer = LoudnessEnhancer(sessionId)
                attachedSessionId = sessionId
            }
        }

        val gainMb = if (loudnessEnabled) (boostDb.coerceIn(0f, 10f) * 100f).roundToInt() else 0
        currentGainMb = gainMb

        runCatching {
            enhancer?.apply {
                setTargetGain(gainMb)
                enabled = loudnessEnabled && gainMb > 0
            }
        }

        startDriftResetLoop(loudnessEnabled && gainMb > 0)
    }

    private fun startDriftResetLoop(active: Boolean) {
        driftResetJob?.cancel()
        if (!active) return
        driftResetJob = scope.launch {
            while (isActive) {
                delay(60_000L)
                runCatching { enhancer?.setTargetGain(currentGainMb) }
            }
        }
    }

    fun releaseEnhancer() {
        driftResetJob?.cancel()
        driftResetJob = null
        runCatching { enhancer?.release() }
        enhancer = null
        attachedSessionId = -1
    }
}
