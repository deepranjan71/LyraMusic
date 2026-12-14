package com.deep.musicplayer.automix

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round

data class AutomixMatchScore(
    val totalScore: Double,
    val bpmScore: Double,
    val keyScore: Double,
    val vocalScore: Double,
    val reasons: List<String>
)

object AutomixCompatibilityAnalyzer {

    class BpmMatch(val target: Double, val score: Double, val rate: Double)

    private val targets = listOf(
        1.0 to 1.00, 0.5 to 0.95, 2.0 to 0.95,
        1.5 to 0.85, 2.0 / 3 to 0.85,
        4.0 / 3 to 0.80, 0.75 to 0.80
    )

    private val pts = listOf(
        0.0 to 0.0, 0.01 to 0.0, 0.03 to 0.05, 0.05 to 0.12,
        0.08 to 0.25, 0.12 to 0.40, 0.20 to 0.60
    )

    /** Piecewise-linear penalty (no cliffs between buckets). */
    fun penalty(d: Double): Double {
        if (d >= pts.last().first) return (2.5 * d).coerceIn(0.6, 0.9)
        for (i in 1 until pts.size) if (d <= pts[i].first) {
            val (x0, y0) = pts[i - 1]; val (x1, y1) = pts[i]
            return y0 + (y1 - y0) * (d - x0) / (x1 - x0)
        }
        return 0.9
    }

    /** Picks the target ratio with the best FINAL score (not just the smallest deviation). */
    fun bpmMatch(bpmA: Double, bpmB: Double): BpmMatch {
        if (bpmA <= 0.0 || bpmB <= 0.0 || !bpmA.isFinite() || !bpmB.isFinite()) {
            return BpmMatch(1.0, 0.50, 1.0)
        }
        val r = bpmB / bpmA
        var best: BpmMatch? = null
        for ((t, base) in targets) {
            val s = (base - penalty(abs(r / t - 1.0))).coerceIn(0.10, 1.0)
            if (best == null || s > best.score) best = BpmMatch(t, s, rate = t / r)
        }
        return best ?: BpmMatch(1.0, 0.50, 1.0)
    }

    fun calculateBpmScore(bpmA: Double, bpmB: Double, reasons: MutableList<String>? = null): Double {
        val match = bpmMatch(bpmA, bpmB)
        if (reasons != null) {
            val dev = abs(bpmB / bpmA / match.target - 1.0)
            val diffPercent = round(dev * 100).toInt()
            reasons.add("BPM match (${match.target}x, $diffPercent% diff)")
        }
        return match.score
    }

    private val camelot = Regex("^(\\d{1,2})([ABab])$")
    private fun parse(k: String?) = k?.trim()?.let { camelot.matchEntire(it) }
        ?.let { it.groupValues[1].toInt() to it.groupValues[2].uppercase() }

    fun calculateKeyScore(a: String?, b: String?, reasons: MutableList<String>? = null): Double {
        val code1 = toCamelotCode(a)
        val code2 = toCamelotCode(b)
        val (n1, l1) = parse(code1) ?: run {
            reasons?.add("Unknown key signature")
            return 0.60
        }
        val (n2, l2) = parse(code2) ?: run {
            reasons?.add("Unknown key signature")
            return 0.60
        }
        val fwd = ((n2 - n1) % 12 + 12) % 12
        val step = min(fwd, 12 - fwd)
        val same = l1 == l2
        val score = when {
            step == 0 -> {
                reasons?.add("Perfect Key Match ($code1)")
                1.00                    // exact or relative major/minor
            }
            same && fwd == 1 -> {
                reasons?.add("Energy Boost Key Transition ($code1 ➔ $code2)")
                0.95             // energy boost
            }
            same && fwd == 11 -> {
                reasons?.add("Energy Drop Key Transition ($code1 ➔ $code2)")
                0.90            // energy drop
            }
            step == 1 -> {
                reasons?.add("Harmonic Diagonal Key Transition ($code1 ↔ $code2)")
                0.85                    // diagonal mode shift
            }
            same && fwd == 2 -> {
                reasons?.add("2-Step Energy Boost ($code1 ➔ $code2)")
                0.75             // +2 "energy boost" trick
            }
            step == 2 -> 0.70
            same && fwd == 7 -> {
                reasons?.add("1-Semitone Modulation ($code1 ➔ $code2)")
                0.65             // semitone up
            }
            else -> {
                reasons?.add("Key shift ($code1 ➔ $code2)")
                (0.55 - 0.05 * (step - 3)).coerceAtLeast(0.30)
            }
        }
        return score
    }

    fun calculateVocalScore(v1: Double, v2: Double, reasons: MutableList<String>? = null): Double {
        return if (v1 > 0.5 && v2 > 0.5) {
            reasons?.add("Both tracks have high vocal activity")
            0.70
        } else {
            1.00
        }
    }

    /** Weighted geometric mean: one terrible factor drags the whole score down. */
    fun scoreTransition(current: TrackAnalysis, candidate: TrackAnalysis): AutomixMatchScore {
        val reasons = mutableListOf<String>()
        val s = calculateBpmScore(current.bpm, candidate.bpm, reasons)
        val k = calculateKeyScore(current.key, candidate.key, reasons)
        val v = calculateVocalScore(current.vocalProbability, candidate.vocalProbability, reasons)
        val total = (s.pow(0.50) * k.pow(0.35) * v.pow(0.15)).coerceIn(0.0, 1.0)
        return AutomixMatchScore(
            totalScore = total,
            bpmScore = s,
            keyScore = k,
            vocalScore = v,
            reasons = reasons
        )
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

    fun toCamelotCode(key: String?): String? {
        if (key.isNullOrBlank()) return null
        val trimmed = key.trim()
        if (trimmed.matches(Regex("^(1[0-2]|[1-9])[ABab]$"))) {
            return trimmed.uppercase()
        }
        return CAMELOT_MAP[trimmed.lowercase()]
    }
}
