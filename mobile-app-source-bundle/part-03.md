# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\innertube\InnerTubeEngine.kt =====
package com.deep.musicplayer.data.innertube

import android.net.Uri
import android.util.Log
import androidx.annotation.Keep
import com.deep.musicplayer.Album
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.Heatmap
import com.deep.musicplayer.ResolvedStream
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.YouTubeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest
import java.time.Year
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class InnerTubeShelf(
    val title: String,
    val tracks: List<Track>,
    val playlists: List<PlaylistTile> = emptyList()
)

/** A grid tile — what Charts and Genre/Mood pages actually return (a playlist/album card, not a track). */
@Keep
data class PlaylistTile(
    val title: String,
    val subtitle: String,
    val browseId: String,
    val thumbnailUrl: String
)

@Keep
data class GenreChip(
    val title: String,
    val browseId: String,
    val params: String?,
    val colorHex: String?
)

/**
 * InnerTubeEngine - Single-source YouTube Music InnerTube Web Remix API Engine
 * Directly fetches real-time YouTube Music home shelves, charts, moods & genres.
 */
object InnerTubeEngine {
    private const val TAG = "InnerTubeEngine"
    private const val BASE_URL = "https://music.youtube.com/youtubei/v1/"
    private const val PUBLIC_KEY = "[REDACTED_API_KEY]"

    @Volatile var visitorData: String? = null
    @Volatile var poToken: String? = null
    @Volatile var poTokenGvs: String? = null
    @Volatile var poTokenPlayer: String? = null
    @Volatile var cookie: String? = null

    fun getSapisidHash(cookies: String, origin: String = "https://music.youtube.com"): String? {
        val sapisid = cookies.substringAfter("SAPISID=", "").substringBefore(";").trim().ifEmpty {
            cookies.substringAfter("__Secure-3PAPISID=", "").substringBefore(";").trim()
        }
        if (sapisid.isBlank()) return null
        val timeSec = System.currentTimeMillis() / 1000
        val payload = "$timeSec $sapisid $origin"
        return try {
            val md = MessageDigest.getInstance("SHA-1")
            val digest = md.digest(payload.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02x".format(it) }
            "SAPISIDHASH ${timeSec}_$hex"
        } catch (e: Exception) {
            null
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        // OkHttp defaults to 5 concurrent requests per host, which would queue our parallel home loads.
        .dispatcher(Dispatcher().apply { maxRequests = 32; maxRequestsPerHost = 16 })
        .addInterceptor { chain ->
            val original = chain.request()
            val region = SettingsManager.contentRegion
            val reqBuilder = chain.request().newBuilder()
                .header("Origin", "https://music.youtube.com")
                .header("X-Goog-Api-Format-Version", "1")
                .header("Accept-Language", "en-$region,en;q=0.9")

            if (original.header("User-Agent").isNullOrBlank()) {
                reqBuilder.header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
                )
            }
            visitorData?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("X-Goog-Visitor-Id", it) }
            cookie?.takeIf { it.isNotBlank() }?.let { cookieStr ->
                reqBuilder.header("Cookie", cookieStr)
                reqBuilder.header("X-Goog-AuthUser", "0")
                getSapisidHash(cookieStr)?.let { authHeader ->
                    reqBuilder.header("Authorization", authHeader)
                }
            }
            poToken?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("X-Youtube-Identity-Token", it) }

            chain.proceed(reqBuilder.build())
        }
        .build()

    private fun buildClientContext(): JSONObject {
        return buildClientContextFor("WEB_REMIX")
    }

    fun buildClientContextFor(clientName: String): JSONObject {
        val clientObj = JSONObject()
        when (clientName.uppercase()) {
            "ANDROID_MUSIC" -> {
                clientObj.put("clientName", "ANDROID_MUSIC")
                clientObj.put("clientVersion", "7.16.53")
                clientObj.put("osName", "Android")
                clientObj.put("osVersion", "14")
                clientObj.put("androidSdkVersion", 34)
            }
            "VISIONOS" -> {
                clientObj.put("clientName", "VISIONOS")
                clientObj.put("clientVersion", "1.0.2")
                clientObj.put("osName", "visionOS")
                clientObj.put("osVersion", "1.0.2")
            }
            "IOS" -> {
                clientObj.put("clientName", "IOS")
                clientObj.put("clientVersion", "19.29.1")
                clientObj.put("osName", "iOS")
                clientObj.put("osVersion", "17.5.1.21F90")
                clientObj.put("deviceModel", "iPhone16,2")
            }
            "WEB" -> {
                clientObj.put("clientName", "WEB")
                clientObj.put("clientVersion", "2.20241202.07.00")
                clientObj.put("osName", "Windows")
                clientObj.put("osVersion", "10.0")
                clientObj.put("platform", "DESKTOP")
            }
            "ANDROID_VR" -> {
                clientObj.put("clientName", "ANDROID_VR")
                clientObj.put("clientVersion", "1.52.17")
                clientObj.put("deviceModel", "Oculus Quest 2")
                clientObj.put("osName", "Android")
                clientObj.put("osVersion", "10")
                clientObj.put("androidSdkVersion", 29)
            }
            "ANDROID" -> {
                clientObj.put("clientName", "ANDROID")
                clientObj.put("clientVersion", "19.29.37")
                clientObj.put("osName", "Android")
                clientObj.put("osVersion", "14")
                clientObj.put("androidSdkVersion", 34)
            }
            "ANDROID_TESTSUITE" -> {
                clientObj.put("clientName", "ANDROID_TESTSUITE")
                clientObj.put("clientVersion", "1.9.0")
                clientObj.put("osName", "Android")
                clientObj.put("osVersion", "11")
            }
            "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> {
                clientObj.put("clientName", "TVHTML5_SIMPLY_EMBEDDED_PLAYER")
                clientObj.put("clientVersion", "2.0")
                clientObj.put("clientScreen", "WATCH")
            }
            else -> {
                clientObj.put("clientName", "WEB_REMIX")
                clientObj.put("clientVersion", "1.20241118.01.00")
                clientObj.put("osName", "Windows")
                clientObj.put("osVersion", "10.0")
            }
        }
        val currentRegion = SettingsManager.contentRegion
        clientObj.put("hl", "en")
        clientObj.put("gl", currentRegion)
        visitorData?.takeIf { it.isNotBlank() }?.let { clientObj.put("visitorData", it) }

        return JSONObject().apply { put("client", clientObj) }
    }

    suspend fun resolveStreamUrl(videoId: String, clientName: String = "IOS"): ResolvedStream? = withContext(Dispatchers.IO) {
        try {
            val endpoint = "https://www.youtube.com/youtubei/v1/player?key=$PUBLIC_KEY"
            val body = JSONObject().apply {
                put("context", buildClientContextFor(clientName))
                put("videoId", videoId)
                put("racyCheckOk", true)
                put("contentCheckOk", true)
                put("playbackContext", JSONObject().apply {
                    put("contentPlaybackContext", JSONObject().apply {
                        put("html5Preference", "HTML5_PREFER_FORMAT_22")
                        put("signatureTimestamp", 19999)
                    })
                })
            }

            val ua = when (clientName.uppercase()) {
                "ANDROID_MUSIC" -> "com.google.android.apps.youtube.music/7.16.53 (Linux; U; Android 14)"
                "IOS" -> "com.google.ios.youtube/19.29.1 (iPhone; CPU iPhone OS 17_5_1 like Mac OS X)"
                "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.52.17 (Linux; U; Android 10; Quest 2)"
                "ANDROID" -> "com.google.android.youtube/19.29.37 (Linux; U; Android 14)"
                "WEB_REMIX" -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/4.0 Chrome/84.0.4147.105 TV Safari/537.36"
                else -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
            }

            val request = Request.Builder()
                .url(endpoint)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .header("User-Agent", ua)
                .header("Content-Type", "application/json")
                .build()

            client.newCall(request).await().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "$clientName player request for $videoId returned HTTP ${response.code}")
                    return@use null
                }
                val responseBody = response.body?.string().orEmpty()
                if (responseBody.isBlank()) {
                    Log.w(TAG, "$clientName player request for $videoId returned an empty response")
                    return@use null
                }
                val json = JSONObject(responseBody)
                val streamingData = json.optJSONObject("streamingData") ?: return@use null

                val allFormats = JSONArray()
                val adaptive = streamingData.optJSONArray("adaptiveFormats")
                if (adaptive != null) {
                    for (i in 0 until adaptive.length()) allFormats.put(adaptive.getJSONObject(i))
                }
                val legacy = streamingData.optJSONArray("formats")
                if (legacy != null) {
                    for (i in 0 until legacy.length()) allFormats.put(legacy.getJSONObject(i))
                }

                if (allFormats.length() == 0) return@use null

                var bestUrl: String? = null
                var bestMimeType: String? = null
                var highestScore = Long.MIN_VALUE

                for (i in 0 until allFormats.length()) {
                    val fmt = allFormats.getJSONObject(i)
                    val mimeType = fmt.optString("mimeType")
                    var url = fmt.optString("url")

                    if (url.isBlank()) {
                        val cipher = fmt.optString("cipher").ifBlank { fmt.optString("signatureCipher") }
                        if (cipher.isNotBlank()) {
                            val params = cipher.split("&").associate {
                                val pair = it.split("=", limit = 2)
                                (pair.getOrNull(0) ?: "") to (pair.getOrNull(1) ?: "")
                            }
                            val rawUrl = URLDecoder.decode(params["url"].orEmpty(), "UTF-8")
                            val sig = URLDecoder.decode(params["s"].orEmpty(), "UTF-8")
                            val sigParam = params["sp"] ?: "sig"
                            if (rawUrl.isNotBlank()) {
                                url = if (sig.isNotBlank()) "$rawUrl&$sigParam=$sig" else rawUrl
                            }
                        }
                    }

                    val bitrate = fmt.optInt("bitrate", 0)

                    if (url.isNotBlank()) {
                        val isAudio = mimeType.startsWith("audio/")
                        val isM4a = mimeType.startsWith("audio/mp4")
                        val qualitySetting = SettingsManager.preferredQuality
                        val audioBonus = if (isAudio) 10_000_000L else 0L
                        val score = when {
                            qualitySetting.startsWith("Fast Seeking") ->
                                audioBonus + (if (isM4a) 1_000_000L else 0L) + bitrate
                            qualitySetting.startsWith("Data Saver") || qualitySetting.contains("96") ->
                                audioBonus - bitrate.toLong()
                            else -> audioBonus + bitrate.toLong()
                        }
                        if (score > highestScore) {
                            bestUrl = url
                            bestMimeType = mimeType
                            highestScore = score
                        }
                    }
                }

                if (bestUrl != null) {
                    ResolvedStream(
                        url = bestUrl,
                        clientName = clientName,
                        headers = mapOf("User-Agent" to ua),
                        expiresAtMs = parseExpiry(bestUrl),
                        label = bestMimeType?.substringBefore(";")
                    )
                } else null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.w(TAG, "InnerTube resolveStreamUrl ($clientName) error for $videoId", e)
            null
        }
    }

    private val cleanVideoClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun buildCleanVideoContext(clientName: String): JSONObject {
        val clientObj = JSONObject()
        val root = JSONObject()
        when (clientName.uppercase()) {
            "ANDROID_VR" -> {
                clientObj.put("clientName", "ANDROID_VR")
                clientObj.put("clientVersion", "1.61.48")
                clientObj.put("deviceMake", "Oculus")
                clientObj.put("deviceModel", "Quest 3")
                clientObj.put("osName", "Android")
                clientObj.put("osVersion", "12L")
                clientObj.put("androidSdkVersion", 32)
            }
            "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> {
                clientObj.put("clientName", "TVHTML5_SIMPLY_EMBEDDED_PLAYER")
                clientObj.put("clientVersion", "2.0")
                clientObj.put("clientScreen", "EMBED")
                root.put("thirdParty", JSONObject().put("embedUrl", "https://www.youtube.com/"))
            }
            "IOS" -> {
                clientObj.put("clientName", "IOS")
                clientObj.put("clientVersion", "20.10.4")
                clientObj.put("deviceMake", "Apple")
                clientObj.put("deviceModel", "iPhone16,2")
                clientObj.put("osName", "iPhone")
                clientObj.put("osVersion", "18.3.2.22D82")
            }
            else -> {
                clientObj.put("clientName", "WEB")
                clientObj.put("clientVersion", "2.20260301.00.00")
                clientObj.put("platform", "DESKTOP")
            }
        }
        clientObj.put("hl", "en")
        clientObj.put("gl", SettingsManager.contentRegion)
        root.put("client", clientObj)
        return root
    }

    private suspend fun postCleanYouTubeJson(url: String, body: JSONObject, ua: String): JSONObject? =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                    .header("User-Agent", ua)
                    .header("Content-Type", "application/json")
                    .build()
                cleanVideoClient.newCall(request).await().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "YouTube POST HTTP ${resp.code} for $url")
                        return@use null
                    }
                    val s = resp.body?.string().orEmpty()
                    if (s.isNotBlank()) JSONObject(s) else null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Clean YouTube POST error: ${e.message}")
                null
            }
        }

    suspend fun resolveVideoStreamUrl(
        videoId: String,
        clientName: String = "ANDROID_VR",
    ): ResolvedStream? = resolveVideoStreamCandidates(videoId, clientName).firstOrNull()

    suspend fun resolveVideoStreamCandidates(
        videoId: String,
        clientName: String = "ANDROID_VR",
    ): List<ResolvedStream> = withContext(Dispatchers.IO) {
        try {
            val ua = when (clientName.uppercase()) {
                "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; Quest 3)"
                "IOS" -> "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
                "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
                else -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
            }

            val body = JSONObject().apply {
                put("context", buildCleanVideoContext(clientName))
                put("videoId", videoId)
                put("racyCheckOk", true)
                put("contentCheckOk", true)
            }

            val json = postCleanYouTubeJson(
                url = "https://www.youtube.com/youtubei/v1/player?key=$PUBLIC_KEY&prettyPrint=false",
                body = body,
                ua = ua,
            ) ?: return@withContext emptyList()

            val streamingData = json.optJSONObject("streamingData") ?: return@withContext emptyList()
            val rawCandidates = mutableListOf<Pair<Int, ResolvedStream>>()

            // Priority 1: Muxed `formats` (e.g., itag 18 MP4) — rarely triggers YouTube's 403 PoToken wall
            streamingData.optJSONArray("formats")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val fmt = arr.getJSONObject(i)
                    val mime = fmt.optString("mimeType")
                    val url = fmt.optString("url")
                    if (!mime.startsWith("video/mp4") || url.isBlank()) continue
                    rawCandidates += 300 to ResolvedStream(
                        url = url,
                        clientName = "$clientName-muxed",
                        headers = mapOf("User-Agent" to ua),
                        expiresAtMs = parseExpiry(url),
                        label = mime.substringBefore(";"),
                    )
                }
            }

            // Priority 2: HLS Manifest (common on IOS client; requires media3-exoplayer-hls)
            val hlsUrl = streamingData.optString("hlsManifestUrl")
            if (hlsUrl.isNotBlank()) {
                rawCandidates += 200 to ResolvedStream(
                    url = hlsUrl,
                    clientName = "$clientName-hls",
                    headers = mapOf("User-Agent" to ua),
                    expiresAtMs = parseExpiry(hlsUrl),
                    label = "application/x-mpegURL",
                )
            }

            // Priority 3: Adaptive H.264 360p-720p MP4 fallback
            streamingData.optJSONArray("adaptiveFormats")?.let { arr ->
                var bestAdaptive: ResolvedStream? = null
                var bestScore = Long.MIN_VALUE
                for (i in 0 until arr.length()) {
                    val fmt = arr.getJSONObject(i)
                    val mime = fmt.optString("mimeType")
                    val url = fmt.optString("url")
                    if (!mime.startsWith("video/mp4") || url.isBlank()) continue
                    if (!mime.contains("avc1", ignoreCase = true)) continue
                    val height = fmt.optInt("height", 0)
                    val score = when (height) {
                        in 360..720 -> 300_000L
                        in 721..1080 -> 150_000L
                        else -> 50_000L
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestAdaptive = ResolvedStream(
                            url = url,
                            clientName = "$clientName-dash",
                            headers = mapOf("User-Agent" to ua),
                            expiresAtMs = parseExpiry(url),
                            label = mime.substringBefore(";"),
                        )
                    }
                }
                if (bestAdaptive != null) rawCandidates += 100 to bestAdaptive
            }

            // Probe with GET Range: bytes=0-1 so 403 URLs are dropped immediately before ExoPlayer tries them
            val verified = mutableListOf<ResolvedStream>()
            for ((_, stream) in rawCandidates.sortedByDescending { it.first }) {
                val isHls = stream.label == "application/x-mpegURL" || stream.url.contains(".m3u8")
                if (probeVideoUrl(stream.url, ua, isHls)) {
                    verified += stream
                    if (verified.size >= 2) break
                }
            }
            verified
        } catch (e: Exception) {
            Log.w(TAG, "resolveVideoStreamCandidates($clientName) error for $videoId: ${e.message}")
            emptyList()
        }
    }

    /**
     * Probes ~75% into the media file instead of byte 0 so 60s-capped (tokenless ANDROID_VR/IOS)
     * streams fail immediately with HTTP 403 instead of playing 1 minute and freezing.
     */
    private fun probeVideoUrlPastCutoff(url: String, ua: String, isHls: Boolean): Boolean {
        if (isHls) return probeVideoUrl(url, ua, isHls = true)

        val clen = runCatching {
            Uri.parse(url).getQueryParameter("clen")?.toLongOrNull()
        }.getOrNull()

        // Probe at 75% of file length (or byte 2.5 MB if clen missing) to cross GVS's ~60s free window
        val probeStart = when {
            clen != null && clen > 1_500_000L -> (clen * 3L) / 4L
            else -> 2_500_000L
        }
        val probeEnd = probeStart + 1_023L

        return runCatching {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", ua)
                .header("Range", "bytes=$probeStart-$probeEnd")
                .header("Accept-Encoding", "identity")
                .build()

            cleanVideoClient.newCall(req).execute().use { resp ->
                val ok = resp.code == 206 || resp.code == 200
                if (!ok) {
                    Log.w("InnerTubeVideo", "Deep-range probe rejected (HTTP ${resp.code}) at byte $probeStart")
                }
                ok
            }
        }.getOrDefault(false)
    }

    private fun probeVideoUrl(url: String, ua: String, isHls: Boolean): Boolean {
        return try {
            val reqBuilder = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", ua)
            if (!isHls) {
                reqBuilder.header("Range", "bytes=0-1")
            }
            cleanVideoClient.newCall(reqBuilder.build()).execute().use { resp ->
                val ok = resp.code in 200..299 || resp.code == 206
                if (!ok) Log.w(TAG, "Probe rejected HTTP ${resp.code} for ${url.take(65)}")
                ok
            }
        } catch (e: Exception) {
            Log.w(TAG, "Probe failed: ${e.message}")
            false
        }
    }

    private fun parseExpiry(url: String): Long {
        val seconds = runCatching { android.net.Uri.parse(url).getQueryParameter("expire")?.toLong() }
            .getOrNull()
            ?: return 0L
        return seconds * 1000L
    }

    data class PlaybackTracking(
        val playbackUrl: String,
        val atrUrl: String?,
        val watchtimeUrl: String?,
        val atrAfterSeconds: Int = 5
    )

    fun newCpn(): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        return (1..16).map { chars.random() }.joinToString("")
    }

    suspend fun playbackTracking(videoId: String): PlaybackTracking? = withContext(Dispatchers.IO) {
        try {
            val endpoint = "https://www.youtube.com/youtubei/v1/player?key=$PUBLIC_KEY"
            val body = JSONObject().apply {
                put("context", buildClientContextFor("ANDROID"))
                put("videoId", videoId)
            }
            val request = Request.Builder()
                .url(endpoint)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).await().use { resp ->
                val json = JSONObject(resp.body?.string().orEmpty())
                val playbackReporting = json.optJSONObject("playbackReporting") ?: return@use null
                val trackingUrl = playbackReporting.optJSONObject("videostatsPlaybackUrl")?.optString("baseUrl") ?: return@use null
                val atrUrl = playbackReporting.optJSONObject("atrUrl")?.optString("baseUrl")
                val watchtimeUrl = playbackReporting.optJSONObject("videostatsWatchtimeUrl")?.optString("baseUrl")

                PlaybackTracking(
                    playbackUrl = trackingUrl,
                    atrUrl = atrUrl,
                    watchtimeUrl = watchtimeUrl
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "playbackTracking error for $videoId: ${e.message}")
            null
        }
    }

    suspend fun pingPlayback(url: String, cpn: String): Int = withContext(Dispatchers.IO) {
        try {
            val pingUrl = if (url.contains("?")) "$url&cpn=$cpn" else "$url?cpn=$cpn"
            val request = Request.Builder().url(pingUrl).build()
            client.newCall(request).await().use { it.code }
        } catch (e: Exception) {
            -1
        }
    }

    suspend fun pingAtr(url: String, cpn: String): Int = withContext(Dispatchers.IO) {
        try {
            val pingUrl = if (url.contains("?")) "$url&cpn=$cpn" else "$url?cpn=$cpn"
            val request = Request.Builder().url(pingUrl).build()
            client.newCall(request).await().use { it.code }
        } catch (e: Exception) {
            -1
        }
    }

    suspend fun pingWatchtime(url: String, cpn: String, positionSec: Long, final: Boolean): Int = withContext(Dispatchers.IO) {
        try {
            val query = "&cpn=$cpn&cmt=$positionSec" + if (final) "&final=1" else ""
            val pingUrl = if (url.contains("?")) "$url$query" else "$url?$query"
            val request = Request.Builder().url(pingUrl).build()
            client.newCall(request).await().use { it.code }
        } catch (e: Exception) {
            -1
        }
    }

    // ---------- Networking ----------

    /** Cancellable OkHttp call: cancelling the coroutine (e.g. a timeout) really aborts the request. */
    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) cont.resume(response) else response.close()
            }

            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }
        })
    }

    /** Single POST helper used by browse, continuation and search. Returns parsed JSON or null on failure. */
    private suspend fun postJson(endpoint: String, body: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        postJsonUrl("$BASE_URL$endpoint?key=$PUBLIC_KEY", body)
    }

    private suspend fun postJsonUrl(url: String, body: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(url)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).await().use { resp ->
                val s = resp.body?.string().orEmpty()
                if (s.isNotBlank()) JSONObject(s) else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "InnerTube request error: ${e.message}")
            null
        }
    }

    /** Raw browse call → parsed JSON root, or null on failure. Shared by every browse-based fetch below. */
    private suspend fun browseRaw(browseId: String, params: String? = null): JSONObject? =
        postJson("browse", JSONObject().apply {
            put("context", buildClientContext())
            put("browseId", browseId)
            if (!params.isNullOrBlank()) put("params", params)
        })

    /**
     * Continuation call — same "browse" endpoint, but keyed by a continuation token instead of
     * a browseId. Home (FEmusic_home) is paginated: the first browseRaw() response only holds
     * the first handful of carousels, and the rest ride behind a token buried in that response.
     */
    private suspend fun browseContinuation(continuation: String): JSONObject? =
        postJson("browse", JSONObject().apply {
            put("context", buildClientContext())
            put("continuation", continuation)
        })

    private suspend fun searchRaw(query: String, params: String): JSONObject? =
        postJson("search", JSONObject().apply {
            put("context", buildClientContext())
            put("query", query)
            put("params", params)
        })

    private suspend fun searchYouTubeRaw(query: String, params: String?): JSONObject? {
        val body = JSONObject().apply {
            put("context", buildCleanVideoContext("WEB"))
            put("query", query)
            if (!params.isNullOrBlank()) put("params", params)
        }
        return postCleanYouTubeJson(
            url = "https://www.youtube.com/youtubei/v1/search?key=$PUBLIC_KEY&prettyPrint=false",
            body = body,
            ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        )
    }

    private suspend fun searchContinuationRaw(continuation: String): JSONObject? =
        postJson("search", JSONObject().apply {
            put("context", buildClientContext())
            put("continuation", continuation)
        })

    /**
     * Finds the first page-level "load more" token in a browse response. InnerTube tucks these
     * under a few different keys depending on endpoint/version — continuationCommand.token is
     * the current shape for the trailing continuationItemRenderer entries this endpoint uses;
     * nextContinuationData/reloadContinuationData are the older shapes some responses still use.
     */
    private fun findContinuationToken(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("continuationCommand")?.optString("token")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("nextContinuationData")?.optString("continuation")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                node.optJSONObject("reloadContinuationData")?.optString("continuation")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
                for (key in node.keys()) {
                    findContinuationToken(node.opt(key))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findContinuationToken(node.opt(i))?.let { return it }
                }
            }
            else -> Unit
        }
        return null
    }

    /**
     * Streams shelves page by page: parses the first page, emits it via [onPage], then follows
     * continuation tokens (capped at [maxPages]) emitting each further page as it arrives.
     * Lets the UI show the first carousels while later pages are still loading.
     */
    suspend fun streamShelves(
        browseId: String,
        maxPages: Int = 3,
        allowPersonalShelves: Boolean = (browseId == "FEmusic_home"),
        onPage: (List<InnerTubeShelf>) -> Unit
    ) {
        var root = browseRaw(browseId) ?: return
        var pages = 0
        while (true) {
            val (shelves, token) = withContext(Dispatchers.Default) {
                parseShelvesFromJson(root, allowPersonalShelves = allowPersonalShelves)
                    .filter { it.tracks.isNotEmpty() || it.playlists.isNotEmpty() } to findContinuationToken(root)
            }
            if (shelves.isNotEmpty()) onPage(shelves)
            if (token == null || ++pages > maxPages) break
            root = browseContinuation(token) ?: break
        }
    }

    /** Non-streaming version: collects every page and returns all shelves at once. */
    private suspend fun fetchAllShelves(firstRoot: JSONObject?, maxPages: Int = 3): List<InnerTubeShelf> {
        if (firstRoot == null) return emptyList()
        val shelves = mutableListOf<InnerTubeShelf>()
        withContext(Dispatchers.Default) { shelves.addAll(parseShelvesFromJson(firstRoot)) }

        var token = withContext(Dispatchers.Default) { findContinuationToken(firstRoot) }
        var pages = 0
        while (token != null && pages < maxPages) {
            val next = browseContinuation(token) ?: break
            withContext(Dispatchers.Default) { shelves.addAll(parseShelvesFromJson(next)) }
            token = withContext(Dispatchers.Default) { findContinuationToken(next) }
            pages++
        }
        return shelves
    }

    // ---------- Public API ----------

    /** Fetch logged-in user's real Google/YouTube account display name. */
    suspend fun fetchAccountName(): String? = withContext(Dispatchers.IO) {
        try {
            val root = browseRaw("FEmusic_library_landing") ?: browseRaw("FEmusic_liked_playlists") ?: browseRaw("FEmusic_account")
            val header = root?.optJSONObject("header")?.optJSONObject("musicHeaderRenderer")
            val runs = header?.optJSONObject("title")?.optJSONArray("runs")
            val name = runs?.optJSONObject(0)?.optString("text")?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            if (name != null) return@withContext name

            val accountMenu = root?.optJSONObject("accountMenu")
            val menuHeader = accountMenu?.optJSONObject("accountHeaderRenderer")
            val menuName = menuHeader?.optJSONObject("accountName")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            menuName
        } catch (e: Exception) {
            null
        }
    }

    /** Fetches real-time YouTube Music Radio songs generated for a given track/videoId. */
    suspend fun getRadioTracks(videoId: String): List<Track> = withContext(Dispatchers.IO) {
        try {
            val cleanId = videoId.removePrefix("yt_")
            val body = JSONObject().apply {
                put("context", buildClientContext())
                put("videoId", cleanId)
            }
            val root = postJson("next", body) ?: return@withContext emptyList()
            parseContentFromJson(root).tracks
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch YouTube radio for $videoId: ${e.message}")
            emptyList()
        }
    }

    /** Fetch YouTube's "Most replayed" heatmap curve for a video ID. */
    suspend fun fetchHeatmap(videoId: String): Heatmap? = withContext(Dispatchers.IO) {
        try {
            val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")
            if (cleanId.isBlank()) return@withContext null
            val body = JSONObject().apply {
                put("context", buildClientContext())
                put("videoId", cleanId)
            }
            val root = postJson("next", body) ?: return@withContext null
            BestPartCalculator.parseHeatmap(root)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch heatmap for $videoId: ${e.message}")
            null
        }
    }

    /** Fetch user's Liked Songs from YouTube Music account (`LM` or `FEmusic_liked_videos`). */
    suspend fun fetchUserLikedSongs(): List<Track> = withContext(Dispatchers.IO) {
        val root = browseRaw("LM") ?: browseRaw("FEmusic_liked_videos") ?: return@withContext emptyList()
        parseContentFromJson(root).tracks
    }

    /** Fetch user's saved/created playlists from YouTube Music account. */
    suspend fun fetchUserPlaylists(): List<Album> = withContext(Dispatchers.IO) {
        val root = browseRaw("FEmusic_liked_playlists") ?: browseRaw("FEmusic_library_landing") ?: return@withContext emptyList()
        val parsed = parseContentFromJson(root)
        parsed.playlists.map { tile ->
            Album(
                id = tile.browseId,
                title = tile.title,
                artist = tile.subtitle.ifBlank { "YouTube Playlist" },
                coverUrl = tile.thumbnailUrl
            )
        }
    }

    /** Back-compat: track-rows only (existing call sites that only ever expected songs keep working). */
    suspend fun browse(browseId: String): List<Track> =
        browseRaw(browseId)?.let { withContext(Dispatchers.Default) { parseContentFromJson(it).tracks } } ?: emptyList()

    private suspend fun browseAllTracks(browseId: String, maxPages: Int = 20): List<Track> {
        var root = browseRaw(browseId) ?: return emptyList()
        val tracks = mutableListOf<Track>()
        var pages = 0
        while (true) {
            val (pageTracks, continuation) = withContext(Dispatchers.Default) {
                parseContentFromJson(root).tracks to findContinuationToken(root)
            }
            tracks.addAll(pageTracks)
            if (continuation.isNullOrBlank() || ++pages >= maxPages) break
            root = browseContinuation(continuation) ?: break
        }
        return tracks.distinctBy { it.id }
    }

    suspend fun browseWithParams(browseId: String, params: String? = null): List<Track> =
        browseRaw(browseId, params)?.let { withContext(Dispatchers.Default) { parseContentFromJson(it).tracks } } ?: emptyList()

    suspend fun getMoodsAndGenres(): Map<String, List<GenreChip>> {
        val root = browseRaw("FEmusic_moods_and_genres") ?: return emptyMap()
        return withContext(Dispatchers.Default) {
            val sections = LinkedHashMap<String, MutableList<GenreChip>>()
            walkGridSections(root, sections)
            sections
        }
    }

    /**
     * Tap a chip → its shelves. Genre/mood pages, like Home, are made of several named
     * carousels (e.g. a top mix, new releases, a charts row) — parse each one separately
     * instead of pooling the whole page into a single shelf.
     */
    suspend fun getGenreShelves(chip: GenreChip): List<InnerTubeShelf> = withContext(Dispatchers.IO) {
        if (chip.title.equals("Nepali", ignoreCase = true) || (chip.title.isNotBlank() && chip.browseId.isBlank())) {
            val albums = YouTubeRepository.searchPlaylists("Nepali Top Hits 2024 2025")
            val tracks = searchSongs("Nepali Top Hits")
            val playlists = albums.map { PlaylistTile(browseId = it.id, title = it.title, subtitle = it.artist, thumbnailUrl = it.coverUrl) }
            if (tracks.isNotEmpty() || playlists.isNotEmpty()) {
                return@withContext listOf(InnerTubeShelf(title = "Nepali Top Hits", tracks = tracks, playlists = playlists))
            }
        }

        val root = browseRaw(chip.browseId, chip.params) ?: return@withContext emptyList()

        val namedShelves = parseShelvesFromJson(root)
        if (namedShelves.isNotEmpty()) return@withContext namedShelves

        // Fallback: some genre/mood pages have no headered carousels at all (just one flat
        // grid/list with no title node) — surface it as a single shelf under the chip's own name.
        val content = parseContentFromJson(root)
        if (content.tracks.isEmpty() && content.playlists.isEmpty()) return@withContext emptyList()
        listOf(InnerTubeShelf(title = chip.title, tracks = content.tracks, playlists = content.playlists))
    }

    /** Back-compat single-shelf version, if any other call site still expects one shelf. */
    suspend fun getGenreShelf(chip: GenreChip): InnerTubeShelf {
        val shelves = getGenreShelves(chip)
        return shelves.firstOrNull() ?: InnerTubeShelf(title = chip.title, tracks = emptyList())
    }

    /**
     * Tap a playlist/album TILE → its tracks. Tile browseIds come straight from InnerTube's
     * own navigationEndpoint and are already fully-qualified (e.g. "VLPL..." for a playlist,
     * "MPREb_..." for an album) — pass them through as-is.
     */
    suspend fun getPlaylistTracks(browseId: String): List<Track> {
        val cleanId = browseId.removePrefix("yt_pl_")
        val finalBrowseId = when {
            cleanId.startsWith("PL") -> "VL$cleanId"
            cleanId.startsWith("RD") -> "VL$cleanId"
            else -> cleanId
        }
        val tracks = browseAllTracks(finalBrowseId)
        if (tracks.isNotEmpty()) return tracks
        return browseAllTracks(cleanId)
    }

    /** For a raw playlist ID a user pasted from a youtube.com/playlist?list=PLxxxx URL. */
    suspend fun openPastedPlaylistUrl(rawPlaylistId: String): List<Track> {
        val id = if (rawPlaylistId.startsWith("VL")) rawPlaylistId else "VL$rawPlaylistId"
        return browse(id)
    }

    /**
     * Fetches official time-synced lyrics from YouTube Music for a lyric browse ID (e.g. MPLYt_...).
     * Converts native timed lyrics into LRC string format ([mm:ss.xx] Text).
     */
    suspend fun getYouTubeMusicLyrics(lyricBrowseId: String): String? = withContext(Dispatchers.IO) {
        val cleanId = lyricBrowseId.removePrefix("yt_").trim()
        val root = browseRaw(cleanId) ?: return@withContext null

        val sb = java.lang.StringBuilder()
        walkForTimedLyrics(root, sb)

        val lrcResult = sb.toString().trim()
        if (lrcResult.isNotBlank()) {
            return@withContext lrcResult
        }

        // Fallback: Check plain lyrics description shelf
        val plainText = extractDescriptionShelfText(root)
        plainText?.takeIf { it.isNotBlank() }
    }

    private fun walkForTimedLyrics(node: Any?, sb: java.lang.StringBuilder) {
        when (node) {
            is JSONObject -> {
                val timedLyrics = node.optJSONObject("musicTimedLyricsRenderer")
                    ?: node.optJSONObject("timedLyricsRenderer")
                if (timedLyrics != null) {
                    val lines = timedLyrics.optJSONArray("timedLyricsData")
                        ?: timedLyrics.optJSONArray("lines")
                    if (lines != null) {
                        for (i in 0 until lines.length()) {
                            val lineObj = lines.optJSONObject(i) ?: continue
                            val text = lineObj.optString("lyricLine")
                                .ifBlank { lineObj.optJSONObject("line")?.optString("text").orEmpty() }
                            val cue = lineObj.optJSONObject("cueRange")
                            val startMs = cue?.optString("startTimeMilliseconds")?.toLongOrNull()
                                ?: cue?.optLong("startTimeMilliseconds")
                                ?: lineObj.optLong("startTimeMs", -1L)

                            if (text.isNotBlank() && startMs >= 0L) {
                                val min = startMs / 60000L
                                val sec = (startMs % 60000L) / 1000L
                                val ms = (startMs % 1000L) / 10L
                                sb.append(String.format(Locale.US, "[%02d:%02d.%02d] %s\n", min, sec, ms, text))
                            }
                        }
                    }
                }
                node.keys().forEach { key -> walkForTimedLyrics(node.opt(key), sb) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) walkForTimedLyrics(node.opt(i), sb)
            }
            else -> Unit
        }
    }

    private fun extractDescriptionShelfText(node: Any?): String? {
        if (node !is JSONObject) return null
        val shelf = node.optJSONObject("musicDescriptionShelfRenderer")
        if (shelf != null) {
            val description = shelf.optJSONObject("description")?.optJSONArray("runs")
            if (description != null) {
                val sb = java.lang.StringBuilder()
                for (i in 0 until description.length()) {
                    sb.append(description.optJSONObject(i)?.optString("text").orEmpty())
                }
                return sb.toString().trim()
            }
        }
        return null
    }

    suspend fun searchSongs(query: String): List<Track> {
        return searchCleanSongs(query)
    }

    suspend fun searchVideos(query: String, maxPages: Int = 3): List<Track> {
        if (query.isBlank()) return emptyList()
        return withContext(Dispatchers.IO) {
            val results = linkedMapOf<String, Track>()
            // FIX: raw base64 "EgIQAQ==" (NOT URL-encoded "EgIQAQ%3D%3D") inside JSON body
            var root = searchYouTubeRaw(query, "EgIQAQ==") ?: searchYouTubeRaw(query, null)
                ?: return@withContext emptyList()
            var pages = 0

            while (true) {
                withContext(Dispatchers.Default) {
                    walkVideoSearchResults(root) { track -> results.putIfAbsent(track.id, track) }
                }
                val token = findContinuationToken(root)
                if (token.isNullOrBlank() || ++pages >= maxPages) break
                root = searchYouTubeContinuationRaw(token) ?: break
            }
            results.values.toList()
        }
    }

    private suspend fun searchYouTubeContinuationRaw(continuation: String): JSONObject? {
        val body = JSONObject().apply {
            put("context", buildCleanVideoContext("WEB"))
            put("continuation", continuation)
        }
        return postCleanYouTubeJson(
            url = "https://www.youtube.com/youtubei/v1/search?key=$PUBLIC_KEY&prettyPrint=false",
            body = body,
            ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        )
    }

    private val NON_MV_TITLE_REGEX = Regex("""(?i)\b(lyric|lyrics|audio|visualizer|full\s+album|live|reaction|instrumental|karaoke|cover|remix|slowed|reverb|podcast|behind\s+the\s+scenes|making\s+of|teaser|trailer)\b""")
    private val LIKELY_MV_TITLE_REGEX = Regex("""(?i)\b(official\s+music\s+video|official\s+video|music\s+video|m/?v)\b""")

    /**
     * Finds the best genuine Official Music Video ID on YouTube for any track
     * (used when the user enables Video Mode on an ATV audio track or Spotify track).
     */
    suspend fun findOfficialMusicVideoId(
        cleanTitle: String,
        primaryArtist: String,
    ): String? = withContext(Dispatchers.IO) {
        if (cleanTitle.isBlank()) return@withContext null

        val query = buildString {
            append(cleanTitle)
            if (primaryArtist.isNotBlank()) {
                append(" ")
                append(primaryArtist)
            }
            append(" official music video")
        }

        val body = JSONObject().apply {
            put("context", buildCleanVideoContext("ANDROID_VR"))
            put("query", query)
        }

        val root = postCleanYouTubeJson(
            url = "https://www.youtube.com/youtubei/v1/search?key=$PUBLIC_KEY&prettyPrint=false",
            body = body,
            ua = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; Quest 3)",
        ) ?: return@withContext null

        val candidates = mutableListOf<Pair<Int, String>>()
        collectVideoSearchHits(root, cleanTitle, primaryArtist, candidates)

        candidates
            .distinctBy { it.second }
            .maxByOrNull { it.first }
            ?.second
    }

    private fun collectVideoSearchHits(
        node: Any?,
        targetTitle: String,
        targetArtist: String,
        out: MutableList<Pair<Int, String>>,
    ) {
        if (out.size >= 16) return
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("videoRenderer")
                    ?: node.optJSONObject("compactVideoRenderer")
                if (renderer != null) {
                    val vid = renderer.optString("videoId")
                    if (vid.length == 11) {
                        val title = renderer.optJSONObject("title")?.let { t ->
                            t.optString("simpleText").ifBlank {
                                t.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                            }
                        }.orEmpty()

                        val channel = renderer.optJSONObject("ownerText")
                            ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()

                        val score = scoreMusicVideoHit(title, channel, targetTitle, targetArtist)
                        if (score > 0) {
                            out += score to vid
                        }
                    }
                }
                node.keys().forEach { k -> collectVideoSearchHits(node.opt(k), targetTitle, targetArtist, out) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectVideoSearchHits(node.opt(i), targetTitle, targetArtist, out)
                }
            }
        }
    }

    private fun scoreMusicVideoHit(
        title: String,
        channel: String,
        targetTitle: String,
        targetArtist: String,
    ): Int {
        val cleanT = title.lowercase(Locale.ROOT)
        val cleanC = channel.lowercase(Locale.ROOT)
        val targetT = targetTitle.lowercase(Locale.ROOT).trim()
        val primaryA = targetArtist.lowercase(Locale.ROOT)
            .split("&", ",", "ft.", "feat.", "with").firstOrNull()?.trim().orEmpty()

        // 1. MUST match primary artist in title or channel name
        val artistMatched = primaryA.isBlank() || cleanT.contains(primaryA) || cleanC.contains(primaryA) ||
                (primaryA.length >= 3 && (cleanT.contains(primaryA.take(4)) || cleanC.contains(primaryA.take(4))))
        if (!artistMatched) return -1

        // 2. MUST match song title
        val titleWords = targetT.split(Regex("""\s+""")).filter { it.length >= 2 }
        val titleMatched = titleWords.isEmpty() || titleWords.any { cleanT.contains(it) }
        if (!titleMatched) return -1

        // 3. Reject topic channels & non-MV junk
        if (cleanC.endsWith(" - topic")) return -1
        if (NON_MV_TITLE_REGEX.containsMatchIn(title)) return -1

        // 4. Calculate relevance & quality score
        var score = 100
        if (cleanC.contains("vevo")) score += 50
        if (primaryA.isNotBlank() && cleanC.contains(primaryA)) score += 30
        if (LIKELY_MV_TITLE_REGEX.containsMatchIn(title)) score += 40
        if (cleanT.contains("official video") || cleanT.contains("official music video")) score += 30
        return score
    }

    /**
     * Extracts ALL credited artists from a YouTube Music `runs` array
     * (e.g., "Khan & Noor & Yaani Karnawat") instead of stopping at the first run.
     */
    fun extractAllArtistsFromRuns(runs: JSONArray?): String {
        if (runs == null || runs.length() == 0) return ""

        val linkedArtists = mutableListOf<String>()
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text").trim()
            if (text.isBlank()) continue

            val browseEndpoint = run.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            val browseId = browseEndpoint?.optString("browseId").orEmpty()
            val pageType = browseEndpoint
                ?.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
                .orEmpty()

            val isArtist = pageType == "MUSIC_PAGE_TYPE_ARTIST" ||
                pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" ||
                browseId.startsWith("UC")

            if (isArtist) {
                linkedArtists.add(text.removeSuffix(" - Topic").trim())
            }
        }

        val segments = mutableListOf<MutableList<JSONObject>>()
        var current = mutableListOf<JSONObject>()
        for (i in 0 until runs.length()) {
            val run = runs.optJSONObject(i) ?: continue
            val text = run.optString("text")
            if (text.contains("•") || text.contains("·")) {
                if (current.isNotEmpty()) {
                    segments.add(current)
                    current = mutableListOf()
                }
            } else {
                current.add(run)
            }
        }
        if (current.isNotEmpty()) segments.add(current)

        val ignoredLabels = setOf("song", "video", "single", "ep", "album", "playlist", "podcast", "episode")
        val durationOrStatsRegex = Regex("""(?i)^(\d+:\d{2}(:\d{2})?|[\d.,]+[kmb]?\s*(plays|views|listeners|songs|subscribers)|\d{4})$""")

        for (seg in segments) {
            val hasAlbumLink = seg.any { r ->
                val bid = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                bid.startsWith("MPREb") || bid.startsWith("OLAK")
            }
            if (hasAlbumLink) continue

            val hasArtistLink = seg.any { r ->
                val bid = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                bid.startsWith("UC")
            }

            val joined = seg.joinToString("") { it.optString("text") }
                .replace(Regex("""\s+"""), " ")
                .removeSuffix(" - Topic")
                .trim()

            if (joined.isBlank()) continue
            if (joined.lowercase(Locale.ROOT) in ignoredLabels) continue
            if (durationOrStatsRegex.matches(joined)) continue

            if (hasArtistLink) return joined
        }

        if (linkedArtists.isNotEmpty()) {
            return linkedArtists.distinct().joinToString(" & ")
        }

        return segments.firstNotNullOfOrNull { seg ->
            val joined = seg.joinToString("") { it.optString("text") }.removeSuffix(" - Topic").trim()
            joined.takeIf {
                it.isNotBlank() &&
                    it.lowercase(Locale.ROOT) !in ignoredLabels &&
                    !durationOrStatsRegex.matches(it)
            }
        }.orEmpty()
    }

    suspend fun fetchFullArtistCredits(videoId: String): String? = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")
        if (cleanId.length != 11) return@withContext null

        val body = JSONObject().apply {
            put("context", JSONObject().put("client", JSONObject().apply {
                put("clientName", "WEB_REMIX")
                put("clientVersion", "1.20260301.01.00")
                put("hl", "en")
                put("gl", SettingsManager.contentRegion)
            }))
            put("videoId", cleanId)
            put("isAudioOnly", true)
        }

        val root = postCleanYouTubeJson(
            url = "https://music.youtube.com/youtubei/v1/next?key=$PUBLIC_KEY&prettyPrint=false",
            body = body,
            ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
        ) ?: return@withContext null

        findPanelArtistRuns(root)?.let { runs ->
            extractAllArtistsFromRuns(runs).takeIf { it.isNotBlank() }
        }
    }

    private fun findPanelArtistRuns(node: Any?): JSONArray? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("playlistPanelVideoRenderer")?.let { panel ->
                    val runs = panel.optJSONObject("longBylineText")?.optJSONArray("runs")
                        ?: panel.optJSONObject("shortBylineText")?.optJSONArray("runs")
                    if (runs != null && runs.length() > 0) return runs
                }
                node.keys().forEach { k ->
                    findPanelArtistRuns(node.opt(k))?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findPanelArtistRuns(node.opt(i))?.let { return it }
                }
            }
        }
        return null
    }

    private fun walkVideoSearchResults(node: Any?, onTrack: (Track) -> Unit) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("videoRenderer")?.let(::extractVideoTrack)?.let(onTrack)
                node.keys().forEach { key -> walkVideoSearchResults(node.opt(key), onTrack) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) walkVideoSearchResults(node.opt(i), onTrack)
            }
        }
    }

    private fun extractVideoTrack(renderer: JSONObject): Track? {
        val videoId = renderer.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val titleNode = renderer.optJSONObject("title")
        val title = titleNode?.optString("simpleText")
            ?.takeIf { it.isNotBlank() }
            ?: titleNode?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                ?.takeIf { it.isNotBlank() }
            ?: return null
        val ownerNode = renderer.optJSONObject("ownerText")
            ?: renderer.optJSONObject("shortBylineText")
        val ownerRuns = ownerNode?.optJSONArray("runs")
        val artistStr = extractAllArtistsFromRuns(ownerRuns)
        val artist = ownerNode?.optString("simpleText")
            ?.takeIf { it.isNotBlank() }
            ?: artistStr.ifBlank { "" }
        val thumbnails = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbnail = thumbnails
            ?.optJSONObject((thumbnails.length() - 1).coerceAtLeast(0))
            ?.optString("url")
            .orEmpty()
        val duration = renderer.optJSONObject("lengthText")
            ?.optString("simpleText")
            .orEmpty()
            .split(":")
            .mapNotNull(String::toLongOrNull)
            .takeIf { it.isNotEmpty() }
            ?.fold(0L) { total, part -> total * 60 + part }
            ?: 0L

        return Track(
            id = "yt_$videoId",
            title = title,
            artist = artist,
            thumbnailUrl = YouTubeRepository.getHighResThumbnailUrl(thumbnail),
            durationMs = duration * 1_000L,
        )
    }

    private val JUNK_TITLE_PATTERNS = Regex(
        """(?i)\b(cover|karaoke|tribute|instrumental\s+version|slowed(\s+\+\s+reverb)?|remake|ringtone|8d\s+audio|bass\s+boosted|1\s*hour)\b"""
    )

    /**
     * Searches for songs with strict official channel verification and junk filtering.
     */
    suspend fun searchCleanSongs(query: String): List<Track> {
        val root = searchRaw(query, "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D") ?: return emptyList()

        return withContext(Dispatchers.Default) {
            val tracks = mutableListOf<Track>()
            walkCleanSearchContent(root, tracks, targetQuery = query)
            if (tracks.isNotEmpty()) {
                tracks.distinctBy { it.id }
            } else {
                parseContentFromJson(root).tracks
            }
        }
    }

    /**
     * Traverses search result renderers while filtering out amateur UGC and fake uploads.
     */
    private fun walkCleanSearchContent(
        node: Any?,
        tracksOut: MutableList<Track>,
        targetQuery: String
    ) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    val track = extractVerifiedTrack(renderer, targetQuery)
                    if (track != null) tracksOut.add(track)
                }
                node.keys().forEach { key ->
                    walkCleanSearchContent(node.opt(key), tracksOut, targetQuery)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    walkCleanSearchContent(node.opt(i), tracksOut, targetQuery)
                }
            }
            else -> Unit
        }
    }

    private fun extractVerifiedTrack(renderer: JSONObject, targetQuery: String): Track? {
        val videoId = renderer.optJSONObject("playlistItemData")?.optString("videoId")
            ?: renderer.optJSONObject("navigationEndpoint")
                ?.optJSONObject("watchEndpoint")?.optString("videoId")
            ?: return null

        if (videoId.isBlank()) return null

        val flexCols = renderer.optJSONArray("flexColumns") ?: return null

        // Column 0: Title
        val titleCol = flexCols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")
        val title = titleCol?.optJSONObject(0)?.optString("text") ?: return null

        // Column 1: Artist, Album, Duration
        val artistCol = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")
        val artist = artistCol?.optJSONObject(0)?.optString("text") ?: "Unknown Artist"

        // 1. Filter out amateur/fan/slowed-reverb garbage
        if (JUNK_TITLE_PATTERNS.containsMatchIn(title)) return null

        // 2. YT Music Studio Audio Preference (Filter out OMV music videos with intro skits when searching studio songs)
        val musicVideoType = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optJSONObject("watchEndpointMusicSupportedConfigs")
            ?.optJSONObject("watchEndpointMusicConfig")
            ?.optString("musicVideoType").orEmpty()

        if (SettingsManager.isPreferYtMusicStudioAudio) {
            val titleLower = title.lowercase()
            if (musicVideoType == "MUSIC_VIDEO_TYPE_OMV" &&
                (titleLower.contains("official video") || titleLower.contains("official mv") || titleLower.contains("music video"))
            ) {
                val queryLower = targetQuery.lowercase()
                if (!queryLower.contains("video") && !queryLower.contains("mv")) {
                    return null
                }
            }
        }

        // 2. Official Channel Verification:
        val artistEndpoint = artistCol?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
        val artistBrowseId = artistEndpoint?.optString("browseId").orEmpty()

        if (artistBrowseId.isBlank() && artist.length > 40) {
            return null // Drops long unformatted YouTube video titles
        }

        // 3. Extract High-Res Artwork
        val thumbnails = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val rawThumb = thumbnails?.optJSONObject(thumbnails.length() - 1)?.optString("url").orEmpty()
        val highResThumb = YouTubeRepository.getHighResThumbnailUrl(rawThumb)

        return Track(
            id = "yt_$videoId",
            title = title,
            artist = artist,
            thumbnailUrl = highResThumb
        )
    }

    /**
     * Searches for an artist and returns their official releases (Top Songs + Latest Drop),
     * falling back to clean song search if no verified artist profile is detected.
     */
    suspend fun searchArtistOfficialTracks(query: String): List<Track> = withContext(Dispatchers.IO) {
        // 1. Try finding a verified artist first
        val artists = searchArtists(query)
        val matchedArtist = artists.firstOrNull {
            it.name.equals(query.trim(), ignoreCase = true) ||
            it.name.contains(query.trim(), ignoreCase = true)
        }

        if (matchedArtist != null) {
            // Fetch the official artist page directly
            val artistPage = getArtistPage(matchedArtist.browseId)
            if (artistPage != null) {
                val officialList = mutableListOf<Track>()

                // Latest release comes first
                artistPage.latestRelease?.let { officialList.add(it) }

                // Followed by verified top songs
                officialList.addAll(artistPage.topSongs)

                if (officialList.isNotEmpty()) {
                    return@withContext officialList.distinctBy { it.id }
                }
            }
        }

        // Fallback: Clean generic search
        searchCleanSongs(query)
    }

    suspend fun searchCleanAlbums(query: String): List<Album> {
        val root = searchRaw(query, "EgWKAQIYAWoKEAMQBBAJEAoQBQ%3D%3D") ?: return emptyList()
        val yearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")

        return withContext(Dispatchers.Default) {
            parseContentFromJson(root).playlists.mapNotNull { tile ->
                val browseId = tile.browseId
                val subtitle = tile.subtitle
                val title = tile.title

                // 1. Must be an official album/EP/single (browseId MPREb_ / OLAK5uy_ or subtitle contains "Album"/"EP"/"Single")
                val isOfficialAlbum = browseId.startsWith("MPREb_") ||
                        browseId.startsWith("OLAK5uy_") ||
                        subtitle.contains("Album", ignoreCase = true) ||
                        subtitle.contains("EP", ignoreCase = true) ||
                        subtitle.contains("Single", ignoreCase = true)

                if (!isOfficialAlbum) return@mapNotNull null

                // 2. Reject third-party compilations, playlists, or YouTube noise
                if (subtitle.contains("Playlist", ignoreCase = true) || subtitle.contains("YouTube", ignoreCase = true)) {
                    return@mapNotNull null
                }

                // 3. Skip junk titles
                if (JUNK_TITLE_PATTERNS.containsMatchIn(title)) return@mapNotNull null

                val yearMatch = yearRegex.find(subtitle) ?: yearRegex.find(title)
                val yearStr = yearMatch?.value ?: ""

                val artistName = subtitle.split("•").firstOrNull()?.trim()
                    ?.takeIf { !it.equals("Album", ignoreCase = true) && !it.equals("EP", ignoreCase = true) && !it.equals("Single", ignoreCase = true) }
                    ?: query

                Album(
                    id = browseId,
                    title = title,
                    artist = artistName,
                    coverUrl = tile.thumbnailUrl,
                    year = yearStr.ifBlank { "Album" }
                )
            }.distinctBy { it.id }
        }
    }

    suspend fun searchOfficialArtistAlbums(query: String): List<Album> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val albumsList = mutableListOf<Album>()

        // 1. Try finding a verified artist first
        val artists = searchArtists(cleanQuery)
        val matchedArtist = artists.firstOrNull {
            it.name.equals(cleanQuery, ignoreCase = true) ||
            it.name.contains(cleanQuery, ignoreCase = true)
        }

        if (matchedArtist != null) {
            val page = getArtistPage(matchedArtist.browseId)
            if (page != null) {
                albumsList.addAll(page.albums)
                albumsList.addAll(page.singles)
            }
        }

        // 2. Combine with clean album search
        val cleanAlbums = searchCleanAlbums(cleanQuery)
        albumsList.addAll(cleanAlbums)

        albumsList.distinctBy { it.id }.distinctBy { it.title.lowercase().replace(Regex("[^a-z0-9]"), "") }
    }

    suspend fun searchArtists(query: String): List<ArtistResult> {
        val root = searchRaw(query, "EgWKAQIgAWoKEAMQBBAJEAoQBQ%3D%3D") ?: return emptyList()
        return withContext(Dispatchers.Default) {
            val out = mutableListOf<ArtistResult>()
            walkArtistResults(root, out)
            out.distinctBy { it.browseId }
        }
    }

    suspend fun getArtistPage(channelId: String): ParsedArtistPage? = withContext(Dispatchers.IO) {
        val cleanId = channelId.removePrefix("yt_artist_").removePrefix("yt_").removePrefix("artist_")
        val root = browseRaw(cleanId) ?: return@withContext null

        var artistName = ""
        var description = ""
        var photoUrl: String? = null
        var monthlyListeners: String? = null
        var latestRelease: Track? = null
        val topSongs = mutableListOf<Track>()
        val albums = mutableListOf<Album>()
        val singles = mutableListOf<Album>()
        val featuredPlaylists = mutableListOf<Album>()
        val similarArtists = mutableListOf<ArtistResult>()

        // 1. Parse Artist Header
        val header = root.optJSONObject("header")?.optJSONObject("musicImmersiveHeaderRenderer")
            ?: root.optJSONObject("header")?.optJSONObject("musicVisualHeaderRenderer")
            ?: root.optJSONObject("header")?.optJSONObject("musicHeaderRenderer")

        if (header != null) {
            artistName = header.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
            description = header.optJSONObject("description")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
            monthlyListeners = header.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
                ?.optJSONObject("subscriberCountText")
                ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                ?: header.optJSONObject("subtitle")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")

            val thumbs = header.optJSONObject("thumbnail")?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                ?: header.optJSONObject("foregroundThumbnail")?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val rawThumb = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
            if (rawThumb.isNotBlank()) {
                photoUrl = YouTubeRepository.getHighResThumbnailUrl(rawThumb)
            }
        }

        // 2. Parse Shelves by Header Title
        val tabs = root.optJSONObject("contents")
            ?.optJSONObject("singleColumnBrowseResultsRenderer")
            ?.optJSONArray("tabs")
        val sectionList = tabs?.optJSONObject(0)
            ?.optJSONObject("tabRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("sectionListRenderer")
            ?.optJSONArray("contents") ?: JSONArray()

        val yearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")

        for (i in 0 until sectionList.length()) {
            val section = sectionList.optJSONObject(i) ?: continue

            // Case A: Carousel Shelves (Albums, Singles, Playlists, Fans also like)
            val carousel = section.optJSONObject("musicCarouselShelfRenderer")
            if (carousel != null) {
                val title = carousel.optJSONObject("header")
                    ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                    ?.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                    ?.lowercase()?.trim() ?: ""

                val items = carousel.optJSONArray("contents") ?: JSONArray()

                when {
                    title.contains("latest release") || title.contains("new release") -> {
                        val firstItem = items.optJSONObject(0)?.optJSONObject("musicTwoRowItemRenderer")
                            ?: items.optJSONObject(0)?.optJSONObject("musicResponsiveListItemRenderer")
                        if (firstItem != null) {
                            latestRelease = extractTrack(firstItem)
                        }
                    }
                    title == "albums" || title.contains("albums") -> {
                        for (j in 0 until items.length()) {
                            val renderer = items.optJSONObject(j)?.optJSONObject("musicTwoRowItemRenderer") ?: continue
                            val tile = extractPlaylistTile(renderer) ?: continue
                            val yearMatch = yearRegex.find(tile.subtitle)
                            albums.add(
                                Album(
                                    id = tile.browseId,
                                    title = tile.title,
                                    artist = artistName.ifBlank { tile.subtitle },
                                    coverUrl = tile.thumbnailUrl,
                                    year = yearMatch?.value ?: "Album"
                                )
                            )
                        }
                    }
                    title.contains("singles") || title.contains("eps") -> {
                        for (j in 0 until items.length()) {
                            val renderer = items.optJSONObject(j)?.optJSONObject("musicTwoRowItemRenderer") ?: continue
                            val tile = extractPlaylistTile(renderer) ?: continue
                            val yearMatch = yearRegex.find(tile.subtitle)
                            singles.add(
                                Album(
                                    id = tile.browseId,
                                    title = tile.title,
                                    artist = artistName.ifBlank { tile.subtitle },
                                    coverUrl = tile.thumbnailUrl,
                                    year = yearMatch?.value ?: "Single"
                                )
                            )
                        }
                    }
                    title.contains("featured on") || title.contains("playlists") -> {
                        for (j in 0 until items.length()) {
                            val renderer = items.optJSONObject(j)?.optJSONObject("musicTwoRowItemRenderer") ?: continue
                            val tile = extractPlaylistTile(renderer) ?: continue
                            featuredPlaylists.add(
                                Album(
                                    id = tile.browseId,
                                    title = tile.title,
                                    artist = tile.subtitle,
                                    coverUrl = tile.thumbnailUrl,
                                    year = "Playlist"
                                )
                            )
                        }
                    }
                    title.contains("fans might also like") || title.contains("similar") -> {
                        for (j in 0 until items.length()) {
                            val renderer = items.optJSONObject(j)?.optJSONObject("musicTwoRowItemRenderer") ?: continue
                            val artistId = renderer.optJSONObject("navigationEndpoint")
                                ?.optJSONObject("browseEndpoint")?.optString("browseId").orEmpty()
                            val name = renderer.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                            val thumb = renderer.optJSONObject("thumbnailRenderer")?.optJSONObject("musicThumbnailRenderer")
                                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                            val rawThumb = thumb?.optJSONObject(thumb.length() - 1)?.optString("url").orEmpty()
                            if (artistId.isNotBlank() && name.isNotBlank()) {
                                similarArtists.add(ArtistResult(artistId, name, rawThumb))
                            }
                        }
                    }
                }
            }

            // Case B: Top Songs list (musicShelfRenderer)
            val shelf = section.optJSONObject("musicShelfRenderer")
            if (shelf != null) {
                val shelfTitle = shelf.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")?.lowercase() ?: ""
                if (shelfTitle.contains("top songs") || shelfTitle.contains("popular") || shelfTitle.contains("songs") || shelfTitle.isBlank()) {
                    val songContents = shelf.optJSONArray("contents") ?: JSONArray()
                    for (k in 0 until songContents.length()) {
                        val row = songContents.optJSONObject(k)?.optJSONObject("musicResponsiveListItemRenderer") ?: continue
                        val track = extractTrack(row) ?: continue
                        topSongs.add(track)
                    }
                }
            }
        }

        ParsedArtistPage(
            name = artistName,
            description = description,
            photoUrl = photoUrl,
            monthlyListeners = monthlyListeners,
            latestRelease = latestRelease,
            topSongs = topSongs.distinctBy { it.id }.take(10),
            albums = albums.distinctBy { it.id },
            singles = singles.distinctBy { it.id },
            featuredPlaylists = featuredPlaylists.distinctBy { it.id },
            similarArtists = similarArtists.distinctBy { it.browseId }
        )
    }

    suspend fun searchAlbums(query: String): List<Album> {
        val root = searchRaw(query, "EgWKAQIYAWoKEAMQBBAJEAoQBQ%3D%3D") ?: return emptyList()
        val yearRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b")
        return withContext(Dispatchers.Default) {
            parseContentFromJson(root).playlists.map { tile ->
                val yearMatch = yearRegex.find(tile.subtitle) ?: yearRegex.find(tile.title)
                val yearStr = yearMatch?.value ?: ""
                val artistName = if (tile.subtitle.isBlank() || tile.subtitle.contains("Album", ignoreCase = true) || tile.subtitle.contains("EP", ignoreCase = true) || tile.subtitle.contains("Single", ignoreCase = true) || tile.subtitle.contains("YouTube", ignoreCase = true)) {
                    query
                } else {
                    tile.subtitle
                }
                Album(
                    id = tile.browseId,
                    title = tile.title,
                    artist = artistName,
                    coverUrl = tile.thumbnailUrl,
                    year = yearStr
                )
            }
        }
    }

    /**
     * Searches for an album by artist/query, enforcing strict filtering & fallback
     * to avoid random albums from other artists sharing similar keywords.
     */
    suspend fun searchExactAlbum(searchQuery: String): List<Album> {
        if (searchQuery.isBlank()) return emptyList()

        // 1. Extract target album name (assuming format "Artist - Album Name" or query)
        val parts = searchQuery.split("-")
        val albumName = if (parts.size > 1) parts[1].trim() else searchQuery.trim()
        val artistName = if (parts.size > 1) parts[0].trim() else searchQuery.trim()

        // 2. Initial Search
        val allResults = searchAlbums(searchQuery)

        // 3. Strict Filtering & Deduplication
        val exactMatches = allResults.filter { album ->
            val titleLower = album.title.lowercase()
            val albumNameLower = albumName.lowercase()
            val artistNameLower = artistName.lowercase()

            titleLower.contains(albumNameLower) || titleLower.contains(artistNameLower) || album.artist.lowercase().contains(artistNameLower)
        }.distinctBy { it.title.lowercase().replace(Regex("[^a-z0-9]"), "") }

        // 4. Fallback: If no exact matches, search ONLY the album name
        if (exactMatches.isEmpty() && albumName.isNotBlank() && albumName != searchQuery) {
            val fallbackResults = searchAlbums(albumName)
            val fallbackMatches = fallbackResults.filter { album ->
                album.title.lowercase().contains(albumName.lowercase())
            }.distinctBy { it.title.lowercase().replace(Regex("[^a-z0-9]"), "") }

            if (fallbackMatches.isNotEmpty()) return fallbackMatches
        }

        return exactMatches.ifEmpty { allResults }
    }

    suspend fun searchPlaylists(query: String): List<Album> {
        val root = searchRaw(query, "EgWKAQIoAWoKEAMQBBAJEAoQBQ%3D%3D") ?: return emptyList()
        return withContext(Dispatchers.Default) {
            parseContentFromJson(root).playlists.map { tile ->
                Album(
                    id = tile.browseId,
                    title = tile.title,
                    artist = tile.subtitle.ifBlank { "YouTube Playlist" },
                    coverUrl = tile.thumbnailUrl,
                    year = "Playlist"
                )
            }
        }
    }

    /** Charts and Home now load in parallel instead of one after the other. */
    suspend fun getHomeShelves(): List<InnerTubeShelf> = coroutineScope {
        val charts = async { fetchAllShelves(browseRaw("FEmusic_charts")) }
        val home = async { fetchAllShelves(browseRaw("FEmusic_new_releases")) }
        (charts.await() + home.await())
            .filter { it.tracks.isNotEmpty() || it.playlists.isNotEmpty() }
            .distinctBy { it.title }
    }

    // ---------- Parsing ----------

    /**
     * Home/Charts pages are made of many named carousels — Trending, Community Playlists,
     * Albums for you, mood-based rows, etc. Each is its own musicCarouselShelfRenderer
     * (grid of tiles, with header.musicCarouselShelfBasicHeaderRenderer.title) or
     * musicShelfRenderer (a list, with title directly on the node).
     */
    private fun parseShelvesFromJson(
        root: JSONObject,
        allowPersonalShelves: Boolean = false
    ): List<InnerTubeShelf> {
        val shelves = mutableListOf<InnerTubeShelf>()
        walkForShelves(root, shelves, allowPersonalShelves)
        return shelves
    }

    private fun walkForShelves(
        node: Any?,
        out: MutableList<InnerTubeShelf>,
        allowPersonalShelves: Boolean = false
    ) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicCarouselShelfRenderer")?.let { carousel ->
                    extractShelf(carousel, hasHeaderWrapper = true, allowPersonalShelves = allowPersonalShelves)?.let(out::add)
                }
                node.optJSONObject("musicShelfRenderer")?.let { shelf ->
                    extractShelf(shelf, hasHeaderWrapper = false, allowPersonalShelves = allowPersonalShelves)?.let(out::add)
                }
                node.keys().forEach { key -> walkForShelves(node.opt(key), out, allowPersonalShelves) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) walkForShelves(node.opt(i), out, allowPersonalShelves)
            }
            else -> Unit
        }
    }

    private val REJECTED_SHELF_KEYWORDS = setOf(
        "rediscover",
        "forgotten",
        "archive",
        "listen again",
        "mixed for you",
        "similar to",
        "from the past"
    )

    private fun isShelfAllowed(title: String): Boolean {
        val lower = title.lowercase()
        return REJECTED_SHELF_KEYWORDS.none { lower.contains(it) }
    }

    private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")

    private fun extractShelf(
        shelfNode: JSONObject,
        hasHeaderWrapper: Boolean,
        allowPersonalShelves: Boolean = false
    ): InnerTubeShelf? {
        val title = if (hasHeaderWrapper) {
            shelfNode.optJSONObject("header")
                ?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
                ?.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
        } else {
            shelfNode.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
        }
        if (title.isNullOrBlank()) return null
        if (!allowPersonalShelves && !isShelfAllowed(title)) return null

        val contents = shelfNode.optJSONArray("contents") ?: return null
        val tracks = mutableListOf<Track>()
        val playlists = mutableListOf<PlaylistTile>()
        walkContent(contents, tracks, playlists, filterVintage = !allowPersonalShelves)

        if (tracks.isEmpty() && playlists.isEmpty()) return null
        return InnerTubeShelf(
            title = title,
            tracks = tracks.distinctBy { it.id },
            playlists = playlists.distinctBy { it.browseId }
        )
    }

    private data class ParsedContent(val tracks: List<Track>, val playlists: List<PlaylistTile>)

    /**
     * The two item renderers are NOT interchangeable:
     *  - musicResponsiveListItemRenderer → a track ROW (has flexColumns, watchEndpoint.videoId)
     *    — used by Quick Picks / search.
     *  - musicTwoRowItemRenderer → a playlist/album GRID TILE (has title/subtitle directly, no
     *    flexColumns, and its navigationEndpoint is a browseEndpoint, not a watchEndpoint) —
     *    used by Charts and Genre/Mood pages.
     */
    private fun parseContentFromJson(root: JSONObject): ParsedContent {
        val tracks = mutableListOf<Track>()
        val playlists = mutableListOf<PlaylistTile>()
        walkContent(root, tracks, playlists)
        return ParsedContent(tracks.distinctBy { it.id }, playlists.distinctBy { it.browseId })
    }

    private fun walkContent(
        node: Any?,
        tracksOut: MutableList<Track>,
        playlistsOut: MutableList<PlaylistTile>,
        filterVintage: Boolean = false
    ) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicTwoRowItemRenderer")?.let { renderer ->
                    extractPlaylistTile(renderer, filterVintage)?.let(playlistsOut::add)
                }
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { renderer ->
                    val trk = extractTrack(renderer)
                    if (trk != null) {
                        tracksOut.add(trk)
                    } else {
                        val tile = extractPlaylistTile(renderer, filterVintage)
                        if (tile != null) {
                            playlistsOut.add(tile)
                        }
                    }
                }
                node.keys().forEach { key -> walkContent(node.opt(key), tracksOut, playlistsOut, filterVintage) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) walkContent(node.opt(i), tracksOut, playlistsOut, filterVintage)
            }
            else -> Unit
        }
    }

    private fun extractTrack(renderer: JSONObject): Track? {
        val flexCols = renderer.optJSONArray("flexColumns")
        val videoId = renderer
            .optJSONObject("playlistItemData")?.optString("videoId")
            ?: renderer.optJSONObject("navigationEndpoint")
                ?.optJSONObject("watchEndpoint")?.optString("videoId")
            ?: flexCols?.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)
                ?.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")
            ?: renderer.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")
            ?: return null

        if (videoId.isBlank()) return null

        val title = extractRunText(renderer, 0) ?: "Unknown Track"
        val artist = extractRunText(renderer, 1) ?: "Unknown Artist"

        val thumbnails = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val rawThumb = thumbnails?.optJSONObject(thumbnails.length() - 1)?.optString("url").orEmpty()
        val highResThumb = YouTubeRepository.getHighResThumbnailUrl(rawThumb)

        return Track(
            id = "yt_$videoId",
            title = title,
            artist = artist,
            thumbnailUrl = highResThumb
        )
    }

    /** Extracts PlaylistTile from both musicTwoRowItemRenderer and musicResponsiveListItemRenderer search items. */
    private fun extractPlaylistTile(renderer: JSONObject, filterVintage: Boolean = false): PlaylistTile? {
        val browseEndpoint = renderer.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            ?: renderer.optJSONArray("flexColumns")?.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                ?.optJSONObject("text")?.optJSONArray("runs")?.optJSONObject(0)
                ?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")

        val browseId = browseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
            ?: renderer.optJSONObject("playlistItemData")?.optString("playlistId")?.takeIf { it.isNotBlank() }
            ?: return null

        val title = renderer.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            ?: extractRunText(renderer, 0)
            ?: "Unknown Album"

        // Extract all subtitle runs (e.g. "Album • Artist • 2024")
        val subtitleRuns = renderer.optJSONObject("subtitle")?.optJSONArray("runs")
        val subtitleBuilder = StringBuilder()
        if (subtitleRuns != null) {
            for (i in 0 until subtitleRuns.length()) {
                subtitleBuilder.append(subtitleRuns.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
        val subtitle = subtitleBuilder.toString().ifBlank {
            extractRunText(renderer, 1) ?: "Unknown Artist"
        }

        // Skip remasters and archival re-issues if they are older than 2 years
        if (filterVintage) {
            val matchedYears = YEAR_REGEX.findAll(subtitle).mapNotNull { it.value.toIntOrNull() }.toList()
            val releaseYear = matchedYears.lastOrNull()
            val currentYear = try { Year.now().value } catch (_: Exception) { 2026 }
            if (releaseYear != null && releaseYear < (currentYear - 2)) {
                return null // Drops vintage/old albums masquerading as recent drops
            }
        }

        val thumbnails = renderer.optJSONObject("thumbnailRenderer")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: renderer.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")

        val rawThumb = thumbnails?.optJSONObject(thumbnails.length() - 1)?.optString("url").orEmpty()
        val highResThumb = YouTubeRepository.getHighResThumbnailUrl(rawThumb)

        return PlaylistTile(
            title = title,
            subtitle = subtitle,
            browseId = browseId,
            thumbnailUrl = highResThumb.ifBlank { rawThumb }
        )
    }

    private fun extractRunText(renderer: JSONObject, columnIndex: Int): String? {
        val flexCols = renderer.optJSONArray("flexColumns") ?: return null
        val col = flexCols.optJSONObject(columnIndex) ?: return null
        val runs = col.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")
        if (columnIndex == 1 && runs != null) {
            val all = extractAllArtistsFromRuns(runs)
            if (all.isNotBlank()) return all
        }
        return runs?.optJSONObject(0)?.optString("text")
    }

    private fun walkGridSections(node: Any?, out: LinkedHashMap<String, MutableList<GenreChip>>) {
        when (node) {
            is JSONObject -> {
                val grid = node.optJSONObject("gridRenderer")
                if (grid != null) {
                    val sectionTitle = grid.optJSONObject("header")
                        ?.optJSONObject("gridHeaderRenderer")
                        ?.optJSONObject("title")
                        ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                        ?: "Genres & Moods"

                    val chips = out.getOrPut(sectionTitle) { mutableListOf() }
                    val items = grid.optJSONArray("items") ?: JSONArray()
                    for (i in 0 until items.length()) {
                        val button = items.optJSONObject(i)
                            ?.optJSONObject("musicNavigationButtonRenderer") ?: continue
                        extractGenreChip(button)?.let(chips::add)
                    }
                }
                node.keys().forEach { key -> walkGridSections(node.opt(key), out) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) walkGridSections(node.opt(i), out)
            }
            else -> Unit
        }
    }

    suspend fun getExploreGenres(): List<GenreChip> = withContext(Dispatchers.IO) {
        val root = browseRaw("FEmusic_explore") ?: browseRaw("FEmusic_moods_and_genres") ?: return@withContext emptyList()
        val chips = mutableListOf<GenreChip>()
        walkGenreChips(root, chips)
        chips.distinctBy { it.browseId to it.params }
    }

    private fun walkGenreChips(node: Any?, out: MutableList<GenreChip>) {
        when (node) {
            is JSONObject -> {
                val button = node.optJSONObject("musicNavigationButtonRenderer")
                if (button != null) {
                    extractGenreChip(button)?.let(out::add)
                }
                node.keys().forEach { key -> walkGenreChips(node.opt(key), out) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) walkGenreChips(node.opt(i), out)
            }
            else -> Unit
        }
    }

    private fun extractGenreChip(button: JSONObject): GenreChip? {
        val title = button.optJSONObject("buttonText")
            ?.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: return null

        val endpoint = button.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint")
            ?: return null
        val browseId = endpoint.optString("browseId").takeIf { it.isNotBlank() } ?: return null
        val params = endpoint.optString("params").takeIf { it.isNotBlank() }

        val colorLong = button.optJSONObject("solid")?.optLong("leftStripeColor")
        val colorHex = colorLong?.let { String.format("#%08X", it.toInt()) }

        return GenreChip(title = title, browseId = browseId, params = params, colorHex = colorHex)
    }

    private fun walkArtistResults(node: Any?, out: MutableList<ArtistResult>) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    extractArtist(renderer)?.let(out::add)
                }
                node.keys().forEach { key -> walkArtistResults(node.opt(key), out) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) walkArtistResults(node.opt(i), out)
            }
            else -> Unit
        }
    }

    private fun extractArtist(renderer: JSONObject): ArtistResult? {
        val browseId = renderer.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")?.optString("browseId")
            ?.takeIf { it.isNotBlank() } ?: return null

        val name = renderer.optJSONArray("flexColumns")
            ?.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")?.optJSONArray("runs")
            ?.optJSONObject(0)?.optString("text") ?: return null

        val thumbnails = renderer.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val rawThumb = thumbnails?.optJSONObject(thumbnails.length() - 1)?.optString("url").orEmpty()
        val highResThumb = YouTubeRepository.getHighResThumbnailUrl(rawThumb)

        return ArtistResult(browseId = browseId, name = name, thumbnailUrl = highResThumb)
    }

    suspend fun resolveVideoDetailsWithKind(
        videoId: String,
        clientOrder: List<String> = listOf("ANDROID_VR", "IOS", "TVHTML5_SIMPLY_EMBEDDED_PLAYER"),
    ): InnerTubeVideoDetails? = withContext(Dispatchers.IO) {
        val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")
        if (cleanId.length != 11) return@withContext null

        var detectedType = ""
        var detectedKind = MusicVideoKind.UNKNOWN
        var videoTitle = ""
        var videoAuthor = ""

        // Keyed by "height_fpsBucket" so every resolution (144p -> 2160p) is kept without duplicates
        val streamsByQuality = linkedMapOf<String, Pair<Int, ResolvedStream>>()
        var hlsAutoStream: ResolvedStream? = null

        for (clientName in clientOrder) {
            val ua = when (clientName.uppercase()) {
                "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; Quest 3)"
                "IOS" -> "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
                "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
                else -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
            }

            val body = JSONObject().apply {
                put("context", buildCleanVideoContext(clientName))
                put("videoId", cleanId)
                put("racyCheckOk", true)
                put("contentCheckOk", true)
            }

            val json = postCleanYouTubeJson(
                url = "https://www.youtube.com/youtubei/v1/player?key=$PUBLIC_KEY&prettyPrint=false",
                body = body,
                ua = ua,
            ) ?: continue

            val vd = json.optJSONObject("videoDetails")
            if (vd != null && videoTitle.isBlank()) {
                detectedType = vd.optString("musicVideoType")
                videoTitle = vd.optString("title")
                videoAuthor = vd.optString("author")

                val isTopic = videoAuthor.endsWith(" - Topic", ignoreCase = true)
                val looksNonMv = NON_MV_TITLE_REGEX.containsMatchIn(videoTitle)

                detectedKind = when (detectedType) {
                    "MUSIC_VIDEO_TYPE_OMV" -> MusicVideoKind.FULL_MUSIC_VIDEO
                    "MUSIC_VIDEO_TYPE_ATV" -> MusicVideoKind.STATIC_ARTWORK
                    "MUSIC_VIDEO_TYPE_UGC" -> if (!looksNonMv && !isTopic) MusicVideoKind.LIVE_PERFORMANCE else MusicVideoKind.STATIC_ARTWORK
                    else -> when {
                        isTopic || looksNonMv -> MusicVideoKind.STATIC_ARTWORK
                        LIKELY_MV_TITLE_REGEX.containsMatchIn(videoTitle) -> MusicVideoKind.FULL_MUSIC_VIDEO
                        else -> MusicVideoKind.UNKNOWN
                    }
                }
            }

            val streamingData = json.optJSONObject("streamingData") ?: continue

            // 1. Capture HLS manifest (usually from IOS) as "Auto" adaptive option
            val hlsUrl = streamingData.optString("hlsManifestUrl")
            if (hlsUrl.isNotBlank() && hlsAutoStream == null && probeVideoUrl(hlsUrl, ua, isHls = true)) {
                hlsAutoStream = ResolvedStream(
                    url = hlsUrl,
                    clientName = "$clientName-hls",
                    headers = mapOf("User-Agent" to ua),
                    expiresAtMs = parseExpiry(hlsUrl),
                    label = "HLS Auto",
                    height = 0,
                    fps = 30,
                    isHls = true,
                )
            }

            // 2. Collect ALL adaptive video streams (144p, 240p, 360p, 480p, 720p, 1080p, 1440p, 2160p)
            val clientCandidates = mutableListOf<Pair<Int, ResolvedStream>>()

            fun addCandidate(fmt: JSONObject, isMuxed: Boolean) {
                val mime = fmt.optString("mimeType")
                val url = fmt.optString("url")
                if (!mime.startsWith("video/") || url.isBlank()) return

                val h = fmt.optInt("height", 0)
                if (h <= 0) return
                val fps = fmt.optInt("fps", 30)
                val itag = fmt.optInt("itag", 0)

                val codecRank = when {
                    mime.contains("avc1", ignoreCase = true) -> 30
                    mime.contains("vp09", ignoreCase = true) || mime.contains("vp9", ignoreCase = true) -> 20
                    mime.contains("av01", ignoreCase = true) -> 10
                    else -> 5
                }
                val codecName = when {
                    mime.contains("avc1", ignoreCase = true) -> "H.264"
                    mime.contains("vp09", ignoreCase = true) || mime.contains("vp9", ignoreCase = true) -> "VP9"
                    mime.contains("av01", ignoreCase = true) -> "AV1"
                    else -> "MP4"
                }
                val score = codecRank + (if (isMuxed) 5 else 0) + (if (clientName == "ANDROID_VR") 10 else 0)

                clientCandidates += score to ResolvedStream(
                    url = url,
                    clientName = "$clientName-${if (isMuxed) "muxed" else "dash"}",
                    headers = mapOf("User-Agent" to ua),
                    expiresAtMs = parseExpiry(url),
                    label = codecName,
                    height = h,
                    fps = fps,
                    itag = itag,
                    isHls = false,
                )
            }

            streamingData.optJSONArray("adaptiveFormats")?.let { arr ->
                for (i in 0 until arr.length()) addCandidate(arr.getJSONObject(i), isMuxed = false)
            }
            streamingData.optJSONArray("formats")?.let { arr ->
                for (i in 0 until arr.length()) addCandidate(arr.getJSONObject(i), isMuxed = true)
            }

            val probeSample = clientCandidates
                .sortedByDescending { it.first }
                .firstOrNull { it.second.height in 360..720 }
                ?: clientCandidates.maxByOrNull { it.first }

            if (probeSample != null && probeVideoUrl(probeSample.second.url, ua, isHls = false)) {
                for ((score, stream) in clientCandidates) {
                    val fpsBucket = if (stream.fps >= 50) 60 else 30
                    val key = "${stream.height}_$fpsBucket"
                    val existing = streamsByQuality[key]
                    if (existing == null || score > existing.first) {
                        streamsByQuality[key] = score to stream
                    }
                }
            }

            if (streamsByQuality.size >= 4 && hlsAutoStream != null) break
        }

        // 3. Fallback / Secondary extraction via NewPipeExtractor (deciphers signature & n-parameter, no 60s cutoff)
        runCatching {
            val service = ServiceList.YouTube
            val extractor = service.getStreamExtractor("https://www.youtube.com/watch?v=$cleanId")
            extractor.fetchPage()

            val npStreams = (extractor.videoOnlyStreams.orEmpty() + extractor.videoStreams.orEmpty())
                .filter { !it.content.isNullOrBlank() && it.height > 0 }

            for (s in npStreams) {
                val h = s.height
                val fps = 30
                val key = "${h}_30"
                val existing = streamsByQuality[key]
                if (existing == null || existing.first < 800) {
                    val codecName = if (s.format == MediaFormat.MPEG_4) "H.264" else "MP4"
                    val stream = ResolvedStream(
                        url = s.content,
                        clientName = "newpipe",
                        headers = mapOf("User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"),
                        label = codecName,
                        height = h,
                        fps = fps,
                        isHls = false,
                    )
                    streamsByQuality[key] = 800 to stream
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "NewPipeExtractor video resolve error for $cleanId: ${e.message}")
        }

        val orderedStreams = buildList {
            hlsAutoStream?.let(::add)
            addAll(
                streamsByQuality.values
                    .map { it.second }
                    .sortedWith(compareByDescending<ResolvedStream> { it.height }.thenByDescending { it.fps })
            )
        }

        Log.d("VideoDebug", "Resolved ${orderedStreams.size} streams for $cleanId (kind=$detectedKind)")

        if (videoTitle.isBlank() && orderedStreams.isEmpty()) return@withContext null

        InnerTubeVideoDetails(
            videoId = cleanId,
            title = videoTitle,
            author = videoAuthor,
            kind = detectedKind,
            isExplicit = false,
            streamCandidates = orderedStreams,
        )
    }
}

@Keep
enum class MusicVideoKind {
    FULL_MUSIC_VIDEO,
    LIVE_PERFORMANCE,
    LYRIC_VIDEO,
    STATIC_ARTWORK,
    UGC_COVER,
    UNKNOWN
}

@Keep
data class InnerTubeVideoDetails(
    val videoId: String,
    val title: String,
    val author: String,
    val kind: MusicVideoKind,
    val isExplicit: Boolean,
    val streamCandidates: List<ResolvedStream> = emptyList()
) {
    val isGenuineMusicVideo: Boolean
        get() = kind == MusicVideoKind.FULL_MUSIC_VIDEO || kind == MusicVideoKind.LIVE_PERFORMANCE
    val streams: List<ResolvedStream>
        get() = streamCandidates
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\innertube\InnerTubeEngine.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\innertube\ModelAdapters.kt =====
package com.deep.musicplayer.data.innertube

import androidx.annotation.Keep
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.Track

@Keep
data class Song(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?
)

@Keep
data class Shelf(
    val title: String,
    val songs: List<Song>
)

@Keep
data class ArtistResult(
    val browseId: String,
    val name: String,
    val thumbnailUrl: String?
)

@Keep
data class ParsedArtistPage(
    val name: String,
    val description: String,
    val photoUrl: String?,
    val monthlyListeners: String?,
    val latestRelease: Track?,
    val topSongs: List<Track>,
    val albums: List<Album>,
    val singles: List<Album>,
    val featuredPlaylists: List<Album>,
    val similarArtists: List<ArtistResult>
)

// Adapter Extension Functions
fun Song.toTrack(): Track = Track(
    id = if (videoId.startsWith("yt_")) videoId else "yt_$videoId",
    title = title,
    artist = artist,
    thumbnailUrl = thumbnailUrl.orEmpty()
)

fun Shelf.toAlbum(): Album = Album(
    id = "yt_pl_$title",
    title = title,
    artist = "YouTube Music",
    coverUrl = songs.firstOrNull()?.thumbnailUrl.orEmpty(),
    year = "${songs.size} songs",
    tracks = songs.map { it.toTrack() }
)

fun ArtistResult.toArtist(): Artist = Artist(
    id = browseId,
    name = name,
    imageUrl = thumbnailUrl.orEmpty()
)

===== END FILE: app\src\main\java\com\deep\musicplayer\data\innertube\ModelAdapters.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\innertube\PersonalHome.kt =====
package com.deep.musicplayer.data.innertube

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.ContentSanitizer
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.RecentlyPlayedManager
import com.deep.musicplayer.SearchHistoryManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.recap.RecapRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Year
import java.util.Calendar
import java.util.LinkedHashSet
import java.util.TreeMap

data class PersonalSection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val kind: Kind = Kind.TILES,
    val tracks: List<Track> = emptyList(),
    val tiles: List<PlaylistTile> = emptyList()
) {
    enum class Kind { TRACKS, CHART, TILES, ARTISTS }
}

private val CHART_TITLE = Regex("(?i)\\b(top|trending|chart|hot|viral)\\b")

fun InnerTubeShelf.toPersonalSection(prefix: String, subtitle: String = ""): PersonalSection? {
    val kind = when {
        tracks.isNotEmpty() && playlists.isEmpty() ->
            if (CHART_TITLE.containsMatchIn(title)) PersonalSection.Kind.CHART else PersonalSection.Kind.TRACKS
        playlists.isNotEmpty() && playlists.all { it.browseId.startsWith("UC") } -> PersonalSection.Kind.ARTISTS
        playlists.isNotEmpty() && tracks.isEmpty() -> PersonalSection.Kind.TILES
        tracks.size >= playlists.size -> PersonalSection.Kind.TRACKS
        else -> PersonalSection.Kind.TILES
    }
    val wantsTracks = kind == PersonalSection.Kind.TRACKS || kind == PersonalSection.Kind.CHART
    val safeTracks = if (wantsTracks) ContentSanitizer.filterSafeTracks(tracks).take(24) else emptyList()
    val tiles = if (wantsTracks) emptyList() else playlists.take(20)
    if (safeTracks.isEmpty() && tiles.isEmpty()) return null
    return PersonalSection(
        id = "${prefix}_${title.lowercase().trim()}",
        title = title,
        subtitle = subtitle,
        kind = kind,
        tracks = safeTracks,
        tiles = tiles
    )
}

object PersonalHome {
    private const val TAG = "PersonalHome"
    private const val MAX_AGE_MS = 15 * 60 * 1000L
    private const val FILE_NAME = "personal_home_v2.json"
    private const val MAX_SEEN_TILES = 80

    // On-screen slot ordering
    private const val SLOT_VIBE_PLAYLISTS = 8
    private const val SLOT_ARTISTS = 10
    private const val SLOT_MIXES = 12
    private const val SLOT_SEARCH_PLAYLISTS = 16
    private const val SLOT_FEED_SIGNED_IN = 20
    private const val SLOT_FRESH_DISCOVERY = 30
    private const val SLOT_NEW_RELEASES = 45
    private const val SLOT_FEED_ANONYMOUS = 50

    var sections by mutableStateOf<List<PersonalSection>>(emptyList())
        private set
    var personalizedVideos by mutableStateOf<List<Track>>(emptyList())
        private set
    var moodChips by mutableStateOf<List<GenreChip>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set

    var selectedMood by mutableStateOf<String?>(null)
        private set
    var moodSections by mutableStateOf<List<PersonalSection>>(emptyList())
        private set
    var isMoodLoading by mutableStateOf(false)
        private set

    @Volatile private var loadedAtMs = 0L
    @Volatile private var loadedLoggedIn: Boolean? = null
    @Volatile private var rotationCounter = 0
    private var restored = false
    private var file: File? = null

    private val mutex = Mutex()
    private val lock = Any()
    private val uiScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val parts = TreeMap<Int, List<PersonalSection>>()

    // Anti-repetition memory: previously surfaced playlists are deprioritized so new ones appear first
    private val seenTileIds = LinkedHashSet<String>()
    private val dismissedIds = HashSet<String>()

    fun init(context: Context) {
        if (file == null) {
            file = File(context.applicationContext.filesDir, FILE_NAME)
        }
    }

    fun isStale(): Boolean = System.currentTimeMillis() - loadedAtMs > MAX_AGE_MS

    /** Permanently hide a playlist or track ID from future personalized Home shelves. */
    fun dismissItem(id: String) {
        if (id.isBlank()) return
        val updated = synchronized(lock) {
            dismissedIds.add(id)
            flatten()
        }
        uiScope.launch {
            sections = updated
            moodSections = moodSections.mapNotNull { sec ->
                val t = sec.tracks.filterNot { it.id == id }
                val p = sec.tiles.filterNot { it.browseId == id }
                if (t.isEmpty() && p.isEmpty()) null else sec.copy(tracks = t, tiles = p)
            }
        }
        uiScope.launch(Dispatchers.IO) { safe { saveToDisk() } }
    }

    suspend fun load(force: Boolean = false, context: Context? = null) {
        context?.let { init(it) }
        mutex.withLock {
            if (!restored) {
                restored = true
                withContext(Dispatchers.IO) { safe { restoreFromDisk() } }
            }
            val loggedIn = InnerTubeCookieManager.isLoggedIn
            val loginChanged = loadedLoggedIn != null && loadedLoggedIn != loggedIn
            if (!force && !loginChanged && !isStale() && sections.isNotEmpty()) return@withLock

            if (force) rotationCounter++
            uiScope.launch { isLoading = true }
            try {
                synchronized(lock) {
                    parts.remove(if (loggedIn) SLOT_FEED_ANONYMOUS else SLOT_FEED_SIGNED_IN)
                }
                val feedSlot = if (loggedIn) SLOT_FEED_SIGNED_IN else SLOT_FEED_ANONYMOUS
                val recentSearches = context?.let {
                    runCatching { SearchHistoryManager.getHistory(it) }.getOrDefault(emptyList())
                }.orEmpty()

                withContext(Dispatchers.IO) {
                    coroutineScope {
                        launch { safe { loadMoodChips() } }
                        launch { safe { loadTasteAndPersonalizedContent(recentSearches) } }
                        launch { safe { loadOfficialFeed(feedSlot) } }
                        launch { safe { loadNewReleases() } }
                    }
                    safe { saveToDisk() }
                }
                loadedAtMs = System.currentTimeMillis()
                loadedLoggedIn = loggedIn
            } finally {
                uiScope.launch { isLoading = false }
            }
        }
    }

    // ---------------- Interactive Mood Chips ----------------

    suspend fun selectMood(chip: GenreChip?) {
        if (chip == null) {
            uiScope.launch {
                selectedMood = null
                moodSections = emptyList()
                isMoodLoading = false
            }
            return
        }
        uiScope.launch {
            selectedMood = chip.title
            moodSections = emptyList()
            isMoodLoading = true
        }
        try {
            val shelves = withTimeoutOrNull(8000L) { InnerTubeEngine.getGenreShelves(chip) } ?: emptyList()
            val mapped = shelves.mapNotNull { shelf ->
                shelf.toPersonalSection("mood_${chip.title}")?.let { sec ->
                    sec.copy(tiles = rankForFreshness(sec.tiles))
                }
            }
            uiScope.launch {
                if (selectedMood == chip.title) moodSections = mapped
            }
        } finally {
            uiScope.launch {
                if (selectedMood == chip.title) isMoodLoading = false
            }
        }
    }

    private suspend fun loadMoodChips() {
        val preferred = listOf("Energize", "Chill", "Focus", "Workout", "Feel Good", "Commute", "Party", "Romance", "Sleep")
        val sectionsMap = HomeCache.genreSections.ifEmpty {
            withTimeoutOrNull(6000L) { InnerTubeEngine.getMoodsAndGenres() }.orEmpty()
        }
        val all = sectionsMap.values.flatten().distinctBy { it.title.lowercase() }
        if (all.isEmpty()) return

        val prioritized = preferred.mapNotNull { want ->
            all.firstOrNull { it.title.contains(want, ignoreCase = true) }
        }
        val extras = (all - prioritized.toSet()).take(6)
        val result = (prioritized + extras).distinctBy { it.title }.take(12)
        uiScope.launch { moodChips = result }
    }

    // ---------------- Personalized Loaders ----------------

    private suspend fun loadOfficialFeed(slot: Int) {
        val acc = mutableListOf<InnerTubeShelf>()
        InnerTubeEngine.streamShelves(
            browseId = "FEmusic_home",
            maxPages = 3,
            allowPersonalShelves = true
        ) { page ->
            acc += page
            val signedIn = InnerTubeCookieManager.isLoggedIn
            val mapped = acc.mapNotNull { shelf ->
                shelf.toPersonalSection(
                    prefix = "feed",
                    subtitle = if (signedIn) "Picked for you" else "From YouTube Music"
                )?.let { sec ->
                    sec.copy(tiles = rankForFreshness(sec.tiles))
                }
            }
            publish(slot, mapped)
        }
    }

    private suspend fun loadNewReleases() {
        val acc = mutableListOf<InnerTubeShelf>()
        InnerTubeEngine.streamShelves(
            browseId = "FEmusic_new_releases",
            maxPages = 1,
            allowPersonalShelves = false
        ) { acc += it }
        val mapped = acc.take(2).mapNotNull { shelf ->
            shelf.toPersonalSection("new", "Fresh releases")?.let { sec ->
                sec.copy(tiles = rankForFreshness(sec.tiles))
            }
        }
        publish(SLOT_NEW_RELEASES, mapped)
    }

    private suspend fun loadTasteAndPersonalizedContent(recentSearches: List<String>) = coroutineScope {
        val monthly = runCatching { RecapRepository.getMonthlyRecap() }.getOrNull()
        val weekly = runCatching { RecapRepository.getWeeklyRecap() }.getOrNull()
        val recent = RecentlyPlayedManager.recentlyPlayedTracks.toList()
        val liked = LikedSongsManager.likedTracks.value.toList()
        val year = currentYear()

        // Weighted artist affinity: weekly recent obsession > monthly recap > recently played + liked
        val weightedArtists = buildList {
            weekly?.topArtists?.forEach { add(it.artistName); add(it.artistName) }
            monthly?.topArtists?.forEach { add(it.artistName) }
            recent.take(20).forEach { add(it.artist) }
            liked.take(20).forEach { add(it.artist) }
        }
            .map(::primaryArtist)
            .filter(::isRealArtist)
            .groupingBy { it.lowercase() }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { entry ->
                // Recover original casing
                (weekly?.topArtists?.map { it.artistName }.orEmpty() +
                    monthly?.topArtists?.map { it.artistName }.orEmpty() +
                    (recent + liked).map { it.artist })
                    .map(::primaryArtist)
                    .firstOrNull { it.equals(entry.key, ignoreCase = true) } ?: entry.key
            }
            .distinctBy { it.lowercase() }
            .take(10)

        val seedPool: List<Track> = weekly?.topSongs.orEmpty()
            .map { Track(it.trackId, it.title, it.artist, it.thumbnailUrl) } +
            monthly?.topSongs.orEmpty()
                .map { Track(it.trackId, it.title, it.artist, it.thumbnailUrl) } +
            recent + liked
        val recentIds = recent.take(15).map { it.id }.toSet()

        // 1) Time-of-day + Listening-pattern fresh playlists (rotates on every refresh!)
        launch {
            safe {
                val (vibeTitle, vibeQuery) = pickTimeOfDayPlaylistQuery(weightedArtists, year)
                val playlists = withTimeoutOrNull(8000L) {
                    InnerTubeEngine.searchPlaylists(vibeQuery)
                }.orEmpty()
                val tiles = rankForFreshness(
                    playlists.map { PlaylistTile(it.title, it.artist, it.id, it.coverUrl) }
                ).take(14)
                if (tiles.size >= 3) {
                    publish(
                        SLOT_VIBE_PLAYLISTS,
                        listOf(
                            PersonalSection(
                                id = "vibe_playlists",
                                title = vibeTitle,
                                subtitle = "Fresh playlists for right now",
                                kind = PersonalSection.Kind.TILES,
                                tiles = tiles
                            )
                        )
                    )
                }
            }
        }

        // 2) Your Top Artists (replaces hardcoded 6-artist list)
        if (weightedArtists.isNotEmpty()) {
            val artistRow = arrayOfNulls<PlaylistTile>(weightedArtists.size)
            weightedArtists.forEachIndexed { i, name ->
                launch {
                    safe {
                        val found = withTimeoutOrNull(6000L) { InnerTubeEngine.searchArtists(name).firstOrNull() }
                        if (found != null) {
                            artistRow[i] = PlaylistTile(found.name, "Artist", found.browseId, found.thumbnailUrl.orEmpty())
                            publish(
                                SLOT_ARTISTS,
                                listOf(
                                    PersonalSection(
                                        id = "taste_artists",
                                        title = "Your Top Artists",
                                        subtitle = "Based on your listening",
                                        kind = PersonalSection.Kind.ARTISTS,
                                        tiles = artistRow.filterNotNull()
                                    )
                                )
                            )
                        }
                    }
                }
            }

            // 3) Rotating "Because you listened to X" Radio Mixes (fresh songs every session)
            val rotatedArtists = rotateList(weightedArtists, rotationCounter).take(3)
            val mixes = arrayOfNulls<PersonalSection>(rotatedArtists.size)
            rotatedArtists.forEachIndexed { i, name ->
                launch {
                    safe {
                        val artistSeeds = seedPool.filter {
                            primaryArtist(it.artist).equals(name, true) && it.id.startsWith("yt_")
                        }.distinctBy { it.id }
                        val seed = artistSeeds.getOrNull(rotationCounter % artistSeeds.size.coerceAtLeast(1))
                            ?: withTimeoutOrNull(6000L) { InnerTubeEngine.searchSongs(name).firstOrNull() }
                            ?: return@safe

                        val radio = withTimeoutOrNull(8000L) { InnerTubeEngine.getRadioTracks(seed.id) }.orEmpty()
                        val tracks = ContentSanitizer.filterSafeTracks(radio)
                            .filter { it.id != seed.id && it.id !in recentIds && it.id !in dismissedIds }
                            .distinctBy { it.id }
                            .take(20)
                        if (tracks.size >= 4) {
                            mixes[i] = PersonalSection(
                                id = "taste_mix_${name.lowercase()}",
                                title = "Because you listened to $name",
                                subtitle = "Fresh radio mix",
                                kind = PersonalSection.Kind.TRACKS,
                                tracks = tracks
                            )
                            publish(SLOT_MIXES, mixes.filterNotNull())
                        }
                    }
                }
            }

            // 4) Personalized Artist-Driven Playlist Discovery (always loads NEW playlists)
            launch {
                safe {
                    val discoveryArtist = rotatedArtists.lastOrNull() ?: weightedArtists.first()
                    val modifiers = listOf("essential mix", "vibe playlist", "similar artists mix", "deep cuts", "best hits $year")
                    val modifier = modifiers[(rotationCounter + Calendar.getInstance().get(Calendar.DAY_OF_YEAR)) % modifiers.size]
                    val fetched = withTimeoutOrNull(8000L) {
                        InnerTubeEngine.searchPlaylists("$discoveryArtist $modifier")
                    }.orEmpty()
                    val tiles = rankForFreshness(
                        fetched.map { PlaylistTile(it.title, it.artist, it.id, it.coverUrl) }
                    ).take(14)
                    if (tiles.size >= 3) {
                        publish(
                            SLOT_FRESH_DISCOVERY,
                            listOf(
                                PersonalSection(
                                    id = "discover_artist_playlists",
                                    title = "Fresh Mixes Like $discoveryArtist",
                                    subtitle = "New playlists for you",
                                    kind = PersonalSection.Kind.TILES,
                                    tiles = tiles
                                )
                            )
                        )
                    }
                }
            }
        }

        // 5) Search-History Driven Playlists ("Inspired by your searches")
        val searchSeed = rotateList(recentSearches.filter { it.length >= 3 }.distinct(), rotationCounter).firstOrNull()
        if (searchSeed != null) {
            launch {
                safe {
                    val fetched = withTimeoutOrNull(8000L) {
                        InnerTubeEngine.searchPlaylists("$searchSeed playlist mix")
                    }.orEmpty()
                    val tiles = rankForFreshness(
                        fetched.map { PlaylistTile(it.title, it.artist, it.id, it.coverUrl) }
                    ).take(14)
                    if (tiles.size >= 3) {
                        publish(
                            SLOT_SEARCH_PLAYLISTS,
                            listOf(
                                PersonalSection(
                                    id = "search_inspired_playlists",
                                    title = "Inspired by \"$searchSeed\"",
                                    subtitle = "From your recent searches",
                                    kind = PersonalSection.Kind.TILES,
                                    tiles = tiles
                                )
                            )
                        )
                    }
                }
            }
        }

        // 6) Personalized Music Videos (based on your top artists instead of static videos)
        launch {
            safe {
                val videoQueries = if (weightedArtists.isNotEmpty()) {
                    rotateList(weightedArtists, rotationCounter).take(2).map { "$it official music video" }
                } else {
                    listOf("trending music videos $year")
                }
                val collected = mutableListOf<Track>()
                for (q in videoQueries) {
                    val vids = withTimeoutOrNull(7000L) { InnerTubeEngine.searchVideos(q, maxPages = 1) }.orEmpty()
                    collected.addAll(vids)
                }
                val clean = ContentSanitizer.filterSafeTracks(collected)
                    .filterNot { it.id in dismissedIds }
                    .distinctBy { it.id }
                    .shuffled()
                    .take(20)
                if (clean.isNotEmpty()) {
                    uiScope.launch { personalizedVideos = clean }
                }
            }
        }
    }

    // ---------------- Freshness & Time-of-Day Helpers ----------------

    private fun pickTimeOfDayPlaylistQuery(topArtists: List<String>, year: Int): Pair<String, String> {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val anchor = rotateList(topArtists, rotationCounter).firstOrNull()
        val dayIdx = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) + rotationCounter

        return when (hour) {
            in 5..11 -> {
                val pools = listOf(
                    "Morning Boost" to "${anchor.orEmpty()} upbeat morning feel good playlist $year",
                    "Fresh Start Mixes" to "acoustic morning coffee vibes playlist $year",
                    "Wake Up Energy" to "fresh pop indie morning hits $year"
                )
                pools[dayIdx % pools.size]
            }
            in 12..16 -> {
                val pools = listOf(
                    "Afternoon Flow" to "${anchor.orEmpty()} chill focus groove playlist $year",
                    "Focus & Rhythm" to "lo-fi beats & chill indie playlist $year",
                    "Midday Discovery" to "new trending hits & hidden gems $year"
                )
                pools[dayIdx % pools.size]
            }
            in 17..21 -> {
                val pools = listOf(
                    "Evening Unwind" to "${anchor.orEmpty()} evening drive chill hits $year",
                    "Sunset & Cruise" to "golden hour indie pop r&b playlist $year",
                    "After Work Mixes" to "trending hits workout & vibe playlist $year"
                )
                pools[dayIdx % pools.size]
            }
            else -> {
                val pools = listOf(
                    "Late Night Vibes" to "${anchor.orEmpty()} late night chill aesthetic playlist $year",
                    "Midnight Mood" to "midnight r&b dream pop slow vibes $year",
                    "After Hours" to "late night drive synth chill playlist $year"
                )
                pools[dayIdx % pools.size]
            }
        }
    }

    /**
     * Puts unseen playlists first (lightly shuffled) and pushes previously shown playlists
     * to the tail, then records the newly surfaced tiles so the next refresh rotates again.
     */
    private fun rankForFreshness(tiles: List<PlaylistTile>): List<PlaylistTile> {
        val valid = tiles.distinctBy { it.browseId }.filterNot { it.browseId in dismissedIds }
        val (unseen, seen) = synchronized(lock) {
            valid.partition { it.browseId !in seenTileIds }
        }
        val ordered = unseen.shuffled() + seen.shuffled()
        synchronized(lock) {
            ordered.take(6).forEach { tile ->
                seenTileIds.remove(tile.browseId)
                seenTileIds.add(tile.browseId)
            }
            while (seenTileIds.size > MAX_SEEN_TILES) {
                val iter = seenTileIds.iterator()
                if (iter.hasNext()) { iter.next(); iter.remove() }
            }
        }
        return ordered
    }

    private fun <T> rotateList(list: List<T>, offset: Int): List<T> {
        if (list.size <= 1) return list
        val shift = ((offset % list.size) + list.size) % list.size
        return list.drop(shift) + list.take(shift)
    }

    private fun currentYear(): Int = runCatching { Year.now().value }.getOrDefault(2026)

    private fun isRealArtist(name: String): Boolean {
        val n = name.trim()
        return n.isNotBlank() && !n.equals("Unknown Artist", true) &&
            !n.equals("Various Artists", true) && !n.equals("YouTube Music", true)
    }

    private fun primaryArtist(raw: String): String =
        raw.split(",", "&", " feat.", " ft.", " x ", " X ").first()
            .removeSuffix(" - Topic").trim()

    private fun publish(slot: Int, list: List<PersonalSection>) {
        val snapshot = synchronized(lock) {
            parts[slot] = list
            flatten()
        }
        uiScope.launch { sections = snapshot }
    }

    private fun flatten(): List<PersonalSection> {
        val seenSectionIds = HashSet<String>()
        val seenTiles = HashSet<String>()
        return parts.values.flatten().mapNotNull { s ->
            if (!seenSectionIds.add(s.id)) return@mapNotNull null
            val tracks = s.tracks.filterNot { it.id in dismissedIds }
            val tiles = s.tiles.filter { it.browseId !in dismissedIds && seenTiles.add(it.browseId) }
            val count = if (tracks.isNotEmpty()) tracks.size else tiles.size
            if (count < 3) null else s.copy(tracks = tracks, tiles = tiles)
        }
    }

    private suspend fun safe(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Personal home step failed: ${e.message}", e)
        }
    }

    // ---------------- Disk Cache ----------------

    private fun trackJson(t: Track) = JSONObject()
        .put("id", t.id).put("title", t.title).put("artist", t.artist).put("thumb", t.thumbnailUrl)

    private fun tileJson(t: PlaylistTile) = JSONObject()
        .put("title", t.title).put("subtitle", t.subtitle).put("browseId", t.browseId).put("thumb", t.thumbnailUrl)

    private fun sectionJson(s: PersonalSection) = JSONObject()
        .put("id", s.id).put("title", s.title).put("subtitle", s.subtitle).put("kind", s.kind.name)
        .put("tracks", JSONArray(s.tracks.map(::trackJson)))
        .put("tiles", JSONArray(s.tiles.map(::tileJson)))

    private fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> =
        if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

    private fun sectionFromJson(o: JSONObject) = PersonalSection(
        id = o.optString("id"),
        title = o.optString("title"),
        subtitle = o.optString("subtitle"),
        kind = runCatching { PersonalSection.Kind.valueOf(o.optString("kind")) }.getOrDefault(PersonalSection.Kind.TILES),
        tracks = o.optJSONArray("tracks").mapObjects {
            Track(it.optString("id"), it.optString("title"), it.optString("artist"), it.optString("thumb"))
        },
        tiles = o.optJSONArray("tiles").mapObjects {
            PlaylistTile(it.optString("title"), it.optString("subtitle"), it.optString("browseId"), it.optString("thumb"))
        }
    )

    private fun saveToDisk() {
        val target = file ?: return
        val root = JSONObject()
            .put("savedAt", System.currentTimeMillis())
            .put("loggedIn", InnerTubeCookieManager.isLoggedIn)
            .put("rotation", rotationCounter)
        val slotsJson = JSONObject()
        synchronized(lock) {
            parts.forEach { (slot, list) -> slotsJson.put(slot.toString(), JSONArray(list.map(::sectionJson))) }
            root.put("seenTiles", JSONArray(seenTileIds.toList()))
            root.put("dismissed", JSONArray(dismissedIds.toList()))
        }
        root.put("slots", slotsJson)
        val tmp = File(target.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(target)
    }

    private fun restoreFromDisk() {
        val src = file?.takeIf { it.exists() } ?: return
        val root = JSONObject(src.readText())
        val snapshot = synchronized(lock) {
            root.optJSONArray("seenTiles")?.let { arr ->
                for (i in 0 until arr.length()) seenTileIds.add(arr.optString(i))
            }
            root.optJSONArray("dismissed")?.let { arr ->
                for (i in 0 until arr.length()) dismissedIds.add(arr.optString(i))
            }
            root.optJSONObject("slots")?.let { slotsJson ->
                slotsJson.keys().forEach { key ->
                    parts[key.toInt()] = slotsJson.getJSONArray(key).mapObjects(::sectionFromJson)
                }
            }
            flatten()
        }
        rotationCounter = root.optInt("rotation", 0)
        loadedAtMs = root.optLong("savedAt", 0L)
        if (root.has("loggedIn")) loadedLoggedIn = root.optBoolean("loggedIn")
        uiScope.launch { sections = snapshot }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\innertube\PersonalHome.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\innertube\PlaybackTracker.kt =====
package com.deep.musicplayer.data.innertube

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * PlaybackTracker - Reports listening activity to YouTube Music
 * Sends 3-ping sequence (videostatsPlaybackUrl, atrUrl, videostatsWatchtimeUrl)
 * so YouTube Music recommendations dynamically adapt to the user's listening activity.
 */
object PlaybackTracker {
    private const val TAG = "PlaybackTracker"
    private const val REPORT_INTERVAL_SECONDS = 30L
    private const val OPEN_ATTEMPTS = 3
    private const val OPEN_RETRY_DELAY_MS = 2000L

    private val VIDEO_ID = Regex("""[A-Za-z0-9_-]{11}""")

    private class Session(
        val videoId: String,
        val cpn: String,
        val tracking: InnerTubeEngine.PlaybackTracking
    ) {
        var reportedSeconds = 0L
        var flushingTo = 0L
        var atrSent = false
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Mutex()

    private val _registeredPlays = MutableStateFlow(0)
    val registeredPlays: StateFlow<Int> = _registeredPlays.asStateFlow()

    @Volatile
    private var session: Session? = null

    @Volatile
    private var opening: String? = null

    /**
     * Call when [videoId] becomes audible.
     */
    fun onPlaying(videoId: String) {
        val cleanId = videoId.removePrefix("yt_")
        if (!VIDEO_ID.matches(cleanId)) return
        if (session?.videoId == cleanId || opening == cleanId) return

        opening = cleanId
        scope.launch {
            try {
                openWithRetries(cleanId)
            } finally {
                if (opening == cleanId) opening = null
            }
        }
    }

    /**
     * Call when the queue moves to a different track.
     */
    fun onTrackChanged(positionSeconds: Long) {
        val closing = session ?: return
        session = null

        scope.launch {
            runCatching { flush(closing, positionSeconds, final = true) }
                .onFailure { Log.w(TAG, "Final watchtime ping failed for ${closing.videoId}: ${it.message}") }
        }
    }

    /**
     * Periodic progress report for the current track.
     */
    fun onProgress(videoId: String, positionSeconds: Long) {
        val cleanId = videoId.removePrefix("yt_")
        val current = session ?: return
        if (current.videoId != cleanId) return

        if (!current.atrSent && positionSeconds >= current.tracking.atrAfterSeconds) {
            current.atrSent = true
            val atrUrl = current.tracking.atrUrl
            if (atrUrl != null) {
                scope.launch {
                    runCatching { InnerTubeEngine.pingAtr(atrUrl, current.cpn) }
                        .onFailure { Log.w(TAG, "ATR ping failed for $cleanId: ${it.message}") }
                }
            }
        }

        if (positionSeconds - maxOf(current.reportedSeconds, current.flushingTo) < REPORT_INTERVAL_SECONDS) return

        scope.launch {
            runCatching { flush(current, positionSeconds) }
                .onFailure { Log.w(TAG, "Watchtime ping failed for $cleanId: ${it.message}") }
        }
    }

    /**
     * Close out current play session on playback finish.
     */
    fun onPlaybackFinished(positionSeconds: Long) {
        val closing = session ?: return
        session = null

        scope.launch {
            withContext(NonCancellable) {
                runCatching { flush(closing, positionSeconds, final = true) }
                    .onFailure { Log.w(TAG, "Closing watchtime ping failed for ${closing.videoId}: ${it.message}") }
            }
        }
    }

    private suspend fun openWithRetries(videoId: String) {
        repeat(OPEN_ATTEMPTS) { attempt ->
            if (opening != videoId) return

            val settled = try {
                open(videoId)
            } catch (e: Exception) {
                Log.w(TAG, "History registration failed for $videoId (attempt ${attempt + 1}/$OPEN_ATTEMPTS): ${e.message}")
                false
            }

            if (settled) return
            if (attempt < OPEN_ATTEMPTS - 1) delay(OPEN_RETRY_DELAY_MS)
        }
    }

    private suspend fun open(videoId: String): Boolean = lock.withLock {
        val tracking = InnerTubeEngine.playbackTracking(videoId)
        if (tracking == null) {
            Log.d(TAG, "No playback tracking for $videoId")
            return@withLock true
        }

        val fresh = Session(videoId, InnerTubeEngine.newCpn(), tracking)
        val status = InnerTubeEngine.pingPlayback(tracking.playbackUrl, fresh.cpn)
        session = fresh
        _registeredPlays.value++
        Log.d(TAG, "History entry created for $videoId (HTTP $status)")
        true
    }

    private suspend fun flush(target: Session, positionSeconds: Long, final: Boolean = false) {
        val url = target.tracking.watchtimeUrl ?: return
        if (!final && positionSeconds <= target.reportedSeconds) return

        target.flushingTo = maxOf(target.flushingTo, positionSeconds)

        lock.withLock {
            val status = InnerTubeEngine.pingWatchtime(url, target.cpn, positionSeconds, final)
            target.reportedSeconds = maxOf(target.reportedSeconds, positionSeconds)
            Log.d(TAG, "Watchtime ${positionSeconds}s reported for ${target.videoId} (final=$final, HTTP $status)")
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\innertube\PlaybackTracker.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\innertube\TrackHeatmapResolver.kt =====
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
    private const val PUBLIC_KEY = "[REDACTED_API_KEY]"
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

===== END FILE: app\src\main\java\com\deep\musicplayer\data\innertube\TrackHeatmapResolver.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\innertube\YouTubeAccountSync.kt =====
package com.deep.musicplayer.data.innertube

import android.content.Context
import android.util.Log
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaylistManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

object YouTubeAccountSync {
    private const val TAG = "YouTubeAccountSync"

    suspend fun syncAccountData(context: Context): Int = withContext(Dispatchers.IO) {
        if (!InnerTubeCookieManager.isLoggedIn) return@withContext 0
        var totalSynced = 0
        try {
            Log.d(TAG, "Starting YouTube Music Account Sync...")

            // 0. Fetch real account user name
            val realName = InnerTubeEngine.fetchAccountName()
            if (!realName.isNullOrBlank() && realName != "null") {
                withContext(Dispatchers.Main) {
                    InnerTubeCookieManager.saveSession(context, InnerTubeCookieManager.cookieString.orEmpty(), realName)
                }
            }

            // 1. Fetch user Liked Songs
            val liked = InnerTubeEngine.fetchUserLikedSongs()
            if (liked.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    LikedSongsManager.syncFromYouTube(liked)
                }
                totalSynced += liked.size
                Log.d(TAG, "Synced ${liked.size} Liked Songs from YouTube Music!")
            }

            // 2. Fetch user Playlists and populate tracks for accurate song count
            val userPlaylists = InnerTubeEngine.fetchUserPlaylists()
            if (userPlaylists.isNotEmpty()) {
                val gate = Semaphore(4)
                val populatedPlaylists = coroutineScope {
                    userPlaylists.map { alb ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                val tracks = InnerTubeEngine.getPlaylistTracks(alb.id)
                                alb.copy(
                                    tracks = tracks,
                                    coverUrl = alb.coverUrl.ifBlank { tracks.firstOrNull()?.thumbnailUrl.orEmpty() },
                                    year = if (tracks.isNotEmpty()) "${tracks.size} songs" else "Playlist"
                                )
                            }
                        }
                    }.awaitAll()
                }
                withContext(Dispatchers.Main) {
                    PlaylistManager.syncFromYouTube(populatedPlaylists)
                }
                totalSynced += populatedPlaylists.size
                Log.d(TAG, "Synced ${populatedPlaylists.size} Playlists from YouTube Music!")
            }

            // 3. Refresh Home Cache so home page and library display new playlists/tracks
            HomeCache.refresh()
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing YouTube Music account data: ${e.message}", e)
        }
        return@withContext totalSynced
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\innertube\YouTubeAccountSync.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\recap\RecapDatabaseHelper.kt =====
package com.deep.musicplayer.data.recap

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.annotation.Keep
import com.deep.musicplayer.Track
import com.google.gson.annotations.SerializedName

@Keep
data class ListeningEvent(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("trackId") val trackId: String,
    @SerializedName("trackTitle") val trackTitle: String,
    @SerializedName("artistName") val artistName: String,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String,
    @SerializedName("durationMs") val durationMs: Long,
    @SerializedName("listenedMs") val listenedMs: Long,
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis()
)

data class TopTrackStat(
    val trackId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val playCount: Int,
    val totalTimeMs: Long
)

data class TopArtistStat(
    val artistName: String,
    val playCount: Int,
    val totalTimeMs: Long
)

class RecapDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "lyra_listening_recap.db"
        private const val DATABASE_VERSION = 2

        private const val TABLE_EVENTS = "listening_events"
        private const val COLUMN_ID = "id"
        private const val COLUMN_TRACK_ID = "track_id"
        private const val COLUMN_TITLE = "track_title"
        private const val COLUMN_ARTIST = "artist_name"
        private const val COLUMN_THUMBNAIL = "thumbnail_url"
        private const val COLUMN_DURATION_MS = "duration_ms"
        private const val COLUMN_LISTENED_MS = "listened_ms"
        private const val COLUMN_TIMESTAMP = "timestamp"
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createTableSql = """
            CREATE TABLE $TABLE_EVENTS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_TRACK_ID TEXT NOT NULL,
                $COLUMN_TITLE TEXT NOT NULL,
                $COLUMN_ARTIST TEXT NOT NULL,
                $COLUMN_THUMBNAIL TEXT NOT NULL,
                $COLUMN_DURATION_MS INTEGER NOT NULL,
                $COLUMN_LISTENED_MS INTEGER NOT NULL,
                $COLUMN_TIMESTAMP INTEGER NOT NULL
            )
        """.trimIndent()
        db.execSQL(createTableSql)
        createIndexes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createIndexes(db)
        }
    }

    private fun createIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_events_timestamp ON $TABLE_EVENTS($COLUMN_TIMESTAMP)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_events_track_id ON $TABLE_EVENTS($COLUMN_TRACK_ID)")
    }

    fun insertEvent(event: ListeningEvent) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COLUMN_TRACK_ID, event.trackId)
            put(COLUMN_TITLE, event.trackTitle)
            put(COLUMN_ARTIST, event.artistName)
            put(COLUMN_THUMBNAIL, event.thumbnailUrl)
            put(COLUMN_DURATION_MS, event.durationMs)
            put(COLUMN_LISTENED_MS, event.listenedMs)
            put(COLUMN_TIMESTAMP, event.timestamp)
        }
        db.insert(TABLE_EVENTS, null, values)
    }

    fun getTotalListeningTimeMs(startTime: Long, endTime: Long): Long {
        val db = readableDatabase
        val sql = "SELECT SUM($COLUMN_LISTENED_MS) FROM $TABLE_EVENTS WHERE $COLUMN_TIMESTAMP BETWEEN ? AND ?"
        val cursor = db.rawQuery(sql, arrayOf(startTime.toString(), endTime.toString()))
        var total = 0L
        if (cursor.moveToFirst()) {
            total = cursor.getLong(0)
        }
        cursor.close()
        return total
    }

    fun getSongsListenedMoreThanTwice(startTime: Long, endTime: Long): List<TopTrackStat> {
        val db = readableDatabase
        val sql = """
            SELECT $COLUMN_TRACK_ID, $COLUMN_TITLE, $COLUMN_ARTIST, $COLUMN_THUMBNAIL, COUNT(*), SUM($COLUMN_LISTENED_MS)
            FROM $TABLE_EVENTS
            WHERE $COLUMN_TIMESTAMP BETWEEN ? AND ?
            GROUP BY $COLUMN_TRACK_ID
            HAVING COUNT(*) >= 2
            ORDER BY COUNT(*) DESC, SUM($COLUMN_LISTENED_MS) DESC
        """.trimIndent()

        val cursor = db.rawQuery(sql, arrayOf(startTime.toString(), endTime.toString()))
        val list = mutableListOf<TopTrackStat>()
        while (cursor.moveToNext()) {
            list.add(
                TopTrackStat(
                    trackId = cursor.getString(0),
                    title = cursor.getString(1),
                    artist = cursor.getString(2),
                    thumbnailUrl = cursor.getString(3),
                    playCount = cursor.getInt(4),
                    totalTimeMs = cursor.getLong(5)
                )
            )
        }
        cursor.close()
        return list
    }

    fun getTopArtists(startTime: Long, endTime: Long, limit: Int = 5): List<TopArtistStat> {
        val db = readableDatabase
        val sql = """
            SELECT $COLUMN_ARTIST, COUNT(*), SUM($COLUMN_LISTENED_MS)
            FROM $TABLE_EVENTS
            WHERE $COLUMN_TIMESTAMP BETWEEN ? AND ?
            GROUP BY $COLUMN_ARTIST
            ORDER BY COUNT(*) DESC, SUM($COLUMN_LISTENED_MS) DESC
            LIMIT ?
        """.trimIndent()

        val cursor = db.rawQuery(sql, arrayOf(startTime.toString(), endTime.toString(), limit.toString()))
        val list = mutableListOf<TopArtistStat>()
        while (cursor.moveToNext()) {
            list.add(
                TopArtistStat(
                    artistName = cursor.getString(0),
                    playCount = cursor.getInt(1),
                    totalTimeMs = cursor.getLong(2)
                )
            )
        }
        cursor.close()
        return list
    }

    /**
     * Calculates Speed Dial tracks using Exponential Time Decay Scoring: S = sum(1 * e^(-lambda * t))
     * Includes artist deduplication (max 2 tracks per primary artist for variety).
     */
    fun getExponentialDecaySpeedDialTracks(limit: Int = 26): List<Track> {
        val db = readableDatabase
        val now = System.currentTimeMillis()
        val lambda = 0.05 // Decay constant

        val cutoffTime = now - (60L * 24 * 60 * 60 * 1000L) // Last 60 days
        val sql = """
            SELECT $COLUMN_TRACK_ID, $COLUMN_TITLE, $COLUMN_ARTIST, $COLUMN_THUMBNAIL, $COLUMN_TIMESTAMP
            FROM $TABLE_EVENTS
            WHERE $COLUMN_TIMESTAMP >= ?
        """.trimIndent()

        val cursor = db.rawQuery(sql, arrayOf(cutoffTime.toString()))
        val scoreMap = mutableMapOf<String, Double>()
        val trackMap = mutableMapOf<String, Track>()

        while (cursor.moveToNext()) {
            val id = cursor.getString(0)
            val title = cursor.getString(1)
            val artist = cursor.getString(2)
            val thumb = cursor.getString(3)
            val timestamp = cursor.getLong(4)

            val daysAgo = (now - timestamp) / (1000.0 * 60.0 * 60.0 * 24.0)
            val eventScore = Math.exp(-lambda * daysAgo)

            scoreMap[id] = (scoreMap[id] ?: 0.0) + eventScore
            if (!trackMap.containsKey(id)) {
                trackMap[id] = Track(id = id, title = title, artist = artist, thumbnailUrl = thumb)
            }
        }
        cursor.close()

        val artistCountMap = mutableMapOf<String, Int>()
        val result = mutableListOf<Track>()

        val sortedTrackIds = scoreMap.entries.sortedByDescending { it.value }.map { it.key }
        for (id in sortedTrackIds) {
            val track = trackMap[id] ?: continue
            val primaryArtist = track.artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim()?.lowercase().orEmpty()
            val count = artistCountMap[primaryArtist] ?: 0
            if (count < 2) {
                result.add(track)
                artistCountMap[primaryArtist] = count + 1
            }
            if (result.size >= limit) break
        }
        return result
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\recap\RecapDatabaseHelper.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\recap\RecapRepository.kt =====
package com.deep.musicplayer.data.recap

import android.content.Context
import android.util.Log
import com.deep.musicplayer.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

data class RecapSummary(
    val periodName: String,
    val totalMinutesListened: Int,
    val totalSongsListened: Int,
    val topSongs: List<TopTrackStat>,
    val topArtists: List<TopArtistStat>,
    val repeatedSongs: List<TopTrackStat> = emptyList()
)

object RecapRepository {
    private const val TAG = "RecapRepository"
    private var dbHelper: RecapDatabaseHelper? = null

    fun init(context: Context) {
        if (dbHelper == null) {
            dbHelper = RecapDatabaseHelper(context.applicationContext)
        }
    }

    suspend fun getExponentialDecaySpeedDialTracks(limit: Int = 26): List<Track> = withContext(Dispatchers.IO) {
        val helper = dbHelper ?: return@withContext emptyList()
        try {
            helper.getExponentialDecaySpeedDialTracks(limit)
        } catch (e: Exception) {
            Log.w(TAG, "Error getting exponential decay speed dial tracks: ${e.message}")
            emptyList()
        }
    }

    suspend fun logTrackListening(
        track: Track,
        listenedMs: Long
    ) = withContext(Dispatchers.IO) {
        if (listenedMs < 5000L) return@withContext // Ignore skipped tracks under 5 seconds
        val helper = dbHelper ?: return@withContext

        try {
            val event = ListeningEvent(
                trackId = track.id,
                trackTitle = track.title,
                artistName = track.artist,
                thumbnailUrl = track.thumbnailUrl,
                durationMs = track.durationMs,
                listenedMs = listenedMs,
                timestamp = System.currentTimeMillis()
            )
            helper.insertEvent(event)
            Log.d(TAG, "Logged listening event for '${track.title}' ($listenedMs ms)")
        } catch (e: Exception) {
            Log.e(TAG, "Error logging listening event: ${e.message}")
        }
    }

    suspend fun getWeeklyRecap(): RecapSummary = withContext(Dispatchers.IO) {
        val helper = dbHelper ?: return@withContext emptySummary("Weekly Recap")

        val cal = Calendar.getInstance()
        val endTime = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -7)
        val startTime = cal.timeInMillis

        val totalMs = helper.getTotalListeningTimeMs(startTime, endTime)
        val repeated = helper.getSongsListenedMoreThanTwice(startTime, endTime)
        val topArtists = helper.getTopArtists(startTime, endTime, limit = 5)

        RecapSummary(
            periodName = "Weekly Recap",
            totalMinutesListened = (totalMs / 60000L).toInt(),
            totalSongsListened = repeated.sumOf { it.playCount },
            topSongs = repeated,
            topArtists = topArtists,
            repeatedSongs = repeated
        )
    }

    suspend fun getMonthlyRecap(): RecapSummary = withContext(Dispatchers.IO) {
        val helper = dbHelper ?: return@withContext emptySummary("Monthly Recap")

        val cal = Calendar.getInstance()
        val endTime = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -30)
        val startTime = cal.timeInMillis

        val totalMs = helper.getTotalListeningTimeMs(startTime, endTime)
        val repeated = helper.getSongsListenedMoreThanTwice(startTime, endTime)
        val topArtists = helper.getTopArtists(startTime, endTime, limit = 5)

        RecapSummary(
            periodName = "Monthly Recap",
            totalMinutesListened = (totalMs / 60000L).toInt(),
            totalSongsListened = repeated.sumOf { it.playCount },
            topSongs = repeated,
            topArtists = topArtists,
            repeatedSongs = repeated
        )
    }

    private fun emptySummary(title: String) = RecapSummary(
        periodName = title,
        totalMinutesListened = 0,
        totalSongsListened = 0,
        topSongs = emptyList(),
        topArtists = emptyList(),
        repeatedSongs = emptyList()
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\recap\RecapRepository.kt =====

