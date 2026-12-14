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
