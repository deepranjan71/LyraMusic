package com.deep.musicplayer

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LrcLine(
    val timestampMs: Long,
    val text: String
)

object LyricsRepository {
    private const val TAG = "LyricsRepository"
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun getSyncedLyrics(title: String, artist: String): List<LrcLine> = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext emptyList()

        try {
            val encodedTitle = URLEncoder.encode(title.trim(), "UTF-8")
            val encodedArtist = URLEncoder.encode(artist.trim(), "UTF-8")

            // 1. Try exact match on LrcLib API
            val getUrl = "https://lrclib.net/api/get?track_name=$encodedTitle&artist_name=$encodedArtist"
            val request = Request.Builder()
                .url(getUrl)
                .addHeader("User-Agent", "MusicPlayerApp/1.0")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string().orEmpty()

            var syncedLrc: String? = null
            if (response.isSuccessful && body.isNotBlank()) {
                val json = JSONObject(body)
                syncedLrc = json.optString("syncedLyrics").ifBlank { json.optString("plainLyrics") }
            }

            // 2. Search fallback if exact match fails
            if (syncedLrc.isNullOrBlank()) {
                val searchUrl = "https://lrclib.net/api/search?q=$encodedTitle+$encodedArtist"
                val searchReq = Request.Builder()
                    .url(searchUrl)
                    .addHeader("User-Agent", "MusicPlayerApp/1.0")
                    .build()

                val searchResp = client.newCall(searchReq).execute()
                val searchBody = searchResp.body?.string().orEmpty()
                if (searchResp.isSuccessful && searchBody.isNotBlank()) {
                    val array = JSONArray(searchBody)
                    if (array.length() > 0) {
                        for (i in 0 until array.length()) {
                            val item = array.getJSONObject(i)
                            val lrc = item.optString("syncedLyrics")
                            if (lrc.isNotBlank()) {
                                syncedLrc = lrc
                                break
                            }
                        }
                    }
                }
            }

            if (!syncedLrc.isNullOrBlank()) {
                return@withContext parseLrc(syncedLrc)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch synced lyrics for $title: ${e.message}")
        }
        emptyList()
    }

    private fun parseLrc(lrcText: String): List<LrcLine> {
        val lines = mutableListOf<LrcLine>()
        val regex = Regex("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})\\](.*)")

        for (line in lrcText.lines()) {
            val match = regex.find(line.trim())
            if (match != null) {
                val min = match.groupValues[1].toLongOrNull() ?: 0L
                val sec = match.groupValues[2].toLongOrNull() ?: 0L
                val msStr = match.groupValues[3]
                val ms = if (msStr.length == 2) (msStr.toLongOrNull() ?: 0L) * 10 else (msStr.toLongOrNull() ?: 0L)
                val text = match.groupValues[4].trim()

                val totalMs = (min * 60 + sec) * 1000 + ms
                if (text.isNotBlank()) {
                    lines.add(LrcLine(totalMs, text))
                }
            }
        }
        return lines.sortedBy { it.timestampMs }
    }
}