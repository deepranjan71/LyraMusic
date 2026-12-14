package com.deep.musicplayer.automix

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.LinkedHashMap
import java.util.Locale
import kotlin.math.abs

object AnalysisCache {
    private const val PREFS_NAME = "automix_analysis"
    // v2: tempo analysis now has fine resolution; drop old coarse cached results
    private const val PREFS_KEY = "track_analyses_v2"
    private const val MAX_ENTRIES = 40
    private val gson = Gson()
    private val analyses = LinkedHashMap<String, TrackAnalysis>(16, 0.75f, true)
    private var preferences: SharedPreferences? = null

    var updateTrigger by mutableIntStateOf(0)
        private set

    @Synchronized
    fun init(context: Context) {
        if (preferences != null) return
        preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = preferences?.getString(PREFS_KEY, null) ?: return
        runCatching {
            val type = object : TypeToken<Map<String, TrackAnalysis>>() {}.type
            analyses.putAll(gson.fromJson<Map<String, TrackAnalysis>>(saved, type).orEmpty())
            while (analyses.size > MAX_ENTRIES) analyses.remove(analyses.keys.first())
        }.onFailure {
            Log.w("AnalysisCache", "Could not restore saved track analyses", it)
        }
    }

    @Synchronized
    fun get(id: String): TrackAnalysis? {
        @Suppress("UNUSED_VARIABLE")
        val trigger = updateTrigger
        return analyses[id]
    }

    @Synchronized
    fun put(id: String, analysis: TrackAnalysis) {
        if (analysis.status != TrackAnalysis.STATUS_READY) return
        analyses[id] = analysis
        while (analyses.size > MAX_ENTRIES) analyses.remove(analyses.keys.first())
        updateTrigger++
        preferences?.edit()?.putString(PREFS_KEY, gson.toJson(analyses))?.apply()
    }
}

data class AutomixSchedule(
    val plan: TransitionPlan,
    val fadeMs: Long,
    val triggerMs: Long,
    val startCueMs: Long
)

object AutomixEngine {
    private const val TAG = "AutomixEngine"
    const val LEAD_MS = 250L

    fun analyzeTrack(track: Track?): TrackAnalysis {
        if (track == null) {
            return TrackAnalysis(
                status = TrackAnalysis.STATUS_PENDING,
                trackId = "empty",
                duration = 200.0,
                beatConfidence = 0.0,
                keyConfidence = 0.0
            )
        }

        return AnalysisCache.get(track.id) ?: TrackAnalysis(
            status = TrackAnalysis.STATUS_PENDING,
            trackId = track.id,
            duration = if (track.durationMs > 0) track.durationMs.toDouble() / 1000.0 else 200.0,
            beatConfidence = 0.0,
            keyConfidence = 0.0
        )
    }

    /**
     * Gets cached analysis if available, or generates a high-confidence metadata/hash estimate
     * so candidate tracks can be scored and ranked for DJ Automix selection even before playback.
     */
    fun getOrEstimateAnalysis(track: Track?): TrackAnalysis {
        if (track == null) {
            return TrackAnalysis(
                status = TrackAnalysis.STATUS_PENDING,
                trackId = "empty",
                duration = 200.0,
                beatConfidence = 0.0,
                keyConfidence = 0.0
            )
        }

        val cached = AnalysisCache.get(track.id)
        if (cached != null && cached.status == TrackAnalysis.STATUS_READY) {
            return cached
        }

        // Parse BPM and Key from title or artist if available
        val (parsedBpm, parsedKey) = parseBpmAndKeyFromText("${track.title} ${track.artist}")
        val durationSec = if (track.durationMs > 0) track.durationMs.toDouble() / 1000.0 else 200.0

        if (parsedBpm != null || parsedKey != null) {
            val bpm = parsedBpm ?: 120.0
            val key = parsedKey ?: "C major"
            return TrackAnalysis(
                status = TrackAnalysis.STATUS_READY,
                trackId = track.id,
                duration = durationSec,
                bpm = bpm,
                beatInterval = 60.0 / bpm,
                beatConfidence = 0.85,
                firstBeat = 0.5,
                key = key,
                keyConfidence = 0.85,
                audibleStartTime = 0.5,
                contentEndTime = (durationSec - 2.0).coerceAtLeast(0.0),
                mixInTime = 0.5
            )
        }

        // Deterministic pseudo-analysis based on track ID hash code for un-analyzed tracks
        val hash = abs(track.id.hashCode())
        val defaultBpms = listOf(118.0, 120.0, 122.0, 124.0, 126.0, 128.0, 130.0, 95.0, 100.0, 105.0)
        val defaultKeys = listOf(
            "C major", "G major", "D major", "A major", "E major",
            "A minor", "E minor", "B minor", "F# minor", "C# minor",
            "F major", "Bb major", "Eb major", "D minor", "G minor"
        )

        val estimatedBpm = defaultBpms[hash % defaultBpms.size]
        val estimatedKey = defaultKeys[(hash / defaultBpms.size) % defaultKeys.size]

        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = track.id,
            duration = durationSec,
            bpm = estimatedBpm,
            beatInterval = 60.0 / estimatedBpm,
            beatConfidence = 0.70,
            firstBeat = 0.5,
            key = estimatedKey,
            keyConfidence = 0.70,
            audibleStartTime = 0.5,
            contentEndTime = (durationSec - 2.0).coerceAtLeast(0.0),
            mixInTime = 0.5
        )
    }

    private fun parseBpmAndKeyFromText(text: String): Pair<Double?, String?> {
        var bpm: Double? = null
        var key: String? = null

        val bpmRegex = Regex("(?i)\\b(\\d{2,3}(?:\\.\\d+)?)\\s*bpm\\b")
        val bpmMatch = bpmRegex.find(text)
        if (bpmMatch != null) {
            bpm = bpmMatch.groupValues[1].toDoubleOrNull()
        }

        val camelotRegex = Regex("(?i)\\b(1[0-2]|[1-9])[AB]\\b")
        val camelotMatch = camelotRegex.find(text)
        if (camelotMatch != null) {
            key = camelotMatch.value.uppercase()
        }

        return Pair(bpm, key)
    }

    fun buildSchedule(
        analysis: TrackAnalysis,
        nextAnalysis: TrackAnalysis,
        currentTrackInfo: TransitionTrackInfo,
        nextTrackInfo: TransitionTrackInfo,
        durationMs: Long
    ): AutomixSchedule {
        val verdict = assessTransition(
            analysis,
            nextAnalysis,
            expectedTrackId = currentTrackInfo.trackId,
            expectedNextTrackId = nextTrackInfo.trackId
        )
        val isPlainFallback = verdict.tier == TransitionTier.PLAIN_CROSSFADE

        if (isPlainFallback) {
            runCatching { Log.i(TAG, "⚡ Automix analysis pending for ${currentTrackInfo.trackId}; falling back to smooth equal-power crossfade") }
        }

        val plan = if (isPlainFallback) {
            TransitionPlan(
                transitionStyle = TransitionStyle.EQUAL_POWER,
                incomingPlaybackRate = 1.0,
                outgoingPlaybackRate = 1.0,
                fadeSeconds = SettingsManager.crossfadeDurationSec.toDouble(),
                transitionEnd = (durationMs / 1000.0 - 2.0).coerceAtLeast(0.0),
                incomingCueTime = 0.0,
                beatSeconds = 0.0,
                phaseLock = false,
                fadeCurve = FadeCurve.EASE_IN_OUT
            )
        } else {
            val planned = planTransition(
                analysis = analysis,
                nextAnalysis = nextAnalysis,
                currentTrack = currentTrackInfo,
                nextTrack = nextTrackInfo,
                currentTime = 0.0,
                duration = durationMs.toDouble() / 1000.0,
                mode = CrossfadeMode.SMART,
                advanced = true
            )
            if (verdict.tier == TransitionTier.DJ_ASSISTED) {
                planned.copy(
                    transitionStyle = TransitionStyle.EQUAL_POWER,
                    incomingPlaybackRate = 1.0,
                    outgoingPlaybackRate = 1.0,
                    phaseLock = false,
                    fadeCurve = FadeCurve.EASE_IN_OUT
                )
            } else {
                planned
            }
        }

        // One setting: "Automix Fade Length". Analysed transitions never fade
        // faster than it, and the no-analysis fallback uses it directly instead
        // of a hard-coded 8 seconds, so every mix is equally smooth.
        val userFadeMs = (SettingsManager.crossfadeDurationSec * 1000L).coerceAtLeast(2000L)
        val rawFadeMs = if (!isPlainFallback) {
            val plannedFadeMs = (plan.fadeSeconds * 1000.0).toLong()
            maxOf(plannedFadeMs, userFadeMs)
        } else {
            userFadeMs
        }

        val fadeMs = rawFadeMs.coerceAtMost((durationMs / 2).coerceAtLeast(1000L))
        val safeDurationMs = durationMs.coerceAtLeast(1L)
        val contentEndMs = if (analysis.contentEndTime > 0.0) {
            (analysis.contentEndTime * 1000.0).toLong().coerceIn(fadeMs + 1000L, safeDurationMs)
        } else {
            safeDurationMs
        }
        val targetTriggerMs = (contentEndMs - fadeMs).coerceAtLeast(0L)

        // Snap triggerMs to the nearest phrase boundary downbeat on the beat grid
        val triggerMs = if (analysis.downbeats.isNotEmpty()) {
            val candidateDownbeats = analysis.downbeats
                .map { (it * 1000.0).toLong() }
                .filter { d -> d <= targetTriggerMs && (d + fadeMs) <= safeDurationMs }
            val phraseDownbeats = analysis.downbeats.indices
                .filter { it % 4 == 0 }
                .map { (analysis.downbeats[it] * 1000.0).toLong() }
                .filter { d -> d <= targetTriggerMs && (d + fadeMs) <= safeDurationMs }

            phraseDownbeats.lastOrNull() ?: candidateDownbeats.lastOrNull() ?: targetTriggerMs
        } else {
            targetTriggerMs
        }

        val startCueMs = if (nextAnalysis.firstBeat > 0.0) {
            (nextAnalysis.firstBeat * 1000.0).toLong()
        } else 0L

        val clampedRate = if (verdict.tier == TransitionTier.BEATMATCHED) {
            // Use the same clamping bounds as the CrossfadeController to
            // avoid mismatches between the planned beat-match rate and the
            // controller's applied playbackParameters.
            plan.incomingPlaybackRate.coerceIn(0.92, 1.08)
        } else {
            1.0
        }
        val finalPlan = plan.copy(
            incomingPlaybackRate = clampedRate,
            fadeSeconds = fadeMs / 1000.0
        )

        return AutomixSchedule(
            plan = finalPlan,
            fadeMs = fadeMs,
            triggerMs = triggerMs,
            startCueMs = startCueMs
        )
    }

    fun evaluateAndLog(
        context: Context?,
        activeTrack: Track?,
        nextTrack: Track? = null,
        showToast: Boolean = true
    ): AutomixSchedule? {
        if (!SettingsManager.isAutomixEnabled || activeTrack == null) return null

        val targetNext = nextTrack ?: QueueManager.currentQueue.getOrNull(QueueManager.currentIndex + 1)

        val currentAnalysis = analyzeTrack(activeTrack)
        val nextAnalysis = analyzeTrack(targetNext)

        val schedule = buildSchedule(
            analysis = currentAnalysis,
            nextAnalysis = nextAnalysis,
            currentTrackInfo = TransitionTrackInfo(activeTrack.id, activeTrack.durationMs),
            nextTrackInfo = TransitionTrackInfo(targetNext?.id ?: "upcoming", targetNext?.durationMs ?: 200000L),
            durationMs = activeTrack.durationMs.coerceAtLeast(200000L)
        )

        val targetName = targetNext?.title ?: "Next Track"
        val rateStr = String.format(Locale.US, "%.2fx", schedule.plan.incomingPlaybackRate)
        val logMsg = "⚡ AUTOMIX SCHEDULE: '${activeTrack.title}' ➔ '$targetName' | Style: ${schedule.plan.transitionStyle} | Fade: ${schedule.fadeMs}ms | Trigger: ${schedule.triggerMs}ms | Rate: $rateStr"

        runCatching { Log.i(TAG, logMsg) }

        if (showToast && context != null && targetNext != null) {
            val toastMsg = "⚡ Automix: ${schedule.plan.transitionStyle.name.replace("_", " ")} (${schedule.fadeMs / 1000}s Fade • $rateStr)"
            Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
        }

        return schedule
    }
}
