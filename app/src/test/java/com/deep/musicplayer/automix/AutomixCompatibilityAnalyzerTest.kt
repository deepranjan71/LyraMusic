package com.deep.musicplayer.automix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomixCompatibilityAnalyzerTest {

    private fun mockAnalysis(id: String, bpm: Double, key: String, vocal: Double = 0.1): TrackAnalysis {
        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = id,
            duration = 200.0,
            bpm = bpm,
            beatInterval = 60.0 / bpm,
            beatConfidence = 0.9,
            key = key,
            keyConfidence = 0.9,
            vocalProbability = vocal
        )
    }

    @Test
    fun testBpmScoringExactAndClose() {
        val scoreExact = AutomixCompatibilityAnalyzer.calculateBpmScore(128.0, 128.0)
        assertEquals(1.00, scoreExact, 1e-4)

        val scoreClose = AutomixCompatibilityAnalyzer.calculateBpmScore(128.0, 130.0)
        assertTrue("Close BPM should score high: $scoreClose", scoreClose >= 0.88)

        val scoreDistant = AutomixCompatibilityAnalyzer.calculateBpmScore(128.0, 90.0)
        assertTrue("Distant BPM should score lower: $scoreDistant", scoreDistant < 0.75)
    }

    @Test
    fun testBpmScoringHalfAndDoubleTime() {
        // 140 BPM to 70 BPM (half-time match)
        val scoreHalfTime = AutomixCompatibilityAnalyzer.calculateBpmScore(140.0, 70.0)
        assertEquals(0.95, scoreHalfTime, 1e-4)

        // 70 BPM to 140 BPM (double-time match)
        val scoreDoubleTime = AutomixCompatibilityAnalyzer.calculateBpmScore(70.0, 140.0)
        assertEquals(0.95, scoreDoubleTime, 1e-4)

        // 120 BPM to 180 BPM (1.5x match)
        val scoreOneAndHalf = AutomixCompatibilityAnalyzer.calculateBpmScore(120.0, 180.0)
        assertEquals(0.85, scoreOneAndHalf, 1e-4)
    }

    @Test
    fun testCamelotKeyScoring() {
        // Exact same key (8B -> 8B)
        val exactKey = AutomixCompatibilityAnalyzer.calculateKeyScore("C major", "C major")
        assertEquals(1.00, exactKey, 1e-4)

        // Relative Major/Minor (8B -> 8A: C major to A minor)
        val relativeKey = AutomixCompatibilityAnalyzer.calculateKeyScore("C major", "A minor")
        assertEquals(1.00, relativeKey, 1e-4)

        // Energy Boost (+1 step on Camelot wheel: 8B to 9B, C major to G major)
        val energyBoost = AutomixCompatibilityAnalyzer.calculateKeyScore("C major", "G major")
        assertEquals(0.95, energyBoost, 1e-4)

        // Energy Drop (-1 step on Camelot wheel: 8B to 7B, C major to F major)
        val energyDrop = AutomixCompatibilityAnalyzer.calculateKeyScore("C major", "F major")
        assertEquals(0.90, energyDrop, 1e-4)

        // Wrap-around boundary test (12B to 1B: E major to B major)
        val wrapAround = AutomixCompatibilityAnalyzer.calculateKeyScore("E major", "B major")
        assertEquals(0.95, wrapAround, 1e-4)

        // Clashing distant key (8B to 2B: C major to F♯ major)
        val clashingKey = AutomixCompatibilityAnalyzer.calculateKeyScore("C major", "F♯ major")
        assertEquals(0.40, clashingKey, 1e-4)
    }

    @Test
    fun testTransitionOverallScoring() {
        val current = mockAnalysis("track1", 128.0, "C major", vocal = 0.1)
        val candidatePerfect = mockAnalysis("track2", 128.0, "C major", vocal = 0.1)
        val candidateIncompatible = mockAnalysis("track3", 90.0, "F♯ major", vocal = 0.9)

        val perfectResult = AutomixCompatibilityAnalyzer.scoreTransition(current, candidatePerfect)
        assertEquals(1.00, perfectResult.totalScore, 1e-2)

        val badResult = AutomixCompatibilityAnalyzer.scoreTransition(current, candidateIncompatible)
        assertTrue("Incompatible mix should have lower total score: ${badResult.totalScore}", badResult.totalScore < 0.65)
    }
}
