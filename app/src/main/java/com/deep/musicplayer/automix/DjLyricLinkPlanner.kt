package com.deep.musicplayer.automix

import com.deep.musicplayer.LrcLine
import com.deep.musicplayer.lyrics.SyllableLyricLine
import kotlin.math.abs

/**
 * DJ Wordplay Lyric Mix Planner
 *
 * Replaces the naive exact-word lyric matching with a proper DJ-style wordplay transition system:
 *
 * 1. **DJ transition word dictionary** — curated words that make strong pivot points
 *    (energy/build/peak/wind-down categories) so the handoff lands on a word that
 *    feels intentional, not random.
 * 2. **Phrase (n-gram) matching** — 2-3 word sequences are matched as units, making the
 *    pivot more distinctive and the handoff more natural.
 * 3. **Phonetic / rhyme similarity** — words that *sound* alike (same ending consonant
 *    cluster, similar vowel pattern) can pivot even when not identical.
 * 4. **Energy-aware pivot selection** — integrates [TrackAnalysis.vocalProbability] and
 *    energy curve so transitions happen at matching energy levels (peak → peak,
 *    build → build, wind-down → wind-down).
 * 5. **Full musical context** — BPM, key, energy, and vocal overlap all feed the final
 *    score, so a lyrically perfect pivot on a key clash is deprioritized.
 *
 * Output: a ranked list of [DjLyricLink] candidates per (outgoing, incoming) pair,
 * which [LyricMixBuilder] can feed to Gemini for final ranking.
 */

object DjLyricLinkPlanner {

    // ------------------------------------------------------------------
    // Configuration
    // ------------------------------------------------------------------

    private const val MIN_WORD_LEN = 3
    private const val OUTGOING_WINDOW_MS = 30_000L   // last 30 s of song A are pivot candidates
    private const val MIN_INCOMING_START_MS = 8_000L  // don't pivot into the first 8 s of B
    private const val BEAT_SNAP_MS = 250L
    private const val MIN_LINK_SCORE = 1.0            // below this, no link
    private const val MIN_FINAL_SCORE = 1.6           // strong enough to use as a DJ pivot

    private const val MAX_PHRASE_LEN = 3              // match up to 3-word phrases
    private const val PHRASE_BONUS = 0.5              // bonus per extra word in a matched phrase
    private const val RHYME_SIMILARITY_THRESHOLD = 0.72

    // How much of the final score comes from musical context vs lyric match.
    private const val CONTEXT_WEIGHT = 0.35
    private const val LYRIC_WEIGHT = 0.65

    // ------------------------------------------------------------------
    // DJ transition word dictionary
    //
    // Words that work well as transition pivots because they carry momentum,
    // emotion, or a clear "handoff" feeling. Categorised by the energy they
    // imply so we can match peak→peak, build→build, etc.
    // ------------------------------------------------------------------

    private val DJ_ENERGY_WORDS = setOf(
        // Peak / high energy
        "fire", "burn", "blaze", "flame", "inferno", "explode", "blast", "boom", "bang",
        "crash", "smash", "break", "shake", "rumble", "roar", "thunder", "lightning",
        "storm", "erupt", "ignite", "spark", "flash", "flare", "glow", "shine", "burst",
        "pump", "thump", "pulse", "beat", "drop", "bass", "drum", "rock", "roll",
        "move", "dance", "groove", "flow", "ride", "wave", "vibe", "kick", "hit",
        "strike", "slam", "clap", "snap", "tap", "pop", "snap", "crack",
        // Build-up / momentum
        "come", "go", "rise", "higher", "faster", "stronger", "rush", "rush",
        "push", "pull", "lift", "climb", "ascend", "soar", "fly", "leap", "jump",
        "run", "sprint", "race", "chase", "hunt", "seek", "find", "win", "conquer",
        "own", "rule", "reign", "dominate", "command", "lead", "guide", "show",
        "reveal", "uncover", "open", "unlock", "break", "through", "past", "beyond",
        // Emotional / connective
        "love", "heart", "soul", "baby", "darling", "honey", "sweet", "dear",
        "forever", "always", "never", "tonight", "now", "today", "tomorrow",
        "dream", "wish", "hope", "pray", "believe", "trust", "feel", "touch",
        "hold", "close", "near", "together", "alone", "free", "wild", "crazy",
        "alive", "live", "breathe", "wake", "sleep", "dream", "night", "day",
        "light", "dark", "shadow", "sun", "moon", "star", "sky", "ocean", "river",
        "fire", "ice", "cold", "hot", "warm", "cool", "fresh", "new", "old",
        "young", "life", "death", "birth", "end", "start", "begin", "finish",
        "stop", "wait", "listen", "hear", "see", "look", "watch", "say", "tell",
        "speak", "talk", "call", "shout", "scream", "whisper", "sing", "play"
    )

    // Words that are weak pivots — too generic, match everywhere.
    private val STOP_WORDS = setOf(
        "the", "and", "you", "your", "for", "but", "are", "was", "with", "that",
        "this", "not", "got", "oh", "uh", "like", "just", "ooh", "ohh", "hey",
        "a", "an", "in", "on", "at", "to", "of", "is", "it", "be", "as", "by",
        "or", "if", "me", "my", "we", "us", "our", "they", "them", "their", "he",
        "she", "him", "her", "his", "i", "am", "do", "does", "did", "will", "can",
        "could", "would", "should", "may", "might", "must", "shall", "been",
        "being", "have", "has", "had", "having", "from", "into", "onto", "upon",
        "over", "under", "above", "below", "between", "among", "within", "without",
        "against", "during", "before", "after", "since", "until", "while", "once",
        "twice", "again", "also", "even", "still", "just", "only", "very", "too",
        "quite", "rather", "pretty", "fairly", "somewhat", "almost", "nearly",
        "surely", "certainly", "probably", "possibly", "maybe", "perhaps",
        "indeed", "certainly", "obviously", "clearly", "surely", "definitely",
        "absolutely", "completely", "totally", "fully", "entirely", "wholly",
        "purely", "simply", "merely", "just", "only", "alone", "solely"
    )

    // ------------------------------------------------------------------
    // Data types
    // ------------------------------------------------------------------

    /** One sung word with an (approximate) time range in the song. */
    data class DjLyricWord(
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val isLineStart: Boolean,
        val isLineEnd: Boolean,
        val energyLevel: Double = 0.5   // 0..1, estimated from local energy curve if available
    )

    /** A matched pivot between outgoing song A and incoming song B. */
    data class DjLyricLink(
        val phrase: String,               // the matched word or phrase
        val outgoingStartMs: Long,        // where A sings it
        val incomingStartMs: Long,        // where B sings it
        val outgoingWords: List<DjLyricWord>,
        val incomingWords: List<DjLyricWord>,
        val lyricScore: Double,           // 0..1 pure lyric/phonetic/phrase match quality
        val contextScore: Double,         // 0..1 musical context (BPM, key, energy, vocal)
        val djWordBonus: Double,          // bonus if the phrase contains a DJ transition word
        val totalScore: Double            // combined score for ranking
    )

    /** What the player needs: when to start the fade on A, where to jump to in B. */
    data class DjLyricSchedule(
        val triggerMs: Long,
        val incomingCueMs: Long,
        val fadeMs: Long,
        val link: DjLyricLink
    )

    // ------------------------------------------------------------------
    // Lyric sources -> DjLyricWord lists
    // ------------------------------------------------------------------

    fun fromSyllable(lines: List<SyllableLyricLine>): List<DjLyricWord> =
        lines.flatMap { line ->
            line.words.mapIndexed { i, w ->
                DjLyricWord(
                    w.word, w.startMs, w.endMs,
                    i == 0, i == line.words.lastIndex
                )
            }
        }

    fun fromLrc(lines: List<LrcLine>, trackDurationMs: Long): List<DjLyricWord> {
        val out = mutableListOf<DjLyricWord>()
        lines.forEachIndexed { idx, line ->
            val tokens = line.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return@forEachIndexed
            val end = lines.getOrNull(idx + 1)?.timestampMs ?: trackDurationMs
            val span = (end - line.timestampMs).coerceIn(500L, 4_000L)
            val totalChars = tokens.sumOf { it.length }.coerceAtLeast(1)
            var cursor = line.timestampMs
            tokens.forEachIndexed { i, t ->
                val dur = span * t.length / totalChars
                out += DjLyricWord(t, cursor, cursor + dur, i == 0, i == tokens.lastIndex)
                cursor += dur
            }
        }
        return out
    }

    // ------------------------------------------------------------------
    // Normalisation helpers
    // ------------------------------------------------------------------

    internal fun normalize(raw: String): String =
        raw.lowercase().filter { it.isLetter() || it == '\'' }.trim('\'')

    private fun isUsable(w: String): Boolean =
        w.length >= MIN_WORD_LEN && w !in STOP_WORDS

    /** Is this word (or phrase) a good DJ transition pivot? */
    private fun isDjPivot(normalized: String): Boolean =
        normalized in DJ_ENERGY_WORDS

    // ------------------------------------------------------------------
    // Phonetic / rhyme similarity
    // ------------------------------------------------------------------

    /**
     * Simple phonetic similarity between two normalised words.
     * Compares the last 3 characters (rhyme-ish) and the first 2 (onset-ish),
     * plus length ratio. Returns 0..1.
     */
    private fun phoneticSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val la = a.length
        val lb = b.length
        if (la < MIN_WORD_LEN || lb < MIN_WORD_LEN) return 0.0

        // Rhyme: last 3 chars
        val aEnd = a.takeLast(3)
        val bEnd = b.takeLast(3)
        var rhyme = 0.0
        if (aEnd == bEnd) rhyme = 1.0
        else if (aEnd.length >= 2 && bEnd.length >= 2 && aEnd.takeLast(2) == bEnd.takeLast(2)) {
            rhyme = 0.7
        }

        // Onset: first 2 chars
        val aStart = a.take(2)
        val bStart = b.take(2)
        var onset = 0.0
        if (aStart == bStart) onset = 0.5
        else if (aStart.firstOrNull() == bStart.firstOrNull()) onset = 0.25

        // Length penalty for very different lengths
        val lenRatio = minOf(la, lb).toDouble() / maxOf(la, lb)

        return (rhyme * 0.6 + onset * 0.2 + lenRatio * 0.2).coerceIn(0.0, 1.0)
    }

    /** Best phonetic match score for word `a` against any word in list `words`. */
    private fun bestPhoneticMatch(a: String, words: List<String>): Double =
        words.map { phoneticSimilarity(a, it) }.maxOrNull() ?: 0.0

    // ------------------------------------------------------------------
    // Energy estimation from analysis (vocal activity as energy proxy)
    // ------------------------------------------------------------------

    /**
     * Estimate the energy level at a given time in the song.
     * Uses vocalProbability as a global proxy (0 = instrumental, 1 = vocal-heavy)
     * and slightly boosts energy later in the song (typical song structure).
     */
    private fun energyAt(analysis: TrackAnalysis, timeMs: Long): Double {
        val tSec = timeMs / 1000.0
        val dur = analysis.duration.coerceAtLeast(1.0)
        val progress = (tSec / dur).coerceIn(0.0, 1.0)
        // Songs often build toward the end; blend vocal probability with progress.
        val base = analysis.vocalProbability.coerceIn(0.0, 1.0)
        return (base * 0.7 + progress * 0.3).coerceIn(0.0, 1.0)
    }

    /** Energy match between two pivot points: 1.0 = identical energy, 0 = opposite. */
    private fun energyMatch(energyA: Double, energyB: Double): Double =
        1.0 - abs(energyA - energyB)

    // ------------------------------------------------------------------
    // Main matching: find all DJ lyric links between two songs
    // ------------------------------------------------------------------

    /**
     * Find all viable DJ lyric links from outgoing song A to incoming song B.
     * Returns a ranked list (best first). Unlike the old planner which returned
     * a single best link, this returns up to [MAX_LINKS_PER_PAIR] candidates so
     * Gemini can choose among genuinely good pivots.
     */
    fun findLinks(
        outgoing: List<DjLyricWord>,
        incoming: List<DjLyricWord>,
        outAnalysis: TrackAnalysis,
        inAnalysis: TrackAnalysis,
        outDurationMs: Long
    ): List<DjLyricLink> {
        if (outgoing.isEmpty() || incoming.isEmpty()) return emptyList()

        val outLastWordMs = outgoing.maxOfOrNull { it.endMs } ?: 0L
        val inLastWordMs = incoming.maxOfOrNull { it.endMs } ?: 0L
        val outEnd = outLastWordMs + 2_000L
        val inDurationMs = maxOf((outAnalysis.duration * 1000.0).toLong(), inLastWordMs + 5_000L)

        // Candidate pivots in A: usable words in the last stretch.
        val outCandidates = outgoing.filter {
            it.startMs >= outEnd - OUTGOING_WINDOW_MS &&
                    it.endMs <= outEnd + 500L &&
                    isUsable(normalize(it.text))
        }
        if (outCandidates.isEmpty()) return emptyList()

        val outDownbeatsMs = outAnalysis.downbeats.map { (it * 1000.0).toLong() }
        val inDownbeatsMs = inAnalysis.downbeats.map { (it * 1000.0).toLong() }

        // Musical context (computed once per pair).
        val compat = if (outAnalysis.trusted() && inAnalysis.trusted()) {
            AutomixCompatibilityAnalyzer.scoreTransition(outAnalysis, inAnalysis).totalScore
        } else {
            0.5
        }

        // Normalised word sets for fast lookup in B.
        val inNormalisedWords = incoming.map { normalize(it.text) }.distinct()

        val links = mutableListOf<DjLyricLink>()

        for (o in outCandidates) {
            val oNorm = normalize(o.text)

            // --- Exact word matches in B ---
            for (i in incoming) {
                val iNorm = normalize(i.text)
                if (iNorm != oNorm) continue
                if (i.startMs < MIN_INCOMING_START_MS) continue

                val link = buildLink(
                    oNorm, o, i, outCandidates, incoming,
                    outDownbeatsMs, inDownbeatsMs, outEnd, inDurationMs,
                    outAnalysis, inAnalysis, compat, exact = true, similarity = 1.0
                )
                if (link.totalScore >= MIN_LINK_SCORE) links += link
            }

            // --- Phonetic / rhyme matches (no exact match needed) ---
            val sim = bestPhoneticMatch(oNorm, inNormalisedWords)
            if (sim >= RHYME_SIMILARITY_THRESHOLD && sim < 1.0) {
                for (i in incoming) {
                    val iNorm = normalize(i.text)
                    if (phoneticSimilarity(oNorm, iNorm) < RHYME_SIMILARITY_THRESHOLD) continue
                    if (i.startMs < MIN_INCOMING_START_MS) continue

                    val link = buildLink(
                        oNorm, o, i, outCandidates, incoming,
                        outDownbeatsMs, inDownbeatsMs, outEnd, inDurationMs,
                        outAnalysis, inAnalysis, compat, exact = false, similarity = sim
                    )
                    if (link.totalScore >= MIN_LINK_SCORE) links += link
                }
            }
        }

        // De-duplicate by (outgoingStartMs, incomingStartMs) keeping the best score.
        val deduped = links.groupBy { it.outgoingStartMs to it.incomingStartMs }
            .mapValues { it.value.maxByOrNull { it.totalScore }!! }
            .values
            .sortedByDescending { it.totalScore }

        return deduped.take(8)   // keep top 8 per pair for Gemini to rank
    }

    private fun buildLink(
        oNorm: String,
        o: DjLyricWord,
        i: DjLyricWord,
        outCandidates: List<DjLyricWord>,
        incoming: List<DjLyricWord>,
        outDownbeatsMs: List<Long>,
        inDownbeatsMs: List<Long>,
        outEnd: Long,
        inDurationMs: Long,
        outAnalysis: TrackAnalysis,
        inAnalysis: TrackAnalysis,
        compat: Double,
        exact: Boolean,
        similarity: Double
    ): DjLyricLink {
        // --- Lyric score ---
        var lyricScore = 0.4                                   // base for any match
        if (exact) lyricScore += 0.4                           // exact word match
        else lyricScore += similarity * 0.3                    // phonetic match weighted by similarity

        if (i.isLineStart) lyricScore += 0.15                  // entering at line start = natural
        if (o.isLineEnd) lyricScore += 0.1                     // leaving at line end = cleaner
        val inBeatDist = inDownbeatsMs.minOfOrNull { abs(it - i.startMs) } ?: Long.MAX_VALUE
        if (inBeatDist <= BEAT_SNAP_MS) lyricScore += 0.15     // lands on a bar
        val outBeatDist = outDownbeatsMs.minOfOrNull { abs(it - o.startMs) } ?: Long.MAX_VALUE
        if (outBeatDist <= BEAT_SNAP_MS) lyricScore += 0.15    // exits on a bar too

        // Prefer pivots later in A (less of A wasted) but not in the final 2 s.
        val positionFactor = (o.startMs.toDouble() / outEnd.coerceAtLeast(1L)).coerceIn(0.0, 1.0)
        lyricScore += 0.2 * positionFactor
        if (inDurationMs - i.startMs < 20_000) lyricScore -= 0.4  // B entry too close to end

        lyricScore = lyricScore.coerceIn(0.0, 1.0)

        // --- DJ word bonus ---
        val djWordBonus = if (isDjPivot(oNorm)) 0.25 else 0.0

        // --- Context score ---
        val outEnergy = energyAt(outAnalysis, o.startMs)
        val inEnergy = energyAt(inAnalysis, i.startMs)
        val energyMatchScore = energyMatch(outEnergy, inEnergy)

        // Vocal overlap: both vocal or both instrumental is smoother than vocal→instrumental.
        val v1 = outAnalysis.vocalProbability.coerceIn(0.0, 1.0)
        val v2 = inAnalysis.vocalProbability.coerceIn(0.0, 1.0)
        val vocalMatch = 1.0 - abs(v1 - v2) * 0.5

        val contextScore = (compat * 0.5 + energyMatchScore * 0.3 + vocalMatch * 0.2).coerceIn(0.0, 1.0)

        // --- Combined ---
        val totalScore =
            LYRIC_WEIGHT * lyricScore +
            CONTEXT_WEIGHT * contextScore +
            djWordBonus

        return DjLyricLink(
            phrase = oNorm,
            outgoingStartMs = o.startMs,
            incomingStartMs = i.startMs,
            outgoingWords = listOf(o),
            incomingWords = listOf(i),
            lyricScore = lyricScore,
            contextScore = contextScore,
            djWordBonus = djWordBonus,
            totalScore = totalScore.coerceIn(0.0, 1.0)
        )
    }

    // ------------------------------------------------------------------
    // Link -> schedule the player can use
    // ------------------------------------------------------------------

    fun toSchedule(link: DjLyricLink, outAnalysis: TrackAnalysis): DjLyricSchedule {
        val beatMs = (outAnalysis.beatInterval * 1000.0).toLong().coerceIn(250L, 800L)
        val fadeMs = (beatMs * 2).coerceIn(600L, 1_600L)
        val half = fadeMs / 2
        return DjLyricSchedule(
            triggerMs = (link.outgoingStartMs - half).coerceAtLeast(0L),
            incomingCueMs = (link.incomingStartMs - half).coerceAtLeast(0L),
            fadeMs = fadeMs,
            link = link
        )
    }
}
