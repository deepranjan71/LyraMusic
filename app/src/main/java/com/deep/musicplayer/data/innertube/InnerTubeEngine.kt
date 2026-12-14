package com.deep.musicplayer.data.innertube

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
    private const val PUBLIC_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"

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

    suspend fun resolveVideoStreamUrl(videoId: String, clientName: String = "TVHTML5_SIMPLY_EMBEDDED_PLAYER"): ResolvedStream? = withContext(Dispatchers.IO) {
        try {
            val endpoint = "https://www.youtube.com/youtubei/v1/player?key=$PUBLIC_KEY"
            val body = JSONObject().apply {
                put("context", buildClientContextFor(clientName))
                put("videoId", videoId)
                put("racyCheckOk", true)
                put("contentCheckOk", true)
            }

            val ua = when (clientName.uppercase()) {
                "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> "Mozilla/5.0 (SMART-TV; Linux; Tizen 6.0) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/4.0 Chrome/84.0.4147.105 TV Safari/537.36"
                "ANDROID" -> "com.google.android.youtube/19.29.37 (Linux; U; Android 14)"
                else -> "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
            }

            val request = Request.Builder()
                .url(endpoint)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .header("User-Agent", ua)
                .header("Content-Type", "application/json")
                .build()

            client.newCall(request).await().use { response ->
                if (!response.isSuccessful) return@use null
                val responseBody = response.body?.string().orEmpty()
                if (responseBody.isBlank()) return@use null
                val json = JSONObject(responseBody)
                val streamingData = json.optJSONObject("streamingData") ?: return@use null

                val allFormats = JSONArray()
                val legacy = streamingData.optJSONArray("formats")
                if (legacy != null) {
                    for (i in 0 until legacy.length()) allFormats.put(legacy.getJSONObject(i))
                }
                val adaptive = streamingData.optJSONArray("adaptiveFormats")
                if (adaptive != null) {
                    for (i in 0 until adaptive.length()) allFormats.put(adaptive.getJSONObject(i))
                }

                if (allFormats.length() == 0) return@use null

                var bestUrl: String? = null
                var bestMimeType: String? = null
                var bestScore = Long.MIN_VALUE

                for (i in 0 until allFormats.length()) {
                    val fmt = allFormats.getJSONObject(i)
                    val mimeType = fmt.optString("mimeType")
                    val codecs = mimeType.substringAfter("codecs=\"", "").substringBefore("\"")
                    val height = fmt.optInt("height", 0)
                    var url = fmt.optString("url")

                    if (url.isBlank()) {
                        val cipher = fmt.optString("cipher").ifBlank { fmt.optString("signatureCipher") }
                        if (cipher.isNotBlank()) {
                            val params = cipher.split("&").associate {
                                val pair = it.split("=", limit = 2)
                                (pair.getOrNull(0) ?: "") to (pair.getOrNull(1) ?: "")
                            }
                            val rawUrl = URLDecoder.decode(params["url"].orEmpty(), "UTF-8")
                            val signature = URLDecoder.decode(
                                (params["sig"] ?: params["signature"]).orEmpty(),
                                "UTF-8",
                            )
                            val encryptedSignature = URLDecoder.decode(params["s"].orEmpty(), "UTF-8")
                            val sigParam = params["sp"] ?: "sig"
                            if (rawUrl.isNotBlank() && signature.isNotBlank()) {
                                url = "$rawUrl&$sigParam=$signature"
                            } else if (rawUrl.isNotBlank() && encryptedSignature.isBlank()) {
                                url = rawUrl
                            }
                        }
                    }

                    if (url.isNotBlank() && mimeType.startsWith("video/")) {
                        val codecScore = when {
                            codecs.contains("avc1", ignoreCase = true) -> 2
                            codecs.contains("vp9", ignoreCase = true) ||
                                codecs.contains("av01", ignoreCase = true) -> 0
                            else -> 1
                        }
                        val containerScore = if (mimeType.startsWith("video/mp4")) 1 else 0
                        val score = codecScore * 1_000_000_000L +
                            containerScore * 100_000_000L +
                            height * 100_000L +
                            fmt.optInt("bitrate", 0)
                        if (score > bestScore) {
                            bestScore = score
                            bestUrl = url
                            bestMimeType = mimeType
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
        } catch (_: Exception) {
            null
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
            put("context", buildClientContextFor("WEB"))
            put("query", query)
            if (!params.isNullOrBlank()) put("params", params)
        }
        return postJsonUrl("https://www.youtube.com/youtubei/v1/search?key=$PUBLIC_KEY", body)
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
            var root = searchYouTubeRaw(query, "EgIQAQ%3D%3D")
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

            if (results.isEmpty()) {
                root = searchYouTubeRaw(query, null) ?: return@withContext emptyList()
                withContext(Dispatchers.Default) {
                    walkVideoSearchResults(root) { track -> results.putIfAbsent(track.id, track) }
                }
            }
            results.values.toList()
        }
    }

    private suspend fun searchYouTubeContinuationRaw(continuation: String): JSONObject? =
        postJsonUrl(
            "https://www.youtube.com/youtubei/v1/search?key=$PUBLIC_KEY",
            JSONObject().apply {
                put("context", buildClientContextFor("WEB"))
                put("continuation", continuation)
            }
        )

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
        val artist = ownerNode?.optString("simpleText")
            ?.takeIf { it.isNotBlank() }
            ?: ownerNode?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                ?.takeIf { it.isNotBlank() }
            .orEmpty()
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
}
