package com.deep.musicplayer.automix

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.BestPartStart
import com.deep.musicplayer.LrcLine
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object BestPartAutomixManager {

    /** Whether Best Part Automix mode is active. */
    var isBestPartAutomixActive by mutableStateOf(false)

    /** Pre-lead time before the best part peak (5 seconds). */
    const val PRE_LEAD_MS = 5_000L

    /** Post-lead time after the best part peak (5 seconds). */
    const val POST_LEAD_MS = 5_000L

    /** Default peak snippet duration (20 seconds). */
    const val DEFAULT_SNIPPET_DURATION_MS = 20_000L

    /** Crossfade transition duration (5 seconds). */
    const val CROSSFADE_FADE_MS = 5_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var startJob: Job? = null

    fun startBestPartAutomix(tracks: List<Track>, startIndex: Int = 0, onPlay: (List<Track>, Int) -> Unit) {
        isBestPartAutomixActive = true
        SettingsManager.toggleAutomix(true)
        startJob?.cancel()

        startJob = scope.launch {
            val activeTrack = tracks.getOrNull(startIndex)
            val ordered = if (tracks.size >= 3 && activeTrack != null) {
                val remaining = tracks.filterIndexed { idx, _ -> idx != startIndex }.toMutableList()
                val result = mutableListOf(activeTrack)
                var current = activeTrack

                while (remaining.isNotEmpty()) {
                    val currentAnalysis = AutomixEngine.getOrEstimateAnalysis(current)
                    val bestMatch = remaining.maxByOrNull { candidate ->
                        val candidateAnalysis = AutomixEngine.getOrEstimateAnalysis(candidate)
                        AutomixCompatibilityAnalyzer.scoreTransition(currentAnalysis, candidateAnalysis).totalScore
                    } ?: remaining.first()

                    result.add(bestMatch)
                    remaining.remove(bestMatch)
                    current = bestMatch
                }
                result
            } else {
                tracks
            }

            withContext(Dispatchers.Main) {
                QueueManager.setQueue(ordered, 0)
                onPlay(ordered, 0)
            }
        }
    }

    fun stopBestPartAutomix() {
        startJob?.cancel()
        startJob = null
        isBestPartAutomixActive = false
    }

    /**
     * Resolves start cue point (5s before best part) and snippet duration
     * for [track] using InnerTube heatmap if available.
     */
    suspend fun getBestPartCueAndDuration(track: Track): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val lines: List<LrcLine> = runCatching {
            LyricsRepository.getSyncedLyrics(track.title, track.artist)
        }.getOrDefault(emptyList())

        val bestStart: BestPartStart = BestPartCalculator.resolveAndCalculate(track, lines)
        val startCueMs = (bestStart.startMs - PRE_LEAD_MS).coerceAtLeast(0L)
        val snippetDurationMs = calculateSnippetDuration(track, bestStart)

        Pair(startCueMs, snippetDurationMs)
    }

    private fun calculateSnippetDuration(track: Track, bestStart: BestPartStart): Long {
        val durationMs = track.durationMs
        if (durationMs <= 0L || durationMs > 30_000L) {
            val basePeakMs = when (bestStart.source) {
                BestPartStart.Source.HEATMAP -> 22_000L
                BestPartStart.Source.LYRICS -> 20_000L
                BestPartStart.Source.FALLBACK -> DEFAULT_SNIPPET_DURATION_MS
            }
            val totalSnippetMs = PRE_LEAD_MS + basePeakMs + POST_LEAD_MS
            return if (durationMs > 0L) {
                totalSnippetMs.coerceAtMost((durationMs - bestStart.startMs + PRE_LEAD_MS).coerceAtLeast(12_000L))
            } else {
                totalSnippetMs
            }
        }
        return durationMs
    }
}
