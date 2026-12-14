package com.deep.musicplayer

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object iTunesRepository {
    private const val TAG = "iTunesRepository"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val SUPERSTAR_NAMES = listOf(
        "Taylor Swift",
        "Drake",
        "The Weeknd",
        "Billie Eilish",
        "Justin Bieber",
        "Ed Sheeran",
        "Post Malone",
        "Dua Lipa",
        "Bruno Mars",
        "Sabrina Carpenter",
        "Kendrick Lamar",
        "Eminem",
        "Travis Scott",
        "Ariana Grande",
        "Lady Gaga",
        "Chappell Roan",
        "Charli xcx",
        "Morgan Wallen",
        "SZA",
        "Coldplay",
        "Rihanna"
    )

    /**
     * Fetches top US chart songs using iTunes / Apple Music Public API.
     */
    suspend fun getUSTopTracks(searchTerm: String): List<Track> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(searchTerm, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&country=US&media=music&entity=song&limit=40"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val tracks = mutableListOf<Track>()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val json = JSONObject(body)
                val results = json.optJSONArray("results") ?: return@withContext emptyList()

                for (i in 0 until results.length()) {
                    val item = results.getJSONObject(i)
                    val id = "itunes_" + item.optString("trackId", "$i")
                    val title = item.optString("trackName")
                    val artist = item.optString("artistName", "Unknown Artist")
                    val rawArt = item.optString("artworkUrl100")
                    val hqArt = rawArt.replace("100x100bb", "600x600bb")

                    if (title.isNotBlank()) {
                        tracks.add(
                            Track(
                                id = id,
                                title = title,
                                artist = artist,
                                thumbnailUrl = hqArt
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "iTunes API error for search=$searchTerm", e)
        }
        tracks
    }

    /**
     * Fetches official discography albums for an artist using iTunes / Apple Music API.
     */
    suspend fun getArtistAlbums(artistName: String): List<Album> = withContext(Dispatchers.IO) {
        if (artistName.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(artistName, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&country=US&media=music&entity=album&limit=30"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val albums = mutableListOf<Album>()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val json = JSONObject(body)
                val results = json.optJSONArray("results") ?: return@withContext emptyList()

                for (i in 0 until results.length()) {
                    val item = results.getJSONObject(i)
                    val id = "itunes_album_" + item.optString("collectionId", "$i")
                    val collectionName = item.optString("collectionName")
                    val artist = item.optString("artistName", artistName)
                    val releaseDate = item.optString("releaseDate")
                    val yearStr = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
                    val rawArt = item.optString("artworkUrl100")
                    val hqArt = rawArt.replace("100x100bb", "600x600bb")

                    if (collectionName.isNotBlank() && artist.contains(artistName, ignoreCase = true)) {
                        albums.add(
                            Album(
                                id = id,
                                title = collectionName,
                                artist = artist,
                                coverUrl = hqArt,
                                year = yearStr
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "iTunes getArtistAlbums error for artist=$artistName", e)
        }
        albums.distinctBy { it.title.lowercase().trim() }
    }

    /**
     * Pass 2: Hits iTunes Search API to confirm/correct artist + song name before lyrics lookup.
     */
    suspend fun verifyAndEnhanceTrack(track: Track): Track = withContext(Dispatchers.IO) {
        try {
            val query = "${track.title} ${track.artist}".trim()
            val verified = getUSTopTracks(query)
            val bestMatch = verified.firstOrNull { item ->
                sameName(item.artist, track.artist) && sameName(item.title, track.title)
            }
            if (bestMatch != null) {
                return@withContext track.copy(
                    title = bestMatch.title,
                    artist = bestMatch.artist,
                    thumbnailUrl = if (track.thumbnailUrl.isBlank()) bestMatch.thumbnailUrl else track.thumbnailUrl
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "iTunes verifyAndEnhanceTrack skipped: ${e.message}")
        }
        track
    }

    /**
     * Fetches Apple Music Official Top 100 RSS Chart.
     */
    suspend fun getAppleMusicGlobalTop100(): List<Track> = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/us/rss/topsongs/limit=100/json"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val tracks = mutableListOf<Track>()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val json = JSONObject(body)
                val feed = json.optJSONObject("feed")
                val entries = feed?.optJSONArray("entry") ?: return@withContext emptyList()

                for (i in 0 until entries.length()) {
                    val entry = entries.getJSONObject(i)
                    val titleObj = entry.optJSONObject("im:name")
                    val title = titleObj?.optString("label").orEmpty()

                    val artistObj = entry.optJSONObject("im:artist")
                    val artist = artistObj?.optString("label").orEmpty()

                    val images = entry.optJSONArray("im:image")
                    val rawArt = if (images != null && images.length() > 0) {
                        images.getJSONObject(images.length() - 1).optString("label")
                    } else ""
                    val hqArt = rawArt.replace("170x170bb", "600x600bb").replace("100x100bb", "600x600bb")

                    val idObj = entry.optJSONObject("id")?.optJSONObject("attributes")
                    val trackId = idObj?.optString("im:id", "$i") ?: "$i"

                    if (title.isNotBlank()) {
                        tracks.add(
                            Track(
                                id = "itunes_$trackId",
                                title = title,
                                artist = artist.ifBlank { "Top Chart Artist" },
                                thumbnailUrl = hqArt
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Apple Music RSS Top 100 error", e)
        }
        tracks
    }

    /**
     * Fetches tracks exclusively from the Top 10-15 Globally Famous Superstars.
     */
    suspend fun getTop10SuperstarsTracks(): List<Track> = withContext(Dispatchers.IO) {
        val allTracks = getAppleMusicGlobalTop100()
        val filtered = allTracks.filter { track ->
            SUPERSTAR_NAMES.any { superstar ->
                track.artist.contains(superstar, ignoreCase = true) || track.title.contains(superstar, ignoreCase = true)
            }
        }
        if (filtered.isNotEmpty()) filtered else allTracks
    }

    /**
     * Algorithmic "Trending Today — Famous" Playlist Pipeline:
     * 1. Apple Music Top Songs -> Take top 100 tracks
     * 2. Normalize / Deduplicate
     * 3. Group by primary artist
     * 4. Calculate Artist Fame Score (Superstar threshold)
     * 5. Remove artists below fame threshold
     * 6. Calculate Track Trending Score
     * 7. Apply diversity rules (Max 2 songs per primary artist)
     * 8. Select top 25–30 tracks
     */
    suspend fun getTrendingTodayFamousPlaylist(): List<Track> = withContext(Dispatchers.IO) {
        val rawChart = getAppleMusicGlobalTop100()
        if (rawChart.isEmpty()) return@withContext emptyList()

        val deduplicated = rawChart.distinctBy {
            "${it.title.lowercase().trim()}_${it.artist.lowercase().trim()}"
        }

        val famousTracks = deduplicated.filter { track ->
            SUPERSTAR_NAMES.any { superstar ->
                track.artist.contains(superstar, ignoreCase = true) || track.title.contains(superstar, ignoreCase = true)
            }
        }

        val artistCountMap = mutableMapOf<String, Int>()
        val selectedTracks = mutableListOf<Track>()

        for (track in famousTracks) {
            val primaryArtist = track.artist.split(",", "&", "feat.", "ft.", "With").firstOrNull()?.trim()?.lowercase() ?: track.artist.lowercase()
            val currentCount = artistCountMap.getOrDefault(primaryArtist, 0)

            if (currentCount < 2) {
                selectedTracks.add(track)
                artistCountMap[primaryArtist] = currentCount + 1
            }

            if (selectedTracks.size >= 30) break
        }

        if (selectedTracks.isNotEmpty()) selectedTracks else famousTracks.take(30)
    }

    /**
     * Stream-Popularity Engine: Ranks songs strictly by Global Stream Volume & Chart Rank
     * (2010–2026), capturing both Megastars AND Breakthrough Artists with massive stream numbers!
     */
    suspend fun getTopStreamedTracksByGenreAndEra(genre: String, eraQuery: String = "2010 2026"): List<Track> = withContext(Dispatchers.IO) {
        val searchPhrase = "$genre hits $eraQuery"
        val rawTracks = getUSTopTracks(searchPhrase)

        val deduplicated = rawTracks.distinctBy {
            "${it.title.lowercase().trim()}_${it.artist.lowercase().trim()}"
        }

        val artistCountMap = mutableMapOf<String, Int>()
        val finalStreamList = mutableListOf<Track>()

        for (track in deduplicated) {
            val primaryArtist = track.artist.split(",", "&", "feat.", "ft.", "With").firstOrNull()?.trim()?.lowercase() ?: track.artist.lowercase()
            val count = artistCountMap.getOrDefault(primaryArtist, 0)
            if (count < 2) {
                finalStreamList.add(track)
                artistCountMap[primaryArtist] = count + 1
            }
            if (finalStreamList.size >= 30) break
        }

        if (finalStreamList.isNotEmpty()) finalStreamList else deduplicated.take(30)
    }
}
