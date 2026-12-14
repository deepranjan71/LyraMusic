package com.deep.musicplayer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * SingManager - State Manager for Apple Music Sing / Karaoke Vocal Attenuator Mode
 * Features real-time microphone input monitoring, live vocal passthrough into headphones,
 * and vocal amplitude meter.
 */
@OptIn(UnstableApi::class)
object SingManager {
    private const val TAG = "SingManager"
    private val scope = CoroutineScope(Dispatchers.IO)
    private var micRecordJob: Job? = null

    var isSingEnabled by mutableStateOf(false)
        private set

    var vocalLevel by mutableFloatStateOf(0.20f) // 0.0f = full song vocal suppression, 1.0f = normal vocals
        private set

    var micFeedbackVolume by mutableFloatStateOf(0.85f) // 0.0f to 1.0f live mic voice volume in headphones
        private set

    var liveMicAmplitude by mutableFloatStateOf(0f) // 0.0f to 1.0f live mic input level
        private set

    fun toggleSingMode(context: Context? = null) {
        setSingMode(!isSingEnabled, context)
    }

    fun setSingMode(enabled: Boolean, context: Context? = null) {
        isSingEnabled = enabled
        PlaybackService.updateVocalAttenuator(enabled, vocalLevel)

        if (enabled && context != null) {
            startMicMonitoring(context)
        } else {
            stopMicMonitoring()
        }
    }

    fun updateVocalLevel(level: Float) {
        vocalLevel = level.coerceIn(0f, 1f)
        PlaybackService.updateVocalAttenuator(isSingEnabled, vocalLevel)
    }

    fun updateMicFeedbackVolume(volume: Float) {
        micFeedbackVolume = volume.coerceIn(0f, 1f)
    }

    private fun startMicMonitoring(context: Context) {
        stopMicMonitoring()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "RECORD_AUDIO permission not granted for mic monitoring")
            return
        }

        micRecordJob = scope.launch {
            val sampleRate = 44100
            val channelConfigIn = AudioFormat.CHANNEL_IN_MONO
            val channelConfigOut = AudioFormat.CHANNEL_OUT_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT

            val minBufferSizeIn = AudioRecord.getMinBufferSize(sampleRate, channelConfigIn, audioFormat)
            val minBufferSizeOut = AudioTrack.getMinBufferSize(sampleRate, channelConfigOut, audioFormat)

            if (minBufferSizeIn <= 0 || minBufferSizeOut <= 0) return@launch

            val audioRecord = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfigIn,
                    audioFormat,
                    minBufferSizeIn * 2
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "SecurityException starting AudioRecord: ${e.message}")
                null
            } ?: return@launch

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val audioTrackBuilder = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfigOut)
                        .setEncoding(audioFormat)
                        .build()
                )
                .setBufferSizeInBytes(minBufferSizeOut * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioTrackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }

            val audioTrack = try {
                audioTrackBuilder.build()
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack init error: ${e.message}")
                null
            }

            try {
                audioRecord.startRecording()
                audioTrack?.play()

                val buffer = ShortArray(minBufferSizeIn)
                while (isActive && isSingEnabled) {
                    val read = audioRecord.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        // 1. Measure amplitude for UI visualizer
                        var sum = 0L
                        for (i in 0 until read) {
                            sum += abs(buffer[i].toInt())
                        }
                        val avg = sum.toFloat() / read
                        liveMicAmplitude = (avg / 12000f).coerceIn(0f, 1f)

                        // 2. Real-time mic voice passthrough into headphones/speaker
                        val gain = micFeedbackVolume
                        if (audioTrack != null && gain > 0.01f) {
                            val outputBuffer = ShortArray(read)
                            for (i in 0 until read) {
                                outputBuffer[i] = (buffer[i] * gain).toInt().coerceIn(-32768, 32767).toShort()
                            }
                            audioTrack.write(outputBuffer, 0, read)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error in mic monitoring: ${e.message}")
            } finally {
                runCatching {
                    audioRecord.stop()
                    audioRecord.release()
                }
                runCatching {
                    audioTrack?.stop()
                    audioTrack?.release()
                }
                liveMicAmplitude = 0f
            }
        }
    }

    private fun stopMicMonitoring() {
        micRecordJob?.cancel()
        micRecordJob = null
        liveMicAmplitude = 0f
    }
}
