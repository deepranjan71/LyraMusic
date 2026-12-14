package com.deep.musicplayer

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer

/**
 * VocalAttenuatorAudioProcessor - Real-Time Apple Music Sing Vocal Attenuator
 * Performs Mid-Side (M/S) stereo channel matrixing to suppress center-panned lead vocal
 * frequencies while maintaining 100% stereo instrumental audio width.
 */
@OptIn(UnstableApi::class)
class VocalAttenuatorAudioProcessor : BaseAudioProcessor() {

    var isEnabled: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                flush()
            }
        }

    var vocalLevel: Float = 0.2f // 0.0f = full vocal suppression, 1.0f = normal vocals
        set(value) {
            field = value.coerceIn(0f, 1f)
        }

    override fun isActive(): Boolean {
        return isEnabled && super.isActive()
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val buffer = replaceOutputBuffer(remaining)

        val attenuation = vocalLevel
        while (inputBuffer.remaining() >= 4) {
            val left = inputBuffer.short
            val right = inputBuffer.short

            // Center channel (vocals) = (left + right) / 2
            // Side channel (stereo music) = (left - right) / 2
            val mid = (left + right) / 2
            val side = (left - right) / 2

            // Attenuate mid (vocals) while keeping side (music stereo width)
            val newMid = (mid * attenuation).toInt()
            val newLeft = (newMid + side).coerceIn(-32768, 32767).toShort()
            val newRight = (newMid - side).coerceIn(-32768, 32767).toShort()

            buffer.putShort(newLeft)
            buffer.putShort(newRight)
        }

        // Copy any trailing odd bytes safely
        while (inputBuffer.hasRemaining()) {
            buffer.put(inputBuffer.get())
        }

        buffer.flip()
    }
}
