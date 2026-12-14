package com.deep.musicplayer.automix

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmTrackAnalyzerTest {
    @Test
    fun learnsTempoAndKeyFromPlayedPcm() {
        val sampleRate = 11_025
        val seconds = 25
        val result = arrayOfNulls<TrackAnalysis>(1)
        val analyzer = PcmTrackAnalyzer { _, analysis -> result[0] = analysis }
        analyzer.reset("synthetic-c-major")

        val audio = ByteBuffer.allocate(sampleRate * seconds * 2).order(ByteOrder.LITTLE_ENDIAN)
        val cMajorScale = doubleArrayOf(130.81, 146.83, 164.81, 174.61, 196.00, 220.00, 246.94, 261.63)
        for (frame in 0 until sampleRate * seconds) {
            val pulsePhase = frame % (sampleRate / 2)
            val amplitude = if (pulsePhase < sampleRate / 8) 0.65 else 0.08
            val time = frame.toDouble() / sampleRate
            val note = cMajorScale[(frame / (sampleRate / 2)) % cMajorScale.size]
            val tone = sin(2 * PI * note * time)
            audio.putShort((tone * amplitude * 12000).toInt().coerceIn(-32768, 32767).toShort())
        }
        audio.flip()
        analyzer.accept("synthetic-c-major", 60_000L, audio, sampleRate, 1)

        val analysis = result[0]
        assertNotNull("analysis should publish after enough PCM has played", analysis)
        assertTrue("estimated tempo should be near 120 BPM: ${analysis?.bpm}", analysis!!.bpm in 110.0..130.0)
        assertTrue(
            "estimated key should identify C major or its relative minor: ${analysis.key}",
            analysis.key == "C major" || analysis.key == "A minor"
        )
        assertTrue(
            "key-family confidence should be meaningful: ${analysis.keyConfidence}",
            analysis.keyConfidence >= 0.5
        )
    }

    @Test
    fun reportsAnalysisTimesOnTheTrackTimelineAfterASeekOrCue() {
        val sampleRate = 11_025
        val seconds = 20
        val startPositionMs = 12_000L
        val result = arrayOfNulls<TrackAnalysis>(1)
        val analyzer = PcmTrackAnalyzer { _, analysis -> result[0] = analysis }
        analyzer.reset("cued-track", startPositionMs)

        val audio = ByteBuffer.allocate(sampleRate * seconds * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (frame in 0 until sampleRate * seconds) {
            val pulsePhase = frame % (sampleRate / 2)
            val amplitude = if (pulsePhase < sampleRate / 8) 0.65 else 0.08
            val time = frame.toDouble() / sampleRate
            val tone = sin(2 * PI * 220.0 * time)
            audio.putShort((tone * amplitude * 12000).toInt().toShort())
        }
        audio.flip()
        analyzer.accept("cued-track", 60_000L, startPositionMs, audio, sampleRate, 1)

        val analysis = result[0]
        assertNotNull("analysis should be published", analysis)
        assertTrue(
            "beat grid must include the seek/cue offset: ${analysis?.firstBeat}",
            analysis!!.firstBeat >= startPositionMs / 1000.0
        )
        assertTrue(
            "generated downbeats must remain on the full track timeline",
            analysis.downbeats.all { it >= startPositionMs / 1000.0 }
        )
    }
}
