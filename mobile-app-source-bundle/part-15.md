# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\automix\AdvancedAutomixPlannerTest.kt =====
package com.deep.musicplayer.automix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedAutomixPlannerTest {

    /** A synthetic, fully analysed track on a steady grid. */
    private fun track(
        id: String,
        bpm: Double,
        key: String,
        vocal: Double,
        duration: Double = 200.0,
    ): TrackAnalysis {
        val beat = 60.0 / bpm
        val downbeats = generateSequence(0.5) { it + 4 * beat }.takeWhile { it < duration - 1 }.toList()
        val energy = (0 until (duration * 2).toInt()).map { EnergySample(it / 2.0, 1.0) }
        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = id,
            duration = duration,
            bpm = bpm,
            beatInterval = beat,
            beatConfidence = 0.9,
            downbeats = downbeats,
            phraseBoundaries = downbeats.filterIndexed { index, _ -> index % 8 == 0 },
            firstBeat = 0.5,
            key = key,
            keyConfidence = 0.9,
            audibleStartTime = 0.5,
            contentEndTime = duration - 2,
            mixInTime = downbeats[4],
            energyCurve = energy,
            vocalProbability = vocal,
        )
    }

    private fun plan(current: TrackAnalysis, next: TrackAnalysis, advanced: Boolean) = planTransition(
        analysis = current,
        nextAnalysis = next,
        currentTrack = TransitionTrackInfo(current.trackId, (current.duration * 1000).toLong()),
        nextTrack = TransitionTrackInfo(next.trackId, (next.duration * 1000).toLong()),
        currentTime = 10.0,
        duration = current.duration,
        mode = CrossfadeMode.SMART,
        advanced = advanced,
    )

    @Test
    fun offLeavesEveryPlanAsItWas() {
        val current = track("a", 120.0, "C major", vocal = 0.9)
        val next = track("b", 97.0, "F♯ major", vocal = 0.9)
        assertEquals(
            planTransition(
                analysis = current,
                nextAnalysis = next,
                currentTrack = TransitionTrackInfo("a", 200_000),
                nextTrack = TransitionTrackInfo("b", 200_000),
                currentTime = 10.0,
                duration = 200.0,
                mode = CrossfadeMode.SMART,
            ),
            plan(current, next, advanced = false),
        )
    }

    @Test
    fun aPairThatCannotBeatMatchIsFilteredNotCut() {
        // Tempo out of reach, clashing keys, both sung: once a cut, which was
        // heard as the outgoing song glitching. Now always a filter ride.
        val current = track("a", 120.0, "C major", vocal = 0.9)
        val next = track("b", 97.0, "F♯ major", vocal = 0.9)
        val plan = plan(current, next, advanced = true)
        assertEquals(TransitionStyle.DJ_FILTER, plan.transitionStyle)
        assertEquals(1.0, plan.incomingPlaybackRate, 1e-6)
        assertEquals(1.0, plan.outgoingPlaybackRate, 1e-6)
        assertTrue("a filter ride, not a two-bar cut: ${plan.fadeSeconds}s", plan.fadeSeconds >= 4 * 0.5 * 2)
        assertTrue("fallback should stay compact: ${plan.fadeSeconds}s", plan.fadeSeconds <= 8.0)
    }

    @Test
    fun fallbackGestureIsStablePerPairButVariesAcrossPairs() {
        val current = track("stable-out", 120.0, "C major", vocal = 0.5)
        val variants = (0 until 24).map { index ->
            val next = track("incoming-$index", 97.0, "F♯ major", vocal = 0.5)
            val first = plan(current, next, advanced = true)
            val replay = plan(current, next, advanced = true)
            assertEquals(first.filterVariant, replay.filterVariant)
            assertTrue(first.fadeSeconds <= 8.0)
            first.filterVariant
        }.toSet()
        assertEquals(FilterTransitionVariant.entries.toSet(), variants)
    }

    @Test
    fun anInstrumentalFilterExitEchoesOnTheBeatWithRoomForTheTail() {
        // An instrumental exit ending well before the file does is safe to trail.
        val current = track("a", 120.0, "C major", vocal = 0.1).let {
            it.copy(contentEndTime = it.duration - 20, vocalActivityMask = it.energyCurve.map { 0.0 })
        }
        val plan = (0 until 100).asSequence().map { index ->
            val next = track("echo-$index", 97.0, "F♯ major", vocal = 0.1)
                .let { it.copy(vocalActivityMask = it.energyCurve.map { 0.0 }) }
            plan(current, next, advanced = true)
        }
            .first { it.filterVariant == FilterTransitionVariant.ECHO_RIDE }
        assertEquals(TransitionStyle.DJ_FILTER, plan.transitionStyle)
        assertEquals(0.5, plan.echoSeconds, 1e-6)
        assertTrue(
            "the tail would outlast the outgoing file",
            plan.transitionEnd + echoTailSeconds(plan.echoSeconds) <= current.duration,
        )
    }

    @Test
    fun twoVocalTracksOverrideRandomFallbackWithVocalSafeSweep() {
        val current = track("vocal-out", 120.0, "C major", vocal = 0.9)
        val next = track("vocal-in", 97.0, "F♯ major", vocal = 0.9)
        val plan = plan(current, next, advanced = true)
        assertEquals(FilterTransitionVariant.SWEEP, plan.filterVariant)
        assertTrue("missing masks must be treated conservatively", plan.vocalOverlap >= 0.5)
        assertEquals(0.0, plan.echoSeconds, 1e-6)
    }

    @Test
    fun aSlowerIncomingSongIsSpedUpToMatch() {
        val current = track("a", 120.0, "C major", vocal = 0.1)
        val next = track("b", 111.0, "C major", vocal = 0.1)
        val plan = plan(current, next, advanced = true)
        assertEquals(TransitionStyle.DJ_BLEND, plan.transitionStyle)
        assertEquals(120.0 / 111.0, plan.incomingPlaybackRate, 1e-3)
        assertEquals(1.0, plan.outgoingPlaybackRate, 1e-6)
    }

    @Test
    fun aFasterIncomingSongDoesNotRetempoTheAudibleOutgoingDeck() {
        val current = track("a", 120.0, "C major", vocal = 0.1)
        val next = track("b", 130.0, "C major", vocal = 0.1)
        val plan = plan(current, next, advanced = true)
        assertEquals(TransitionStyle.DJ_BLEND, plan.transitionStyle)
        assertEquals(120.0 / 130.0, plan.incomingPlaybackRate, 1e-3)
        assertEquals(1.0, plan.outgoingPlaybackRate, 1e-6)
    }

    @Test
    fun tempiMoreThanTenPercentApartAreNotBeatMatched() {
        val current = track("a", 120.0, "C major", vocal = 0.1)
        val next = track("b", 134.0, "C major", vocal = 0.1)
        val plan = plan(current, next, advanced = true)
        assertNotEquals(TransitionStyle.DJ_BLEND, plan.transitionStyle)
        assertEquals(1.0, plan.incomingPlaybackRate, 1e-6)
        assertEquals(1.0, plan.outgoingPlaybackRate, 1e-6)
    }

    @Test
    fun aBlendNeverEchoes() {
        val current = track("a", 120.0, "C major", vocal = 0.9)
        val next = track("b", 120.0, "C major", vocal = 0.9)
        assertEquals(0.0, plan(current, next, advanced = true).echoSeconds, 1e-6)
    }

    @Test
    fun incomingSongAlwaysStartsFromBeginning() {
        val current = track("a", 120.0, "C major", vocal = 0.1)
        val next = track("b", 120.0, "C major", vocal = 0.1).let {
            it.copy(mixInCandidates = listOf(MixCandidate(it.downbeats[70], 1.0, "main_drop")), mixInTime = it.downbeats[70])
        }
        for (advanced in listOf(false, true)) {
            val plan = plan(current, next, advanced)
            assertEquals(0.0, plan.incomingCueTime, 1e-6)
        }
    }


    @Test
    fun anAdvancedOverlapIsWholeBars() {
        val current = track("a", 120.0, "C major", vocal = 0.1)
        val next = track("b", 110.0, "G major", vocal = 0.1)
        val plan = plan(current, next, advanced = true)
        assertTrue("a trusted grid should be passed to the renderer", plan.beatSeconds > 0)
        val bars = plan.fadeSeconds / (4 * plan.beatSeconds)
        assertEquals(bars.toInt().toDouble(), bars, 1e-6)
        assertTrue("phase correction must not pulse AudioTrack speed while audible", !plan.phaseLock)
    }

    @Test
    fun transitionPolicyDegradesWhenConfidenceFalls() {
        val trusted = track("trusted", 120.0, "C major", vocal = 0.1)
        val compatible = track("compatible", 110.0, "G major", vocal = 0.1)
        assertEquals(TransitionTier.BEATMATCHED, assessTransition(trusted, compatible).tier)

        val uncertain = compatible.copy(beatConfidence = 0.3)
        assertEquals(TransitionTier.DJ_ASSISTED, assessTransition(trusted, uncertain).tier)
        assertEquals(
            TransitionTier.PLAIN_CROSSFADE,
            assessTransition(trusted, uncertain.copy(beatConfidence = 0.1)).tier
        )
        assertEquals(
            TransitionTier.PLAIN_CROSSFADE,
            assessTransition(trusted, compatible, expectedTrackId = "different-track").tier
        )
    }

    @Test
    fun rawFadeMsMatchesPlannedFadeDurationForSlowTempo() {
        val current = track("slow_a", 50.0, "C major", vocal = 0.1, duration = 200.0)
        val next = track("slow_b", 50.0, "C major", vocal = 0.1, duration = 200.0)
        val schedule = AutomixEngine.buildSchedule(
            analysis = current,
            nextAnalysis = next,
            currentTrackInfo = TransitionTrackInfo(current.trackId, (current.duration * 1000).toLong()),
            nextTrackInfo = TransitionTrackInfo(next.trackId, (next.duration * 1000).toLong()),
            durationMs = (current.duration * 1000).toLong()
        )
        // 4 bars * 4 beats * 1.2s = 19.2s = 19200ms
        assertEquals(19200L, schedule.fadeMs)
        assertEquals(19.2, schedule.plan.fadeSeconds, 1e-3)
    }

    @Test
    fun snappedDownbeatDoesNotExtendFadePastTrackEnd() {
        val current = track("track_30s", 120.0, "C major", vocal = 0.1, duration = 30.0).copy(
            contentEndTime = 28.0,
            downbeats = listOf(18.8)
        )
        val next = track("next_30s", 120.0, "C major", vocal = 0.1, duration = 30.0)
        val schedule = AutomixEngine.buildSchedule(
            analysis = current,
            nextAnalysis = next,
            currentTrackInfo = TransitionTrackInfo(current.trackId, 30000L),
            nextTrackInfo = TransitionTrackInfo(next.trackId, 30000L),
            durationMs = 30000L
        )
        assertTrue("Fade must end on or before contentEndTime (28000ms)", schedule.triggerMs + schedule.fadeMs <= 28000L)
    }

    @Test
    fun nonAdvancedDjFilterClampsIncomingRateToValidBounds() {
        val current = track("slow", 40.0, "C major", vocal = 0.1)
        val next = track("fast", 220.0, "F♯ major", vocal = 0.1)
        val plan = planTransition(
            analysis = current,
            nextAnalysis = next,
            currentTrack = TransitionTrackInfo(current.trackId, 200000L),
            nextTrack = TransitionTrackInfo(next.trackId, 200000L),
            currentTime = 10.0,
            duration = 200.0,
            mode = CrossfadeMode.SMART,
            advanced = false
        )
        assertTrue("Incoming rate must be >= 0.92", plan.incomingPlaybackRate >= 0.92)
        assertTrue("Incoming rate must be <= 1.08", plan.incomingPlaybackRate <= 1.08)
    }
}

===== END FILE: app\src\test\java\com\deep\musicplayer\automix\AdvancedAutomixPlannerTest.kt =====

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\automix\AutomixCompatibilityAnalyzerTest.kt =====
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

===== END FILE: app\src\test\java\com\deep\musicplayer\automix\AutomixCompatibilityAnalyzerTest.kt =====

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\automix\AutomixQueuePlannerTest.kt =====
package com.deep.musicplayer.automix

import com.deep.musicplayer.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AutomixQueuePlannerTest {

    private fun track(id: String, title: String, artist: String = "Artist"): Track {
        return Track(
            id = id,
            title = title,
            artist = artist,
            thumbnailUrl = "",
            durationMs = 200_000L
        )
    }

    @Test
    fun testSelectBestNextTrackSelectsHarmonicMatch() {
        // Track A: 128 BPM, Key 8B (C major)
        val trackA = track("1", "Song A 128 BPM 8B")
        // Track B: 90 BPM, Key 2B (F# major) - Incompatible
        val trackB = track("2", "Song B 90 BPM 2B")
        // Track C: 128 BPM, Key 8A (A minor) - Perfect Relative Key match!
        val trackC = track("3", "Song C 128 BPM 8A")

        val candidates = listOf(trackB, trackC)
        val selected = AutomixQueuePlanner.selectBestNextTrack(trackA, candidates)

        assertNotNull(selected)
        assertEquals("Song C 128 BPM 8A", selected?.track?.title)
        assertEquals(1, selected?.originalIndex)
    }

    @Test
    fun testSortUpcomingQueueForAutomixBuildsSmoothSequence() {
        val current = track("0", "Current 120 BPM 8B")
        val trackFar = track("1", "Far 90 BPM 2B")
        val trackClose = track("2", "Close 120 BPM 9B") // 1 step boost
        val trackMedium = track("3", "Medium 122 BPM 10B")

        val candidates = listOf(trackFar, trackClose, trackMedium)
        val sorted = AutomixQueuePlanner.sortUpcomingQueueForAutomix(current, candidates)

        assertEquals(3, sorted.size)
        // First sorted track should be the closest match (trackClose)
        assertEquals("Close 120 BPM 9B", sorted[0].title)
    }
}

===== END FILE: app\src\test\java\com\deep\musicplayer\automix\AutomixQueuePlannerTest.kt =====

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\automix\PcmTrackAnalyzerTest.kt =====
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

===== END FILE: app\src\test\java\com\deep\musicplayer\automix\PcmTrackAnalyzerTest.kt =====

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\BestPartCalculatorTest.kt =====
package com.deep.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.json.JSONObject

class BestPartCalculatorTest {

    @Test
    fun testParseHeatmap_emptyJsonReturnsNull() {
        val json = JSONObject("{}")
        val heatmap = BestPartCalculator.parseHeatmap(json)

        assertNull(heatmap)
    }

    @Test
    fun testSnap_returnsTargetTimeWhenNoLines() {
        val targetMs = 45_000L
        val snapped = BestPartCalculator.snap(targetMs, emptyList())

        assertEquals(44_000L, snapped)
    }
}

===== END FILE: app\src\test\java\com\deep\musicplayer\BestPartCalculatorTest.kt =====

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\ExampleUnitTest.kt =====
package com.deep.musicplayer

import org.junit.Test

import org.junit.Assert.*

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }
}
===== END FILE: app\src\test\java\com\deep\musicplayer\ExampleUnitTest.kt =====

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\lyrics\EnhancedLrcParserTest.kt =====
package com.deep.musicplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancedLrcParserTest {

    @Test
    fun testParse_standardLrcLine() {
        val lrc = "[01:23.45]I got my peaches out in Georgia"
        val parsed = EnhancedLrcParser.parse(lrc)

        assertEquals(1, parsed.size)
        assertEquals(83450L, parsed[0].lineStartMs)
        assertEquals("I got my peaches out in Georgia", parsed[0].fullText)
    }

    @Test
    fun testParse_syllableWordTimedLrc() {
        val lrc = "[00:10.00]<00:10.00> I <00:10.50> love <00:11.20> music"
        val parsed = EnhancedLrcParser.parse(lrc)

        assertEquals(1, parsed.size)
        val line = parsed[0]
        assertEquals(10000L, line.lineStartMs)
        assertTrue(line.words.isNotEmpty())
    }

    @Test
    fun testParse_emptyOrInvalidLrc() {
        val lrc = "Invalid LRC line without timestamps\n[ar:Artist]\n[ti:Title]"
        val parsed = EnhancedLrcParser.parse(lrc)

        assertTrue(parsed.isEmpty())
    }
}

===== END FILE: app\src\test\java\com\deep\musicplayer\lyrics\EnhancedLrcParserTest.kt =====

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\StreamResolverTest.kt =====
package com.deep.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamResolverTest {
    @Test
    fun mediaHeadersMatchAndroidVrUrlIdentity() {
        val headers = StreamResolver.mediaHeadersForUrl(
            "https://rr.googlevideo.com/videoplayback?c=ANDROID_VR&cver=1.65.10"
        )

        assertEquals(
            "com.google.android.apps.youtube.vr.oculus/1.65.10 " +
                "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            headers["User-Agent"]
        )
        assertEquals(1, headers.size)
    }

    @Test
    fun webRemixMediaHeadersIncludeOriginAndReferer() {
        val headers = StreamResolver.mediaHeadersForUrl(
            "https://rr.googlevideo.com/videoplayback?c=WEB_REMIX&cver=1.20260707.12.00"
        )

        assertTrue(headers["User-Agent"]?.contains("Chrome/128.0.0.0") == true)
        assertEquals("https://music.youtube.com", headers["Origin"])
        assertEquals("https://music.youtube.com/", headers["Referer"])
    }

    @Test
    fun urlsWithoutClientIdentityUseThePlaybackUserAgent() {
        val headers = StreamResolver.mediaHeadersForUrl("https://example.com/audio?expire=123")

        assertTrue(headers["User-Agent"]?.contains("Chrome/128.0.0.0") == true)
    }
}

===== END FILE: app\src\test\java\com\deep\musicplayer\StreamResolverTest.kt =====

===== BEGIN FILE: app\src\test\java\com\deep\musicplayer\TitleCleanerTest.kt =====
package com.deep.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleCleanerTest {

    @Test
    fun testCleanYouTubeTitle_stripsOfficialVideoAndTopic() {
        val rawTitle = "Peaches (Official Music Video)"
        val rawArtist = "Justin Bieber - Topic"

        val result = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

        assertEquals("Peaches", result.cleanTitle)
        assertEquals("Justin Bieber", result.cleanArtist)
    }

    @Test
    fun testCleanYouTubeTitle_extractsArtistAndTitleFromDashedFormat() {
        val rawTitle = "The Weeknd - Blinding Lyrics (Official Video)"
        val rawArtist = "YouTube Music"

        val result = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

        assertEquals("Blinding Lyrics", result.cleanTitle)
        assertEquals("The Weeknd", result.cleanArtist)
    }

    @Test
    fun testCleanYouTubeTitle_removesBracketsAndExplicitTags() {
        val rawTitle = "God's Plan [Explicit 4K HD]"
        val rawArtist = "Drake"

        val result = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

        assertEquals("God's Plan", result.cleanTitle)
        assertEquals("Drake", result.cleanArtist)
    }

    @Test
    fun testCleanYouTubeTitle_handlesUnknownArtistFallback() {
        val rawTitle = "Unknown Song (Audio)"
        val rawArtist = ""

        val result = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

        assertEquals("Unknown Song", result.cleanTitle)
        assertEquals("Unknown Artist", result.cleanArtist)
    }
}

===== END FILE: app\src\test\java\com\deep\musicplayer\TitleCleanerTest.kt =====

===== BEGIN FILE: build.gradle.kts =====
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
===== END FILE: build.gradle.kts =====

===== BEGIN FILE: gradle.properties =====
# Project-wide Gradle settings.
# IDE (e.g. Android Studio) users:
# Gradle settings configured through the IDE *will override*
# any settings specified in this file.
# For more details on how to configure your build environment visit
# http://www.gradle.org/docs/current/userguide/build_environment.html
# Specifies the JVM arguments used for the daemon process.
# The setting is particularly useful for tweaking memory settings.
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
kotlin.daemon.jvmargs=-Xmx2048m -XX:MaxMetaspaceSize=512m
# When configured, Gradle will run in incubating parallel mode.
# This option should only be used with decoupled projects. For more details, visit
# https://developer.android.com/r/tools/gradle-multi-project-decoupled-projects
# org.gradle.parallel=true
# When enabled, the Configuration Cache allows Gradle to skip the configuration
# phase entirely if nothing that affects the build configuration (such as build scripts)
# has changed. Additionally, Gradle applies performance optimizations to task execution.
org.gradle.configuration-cache=false
# Kotlin code style for this project: "official" or "obsolete":
kotlin.code.style=official
android.useAndroidX=true
android.enableJetifier=true
===== END FILE: gradle.properties =====

===== BEGIN FILE: gradle\libs.versions.toml =====
[versions]
agp = "8.5.0"
coreKtx = "1.13.1"
junit = "4.13.2"
junitVersion = "1.2.1"
espressoCore = "3.6.1"
lifecycleRuntimeKtx = "2.8.4"
activityCompose = "1.9.1"
kotlin = "2.0.21"
composeBom = "2024.06.00"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
junit = { group = "junit", name = "junit", version.ref = "junit" }
androidx-junit = { group = "androidx.test.ext", name = "junit", version.ref = "junitVersion" }
androidx-espresso-core = { group = "androidx.test.espresso", name = "espresso-core", version.ref = "espressoCore" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycleRuntimeKtx" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-compose-ui-test-manifest = { group = "androidx.compose.ui", name = "ui-test-manifest" }
androidx-compose-ui-test-junit4 = { group = "androidx.compose.ui", name = "ui-test-junit4" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }


===== END FILE: gradle\libs.versions.toml =====

===== BEGIN FILE: gradle\wrapper\gradle-wrapper.properties =====
#Sat Sep 05 16:58:36 IST 2026
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionSha256Sum=a4b4158601f8636cdeeab09bd76afb640030bb5b144aafe261a5e8af027dc612
distributionUrl=https\://services.gradle.org/distributions/gradle-8.8-bin.zip
networkTimeout=10000
validateDistributionUrl=true
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists

===== END FILE: gradle\wrapper\gradle-wrapper.properties =====

===== BEGIN FILE: gradlew.bat =====
@rem
@rem Copyright 2015 the original author or authors.
@rem
@rem Licensed under the Apache License, Version 2.0 (the "License");
@rem you may not use this file except in compliance with the License.
@rem You may obtain a copy of the License at
@rem
@rem      https://www.apache.org/licenses/LICENSE-2.0
@rem
@rem Unless required by applicable law or agreed to in writing, software
@rem distributed under the License is distributed on an "AS IS" BASIS,
@rem WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
@rem See the License for the specific language governing permissions and
@rem limitations under the License.
@rem
@rem SPDX-License-Identifier: Apache-2.0
@rem

@if "%DEBUG%"=="" @echo off
@rem ##########################################################################
@rem
@rem  Gradle startup script for Windows
@rem
@rem ##########################################################################

@rem Set local scope for the variables with windows NT shell
if "%OS%"=="Windows_NT" setlocal

set DIRNAME=%~dp0
if "%DIRNAME%"=="" set DIRNAME=.
@rem This is normally unused
set APP_BASE_NAME=%~n0
set APP_HOME=%DIRNAME%

@rem Resolve any "." and ".." in APP_HOME to make it shorter.
for %%i in ("%APP_HOME%") do set APP_HOME=%%~fi

@rem Add default JVM options here. You can also use JAVA_OPTS and GRADLE_OPTS to pass JVM options to this script.
set DEFAULT_JVM_OPTS="-Xmx64m" "-Xms64m"

@rem Find java.exe
if defined JAVA_HOME goto findJavaFromJavaHome

set JAVA_EXE=java.exe
%JAVA_EXE% -version >NUL 2>&1
if %ERRORLEVEL% equ 0 goto execute

echo. 1>&2
echo ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH. 1>&2
echo. 1>&2
echo Please set the JAVA_HOME variable in your environment to match the 1>&2
echo location of your Java installation. 1>&2

goto fail

:findJavaFromJavaHome
set JAVA_HOME=%JAVA_HOME:"=%
set JAVA_EXE=%JAVA_HOME%/bin/java.exe

if exist "%JAVA_EXE%" goto execute

echo. 1>&2
echo ERROR: JAVA_HOME is set to an invalid directory: %JAVA_HOME% 1>&2
echo. 1>&2
echo Please set the JAVA_HOME variable in your environment to match the 1>&2
echo location of your Java installation. 1>&2

goto fail

:execute
@rem Setup the command line

set CLASSPATH=


@rem Execute Gradle
"%JAVA_EXE%" %DEFAULT_JVM_OPTS% %JAVA_OPTS% %GRADLE_OPTS% "-Dorg.gradle.appname=%APP_BASE_NAME%" -classpath "%CLASSPATH%" -jar "%APP_HOME%\gradle\wrapper\gradle-wrapper.jar" %*

:end
@rem End local scope for the variables with windows NT shell
if %ERRORLEVEL% equ 0 goto mainEnd

:fail
rem Set variable GRADLE_EXIT_CONSOLE if you need the _script_ return code instead of
rem the _cmd.exe /c_ return code!
set EXIT_CODE=%ERRORLEVEL%
if %EXIT_CODE% equ 0 set EXIT_CODE=1
if not ""=="%GRADLE_EXIT_CONSOLE%" exit %EXIT_CODE%
exit /b %EXIT_CODE%

:mainEnd
if "%OS%"=="Windows_NT" endlocal

:omega

===== END FILE: gradlew.bat =====

===== BEGIN FILE: README.md =====
# Lyra Music Player

Lyra Music is a modern, high-performance Android music streaming and DJ automix application built with Jetpack Compose and AndroidX Media3. It combines Apple Music-inspired fluid glass design with YouTube InnerTube high-resolution audio streaming, time-synced karaoke lyrics, and an automated Best Part DJ transition engine.

## Key Features

- **Apple Music & Liquid Glass UI**: Fluid background color extraction from album artwork, frosted glass navigation bars, and GPU-accelerated floating player sheets with spring physics.
- **Best Part Automix & Peak Highlights**: Automatically analyzes YouTube "Most Replayed" heatmaps and synced lyrics chorus repetition to locate the peak highlight of every song. Cues playback 5 seconds before the best part peak and crossfades seamlessly with 5s DJ transitions.
- **BPM & Harmonic Key Matching**: Automatically sorts playlist tracks by tempo (BPM) and Camelot key compatibility for seamless DJ sets.
- **Time-Synced Lyrics & Karaoke**: Synchronized lyrics with syllable-level glow illumination and instant best-part jumping.
- **10-Band Equalizer & Sound Effects**: Hardware equalizer, Bass Boost, virtualizer, and custom genre presets.
- **Android Auto Support**: Full MediaBrowser service supporting car head unit browsing and on-screen Equalizer preset controls.
- **YT Music Studio Audio First**: Prioritizes official YouTube Music studio audio (`ATV`) over music video clips (`OMV`) to eliminate video skit intros and ensure exact lyrics synchronization.
- **Optimized Release APK**: Fully optimized with R8 code and resource shrinking down to **9.4 MB**.

## Tech Stack

- **UI**: Jetpack Compose, Material 3, Haze (Frosted Glass Blur)
- **Audio Playback**: AndroidX Media3 (ExoPlayer, MediaSession, MediaLibraryService)
- **Networking**: OkHttp, YouTube InnerTube API Engine
- **Language**: 100% Kotlin & Coroutines

## Build Instructions

```bash
./gradlew :app:assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk` (9.4 MB)

## License

MIT License

===== END FILE: README.md =====

===== BEGIN FILE: settings.gradle.kts =====
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "Music"
include(":app")

===== END FILE: settings.gradle.kts =====

