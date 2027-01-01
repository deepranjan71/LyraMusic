package com.deep.musicplayer.data.innertube

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class HeatMarker(
    val startMs: Long,
    val durationMs: Long,
    val intensity: Double,
)

data class BestPartSegment(
    val startMs: Long,
    val endMs: Long,
    val peakMs: Long,
    val peakScore: Double,
)

object TrackHeatmapResolver {
    private const val PUBLIC_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val cache = LruCache<String, BestPartSegment>(120)
    private val noDataIds = HashSet<String>()

    private val client = OkHttpClient.Builder().build()

    /**
     * Fetches the highest-engagement ~30s chorus/hook window for a YouTube videoId.
     * Returns null if YouTube does not expose Most-Replayed markers for the track.
     */
    suspend fun resolveBestPart(
        rawTrackId: String,
        trackDurationMs: Long,
        windowMs: Long = 30_000L,
    ): BestPartSegment? = withContext(Dispatchers.IO) {
        val videoId = rawTrackId.removePrefix("yt_").removePrefix("ytid://")
        if (videoId.length != 11) return@withContext null

        cache.get(videoId)?.let { return@withContext it }
        if (synchronized(noDataIds) { videoId in noDataIds }) return@withContext null

        val body = JSONObject().apply {
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20261201.00.00")
                        .put("hl", "en")
                        .put("gl", "IN"),
                ),
            )
            put("videoId", videoId)
        }

        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/next?key=$PUBLIC_KEY&prettyPrint=false")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val root = runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty())
            }
        }.getOrNull() ?: return@withContext null

        val markers = mutableListOf<HeatMarker>()
        collectHeatMarkers(root, markers)

        if (markers.isEmpty()) {
            synchronized(noDataIds) { noDataIds.add(videoId) }
            return@withContext null
        }

        val best = pickBestWindow(
            markers = markers.sortedBy { it.startMs },
            totalDurationMs = trackDurationMs,
            windowMs = windowMs,
        )
        if (best != null) {
            cache.put(videoId, best)
        } else {
            synchronized(noDataIds) { noDataIds.add(videoId) }
        }
        best
    }

    private fun collectHeatMarkers(node: Any?, out: MutableList<HeatMarker>) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("heatMarkerRenderer")
                if (renderer != null) {
                    val start = renderer.optString("timeRangeStartMillis").toLongOrNull()
                        ?: renderer.optLong("timeRangeStartMillis", -1L)
                    val dur = renderer.optString("markerDurationMillis").toLongOrNull()
                        ?: renderer.optLong("markerDurationMillis", 0L)
                    val score = renderer.optDouble("heatMarkerIntensityScoreNormalized", -1.0)
                    if (start >= 0L && dur > 0L && score >= 0.0) {
                        out += HeatMarker(startMs = start, durationMs = dur, intensity = score)
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectHeatMarkers(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectHeatMarkers(node.opt(i), out)
                }
            }
        }
    }

    private fun pickBestWindow(
        markers: List<HeatMarker>,
        totalDurationMs: Long,
        windowMs: Long,
    ): BestPartSegment? {
        val inferredTotal = totalDurationMs.takeIf { it > 0L }
            ?: (markers.last().startMs + markers.last().durationMs)
        if (inferredTotal < 45_000L) return null

        val minStart = (inferredTotal * 0.10).toLong()
        val maxEnd = (inferredTotal * 0.90).toLong()
        val eligible = markers.filter { it.startMs >= minStart && (it.startMs + it.durationMs) <= maxEnd }
        val pool = eligible.ifEmpty { markers }

        val peak = pool.maxByOrNull { it.intensity } ?: return null
        val start = (peak.startMs - (windowMs * 0.35).toLong())
            .coerceAtLeast(0L)
            .coerceAtMost((inferredTotal - windowMs).coerceAtLeast(0L))
        val end = (start + windowMs).coerceAtMost(inferredTotal)

        return BestPartSegment(
            startMs = start,
            endMs = end,
            peakMs = peak.startMs,
            peakScore = peak.intensity,
        )
    }
}
