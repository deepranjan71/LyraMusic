package com.deep.musicplayer.automix

import android.util.Log
import com.deep.musicplayer.GeminiLLMManager
import com.deep.musicplayer.GeminiLyricTransitionCandidate
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.Track
import com.deep.musicplayer.lyrics.EnhancedLrcParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.abs
import java.util.concurrent.atomic.AtomicInteger

typealias DjLyricSchedule = DjLyricLinkPlanner.DjLyricSchedule

/**
 * Result of a DJ Lyric Mix build.
 *
 * [links] is keyed by "idA->idB" for consecutive pairs that have a usable pivot.
 * Each value is a [DjLyricSchedule] with the trigger/cue/fade timings the player
 * needs for the handoff.
 */
data class DjLyricMixResult(
    val orderedTracks: List<Track>,
    val links: Map<String, DjLyricSchedule>,
    /** For each consecutive pair, how many alternative pivots were found (for logging). */
    val candidateCounts: Map<String, Int> = emptyMap()
) {
    val linkedCount: Int get() = links.size
}

/**
 * Holds the active DJ Lyric Mix. PlaybackService looks handovers up in [links];
 * QueueManager asks [owns] so Automix doesn't reorder songs the mix has already ordered.
 */
object DjLyricLinkStore {
    @Volatile var links: Map<String, DjLyricSchedule> = emptyMap()
        private set
    @Volatile private var mixIds: Set<String> = emptySet()

    val isActive: Boolean get() = links.isNotEmpty()

    fun set(result: DjLyricMixResult) {
        links = result.links
        mixIds = result.orderedTracks.map { it.id }.toSet()
    }

    fun clear() {
        links = emptyMap()
        mixIds = emptySet()
    }

    /** True when both songs belong to the active DJ Lyric Mix. */
    fun owns(aId: String, bId: String): Boolean = aId in mixIds && bId in mixIds
}

object LyricLinkStore {
    val links: Map<String, DjLyricSchedule> get() = DjLyricLinkStore.links
    val isActive: Boolean get() = DjLyricLinkStore.isActive
    fun set(result: DjLyricMixResult) = DjLyricLinkStore.set(result)
    fun clear() = DjLyricLinkStore.clear()
    fun owns(aId: String, bId: String): Boolean = DjLyricLinkStore.owns(aId, bId)
}

/**
 * Builds a DJ-style lyric mix: loads word-level lyrics for every track, runs the
 * [DjLyricLinkPlanner] (which considers DJ transition words, phonetic/rhyme matches,
 * phrase matching, energy, and musical context) to find the best pivot for every
 * ordered pair, lets Gemini rank the top candidates, and chains them into the
 * best overall play order.
 */
object LyricMixBuilder {

    private const val TAG = "DjLyricMix"
    private const val MAX_AI_CANDIDATES = 40
    private val WORD_TAG = Regex("<\\d{2}:\\d{2}")

    /** Lyric context string (surrounding words) for the Gemini prompt. */
    private fun lyricContext(words: List<DjLyricLinkPlanner.DjLyricWord>, word: String, startMs: Long): String {
        val index = words.indices
            .filter { DjLyricLinkPlanner.normalize(words[it].text) == word }
            .minByOrNull { abs(words[it].startMs - startMs) }
            ?: return word
        val first = (index - 4).coerceAtLeast(0)
        val last = (index + 4).coerceAtMost(words.lastIndex)
        return words.subList(first, last + 1).joinToString(" ") { it.text }.take(160)
    }

    suspend fun loadWords(track: Track): List<DjLyricLinkPlanner.DjLyricWord> {
        val durSec = (track.durationMs / 1000).toInt()
        val raw = LyricsRepository.getRawLrcContent(track.title, track.artist, durSec)
        if (!raw.isNullOrBlank() && WORD_TAG.containsMatchIn(raw)) {
            val syl = EnhancedLrcParser.parse(raw)
            if (syl.isNotEmpty()) return DjLyricLinkPlanner.fromSyllable(syl)
        }
        val lines = LyricsRepository.getSyncedLyrics(track.title, track.artist, durSec)
        return DjLyricLinkPlanner.fromLrc(lines, track.durationMs)
    }

    /**
     * Build the DJ lyric mix.
     *
     * @param tracks   songs in the current playlist (order is rearranged by the result)
     * @param analyze  provides [TrackAnalysis] per track (e.g. `AutomixEngine::analyzeTrack`)
     * @param onProgress  called as lyrics finish loading: (done, total) for a progress UI
     */
    suspend fun build(
        tracks: List<Track>,
        analyze: (Track) -> TrackAnalysis,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): DjLyricMixResult = withContext(Dispatchers.Default) {
        val n = tracks.size
        if (n < 2) return@withContext DjLyricMixResult(tracks, emptyMap())

        // 1. Load lyrics for every song, 4 at a time (LyricsRepository caches memory + disk).
        val gate = Semaphore(4)
        val done = AtomicInteger(0)
        val words: List<List<DjLyricLinkPlanner.DjLyricWord>> = tracks.map { t ->
            async(Dispatchers.IO) {
                val w = gate.withPermit {
                    runCatching { loadWords(t) }
                        .onFailure {
                            if (it is CancellationException) throw it
                            Log.w(TAG, "Lyrics failed for '${t.title}': ${it.message}")
                        }
                        .getOrDefault(emptyList())
                }
                onProgress(done.incrementAndGet(), n)
                w
            }
        }.awaitAll()
        val analyses = tracks.map(analyze)

        Log.i(TAG, "Lyrics found for ${words.count { it.isNotEmpty() }} of $n songs")
        tracks.forEachIndexed { i, t ->
            if (words[i].isEmpty()) Log.w(TAG, "No lyrics: '${t.title}' - ${t.artist}")
        }

        // 2. Find all DJ lyric links for every ordered pair (A then B).
        //    Keeps the top candidate per pair for ranking, but remembers the count.
        fun k(a: Int, b: Int) = a.toLong() * n + b
        val pair = HashMap<Long, DjLyricLinkPlanner.DjLyricLink>()
        val candidateCounts = HashMap<Long, Int>()
        for (a in 0 until n) for (b in 0 until n) {
            if (a == b) continue
            val links = DjLyricLinkPlanner.findLinks(
                words[a], words[b], analyses[a], analyses[b], tracks[a].durationMs
            )
            if (links.isNotEmpty()) {
                pair[k(a, b)] = links.first()           // best link
                candidateCounts[k(a, b)] = links.size   // remember how many alternatives
            }
        }

        Log.i(TAG, "DJ word links found for ${pair.size} of ${n * (n - 1)} ordered pairs")
        val avgAlternatives = if (candidateCounts.isEmpty()) 0.0 else candidateCounts.values.average()
        Log.i(TAG, "Average alternatives per pair: %.1f".format(avgAlternatives))

        // Gemini ranks only the best pivot per pair; cue times and final pivot
        // selection remain determined by the DJ lyric/beat planner.
        val aiCandidates = pair.entries
            .sortedByDescending { it.value.totalScore }
            .take(MAX_AI_CANDIDATES)
            .map { (edge, link) ->
                val a = (edge / n).toInt()
                val b = (edge % n).toInt()
                GeminiLyricTransitionCandidate(
                    id = "$a:$b",
                    outgoingTitle = tracks[a].title,
                    outgoingArtist = tracks[a].artist,
                    incomingTitle = tracks[b].title,
                    incomingArtist = tracks[b].artist,
                    sharedWord = link.phrase,
                    outgoingContext = lyricContext(words[a], link.phrase, link.outgoingStartMs),
                    incomingContext = lyricContext(words[b], link.phrase, link.incomingStartMs),
                    localScore = link.totalScore,
                    outgoingBpm = analyses[a].bpm,
                    incomingBpm = analyses[b].bpm,
                    outgoingKey = analyses[a].key,
                    incomingKey = analyses[b].key
                )
            }
        val aiRanks = GeminiLLMManager.rankLyricTransitions(aiCandidates)
            ?.withIndex()
            ?.associate { it.value to it.index }
            .orEmpty()
        if (aiRanks.isEmpty()) {
            Log.i(TAG, "Gemini ranking unavailable; using local DJ lyric scores")
        }

        fun edgeScore(a: Int, b: Int): Double {
            val localScore = pair[k(a, b)]?.totalScore ?: return 0.0
            val rank = aiRanks["$a:$b"] ?: return localScore
            val rankCount = aiRanks.size.coerceAtLeast(1)
            val aiBonus = 0.8 * (1.0 - rank.toDouble() / rankCount)
            return localScore + aiBonus
        }

        // 3. Greedy chain from every possible start; keep the order with the best total score.
        fun chain(start: Int): List<Int> {
            val used = BooleanArray(n)
            val order = mutableListOf(start)
            used[start] = true
            var cur = start
            while (order.size < n) {
                val next = (0 until n)
                    .filter { !used[it] && pair.containsKey(k(cur, it)) }
                    .maxByOrNull { edgeScore(cur, it) }
                    ?: (0 until n).first { !used[it] }          // no link: keep original order
                used[next] = true
                order += next
                cur = next
            }
            return order
        }
        fun total(order: List<Int>) =
            order.zipWithNext().sumOf { (a, b) -> edgeScore(a, b) }

        val best = (0 until n).map(::chain).maxByOrNull(::total) ?: (0 until n).toList()

        // 4. Turn the winning links into timings the player can use.
        val links = HashMap<String, DjLyricSchedule>()
        best.zipWithNext().forEach { (a, b) ->
            pair[k(a, b)]?.let { link ->
                links["${tracks[a].id}->${tracks[b].id}"] =
                    DjLyricLinkPlanner.toSchedule(link, analyses[a])
            }
        }
        val mappedCandidateCounts = HashMap<String, Int>()
        candidateCounts.forEach { (edge, count) ->
            val a = (edge / n).toInt()
            val b = (edge % n).toInt()
            mappedCandidateCounts["${tracks[a].id}->${tracks[b].id}"] = count
        }
        DjLyricMixResult(
            orderedTracks = best.map { tracks[it] },
            links = links,
            candidateCounts = mappedCandidateCounts
        )
    }
}
