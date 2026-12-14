package com.deep.musicplayer.canvas

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class CanvasArtwork(
    val name: String? = null,
    val artist: String? = null,
    val albumId: String? = null,
    val static: String? = null,
    val animated: String? = null,
    val videoUrl: String? = null,
) {
    val preferredAnimationUrl: String?
        get() = animated?.ifBlank { null } ?: videoUrl?.ifBlank { null }
}

object OpenTuneCanvas {
    private const val TAG = "OpenTuneCanvas"
    private const val BASE_URL = "https://artwork-ArchiveTune.koiiverse.cloud/"
    private const val TTL_MS = 60_000L

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private data class CacheEntry(
        val value: CanvasArtwork?,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun getBySongArtist(
        song: String,
        artist: String,
        storefront: String = "us",
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (song.isBlank() && artist.isBlank()) return@withContext null
        val key = cacheKey("sa", song, artist, storefront)
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > System.currentTimeMillis()) return@withContext entry.value
            cache.remove(key)
        }

        val url = BASE_URL.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("s", song)
            ?.addQueryParameter("a", artist)
            ?.addQueryParameter("storefront", storefront)
            ?.build() ?: return@withContext null

        val artwork = fetchArtwork(url)
        cache[key] = CacheEntry(artwork, System.currentTimeMillis() + TTL_MS)
        artwork
    }

    suspend fun getByAlbumId(albumId: String): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (albumId.isBlank()) return@withContext null
        val key = cacheKey("id", albumId)
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > System.currentTimeMillis()) return@withContext entry.value
            cache.remove(key)
        }

        val url = BASE_URL.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("id", albumId)
            ?.build() ?: return@withContext null

        val artwork = fetchArtwork(url)
        cache[key] = CacheEntry(artwork, System.currentTimeMillis() + TTL_MS)
        artwork
    }

    suspend fun getByAlbumUrl(urlStr: String): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (urlStr.isBlank()) return@withContext null
        val key = cacheKey("url", urlStr)
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > System.currentTimeMillis()) return@withContext entry.value
            cache.remove(key)
        }

        val url = BASE_URL.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("url", urlStr)
            ?.build() ?: return@withContext null

        val artwork = fetchArtwork(url)
        cache[key] = CacheEntry(artwork, System.currentTimeMillis() + TTL_MS)
        artwork
    }

    suspend fun isHealthy(): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = "$BASE_URL/health"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchArtwork(url: HttpUrl): CanvasArtwork? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "LyraMusic/4.1 (Android)")
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bodyStr = response.body?.string() ?: return null
                val json = JSONObject(bodyStr)
                CanvasArtwork(
                    name = json.optString("name", "").ifBlank { null },
                    artist = json.optString("artist", "").ifBlank { null },
                    albumId = json.optString("albumId", "").ifBlank { null },
                    static = json.optString("static", "").ifBlank { null },
                    animated = json.optString("animated", "").ifBlank { null },
                    videoUrl = json.optString("videoUrl", "").ifBlank { null }
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "fetchArtwork failed for $url: ${e.message}")
            null
        }
    }

    private fun cacheKey(prefix: String, vararg parts: String): String {
        val normalized = parts.joinToString("|") { it.trim().lowercase(Locale.ROOT) }
        return "$prefix|$normalized"
    }
}
