package com.deep.musicplayer

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object SpotifyRepository {
    private const val TAG = "SpotifyRepository"
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    // Optional: Replace with your credentials from developer.spotify.com/dashboard if desired
    private const val CLIENT_ID = "YOUR_SPOTIFY_CLIENT_ID"
    private const val CLIENT_SECRET = "YOUR_SPOTIFY_CLIENT_SECRET"

    private var accessToken: String? = null
    private var tokenExpiryTime: Long = 0L

    // Automatically retrieves and refreshes access token using public web token or Client Credentials
    private suspend fun getAccessToken(): String? = withContext(Dispatchers.IO) {
        if (accessToken != null && System.currentTimeMillis() < tokenExpiryTime) {
            return@withContext accessToken
        }

        // 1. Try public Spotify web player guest token first (no developer dashboard credentials required)
        try {
            val request = Request.Builder()
                .url("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string().orEmpty()
            if (body.contains("accessToken")) {
                val json = JSONObject(body)
                val token = json.optString("accessToken")
                if (token.isNotBlank()) {
                    accessToken = token
                    tokenExpiryTime = System.currentTimeMillis() + 3600000L
                    Log.d(TAG, "Successfully obtained Spotify web guest token")
                    return@withContext accessToken
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Spotify web guest token failed, falling back: ${e.message}")
        }

        // 2. Fallback to Client Credentials flow if configured
        if (CLIENT_ID == "YOUR_SPOTIFY_CLIENT_ID") return@withContext null

        val credentials = Base64.encodeToString(
            "$CLIENT_ID:$CLIENT_SECRET".toByteArray(),
            Base64.NO_WRAP
        )

        val request = Request.Builder()
            .url("https://accounts.spotify.com/api/token")
            .post(FormBody.Builder().add("grant_type", "client_credentials").build())
            .addHeader("Authorization", "Basic $credentials")
            .build()

        try {
            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: return@withContext null
            val json = JSONObject(body)
            accessToken = json.optString("access_token")
            val expiresIn = json.optLong("expires_in", 3600L)
            tokenExpiryTime = System.currentTimeMillis() + (expiresIn * 1000) - 60000
            accessToken
        } catch (e: Exception) {
            Log.e(TAG, "Client Credentials auth failed: ${e.message}")
            null
        }
    }

    // Fetches featured playlists for the Home screen
    suspend fun getFeaturedPlaylists(): List<Album> = withContext(Dispatchers.IO) {
        val playlists = mutableListOf<Album>()
        val token = getAccessToken()
        if (token != null) {
            val request = Request.Builder()
                .url("https://api.spotify.com/v1/browse/featured-playlists?limit=15")
                .addHeader("Authorization", "Bearer $token")
                .build()

            try {
                val response = client.newCall(request).execute()
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val playlistsObj = json.optJSONObject("playlists")
                val items = playlistsObj?.optJSONArray("items")

                if (items != null) {
                    for (i in 0 until items.length()) {
                        val item = items.getJSONObject(i)
                        val images = item.optJSONArray("images")
                        val coverUrl = if (images != null && images.length() > 0) images.getJSONObject(0).optString("url") else ""

                        val rawName = item.optString("name")
                        val desc = item.optString("description").take(40)

                        if (rawName.isNotBlank()) {
                            playlists.add(
                                Album(
                                    id = "spotify_${item.optString("id")}",
                                    title = rawName,
                                    artist = if (desc.isNotBlank()) desc else "Spotify Playlist",
                                    coverUrl = coverUrl,
                                    year = "Spotify"
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "getFeaturedPlaylists error: ${e.message}")
            }
        }

        if (playlists.isEmpty()) {
            playlists.addAll(getFallbackSpotifyPlaylists())
        }
        playlists
    }

    // Fetches tracks inside a chosen Spotify Playlist
    suspend fun getPlaylistTracks(playlistId: String): List<Track> = withContext(Dispatchers.IO) {
        if (!playlistId.startsWith("spotify_")) {
            return@withContext MusicRepository.getAlbumDetails(playlistId)
        }

        val cleanId = playlistId.removePrefix("spotify_")
        val token = getAccessToken() ?: return@withContext emptyList()
        val request = Request.Builder()
            .url("https://api.spotify.com/v1/playlists/$cleanId/tracks?limit=30")
            .addHeader("Authorization", "Bearer $token")
            .build()

        val tracks = mutableListOf<Track>()
        try {
            val response = client.newCall(request).execute()
            val body = response.body?.string() ?: return@withContext emptyList()
            val json = JSONObject(body)
            val items = json.optJSONArray("items") ?: return@withContext emptyList()

            for (i in 0 until items.length()) {
                val trackObj = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                val albumObj = trackObj.optJSONObject("album")
                val images = albumObj?.optJSONArray("images")
                val thumb = if (images != null && images.length() > 0) images.getJSONObject(0).optString("url") else ""
                val artists = trackObj.optJSONArray("artists")
                val artistName = if (artists != null && artists.length() > 0) artists.getJSONObject(0).optString("name") else "Unknown"

                val id = trackObj.optString("id")
                val name = trackObj.optString("name")

                if (id.isNotBlank() && name.isNotBlank()) {
                    tracks.add(
                        Track(
                            id = "spotify_$id",
                            title = name,
                            artist = artistName,
                            thumbnailUrl = thumb,
                            durationMs = trackObj.optLong("duration_ms", 0L)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "getPlaylistTracks error: ${e.message}")
        }
        tracks
    }

    private suspend fun getFallbackSpotifyPlaylists(): List<Album> = withContext(Dispatchers.IO) {
        val fallbackQueries = listOf(
            "Spotify Top 50",
            "Today's Top Hits",
            "Spotify India",
            "Global Top 50",
            "Spotify Viral 50",
            "Hot Hits Hindi",
            "Pop Rising",
            "Mega Hit Mix"
        ).shuffled()
        val albums = mutableListOf<Album>()
        for (query in fallbackQueries) {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val searchUrl = "https://www.jiosaavn.com/api.php?__call=search.getPlaylistResults&_format=json&_marker=0&api_version=4&p=1&n=1&q=$encoded&ctx=android"
                val request = Request.Builder()
                    .url(searchUrl)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                    .build()
                val response = client.newCall(request).execute()
                val raw = response.body?.string().orEmpty()
                val cleanIndex = raw.indexOf("{")
                val cleanLast = raw.lastIndexOf("}")
                if (cleanIndex != -1 && cleanLast > cleanIndex) {
                    val cleanJson = raw.substring(cleanIndex, cleanLast + 1)
                    val json = JSONObject(cleanJson)
                    val results = json.optJSONArray("results")
                    if (results != null && results.length() > 0) {
                        val item = results.getJSONObject(0)
                        val id = item.optString("id").ifBlank { item.optString("listid") }
                        val title = item.optString("title").ifBlank { item.optString("name") }
                        val image = item.optString("image").replace("150x150", "500x500").replace("50x50", "500x500").replace("http://", "https://")
                        if (id.isNotBlank() && title.isNotBlank()) {
                            albums.add(
                                Album(
                                    id = id,
                                    title = title.replace("&quot;", "\"").replace("&amp;", "&"),
                                    artist = "Spotify Playlist",
                                    coverUrl = image,
                                    year = "2024"
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        albums
    }
}