package com.deep.musicplayer

import android.net.Uri
import android.util.Log
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.Locale
import kotlin.coroutines.resume

/*
 * StreamResolver - Multi-Client YouTube InnerTube Audio Stream Resolver
 *   - tries several sources in parallel, each with a fast timeout
 *   - caches the URL until shortly before it expires (expire= parameter)
 *   - de-duplicates simultaneous lookups for the same song
 *   - prefetch(): resolve the NEXT songs the moment the current one starts
 */

data class ResolvedStream(
    val url: String,
    val clientName: String,
    val headers: Map<String, String> = emptyMap(),
    val expiresAtMs: Long = 0L,
    val label: String? = null,
    val height: Int = 0,          // 0 = Auto (HLS)
    val fps: Int = 30,
    val itag: Int = 0,
    val isHls: Boolean = false,
) {
    val qualityLabel: String
        get() = when {
            isHls || height <= 0 -> "Auto"
            height >= 2160 -> if (fps >= 50) "2160p60 4K" else "2160p 4K"
            height >= 1440 -> if (fps >= 50) "1440p60" else "1440p"
            fps >= 50 -> "${height}p${fps}"
            else -> "${height}p"
        }
}

class StreamSource(
    val name: String,
    val timeoutMs: Long = 4_000L,
    val resolve: suspend (videoId: String) -> ResolvedStream?,
)

class StreamResolver(
    private val scope: CoroutineScope,
    private val sources: List<StreamSource>,
    private val benchAfterFailures: Int = 4,
    private val benchMs: Long = 30_000L,
) {
    private class Entry(val stream: ResolvedStream, val validUntil: Long)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val inFlight = ConcurrentHashMap<String, Deferred<ResolvedStream?>>()
    private val failStreak = ConcurrentHashMap<String, Int>()
    private val benchedUntil = ConcurrentHashMap<String, Long>()

    /** Instant, no network. Null if not cached or about to expire. */
    fun peek(videoId: String): ResolvedStream? =
        cache[videoId]?.takeIf { it.validUntil > now() }?.stream

    suspend fun get(videoId: String): ResolvedStream? {
        peek(videoId)?.let { return it }
        val job = inFlight.getOrPut(videoId) { scope.async(Dispatchers.IO) { resolveUncached(videoId) } }
        return try { job.await() } finally { inFlight.remove(videoId, job) }
    }

    /** Call this as soon as a song starts, for the next one or two songs in the queue. */
    fun prefetch(videoId: String) {
        if (peek(videoId) == null && !inFlight.containsKey(videoId)) scope.launch { get(videoId) }
    }

    /** Call when playback of a cached URL fails (e.g. HTTP 403 / 410): forces a fresh lookup next time. */
    fun invalidate(videoId: String) { cache.remove(videoId) }

    private suspend fun resolveUncached(videoId: String): ResolvedStream? {
        val started = now()

        val fastSources = sources.filter { it.name != "newpipe" }
        val allBenched = fastSources.isNotEmpty() && fastSources.all { (benchedUntil[it.name] ?: 0L) > now() }
        val eligibleSources = if (allBenched) {
            fastSources
        } else {
            fastSources.filter { (benchedUntil[it.name] ?: 0L) <= now() }
        }

        // Race in small waves so a healthy primary client avoids firing all 9 sources at once.
        for (wave in eligibleSources.chunked(WAVE_SIZE)) {
            val waveWinner = coroutineScope {
                val pending = wave.map { source ->
                    source to async(Dispatchers.IO) {
                        val stream = try {
                            withTimeoutOrNull(source.timeoutMs) { source.resolve(videoId) }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Log.w(TAG, "${source.name} failed resolving $videoId", error)
                            null
                        }
                        source to stream?.takeIf { it.url.isNotBlank() }
                    }
                }

                try {
                    val unresolved = pending.toMutableList()
                    while (unresolved.isNotEmpty()) {
                        val completed = select<Pair<StreamSource, ResolvedStream?>> {
                            unresolved.forEach { (_, request) ->
                                request.onAwait { it }
                            }
                        }
                        unresolved.removeAll { it.first === completed.first }
                        val (source, stream) = completed
                        if (stream != null) {
                            val candidate = stream.withMediaHeaders()
                            if (probe(candidate)) {
                                failStreak[source.name] = 0
                                val took = now() - started
                                Log.d(TAG, "${source.name} resolved and verified $videoId in ${took}ms")
                                cache[videoId] = Entry(candidate, validUntil(candidate))
                                return@coroutineScope candidate
                            }
                            Log.w(TAG, "${source.name} returned an unusable media URL for $videoId")
                        }

                        val failures = (failStreak[source.name] ?: 0) + 1
                        failStreak[source.name] = failures
                        if (failures >= benchAfterFailures) {
                            benchedUntil[source.name] = now() + benchMs
                            failStreak[source.name] = 0
                            Log.w(TAG, "Temporarily skipping ${source.name} after $failures stream failures")
                        }
                    }
                    null
                } finally {
                    pending.forEach { (_, request) ->
                        if (!request.isCompleted) request.cancel()
                    }
                }
            }
            if (waveWinner != null) return waveWinner
        }

        // Keep the extractor fallback last; direct InnerTube clients return as soon as one succeeds.
        val newpipeSource = sources.firstOrNull { it.name == "newpipe" } ?: return null
        val newpipeStream = try {
            withTimeoutOrNull(newpipeSource.timeoutMs) {
                withContext(Dispatchers.IO) { newpipeSource.resolve(videoId) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "NewPipe failed resolving $videoId", error)
            null
        }
        if (newpipeStream != null && newpipeStream.url.isNotBlank()) {
            val candidate = newpipeStream.withMediaHeaders()
            if (probe(candidate)) {
                Log.d(TAG, "newpipe resolved and verified $videoId in ${now() - started}ms (fallback)")
                cache[videoId] = Entry(candidate, validUntil(candidate))
                return candidate
            }
            Log.w(TAG, "NewPipe returned an unusable media URL for $videoId")
        }
        return null
    }

    private fun ResolvedStream.withMediaHeaders(): ResolvedStream =
        if (headers.isNotEmpty()) this else copy(
            headers = mediaHeadersForUrl(url).ifEmpty {
                mapOf("User-Agent" to DEFAULT_MEDIA_USER_AGENT)
            }
        )

    private suspend fun probe(stream: ResolvedStream): Boolean {
        val url = stream.url
        if (url.isBlank()) return false
        if (url.startsWith("file://") || url.startsWith("content://")) return true
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false

        val isHls = stream.isHls || url.contains(".m3u8", ignoreCase = true)
        val req = runCatching {
            Request.Builder()
                .url(url)
                .get()
                .apply {
                    stream.headers.forEach { (k, v) -> header(k, v) }
                    if (!isHls) {
                        header("Range", "bytes=0-${PROBE_BYTES - 1}")
                    }
                }
                .build()
        }.getOrNull() ?: return false

        return suspendCancellableCoroutine { cont ->
            val call = probeClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onResponse(call: Call, response: Response) {
                    val ok = response.use { it.isSuccessful }
                    if (cont.isActive) cont.resume(ok)
                }

                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    private fun validUntil(s: ResolvedStream): Long {
        if (s.expiresAtMs > 0L) return s.expiresAtMs - MARGIN_MS
        val expireSec = runCatching { Uri.parse(s.url).getQueryParameter("expire")?.toLong() }.getOrNull()
        return if (expireSec != null) expireSec * 1000L - MARGIN_MS else now() + DEFAULT_TTL_MS
    }

    private fun now() = System.currentTimeMillis()

    companion object {
        private const val PROBE_BYTES = 1024L
        private const val WAVE_SIZE = 3
        private const val DEFAULT_MEDIA_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        private val probeClient = LyraHttpClient.base.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        /**
         * googlevideo checks that the media request resembles the client that
         * minted its URL. NewPipe does not expose those request headers, so
         * recover the client identity carried in the URL query.
         */
        fun mediaHeadersForUrl(url: String): Map<String, String> {
            val parsed = url.toHttpUrlOrNull()
                ?: return mapOf("User-Agent" to DEFAULT_MEDIA_USER_AGENT)
            val client = parsed.queryParameter("c")?.uppercase(Locale.ROOT)
                ?: return mapOf("User-Agent" to DEFAULT_MEDIA_USER_AGENT)
            val version = parsed.queryParameter("cver")
            val origin = when {
                client == "WEB_REMIX" -> "https://music.youtube.com"
                client.startsWith("WEB") || client.startsWith("TVHTML5") || client == "MWEB" ->
                    "https://www.youtube.com"
                else -> null
            }
            val userAgent = when {
                client == "ANDROID_MUSIC" ->
                    "com.google.android.apps.youtube.music/${version ?: "7.16.53"} (Linux; U; Android 14)"
                client.startsWith("IOS") -> {
                    val v = version ?: "19.29.1"
                    "com.google.ios.youtube/$v (iPhone; CPU iPhone OS 17_5_1 like Mac OS X)"
                }
                client == "ANDROID_VR" -> {
                    val v = version ?: "1.52.17"
                    if (v == "1.65.10") {
                        "com.google.android.apps.youtube.vr.oculus/$v " +
                            "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
                    } else {
                        "com.google.android.apps.youtube.vr.oculus/$v (Linux; U; Android 10; Quest 2)"
                    }
                }
                client == "ANDROID_TESTSUITE" ->
                    "com.google.android.youtube/${version ?: "1.9.0"} (Linux; U; Android 11)"
                client.startsWith("ANDROID") -> {
                    val v = version ?: "19.29.37"
                    "com.google.android.youtube/$v (Linux; U; Android 14)"
                }
                client == "WEB_REMIX" || client.startsWith("WEB") || client == "MWEB" ->
                    DEFAULT_MEDIA_USER_AGENT
                client.startsWith("TVHTML5") ->
                    "Mozilla/5.0 (SMART-TV; Linux; Tizen 4.0.0.2) AppleWebkit/605.1.15 " +
                        "(KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15"
                else -> DEFAULT_MEDIA_USER_AGENT
            }
            return buildMap {
                put("User-Agent", userAgent)
                origin?.let {
                    put("Origin", it)
                    put("Referer", "$it/")
                }
            }
        }

        @Volatile private var default: StreamResolver? = null

        /** Call once at startup (e.g. from YouTubeRepository.init()). */
        fun install(resolver: StreamResolver) { default = resolver }

        fun getDefault(): StreamResolver =
            default ?: synchronized(this) {
                default ?: run {
                    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
                    val sources = listOf(
                        StreamSource("android_music") { id ->
                            InnerTubeEngine.resolveStreamUrl(id, "ANDROID_MUSIC")
                        },
                        StreamSource("visionos") { id ->
                            InnerTubeEngine.resolveStreamUrl(id, "VISIONOS")
                        },
                        StreamSource("ios") { id ->
                            InnerTubeEngine.resolveStreamUrl(id, "IOS")
                        },
                        StreamSource("android_vr") { id ->
                            InnerTubeEngine.resolveStreamUrl(id, "ANDROID_VR")
                        },
                        StreamSource("web_remix") { id ->
                            InnerTubeEngine.resolveStreamUrl(id, "WEB_REMIX")
                        },
                        StreamSource("android_testsuite") { id ->
                            InnerTubeEngine.resolveStreamUrl(id, "ANDROID_TESTSUITE")
                        },
                        StreamSource("android") { id ->
                            InnerTubeEngine.resolveStreamUrl(id, "ANDROID")
                        },
                        StreamSource("tvhtml5") { id ->
                            InnerTubeEngine.resolveStreamUrl(id, "TVHTML5_SIMPLY_EMBEDDED_PLAYER")
                        },
                        StreamSource("piped") { id ->
                            YouTubeRepository.resolveWithPiped(id)
                        },
                        StreamSource("newpipe") { id ->
                            YouTubeRepository.resolveWithNewPipe(id)
                        }
                    )
                    val instance = StreamResolver(scope, sources)
                    default = instance
                    instance
                }
            }

        private const val TAG = "StreamResolver"
        private const val MARGIN_MS = 5 * 60_000L          // refresh 5 min before the URL dies
        private const val DEFAULT_TTL_MS = 60 * 60_000L    // if the URL has no expire= parameter
    }
}
