package com.deep.musicplayer.automix

enum class TransitionStyle {
    EQUAL_POWER,
    DJ_BLEND,
    DJ_FILTER
}

enum class FilterTransitionVariant {
    SWEEP,
    ECHO_RIDE,
    PASS_THROUGH,
    LOW_PASS,
    HIGH_PASS,
    BAND_PASS;

    companion object {
        val entries: List<FilterTransitionVariant> = values().toList()
    }
}

enum class CrossfadeMode {
    SMART,
    MANUAL,
    OFF
}

data class EnergySample(
    val time: Double,
    val energy: Double
)

data class MixCandidate(
    val time: Double,
    val weight: Double,
    val type: String
)

data class TransitionTrackInfo(
    val trackId: String,
    val durationMs: Long
)

data class TrackAnalysis(
    val status: String = STATUS_READY,
    val trackId: String,
    val duration: Double,
    val bpm: Double = 120.0,
    val beatInterval: Double = 60.0 / bpm,
    val beatConfidence: Double = 0.9,
    val downbeats: List<Double> = emptyList(),
    val phraseBoundaries: List<Double> = emptyList(),
    val firstBeat: Double = 0.5,
    val key: String = "C major",
    val keyConfidence: Double = 0.9,
    val audibleStartTime: Double = 0.5,
    val contentEndTime: Double = duration - 2.0,
    val mixInTime: Double = 0.5,
    val mixInCandidates: List<MixCandidate> = emptyList(),
    val energyCurve: List<EnergySample> = emptyList(),
    val vocalProbability: Double = 0.0,
    val vocalActivityMask: List<Double> = emptyList()
) {
    companion object {
        const val STATUS_READY = "READY"
        const val STATUS_PENDING = "PENDING"
    }
}

fun TrackAnalysis.trusted(): Boolean =
    status == TrackAnalysis.STATUS_READY && beatConfidence >= 0.5 && keyConfidence >= 0.5

data class TransitionPlan(
    val transitionStyle: TransitionStyle,
    val filterVariant: FilterTransitionVariant = FilterTransitionVariant.SWEEP,
    val incomingPlaybackRate: Double = 1.0,
    val outgoingPlaybackRate: Double = 1.0,
    val fadeSeconds: Double = 8.0,
    val echoSeconds: Double = 0.0,
    val vocalOverlap: Double = 0.0,
    val transitionEnd: Double = 0.0,
    val incomingCueTime: Double = 0.0,
    val beatSeconds: Double = 0.5,
    val phaseLock: Boolean = false,
    val fadeCurve: FadeCurve = FadeCurve.EASE_IN_OUT
)

fun echoTailSeconds(echoSeconds: Double): Double {
    return if (echoSeconds > 0) echoSeconds * 4.0 else 0.0
}

/** Volume / rate envelope curve for a crossfade. */
enum class FadeCurve {
    LINEAR,
    EASE_IN_OUT,
}

/**
 * Smoothstep ease-in-out. Zero derivative at both endpoints, so a volume or
 * rate driven by it starts and stops without a corner (no audible click or
 * pitch tap at the fade boundaries).
 */
fun easeInOut(t: Double): Double {
    val x = t.coerceIn(0.0, 1.0)
    return x * x * (3.0 - 2.0 * x)
}
