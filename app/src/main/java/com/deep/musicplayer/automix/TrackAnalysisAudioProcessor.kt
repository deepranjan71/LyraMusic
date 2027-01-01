package com.deep.musicplayer.automix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

@UnstableApi
class TrackAnalysisAudioProcessor(
    private val onAnalysisUpdated: () -> Unit
) : BaseAudioProcessor() {
    private data class AnalysisChunk(
        val trackId: String,
        val durationMs: Long,
        val startPositionMs: Long,
        val generation: Long,
        val pcm: ByteArray,
        val sampleRate: Int,
        val channelCount: Int
    )

    private companion object {
        val analysisExecutor = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(32),
            { runnable -> Thread(runnable, "Lyra-AudioAnalysis").apply { isDaemon = true } },
            ThreadPoolExecutor.DiscardOldestPolicy()
        )
    }

    @Volatile
    private var currentTrackId: String? = null
    @Volatile
    private var currentDurationMs: Long = 0L
    @Volatile
    private var currentStartPositionMs: Long = 0L
    @Volatile
    private var trackGeneration = 0L
    private var sampleRate = 0
    private var channelCount = 0
    private val analyzer = PcmTrackAnalyzer { id, analysis ->
        AnalysisCache.put(id, analysis)
        onAnalysisUpdated()
    }

    fun setTrack(id: String, durationMs: Long, startPositionMs: Long = 0L) {
        val boundedStartPosition = startPositionMs.coerceAtLeast(0L)
        if (currentTrackId != id || currentStartPositionMs != boundedStartPosition) {
            currentTrackId = id
            currentStartPositionMs = boundedStartPosition
            currentDurationMs = durationMs
            trackGeneration++
        } else {
            currentDurationMs = durationMs
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount !in 1..2 ||
            inputAudioFormat.sampleRate <= 0
        ) {
            sampleRate = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val count = inputBuffer.remaining()
        if (count == 0) return

        val generation = trackGeneration
        val trackId = currentTrackId
        val rate = sampleRate
        val channels = channelCount
        val startPositionMs = currentStartPositionMs
        if (trackId != null && rate > 0 && channels > 0 &&
            generation == trackGeneration &&
            startPositionMs == currentStartPositionMs
        ) {
            val pcm = ByteArray(count)
            inputBuffer.duplicate().get(pcm)
            val chunk = AnalysisChunk(
                trackId,
                currentDurationMs,
                startPositionMs,
                generation,
                pcm,
                rate,
                channels
            )
            analysisExecutor.execute {
                try {
                    if (chunk.generation != trackGeneration ||
                        chunk.trackId != currentTrackId ||
                        chunk.startPositionMs != currentStartPositionMs
                    ) {
                        return@execute
                    }
                    analyzer.accept(
                        chunk.trackId,
                        chunk.durationMs,
                        chunk.startPositionMs,
                        ByteBuffer.wrap(chunk.pcm).order(ByteOrder.LITTLE_ENDIAN),
                        chunk.sampleRate,
                        chunk.channelCount
                    )
                } catch (e: Exception) {
                    Log.w("TrackAnalysisProcessor", "Skipping malformed PCM analysis chunk", e)
                }
            }
        }
        replaceOutputBuffer(count).put(inputBuffer).flip()
    }
}

internal class PcmTrackAnalyzer(
    private val onAnalysis: (String, TrackAnalysis) -> Unit
) {
    private companion object {
        // FIX: was 0.1 s with lags 3..10, which could only ever report 8 different
        // tempos (200/150/120/100/85.7/75/66.7/60 BPM). 10 ms windows plus
        // interpolation give ~0.2% tempo resolution, which beat-matching needs.
        const val WINDOW_SECONDS = 0.01
        const val MIN_BEAT_SECONDS = 0.3
        const val MAX_BEAT_SECONDS = 1.0
        const val MAX_ENVELOPE_WINDOWS = 18000   // 180 s
        const val MIN_ENVELOPE_WINDOWS = 1000    // 10 s
        const val PHASE_SEARCH_WINDOWS = 3200    // first 32 s
        const val FFT_SIZE = 2048
        const val FFT_HOP = 1024
        const val MIN_ANALYSIS_SECONDS = 15.0
        const val UPDATE_INTERVAL_SECONDS = 10.0
        val MAJOR_PROFILE = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        val MINOR_PROFILE = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
        val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    }

    private var trackId: String? = null
    private var startPositionMs = 0L
    private var totalFrames = 0L
    private var framesInEnergyWindow = 0
    private var energyWindowSum = 0.0
    private var previousEnergy = 0.0
    private var lastPublishedSecond = 0
    private var fftWriteIndex = 0
    private var fftSinceWindow = 0
    private var fftFilled = false
    private var fftSampleRate = 0
    private var downsampleAccum = 0.0
    private var downsampleCount = 0
    private val fftSamples = DoubleArray(FFT_SIZE)
    private val energyEnvelope = ArrayList<Double>()
    private val chroma = DoubleArray(12)

    @Synchronized
    fun reset(id: String, startPositionMs: Long = 0L) {
        trackId = id
        this.startPositionMs = startPositionMs.coerceAtLeast(0L)
        totalFrames = 0L
        framesInEnergyWindow = 0
        energyWindowSum = 0.0
        previousEnergy = 0.0
        lastPublishedSecond = 0
        fftWriteIndex = 0
        fftSinceWindow = 0
        fftFilled = false
        fftSampleRate = 0
        downsampleAccum = 0.0
        downsampleCount = 0
        fftSamples.fill(0.0)
        energyEnvelope.clear()
        chroma.fill(0.0)
    }

    @Synchronized
    fun accept(
        id: String,
        durationMs: Long,
        buffer: ByteBuffer,
        sampleRate: Int,
        channels: Int
    ) = accept(id, durationMs, startPositionMs, buffer, sampleRate, channels)

    @Synchronized
    fun accept(
        id: String,
        durationMs: Long,
        startPositionMs: Long,
        buffer: ByteBuffer,
        sampleRate: Int,
        channels: Int
    ) {
        if (trackId != id || this.startPositionMs != startPositionMs) {
            reset(id, startPositionMs)
        }
        if (fftSampleRate != sampleRate) {
            fftSampleRate = sampleRate
            fftWriteIndex = 0
            fftSinceWindow = 0
            fftSamples.fill(0.0)
        }

        val samplesPerEnergyWindow = max(1, (sampleRate * WINDOW_SECONDS).roundToInt())
        while (buffer.remaining() >= channels * 2) {
            var mono = 0.0
            var squareSum = 0.0
            repeat(channels) {
                val value = buffer.short / 32768.0
                mono += value
                squareSum += value * value
            }
            mono /= channels
            energyWindowSum += squareSum / channels
            framesInEnergyWindow++
            val downsampleFactor = max(1, sampleRate / 11025)
            downsampleAccum += mono
            downsampleCount++
            if (downsampleCount >= downsampleFactor) {
                fftSamples[fftWriteIndex] = downsampleAccum / downsampleCount
                downsampleAccum = 0.0
                downsampleCount = 0
                fftWriteIndex = (fftWriteIndex + 1) % FFT_SIZE
                if (fftWriteIndex == 0) fftFilled = true
                fftSinceWindow++
                if (fftFilled && fftSinceWindow >= FFT_HOP) {
                    accumulateChroma(sampleRate / downsampleFactor)
                    fftSinceWindow = 0
                }
            }

            if (framesInEnergyWindow >= samplesPerEnergyWindow) {
                val rms = sqrt(energyWindowSum / framesInEnergyWindow)
                if (energyEnvelope.size < MAX_ENVELOPE_WINDOWS) {
                    energyEnvelope += max(0.0, rms - previousEnergy)
                }
                previousEnergy = rms
                framesInEnergyWindow = 0
                energyWindowSum = 0.0
            }
            totalFrames++
        }

        val analyzedSeconds = totalFrames.toDouble() / sampleRate
        val elapsedSeconds = this.startPositionMs / 1000.0 + analyzedSeconds
        val elapsedWholeSeconds = analyzedSeconds.toInt()
        if (analyzedSeconds >= MIN_ANALYSIS_SECONDS &&
            elapsedWholeSeconds - lastPublishedSecond >= UPDATE_INTERVAL_SECONDS.toInt()
        ) {
            lastPublishedSecond = elapsedWholeSeconds
            val analysis = analyze(durationMs, elapsedSeconds)
            onAnalysis(id, analysis)
        }
    }

    private fun accumulateChroma(effectiveSampleRate: Int) {
        if (effectiveSampleRate <= 0) return
        val real = DoubleArray(FFT_SIZE)
        val imaginary = DoubleArray(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            val sample = fftSamples[(fftWriteIndex + i) % FFT_SIZE]
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))
            real[i] = sample * window
        }
        fft(real, imaginary)
        var peakMagnitude = 0.0
        for (bin in 2 until FFT_SIZE / 2) {
            val frequency = bin.toDouble() * effectiveSampleRate / FFT_SIZE
            if (frequency in 45.0..5000.0) {
                peakMagnitude = max(peakMagnitude, sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin]))
            }
        }
        val minimumMagnitude = peakMagnitude * 0.15
        for (bin in 2 until FFT_SIZE / 2) {
            val magnitude = sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
            if (magnitude <= minimumMagnitude || magnitude <= 1e-8) continue
            val frequency = bin.toDouble() * effectiveSampleRate / FFT_SIZE
            if (frequency !in 45.0..5000.0) continue
            val midi = (69.0 + 12.0 * log2(frequency / 440.0)).roundToInt()
            chroma[((midi % 12) + 12) % 12] += magnitude
        }
    }

    private fun analyze(durationMs: Long, elapsedSeconds: Double): TrackAnalysis {
        val (bpm, beatConfidence, beatInterval, firstBeat) = estimateTempo()
        val (key, keyConfidence) = estimateKey()
        val durationSeconds = if (durationMs > 0L) durationMs / 1000.0 else elapsedSeconds
        val downbeats = if (bpm > 0.0) {
            val barSeconds = beatInterval * 4.0
            generateSequence(firstBeat) { it + barSeconds }
                .takeWhile { it < durationSeconds }
                .take(512)
                .toList()
        } else {
            emptyList()
        }
        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = trackId ?: return TrackAnalysis(
                status = TrackAnalysis.STATUS_PENDING,
                trackId = "unknown",
                duration = elapsedSeconds,
                beatConfidence = 0.0,
                keyConfidence = 0.0
            ),
            duration = durationSeconds,
            bpm = bpm,
            beatInterval = beatInterval,
            beatConfidence = beatConfidence,
            downbeats = downbeats,
            firstBeat = firstBeat,
            key = key,
            keyConfidence = keyConfidence,
            audibleStartTime = 0.5,
            contentEndTime = (durationSeconds - 2.0).coerceAtLeast(0.0),
            mixInTime = 0.5
        )
    }

    private fun estimateTempo(): TempoEstimate {
        if (energyEnvelope.size < MIN_ENVELOPE_WINDOWS) return TempoEstimate(120.0, 0.0, 0.5, 0.0)
        val values = energyEnvelope.toDoubleArray()
        val mean = values.average()
        for (i in values.indices) values[i] -= mean

        val minLag = (MIN_BEAT_SECONDS / WINDOW_SECONDS).roundToInt()
        val maxLag = (MAX_BEAT_SECONDS / WINDOW_SECONDS).roundToInt()
        val scores = DoubleArray(maxLag + 2)
        for (lag in minLag..maxLag) {
            var dot = 0.0
            var leftEnergy = 0.0
            var rightEnergy = 0.0
            for (i in lag until values.size) {
                val left = values[i]
                val right = values[i - lag]
                dot += left * right
                leftEnergy += left * left
                rightEnergy += right * right
            }
            scores[lag] = if (leftEnergy * rightEnergy > 1e-12) {
                dot / sqrt(leftEnergy * rightEnergy)
            } else {
                0.0
            }
        }

        var bestLag = 0
        var bestScore = 0.0
        for (lag in minLag..maxLag) {
            if (scores[lag] > bestScore) {
                bestScore = scores[lag]
                bestLag = lag
            }
        }
        if (bestLag == 0) return TempoEstimate(120.0, 0.0, 0.5, 0.0)

        // Runner-up must be a different peak, not just the neighbour of the best lag.
        var secondScore = 0.0
        for (lag in minLag..maxLag) {
            if (kotlin.math.abs(lag - bestLag) > 5 && scores[lag] > secondScore) {
                secondScore = scores[lag]
            }
        }

        // Parabolic interpolation around the peak for sub-window accuracy.
        var refinedLag = bestLag.toDouble()
        if (bestLag > minLag && bestLag < maxLag) {
            val left = scores[bestLag - 1]
            val centre = scores[bestLag]
            val right = scores[bestLag + 1]
            val denominator = left - 2.0 * centre + right
            if (denominator < -1e-9) {
                refinedLag += (0.5 * (left - right) / denominator).coerceIn(-1.0, 1.0)
            }
        }

        val beatInterval = refinedLag * WINDOW_SECONDS

        // Beat phase: walk the grid with the fractional period over the first 32 s only,
        // so a tiny period error cannot drift across the whole track.
        val phaseLimit = minOf(values.size, PHASE_SEARCH_WINDOWS)
        var bestPhase = 0
        var phaseScore = Double.NEGATIVE_INFINITY
        val phaseCount = kotlin.math.ceil(refinedLag).toInt()
        for (phase in 0 until phaseCount) {
            var score = 0.0
            var count = 0
            var k = 0
            while (true) {
                val index = (phase + k * refinedLag).roundToInt()
                if (index >= phaseLimit) break
                score += values[index]
                count++
                k++
            }
            if (count > 0 && score / count > phaseScore) {
                phaseScore = score / count
                bestPhase = phase
            }
        }
        val confidence = ((bestScore - secondScore) * 2.0 + bestScore * 0.5).coerceIn(0.0, 1.0)
        return TempoEstimate(
            60.0 / beatInterval,
            confidence,
            beatInterval,
            startPositionMs / 1000.0 + bestPhase * WINDOW_SECONDS
        )
    }

    private fun estimateKey(): Pair<String, Double> {
        val total = chroma.sum()
        if (total <= 1e-8) return "C major" to 0.0
        val normalized = DoubleArray(12) { chroma[it] / total }
        val scores = DoubleArray(24)
        val names = Array(24) { "C major" }
        for (root in 0 until 12) {
            for ((modeIndex, profile, mode) in listOf(
                Triple(0, MAJOR_PROFILE, "major"),
                Triple(1, MINOR_PROFILE, "minor")
            )) {
                var score = 0.0
                for (note in 0 until 12) {
                    score += normalized[(note + root) % 12] * profile[note]
                }
                val index = modeIndex * 12 + root
                scores[index] = score
                names[index] = "${NOTE_NAMES[root]} $mode"
            }
        }

        val bestIndex = scores.indices.maxByOrNull { scores[it] } ?: return "C major" to 0.0
        val familyScores = DoubleArray(12) { majorRoot ->
            max(scores[majorRoot], scores[12 + ((majorRoot + 9) % 12)])
        }
        val bestFamily = familyScores.maxOrNull() ?: 0.0
        val secondFamily = familyScores.indices
            .filter { it != familyScores.indices.maxByOrNull { index -> familyScores[index] } }
            .maxOfOrNull { familyScores[it] } ?: 0.0
        val confidence = if (bestFamily > 0.0) {
            ((bestFamily - secondFamily) / bestFamily * 12.0).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        return names[bestIndex] to confidence
    }

    private fun fft(real: DoubleArray, imaginary: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val realValue = real[i]
                real[i] = real[j]
                real[j] = realValue
                val imaginaryValue = imaginary[i]
                imaginary[i] = imaginary[j]
                imaginary[j] = imaginaryValue
            }
        }
        var length = 2
        while (length <= n) {
            val angle = -2.0 * PI / length
            val rootReal = cos(angle)
            val rootImaginary = kotlin.math.sin(angle)
            var start = 0
            while (start < n) {
                var factorReal = 1.0
                var factorImaginary = 0.0
                for (offset in 0 until length / 2) {
                    val even = start + offset
                    val odd = even + length / 2
                    val oddReal = real[odd] * factorReal - imaginary[odd] * factorImaginary
                    val oddImaginary = real[odd] * factorImaginary + imaginary[odd] * factorReal
                    real[odd] = real[even] - oddReal
                    imaginary[odd] = imaginary[even] - oddImaginary
                    real[even] += oddReal
                    imaginary[even] += oddImaginary
                    val nextFactorReal = factorReal * rootReal - factorImaginary * rootImaginary
                    factorImaginary = factorReal * rootImaginary + factorImaginary * rootReal
                    factorReal = nextFactorReal
                }
                start += length
            }
            length = length shl 1
        }
    }

    private data class TempoEstimate(
        val bpm: Double,
        val confidence: Double,
        val interval: Double,
        val firstBeat: Double
    )
}
