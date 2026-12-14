package com.deep.musicplayer

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 24 dB/oct Butterworth high-pass (two cascaded biquads).
 * Cutoff <= 25 Hz bypasses. Used for the DJ bass swap.
 */
@OptIn(UnstableApi::class)
class TransitionFilterProcessor : BaseAudioProcessor() {

    @Volatile
    var cutoffHz = 0f

    private val qs = doubleArrayOf(0.5412, 1.3066)       // 4th-order Butterworth
    private val b0 = DoubleArray(2); private val b1 = DoubleArray(2); private val b2 = DoubleArray(2)
    private val a1 = DoubleArray(2); private val a2 = DoubleArray(2)
    private var state = Array(2) { Array(2) { DoubleArray(4) } }   // [stage][channel][x1,x2,y1,y2]
    private var sampleRate = 44100
    private var channels = 2
    private var lastCut = -1f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount !in 1..2 ||
            inputAudioFormat.sampleRate <= 0
        ) {
            sampleRate = 0
            channels = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount
        state = Array(2) { Array(channels) { DoubleArray(4) } }
        lastCut = -1f
        return inputAudioFormat
    }

    private fun updateCoeffs(fc: Float) {
        if (abs(fc - lastCut) < lastCut * 0.005f) return
        lastCut = fc
        val w0 = 2 * PI * fc / sampleRate
        for (s in 0..1) {
            val alpha = sin(w0) / (2 * qs[s]); val c = cos(w0); val a0 = 1 + alpha
            b0[s] = (1 + c) / 2 / a0; b1[s] = -(1 + c) / a0; b2[s] = b0[s]
            a1[s] = -2 * c / a0; a2[s] = (1 - alpha) / a0
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val fc = cutoffHz
        if (fc <= 25f || sampleRate <= 0 || channels <= 0) {
            out.put(inputBuffer)
            for (st in state) for (ch in st) ch.fill(0.0)
        } else {
            updateCoeffs(fc)
            var c = 0
            while (inputBuffer.hasRemaining()) {
                var x = inputBuffer.short / 32768.0
                for (s in 0..1) {
                    val z = state[s][c]
                    val y = b0[s] * x + b1[s] * z[0] + b2[s] * z[1] - a1[s] * z[2] - a2[s] * z[3]
                    z[1] = z[0]; z[0] = x; z[3] = z[2]; z[2] = y
                    x = y
                }
                out.putShort((x * 32768.0).coerceIn(-32768.0, 32767.0).toInt().toShort())
                c = (c + 1) % channels
            }
        }
        out.flip()
    }
}

/** Lets the crossfade controller reach each deck's filter without extra plumbing. */
object TransitionFilters {
    private val processors = ConcurrentHashMap<Player, TransitionFilterProcessor>()

    fun register(player: Player, processor: TransitionFilterProcessor) {
        processors[player] = processor
    }

    fun setCutoff(player: Player, hz: Float) {
        processors[player]?.cutoffHz = hz
    }
}
