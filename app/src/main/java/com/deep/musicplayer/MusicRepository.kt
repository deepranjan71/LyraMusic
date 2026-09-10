package com.deep.musicplayer

import android.util.Base64
import android.util.Log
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
        val url = "https://www.jiosaavn.com/api.php?__call=content.getTrending&api_version=4&_format=json&_marker=0&ctx=android"
        val tracks = fetchTracksFromApi(url, "trending").toMutableList()

        // Rotating topics for dynamic freshness on every launch
        val rotatingQueries = listOf(
            "Latest Hits 2025",
            "Top Hindi Songs 2025",
            "Global Pop Hits",
            "Punjabi Top 20",
            "Romantic Songs 2025",
            "LoFi Chill Beats",
            "Party Dance Hits",
            "Arijit Singh Hits",
            "Trending English 2025",
            "Bollywood Romance"
        )
        val selectedQuery = rotatingQueries.random()
        val freshResults = search(selectedQuery)

        // Combine trending tracks with fresh query results & shuffle
        val combined = (tracks + freshResults).distinctBy { it.id }.shuffled()
        if (combined.isNotEmpty()) return@withContext combined.take(25)

        // Fallback
        val fallback = search("Top Hits 2025")
        if (fallback.isNotEmpty()) fallback else search("Arijit Singh Hits")
    }

    // 2. Featured Albums & Top Playlists for Home Carousel
    suspend fun getFeaturedAlbums(): List<Album> = withContext(Dispatchers.IO) {
        val url = "https://www.jiosaavn.com/api.php?__call=content.getFeaturedPlaylists&fetch_from_serialized_files=true&p=1&n=20&_format=json&_marker=0&ctx=android"
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept", "application/json, text/plain, */*")
            .build()

        val albums = mutableListOf<Album>()
        try {
            val response = client.newCall(request).execute()
            val raw: String = response.body?.string().orEmpty()
            val cleanJson = cleanApiResponse(raw)
            if (cleanJson.isNotBlank()) {
                val json = JSONObject(cleanJson)
                val list = json.optJSONArray("data")
                    ?: json.optJSONArray("list")
                    ?: json.optJSONArray("playlists")
                    ?: JSONArray()

                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    val id = item.optString("id").ifBlank { item.optString("listid") }
                    val title = cleanText(item.optString("title").ifBlank { item.optString("name") })
                    val subtitle = cleanText(item.optString("subtitle").ifBlank { item.optString("header_desc") })
                    val image = cleanImageUrl(item.optString("image"))

                    if (id.isNotBlank() && title.isNotBlank()) {
                        albums.add(
                            Album(
                                id = id,
                                title = title,
                                artist = subtitle.ifBlank { "Various Artists" },
                                coverUrl = image,
                                year = item.optString("year")
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "getFeaturedAlbums error: ${e.message}")
        }

        if (albums.isNotEmpty()) {
            return@withContext albums.shuffled()
        }
        emptyList()
    }

    // 3. Search Tracks
    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encodedQuery = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.toString())
        val url = "https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&api_version=4&p=1&n=25&q=$encodedQuery&ctx=android"
        fetchTracksFromApi(url, "results")
    }

    // 3b. Ultra-Fast Parallel Multi-Category Search (Tracks + Albums + Playlists)
    suspend fun searchRich(query: String): RichSearchResult = coroutineScope {
        if (query.isBlank()) return@coroutineScope RichSearchResult()
        val encodedQuery = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.toString())

        val tracksUrl = "https://www.jiosaavn.com/api.php?__call=search.getResults&_format=json&_marker=0&api_version=4&p=1&n=20&q=$encodedQuery&ctx=android"
        val albumsUrl = "https://www.jiosaavn.com/api.php?__call=search.getAlbumResults&_format=json&_marker=0&api_version=4&p=1&n=10&q=$encodedQuery&ctx=android"
        val playlistsUrl = "https://www.jiosaavn.com/api.php?__call=search.getPlaylistResults&_format=json&_marker=0&api_version=4&p=1&n=10&q=$encodedQuery&ctx=android"

        val tracksDeferred = async(Dispatchers.IO) { fetchTracksFromApi(tracksUrl, "results") }
        val albumsDeferred = async(Dispatchers.IO) { fetchAlbumsFromApi(albumsUrl) }
        val playlistsDeferred = async(Dispatchers.IO) { fetchAlbumsFromApi(playlistsUrl) }

        val tracks = tracksDeferred.await()
        val albums = albumsDeferred.await()
        val playlists = playlistsDeferred.await()

        RichSearchResult(tracks, albums, playlists)
    }

    // 3c. Get Full Artist Catalog (Top Songs + ALL Albums & Singles + Biography)
    suspend fun getArtistCatalog(artistName: String): ArtistCatalog = coroutineScope {
        if (artistName.isBlank()) return@coroutineScope ArtistCatalog()
        val encoded = URLEncoder.encode(artistName.trim(), StandardCharsets.UTF_8.toString())

        val searchArtistUrl = "https://www.jiosaavn.com/api.php?__call=search.getArtistResults&_format=json&_marker=0&api_version=4&p=1&n=1&q=$encoded&ctx=android"
        val albumsSearchUrl = "https://www.jiosaavn.com/api.php?__call=search.getAlbumResults&_format=json&_marker=0&api_version=4&p=1&n=20&q=$encoded&ctx=android"

        val searchArtistDeferred = async(Dispatchers.IO) { fetchArtistInfo(searchArtistUrl) }
        val albumsDeferred = async(Dispatchers.IO) { fetchAlbumsFromApi(albumsSearchUrl) }

        val (artistId, initialBio) = searchArtistDeferred.await()
        var bioText = initialBio

        val queryParam = if (artistId.isNotBlank()) "artistId=$artistId" else "artist_name=$encoded"
        val pageUrl = "https://www.jiosaavn.com/api.php?__call=artist.getArtistPageDetails&_format=json&_marker=0&api_version=4&ctx=android&$queryParam"

        val pageDeferred = async(Dispatchers.IO) { fetchArtistPageDetails(pageUrl, artistName) }
        val (topSongs, pageAlbums, similarArtists, pageBio) = pageDeferred.await()
        val searchedAlbums = albumsDeferred.await()

        if (bioText.isBlank()) bioText = pageBio

        val combinedAlbums = (pageAlbums + searchedAlbums).distinctBy { it.id }
        val finalSongs = if (topSongs.isNotEmpty()) topSongs else search(artistName)

        ArtistCatalog(finalSongs.distinctBy { it.id }, combinedAlbums, similarArtists.distinctBy { it.id }, bioText)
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
                        if (image.isBlank()) {
                            val cleanName = name.replace(" ", "_")
                            image = "https://c.saavncdn.com/artists/${cleanName}_500x500.jpg"
                        }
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

    // 4. Resolve Playable Audio URL
    suspend fun resolveStream(songId: String): String? = withContext(Dispatchers.IO) {
        val detailsUrl = "https://www.jiosaavn.com/api.php?__call=song.getDetails&cc=in&_marker=0&_format=json&pids=$songId&ctx=android&api_version=4"
        val request = Request.Builder()
            .url(detailsUrl)
            .addHeader("User-Agent", USER_AGENT)
            .addHeader("Accept", "application/json, text/plain, */*")
            .build()

        try {
            val response = client.newCall(request).execute()
            val raw: String = response.body?.string().orEmpty()
            val cleanJson = cleanApiResponse(raw)
            if (cleanJson.isBlank()) {
                Log.w(TAG, "Empty JSON response for songId: $songId, delegating to JioSaavnService")
                return@withContext JioSaavnService.resolveStreamUrl(songId)
            }

            val json = JSONObject(cleanJson)

            // Look up directly by ID, or check "songs" array, or extract first object
            var songObj: JSONObject? = if (json.has(songId)) {
                json.optJSONObject(songId)
            } else if (json.has("songs")) {
                val arr = json.optJSONArray("songs")
                if (arr != null && arr.length() > 0) arr.getJSONObject(0) else null
            } else null

            if (songObj == null) {
                val keys = json.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val candidate = json.optJSONObject(k)
                    if (candidate != null && (candidate.has("more_info") || candidate.has("encrypted_media_url"))) {
                        songObj = candidate
                        break
                    }
                }
            }

            if (songObj == null) {
                Log.w(TAG, "Could not find song object in payload, delegating to JioSaavnService")
                return@withContext JioSaavnService.resolveStreamUrl(songId)
            }

            val moreInfo = songObj.optJSONObject("more_info")

            // 1. Primary encrypted media URL (check root first, then inside more_info)
            var encryptedUrl = songObj.optString("encrypted_media_url").trim()
            if (encryptedUrl.isBlank() && moreInfo != null) {
                encryptedUrl = moreInfo.optString("encrypted_media_url").trim()
            }

            if (encryptedUrl.isNotBlank()) {
                val decrypted = decryptMediaUrl(encryptedUrl)
                if (!decrypted.isNullOrBlank() && decrypted.startsWith("http")) {
                    val streamUrl: String = decrypted
                        .replace("http://", "https://")
                        .replace("_96.mp4", "_320.mp4")
                        .replace("_160.mp4", "_320.mp4")
                        .replace("_96.aac", "_320.aac")
                        .replace("_160.aac", "_320.aac")
                        .replace("_96", "_320")
                        .replace("_160", "_320")
                    Log.d(TAG, "Resolved 320kbps stream: $streamUrl")
                    return@withContext streamUrl
                }
            }

            // 2. Fallback to media preview URL
            var previewUrl = songObj.optString("media_preview_url").trim()
            if (previewUrl.isBlank() && moreInfo != null) {
                previewUrl = moreInfo.optString("media_preview_url").trim()
            }

            if (previewUrl.isNotBlank()) {
                val fallbackStream: String = previewUrl
                    .replace("http://", "https://")
                    .replace("preview.saavncdn.com", "aac.saavncdn.com")
                    .replace("_96_p.mp4", "_320.mp4")
                Log.d(TAG, "Resolved fallback preview stream: $fallbackStream")
                return@withContext fallbackStream
            }
        } catch (e: Exception) {
            Log.e(TAG, "resolveStream failed for $songId: ${e.message}")
        }
        JioSaavnService.resolveStreamUrl(songId)
    }

    // Resolve stream with Hybrid / Selected Audio Source Preference
    suspend fun resolveStreamForTrack(track: Track): String? = withContext(Dispatchers.IO) {
        val mode = SettingsManager.preferredSource

        // Mode 1: YouTube Music Only
        if (mode == "YouTube Music Only" || track.id.startsWith("yt_")) {
            if (track.id.startsWith("yt_")) {
                val ytStream = YouTubeRepository.resolveStream(track.id)
                if (!ytStream.isNullOrEmpty()) return@withContext ytStream
            }
            val query = "${track.title} ${track.artist}".trim()
            return@withContext YouTubeRepository.searchAndResolve(query)
        }

        // Mode 2: JioSaavn 320kbps Only
        if (mode == "JioSaavn 320kbps Only") {
            var streamUrl = resolveStream(track.id)
            if (!streamUrl.isNullOrEmpty()) return@withContext streamUrl
            val query = "${track.title} ${track.artist}".trim()
            val results = search(query)
            if (results.isNotEmpty()) {
                return@withContext resolveStream(results.first().id)
            }
            return@withContext null
        }

        // Mode 3: Auto Hybrid (JioSaavn 320kbps primary + YouTube Music Fallback)
        var streamUrl = resolveStream(track.id)
        if (!streamUrl.isNullOrEmpty()) return@withContext streamUrl

        if (track.title.isNotBlank()) {
            val query = "${track.title} ${track.artist}".trim()
            val results = search(query)
            if (results.isNotEmpty()) {
                val matchedTrack = results.first()
                streamUrl = resolveStream(matchedTrack.id)
                if (!streamUrl.isNullOrEmpty()) {
                    Log.d(TAG, "Matched external track '${track.title}' to JioSaavn ID: ${matchedTrack.id}")
                    return@withContext streamUrl
                }
            }

            Log.d(TAG, "Attempting YouTube Music fallback stream for: $query")
            val ytFallback = YouTubeRepository.searchAndResolve(query)
            if (!ytFallback.isNullOrEmpty()) return@withContext ytFallback
        }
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
    suspend fun getAlbumDetails(albumId: String): List<Track> = withContext(Dispatchers.IO) {
        // Try album details first (albumid)
        val albumUrl = "https://www.jiosaavn.com/api.php?__call=content.getAlbumDetails&_format=json&cc=in&_marker=0&albumid=$albumId&ctx=android&api_version=4"
        var tracks = fetchTracksFromApi(albumUrl, "list")
        if (tracks.isNotEmpty()) return@withContext tracks

        // Try playlist details (playlist.getDetails with listid)
        val playlistUrl = "https://www.jiosaavn.com/api.php?__call=playlist.getDetails&_format=json&cc=in&_marker=0&listid=$albumId&ctx=android&api_version=4"
        tracks = fetchTracksFromApi(playlistUrl, "list")
        if (tracks.isNotEmpty()) return@withContext tracks

        // Try content.getPlaylistDetails with listid
        val contentPlaylistUrl = "https://www.jiosaavn.com/api.php?__call=content.getPlaylistDetails&_format=json&cc=in&_marker=0&listid=$albumId&ctx=android&api_version=4"
        tracks = fetchTracksFromApi(contentPlaylistUrl, "list")
        if (tracks.isNotEmpty()) return@withContext tracks

        emptyList()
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