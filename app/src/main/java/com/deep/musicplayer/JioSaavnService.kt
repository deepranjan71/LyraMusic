package com.deep.musicplayer

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object JioSaavnService {
    private const val TAG = "JioSaavnService"
    private const val BASE_URL = "https://www.jiosaavn.com/api.php"
    private const val DES_KEY = "38346591" // Static 8-byte DES key used by JioSaavn

    private const val DEFAULT_COVER = "https://www.jiosaavn.com/_i/3.0/artist-default-music.png"

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * Sanitizes raw image links and upscales 50x50 or 150x150 thumbnails to 500x500.
     */
    private fun sanitizeArtworkUrl(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return DEFAULT_COVER
        return rawUrl
            .replace("150x150", "500x500")
            .replace("50x50", "500x500")
            .replace("http://", "https://")
            .trim()
    }

    /**
     * Cleans up common HTML entities returned in titles and artist names.
     */
    private fun cleanHtmlEntities(text: String): String {
        if (text.isBlank()) return ""
        return text
            .replace("&amp;quot;", "\"")
            .replace("&amp;#039;", "'")
            .replace("&amp;amp;", "&")
            .replace("&amp;lt;", "<")
            .replace("&amp;gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("<[^>]*>"), "")
            .trim()
    }

    /**
     * Decrypts JioSaavn's encrypted_media_url using DES/ECB/PKCS5Padding.
     */
    private fun decryptUrl(encryptedUrl: String): String {
        if (encryptedUrl.isBlank()) return ""
        return try {
            val secretKey = SecretKeySpec(DES_KEY.toByteArray(Charsets.UTF_8), "DES")
            val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey)
            val decodedBytes = Base64.decode(encryptedUrl, Base64.DEFAULT)
            val decryptedBytes = cipher.doFinal(decodedBytes)
            String(decryptedBytes, Charsets.UTF_8).trim()
        } catch (e: Exception) {
            Log.e(TAG, "DES Decryption failed for: $encryptedUrl", e)
            ""
        }
    }

    /**
     * Search songs by keyword on JioSaavn with Android context for optimal stream access.
     */
    suspend fun searchSongs(query: String): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        try {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = "$BASE_URL?__call=search.getResults&_format=json&_marker=0&api_version=4&ctx=android&q=$encodedQuery&p=1&n=20"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Accept", "application/json")
                .header("Cookie", "explicit_content=1")
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: return@withContext emptyList()
                val json = JSONObject(body)
                val results = json.optJSONArray("results") ?: return@withContext emptyList()

                for (i in 0 until results.length()) {
                    val item = results.getJSONObject(i)
                    val id = item.optString("id")
                    if (id.isBlank()) continue

                    val rawTitle = item.optString("title")
                    val title = cleanHtmlEntities(rawTitle)

                    val moreInfo = item.optJSONObject("more_info")
                    val artistMap = moreInfo?.optJSONObject("artistMap")
                    val primaryArtists = artistMap?.optJSONArray("primary_artists")
                    val rawArtist = if (primaryArtists != null && primaryArtists.length() > 0) {
                        primaryArtists.getJSONObject(0).optString("name")
                    } else {
                        item.optString("subtitle", "Unknown Artist")
                    }
                    val artist = cleanHtmlEntities(rawArtist)

                    // Resilient artwork resolution: root image -> more_info.album_url -> fallback
                    val rawImage = when {
                        item.has("image") && item.optString("image").isNotBlank() -> item.optString("image")
                        moreInfo?.has("album_url") == true && moreInfo.optString("album_url").isNotBlank() -> moreInfo.optString("album_url")
                        else -> ""
                    }
                    val highResImage = sanitizeArtworkUrl(rawImage)

                    val durationSeconds = moreInfo?.optString("duration", "0")?.toLongOrNull() ?: 0L

                    tracks.add(
                        Track(
                            id = id,
                            title = title,
                            artist = artist,
                            thumbnailUrl = highResImage,
                            durationMs = durationSeconds * 1000L
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Search failed for query=\"$query\"", e)
        }
        tracks
    }

    /**
     * Resolves the unencrypted, high-bitrate (320kbps) CDN stream URL for a song.
     */
    suspend fun resolveStreamUrl(songId: String): String? = withContext(Dispatchers.IO) {
        val url = "$BASE_URL?__call=song.getDetails&_format=json&_marker=0&api_version=4&ctx=android&pids=$songId"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: return@withContext null
                val json = JSONObject(body)

                // JioSaavn maps song details by ID as key or inside a 'songs' array
                val songObj = json.optJSONObject(songId)
                    ?: json.optJSONArray("songs")?.optJSONObject(0)
                    ?: return@withContext null

                val moreInfo = songObj.optJSONObject("more_info") ?: return@withContext null
                val encryptedUrl = moreInfo.optString("encrypted_media_url")

                val decryptedUrl = decryptUrl(encryptedUrl)
                if (decryptedUrl.isBlank()) return@withContext null

                // Escalates 48/96/160 kbps signatures up to 320 kbps for high fidelity
                val regex = Regex("_(48|96|160)\\.(mp4|aac|mp3)$")
                val streamUrl = if (decryptedUrl.contains(regex)) {
                    decryptedUrl.replace(regex) { match -> "_320.${match.groupValues[2]}" }
                } else {
                    decryptedUrl.replace("_96", "_320").replace("_160", "_320")
                }

                Log.d(TAG, "Resolved 320kbps URL: $streamUrl")
                return@withContext streamUrl
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed resolving stream for songId=$songId", e)
            null
        }
    }

    /**
     * Fetches all songs belonging to an album using the JioSaavn albumId.
     */
    suspend fun getAlbumSongs(albumId: String): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        val url = "$BASE_URL?__call=content.getAlbumDetails&_format=json&_marker=0&api_version=4&ctx=android&albumid=$albumId"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: return@withContext emptyList()
                val json = JSONObject(body)
                val list = json.optJSONArray("list") ?: return@withContext emptyList()

                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    val id = item.optString("id")
                    if (id.isBlank()) continue

                    val rawTitle = item.optString("title")
                    val title = cleanHtmlEntities(rawTitle)

                    val moreInfo = item.optJSONObject("more_info")
                    val artistMap = moreInfo?.optJSONObject("artistMap")
                    val primaryArtists = artistMap?.optJSONArray("primary_artists")
                    val rawArtist = if (primaryArtists != null && primaryArtists.length() > 0) {
                        primaryArtists.getJSONObject(0).optString("name")
                    } else {
                        item.optString("subtitle", "Unknown Artist")
                    }
                    val artist = cleanHtmlEntities(rawArtist)

                    val rawImage = when {
                        item.has("image") && item.optString("image").isNotBlank() -> item.optString("image")
                        moreInfo?.has("album_url") == true && moreInfo.optString("album_url").isNotBlank() -> moreInfo.optString("album_url")
                        else -> ""
                    }
                    val highResImage = sanitizeArtworkUrl(rawImage)

                    val durationSeconds = moreInfo?.optString("duration", "0")?.toLongOrNull() ?: 0L

                    tracks.add(
                        Track(
                            id = id,
                            title = title,
                            artist = artist,
                            thumbnailUrl = highResImage,
                            durationMs = durationSeconds * 1000L
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch album tracks for albumId=$albumId", e)
        }
        tracks
    }
}