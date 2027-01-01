# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\LyraShimmer.kt =====
package com.deep.musicplayer

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.remember

fun Modifier.shimmerEffect(
    shape: Shape = RoundedCornerShape(12.dp)
): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val x by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerX"
    )

    val shimmerColors = remember {
        listOf(
            Color(0x992C2C2E),
            Color(0xE63A3A3C),
            Color(0x992C2C2E)
        )
    }

    this
        .clip(shape)
        .drawWithCache {
            onDrawBehind {
                val w = size.width
                val start = -w + 2f * w * x
                drawRect(
                    Brush.linearGradient(
                        colors = shimmerColors,
                        start = Offset(start, 0f),
                        end = Offset(start + w, size.height)
                    )
                )
            }
        }
}

@Composable
fun LyraWaveformLoading(
    modifier: Modifier = Modifier,
    barCount: Int = 5,
    maxHeight: Dp = 32.dp
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val heights = (0 until barCount).map { index ->
        val duration = 400 + index * 120
        transition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar_$index"
        )
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEach { animHeight ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(maxHeight * animHeight.value)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFFA2D48))
            )
        }
    }
}

@Composable
fun HomeSkeletonScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Top Header Title Skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .height(36.dp)
                    .shimmerEffect(RoundedCornerShape(8.dp))
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .shimmerEffect(CircleShape)
            )
        }

        // Section Title Skeleton
        Box(
            modifier = Modifier
                .width(140.dp)
                .height(22.dp)
                .shimmerEffect(RoundedCornerShape(6.dp))
        )

        // Horizontal Album Cards Skeleton Row
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            repeat(3) {
                Column(modifier = Modifier.width(140.dp)) {
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .shimmerEffect(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(110.dp)
                            .height(16.dp)
                            .shimmerEffect(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(80.dp)
                            .height(12.dp)
                            .shimmerEffect(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // Quick Picks 2x2 Grid Skeletons
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(22.dp)
                .shimmerEffect(RoundedCornerShape(6.dp))
        )

        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .shimmerEffect(RoundedCornerShape(10.dp))
                    )
                }
            }
        }

        // Track List Skeletons
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .shimmerEffect(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(16.dp)
                            .shimmerEffect(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(12.dp)
                            .shimmerEffect(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}

@Composable
fun LyricsSkeletonScreen(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val widths = listOf(0.75f, 0.90f, 0.60f, 0.85f, 0.70f, 0.95f, 0.65f, 0.80f)
        widths.forEach { fraction ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(28.dp)
                    .shimmerEffect(RoundedCornerShape(8.dp))
            )
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\LyraShimmer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\lyrics\EnhancedLrcParser.kt =====
package com.deep.musicplayer.lyrics

data class WordTimestamp(
    val word: String,
    val startMs: Long,
    val endMs: Long
)

data class SyllableLyricLine(
    val lineStartMs: Long,
    val lineEndMs: Long,
    val words: List<WordTimestamp>,
    val fullText: String = words.joinToString(" ") { it.word }
)

object EnhancedLrcParser {
    private val LINE_TIME_REGEX = Regex("""\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?\]""")
    private val WORD_TIME_REGEX = Regex("""<(\d{2}):(\d{2})(?:\.(\d{2,3}))?>\s*([^<]*)""")

    fun parse(lrcContent: String): List<SyllableLyricLine> {
        val lines = mutableListOf<SyllableLyricLine>()

        lrcContent.lineSequence().forEach { rawLine ->
            val lineMatch = LINE_TIME_REGEX.find(rawLine) ?: return@forEach
            val lineStartMs = parseTime(lineMatch.groupValues[1], lineMatch.groupValues[2], lineMatch.groupValues[3])

            val remainingText = rawLine.substring(lineMatch.range.last + 1)
            val wordMatches = WORD_TIME_REGEX.findAll(remainingText).toList()

            if (wordMatches.isNotEmpty()) {
                val words = mutableListOf<WordTimestamp>()
                for (i in wordMatches.indices) {
                    val match = wordMatches[i]
                    val startMs = parseTime(match.groupValues[1], match.groupValues[2], match.groupValues[3])
                    val wordText = match.groupValues[4].trim()

                    // Compute duration up to next word or default 500ms
                    val endMs = if (i < wordMatches.lastIndex) {
                        val nextMatch = wordMatches[i + 1]
                        parseTime(nextMatch.groupValues[1], nextMatch.groupValues[2], nextMatch.groupValues[3])
                    } else {
                        startMs + 500L
                    }

                    if (wordText.isNotEmpty()) {
                        words.add(WordTimestamp(wordText, startMs, endMs))
                    }
                }

                if (words.isNotEmpty()) {
                    lines.add(
                        SyllableLyricLine(
                            lineStartMs = lineStartMs,
                            lineEndMs = words.last().endMs,
                            words = words
                        )
                    )
                }
            } else {
                // Fallback for lines without word tags
                val text = remainingText.trim()
                if (text.isNotEmpty()) {
                    lines.add(
                        SyllableLyricLine(
                            lineStartMs = lineStartMs,
                            lineEndMs = lineStartMs + 3000L,
                            words = listOf(WordTimestamp(text, lineStartMs, lineStartMs + 3000L))
                        )
                    )
                }
            }
        }
        return lines.sortedBy { it.lineStartMs }
    }

    private fun parseTime(min: String, sec: String, millis: String?): Long {
        val m = min.toLongOrNull() ?: 0L
        val s = sec.toLongOrNull() ?: 0L
        val ms = when (millis?.length) {
            2 -> (millis.toLongOrNull() ?: 0L) * 10
            3 -> millis.toLongOrNull() ?: 0L
            else -> 0L
        }
        return (m * 60 + s) * 1000 + ms
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\lyrics\EnhancedLrcParser.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\lyrics\MultiLyricsProvider.kt =====
package com.deep.musicplayer.lyrics

import android.util.Base64
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object MultiLyricsProvider {
    private const val TAG = "MultiLyricsProvider"

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .build()

    suspend fun fetchBestLyrics(
        title: String,
        artist: String,
        durationSec: Long = 0L,
        lyricBrowseId: String = ""
    ): String? = withContext(Dispatchers.IO) {
        val cleanTitle = sanitizeTitle(title)
        val cleanArtist = sanitizeArtist(artist)

        // 1. YouTube Music Native Timed Subtitles (Highest precision when browseId is valid)
        if (lyricBrowseId.isNotBlank() && lyricBrowseId.contains("MPLYt_")) {
            InnerTubeEngine.getYouTubeMusicLyrics(lyricBrowseId)?.let {
                if (it.isNotBlank()) return@withContext it
            }
        }

        // 2. LRCLIB (Primary database for synced word & line timestamps)
        fetchFromLrcLib(cleanTitle, cleanArtist, durationSec)?.let {
            if (it.isNotBlank()) return@withContext it
        }

        // 3. NetEase Cloud Music (Massive catalog for Asian, Pop & Global tracks)
        fetchFromNetEase(cleanTitle, cleanArtist)?.let {
            if (it.isNotBlank()) return@withContext it
        }

        // 4. KuGou Music (High match rate for remakes, live songs & covers)
        fetchFromKuGou(cleanTitle, cleanArtist)?.let {
            if (it.isNotBlank()) return@withContext it
        }

        // 5. Textyl Community Fallback
        fetchFromTextyl(cleanTitle, cleanArtist)
    }

    // --- Provider 1: LRCLIB ---
    private fun fetchFromLrcLib(title: String, artist: String, durationSec: Long): String? {
        return try {
            val qTitle = URLEncoder.encode(title, "UTF-8")
            val qArtist = URLEncoder.encode(artist, "UTF-8")
            var urlStr = "https://lrclib.net/api/get?track_name=$qTitle&artist_name=$qArtist"
            if (durationSec > 0) urlStr += "&duration=$durationSec"

            val request = Request.Builder()
                .url(urlStr)
                .header("User-Agent", "LyraMusic/4.1 (Android)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val json = JSONObject(body)
                json.optString("syncedLyrics").takeIf { it.isNotBlank() }
                    ?: json.optString("plainLyrics").takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    // --- Provider 2: NetEase Cloud Music API (163) ---
    private fun fetchFromNetEase(title: String, artist: String): String? {
        return try {
            val keyword = URLEncoder.encode("$title $artist", "UTF-8")
            val searchUrl = "https://music.163.com/api/search/get/web?csrf_token=&hlpretag=&hlposttag=&s=$keyword&type=1&offset=0&total=true&limit=1"

            val searchReq = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .header("Referer", "https://music.163.com")
                .build()

            client.newCall(searchReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val songId = json.optJSONObject("result")
                    ?.optJSONArray("songs")
                    ?.optJSONObject(0)
                    ?.optLong("id", -1L) ?: return null

                if (songId <= 0L) return null

                val lyricUrl = "https://music.163.com/api/song/lyric?os=pc&id=$songId&lv=-1&kv=-1&tv=-1"
                val lyricReq = Request.Builder().url(lyricUrl).header("Referer", "https://music.163.com").build()

                client.newCall(lyricReq).execute().use { lyricResp ->
                    if (!lyricResp.isSuccessful) return null
                    val lyricJson = JSONObject(lyricResp.body?.string().orEmpty())
                    lyricJson.optJSONObject("lrc")?.optString("lyric")?.takeIf { it.isNotBlank() }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    // --- Provider 3: KuGou Search ---
    private fun fetchFromKuGou(title: String, artist: String): String? {
        return try {
            val keyword = URLEncoder.encode("$artist - $title", "UTF-8")
            val searchUrl = "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=$keyword&duration="

            val req = Request.Builder().url(searchUrl).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val candidates = json.optJSONArray("candidates") ?: return null
                if (candidates.length() == 0) return null

                val first = candidates.getJSONObject(0)
                val id = first.optString("id")
                val accessKey = first.optString("accesskey")

                val downloadUrl = "https://lyrics.kugou.com/download?ver=1&client=pc&id=$id&accesskey=$accessKey&fmt=lrc&charset=utf8"
                client.newCall(Request.Builder().url(downloadUrl).build()).execute().use { dlResp ->
                    val dlJson = JSONObject(dlResp.body?.string().orEmpty())
                    val base64Content = dlJson.optString("content")
                    if (base64Content.isNotBlank()) {
                        String(Base64.decode(base64Content, Base64.DEFAULT), Charsets.UTF_8)
                    } else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    // --- Provider 4: Textyl API ---
    private fun fetchFromTextyl(title: String, artist: String): String? {
        return try {
            val q = URLEncoder.encode("$title $artist", "UTF-8")
            val url = "https://api.textyl.co/api/lyrics?q=$q"
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                json.optString("lrc").takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeTitle(raw: String): String {
        return raw.replace(Regex("""(?i)\b(official\s+video|official\s+audio|music\s+video|lyric\s+video|remaster(ed)?|hd|4k)\b"""), "")
            .replace(Regex("""[\[(].*?[\])]"""), "")
            .trim()
    }

    private fun sanitizeArtist(raw: String): String {
        return raw.split(",", "&", "feat.", "ft.", "•").firstOrNull()?.trim() ?: raw.trim()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\lyrics\MultiLyricsProvider.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\LyricsRepository.kt =====
package com.deep.musicplayer

import android.content.Context
import android.util.Log
import com.deep.musicplayer.lyrics.MultiLyricsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class LrcLine(
    val timestampMs: Long,
    val text: String
)

object LyricsRepository {
    private const val TAG = "LyricsRepository"
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    // ---- cache: memory (instant re-open) + disk (works offline) ----
    private var cacheDir: File? = null
    private val memory = object : LinkedHashMap<String, List<LrcLine>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LrcLine>>?): Boolean = size > 60
    }
    private val recentMisses = ConcurrentHashMap<String, Long>()
    private const val MISS_TTL_MS = 10 * 60_000L

    /** Optional but recommended: enables the offline disk cache. Call once from MainActivity. */
    fun init(context: Context) {
        cacheDir = File(context.applicationContext.cacheDir, "lyrics").apply { mkdirs() }
    }

    fun getMemoryCachedLyrics(title: String, artist: String): List<LrcLine>? {
        val key = cacheKey(title, artist)
        return synchronized(memory) {
            memory[key] ?: readDisk(key)
        }
    }

    private fun cacheKey(title: String, artist: String): String {
        val raw = "${title.trim().lowercase()}|${artist.trim().lowercase()}"
        return MessageDigest.getInstance("MD5").digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    private fun readDisk(key: String): List<LrcLine>? = try {
        val file = File(cacheDir ?: return null, "$key.json")
        if (!file.exists()) null else {
            val arr = JSONArray(file.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                LrcLine(o.getLong("t"), o.getString("x"))
            }.takeIf { it.isNotEmpty() }
        }
    } catch (e: Exception) {
        null
    }

    private fun writeDisk(key: String, lines: List<LrcLine>) {
        try {
            val dir = cacheDir ?: return
            val arr = JSONArray()
            lines.forEach { arr.put(JSONObject().put("t", it.timestampMs).put("x", it.text)) }
            File(dir, "$key.json").writeText(arr.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Lyrics cache write failed: ${e.message}")
        }
    }

    private val plainMemory = ConcurrentHashMap<String, String>()

    suspend fun getPlainLyrics(title: String, artist: String, durationSec: Int = 0): String? =
        withContext(Dispatchers.IO) {
            if (title.isBlank()) return@withContext null
            val t = cleanSearchTerm(title)
            val a = cleanSearchTerm(artist)
            val key = cacheKey(t, a)
            plainMemory[key]?.let { return@withContext it }
            try {
                val dur = if (durationSec > 0) "&duration=$durationSec" else ""
                val url = "https://lrclib.net/api/get?track_name=${URLEncoder.encode(t, "UTF-8")}" +
                    "&artist_name=${URLEncoder.encode(a, "UTF-8")}$dur"
                val req = Request.Builder().url(url).addHeader("User-Agent", "LyraMusicPlayer/1.0").build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@withContext null
                    val json = JSONObject(body)
                    if (json.isNull("plainLyrics")) return@withContext null
                    json.optString("plainLyrics").takeIf { it.isNotBlank() }
                        ?.also { plainMemory[key] = it }
                }
            } catch (e: Exception) {
                null
            }
        }

    private val rewriteMemory = ConcurrentHashMap<String, List<String>>()

    suspend fun getRewritten(
        title: String, artist: String, lines: List<LrcLine>, mode: LyricsMode
    ): List<String>? = withContext(Dispatchers.IO) {
        if (mode == LyricsMode.ORIGINAL || lines.isEmpty()) return@withContext null
        val key = cacheKey(cleanSearchTerm(title), cleanSearchTerm(artist)) + "_" + mode.name
        rewriteMemory[key]?.takeIf { it.size == lines.size }?.let { return@withContext it }

        val file = cacheDir?.let { File(it, "$key.json") }
        runCatching {
            if (file?.exists() == true) {
                val arr = JSONArray(file.readText())
                if (arr.length() == lines.size) {
                    return@withContext List(arr.length()) { arr.getString(it) }
                        .also { rewriteMemory[key] = it }
                }
            }
        }

        GeminiLLMManager.rewriteLyrics(lines.map { it.text }, mode)?.also { out ->
            rewriteMemory[key] = out
            runCatching { file?.writeText(JSONArray(out).toString()) }
        }
    }

    /**
     * [durationSec] (optional) lets LRCLIB pick the version that matches this exact
     * recording instead of any song with the same name.
     */
    suspend fun getSyncedLyrics(title: String, artist: String, durationSec: Int = 0): List<LrcLine> = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext emptyList()

        val cleanTitle = cleanSearchTerm(title)
        val cleanArtist = cleanSearchTerm(artist)
        val key = cacheKey(cleanTitle, cleanArtist)

        synchronized(memory) { memory[key] }?.let { return@withContext it }
        readDisk(key)?.let { disk ->
            synchronized(memory) { memory[key] = disk }
            return@withContext disk
        }
        recentMisses[key]?.let { missedAt ->
            if (System.currentTimeMillis() - missedAt < MISS_TTL_MS) return@withContext emptyList()
        }

        // LRCLIB exact + search run at the same time (they used to run one after the other,
        // so a miss could take 16+ seconds before KuGou was even tried).
        val lrclib = coroutineScope {
            val exact = async(Dispatchers.IO) { fetchFromLrcLibExact(cleanTitle, cleanArtist, durationSec) }
            val search = async(Dispatchers.IO) { fetchFromLrcLibSearch(cleanTitle, cleanArtist, durationSec) }
            exact.await().ifEmpty { search.await() }
        }
        val result = lrclib.ifEmpty { fetchFromKuGou(cleanTitle, cleanArtist) }

        if (result.isNotEmpty()) {
            synchronized(memory) { memory[key] = result }
            writeDisk(key, result)
        } else {
            recentMisses[key] = System.currentTimeMillis()
        }
        result
    }

    private fun fetchFromLrcLibExact(title: String, artist: String, durationSec: Int): List<LrcLine> {
        return try {
            val encodedTitle = URLEncoder.encode(title, "UTF-8")
            val encodedArtist = URLEncoder.encode(artist, "UTF-8")
            val durationParam = if (durationSec > 0) "&duration=$durationSec" else ""
            val url = "https://lrclib.net/api/get?track_name=$encodedTitle&artist_name=$encodedArtist$durationParam"
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "LyraMusicPlayer/1.0")
                .build()

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && body.isNotBlank()) {
                    val json = JSONObject(body)
                    val synced = json.optString("syncedLyrics")
                    if (synced.isNotBlank()) return parseLrc(synced)
                }
            }
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "LrcLib exact search failed: ${e.message}")
            emptyList()
        }
    }

    suspend fun getRawLrcContent(title: String, artist: String, durationSec: Int = 0): String? = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext null
        MultiLyricsProvider.fetchBestLyrics(title, artist, durationSec.toLong())
    }

    private fun fetchFromLrcLibSearch(title: String, artist: String, durationSec: Int): List<LrcLine> {
        return try {
            val query = "$title $artist".trim()
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = "https://lrclib.net/api/search?q=$encodedQuery"
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "LyraMusicPlayer/1.0")
                .build()

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && body.isNotBlank()) {
                    val array = JSONArray(body)
                    var bestSynced: String? = null
                    var bestDiff = Double.MAX_VALUE
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        val synced = item.optString("syncedLyrics")
                        if (synced.isBlank()) continue
                        // Prefer the result whose length is closest to the playing song.
                        val diff = if (durationSec > 0 && item.has("duration")) {
                            abs(item.optDouble("duration", 0.0) - durationSec)
                        } else {
                            i.toDouble()
                        }
                        if (diff < bestDiff) {
                            bestDiff = diff
                            bestSynced = synced
                        }
                    }
                    bestSynced?.let { return parseLrc(it) }
                }
            }
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "LrcLib general search failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchFromKuGou(title: String, artist: String): List<LrcLine> {
        return try {
            val query = URLEncoder.encode("$title $artist".trim(), "UTF-8")
            val searchUrl = "https://songsearch.kugou.com/song_search_v2?keyword=$query&page=1&pagesize=1"
            val searchReq = Request.Builder()
                .url(searchUrl)
                .addHeader("User-Agent", "Mozilla/5.0")
                .build()

            var hash: String? = null
            client.newCall(searchReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && body.isNotBlank()) {
                    val lists = JSONObject(body).optJSONObject("data")?.optJSONArray("lists")
                    if (lists != null && lists.length() > 0) {
                        val first = lists.getJSONObject(0)
                        hash = first.optString("HQFileHash").ifBlank { first.optString("FileHash") }
                    }
                }
            }

            if (!hash.isNullOrBlank()) {
                val lyricsUrl = "https://wwwapi.kugou.com/yy/index.php?r=play/getdata&hash=$hash"
                val lyricsReq = Request.Builder()
                    .url(lyricsUrl)
                    .addHeader("User-Agent", "Mozilla/5.0")
                    .build()

                client.newCall(lyricsReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && body.isNotBlank()) {
                        val lyricsStr = JSONObject(body).optJSONObject("data")?.optString("lyrics")
                        if (!lyricsStr.isNullOrBlank()) {
                            return parseLrc(lyricsStr)
                        }
                    }
                }
            }
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "KuGou lyrics search failed: ${e.message}")
            emptyList()
        }
    }

    private fun cleanSearchTerm(term: String): String {
        return term
            .replace(Regex("(?i)\\(official.*?\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?i)\\[official.*?\\]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?i)\\(lyric.*?\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?i)\\[lyric.*?\\]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?i)\\(audio.*?\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?i)ft\\..*?$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("(?i)feat\\..*?$", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private val LEADING_TIME_TAGS = Regex("^(?:\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?])+")
    private val SINGLE_TIME_TAG = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val OFFSET_TAG = Regex("\\[offset:\\s*([+-]?\\d+)]", RegexOption.IGNORE_CASE)
    private val WORD_TIME_TAG = Regex("<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>")

    /**
     * Handles what the old parser dropped or garbled: several timestamps on one line
     * ([00:10.00][00:50.00]chorus), timestamps without fractions, 1-digit fractions,
     * word-level <00:12.34> tags and the [offset:] header.
     */
    private fun parseLrc(lrcText: String): List<LrcLine> {
        val offsetMs = OFFSET_TAG.find(lrcText)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val out = ArrayList<LrcLine>()

        for (rawLine in lrcText.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("[")) continue
            val leading = LEADING_TIME_TAGS.find(line) ?: continue
            val text = line.substring(leading.range.last + 1)
                .replace(WORD_TIME_TAG, "")
                .trim()
            if (text.isBlank()) continue

            for (tag in SINGLE_TIME_TAG.findAll(leading.value)) {
                val min = tag.groupValues[1].toLongOrNull() ?: continue
                val sec = tag.groupValues[2].toLongOrNull() ?: continue
                val frac = tag.groupValues[3]
                val ms = when (frac.length) {
                    0 -> 0L
                    1 -> (frac.toLongOrNull() ?: 0L) * 100L
                    2 -> (frac.toLongOrNull() ?: 0L) * 10L
                    else -> frac.take(3).toLongOrNull() ?: 0L
                }
                val total = ((min * 60 + sec) * 1000 + ms - offsetMs).coerceAtLeast(0L)
                out.add(LrcLine(total, text))
            }
        }
        return out.sortedBy { it.timestampMs }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\LyricsRepository.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\MainActivity.kt =====
@file:OptIn(ExperimentalSharedTransitionApi::class, UnstableApi::class)
package com.deep.musicplayer

import com.deep.musicplayer.ui.onboarding.OnboardingScreen
import com.deep.musicplayer.ui.theme.LyraMusicTheme

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.view.Display
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import androidx.core.app.ActivityCompat
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlin.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import androidx.compose.runtime.CompositionLocalProvider
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.LocalAppHazeState
import com.deep.musicplayer.ui.applemusic.AlbumScreen
import com.deep.musicplayer.ui.applemusic.AmbientGlassCanvas
import com.deep.musicplayer.ui.applemusic.AppleMusicHomeScreenWrapper
import com.deep.musicplayer.ui.applemusic.ArtistScreen
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.FoldingTabBar
import com.deep.musicplayer.ui.applemusic.MusicNavigator
import com.deep.musicplayer.ui.applemusic.NavTab
import com.deep.musicplayer.ui.applemusic.TabBarContainerHeight
import com.deep.musicplayer.ui.applemusic.TabBarHorizontalInset
import com.deep.musicplayer.ui.applemusic.TabBarVerticalInset
import com.deep.musicplayer.ui.applemusic.rememberFoldConnection
import com.deep.musicplayer.ui.player.MusicVideoEngine
import com.deep.musicplayer.ui.recap.RecapScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {
    private var mediaController: MediaController? = null

    var isInPipMode by mutableStateOf(false)
        private set

    fun updatePipParams(shouldAutoEnter: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(shouldAutoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        setPictureInPictureParams(builder.build())
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S &&
            SettingsManager.isVideoModeEnabled &&
            QueueManager.currentTrack != null
        ) {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }

        EqualizerManager.init(this)
        EqStudioDsp.init(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        consumeIntentData(intent)

        if (QueueManager.currentQueue.isEmpty()) {
            lifecycleScope.launch(Dispatchers.IO) {
                val savedState = QueuePersistenceHelper.loadQueueState(applicationContext)
                if (savedState != null && savedState.queue.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        if (QueueManager.currentQueue.isEmpty()) {
                            QueueManager.setQueue(savedState.queue, savedState.currentIndex)
                        }
                    }
                }
            }
        }

        val sessionToken = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()

        setContent {
            val isPureAmoled = SettingsManager.isPureAmoledMode
            val activeTrack = QueueManager.currentTrack
            val activeDominantColors = rememberDominantColors(
                context = LocalContext.current,
                artworkUri = activeTrack?.thumbnailUrl.orEmpty()
            )

            LyraMusicTheme(
                pureBlack = isPureAmoled,
                themeColor = activeDominantColors.primary
            ) {
                val prefs = remember { getSharedPreferences("AppSettings", MODE_PRIVATE) }
                var showOnboarding by remember {
                    mutableStateOf(!prefs.getBoolean("has_seen_onboarding_lyra", false))
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (showOnboarding) {
                        OnboardingScreen(
                            onComplete = {
                                showOnboarding = false
                            }
                        )
                    } else {
                        var isControllerReady by remember { mutableStateOf(false) }

                        DisposableEffect(Unit) {
                            val listener = Runnable {
                                mediaController = controllerFuture.get()
                                isControllerReady = true
                            }
                            controllerFuture.addListener(listener, ContextCompat.getMainExecutor(this@MainActivity))
                            onDispose {
                                MediaController.releaseFuture(controllerFuture)
                                mediaController = null
                            }
                        }

                        val controller = mediaController
                        if (isControllerReady && controller != null) {
                            AppleMusicRoot(controller = controller)
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "Lyra",
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    LyraWaveformLoading(maxHeight = 36.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun applyHighRefreshRate() {
        try {
            val displayManager = getSystemService(DISPLAY_SERVICE) as? DisplayManager
            val displayObj = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            val maxRate = displayObj?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 120f
            if (maxRate > 60f) {
                window.attributes = window.attributes.apply {
                    preferredRefreshRate = maxRate
                }
            }
        } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        // Run once when activity resumes, not during onCreate which blocks first frame
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !highRefreshAppliedThisSession) {
            highRefreshAppliedThisSession = true
            applyHighRefreshRate()
        }
    }
    private var highRefreshAppliedThisSession = false

    private fun consumeIntentData(intent: Intent?) {
        val data = intent?.dataString ?: intent?.getStringExtra(Intent.EXTRA_TEXT) ?: return
        if (data.isNotBlank() && (data.contains("http://") || data.contains("https://"))) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = PlaylistImporter.importFromUrl(data)
                if (res.success) {
                    val pl = PlaylistManager.playlists.value.firstOrNull { it.title == res.playlistTitle }
                    if (pl != null && pl.tracks.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            QueueManager.setQueue(pl.tracks, 0, pl.title)
                            Toast.makeText(applicationContext, "Opened '${pl.title}'!", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntentData(intent)
    }
}

@OptIn(UnstableApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun AppleMusicRoot(controller: MediaController) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf<Screen>(Screen.ListenNow) }
    var selectedAlbum by remember { mutableStateOf<Album?>(null) }
    var selectedArtist by remember { mutableStateOf<Artist?>(null) }
    var albumParentArtist by remember { mutableStateOf<Artist?>(null) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var availableUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isResolvingStream by remember { mutableStateOf(false) }

    var isPlaying by remember { mutableStateOf(controller.isPlaying) }
    var currentTrackTitle by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()) }
    var currentTrackArtist by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()) }
    var currentArtworkUri by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.artworkUri?.toString().orEmpty()) }
    val positionState = remember { mutableLongStateOf(0L) }
    val positionProvider = remember(controller) { { positionState.longValue } }
    var totalDuration by remember { mutableLongStateOf(0L) }
    val playerSheetState = rememberPlayerSheetState()
    val isPlayerExpanded by remember {
        derivedStateOf { playerSheetState.progress.value > 0.1f }
    }

    DisposableEffect(controller) {
        MusicVideoEngine.attach(controller)
        onDispose { MusicVideoEngine.attach(null) }
    }

    LaunchedEffect(Unit) {
        MusicNavigator.onOpenAlbum = { album ->
            coroutineScope.launch { playerSheetState.collapse() }
            selectedAlbum = album
        }
        MusicNavigator.onOpenArtist = { artist ->
            coroutineScope.launch { playerSheetState.collapse() }
            selectedArtist = artist
        }
    }

    // Step-by-step Back gesture handling
    BackHandler(
        enabled = showUpdateDialog || showEqualizerSheet || isPlayerExpanded ||
            showSettingsScreen || selectedArtist != null || selectedAlbum != null ||
            currentTab != Screen.ListenNow
    ) {
        when {
            showUpdateDialog -> showUpdateDialog = false
            showEqualizerSheet -> showEqualizerSheet = false
            isPlayerExpanded -> coroutineScope.launch { playerSheetState.collapse() }
            showSettingsScreen -> showSettingsScreen = false
            selectedAlbum != null -> {
                selectedAlbum = null
                if (albumParentArtist != null) {
                    selectedArtist = albumParentArtist
                    albumParentArtist = null
                }
            }
            selectedArtist != null -> selectedArtist = null
            currentTab != Screen.ListenNow -> currentTab = Screen.ListenNow
        }
    }

    fun playTrack(track: Track, broadcast: Boolean = true) {
        currentTrackTitle = track.title
        currentTrackArtist = track.artist
        currentArtworkUri = track.thumbnailUrl

        if (broadcast && TogetherSessionManager.activeSession.value?.isHost == true) {
            TogetherSessionManager.broadcastPlaybackState(track, true, 0L)
        }
        val qIndex = QueueManager.currentQueue.indexOfFirst { it.id == track.id }
        if (qIndex != -1) {
            QueueManager.jumpToIndex(qIndex)
        }
        RecentlyPlayedManager.addTrack(track)

        coroutineScope.launch {
            val uriStr = withContext(Dispatchers.IO) {
                val localTrackUri = track.audioUri?.takeIf { it.isNotBlank() }
                val localFile = getLocalTrackFile(context, track)
                when {
                    localTrackUri != null -> localTrackUri
                    localFile != null && localFile.exists() -> Uri.fromFile(localFile).toString()
                    track.id.startsWith("yt_") -> "ytid://${track.id.removePrefix("yt_")}"
                    else -> track.id
                }
            }

            val mediaItem = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(Uri.parse(uriStr))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setArtworkUri(Uri.parse(track.thumbnailUrl))
                        .build()
                ).build()

            if (!PlaybackService.requestTrackPlayback(track, mediaItem)) {
                controller.setMediaItem(mediaItem)
                controller.prepare()
                controller.play()
            }
        }
    }

// ...existing code...

    LaunchedEffect(Unit) {
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val updateInfo = AppUpdateManager.checkForUpdates(450)
                if (updateInfo.isUpdateAvailable) {
                    withContext(Dispatchers.Main) {
                        availableUpdateInfo = updateInfo
                        showUpdateDialog = true
                        AppUpdateManager.showUpdateNotification(context, updateInfo)
                    }
                }
            } catch (e: Exception) {
                Log.w("MainActivity", "Background update check error: ${e.message}")
            }
        }

        SleepTimerManager.onTimerFinished = {
            controller.pause()
        }
        QueueManager.onRepeatModeChanged = { mode ->
            controller.repeatMode = when (mode) {
                1 -> Player.REPEAT_MODE_ALL
                2 -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
        TogetherSessionManager.onRemotePlaybackEvent = { remoteTrack, remoteIsPlaying, remoteSeekMs ->
            val currentTrack = QueueManager.currentTrack
            if (currentTrack?.id != remoteTrack.id) {
                QueueManager.setQueue(listOf(remoteTrack), 0)
                playTrack(remoteTrack, broadcast = false)
            }
            if (remoteIsPlaying && !controller.isPlaying) {
                controller.play()
            } else if (!remoteIsPlaying && controller.isPlaying) {
                controller.pause()
            }
            if (abs(controller.currentPosition - remoteSeekMs) > 800) {
                controller.seekTo(remoteSeekMs)
            }
        }
    }

    LaunchedEffect(QueueManager.currentIndex, QueueManager.currentTrack) {
        QueueManager.currentTrack?.let { trk ->
            currentTrackTitle = trk.title
            currentTrackArtist = trk.artist
            currentArtworkUri = trk.thumbnailUrl
        }
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (TogetherSessionManager.activeSession.value?.isHost == true) {
                    QueueManager.currentTrack?.let { trk ->
                        TogetherSessionManager.broadcastPlaybackState(trk, playing, controller.currentPosition)
                    }
                }
            }
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                positionState.longValue = newPosition.positionMs.coerceAtLeast(0L)
                totalDuration = controller.duration.coerceAtLeast(0L)
                if (TogetherSessionManager.activeSession.value?.isHost == true) {
                    QueueManager.currentTrack?.let { trk ->
                        TogetherSessionManager.broadcastPlaybackState(trk, controller.isPlaying, newPosition.positionMs)
                    }
                }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val metadata = mediaItem?.mediaMetadata
                val qTrack = QueueManager.currentTrack
                val metaTitle = metadata?.title?.toString()?.takeIf { it.isNotBlank() }
                val metaArtist = metadata?.artist?.toString()?.takeIf { it.isNotBlank() }
                val metaArtwork = metadata?.artworkUri?.toString()?.takeIf { it.isNotBlank() }

                if (metaTitle != null) currentTrackTitle = metaTitle else if (qTrack != null && qTrack.title.isNotBlank()) currentTrackTitle = qTrack.title
                if (metaArtist != null) currentTrackArtist = metaArtist else if (qTrack != null && qTrack.artist.isNotBlank()) currentTrackArtist = qTrack.artist
                if (metaArtwork != null) currentArtworkUri = metaArtwork else if (qTrack != null && qTrack.thumbnailUrl.isNotBlank()) currentArtworkUri = qTrack.thumbnailUrl

                    qTrack?.let(TasteProfileManager::recordTrackStarted)
                    totalDuration = controller.duration.coerceAtLeast(0L)
                    positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    totalDuration = controller.duration.coerceAtLeast(0L)
                }
            }
            override fun onMediaMetadataChanged(metadata: MediaMetadata) {
                metadata.title?.toString()?.takeIf { it.isNotBlank() }?.let { currentTrackTitle = it }
                metadata.artist?.toString()?.takeIf { it.isNotBlank() }?.let { currentTrackArtist = it }
                metadata.artworkUri?.toString()?.takeIf { it.isNotBlank() }?.let { currentArtworkUri = it }
                totalDuration = controller.duration.coerceAtLeast(0L)
            }
        }
        controller.addListener(listener)
        onDispose { controller.removeListener(listener) }
    }

    LaunchedEffect(controller, isPlaying, isPlayerExpanded) {
        if (isPlaying) {
            if (isPlayerExpanded) {
                while (isPlaying && isPlayerExpanded) {
                    withFrameMillis {
                        positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
                        val latestDur = controller.duration.coerceAtLeast(0L)
                        if (latestDur != totalDuration) totalDuration = latestDur
                    }
                }
            } else {
                while (isPlaying && !isPlayerExpanded) {
                    positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
                    val latestDur = controller.duration.coerceAtLeast(0L)
                    if (latestDur != totalDuration) totalDuration = latestDur
                    delay(500L)
                }
            }
        } else {
            positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
            val latestDur = controller.duration.coerceAtLeast(0L)
            if (latestDur != totalDuration) totalDuration = latestDur
        }
    }

    val activeMediaItemId = controller.currentMediaItem?.mediaId
    val activePlayingTrack = remember(activeMediaItemId, QueueManager.currentIndex, QueueManager.currentTrack, currentTrackTitle, currentTrackArtist, currentArtworkUri) {
        val qTrack = QueueManager.currentTrack
        val baseTrack = qTrack
            ?: QueueManager.currentQueue.firstOrNull { it.id == activeMediaItemId }
            ?: QueueManager.currentQueue.getOrNull(QueueManager.currentIndex.coerceAtLeast(0))
            ?: QueueManager.currentQueue.firstOrNull()

        if (baseTrack != null) {
            val titleStr = baseTrack.title.ifBlank { currentTrackTitle }.ifBlank { "Now Playing" }
            val artistStr = baseTrack.artist.ifBlank { currentTrackArtist }.ifBlank { "Unknown Artist" }
            val artStr = baseTrack.thumbnailUrl.ifBlank { currentArtworkUri }
            baseTrack.copy(
                id = baseTrack.id,
                title = titleStr,
                artist = artistStr,
                thumbnailUrl = artStr,
                audioUri = baseTrack.audioUri
            )
        } else if (currentTrackTitle.isNotBlank()) {
            Track(
                id = controller.currentMediaItem?.mediaId ?: "active",
                title = currentTrackTitle,
                artist = currentTrackArtist.ifBlank { "Unknown Artist" },
                thumbnailUrl = currentArtworkUri,
                durationMs = totalDuration
            )
        } else {
            null
        }
    }

    LaunchedEffect(controller, activePlayingTrack?.id) {
        val track = activePlayingTrack
        if (track == null) {
            TasteProfileManager.flush()
            return@LaunchedEffect
        }

        var previousPosition = controller.currentPosition.coerceAtLeast(0L)
        var listenedThisSession = 0L
        var furthestPosition = previousPosition
        var sessionDuration = track.durationMs
        try {
            while (true) {
                delay(1_000)
                if (controller.isPlaying && controller.currentMediaItem?.mediaId == track.id) {
                    controller.duration.takeIf { it > 0L }?.let { sessionDuration = it }
                    val current = controller.currentPosition.coerceAtLeast(0L)
                    val elapsed = current - previousPosition
                    if (elapsed in 500L..3_000L) {
                        listenedThisSession += elapsed
                        TasteProfileManager.recordListeningTime(track, elapsed)
                    }
                    furthestPosition = maxOf(furthestPosition, current)
                    previousPosition = current
                } else {
                    previousPosition = controller.currentPosition.coerceAtLeast(0L)
                }
            }
        } finally {
            TasteProfileManager.recordTrackOutcome(track, listenedThisSession, furthestPosition, sessionDuration)
            TasteProfileManager.flush()
        }
    }

    val mainHazeState = remember { HazeState() }
    val navTabs = remember {
        listOf(
            NavTab(id = "ListenNow", label = "Home", icon = Screen.ListenNow.icon),
            NavTab(id = "Explore", label = "Explore", icon = Screen.Explore.icon),
            NavTab(id = "Search", label = "Search", icon = Screen.Search.icon),
            NavTab(id = "Library", label = "Library", icon = Screen.Library.icon)
        )
    }

    val hasActiveTrack = activePlayingTrack != null || QueueManager.currentTrack != null || currentTrackTitle.isNotBlank() || isResolvingStream
    val fold = remember { FoldState() }
    val foldConnection = rememberFoldConnection(fold, hasActiveTrack && SettingsManager.isLiquidGlassPlayer)

    val activeDominantColors = rememberDominantColors(
        context = LocalContext.current,
        artworkUri = activePlayingTrack?.thumbnailUrl.orEmpty()
    )

    CompositionLocalProvider(
        LocalAppHazeState provides mainHazeState,
        LocalAppGlassAccent provides activeDominantColors.accent
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .haze(mainHazeState)
                    .nestedScroll(foldConnection)
            ) {
                AmbientGlassCanvas(
                    primaryColor = activeDominantColors.primary,
                    secondaryColor = activeDominantColors.secondary
                )
            // Tab Content Area with Smooth Physics-Based Crossfade + Subtle Slide Transitions
            val tabList = remember { listOf(Screen.ListenNow, Screen.Explore, Screen.Search, Screen.Library) }
            val springSpec = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
            val intOffsetSpringSpec = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)

            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    val isForward = tabList.indexOf(targetState) > tabList.indexOf(initialState)
                    val slideDistance = 140
                    (fadeIn(animationSpec = springSpec) +
                            slideInHorizontally(animationSpec = intOffsetSpringSpec) { if (isForward) slideDistance else -slideDistance }) togetherWith
                            (fadeOut(animationSpec = springSpec) +
                                    slideOutHorizontally(animationSpec = intOffsetSpringSpec) { if (isForward) -slideDistance else slideDistance })
                },
                label = "tab_transition"
            ) { tab ->
                when (tab) {
                    Screen.ListenNow -> {
                        AppleMusicHomeScreenWrapper(
                            onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                QueueManager.setQueue(tracks, selectedIndex)
                                playTrack(tracks[selectedIndex])
                            },
                            onAlbumSelected = { album: Album -> selectedAlbum = album },
                            onArtistSelected = { artist: Artist -> selectedArtist = artist },
                            onOpenSettings = { showSettingsScreen = true },
                            hasUpdateAvailable = (availableUpdateInfo != null),
                            onOpenUpdate = {
                                if (availableUpdateInfo != null) {
                                    showUpdateDialog = true
                                }
                            }
                        )
                    }
                    Screen.Explore -> {
                        ExploreTabScreen(
                            onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                QueueManager.setQueue(tracks, selectedIndex)
                                playTrack(tracks[selectedIndex])
                            },
                            onAlbumSelected = { album: Album -> selectedAlbum = album },
                            foldState = fold,
                            hasActiveTrack = hasActiveTrack
                        )
                    }
                    Screen.Search -> {
                        SearchTabScreen(
                            onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                QueueManager.setQueue(tracks, selectedIndex)
                                playTrack(tracks[selectedIndex])
                            },
                            onAlbumSelected = { album: Album -> selectedAlbum = album },
                            onArtistSelected = { artist: Artist -> selectedArtist = artist },
                            foldState = fold,
                            hasActiveTrack = hasActiveTrack
                        )
                    }
                    Screen.Recap -> {
                        RecapScreen(
                            onDismiss = { currentTab = Screen.ListenNow },
                            onTrackSelected = { tracks, selectedIndex ->
                                QueueManager.setQueue(tracks, selectedIndex)
                                playTrack(tracks[selectedIndex])
                            }
                        )
                    }
                    Screen.Together -> {
                        TogetherTabScreen()
                    }
                    Screen.Library -> {
                        LibraryTabScreen(
                            onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                QueueManager.setQueue(tracks, selectedIndex)
                                playTrack(tracks[selectedIndex])
                            },
                            onAlbumSelected = { album: Album ->
                                selectedAlbum = album
                            },
                            onArtistSelected = { artist: Artist ->
                                selectedArtist = artist
                            }
                        )
                    }
                }
            }

            // SpatialFlow Fragment Zoom-In Depth Transitions (fragment_zoom_in.xml)
            // Artist Detail Screen Overlay
            AnimatedContent(
                targetState = selectedArtist,
                transitionSpec = {
                    (scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeIn(animationSpec = tween(280))) togetherWith
                            (scaleOut(targetScale = 0.95f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeOut(animationSpec = tween(220)))
                },
                label = "artist_transition"
            ) { artistObj ->
                if (artistObj != null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        ArtistDetailScreen(
                            artist = artistObj,
                            onBack = { selectedArtist = null },
                            onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                QueueManager.setQueue(tracks, selectedIndex)
                                playTrack(tracks[selectedIndex])
                            },
                            onAlbumSelected = { album: Album ->
                                albumParentArtist = artistObj
                                selectedAlbum = album
                                selectedArtist = null
                            },
                            onArtistSelected = { newArtist: Artist ->
                                selectedArtist = newArtist
                            }
                        )
                    }
                }
            }

            // Album Detail Screen Overlay
            AnimatedContent(
                targetState = selectedAlbum,
                transitionSpec = {
                    (scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeIn(animationSpec = tween(280))) togetherWith
                            (scaleOut(targetScale = 0.95f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeOut(animationSpec = tween(220)))
                },
                label = "album_transition"
            ) { albumObj ->
                if (albumObj != null) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AlbumDetailScreen(
                            album = albumObj,
                            onBack = {
                                selectedAlbum = null
                                if (albumParentArtist != null) {
                                    selectedArtist = albumParentArtist
                                    albumParentArtist = null
                                }
                            },
                            onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                QueueManager.setQueue(tracks, selectedIndex)
                                playTrack(tracks[selectedIndex])
                            }
                        )
                    }
                }
            }

            // Settings Screen Overlay
            AnimatedContent(
                targetState = showSettingsScreen,
                transitionSpec = {
                    (scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeIn(animationSpec = tween(280))) togetherWith
                            (scaleOut(targetScale = 0.95f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeOut(animationSpec = tween(220)))
                },
                label = "settings_transition"
            ) { isVisible ->
                if (isVisible) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        SettingsScreen(
                            onBack = { showSettingsScreen = false }
                        )
                    }
                }
            }
        }

        // Floating Glass Tab Bar: folds into a compact Home/Search capsule on scroll,
        // and follows the player sheet drag (slides down + fades) instead of running on a timer.
        val barHidePx = with(LocalDensity.current) { 120.dp.toPx() }

        AnimatedVisibility(
            visible = !showSettingsScreen,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = TabBarHorizontalInset, vertical = TabBarVerticalInset)
                .graphicsLayer {
                    val p = playerSheetState.progress.value
                    translationY = p * barHidePx
                    alpha = 1f - p
                }
        ) {
            FoldingTabBar(
                tabs = navTabs,
                selectedId = when (currentTab) {
                    Screen.ListenNow -> "ListenNow"
                    Screen.Explore -> "Explore"
                    Screen.Search -> "Search"
                    Screen.Library -> "Library"
                    else -> "ListenNow"
                },
                haze = mainHazeState,
                accent = Color(0xFFFA233B),
                fold = { fold.fraction },
                onUnfold = { fold.animateTo(coroutineScope, 0f) },
                glassEnabled = SettingsManager.isLiquidGlassPlayer,
                onSelect = { navTab ->
                    val screen = when (navTab.id) {
                        "ListenNow" -> Screen.ListenNow
                        "Explore" -> Screen.Explore
                        "Search" -> Screen.Search
                        "Library" -> Screen.Library
                        else -> Screen.ListenNow
                    }
                    currentTab = screen
                    selectedAlbum = null
                    selectedArtist = null
                }
            )
        }

        // Single-Progress GPU Shared Artwork Expandable Player Sheet
        val hasActiveTrack = activePlayingTrack != null || QueueManager.currentTrack != null || currentTrackTitle.isNotBlank() || isResolvingStream
        if (hasActiveTrack) {
            ExpandablePlayer(
                state = playerSheetState,
                track = activePlayingTrack,
                isPlaying = isPlaying,
                isBuffering = isResolvingStream,
                currentPositionMs = 0L,
                positionProvider = positionProvider,
                durationMs = totalDuration,
                onPlayPause = { if (isPlaying) controller.pause() else controller.play() },
                onNext = { val next = QueueManager.moveToNext(); if (next != null) playTrack(next) },
                onPrevious = { val prev = QueueManager.moveToPrevious(); if (prev != null) playTrack(prev) },
                onSeekTo = { pos -> controller.seekTo(pos); positionState.longValue = pos },
                onTrackSelected = { track -> playTrack(track) },
                onArtistSelected = { artist -> selectedArtist = artist },
                onHomeClick = {
                    coroutineScope.launch { playerSheetState.collapse() }
                    currentTab = Screen.ListenNow
                    selectedAlbum = null
                    selectedArtist = null
                },
                onSearchClick = {
                    coroutineScope.launch { playerSheetState.collapse() }
                    currentTab = Screen.Search
                    selectedAlbum = null
                    selectedArtist = null
                },
                onOpenEqualizer = { showEqualizerSheet = true },
                bottomBarHeight = TabBarContainerHeight,
                haze = mainHazeState,
                foldState = fold
            )
        }

        if (showEqualizerSheet) {
            EqBottomSheet(
                onDismiss = { showEqualizerSheet = false },
                recentTracks = RecentlyPlayedManager.recentlyPlayedTracks
            )
        }

        if (showUpdateDialog && availableUpdateInfo != null) {
            AppUpdateDialog(
                updateInfo = availableUpdateInfo!!,
                onDismiss = { showUpdateDialog = false }
            )
        }
    }
}
}

private fun getLocalTrackFile(context: Context, track: Track): File? {
    val sanitizedTitle = track.title.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
    val sanitizedArtist = track.artist.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
    val possibleNames = listOf(
        "$sanitizedTitle - $sanitizedArtist.mp3",
        "$sanitizedTitle.mp3",
        "${track.title} - ${track.artist}.mp3".replace(Regex("[\\\\/:*?\"<>|]"), "")
    )

    val appLyraDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Lyra")
    for (name in possibleNames) {
        val f = File(appLyraDir, name)
        if (f.exists() && f.length() > 0) return f
    }

    val publicLyraDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Lyra")
    for (name in possibleNames) {
        val f = File(publicLyraDir, name)
        if (f.exists() && f.length() > 0) return f
    }

    val internalDir = File(context.filesDir, "downloads")
    for (name in possibleNames) {
        val f = File(internalDir, name)
        if (f.exists() && f.length() > 0) return f
    }

    return null
}

===== END FILE: app\src\main\java\com\deep\musicplayer\MainActivity.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\Models.kt =====
package com.deep.musicplayer

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.google.gson.annotations.SerializedName

@Keep
@Immutable
data class Track(
    @SerializedName("id") val id: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("artist") val artist: String = "",
    @SerializedName("thumbnailUrl") val thumbnailUrl: String = "",
    @SerializedName("durationMs") val durationMs: Long = 0L,
    @SerializedName("viewCount") val viewCount: Long = 0L,
    @SerializedName("audioUri") val audioUri: String? = null
)

@Keep
@Immutable
data class Album(
    @SerializedName("id") val id: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("artist") val artist: String = "",
    @SerializedName("coverUrl") val coverUrl: String = "",
    @SerializedName("year") val year: String = "",
    @SerializedName("tracks") val tracks: List<Track> = emptyList()
)

@Keep
@Immutable
data class Artist(
    @SerializedName("id") val id: String = "",
    @SerializedName("name") val name: String = "",
    @SerializedName("imageUrl") val imageUrl: String = ""
)

@Keep
@Immutable
data class ArtistCatalog(
    @SerializedName("topSongs") val topSongs: List<Track> = emptyList(),
    @SerializedName("albums") val albums: List<Album> = emptyList(),
    @SerializedName("singles") val singles: List<Album> = emptyList(),
    @SerializedName("featuredOn") val featuredOn: List<Album> = emptyList(),
    @SerializedName("artistPlaylists") val artistPlaylists: List<Album> = emptyList(),
    @SerializedName("similarArtists") val similarArtists: List<Artist> = emptyList(),
    @SerializedName("bio") val bio: String = "",
    @SerializedName("recentRelease") val recentRelease: Album? = null
)

@Keep
@Immutable
data class RichSearchResult(
    @SerializedName("tracks") val tracks: List<Track> = emptyList(),
    @SerializedName("albums") val albums: List<Album> = emptyList(),
    @SerializedName("playlists") val playlists: List<Album> = emptyList(),
    @SerializedName("artists") val artists: List<Artist> = emptyList()
)

enum class MusicSource(val displayName: String) {
    YOUTUBE("YouTube Music"),
    JAMENDO("Jamendo")
}

@Keep
@Immutable
data class HomeItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val art: Any?,
    val seed: Color = Color(0xFF1E293B),
    val circle: Boolean = false,
)

enum class ShelfStyle {
    Cards, Songs, Artists, Videos
}

@Keep
@Immutable
data class HomeShelf(
    val id: String,
    val title: String,
    val style: ShelfStyle = ShelfStyle.Cards,
    val items: List<HomeItem>,
)

===== END FILE: app\src\main\java\com\deep\musicplayer\Models.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\MusicApp.kt =====
package com.deep.musicplayer

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.deep.musicplayer.data.innertube.HomeCache
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.deep.musicplayer.data.innertube.YouTubeAccountSync
import com.deep.musicplayer.data.recap.RecapRepository
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Locale
import java.util.concurrent.TimeUnit

class MusicApp : Application(), ImageLoaderFactory {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        instance = this
        TasteProfileManager.init(this)
        GeminiLLMManager.init(this)

        // Configure Global Exception Handler with StringWriter stack trace capture & DebugActivity launcher
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            throwable.printStackTrace(pw)
            val stackTraceString = sw.toString()

            Log.e("MusicApp", "Uncaught exception on thread ${thread.name}:\n$stackTraceString")

            try {
                val intent = Intent(this@MusicApp, DebugActivity::class.java).apply {
                    putExtra(DebugActivity.EXTRA_STACK_TRACE, stackTraceString)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(intent)
                Thread.sleep(150)
            } catch (e: Exception) {
                Log.e("MusicApp", "Failed to launch DebugActivity on crash: ${e.message}")
            }

            defaultHandler?.uncaughtException(thread, throwable)
        }

        // Essential Manager Initializations on IO thread.
        // SettingsManager, InnerTubeCookieManager & HomeCache needed for initial frame.
        applicationScope.launch(Dispatchers.IO) {
            SettingsManager.init(this@MusicApp)
            InnerTubeCookieManager.init(this@MusicApp)
            HomeCache.init(this@MusicApp)
            if (InnerTubeCookieManager.isLoggedIn) {
                YouTubeAccountSync.syncAccountData(this@MusicApp)
            }
        }

        // Defer everything else — JSON parsing, security checks, NewPipe.
        // Launched immediately (no artificial delay) so it starts in parallel with the UI.
        applicationScope.launch(Dispatchers.IO) {
            LikedSongsManager.init(this@MusicApp)
            LikedAlbumsManager.init(this@MusicApp)
            FollowedArtistsManager.init(this@MusicApp)
            DownloadedSongsManager.init(this@MusicApp)
            PlaylistManager.init(this@MusicApp)
            RecentlyPlayedManager.init(this@MusicApp)
            RecapRepository.init(this@MusicApp)
            SpotifyAuthManager.init(this@MusicApp)
            SpotifyCanvasVault.init(this@MusicApp)
            SecurityManager.runSecurityCheck(this@MusicApp)
            initNewPipeSafely()
        }
    }

    private fun initNewPipeSafely() {
        try {
            val safeLocalization = try {
                val defaultLoc = Locale.getDefault()
                val lang = defaultLoc.language.ifBlank { "en" }
                val country = defaultLoc.country.ifBlank { "US" }
                Localization(lang, country)
            } catch (e: Exception) {
                Localization("en", "US")
            }

            val safeContentCountry = ContentCountry("US")

            NewPipe.init(NewPipeDownloaderImpl.getInstance(), safeLocalization, safeContentCountry)
            Log.d("MusicApp", "NewPipe Extractor initialized globally with safe Localization & ContentCountry")
        } catch (e: Exception) {
            Log.e("MusicApp", "Failed to initialize NewPipe Extractor", e)
        }
    }

    override fun newImageLoader(): ImageLoader {
        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val request = original.newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
                    .header("Cookie", "SOCS=CAESEwgDEgk2ODEwNTU1NDUaAmVuIAEaBgiA_L20Bg; CONSENT=PENDING+999; PREF=hl=en&gl=US")
                    .build()
                chain.proceed(request)
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .crossfade(true)
            .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("img"))
                    .maxSizeBytes(250L shl 20)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }

    companion object {
        lateinit var instance: MusicApp
            private set

        fun forgetAccount(context: Context) {
            try {
                val prefs = context.getSharedPreferences("lyra_settings_prefs", MODE_PRIVATE)
                prefs.edit().clear().apply()
                Log.d("MusicApp", "Account and settings session reset successfully.")
            } catch (e: Exception) {
                Log.e("MusicApp", "Failed to clear account session: ${e.message}")
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\MusicApp.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\MusicRepository.kt =====
package com.deep.musicplayer

import android.util.Base64
import android.util.Log
import com.deep.musicplayer.data.innertube.HomeCache
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.InnerTubeShelf
import com.deep.musicplayer.data.innertube.ParsedArtistPage
import com.deep.musicplayer.data.spotify.SpotifyTrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object MusicRepository {
    private const val TAG = "MusicRepository"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private fun getStreamKey(): ByteArray = byteArrayOf(0x33, 0x38, 0x33, 0x34, 0x36, 0x35, 0x39, 0x31)

    // Desktop/Browser User-Agent to bypass Akamai/Cloudflare 403 blocking
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    // 1. Dynamic Trending & Recommended Songs for Home Screen
    suspend fun getTrendingTracks(): List<Track> = withContext(Dispatchers.IO) {
        val rotatingQueries = listOf(
            "Latest Hits 2026",
            "Top Hindi Songs 2026",
            "Global Pop Hits",
            "Punjabi Top 20",
            "Romantic Songs 2026",
            "LoFi Chill Beats",
            "Party Dance Hits",
            "Arijit Singh Hits",
            "Trending English 2026",
            "Bollywood Romance"
        )
        val selectedQuery = rotatingQueries.random()
        val freshResults = search(selectedQuery)
        if (freshResults.isNotEmpty()) return@withContext freshResults.distinctBy { it.id }.take(25)

        search("Top Hits 2026")
    }

    // 2. Featured Albums & Top Playlists for Home Carousel
    suspend fun getFeaturedAlbums(): List<Album> = withContext(Dispatchers.IO) {
        val ytAlbums = YouTubeRepository.fetchInnerTubePlaylists("Charts")
        val chartAlbums = getRealtimeYouTubeCharts()
        val combined = (ytAlbums + chartAlbums).distinctBy { it.id }
        if (combined.isNotEmpty()) return@withContext combined.take(20)

        getRealtimeYouTubeCharts()
    }

    // Official Real-Time YouTube Music Top Charts
    // Fetches live data to completely replace the Unsplash stock images
    // Now rotates through multiple dynamic chart browse IDs to always pick up new playlists
    suspend fun getRealtimeYouTubeCharts(): List<Album> = withContext(Dispatchers.IO) {
        val chartIds = listOf(
            "PL4fGSI1pDJn3-u4DAxMCEb3Rfc9vI549S", // Global Top 100
            "PL4fGSI1pDJn6O1LS0XSdF3RyO0T_L8371", // Top 100 Global Music Videos
            "PL4fGSI1pDJn5kI81J1FZ195F088365431", // US Top 100 Hits
            "RDCLAK5uy_kmPRB2xB29x96a0D_j80_Z61Y2G" // Today's Biggest Hits
        ) + HomeCache.DYNAMIC_CHART_BROWSE_IDS

        val deferredAlbums = chartIds.map { id ->
            async { YouTubeRepository.getPlaylistDetails("yt_pl_$id") }
        }

        deferredAlbums.mapNotNull { it.await() }
    }

    // Fresh chart playlists (new releases + trending) - always fetch latest from YouTube
    suspend fun getTrendingYouTubePlaylists(category: String? = null): List<Album> = withContext(Dispatchers.IO) {
        val freshCharts = try { getRealtimeYouTubeCharts() } catch (_: Exception) { emptyList() }

        val trendingPlaylists = when (category?.lowercase()) {
            "new releases", "newreleases" -> listOf(
                InnerTubeShelf(
                    title = "New Releases",
                    tracks = emptyList(),
                    playlists = HomeCache.fetchTrendingPlaylistsForCategory("New Releases", "Today's Global Hits 2025 YouTube Music")
                )
            )
            null -> listOf(
                InnerTubeShelf(
                    title = "Trending Now",
                    tracks = emptyList(),
                    playlists = HomeCache.fetchTrendingPlaylistsForCategory("Trending", "Today's Global Hits 2025 YouTube Music")
                )
            )
            else -> emptyList()
        }

        val trendingAlbums = trendingPlaylists.flatMap { shelf ->
            shelf.playlists.map { tile ->
                Album(
                    id = tile.browseId,
                    title = tile.title,
                    artist = tile.subtitle,
                    coverUrl = tile.thumbnailUrl
                )
            }
        }

        (freshCharts + trendingAlbums).distinctBy { it.id }.take(20)
    }

    // 3. Search Tracks (100% Pure YouTube Music InnerTube Search)
    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val qTrim = query.trim()
        try {
            val tracks = InnerTubeEngine.searchArtistOfficialTracks(qTrim)
            if (tracks.isNotEmpty()) return@withContext tracks
        } catch (e: Exception) {
            Log.w(TAG, "YouTube primary search error: ${e.message}")
        }
        emptyList()
    }

    // 3b. Ultra-Fast Parallel Multi-Category Search (Tracks + Playlists + Artists)
    suspend fun searchRich(query: String): RichSearchResult = coroutineScope {
        if (query.isBlank()) return@coroutineScope RichSearchResult()

        val tracksDeferred = async(Dispatchers.IO) { search(query) }
        val playlistsDeferred = async(Dispatchers.IO) { YouTubeRepository.searchPlaylists(query) }

        val tracks = tracksDeferred.await()
        val playlists = playlistsDeferred.await()

        val derivedArtists = tracks
            .map { trk -> trk.artist.split(",", "&", "feat.", "ft.", "With").firstOrNull()?.trim().orEmpty() }
            .filter { it.isNotBlank() && it != "Unknown Artist" && it != "Various Artists" }
            .distinct()
            .take(8)
            .map { name ->
                val matchedTrack = tracks.firstOrNull { trk -> trk.artist.contains(name, ignoreCase = true) }
                Artist(
                    id = "artist_${name.hashCode()}",
                    name = name,
                    imageUrl = matchedTrack?.thumbnailUrl.orEmpty()
                )
            }

        RichSearchResult(tracks, emptyList(), playlists, derivedArtists)
    }

    suspend fun getArtistPageByNameOrId(artistName: String, artistId: String = ""): ParsedArtistPage? = coroutineScope {
        var channelId = artistId.removePrefix("yt_artist_").removePrefix("yt_").removePrefix("artist_")
        if (channelId.isBlank() || (!channelId.startsWith("UC") && !channelId.startsWith("FE"))) {
            val found = InnerTubeEngine.searchArtists(artistName).firstOrNull()
            if (found != null) {
                channelId = found.browseId
            }
        }
        if (channelId.isNotBlank()) {
            val page = InnerTubeEngine.getArtistPage(channelId)
            if (page != null && (page.topSongs.isNotEmpty() || page.albums.isNotEmpty())) {
                return@coroutineScope page
            }
        }
        null
    }

    // 3c. Get Full Artist Catalog via YouTube Music
    suspend fun getArtistCatalog(artistName: String): ArtistCatalog = coroutineScope {
        if (artistName.isBlank()) return@coroutineScope ArtistCatalog()

        val qClean = artistName.trim()
        val songsDeferred = async(Dispatchers.IO) { search(qClean) }
        val albumsDeferred = async(Dispatchers.IO) { InnerTubeEngine.searchExactAlbum(qClean) }
        val singlesDeferred = async(Dispatchers.IO) { InnerTubeEngine.searchExactAlbum("$qClean Single") }
        val featuredDeferred = async(Dispatchers.IO) { YouTubeRepository.searchPlaylists("Presenting $qClean") + YouTubeRepository.searchPlaylists("$qClean Hits") }
        val playlistsDeferred = async(Dispatchers.IO) { YouTubeRepository.searchPlaylists("Playlist $qClean") }
        val similarArtistsDeferred = async(Dispatchers.IO) { InnerTubeEngine.searchArtists(qClean) }

        val songs = songsDeferred.await()
            .distinctBy { trk -> trk.title.lowercase().replace(Regex("[^a-z0-9]"), "") }

        val rawAlbums = albumsDeferred.await()

        val yearRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b")
        val sortedAlbums = rawAlbums
            .distinctBy { album -> album.title.lowercase().replace(Regex("[^a-z0-9]"), "") }
            .sortedByDescending { album ->
                yearRegex.find(album.year.ifBlank { album.title })?.value?.toIntOrNull() ?: 0
            }

        val rawSingles = singlesDeferred.await()
        val singles = rawSingles
            .filter { s ->
                val sTitleNorm = s.title.lowercase().replace(Regex("[^a-z0-9]"), "")
                sortedAlbums.none { a -> a.title.lowercase().replace(Regex("[^a-z0-9]"), "") == sTitleNorm }
            }
            .distinctBy { it.title.lowercase().replace(Regex("[^a-z0-9]"), "") }

        val featuredOn = featuredDeferred.await()
            .distinctBy { it.title.lowercase().replace(Regex("[^a-z0-9]"), "") }

        val artistPlaylists = playlistsDeferred.await()
            .distinctBy { it.title.lowercase().replace(Regex("[^a-z0-9]"), "") }

        val similarRaw = similarArtistsDeferred.await().distinctBy { it.browseId }

        val similarArtists = similarRaw
            .filter { !it.name.equals(qClean, ignoreCase = true) }
            .map { Artist(id = it.browseId, name = it.name, imageUrl = it.thumbnailUrl.orEmpty()) }

        val recentRelease = sortedAlbums.firstOrNull() ?: singles.firstOrNull()

        ArtistCatalog(
            topSongs = songs,
            albums = sortedAlbums,
            singles = singles,
            featuredOn = featuredOn,
            artistPlaylists = artistPlaylists,
            similarArtists = similarArtists,
            bio = "$artistName on YouTube Music.",
            recentRelease = recentRelease
        )
    }

    private fun fetchArtistsFromApi(url: String): List<Artist> {
        val artists = mutableListOf<Artist>()
        try {
            val req = Request.Builder().url(url).addHeader("User-Agent", USER_AGENT).build()
            val resp = client.newCall(req).execute()
            val raw = resp.body?.string().orEmpty()
            val clean = cleanApiResponse(raw)
            if (clean.isNotBlank()) {
                val json = JSONObject(clean)
                val results = json.optJSONArray("results")
                if (results != null) {
                    for (i in 0 until results.length()) {
                        val item = results.getJSONObject(i)
                        val id = item.optString("id").ifBlank { item.optString("artistid") }
                        val name = cleanText(item.optString("name").ifBlank { item.optString("title") })
                        val image = item.optString("image")
                            .replace("150x150", "500x500")
                            .replace("50x50", "500x500")
                            .replace("http://", "https://")
                        if (id.isNotBlank() && name.isNotBlank()) {
                            artists.add(Artist(id, name, image))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchArtistsFromApi error: ${e.message}")
        }
        return artists
    }

    private fun fetchArtistInfo(url: String): Pair<String, String> {
        var artistId = ""
        var bioText = ""
        try {
            val req = Request.Builder().url(url).addHeader("User-Agent", USER_AGENT).build()
            val resp = client.newCall(req).execute()
            val raw = resp.body?.string().orEmpty()
            val clean = cleanApiResponse(raw)
            if (clean.isNotBlank()) {
                val json = JSONObject(clean)
                val results = json.optJSONArray("results")
                if (results != null && results.length() > 0) {
                    val item = results.getJSONObject(0)
                    artistId = item.optString("id").ifBlank { item.optString("artistid") }
                    val rawBio = item.optString("bio").ifBlank { item.optString("description") }
                    if (rawBio.isNotBlank()) bioText = cleanText(rawBio)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchArtistInfo error: ${e.message}")
        }
        return Pair(artistId, bioText)
    }

    private fun fetchArtistPageDetails(url: String, artistName: String): Quadruple<List<Track>, List<Album>, List<Artist>, String> {
        val topSongs = mutableListOf<Track>()
        val albums = mutableListOf<Album>()
        val similarArtists = mutableListOf<Artist>()
        var bioText = ""
        try {
            val req = Request.Builder().url(url).addHeader("User-Agent", USER_AGENT).build()
            val resp = client.newCall(req).execute()
            val raw = resp.body?.string().orEmpty()
            val clean = cleanApiResponse(raw)
            if (clean.isNotBlank()) {
                val json = JSONObject(clean)
                val b = json.optString("bio").ifBlank { json.optString("description") }
                if (b.isNotBlank()) bioText = cleanText(b)

                val songList = json.optJSONArray("top_songs") ?: json.optJSONArray("songs")
                if (songList != null) {
                    for (i in 0 until songList.length()) {
                        val item = songList.getJSONObject(i)
                        val id = item.optString("id").ifBlank { item.optString("song_id") }
                        val title = cleanText(item.optString("title").ifBlank { item.optString("song") })
                        val artist = extractArtistName(item).ifBlank { artistName }
                        val image = cleanImageUrl(item.optString("image"))
                        if (id.isNotBlank() && title.isNotBlank()) {
                            topSongs.add(Track(id, title, artist, image))
                        }
                    }
                }

                val albumList = json.optJSONArray("top_albums") ?: json.optJSONArray("albums") ?: json.optJSONArray("singles")
                if (albumList != null) {
                    for (i in 0 until albumList.length()) {
                        val item = albumList.getJSONObject(i)
                        val id = item.optString("id").ifBlank { item.optString("albumid") }
                        val title = cleanText(item.optString("title").ifBlank { item.optString("name") })
                        val year = item.optString("year")
                        val image = cleanImageUrl(item.optString("image"))
                        if (id.isNotBlank() && title.isNotBlank()) {
                            albums.add(Album(id, title, artistName, image, year))
                        }
                    }
                }

                val simList = json.optJSONArray("similar_artists") ?: json.optJSONArray("similarArtists")
                if (simList != null) {
                    for (i in 0 until simList.length()) {
                        val item = simList.getJSONObject(i)
                        val id = item.optString("id").ifBlank { item.optString("artistid") }
                        val name = cleanText(item.optString("name").ifBlank { item.optString("title") })
                        var image = cleanImageUrl(
                            item.optString("image")
                                .ifBlank { item.optString("photo") }
                                .ifBlank { item.optString("imageUrl") }
                                .ifBlank { item.optString("thumb") }
                        )
                        if (id.isNotBlank() && name.isNotBlank()) {
                            similarArtists.add(Artist(id, name, image))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchArtistPageDetails error: ${e.message}")
        }
        return Quadruple(topSongs, albums, similarArtists, bioText)
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )

    private fun fetchAlbumsFromApi(url: String): List<Album> {
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", USER_AGENT)
            .build()
        val albums = mutableListOf<Album>()
        try {
            val response = client.newCall(request).execute()
            val raw = response.body?.string().orEmpty()
            val cleanJson = cleanApiResponse(raw)
            if (cleanJson.isNotBlank()) {
                val json = JSONObject(cleanJson)
                val results = json.optJSONArray("results")
                    ?: json.optJSONArray("data")
                    ?: json.optJSONArray("albums")
                    ?: json.optJSONArray("list")
                if (results != null) {
                    for (i in 0 until results.length()) {
                        val item = results.getJSONObject(i)
                        val id = item.optString("id").ifBlank { item.optString("albumid") }.ifBlank { item.optString("listid") }
                        val title = cleanText(item.optString("title").ifBlank { item.optString("name") })
                        val subtitle = cleanText(item.optString("subtitle").ifBlank { item.optString("header_desc") }.ifBlank { item.optString("artist") })
                        val image = cleanImageUrl(item.optString("image"))
                        if (id.isNotBlank() && title.isNotBlank()) {
                            albums.add(Album(id, title, subtitle.ifBlank { "Album" }, image, item.optString("year")))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchAlbumsFromApi error: ${e.message}")
        }
        return albums
    }

    // 4. Resolve Playable Audio URL via YouTube Music
    suspend fun resolveStream(songId: String): String? = withContext(Dispatchers.IO) {
        YouTubeRepository.resolveStream(songId) ?: YouTubeRepository.searchAndResolve(songId)
    }

    // Resolve stream with YouTube Music
    suspend fun resolveStreamForTrack(track: Track): String? = withContext(Dispatchers.IO) {
        if (track.id.startsWith("spotify_")) {
            val matchedTrack = SpotifyTrackMatcher.resolvePlayableTrack(track)
            if (matchedTrack != null) {
                val stream = YouTubeRepository.resolveStream(matchedTrack.id)
                if (!stream.isNullOrEmpty()) {
                    Log.d(TAG, "Resolved Spotify track '${track.title}' to playable stream: $stream")
                    return@withContext stream
                }
            }
        }

        val query = "${track.title} ${track.artist}".trim()

        if (track.id.startsWith("yt_")) {
            val ytStream = YouTubeRepository.resolveStream(track.id)
            if (!ytStream.isNullOrEmpty()) {
                Log.d(TAG, "Resolved YouTube stream for track '${track.title}': $ytStream")
                return@withContext ytStream
            }
        }

        Log.d(TAG, "Resolving stream via YouTube Music search for query='$query'")
        val ytFallback = YouTubeRepository.searchAndResolve(query)
        if (!ytFallback.isNullOrEmpty()) return@withContext ytFallback

        null
    }

    // Fetch playlist from custom raw GitHub JSON URL
    suspend fun getGitHubPlaylist(playlistUrl: String): List<Track> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(playlistUrl)
            .addHeader("User-Agent", USER_AGENT)
            .build()
        val tracks = mutableListOf<Track>()
        try {
            val response = client.newCall(request).execute()
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) return@withContext emptyList()

            val jsonArray = JSONArray(raw)
            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.getJSONObject(i)
                val title = item.optString("title").ifBlank { item.optString("name") }
                val artist = item.optString("artist").ifBlank { item.optString("singer") }
                val image = item.optString("thumbnailUrl").ifBlank { item.optString("image") }
                if (title.isNotBlank()) {
                    tracks.add(
                        Track(
                            id = item.optString("id").ifBlank { "github_${title.hashCode()}" },
                            title = cleanText(title),
                            artist = cleanText(artist.ifBlank { "Unknown Artist" }),
                            thumbnailUrl = cleanImageUrl(image)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "getGitHubPlaylist error: ${e.message}")
        }
        tracks
    }

    // 5. Album & Playlist Details for AlbumDetailScreen
    suspend fun getAlbumObjectDetails(albumId: String): Album? = withContext(Dispatchers.IO) {
        if (albumId.startsWith("yt_pl_") || albumId.startsWith("VL") || albumId.startsWith("PL") || albumId.startsWith("MP") || albumId.startsWith("RD")) {
            val ytAlbum = YouTubeRepository.getPlaylistDetails(albumId)
            if (ytAlbum != null && ytAlbum.tracks.isNotEmpty()) return@withContext ytAlbum
        }

        val tracks = getAlbumDetails(albumId)
        if (tracks.isNotEmpty()) {
            return@withContext Album(
                id = albumId,
                title = tracks.first().artist + " Collection",
                artist = tracks.first().artist,
                coverUrl = tracks.first().thumbnailUrl,
                year = "${tracks.size} songs",
                tracks = tracks
            )
        }
        null
    }

    suspend fun getAlbumDetails(albumId: String): List<Track> = withContext(Dispatchers.IO) {
        if (albumId.startsWith("spotify_")) {
            return@withContext SpotifyRepository.getPlaylistTracks(albumId)
        }
        if (albumId == "ankur_featured_playlist") {
            return@withContext getFeaturedAlbums().firstOrNull { it.id == albumId }?.tracks ?: emptyList()
        }

        val cleanId = albumId.removePrefix("yt_pl_").removePrefix("yt_")

        // 1. Try InnerTubeEngine.browse
        val browseTracks = InnerTubeEngine.browse(cleanId)
        if (browseTracks.isNotEmpty()) return@withContext browseTracks

        // 2. Try YouTubeRepository.getPlaylistTracks
        val ytTracks = YouTubeRepository.getPlaylistTracks(cleanId)
        if (ytTracks.isNotEmpty()) return@withContext ytTracks

        // 3. Try YouTubeRepository.getPlaylistDetails
        val ytDetails = YouTubeRepository.getPlaylistDetails(cleanId)
        if (ytDetails?.tracks?.isNotEmpty() == true) return@withContext ytDetails.tracks

        emptyList()
    }

    private suspend fun getUSTracksForPlaylist(albumId: String): List<Track> = withContext(Dispatchers.IO) {
        val searchTerm = when {
            albumId.contains("pop") || albumId.contains("trending") -> "Billboard Pop Hits 2025"
            albumId.contains("hip") || albumId.contains("rap") -> "US Rap Hip Hop 2025"
            albumId.contains("rnb") || albumId.contains("soul") -> "RnB Hits 2025"
            albumId.contains("dance") || albumId.contains("edm") -> "EDM Hits 2025"
            else -> "Global Top Hits 2025"
        }
        search(searchTerm)
    }

    fun getUSPlaylists(genre: String): List<Album> {
        val allUs = listOf(
            Album(
                id = "us_trending_today_famous",
                title = "Trending Today — Famous",
                artist = "Taylor Swift, Drake, The Weeknd, Billie Eilish, Bruno Mars",
                coverUrl = "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_top_streamed_pop",
                title = "Top Streamed Pop (2010–2026)",
                artist = "Most Streamed Pop Anthems & Breakthrough Hits",
                coverUrl = "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_todays_hits",
                title = "Today's Hits",
                artist = "Sabrina Carpenter, Billie Eilish, Chappell Roan, Post Malone, Kendrick Lamar",
                coverUrl = "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_global_top_100",
                title = "Apple Music Top 100 Global",
                artist = "Official World Top Chart",
                coverUrl = "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_trending_now",
                title = "Trending Now USA",
                artist = "Sabrina Carpenter, Billie Eilish, Chappell Roan",
                coverUrl = "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_billboard_hot_100",
                title = "Billboard Hot 100 US",
                artist = "Post Malone, Morgan Wallen, Dua Lipa",
                coverUrl = "https://images.unsplash.com/photo-1493225457124-a3eb161ffa5f?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_best_of_hiphop",
                title = "Best of Hip-Hop",
                artist = "Travis Scott, Playboi Carti, Drake, Future, Young Thug",
                coverUrl = "https://images.unsplash.com/photo-1508700115892-45ecd05ae2ad?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_top_streamed_hiphop",
                title = "Top Streamed Hip-Hop (2010–2026)",
                artist = "Most Streamed Rap Anthems & Breakthrough Hits",
                coverUrl = "https://images.unsplash.com/photo-1508700115892-45ecd05ae2ad?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_pop_rising",
                title = "US Pop Rising",
                artist = "Charli xcx, Tate McRae, Gracie Abrams",
                coverUrl = "https://images.unsplash.com/photo-1510915361894-db8b60106cb1?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_dance_edm",
                title = "Dance & EDM Party Hits",
                artist = "Calvin Harris, David Guetta, Chainsmokers",
                coverUrl = "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_top_streamed_rnb",
                title = "Top Streamed R&B (2010–2026)",
                artist = "Most Streamed R&B & Soul Classics",
                coverUrl = "https://images.unsplash.com/photo-1520523839897-bd0b52f945a0?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_rnb_soul",
                title = "R&B & Soul Gold",
                artist = "SZA, Frank Ocean, The Weeknd, Bruno Mars",
                coverUrl = "https://images.unsplash.com/photo-1520523839897-bd0b52f945a0?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_acoustic_pop",
                title = "Acoustic & Chill Pop",
                artist = "Ed Sheeran, Shawn Mendes, Olivia Rodrigo",
                coverUrl = "https://images.unsplash.com/photo-1511379938547-c1f69419868d?w=500&auto=format&fit=crop"
            ),
            Album(
                id = "us_90s_hip_hop",
                title = "90s West Coast Rap",
                artist = "2Pac, Snoop Dogg, Dr. Dre, 50 Cent",
                coverUrl = "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=500&auto=format&fit=crop"
            )
        )

        return when {
            genre.contains("Pop", ignoreCase = true) -> allUs.filter { it.id.contains("pop") || it.id.contains("today") || it.id.contains("trending") || it.id.contains("billboard") || it.id.contains("global") }
            genre.contains("Hip", ignoreCase = true) || genre.contains("Rap", ignoreCase = true) -> allUs.filter { it.id.contains("hiphop") || it.id.contains("rap") || it.id.contains("hip_hop") }
            genre.contains("Acoustic", ignoreCase = true) -> allUs.filter { it.id.contains("acoustic") }
            else -> allUs
        }
    }

    suspend fun getGenrePlaylists(genre: String): List<Album> = coroutineScope {
        if (genre == "All") return@coroutineScope getFeaturedAlbums()

        val isWesternGenre = genre.contains("USA", ignoreCase = true) || genre.contains("Pop", ignoreCase = true) || genre.contains("Hip", ignoreCase = true) || genre.contains("Acoustic", ignoreCase = true)

        val query = "$genre Top Hits 2020 2026"

        val ytDeferred = async(Dispatchers.IO) { YouTubeRepository.searchPlaylists(query) }
        val spotifyDeferred = async(Dispatchers.IO) { SpotifyRepository.getGenrePlaylists(genre) }

        val ytList = ytDeferred.await()
        val spotifyList = spotifyDeferred.await()

        val usPlaylists = if (isWesternGenre) getUSPlaylists(genre) else emptyList()

        val hindiRegex = Regex("(?i)\\b(bollywood|hindi|arijit|pritam|shreya|badshah|punjabi|siddhu|diljit)\\b")

        val combined = (ytList + spotifyList + usPlaylists)
            .filter { alb ->
                val text = "${alb.title} ${alb.artist}".lowercase()
                when {
                    genre.equals("USA Pop", ignoreCase = true) -> !text.contains(hindiRegex)
                    genre.equals("Bollywood", ignoreCase = true) -> !text.contains("billboard") && !alb.id.startsWith("us_")
                    genre.equals("Punjabi", ignoreCase = true) -> (text.contains("punjabi") || alb.id.contains("punjabi")) && !alb.id.startsWith("us_")
                    else -> true
                }
            }
            .distinctBy { it.id }
            .shuffled()

        if (combined.isNotEmpty()) return@coroutineScope combined

        val fallbackTracks = search("$genre hits 2024")
        if (fallbackTracks.isNotEmpty()) {
            listOf(
                Album(
                    id = "gen_${genre.lowercase()}",
                    title = "$genre Top Hits (2010–2026)",
                    artist = "Curated $genre Playlist",
                    coverUrl = fallbackTracks.first().thumbnailUrl,
                    tracks = fallbackTracks
                )
            )
        } else {
            emptyList()
        }
    }

    suspend fun getAlbumTracks(albumId: String): List<Track> = getAlbumDetails(albumId)

    // --- Internal Network & Decryption Utilities ---

    private fun fetchTracksFromApi(url: String, key: String): List<Track> {
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept", "application/json, text/plain, */*")
            .build()
        val tracks = mutableListOf<Track>()

        try {
            val response = client.newCall(request).execute()
            val raw: String = response.body?.string().orEmpty()
            val cleanJson = cleanApiResponse(raw)
            if (cleanJson.isBlank()) return emptyList()

            val json = JSONObject(cleanJson)
            val list = when {
                json.has(key) && json.optJSONArray(key) != null -> json.optJSONArray(key)
                json.has("songs") && json.optJSONArray("songs") != null -> json.optJSONArray("songs")
                json.has("top_songs") && json.optJSONArray("top_songs") != null -> json.optJSONArray("top_songs")
                json.has("data") && json.optJSONArray("data") != null -> json.optJSONArray("data")
                json.has("list") && json.optJSONArray("list") != null -> json.optJSONArray("list")
                json.has("results") && json.optJSONArray("results") != null -> json.optJSONArray("results")
                else -> null
            } ?: JSONArray()

            for (i in 0 until list.length()) {
                val item = list.getJSONObject(i)
                val type = item.optString("type").lowercase()

                // Filter out non-song items (keep songs, tracks, music, song_details, or empty type)
                if (type.isNotBlank() && type != "song" && type != "track" && type != "music" && type != "song_details") continue

                val id = item.optString("id").ifBlank { item.optString("song_id") }
                val title = cleanText(
                    item.optString("title")
                        .ifBlank { item.optString("song") }
                        .ifBlank { item.optString("name") }
                )

                // Skip generic module names like "Trending" or "Trending English"
                if (title.isBlank() || title.equals("Trending", ignoreCase = true) || title.startsWith("Trending ", ignoreCase = true) || title.equals("Featured Playlists", ignoreCase = true)) {
                    continue
                }

                val artist = extractArtistName(item)
                val image = cleanImageUrl(item.optString("image"))

                if (id.isNotBlank() && title.isNotBlank()) {
                    tracks.add(
                        Track(
                            id = id,
                            title = title,
                            artist = artist.ifBlank { "Unknown Artist" },
                            thumbnailUrl = image
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchTracksFromApi error: ${e.message}")
        }
        return tracks
    }

    private fun extractArtistName(item: JSONObject): String {
        val moreInfo = item.optJSONObject("more_info")

        // 1. Check artistMap object first
        val artistMap = moreInfo?.optJSONObject("artistMap") ?: item.optJSONObject("artistMap")
        if (artistMap != null) {
            val primary = parseArtistArray(artistMap.optJSONArray("primary_artists"))
                ?: parseArtistArray(artistMap.optJSONArray("artists"))
                ?: parseArtistArray(artistMap.optJSONArray("featured_artists"))
            if (!primary.isNullOrBlank()) return cleanText(primary)
        }

        // 2. Check primary_artists or singers or artist fields
        val direct = parseStringOrArray(item, "primary_artists")
            ?: parseStringOrArray(moreInfo, "primary_artists")
            ?: parseStringOrArray(item, "singers")
            ?: parseStringOrArray(moreInfo, "singers")
            ?: parseStringOrArray(item, "artist")
            ?: parseStringOrArray(moreInfo, "artist")
        if (!direct.isNullOrBlank()) return cleanText(direct)

        // 3. Subtitle or header_desc fallback
        val subtitle = item.optString("subtitle").ifBlank { item.optString("header_desc") }
        if (subtitle.isNotBlank() && !subtitle.startsWith("{") && !subtitle.startsWith("[")) {
            return cleanText(subtitle)
        }

        return "Unknown Artist"
    }

    private fun parseArtistArray(arr: JSONArray?): String? {
        if (arr == null || arr.length() == 0) return null
        val names = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i)
            if (obj != null) {
                val name = obj.optString("name")
                if (name.isNotBlank()) names.add(name)
            } else {
                val str = arr.optString(i)
                if (str.isNotBlank() && !str.startsWith("{") && !str.startsWith("[")) {
                    names.add(str)
                }
            }
        }
        return if (names.isNotEmpty()) names.joinToString(", ") else null
    }

    private fun parseStringOrArray(json: JSONObject?, key: String): String? {
        if (json == null || !json.has(key)) return null
        val value = json.get(key)
        if (value is JSONArray) {
            return parseArtistArray(value)
        }
        if (value is String && value.isNotBlank() && !value.startsWith("{") && !value.startsWith("[")) {
            return value
        }
        return null
    }

    private fun cleanText(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw
        // Handle double-encoded HTML entities
        text = text.replace("&amp;quot;", "\"")
            .replace("&amp;#039;", "'")
            .replace("&amp;amp;", "&")
            .replace("&amp;lt;", "<")
            .replace("&amp;gt;", ">")

        // Handle standard HTML entities
        text = text.replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&copy;", "©")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")

        // Remove HTML tags (e.g. <b>, <i>, <br>, <a> etc.)
        text = text.replace(Regex("<[^>]*>"), "")

        return text.trim()
    }

    private fun decryptMediaUrl(encryptedUrl: String): String? {
        return try {
            val key = SecretKeySpec(getStreamKey(), "DES")
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, key)
            val decodedBytes = Base64.decode(encryptedUrl.trim(), Base64.DEFAULT)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "DES Decryption failed: ${e.message}")
            null
        }
    }

    private fun cleanApiResponse(raw: String): String {
        val clean: String = raw.trim()
        val startIndex = clean.indexOf("{")
        val endIndex = clean.lastIndexOf("}")
        return if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
            clean.substring(startIndex, endIndex + 1)
        } else {
            ""
        }
    }

    private fun cleanImageUrl(url: String): String {
        return url.replace("http://", "https://")
            .replace("150x150", "500x500")
            .replace("50x50", "500x500")
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\MusicRepository.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\NavigationItem.kt =====
package com.deep.musicplayer

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    object ListenNow : Screen("listen_now", "Home", Icons.Rounded.Home)
    object Explore : Screen("explore", "Explore", Icons.Default.Explore)
    object Search : Screen("search", "Search", Icons.Default.Search)
    object Recap : Screen("recap", "Recap", Icons.Default.FavoriteBorder)
    object Library : Screen("library", "Library", Icons.Default.LibraryMusic)
    object Together : Screen("together", "Together", Icons.Default.Group)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\NavigationItem.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\NewPipeDownloaderImpl.kt =====
package com.deep.musicplayer

import android.util.Log
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import java.util.concurrent.TimeUnit

class NewPipeDownloaderImpl private constructor(
    private val client: OkHttpClient
) : Downloader() {

    companion object {
        private const val TAG = "NewPipeDownloaderImpl"

        @Volatile
        private var instance: NewPipeDownloaderImpl? = null

        fun getInstance(): NewPipeDownloaderImpl {
            return instance ?: synchronized(this) {
                instance ?: NewPipeDownloaderImpl(
                    OkHttpClient.Builder()
                        .connectTimeout(5, TimeUnit.SECONDS)
                        .readTimeout(7, TimeUnit.SECONDS)
                        .callTimeout(8, TimeUnit.SECONDS)
                        .build()
                ).also { instance = it }
            }
        }
    }

    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        Log.d(TAG, "Executing HTTP $httpMethod -> $url")

        val builder = okhttp3.Request.Builder().url(url)
        builder.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
        builder.header("Accept-Language", "en-US,en;q=0.9")

        val userCookie = InnerTubeCookieManager.cookieString
        val cookieHeader = if (!userCookie.isNullOrBlank()) {
            userCookie
        } else {
            "PREF=hl=en&gl=US; SOCS=CAESEwgDEgk2ODEwNTU1NDUaAmVuIAEaBgiA_L20Bg; CONSENT=PENDING+999"
        }
        builder.header("Cookie", cookieHeader)

        headers.forEach { (key, values) ->
            if (!key.equals("User-Agent", ignoreCase = true) && !key.equals("Cookie", ignoreCase = true)) {
                values.forEach { valStr -> builder.addHeader(key, valStr) }
            }
        }

        val mediaType = "application/json; charset=utf-8".toMediaTypeOrNull()
        val body = dataToSend?.toRequestBody(mediaType)
        builder.method(httpMethod, body)

        val resp = client.newCall(builder.build()).execute()
        val bodyString = resp.body?.string().orEmpty()
        val headerMap = mutableMapOf<String, List<String>>()
        resp.headers.names().forEach { name ->
            headerMap[name] = resp.headers.values(name)
        }
        return Response(resp.code, resp.message, headerMap, bodyString, request.url())
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\NewPipeDownloaderImpl.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\PersonalizedMixQueue.kt =====
package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PersonalizedMixQueue(
    override val title: String = "My Supermix"
) : Queue {
    override val preloadTrack: Track? = null

    override suspend fun getInitialStatus(): Queue.Status = withContext(Dispatchers.IO) {
        val suggestions = RecommendationEngine.getPersonalizedSuggestions()
        Queue.Status(
            title = title,
            tracks = suggestions,
            startIndex = 0
        )
    }

    override fun hasNextPage(): Boolean = true

    override suspend fun nextPage(): List<Track> = withContext(Dispatchers.IO) {
        RecommendationEngine.getPersonalizedSuggestions().shuffled()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\PersonalizedMixQueue.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\PiPActivity.kt =====
package com.deep.musicplayer

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Picture-in-Picture (PiP) mini-player activity.
 *
 * Shows a lightweight Compose overlay above the existing [PlaybackService] player so
 * users get a persistent mini-player UI without switching apps. Actual audio playback
 * continues in the foreground service regardless of this activity being hidden.
 */
class PiPActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Enter PiP mode once the window has a valid rect; not in onCreate where the
        // layout isn't attached yet. Post to the main looper so the surface is ready.
        Handler(Looper.getMainLooper()).post {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val width = resources.displayMetrics.widthPixels.coerceAtLeast(64)
                    val height = resources.displayMetrics.heightPixels.coerceAtLeast(90)
                    enterPictureInPictureMode(
                        PictureInPictureParams.Builder()
                            .setAspectRatio(Rational(width, height))
                            .build()
                    )
                }
            } catch (e: Exception) {
                Log.w("PiPActivity", "cannot enter PiP: ${e.message}")
            }
        }
        setContent { CompositionSurface() }
    }

    override fun onResume() {
        super.onResume()
        enterPiPIfSupported()
    }

    private fun enterPiPIfSupported() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val width = resources.displayMetrics.widthPixels.coerceAtLeast(64)
        val height = resources.displayMetrics.heightPixels.coerceAtLeast(90)
        try {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(width, height))
                    .build()
            )
        } catch (e: Exception) {
            Log.w("PiPActivity", "cannot enter PiP: ${e.message}")
        }
    }

    override fun onStop() { super.onStop(); cleanup() }
    override fun onDestroy() { super.onDestroy(); cleanup() }
    private fun cleanup() {}

    companion object {
        private const val EXTRA_TRACK_ID = "pi_extra_track_id"
        private const val EXTRA_POSITION_MS = "pi_extra_position_ms"

        fun launchForTrack(ctx: Context, trackId: String, positionMs: Long): Boolean {
            val activity = ctx as? Activity ?: return false
            return try {
                ctx.startActivity(
                    Intent(ctx, PiPActivity::class.java).apply {
                        putExtra(EXTRA_TRACK_ID, trackId)
                        putExtra(EXTRA_POSITION_MS, positionMs)
                    }
                )
                true
            } catch (e: Exception) {
                Log.w("PiPActivity", "launch failed: ${e.message}")
                false
            }
        }
    }
}

@Composable
private fun CompositionSurface() {
    var running by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (scope.isActive) {
            try {
                val track = QueueManager.currentTrack
                title = track?.title ?: ""
                artist = track?.artist ?: ""
                running = true
            } catch (_: Exception) { running = false }
            delay(500L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.5f))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Lyra · PiP",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(0.7f)
                )
                Icon(
                    imageVector = if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (running) "Playing" else "Pause",
                    tint = Color.White
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = title.ifEmpty { "Now Playing" },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(0.9f),
                maxLines = 1,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = artist.ifEmpty { "— Lyra Music Player —" },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(0.7f),
                maxLines = 1,
                fontSize = 12.sp
            )
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\PiPActivity.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\playback\AudioDspController.kt =====
package com.deep.musicplayer.playback

import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@UnstableApi
class AudioDspController(private val scope: CoroutineScope) {
    private var enhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = -1
    private var currentGainMb: Int = 0
    private var driftResetJob: Job? = null

    fun attachOrUpdate(
        player: ExoPlayer,
        loudnessEnabled: Boolean,
        boostDb: Float,
        skipSilence: Boolean,
        speed: Float,
        pitch: Float,
    ) {
        // 1. Skip Silence & Speed/Pitch
        player.skipSilenceEnabled = skipSilence
        player.playbackParameters = PlaybackParameters(
            speed.coerceIn(0.5f, 2.0f),
            pitch.coerceIn(0.5f, 2.0f),
        )

        // 2. LoudnessEnhancer bound to active ExoPlayer audioSessionId (100 mB = 1 dB)
        val sessionId = player.audioSessionId
        if (sessionId <= 0) return

        if (attachedSessionId != sessionId) {
            releaseEnhancer()
            runCatching {
                enhancer = LoudnessEnhancer(sessionId)
                attachedSessionId = sessionId
            }
        }

        val gainMb = if (loudnessEnabled) (boostDb.coerceIn(0f, 10f) * 100f).roundToInt() else 0
        currentGainMb = gainMb

        runCatching {
            enhancer?.apply {
                setTargetGain(gainMb)
                enabled = loudnessEnabled && gainMb > 0
            }
        }

        startDriftResetLoop(loudnessEnabled && gainMb > 0)
    }

    private fun startDriftResetLoop(active: Boolean) {
        driftResetJob?.cancel()
        if (!active) return
        driftResetJob = scope.launch {
            while (isActive) {
                delay(60_000L)
                runCatching { enhancer?.setTargetGain(currentGainMb) }
            }
        }
    }

    fun releaseEnhancer() {
        driftResetJob?.cancel()
        driftResetJob = null
        runCatching { enhancer?.release() }
        enhancer = null
        attachedSessionId = -1
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\playback\AudioDspController.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\playback\DualDeckCrossfadeController.kt =====
package com.deep.musicplayer.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class DualDeckCrossfadeController(
    private val scope: CoroutineScope,
    private val deckA: ExoPlayer,
    private val deckB: ExoPlayer,
    private val onActiveDeckChanged: (newActive: ExoPlayer) -> Unit,
) {
    var activeDeck: ExoPlayer = deckA
        private set
    private val standbyDeck: ExoPlayer
        get() = if (activeDeck === deckA) deckB else deckA

    private var fadeJob: Job? = null
    val isCrossfading: Boolean
        get() = fadeJob?.isActive == true

    fun crossfadeTo(
        nextItem: MediaItem,
        startPositionMs: Long = 0L,
        durationMs: Long,
        onFinished: () -> Unit = {},
    ) {
        if (durationMs < 500L) {
            activeDeck.setMediaItem(nextItem, startPositionMs)
            activeDeck.volume = 1f
            activeDeck.prepare()
            activeDeck.play()
            onFinished()
            return
        }

        val outgoing = activeDeck
        val incoming = standbyDeck

        fadeJob?.cancel()
        fadeJob = scope.launch {
            incoming.volume = 0f
            incoming.setMediaItem(nextItem, startPositionMs)
            incoming.prepare()

            var waited = 0L
            while (incoming.playbackState != Player.STATE_READY && waited < 4_000L) {
                delay(40L)
                waited += 40L
            }

            incoming.play()
            activeDeck = incoming
            onActiveDeckChanged(incoming)

            val steps = (durationMs / 40L).coerceAtLeast(10L).toInt()
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                val outVol = cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                val inVol = sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                outgoing.volume = outVol
                incoming.volume = inVol
                delay(40L)
            }

            incoming.volume = 1f
            outgoing.pause()
            outgoing.volume = 1f
            outgoing.clearMediaItems()
            onFinished()
        }
    }

    fun cancelFade() {
        fadeJob?.cancel()
        fadeJob = null
        activeDeck.volume = 1f
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\playback\DualDeckCrossfadeController.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\playback\LyraDownloadService.kt =====
package com.deep.musicplayer.playback

import android.app.Notification
import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.deep.musicplayer.R

@UnstableApi
class LyraDownloadService : DownloadService(
    NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    CHANNEL_ID,
    R.string.download_channel_name,
    0,
) {
    private val notificationHelper by lazy {
        DownloadNotificationHelper(this, CHANNEL_ID)
    }

    override fun getDownloadManager(): DownloadManager =
        LyraMediaCache.getDownloadManager(this)

    override fun getScheduler(): Scheduler =
        PlatformScheduler(this, JOB_ID)

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification = notificationHelper.buildProgressNotification(
        this,
        R.drawable.ic_heart_filled,
        null,
        null,
        downloads,
        notMetRequirements,
    )

    companion object {
        private const val NOTIFICATION_ID = 2041
        private const val JOB_ID = 2042
        private const val CHANNEL_ID = "lyra_downloads"

        fun enqueueTrack(context: Context, trackId: String, streamUrl: String) {
            val req = DownloadRequest.Builder(trackId, Uri.parse(streamUrl))
                .setCustomCacheKey(trackId)
                .build()
            sendAddDownload(context, LyraDownloadService::class.java, req, /* foreground = */ true)
        }

        fun removeTrack(context: Context, trackId: String) {
            sendRemoveDownload(context, LyraDownloadService::class.java, trackId, /* foreground = */ false)
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\playback\LyraDownloadService.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\playback\LyraMediaCache.kt =====
package com.deep.musicplayer.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DownloadManager
import java.io.File
import java.util.concurrent.Executors

@UnstableApi
object LyraMediaCache {
    @Volatile private var dbProvider: StandaloneDatabaseProvider? = null
    @Volatile private var streamCache: SimpleCache? = null
    @Volatile private var downloadCache: SimpleCache? = null
    @Volatile private var downloadManager: DownloadManager? = null

    private fun database(context: Context): StandaloneDatabaseProvider {
        return dbProvider ?: synchronized(this) {
            dbProvider ?: StandaloneDatabaseProvider(context.applicationContext).also { dbProvider = it }
        }
    }

    /** Temporary streaming cache with configurable LRU limit (512 MB – 4 GB). */
    fun getStreamCache(context: Context, maxSizeMb: Int): SimpleCache {
        return streamCache ?: synchronized(this) {
            val dir = File(context.cacheDir, "lyra_stream_cache").apply { mkdirs() }
            val capBytes = maxSizeMb.coerceIn(256, 8192).toLong() * 1024L * 1024L
            streamCache ?: SimpleCache(
                dir,
                LeastRecentlyUsedCacheEvictor(capBytes),
                database(context),
            ).also { streamCache = it }
        }
    }

    /** Permanent offline downloads cache — NoOpCacheEvictor prevents auto-deletion. */
    fun getDownloadCache(context: Context): SimpleCache {
        return downloadCache ?: synchronized(this) {
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            val dir = File(base, "lyra_offline_downloads").apply { mkdirs() }
            downloadCache ?: SimpleCache(
                dir,
                NoOpCacheEvictor(),
                database(context),
            ).also { downloadCache = it }
        }
    }

    /**
     * Read chain: Permanent Downloads -> LRU Streaming Cache -> Upstream HTTP.
     * Downloaded tracks play instantly offline with zero network calls.
     */
    fun buildPlaybackDataSourceFactory(
        context: Context,
        upstreamHttpFactory: DataSource.Factory,
        streamCacheLimitMb: Int,
    ): DataSource.Factory {
        val streamReadWrite = CacheDataSource.Factory()
            .setCache(getStreamCache(context, streamCacheLimitMb))
            .setUpstreamDataSourceFactory(upstreamHttpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        return CacheDataSource.Factory()
            .setCache(getDownloadCache(context))
            .setUpstreamDataSourceFactory(streamReadWrite)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun getDownloadManager(
        context: Context,
        upstreamHttpFactory: DataSource.Factory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true),
    ): DownloadManager {
        return downloadManager ?: synchronized(this) {
            downloadManager ?: DownloadManager(
                context.applicationContext,
                database(context),
                getDownloadCache(context),
                upstreamHttpFactory,
                Executors.newFixedThreadPool(3),
            ).apply {
                maxParallelDownloads = 3
            }.also { downloadManager = it }
        }
    }

    fun clearStreamCacheBytes(context: Context, maxSizeMb: Int): Long {
        val cache = getStreamCache(context, maxSizeMb)
        val keys = cache.keys.toList()
        var freed = cache.cacheSpace
        keys.forEach { runCatching { cache.removeResource(it) } }
        freed -= cache.cacheSpace
        return freed.coerceAtLeast(0L)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\playback\LyraMediaCache.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\playback\QueuePrewarmer.kt =====
package com.deep.musicplayer.playback

import android.util.LruCache
import com.deep.musicplayer.data.innertube.BestPartSegment
import com.deep.musicplayer.data.innertube.TrackHeatmapResolver
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PrewarmedTrackData(
    val trackId: String,
    val streamUrl: String,
    val bestPart: BestPartSegment?,
    val canvasUrl: String?,
)

class QueuePrewarmer(
    private val scope: CoroutineScope,
    private val resolveAudioStream: suspend (trackId: String) -> String?,
) {
    private val readyCache = LruCache<String, PrewarmedTrackData>(12)
    private var monitorJob: Job? = null
    private var lastTriggeredForId: String? = null

    fun startMonitoring(
        positionMs: () -> Long,
        durationMs: () -> Long,
        nextTrackProvider: () -> Triple<String, String, String>?, // (id, title, artist)
        triggerLeadMs: Long = 18_000L,
        onNextReady: (PrewarmedTrackData) -> Unit,
    ) {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            while (isActive) {
                val dur = durationMs()
                val pos = positionMs()
                val remaining = dur - pos
                val next = nextTrackProvider()

                if (next != null && dur > 20_000L && remaining in 1L..triggerLeadMs) {
                    val (nextId, nextTitle, nextArtist) = next
                    if (lastTriggeredForId != nextId) {
                        lastTriggeredForId = nextId
                        val cached = readyCache.get(nextId)
                        if (cached != null) {
                            onNextReady(cached)
                        } else {
                            val streamUrl = runCatching { resolveAudioStream(nextId) }.getOrNull()
                            if (!streamUrl.isNullOrBlank()) {
                                val heatmap = runCatching {
                                    TrackHeatmapResolver.resolveBestPart(nextId, 0L)
                                }.getOrNull()
                                val canvas = runCatching {
                                    SpotifyCanvasVault.fetchForTrack(nextId, nextTitle, nextArtist).first
                                }.getOrNull()

                                val bundle = PrewarmedTrackData(
                                    trackId = nextId,
                                    streamUrl = streamUrl,
                                    bestPart = heatmap,
                                    canvasUrl = canvas,
                                )
                                readyCache.put(nextId, bundle)
                                onNextReady(bundle)
                            }
                        }
                    }
                }
                delay(1_500L)
            }
        }
    }

    fun get(trackId: String): PrewarmedTrackData? = readyCache.get(trackId)

    fun resetTrigger() {
        lastTriggeredForId = null
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\playback\QueuePrewarmer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\PlaybackQualityManager.kt =====
package com.deep.musicplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object PlaybackQualityManager {
    var currentBitrateText by mutableStateOf("AAC")
}

===== END FILE: app\src\main\java\com\deep\musicplayer\PlaybackQualityManager.kt =====

