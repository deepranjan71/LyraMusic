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
    private const val FILE_NAME = "home_cache_v1.json"
    private fun currentYear(): Int = runCatching { Year.now().value }.getOrDefault(2026)

    private val REQUESTED_GENRES = listOf(
        "Chill", "Commute", "Energize", "Feel Good", "Pop",
        "Hip Hop", "K-Pop", "Hindi", "R&B", "Today's Hits"
    )

    // Dynamic chart browse targets that rotate/refresh to always get latest
    val DYNAMIC_CHART_BROWSE_IDS = listOf(
        "FEmusic_charts",
        "FEmusic_new_releases",
        "VLPL4fGSI1pDJn3-u4DAxMCEb3Rfc9vI549S", // Global Top 100
        "VLPL4fGSI1pDJn6O1LS0XSdF3RyO0T_L8371", // Top 100 Music Videos
        "VLPL4fGSI1pDJn5kI81J1FZ195F088365431", // US Top 100
        "VLPL4fGSI1pDJn5rX5f8q5G4A49qG513k9B", // India Top 100
        "VLPL4fGSI1pDJn6O3K7f_TThCjKvdUvX5A7A", // UK Top 100
        "RDCLAK5uy_kmPRB2xB29x96a0D_j80_Z61Y2G"  // Today's Biggest Hits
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
    var isLoading by mutableStateOf(false)
        private set

    @Volatile private var loadedAtMs = 0L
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
            if (isColdStart && homeShelves.isNotEmpty()) return@withLock
            if (!force && !isStale()) return@withLock

            if (force) {
                genresLoaded = false
                artistsLoaded = false
            }

            isLoading = true
            gotFreshData = false
            try {
                val region = SettingsManager.contentRegion
                val chartBrowseTarget = when (region) {
                    "US" -> "VLPL4fGSI1pDJn5kI81J1fYWK5eZRl1zJ5kK" // Global / US Top 100
                    "GB" -> "VLPL4fGSI1pDJn6O3K7f_TThCjKvdUvX5A7A" // UK Top 100
                    "IN" -> "VLPL4fGSI1pDJn5rX5f8q5G4A49qG513k9B" // India Top 100
                    else -> "FEmusic_charts"
                }

                withContext(Dispatchers.IO) {
                    // Phase 1: Local Speed Dial (instant)
                    safe { loadSpeedDial() }

                    // Phase 2: Primary Feeds (Top Charts & Today's Global Hits)
                    val year = currentYear()
                    coroutineScope {
                        val c = launch { safe { streamInto(0, chartBrowseTarget) } }
                        val h = launch { safe { fetchTrendingPlaylistsSlot(1, "Today's Global Hits", "Today's Global Hits $year") } }
                        val t1 = launch { safe { fetchTrendingPlaylistsSlot(2, "Today's Top Hits", "YouTube Music Today's Hits") } }
                        val t2 = launch { safe { fetchTrendingPlaylistsSlot(3, "Bollywood & Hindi Hits", "Bollywood Top Hits $year") } }
                        val t3 = launch { safe { fetchTrendingPlaylistsSlot(4, "Billboard & Global Pop", "Billboard Hot 100 $year") } }
                        c.join(); h.join(); t1.join(); t2.join(); t3.join()
                    }

                    // Phase 3: Genre Feeds
                    safe { loadGenresOnDemand() }
                }
                if (gotFreshData) loadedAtMs = System.currentTimeMillis()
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
    suspend fun refresh() = coroutineScope {
        load(force = true, isColdStart = false)
        // Also trigger a fresh chart fetch slot (slot 0) after home shelves load
        try { launch { safe { refreshChartsOnly() } } } catch (_: Exception) { /* best-effort */ }
    }

    /** Best-effort refresh only of the chart/playlist slots (slot 0). Does not clear other genre/home data. */
    private suspend fun refreshChartsOnly() {
        try {
            val year = currentYear()
            coroutineScope {
                val c = launch { safe { streamInto(0, "FEmusic_charts") } }
                val h = launch { safe { fetchTrendingPlaylistsSlot(1, "Today's Global Hits", "Today's Global Hits $year") } }
                val t1 = launch { safe { fetchTrendingPlaylistsSlot(2, "Today's Top Hits", "YouTube Music Today's Hits") } }
                val t2 = launch { safe { fetchTrendingPlaylistsSlot(3, "Bollywood & Hindi Hits", "Bollywood Top Hits $year") } }
                val t3 = launch { safe { fetchTrendingPlaylistsSlot(4, "Billboard & Global Pop", "Billboard Hot 100 $year") } }
                c.join(); h.join(); t1.join(); t2.join(); t3.join()
            }
        } catch (_: Exception) { /* ignore */ }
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
        genresLoaded = true

        val sections = withTimeoutOrNull(6000L) { InnerTubeEngine.getMoodsAndGenres() } ?: return
        if (sections.isNotEmpty()) {
            genreSections = sections

            val allChips = sections.values.flatten()
            val matched = REQUESTED_GENRES.mapNotNull { req ->
                allChips.firstOrNull { it.title.contains(req, ignoreCase = true) }
            }
            val featured = (allChips - matched.toSet()).distinctBy { it.title }.shuffled().take(2)
            val targets = matched + featured

            // Load genres gradually in small chunks of 2 with a short pause between chunks for zero UI stutter
            targets.chunked(2).forEachIndexed { chunkIndex, chunk ->
                coroutineScope {
                    chunk.forEachIndexed { i, chip ->
                        val slot = 10 + (chunkIndex * 2) + i
                        launch { safe { fetchGenreSlot(slot, chip) } }
                    }
                }
                delay(150L) // Yield CPU time to main thread between genre batches
            }
        }
    }

    // Lazy loader for artists – called when user scrolls to artists section
    suspend fun loadArtistsOnDemand(force: Boolean = false) {
        if (!force && artistsLoaded) return
        artistsLoaded = true

        val names = homeShelves.flatMap { it.tracks }.map { it.artist }.distinct().take(6)
        val found = arrayOfNulls<ArtistResult>(names.size)
        coroutineScope {
            names.forEachIndexed { i, name ->
                launch {
                    safe {
                        val artist = withTimeoutOrNull(6000L) { InnerTubeEngine.searchArtists(name).firstOrNull() }
                        if (artist != null) {
                            synchronized(lock) {
                                found[i] = artist
                                topArtists = found.filterNotNull().distinctBy { it.browseId }
                            }
                        }
                    }
                }
            }
        }
    }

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

    private suspend fun loadArtists() = coroutineScope {
        val names = homeShelves.flatMap { it.tracks }.map { it.artist }.distinct().take(6)
        val found = arrayOfNulls<ArtistResult>(names.size)
        names.forEachIndexed { i, name ->
            launch {
                safe {
                    val artist = withTimeoutOrNull(6000L) { InnerTubeEngine.searchArtists(name).firstOrNull() }
                    if (artist != null) {
                        synchronized(lock) {
                            found[i] = artist
                            topArtists = found.filterNotNull().distinctBy { it.browseId }
                        }
                    }
                }
            }
        }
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
                if (!trending.isNullOrEmpty()) trendingSongsTracks = trending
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
        .put("id", t.id).put("title", t.title).put("artist", t.artist).put("thumb", t.thumbnailUrl)

    private fun trackFromJson(o: JSONObject) = Track(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        thumbnailUrl = o.optString("thumb")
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

        val tmp = File(target.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(target)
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

        // Recent disk data means no network refresh is needed on this launch
        loadedAtMs = root.optLong("savedAt", 0L)
    }
}
