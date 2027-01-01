package com.deep.musicplayer

import android.util.Log
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.LinkedHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

data class Heatmap(val segmentMs: Long, val intensity: List<Float>) {
    val durationMs: Long get() = segmentMs * intensity.size
}

data class BestPartStart(val startMs: Long, val source: Source) {
    enum class Source {
        /** The bump in YouTube's "Most replayed" curve. */
        HEATMAP,

        /** The first time the chorus comes round in the synced lyrics. */
        LYRICS,

        /** Neither had anything to say: a fixed point a way into the song. */
        FALLBACK
    }
}

object BestPartCalculator {

    const val SKIP_HEAD_MS = 5_000L
    const val SKIP_TAIL_MS = 30_000L
    const val MIN_SONG_MS = 60_000L

    private const val MIN_MARKERS = 10
    private const val MIN_RISE = 0.08f
    private const val MIN_LIFT = 0.03f
    private const val SMOOTH_HALF_MS = 4_500.0
    private const val TREND_HALF_MS = 45_000.0
    private const val TREND_FLOOR = 0.05f

    private const val FALLBACK_SHARE = 0.30
    private const val FALLBACK_MIN_MS = 20_000L
    private const val FALLBACK_UNKNOWN_MS = 45_000L

    private val memoryCache = object : LinkedHashMap<String, BestPartStart>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BestPartStart>?): Boolean = size > 128
    }

    private val heatmapCache = object : LinkedHashMap<String, Heatmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Heatmap>?): Boolean = size > 64
    }

    /**
     * Parses YouTube "Most replayed" curve heatmap from JSON answer.
     */
    fun parseHeatmap(root: JSONObject): Heatmap? {
        try {
            val entities = findObjectsWithKey(root, "macroMarkersListEntity")
            for (entity in entities) {
                val markersList = entity.optJSONObject("markersList") ?: continue
                if (markersList.optString("markerType") != "MARKER_TYPE_HEATMAP") continue
                val markersArray = markersList.optJSONArray("markers") ?: continue
                val markers = mutableListOf<Triple<Long, Long, Float>>()
                for (i in 0 until markersArray.length()) {
                    val m = markersArray.optJSONObject(i) ?: continue
                    val start = m.optString("startMillis")?.toLongOrNull() ?: continue
                    val len = m.optString("durationMillis")?.toLongOrNull() ?: continue
                    val heat = m.optDouble("intensityScoreNormalized", -1.0).toFloat()
                    if (heat < 0f) continue
                    markers.add(Triple(start, len, heat.coerceIn(0f, 1f)))
                }
                markers.sortBy { it.first }
                if (markers.size < MIN_MARKERS) continue
                val segment = markers.map { it.second }.sorted()[markers.size / 2]
                if (segment <= 0) continue
                return Heatmap(segment, markers.map { it.third })
            }
        } catch (e: Exception) {
            Log.w("BestPartCalculator", "Error parsing heatmap: ${e.message}")
        }
        return null
    }

    private fun findObjectsWithKey(root: Any, key: String): List<JSONObject> {
        val results = mutableListOf<JSONObject>()
        fun walk(element: Any) {
            when (element) {
                is JSONObject -> {
                    val keys = element.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k == key) {
                            val child = element.optJSONObject(k)
                            if (child != null) results.add(child)
                        }
                        val childObj = element.opt(k)
                        if (childObj != null) walk(childObj)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until element.length()) {
                        val item = element.opt(i)
                        if (item != null) walk(item)
                    }
                }
            }
        }
        walk(root)
        return results
    }

    fun peakMs(heat: Heatmap, durationMs: Long = 0): Long? {
        val duration = if (durationMs > 0) durationMs else heat.durationMs
        val n = heat.intensity.size
        if (duration < MIN_SONG_MS || n < MIN_MARKERS) return null
        val seg = heat.segmentMs

        val half = (SMOOTH_HALF_MS / seg).roundToInt().coerceAtLeast(1)
        val smooth = FloatArray(n) { i ->
            var sum = 0f
            var count = 0
            for (j in (i - half).coerceAtLeast(0)..(i + half).coerceAtMost(n - 1)) {
                sum += heat.intensity[j]
                count++
            }
            sum / count
        }

        val wide = (TREND_HALF_MS / seg).roundToInt().coerceAtLeast(3)
        val trend = FloatArray(n) { i ->
            val from = (i - wide).coerceAtLeast(1)
            val to = (i + wide).coerceAtMost(n - 1)
            val window = (from..to).map { smooth[it] }.sorted()
            window[window.size / 2]
        }

        fun rise(i: Int) = smooth[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f

        val head = maxOf(SKIP_HEAD_MS, 2 * seg)
        val candidates = (0 until n).filter { i -> i * seg >= head && i * seg <= duration - SKIP_TAIL_MS }
        if (candidates.isEmpty()) return null
        val peak = candidates.maxByOrNull { rise(it) } ?: return null
        if (rise(peak) < MIN_RISE || smooth[peak] - trend[peak] < MIN_LIFT) return null

        val floor = rise(peak) * 0.5f
        var start = peak
        while (start - 1 in candidates && rise(start - 1) >= floor) start--

        var jump = start
        for (i in start..peak) {
            if (heat.intensity[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f >= floor) {
                jump = i
                break
            }
        }
        return jump * seg
    }

    fun chorusMs(lines: List<LrcLine>, durationMs: Long): Long? {
        if (durationMs in 1L until MIN_SONG_MS) return null
        val timed = lines.filter { it.timestampMs >= 0 && it.text.isNotBlank() }
        if (timed.size < 4) return null
        val keys = timed.map { normalize(it.text) }
        val counts = keys.filter { it.length >= 4 }.groupingBy { it }.eachCount()
        val most = counts.values.maxOrNull() ?: return null
        if (most < 2) return null
        val limit = if (durationMs > 0) durationMs - SKIP_TAIL_MS else Long.MAX_VALUE
        val first = keys.indices.firstOrNull { i ->
            counts[keys[i]] == most && timed[i].timestampMs >= SKIP_HEAD_MS && timed[i].timestampMs <= limit
        } ?: return null

        var start = first
        while (start - 1 >= 0) {
            val count = counts[keys[start - 1]] ?: 0
            if (count < 2 || count < most - 1) break
            if (timed[start - 1].timestampMs < SKIP_HEAD_MS || first - start >= 4) break
            start--
        }
        return timed[start].timestampMs
    }

    fun snap(targetMs: Long, lines: List<LrcLine>): Long {
        val lineStarts = lines.filter { it.timestampMs >= 0 && it.text.isNotBlank() }.map { it.timestampMs }
        lineStarts
            .filter { it in (targetMs - 4_000)..(targetMs + 1_500) }
            .minByOrNull { abs(it - targetMs) + if (it > targetMs) 1_500 else 0 }
            ?.let { return (it - 250).coerceAtLeast(0) }
        return (targetMs - 1_000).coerceAtLeast(0)
    }

    fun fallbackMs(durationMs: Long): Long = when {
        durationMs <= 0 -> FALLBACK_UNKNOWN_MS
        durationMs < MIN_SONG_MS -> 0L
        else -> maxOf(FALLBACK_MIN_MS, (durationMs * FALLBACK_SHARE).toLong())
            .coerceAtMost(durationMs - SKIP_TAIL_MS)
    }

    fun pick(heat: Heatmap?, lines: List<LrcLine>, durationMs: Long): BestPartStart {
        heat?.let { peakMs(it, durationMs) }?.let {
            return BestPartStart(snap(it, lines), BestPartStart.Source.HEATMAP)
        }
        chorusMs(lines, durationMs)?.let {
            return BestPartStart(snap(it, lines), BestPartStart.Source.LYRICS)
        }
        return BestPartStart(fallbackMs(durationMs), BestPartStart.Source.FALLBACK)
    }

    fun calculateBestPartStart(
        track: Track,
        lines: List<LrcLine> = emptyList(),
        heatmap: Heatmap? = null
    ): BestPartStart {
        val cacheKey = track.id
        if (cacheKey.isNotBlank()) {
            synchronized(memoryCache) {
                memoryCache[cacheKey]
                    ?.takeIf { it.source != BestPartStart.Source.FALLBACK }
                    ?.let { return it }
            }
        }
        val effectiveHeatmap = heatmap ?: synchronized(heatmapCache) { heatmapCache[cacheKey] }
        val result = pick(effectiveHeatmap, lines, track.durationMs)
        if (cacheKey.isNotBlank() && result.source != BestPartStart.Source.FALLBACK) {
            synchronized(memoryCache) {
                memoryCache[cacheKey] = result
            }
        }
        return result
    }

    fun calculateBestPartMs(
        track: Track,
        lines: List<LrcLine> = emptyList(),
        heatmap: Heatmap? = null
    ): Long {
        return calculateBestPartStart(track, lines, heatmap).startMs
    }

    suspend fun resolveAndCalculate(
        track: Track,
        lines: List<LrcLine> = emptyList()
    ): BestPartStart = withContext(Dispatchers.IO) {
        val cleanId = track.id.removePrefix("yt_").removePrefix("ytid://")
        val heat: Heatmap? = if (cleanId.isNotBlank()) {
            synchronized(heatmapCache) { heatmapCache[cleanId] }
                ?: InnerTubeEngine.fetchHeatmap(cleanId)?.also { h ->
                    synchronized(heatmapCache) { heatmapCache[cleanId] = h }
                }
        } else null
        calculateBestPartStart(track, lines, heat)
    }

    private fun normalize(text: String) = text.lowercase().filter { it.isLetterOrDigit() }
}
