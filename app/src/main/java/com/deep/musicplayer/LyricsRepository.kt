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
