package com.deep.musicplayer.data.innertube

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.ContentSanitizer
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.RecentlyPlayedManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.YouTubeRepository
import com.deep.musicplayer.data.recap.RecapRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Year
import java.util.TreeMap

object HomeCache {
    private const val TAG = "HomeCache"
    private const val MAX_AGE_MS = 30 * 60 * 1000L
    private const val FILE_NAME = "home_cache_v2.json"
    private fun currentYear(): Int = runCatching { Year.now().value }.getOrDefault(2026)

    // Official YouTube Charts Top 100 Songs playlist IDs
    private const val GLOBAL_TOP_100_SONGS_ID = "VLPL4fGSI1pDJn6puJdseH2Rt9sMvt9E2M4i"
    private const val INDIA_TOP_100_SONGS_ID = "VLPL4fGSI1pDJn4pTWyM3t61lOyZ6_4jcNOw"
    private const val US_TOP_100_SONGS_ID = "VLPL4fGSI1pDJn6O1LS0XSdF3RyO0Rq_LDeI"
    private const val UK_TOP_100_SONGS_ID = "VLPL4fGSI1pDJn6_f5P3MnzXg9l3GDfnSlXa"

    private val LABEL_CHANNEL_BLOCKLIST = setOf(
        "unknown artist", "various artists", "youtube music", "youtube charts",
        "t-series", "sony music india", "zee music company", "saregama music",
        "yrf", "tips official", "speed records", "desimusicfactory", "vevo"
    )

    private val REQUESTED_GENRES = listOf(
        "Chill", "Commute", "Energize", "Feel Good", "Pop",
        "Hip Hop", "K-Pop", "Hindi", "R&B", "Today's Hits"
    )

    // Official YouTube Charts browse targets
    val DYNAMIC_CHART_BROWSE_IDS = listOf(
        "FEmusic_charts",
        "FEmusic_new_releases",
        GLOBAL_TOP_100_SONGS_ID,
        INDIA_TOP_100_SONGS_ID,
        US_TOP_100_SONGS_ID,
        UK_TOP_100_SONGS_ID
    )

    private val fallbackShelves = listOf(
        InnerTubeShelf(
            title = "Quick Picks",
            tracks = listOf(
                Track("yt_4NRXx6U8ABQ", "Blinding Lights", "The Weeknd", "https://i.ytimg.com/vi/4NRXx6U8ABQ/sddefault.jpg", 200000L),
                Track("yt_JGwWNGJdvx8", "Shape of You", "Ed Sheeran", "https://i.ytimg.com/vi/JGwWNGJdvx8/sddefault.jpg", 230000L)
            )
        )
    )

    // ---- Compose state: any composable reading these recomposes when they change ----
    var homeShelves by mutableStateOf<List<InnerTubeShelf>>(emptyList())
        private set
    var genreSections by mutableStateOf<Map<String, List<GenreChip>>>(emptyMap())
        private set
    var topArtists by mutableStateOf<List<ArtistResult>>(emptyList())
        private set
    var speedDialTracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var trendingSongsTracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var globalTopSongsTracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set

    @Volatile private var loadedAtMs = 0L
    @Volatile private var loadedRegion: String? = null
    @Volatile private var gotFreshData = false
    @Volatile private var genresLoaded = false
    @Volatile private var artistsLoaded = false
    private var restored = false
    private var file: File? = null

    private val mutex = Mutex()
    private val lock = Any()
    private var publishJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Shelf "slots" keep the home order stable no matter which request finishes first:
    // 0 = charts, 1 = home feed, 10.. = requested genres, 100.. = random featured genres
    private val slots = TreeMap<Int, List<InnerTubeShelf>>()

    val isLoaded: Boolean get() = homeShelves.isNotEmpty()
    fun isStale(): Boolean = System.currentTimeMillis() - loadedAtMs > MAX_AGE_MS

    /** Call once from Application.onCreate. */
    fun init(context: Context) {
        file = File(context.applicationContext.filesDir, FILE_NAME)
    }

    /**
     * Restores the disk cache (instant UI). On cold start with existing cache, skips
     * immediate network refresh to guarantee 0 startup lag.
     */
    suspend fun load(force: Boolean = false, isColdStart: Boolean = false) {
        mutex.withLock {
            if (!restored) {
                restored = true
                withContext(Dispatchers.IO) { safe { restoreFromDisk() } }
            }
            val region = SettingsManager.contentRegion
            val regionChanged = loadedRegion != null && loadedRegion != region
            val hasCachedHome = trendingSongsTracks.isNotEmpty() || globalTopSongsTracks.isNotEmpty() || homeShelves.isNotEmpty()
            if (isColdStart && !regionChanged && hasCachedHome) return@withLock
            if (!force && !regionChanged && !isStale() && hasCachedHome) return@withLock

            if (force || regionChanged) {
                genresLoaded = false
                artistsLoaded = false
            }

            isLoading = true
            gotFreshData = false
            try {
                val regionalTopSongsId = when (region.uppercase()) {
                    "IN" -> INDIA_TOP_100_SONGS_ID
                    "US" -> US_TOP_100_SONGS_ID
                    "GB", "UK" -> UK_TOP_100_SONGS_ID
                    else -> null
                }

                withContext(Dispatchers.IO) {
                    // Phase 1: Local Speed Dial (instant)
                    safe { loadSpeedDial() }

                    // Phase 2: Official YouTube Charts (Regional Top 100 + Global Top 100 + live FEmusic_charts)
                    coroutineScope {
                        val chartsJob = launch { safe { streamInto(0, "FEmusic_charts") } }
                        val regionalJob = launch {
                            if (regionalTopSongsId != null) {
                                safe {
                                    val tracks = withTimeoutOrNull(9000L) {
                                        InnerTubeEngine.getPlaylistTracks(regionalTopSongsId)
                                    }.orEmpty()
                                    val clean = ContentSanitizer.filterSafeTracks(tracks).distinctBy { it.id }.take(50)
                                    if (clean.isNotEmpty()) {
                                        gotFreshData = true
                                        withContext(Dispatchers.Main) { trendingSongsTracks = clean }
                                    }
                                }
                            }
                        }
                        val globalJob = launch {
                            safe {
                                val tracks = withTimeoutOrNull(9000L) {
                                    InnerTubeEngine.getPlaylistTracks(GLOBAL_TOP_100_SONGS_ID)
                                }.orEmpty()
                                val clean = ContentSanitizer.filterSafeTracks(tracks).distinctBy { it.id }.take(50)
                                if (clean.isNotEmpty()) {
                                    gotFreshData = true
                                    withContext(Dispatchers.Main) {
                                        globalTopSongsTracks = clean
                                        if (trendingSongsTracks.isEmpty() && regionalTopSongsId == null) {
                                            trendingSongsTracks = clean
                                        }
                                    }
                                }
                            }
                        }
                        chartsJob.join(); regionalJob.join(); globalJob.join()
                    }

                    // Phase 3: Popular Artists derived directly from official chart rankings
                    safe { loadArtistsOnDemand(force = force || regionChanged) }
                }
                if (gotFreshData) {
                    loadedAtMs = System.currentTimeMillis()
                    loadedRegion = region
                }
                withContext(Dispatchers.IO) { safe { saveToDisk() } }
            } finally {
                publishJob?.cancel()
                val finalAll = synchronized(lock) { slots.values.flatten().distinctBy { it.title } }
                if (finalAll.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        homeShelves = finalAll
                    }
                } else if (homeShelves.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        homeShelves = fallbackShelves
                    }
                }
                withContext(Dispatchers.Main) {
                    isLoading = false
                }
            }
        }
    }

    // ---------------- loaders ----------------

    // New public method for refresh-only (e.g., pull-to-refresh)
    suspend fun refresh() {
        load(force = true, isColdStart = false)
    }

    private suspend fun loadSpeedDial() {
        val decay: List<Track> = try {
            RecapRepository.getExponentialDecaySpeedDialTracks(limit = 26)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        val combined = (decay + RecentlyPlayedManager.recentlyPlayedTracks.toList() + LikedSongsManager.likedTracks.value.toList())
            .filter { ContentSanitizer.isSafeTrack(it) }
            .distinctBy { it.id }
        if (combined.isNotEmpty()) speedDialTracks = combined.take(26)
    }

    // Lazy loader for genres – called when user scrolls to genre section
    suspend fun loadGenresOnDemand(force: Boolean = false) {
        if (!force && genresLoaded) return

        val sections = withTimeoutOrNull(6000L) { InnerTubeEngine.getMoodsAndGenres() } ?: return
        if (sections.isNotEmpty()) {
            genresLoaded = true
            withContext(Dispatchers.Main) { genreSections = sections }
        }
    }

    // Resolves the most-charted popular artists from official regional + global charts
    suspend fun loadArtistsOnDemand(force: Boolean = false) {
        if (!force && artistsLoaded && topArtists.isNotEmpty()) return

        val chartPool = (trendingSongsTracks.take(40) + globalTopSongsTracks.take(40))
            .ifEmpty { homeShelves.flatMap { it.tracks } }

        val rankedNames = chartPool
            .map { extractPrimaryArtist(it.artist) }
            .filter { name ->
                name.length >= 2 && name.lowercase() !in LABEL_CHANNEL_BLOCKLIST
            }
            .groupingBy { it.lowercase() }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { entry ->
                chartPool
                    .map { extractPrimaryArtist(it.artist) }
                    .firstOrNull { it.equals(entry.key, ignoreCase = true) }
                    ?: entry.key
            }
            .distinctBy { it.lowercase() }
            .take(10)

        if (rankedNames.isEmpty()) return

        val found = arrayOfNulls<ArtistResult>(rankedNames.size)
        val gate = Semaphore(3)
        coroutineScope {
            rankedNames.forEachIndexed { i, name ->
                launch {
                    safe {
                        val artist = gate.withPermit {
                            withTimeoutOrNull(6000L) { InnerTubeEngine.searchArtists(name).firstOrNull() }
                        }
                        if (artist != null) {
                            val snapshot = synchronized(lock) {
                                found[i] = artist
                                found.filterNotNull().distinctBy { it.browseId }
                            }
                            withContext(Dispatchers.Main) {
                                topArtists = snapshot
                                artistsLoaded = true
                                gotFreshData = true
                            }
                        }
                    }
                }
            }
        }
    }

    private fun extractPrimaryArtist(raw: String): String =
        raw.split(", ", " & ", " feat.", " ft.", " x ", " X ")
            .first()
            .removeSuffix(" - Topic")
            .trim()

    /** Publishes page by page on a first load; on a refresh it swaps the slot once at the end (no flicker). */
    private suspend fun streamInto(slot: Int, browseId: String) {
        val progressive = synchronized(lock) { slots[slot].isNullOrEmpty() }
        val acc = mutableListOf<InnerTubeShelf>()
        InnerTubeEngine.streamShelves(browseId) { page ->
            acc += page
            if (progressive) publishSlot(slot, acc.toList())
        }
        if (!progressive && acc.isNotEmpty()) publishSlot(slot, acc.toList())
    }

    private suspend fun fetchTrendingPlaylistsSlot(slot: Int, title: String, query: String) {
        val albums = withTimeoutOrNull(8000L) { YouTubeRepository.searchPlaylists(query) } ?: emptyList()
        if (albums.isNotEmpty()) {
            val tiles = albums.shuffled().take(12).map { alb ->
                PlaylistTile(
                    title = alb.title,
                    subtitle = alb.artist,
                    browseId = alb.id,
                    thumbnailUrl = alb.coverUrl
                )
            }
            publishSlot(slot, listOf(InnerTubeShelf(title = title, tracks = emptyList(), playlists = tiles)))
        }
    }

    /** Fresh trending-playlists fetcher used by MusicRepository.getTrendingYouTubePlaylists. */
    suspend fun fetchTrendingPlaylistsForCategory(categoryTitle: String, query: String): List<PlaylistTile> {
        val year = currentYear()
        val categoryMap = mapOf(
            "New Releases" to listOf(
                "Today's Global Hits $year YouTube Music",
                "Today's Global Hits ${year - 1} YouTube Music",
                "Today's New Music $year YouTube Music",
                "New Music Daily YouTube Music"
            ),
            "Trending" to listOf(
                "Today's Global Hits $year YouTube Music",
                "Today's Top Hits $year YouTube Music",
                "Top Searched Today YouTube Music",
                "Most Popular This Week $year YouTube Music",
                "Trending Now YouTube Music $year"
            )
        )
        val pool = categoryMap[categoryTitle] ?: categoryMap["Trending"] ?: listOf(query)
        return withTimeoutOrNull(8000L) { YouTubeRepository.searchPlaylists(pool.random()) }
            ?.take(12)
            ?.distinctBy { it.id }
            ?.map { album ->
                PlaylistTile(
                    title = album.title,
                    subtitle = album.artist,
                    browseId = album.id,
                    thumbnailUrl = album.coverUrl
                )
            }
            ?: emptyList()
    }

    private suspend fun fetchGenreSlot(slot: Int, chip: GenreChip) {
        val shelf = withTimeoutOrNull(8000L) { InnerTubeEngine.getGenreShelves(chip).firstOrNull() } ?: return
        publishSlot(slot, listOf(shelf))
    }

    // ---------------- publishing ----------------

    private fun publishSlot(slot: Int, shelves: List<InnerTubeShelf>) {
        synchronized(lock) {
            slots[slot] = shelves
            val all = slots.values.flatten().distinctBy { it.title }
            gotFreshData = true

            val trending = all.firstOrNull { it.title.contains("trending", ignoreCase = true) }?.tracks
                ?: all.firstOrNull { it.title.contains("chart", ignoreCase = true) }?.tracks

            publishJob?.cancel()
            publishJob = scope.launch {
                delay(300L)
                homeShelves = all
                if (trendingSongsTracks.isEmpty() && !trending.isNullOrEmpty()) {
                    trendingSongsTracks = ContentSanitizer.filterSafeTracks(trending).distinctBy { it.id }
                }
            }
        }
    }

    private suspend fun safe(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Home cache step failed: ${e.message}", e)
        }
    }

    // ---------------- disk cache ----------------

    private fun trackToJson(t: Track) = JSONObject()
        .put("id", t.id).put("title", t.title).put("artist", t.artist).put("thumb", t.thumbnailUrl).put("durationMs", t.durationMs)

    private fun trackFromJson(o: JSONObject) = Track(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        thumbnailUrl = o.optString("thumb"),
        durationMs = o.optLong("durationMs", 0L)
    )

    private fun shelfToJson(s: InnerTubeShelf) = JSONObject()
        .put("title", s.title)
        .put("tracks", JSONArray(s.tracks.map(::trackToJson)))
        .put("playlists", JSONArray(s.playlists.map {
            JSONObject().put("title", it.title).put("subtitle", it.subtitle)
                .put("browseId", it.browseId).put("thumb", it.thumbnailUrl)
        }))

    private fun shelfFromJson(o: JSONObject) = InnerTubeShelf(
        title = o.optString("title"),
        tracks = o.optJSONArray("tracks").mapObjects(::trackFromJson),
        playlists = o.optJSONArray("playlists").mapObjects {
            PlaylistTile(
                title = it.optString("title"),
                subtitle = it.optString("subtitle"),
                browseId = it.optString("browseId"),
                thumbnailUrl = it.optString("thumb")
            )
        }
    )

    private fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return (0 until length()).map { f(getJSONObject(it)) }
    }

    private fun saveToDisk() {
        val target = file ?: return
        val root = JSONObject()
        root.put("savedAt", loadedAtMs)
        loadedRegion?.let { root.put("region", it) }

        val slotsJson = JSONObject()
        synchronized(lock) {
            slots.forEach { (k, v) -> slotsJson.put(k.toString(), JSONArray(v.map(::shelfToJson))) }
        }
        root.put("slots", slotsJson)

        val genresJson = JSONObject()
        genreSections.forEach { (section, chips) ->
            genresJson.put(section, JSONArray(chips.map { chip ->
                JSONObject().put("title", chip.title).put("browseId", chip.browseId).apply {
                    chip.params?.let { put("params", it) }
                    chip.colorHex?.let { put("color", it) }
                }
            }))
        }
        root.put("genres", genresJson)
        root.put("artists", JSONArray(topArtists.map {
            JSONObject().put("browseId", it.browseId).put("name", it.name).put("thumb", it.thumbnailUrl.orEmpty())
        }))
        root.put("speedDial", JSONArray(speedDialTracks.map(::trackToJson)))
        root.put("trendingSongs", JSONArray(trendingSongsTracks.map(::trackToJson)))
        root.put("globalTopSongs", JSONArray(globalTopSongsTracks.map(::trackToJson)))

        val tmp = File(target.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun restoreFromDisk() {
        val src = file?.takeIf { it.exists() } ?: return
        val root = JSONObject(src.readText())

        val slotsJson = root.optJSONObject("slots")
        synchronized(lock) {
            slotsJson?.keys()?.forEach { key ->
                slots[key.toInt()] = slotsJson.getJSONArray(key).mapObjects(::shelfFromJson)
            }
            val all = slots.values.flatten().distinctBy { it.title }
            if (all.isNotEmpty()) homeShelves = all
            if (slots.keys.any { it >= 10 }) genresLoaded = true
            val trending = all.firstOrNull { it.title.contains("trending", ignoreCase = true) }?.tracks
                ?: all.firstOrNull { it.title.contains("chart", ignoreCase = true) }?.tracks
            if (!trending.isNullOrEmpty()) trendingSongsTracks = trending
        }

        root.optJSONObject("genres")?.let { g ->
            val map = LinkedHashMap<String, List<GenreChip>>()
            g.keys().forEach { section ->
                map[section] = g.getJSONArray(section).mapObjects {
                    GenreChip(
                        title = it.optString("title"),
                        browseId = it.optString("browseId"),
                        params = it.optString("params").takeIf { p -> p.isNotBlank() },
                        colorHex = it.optString("color").takeIf { c -> c.isNotBlank() }
                    )
                }
            }
            if (map.isNotEmpty()) genreSections = map
        }
        val artists = root.optJSONArray("artists").mapObjects {
            ArtistResult(browseId = it.optString("browseId"), name = it.optString("name"), thumbnailUrl = it.optString("thumb"))
        }
        if (artists.isNotEmpty()) {
            topArtists = artists
            artistsLoaded = true
        }
        val dial = root.optJSONArray("speedDial").mapObjects(::trackFromJson)
        if (dial.isNotEmpty()) speedDialTracks = dial
        val savedTrending = root.optJSONArray("trendingSongs").mapObjects(::trackFromJson)
        if (savedTrending.isNotEmpty()) trendingSongsTracks = savedTrending
        val savedGlobal = root.optJSONArray("globalTopSongs").mapObjects(::trackFromJson)
        if (savedGlobal.isNotEmpty()) globalTopSongsTracks = savedGlobal

        // Recent disk data means no network refresh is needed on this launch
        loadedAtMs = root.optLong("savedAt", 0L)
        loadedRegion = root.optString("region").takeIf { it.isNotBlank() }
    }
}
