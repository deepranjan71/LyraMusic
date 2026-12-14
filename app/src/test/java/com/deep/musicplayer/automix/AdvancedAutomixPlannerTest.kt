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
