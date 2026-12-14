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
