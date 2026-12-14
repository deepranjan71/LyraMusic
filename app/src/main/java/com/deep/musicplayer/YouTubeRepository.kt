package com.deep.musicplayer

import android.os.SystemClock
import android.util.Log
import com.deep.musicplayer.data.innertube.GenreChip
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.InnerTubeShelf
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifyTrackMatcher
import com.deep.musicplayer.ui.player.InnerTubeXResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistExtractor
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale
import java.util.concurrent.TimeUnit

object YouTubeRepository {
    private const val TAG = "YouTubeRepository"

    private var isInitialized = false

    fun init() {
        if (isInitialized) return
        try {
            val safeLoc = try {
                val defaultLoc = Locale.getDefault()
                val lang = defaultLoc.language.ifBlank { "en" }
                val country = defaultLoc.country.ifBlank { "US" }
                Localization(lang, country)
            } catch (e: Exception) {
                Localization("en", "US")
            }
            val safeCountry = ContentCountry("US")
            NewPipe.init(NewPipeDownloaderImpl.getInstance(), safeLoc, safeCountry)
            isInitialized = true
            Log.d(TAG, "NewPipe Extractor Initialized successfully via NewPipeDownloaderImpl")
        } catch (e: Exception) {
            Log.e(TAG, "NewPipe init failed: ${e.message}")
        }
    }

    /**
     * Upscales YouTube / YouTube Music thumbnail URLs to 500x500px Crisp HD resolution.
     */
    fun getHighResThumbnailUrl(url: String): String {
        if (url.isBlank()) return url

        // 1. YouTube Music Thumbnail upscaling (=w120-h120, =w226-h226) -> 500x500px Crisp HD
        var highRes = url
            .replace(Regex("=w\\d+-h\\d+"), "=w500-h500")
            .replace(Regex("=s\\d+"), "=s500")
            .replace(Regex("w\\d+-h\\d+"), "w500-h500")
            .replace("120x120", "500x500")
            .replace("226x226", "500x500")

        // 2. YouTube Video Thumbnail upscaling (hqdefault, mqdefault) -> sddefault (640x480 Crisp HD)
        if (highRes.contains("hqdefault.jpg") || highRes.contains("mqdefault.jpg")) {
            highRes = highRes
                .replace("hqdefault.jpg", "sddefault.jpg")
                .replace("mqdefault.jpg", "sddefault.jpg")
        }

        return highRes
    }

    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        init()
        if (query.isBlank()) return@withContext emptyList()
        Log.d(TAG, "Executing YouTube Music search for query='$query'")
        val tracks = mutableListOf<Track>()
        try {
            val service = ServiceList.YouTube
            val extractor: SearchExtractor = service.getSearchExtractor(query)
            extractor.fetchPage()

            val items = extractor.initialPage.items
            for (item in items) {
                if (item is StreamInfoItem) {
                    val rawUrl = item.url.orEmpty()
                    val id = "yt_" + rawUrl.substringAfter("v=").substringBefore("&")
                    val rawTitle = item.name.orEmpty()
                    val rawArtist = item.uploaderName.orEmpty()
                    val rawThumb = item.thumbnails?.maxByOrNull { it.width * it.height }?.url
                        ?: item.thumbnails?.lastOrNull()?.url
                        ?: item.thumbnails?.firstOrNull()?.url.orEmpty()
                    val thumb = getHighResThumbnailUrl(rawThumb)
                    val duration = item.duration * 1000L
                    val viewCount = item.viewCount.coerceAtLeast(0L)

                    // Clean raw YouTube uploader-formatted junk title using Regex
                    val clean = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

                    if (clean.cleanTitle.isNotBlank() && id.isNotBlank() && id != "yt_") {
                        tracks.add(
                            Track(
                                id = id,
                                title = clean.cleanTitle,
                                artist = clean.cleanArtist,
                                thumbnailUrl = thumb,
                                durationMs = duration,
                                viewCount = viewCount
                            )
                        )
                    }
                }
            }
            Log.d(TAG, "YouTube Music search completed for '$query', found ${tracks.size} items")
        } catch (e: Throwable) {
            Log.e(TAG, "YouTube search error: ${e.message}")
            // Fallback to iTunes Public API if YouTube throws HTML/JSON/NoSuchMethod error
            val fallback = iTunesRepository.getUSTopTracks(query)
            if (fallback.isNotEmpty()) {
                Log.d(TAG, "iTunes fallback returned ${fallback.size} tracks for '$query'")
                return@withContext fallback
            }
        }

        // Popularity & Official Channel Ranking: Official VEVO/Topic channels + View Count Sorting
        tracks.sortedWith(
            compareByDescending<Track> { track ->
                val isTopicOrVevo = track.artist.contains(
                    "VEVO",
                    ignoreCase = true
                ) || track.artist.contains("Official", ignoreCase = true)
                val topicBonus = if (isTopicOrVevo) 1_000_000_000_000L else 0L
                topicBonus + track.viewCount
            }
        )
    }

    /**
     * Searches YouTube for playlists and maps PlaylistInfoItem to Album objects.
     */
    suspend fun searchPlaylists(query: String): List<Album> = withContext(Dispatchers.IO) {
        init()
        if (query.isBlank()) return@withContext emptyList()
        val playlists = mutableListOf<Album>()
        try {
            val service = ServiceList.YouTube
            val extractor: SearchExtractor = service.getSearchExtractor("$query playlist")
            extractor.fetchPage()

            val items = extractor.initialPage.items
            for (item in items) {
                if (item is PlaylistInfoItem) {
                    val rawUrl = item.url.orEmpty()
                    val plId = rawUrl.substringAfter("list=").substringBefore("&")
                    val name = item.name.orEmpty()
                    val uploader = item.uploaderName.orEmpty()
                    val rawThumb = item.thumbnails?.maxByOrNull { it.width * it.height }?.url
                        ?: item.thumbnails?.lastOrNull()?.url
                        ?: item.thumbnails?.firstOrNull()?.url.orEmpty()
                    val thumb = getHighResThumbnailUrl(rawThumb)
                    val streamCount = item.streamCount.coerceAtLeast(0L)

                    if (name.isNotBlank() && plId.isNotBlank()) {
                        val yearMatch = Regex("\\b(19\\d{2}|20\\d{2})\\b").find(name)
                        val yearDisplay = yearMatch?.value ?: if (streamCount > 0) "$streamCount songs" else ""
                        playlists.add(
                            Album(
                                id = "yt_pl_$plId",
                                title = name,
                                artist = uploader.ifBlank { "YouTube Playlist" },
                                coverUrl = thumb,
                                year = yearDisplay
                            )
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "YouTube searchPlaylists error: ${e.message}")
        }
        playlists
    }

    suspend fun getExploreGenres(): List<GenreChip> = withContext(Dispatchers.IO) {
        init()
        InnerTubeEngine.getExploreGenres()
    }

    suspend fun getGenreShelves(chip: GenreChip): List<InnerTubeShelf> = withContext(Dispatchers.IO) {
        init()
        InnerTubeEngine.getGenreShelves(chip)
    }

    /**
     * Fetches InnerTube / YouTube Music curated playlists for New Releases, Charts, Podcasts, and Moods.
     */
    suspend fun fetchInnerTubePlaylists(category: String): List<Album> =
        withContext(Dispatchers.IO) {
            val query = when (category) {
                "New Releases" -> "Today's Global Hits 2025 YouTube Music"
                "Charts" -> "YouTube Music Top 100 Global Charts"
                "Podcasts" -> "YouTube Music Top Podcasts Audio Shows"
                "Moods & Genres" -> "YouTube Music Moods and Genres Playlists"
                else -> "$category YouTube Music"
            }
            val results = searchPlaylists(query)
            if (results.isNotEmpty()) {
                return@withContext results
            }
            MusicRepository.getRealtimeYouTubeCharts()
        }

    suspend fun getPlaylistDetails(playlistId: String): Album? = withContext(Dispatchers.IO) {
        init()
        val cleanId = playlistId.removePrefix("yt_pl_").removePrefix("VL")

        // 1. Primary Engine: InnerTube API JIT Browse
        try {
            val itTracks = InnerTubeEngine.getPlaylistTracks(cleanId)
            if (itTracks.isNotEmpty()) {
                return@withContext Album(
                    id = "yt_pl_$cleanId",
                    title = "YouTube Music Playlist",
                    artist = "YouTube Music",
                    coverUrl = itTracks.first().thumbnailUrl,
                    year = "${itTracks.size} songs",
                    tracks = itTracks
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "InnerTube getPlaylistDetails error for $cleanId: ${e.message}")
        }

        // 2. Secondary Engine: NewPipe Extractor
        val playlistUrl = "https://www.youtube.com/playlist?list=$cleanId"
        val tracks = mutableListOf<Track>()
        try {
            val service = ServiceList.YouTube
            val extractor: PlaylistExtractor = service.getPlaylistExtractor(playlistUrl)
            extractor.fetchPage()

            val title = extractor.name.orEmpty().ifBlank { "YouTube Playlist" }
            val artist = extractor.uploaderName.orEmpty().ifBlank { "YouTube Music" }
            val rawThumb = extractor.thumbnails?.maxByOrNull { it.width * it.height }?.url
                ?: extractor.thumbnails?.lastOrNull()?.url
                ?: extractor.thumbnails?.firstOrNull()?.url.orEmpty()
            var playlistCoverUrl = getHighResThumbnailUrl(rawThumb)

            val items = extractor.initialPage.items
            for (item in items) {
                if (item is StreamInfoItem) {
                    val rawUrl = item.url.orEmpty()
                    val id = "yt_" + rawUrl.substringAfter("v=").substringBefore("&")
                    val rawTitle = item.name.orEmpty()
                    val rawArtist = item.uploaderName.orEmpty()
                    val trackRawThumb = item.thumbnails?.maxByOrNull { it.width * it.height }?.url
                        ?: item.thumbnails?.lastOrNull()?.url
                        ?: item.thumbnails?.firstOrNull()?.url.orEmpty()
                    val trackThumb = getHighResThumbnailUrl(trackRawThumb)
                    val duration = item.duration * 1000L

                    val clean = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

                    if (clean.cleanTitle.isNotBlank() && id.isNotBlank() && id != "yt_") {
                        tracks.add(
                            Track(
                                id = id,
                                title = clean.cleanTitle,
                                artist = clean.cleanArtist,
                                thumbnailUrl = trackThumb,
                                durationMs = duration
                            )
                        )
                    }
                }
            }

            // Fallback: If playlist cover is missing, use the first track's cover
            if (playlistCoverUrl.isBlank() && tracks.isNotEmpty()) {
                playlistCoverUrl = tracks.first().thumbnailUrl
            }

            return@withContext Album(
                id = "yt_pl_$cleanId",
                title = title,
                artist = artist,
                coverUrl = playlistCoverUrl,
                year = "${tracks.size} songs",
                tracks = tracks
            )
        } catch (e: Throwable) {
            Log.e(TAG, "YouTube getPlaylistDetails error for $cleanId: ${e.message}")
        }
        null
    }

    suspend fun getPlaylistTracks(playlistId: String): List<Track> = withContext(Dispatchers.IO) {
        val details = getPlaylistDetails(playlistId)
        details?.tracks ?: emptyList()
    }

    private var resolverInstalled = false

    private fun installResolver() {
        if (resolverInstalled) return
        resolverInstalled = true

        val sources = buildList {
            for (client in listOf("ANDROID_MUSIC", "VISIONOS", "IOS", "ANDROID_VR", "WEB_REMIX", "ANDROID_TESTSUITE", "ANDROID", "TVHTML5_SIMPLY_EMBEDDED_PLAYER")) {
                add(StreamSource(name = client.lowercase(), timeoutMs = 2_500L) { id ->
                    InnerTubeEngine.resolveStreamUrl(id, client)
                })
            }
            add(
                StreamSource(
                    name = "piped",
                    timeoutMs = 4_000L
                ) { id -> resolveWithPiped(id) })
            add(
                StreamSource(
                    name = "newpipe",
                    timeoutMs = 10_000L
                ) { id -> resolveWithNewPipe(id) })
        }
        StreamResolver.install(
            StreamResolver(
                CoroutineScope(SupervisorJob() + Dispatchers.IO),
                sources
            )
        )
    }

    fun resolveWithPiped(cleanId: String): ResolvedStream? {
        val instances = listOf(
            "https://pipedapi.kavin.rocks",
            "https://api.piped.private.coffee",
            "https://pipedapi.mha.fi",
            "https://piped-api.garudalinux.org"
        )
        for (instance in instances) {
            try {
                val request = Request.Builder()
                    .url("$instance/streams/$cleanId")
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .build()
                val response = OkHttpClient.Builder()
                    .connectTimeout(3, TimeUnit.SECONDS)
                    .readTimeout(3, TimeUnit.SECONDS)
                    .build()
                    .newCall(request).execute()
                response.use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            val json = JSONObject(body)
                            val audioStreams = json.optJSONArray("audioStreams")
                            if (audioStreams != null && audioStreams.length() > 0) {
                                var bestUrl: String? = null
                                var bestMime: String? = null
                                var maxBitrate = -1
                                for (i in 0 until audioStreams.length()) {
                                    val streamObj = audioStreams.getJSONObject(i)
                                    val url = streamObj.optString("url")
                                    val bitrate = streamObj.optInt("bitrate", 0)
                                    val mime = streamObj.optString("mimeType")
                                    if (url.isNotBlank() && bitrate > maxBitrate) {
                                        maxBitrate = bitrate
                                        bestUrl = url
                                        bestMime = mime
                                    }
                                }
                                if (bestUrl != null) {
                                    return ResolvedStream(
                                        url = bestUrl,
                                        clientName = "piped",
                                        headers = mapOf("User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"),
                                        expiresAtMs = 0L,
                                        label = bestMime?.substringBefore(";")
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (e: Throwable) {
                // Try next Piped instance
            }
        }
        return null
    }

    fun resolveWithNewPipe(cleanId: String): ResolvedStream? {
        try {
            val service = ServiceList.YouTube
            val extractor: StreamExtractor =
                service.getStreamExtractor("https://www.youtube.com/watch?v=$cleanId")
            extractor.fetchPage()

            val audioStreams: List<AudioStream> = extractor.audioStreams
            if (audioStreams.isNullOrEmpty()) return null

            val qualitySetting = SettingsManager.preferredQuality
            val chosen = when {
                qualitySetting.startsWith("Fast Seeking") ->
                    audioStreams.filter {
                        it.format == MediaFormat.M4A || it.format?.name.equals(
                            "M4A",
                            ignoreCase = true
                        ) || it.content.contains(".m4a")
                    }
                        .maxByOrNull { it.averageBitrate }
                        ?: audioStreams.maxByOrNull { it.averageBitrate }

                qualitySetting.startsWith("Data Saver") || qualitySetting.contains("96") ->
                    audioStreams.minByOrNull { it.averageBitrate }

                else -> audioStreams.maxByOrNull { it.averageBitrate }
            } ?: return null

            val isM4a = chosen.format == MediaFormat.M4A || chosen.format?.name.equals(
                "M4A",
                ignoreCase = true
            ) || chosen.content.contains(".m4a")
            return ResolvedStream(
                url = chosen.content,
                clientName = "newpipe",
                label = if (isM4a) "AAC" else "Opus"
            )
        } catch (e: Throwable) {
            Log.e(TAG, "NewPipe resolveStream error for $cleanId: ${e.message}")
            return null
        }
    }

    private suspend fun fetchSpotifyTrackMetadata(spotifyId: String): Track? = withContext(Dispatchers.IO) {
        val cleanId = spotifyId.removePrefix("spotify_").removePrefix("yt_").removePrefix("ytid://")
        try {
            val request = Request.Builder()
                .url("https://open.spotify.com/oembed?url=https://open.spotify.com/track/$cleanId")
                .addHeader("User-Agent", SpotifyAuthManager.USER_AGENT)
                .build()
            SpotifyAuthManager.sharedClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isNotBlank()) {
                    val json = JSONObject(body)
                    val title = json.optString("title")
                    val artist = json.optString("author_name")
                    val thumbnailUrl = json.optString("thumbnail_url")
                    if (title.isNotBlank()) {
                        return@withContext Track(
                            id = "spotify_$cleanId",
                            title = title,
                            artist = artist.ifBlank { "Unknown Artist" },
                            thumbnailUrl = thumbnailUrl
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Spotify OEmbed metadata fetch failed for $cleanId: ${e.message}")
        }
        null
    }

    suspend fun resolveStream(videoId: String): String? =
        resolveStreamDetails(videoId)?.url

    suspend fun resolveStreamDetails(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        init()
        installResolver()
        val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")

        if (cleanId.startsWith("spotify_")) {
            val track = QueueManager.currentQueue.find { it.id == cleanId }
                ?: (if (QueueManager.currentTrack?.id == cleanId) QueueManager.currentTrack else null)
                ?: fetchSpotifyTrackMetadata(cleanId)

            if (track != null) {
                val matched = SpotifyTrackMatcher.resolvePlayableTrack(track)
                if (matched != null && matched.id != cleanId) {
                    Log.d(TAG, "Resolved Spotify track '$cleanId' ('${track.title}') to YT stream '${matched.id}'")
                    return@withContext resolveStreamDetails(matched.id)
                }
            }
            Log.e(TAG, "Failed to match Spotify track '$cleanId' to playable stream")
            return@withContext null
        }

        val id = cleanId
        val resolver = StreamResolver.getDefault()

        // 1. Instant Cache Peek (0ms)
        resolver.peek(id)?.let { cached ->
            Log.d(TAG, "resolveStream $id via ${cached.clientName} in 0ms (cached=true)")
            PlaybackQualityManager.currentBitrateText = cached.label ?: "Opus 256k (${cached.clientName})"
            return@withContext cached
        }

        val started = SystemClock.elapsedRealtime()

        // 2. Fast Parallel Resolver
        var stream = resolver.get(id)

        // 3. Fallback: If direct stream resolution failed (e.g. video unavailable, deleted, or geo-blocked), search for alternative upload
        if (stream == null || stream.url.isBlank()) {
            val fullId = if (videoId.startsWith("yt_") || videoId.startsWith("ytid://")) videoId else "yt_$id"
            val track = QueueManager.currentQueue.find { it.id == id || it.id == fullId || it.id.endsWith(id) }
                ?: (if (QueueManager.currentTrack?.id == id || QueueManager.currentTrack?.id == fullId || QueueManager.currentTrack?.id?.endsWith(id) == true) QueueManager.currentTrack else null)

            if (track != null && track.title.isNotBlank()) {
                Log.w(TAG, "Stream resolution failed for video $id, searching alternative video candidate for '${track.artist} - ${track.title}'")
                try {
                    val searchResults = search("${track.title} ${track.artist}")
                    val altTrack = searchResults.firstOrNull { alt ->
                        val altCleanId = alt.id.removePrefix("yt_").removePrefix("ytid://")
                        altCleanId != id
                    }
                    if (altTrack != null) {
                        val altId = altTrack.id.removePrefix("yt_").removePrefix("ytid://")
                        Log.d(TAG, "Found alternative video candidate $altId for original video $id")
                        stream = resolver.get(altId)
                        if (stream != null && stream.url.isNotBlank()) {
                            Log.i(TAG, "Successfully resolved stream via alternative video $altId for '${track.title}'")
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Search fallback for $id failed: ${e.message}")
                }
            }
        }

        Log.d(
            TAG,
            "resolveStream $id via ${stream?.clientName} in ${SystemClock.elapsedRealtime() - started}ms"
        )
        if (stream == null || stream.url.isBlank()) return@withContext null

        PlaybackQualityManager.currentBitrateText =
            stream.label ?: "Opus 256k (${stream.clientName})"
        stream
    }

    fun prefetchStream(videoId: String) {
        init()
        installResolver()
        val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")
        if (cleanId.startsWith("spotify_")) {
            val track = QueueManager.currentQueue.find { it.id == cleanId }
                ?: (if (QueueManager.currentTrack?.id == cleanId) QueueManager.currentTrack else null)
            if (track != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    val matched = SpotifyTrackMatcher.resolvePlayableTrack(track)
                    if (matched != null && matched.id != cleanId) {
                        prefetchStream(matched.id)
                    }
                }
            }
            return
        }
        StreamResolver.getDefault().prefetch(cleanId)
    }

    fun invalidateStream(videoId: String) {
        installResolver()
        val cleanId = videoId.removePrefix("yt_").removePrefix("ytid://")
        if (cleanId.startsWith("spotify_")) {
            val matched = SpotifyTrackMatcher.getResolvedTrack(cleanId)
            if (matched != null) {
                StreamResolver.getDefault().invalidate(matched.id.removePrefix("yt_").removePrefix("ytid://"))
            }
            SpotifyTrackMatcher.invalidate(cleanId)
            return
        }
        StreamResolver.getDefault().invalidate(cleanId)
    }

    fun resolveVideoWithNewPipe(cleanId: String, maxHeight: Int = 1080): InnerTubeXResolver.VideoStream? {
        init()
        return try {
            val extractor = ServiceList.YouTube
                .getStreamExtractor("https://www.youtube.com/watch?v=$cleanId")
            extractor.fetchPage()

            val all = (extractor.videoOnlyStreams.orEmpty() + extractor.videoStreams.orEmpty())
                .filter { it.content.isNotBlank() && it.height > 0 }
            if (all.isEmpty()) return null

            val pool = all.filter { it.format == MediaFormat.MPEG_4 }.ifEmpty { all }
            val chosen = pool.filter { it.height <= maxHeight }.maxByOrNull { it.height }
                ?: pool.minByOrNull { it.height }
                ?: return null

            val aspect = if (chosen.width > 0 && chosen.height > 0) {
                chosen.width.toFloat() / chosen.height
            } else 16f / 9f

            Log.d(TAG, "NewPipe video for $cleanId: ${chosen.width}x${chosen.height} ${chosen.format}")
            InnerTubeXResolver.VideoStream(
                url = chosen.content,
                aspect = aspect,
                heights = pool.map { it.height }.distinct().sorted(),
                height = chosen.height,
                profileId = "newpipe",
                headers = emptyMap()
            )
        } catch (e: Throwable) {
            Log.e(TAG, "NewPipe video resolve error for $cleanId: ${e.message}")
            null
        }
    }

    suspend fun searchAndResolve(query: String): String? = withContext(Dispatchers.IO) {
        val searchResults = search(query)
        val firstTrack = searchResults.firstOrNull() ?: return@withContext null
        resolveStream(firstTrack.id)
    }
}
