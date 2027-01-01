package com.deep.musicplayer.automix

import com.deep.musicplayer.SettingsManager
import kotlin.math.abs
import kotlin.math.min

enum class TransitionTier {
    BEATMATCHED,
    DJ_ASSISTED,
    PLAIN_CROSSFADE
}

data class TransitionPolicyVerdict(
    val tier: TransitionTier,
    val reasons: List<String>
)

private const val MIN_ANALYSIS_BPM = 40.0
private const val MAX_ANALYSIS_BPM = 220.0
private const val MIN_DJ_CONFIDENCE = 0.2
private const val MIN_BEATMATCH_CONFIDENCE = 0.55
private const val MAX_BEATMATCH_DEVIATION = 0.10

fun assessTransition(
    analysis: TrackAnalysis,
    nextAnalysis: TrackAnalysis,
    expectedTrackId: String? = null,
    expectedNextTrackId: String? = null
): TransitionPolicyVerdict {
    val reasons = mutableListOf<String>()
    val analyses = listOf(analysis, nextAnalysis)

    if (analyses.any { it.status != TrackAnalysis.STATUS_READY }) {
        reasons += "Track analysis is incomplete"
        return TransitionPolicyVerdict(TransitionTier.PLAIN_CROSSFADE, reasons)
    }

    if ((expectedTrackId != null && analysis.trackId != expectedTrackId) ||
        (expectedNextTrackId != null && nextAnalysis.trackId != expectedNextTrackId)
    ) {
        reasons += "Analysis belongs to a different track"
        return TransitionPolicyVerdict(TransitionTier.PLAIN_CROSSFADE, reasons)
    }

    if (analyses.any {
            !it.bpm.isFinite() || it.bpm !in MIN_ANALYSIS_BPM..MAX_ANALYSIS_BPM ||
                !it.beatInterval.isFinite() ||
                it.beatInterval !in (60.0 / MAX_ANALYSIS_BPM)..(60.0 / MIN_ANALYSIS_BPM) ||
                abs(60.0 / it.beatInterval - it.bpm) > 1.0
        }
    ) {
        reasons += "A usable tempo estimate is unavailable"
        return TransitionPolicyVerdict(TransitionTier.PLAIN_CROSSFADE, reasons)
    }

    if (analyses.any { !it.beatConfidence.isFinite() || it.beatConfidence < MIN_DJ_CONFIDENCE }) {
        reasons += "Beat-grid confidence is too low"
        return TransitionPolicyVerdict(TransitionTier.PLAIN_CROSSFADE, reasons)
    }

    val bpmMatch = AutomixCompatibilityAnalyzer.bpmMatch(analysis.bpm, nextAnalysis.bpm)
    val tempoCompatible = abs(bpmMatch.rate - 1.0) <= MAX_BEATMATCH_DEVIATION
    val trustedKeys = analyses.all {
        it.key.isNotBlank() && it.keyConfidence.isFinite() &&
            it.keyConfidence >= MIN_BEATMATCH_CONFIDENCE
    }
    val compatibleKeys = trustedKeys && isKeyCompatible(analysis.key, nextAnalysis.key)
    val trustedBeats = analyses.all { it.beatConfidence >= MIN_BEATMATCH_CONFIDENCE }
    val vocalClash = analysis.vocalProbability > 0.5 && nextAnalysis.vocalProbability > 0.5

    if (trustedBeats && compatibleKeys && !vocalClash && tempoCompatible) {
        return TransitionPolicyVerdict(TransitionTier.BEATMATCHED, emptyList())
    }

    if (!trustedBeats) reasons += "Beat-grid confidence only supports assisted mixing"
    if (!compatibleKeys) reasons += "Harmonic compatibility is unknown or weak"
    if (vocalClash) reasons += "Both tracks have high vocal activity"
    if (!tempoCompatible) reasons += "Tempo difference is too large to beat-match safely"
    return TransitionPolicyVerdict(TransitionTier.DJ_ASSISTED, reasons)
}

fun planTransition(
    analysis: TrackAnalysis,
    nextAnalysis: TrackAnalysis,
    currentTrack: TransitionTrackInfo,
    nextTrack: TransitionTrackInfo,
    currentTime: Double,
    duration: Double,
    mode: CrossfadeMode = CrossfadeMode.SMART,
    advanced: Boolean = false
): TransitionPlan {
    val incomingCueTime = 0.0
    val beatSec = if (analysis.beatInterval > 0) analysis.beatInterval else (60.0 / analysis.bpm)

    if (!advanced) {
        val tempoDiff = abs(analysis.bpm - nextAnalysis.bpm) / analysis.bpm
        val style = if (tempoDiff <= 0.08 && isKeyCompatible(analysis.key, nextAnalysis.key)) {
            TransitionStyle.DJ_BLEND
        } else {
            TransitionStyle.DJ_FILTER
        }

        val requestedIncomingRate = if (style == TransitionStyle.DJ_BLEND) {
            (analysis.bpm / nextAnalysis.bpm).coerceIn(0.92, 1.08)
        } else if (nextAnalysis.bpm > analysis.bpm) {
            (analysis.bpm / nextAnalysis.bpm).coerceIn(0.92, 1.08)
        } else {
            1.0
        }
        val incomingRate = requestedIncomingRate.coerceIn(0.92, 1.08)

        return TransitionPlan(
            transitionStyle = style,
            filterVariant = FilterTransitionVariant.SWEEP,
            incomingPlaybackRate = incomingRate,
            outgoingPlaybackRate = 1.0,
            fadeSeconds = 8.0,
            echoSeconds = 0.0,
            vocalOverlap = (analysis.vocalProbability + nextAnalysis.vocalProbability) / 2.0,
            transitionEnd = analysis.contentEndTime,
            incomingCueTime = incomingCueTime,
            beatSeconds = beatSec,
            phaseLock = false,
            fadeCurve = FadeCurve.EASE_IN_OUT
        )
    }

    val planner = AdvancedAutomixPlanner(SettingsManager.crossfadeDurationSec.toDouble())
    return planner.plan(analysis, 1.0, nextAnalysis, 0.0)
}

class AdvancedAutomixPlanner(private val userMinFadeSec: Double = SettingsManager.crossfadeDurationSec.toDouble()) {

    private val steps = intArrayOf(2, 4, 8, 16, 32)
    private fun floorStep(x: Int) = steps.lastOrNull { it <= x } ?: 0
    private fun ceilStep(x: Double) = steps.firstOrNull { it >= x } ?: steps.last()

    /**
     * @param aSpeed current playback speed of the outgoing track
     * @param notBeforeSec earliest outgoing position allowed for the trigger
     */
    fun plan(a: TrackAnalysis, aSpeed: Double, b: TrackAnalysis, notBeforeSec: Double): TransitionPlan {
        val m = AutomixCompatibilityAnalyzer.bpmMatch(a.bpm * aSpeed, b.bpm)
        val score = AutomixCompatibilityAnalyzer.scoreTransition(a, b).totalScore
        val bar = if (a.beatInterval > 0) (a.beatInterval * 4.0) / aSpeed else (240.0 / (a.bpm * aSpeed))
        val keysMatch = isKeyCompatible(a.key, b.key)
        val bothSung = a.vocalProbability > 0.5 && b.vocalProbability > 0.5
        val tempoCompatible = abs(m.rate - 1.0) <= 0.0815

        val canBeatmatch = tempoCompatible && keysMatch && !bothSung &&
            a.downbeats.isNotEmpty() && b.downbeats.isNotEmpty()

        if (canBeatmatch) {
            val poly = listOf(1.0, 0.5, 2.0).none { abs(m.target - it) < 1e-6 }
            val wanted = if (score > 0.85) 16 else if (score > 0.70) 8 else 4
            var bars = maxOf(wanted, ceilStep(userMinFadeSec / bar))     // user setting, snapped UP to bars
            val cap = minOf(
                32,
                (min(a.duration, b.duration) / 2 / bar).toInt()   // half of BOTH songs
            )
            bars = min(bars, floorStep(cap))
            if (poly) bars = min(bars, 2)                                // 3:2 ratios realign rarely

            while (bars >= 2) {
                val fade = bars * bar
                val trig = findTrigger(a, fade, notBeforeSec)
                if (trig != null) {
                    val clash = a.vocalProbability > 0.5 && b.vocalProbability > 0.5
                    if (clash && bars > 4) { bars = 4; continue }        // vocals collide: keep it short
                    return TransitionPlan(
                        transitionStyle = TransitionStyle.DJ_BLEND,
                        filterVariant = FilterTransitionVariant.SWEEP,
                        incomingPlaybackRate = m.rate,
                        outgoingPlaybackRate = 1.0,
                        fadeSeconds = fade,
                        echoSeconds = 0.0,
                        vocalOverlap = (a.vocalProbability + b.vocalProbability) / 2.0,
                        transitionEnd = trig + fade,
                        incomingCueTime = 0.0,
                        beatSeconds = bar,
                        phaseLock = false,
                        fadeCurve = FadeCurve.EASE_IN_OUT
                    )
                }
                bars /= 2
            }
        }
        // Fallback: DJ filter crossfade.
        val filterVariant = when {
            bothSung -> FilterTransitionVariant.SWEEP
            else -> {
                val hash = (a.trackId + b.trackId).hashCode() and 0x7fffffff
                val variants = FilterTransitionVariant.entries
                variants[hash % variants.size]
            }
        }
        val isInstrumentalExit = a.vocalProbability < 0.2
        val echoSec = if (filterVariant == FilterTransitionVariant.ECHO_RIDE && isInstrumentalExit) {
            bar
        } else {
            0.0
        }

        val fade = min(6.0, min(a.duration, b.duration) / 2)
        return TransitionPlan(
            transitionStyle = TransitionStyle.DJ_FILTER,
            filterVariant = filterVariant,
            incomingPlaybackRate = 1.0,
            outgoingPlaybackRate = 1.0,
            fadeSeconds = fade,
            echoSeconds = echoSec,
            vocalOverlap = (a.vocalProbability + b.vocalProbability) / 2.0,
            transitionEnd = a.contentEndTime,
            incomingCueTime = 0.0,
            beatSeconds = bar,
            phaseLock = false,
            fadeCurve = FadeCurve.EASE_IN_OUT
        )
    }

    /** Last downbeat that leaves room for the fade; prefers a 4-bar phrase boundary. */
    private fun findTrigger(a: TrackAnalysis, fadeSec: Double, notBefore: Double): Double? {
        val base = a.downbeats.indexOfFirst { it >= a.audibleStartTime - 1e-3 }.coerceAtLeast(0)
        val ok = a.downbeats.indices.filter {
            a.downbeats[it] >= notBefore && a.downbeats[it] + fadeSec <= a.contentEndTime + 0.05
        }
        return (ok.lastOrNull { (it - base) % 4 == 0 } ?: ok.lastOrNull())?.let { a.downbeats[it] }
    }
}

private val CAMELOT_MAP = mapOf(
    "c major" to "8B", "a minor" to "8A",
    "g major" to "9B", "e minor" to "9A",
    "d major" to "10B", "b minor" to "10A",
    "a major" to "11B", "f♯ minor" to "11A", "f# minor" to "11A",
    "e major" to "12B", "c♯ minor" to "12A", "c# minor" to "12A",
    "b major" to "1B", "g♯ minor" to "1A", "g# minor" to "1A",
    "f♯ major" to "2B", "f# major" to "2B", "d♯ minor" to "2A", "d# minor" to "2A",
    "d♭ major" to "3B", "db major" to "3B", "c♯ major" to "3B", "b♭ minor" to "3A", "bb minor" to "3A",
    "a♭ major" to "4B", "ab major" to "4B", "f minor" to "4A",
    "e♭ major" to "5B", "eb major" to "5B", "c minor" to "5A",
    "b♭ major" to "6B", "bb major" to "6B", "g minor" to "6A",
    "f major" to "7B", "d minor" to "7A"
)

private fun isKeyCompatible(key1: String, key2: String): Boolean {
    if (key1.equals(key2, ignoreCase = true)) return true
    val k1 = key1.trim().lowercase()
    val k2 = key2.trim().lowercase()

    val code1 = CAMELOT_MAP[k1] ?: return false
    val code2 = CAMELOT_MAP[k2] ?: return false

    if (code1 == code2) return true

    val num1 = code1.dropLast(1).toIntOrNull() ?: return false
    val letter1 = code1.last()
    val num2 = code2.dropLast(1).toIntOrNull() ?: return false
    val letter2 = code2.last()

    if (num1 == num2 && letter1 != letter2) return true

    if (letter1 == letter2) {
        val diff = abs(num1 - num2)
        if (diff == 1 || diff == 11) return true
    }

    return false
}
