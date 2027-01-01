package com.deep.musicplayer.data.innertube

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.ArtistPageCache
import com.deep.musicplayer.ContentSanitizer
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.RecentlyPlayedManager
import com.deep.musicplayer.SearchHistoryManager
import com.deep.musicplayer.Track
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
import java.util.Calendar
import java.util.LinkedHashSet
import java.util.TreeMap

data class PersonalSection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val kind: Kind = Kind.TILES,
    val tracks: List<Track> = emptyList(),
    val tiles: List<PlaylistTile> = emptyList()
) {
    enum class Kind { TRACKS, CHART, TILES, ARTISTS }
}

private val CHART_TITLE = Regex("(?i)\\b(top|trending|chart|hot|viral)\\b")

fun InnerTubeShelf.toPersonalSection(prefix: String, subtitle: String = ""): PersonalSection? {
    val kind = when {
        tracks.isNotEmpty() && playlists.isEmpty() ->
            if (CHART_TITLE.containsMatchIn(title)) PersonalSection.Kind.CHART else PersonalSection.Kind.TRACKS
        playlists.isNotEmpty() && playlists.all { it.browseId.startsWith("UC") } -> PersonalSection.Kind.ARTISTS
        playlists.isNotEmpty() && tracks.isEmpty() -> PersonalSection.Kind.TILES
        tracks.size >= playlists.size -> PersonalSection.Kind.TRACKS
        else -> PersonalSection.Kind.TILES
    }
    val wantsTracks = kind == PersonalSection.Kind.TRACKS || kind == PersonalSection.Kind.CHART
    val safeTracks = if (wantsTracks) ContentSanitizer.filterSafeTracks(tracks).take(24) else emptyList()
    val tiles = if (wantsTracks) emptyList() else playlists.take(20)
    if (safeTracks.isEmpty() && tiles.isEmpty()) return null
    return PersonalSection(
        id = "${prefix}_${title.lowercase().trim()}",
        title = title,
        subtitle = subtitle,
        kind = kind,
        tracks = safeTracks,
        tiles = tiles
    )
}

object PersonalHome {
    private const val TAG = "PersonalHome"
    private const val MAX_AGE_MS = 15 * 60 * 1000L
    private const val TASTE_SHIFT_COOLDOWN_MS = 3 * 60 * 1000L
    private const val FILE_NAME = "personal_home_v4.json"
    private const val MAX_SEEN_TILES = 80

    // On-screen slot ordering
    private const val SLOT_TASTE_PLAYLISTS = 8
    private const val SLOT_SIMILAR_ARTISTS = 10
    private const val SLOT_MIXES = 14
    private const val SLOT_SCENE_PLAYLISTS = 18
    private const val SLOT_ARTISTS = 22
    private const val SLOT_SEARCH_PLAYLISTS = 26
    private const val SLOT_FEED_SIGNED_IN = 32
    private const val SLOT_NEW_RELEASES = 45
    private const val SLOT_FEED_ANONYMOUS = 50

    var sections by mutableStateOf<List<PersonalSection>>(emptyList())
        private set
    var personalizedVideos by mutableStateOf<List<Track>>(emptyList())
        private set
    var moodChips by mutableStateOf<List<GenreChip>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set

    var selectedMood by mutableStateOf<String?>(null)
        private set
    var moodSections by mutableStateOf<List<PersonalSection>>(emptyList())
        private set
    var isMoodLoading by mutableStateOf(false)
        private set

    @Volatile private var loadedAtMs = 0L
    @Volatile private var loadedLoggedIn: Boolean? = null
    @Volatile private var lastTasteFingerprint: String? = null
    @Volatile private var rotationCounter = 0
    private var restored = false
    private var file: File? = null

    private val mutex = Mutex()
    private val lock = Any()
    private val uiScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val parts = TreeMap<Int, List<PersonalSection>>()
    private var publishJob: Job? = null
    @Volatile private var gotFreshData = false
    @Volatile private var moodRequestGen = 0L

    private data class RestoredCache(
        val sections: List<PersonalSection>,
        val moodChips: List<GenreChip>,
        val videos: List<Track>
    )

    // Anti-repetition memory: previously surfaced playlists are deprioritized so new ones appear first
    private val seenTileIds = LinkedHashSet<String>()
    private val dismissedIds = HashSet<String>()

    fun init(context: Context) {
        if (file == null) {
            file = File(context.applicationContext.filesDir, FILE_NAME)
        }
    }

    fun isStale(): Boolean = System.currentTimeMillis() - loadedAtMs > MAX_AGE_MS

    fun isDismissed(id: String): Boolean = synchronized(lock) { id in dismissedIds }

    /** Permanently hide a playlist or track ID from future personalized Home shelves. */
    fun dismissItem(id: String) {
        if (id.isBlank()) return
        val updated = synchronized(lock) {
            dismissedIds.add(id)
            flatten()
        }
        uiScope.launch {
            sections = updated
            moodSections = moodSections.mapNotNull { sec ->
                val t = sec.tracks.filterNot { it.id == id }
                val p = sec.tiles.filterNot { it.browseId == id }
                if (t.isEmpty() && p.isEmpty()) null else sec.copy(tracks = t, tiles = p)
            }
        }
        uiScope.launch(Dispatchers.IO) { safe { saveToDisk() } }
    }

    suspend fun load(force: Boolean = false, context: Context? = null) {
        context?.let { init(it) }
        mutex.withLock {
            var hasData = sections.isNotEmpty()
            if (!restored) {
                restored = true
                val cached = withContext(Dispatchers.IO) {
                    runCatching { restoreFromDisk() }
                        .onFailure { Log.e(TAG, "Personal home restore failed: ${it.message}", it) }
                        .getOrNull()
                }
                if (cached != null) {
                    withContext(Dispatchers.Main.immediate) {
                        if (cached.sections.isNotEmpty()) sections = cached.sections
                        if (cached.moodChips.isNotEmpty()) moodChips = cached.moodChips
                        if (cached.videos.isNotEmpty()) personalizedVideos = cached.videos
                    }
                    hasData = cached.sections.isNotEmpty() || hasData
                }
            }
            val loggedIn = InnerTubeCookieManager.isLoggedIn
            val loginChanged = loadedLoggedIn != null && loadedLoggedIn != loggedIn
            val recentSearches = context?.let {
                runCatching { SearchHistoryManager.getHistory(it) }.getOrDefault(emptyList())
            }.orEmpty()
            val currentFingerprint = buildString {
                append(QueueManager.currentTrack?.artist.orEmpty().lowercase())
                append('|')
                append(RecentlyPlayedManager.recentlyPlayedTracks.firstOrNull()?.artist.orEmpty().lowercase())
                append('|')
                append(recentSearches.firstOrNull().orEmpty().lowercase())
            }
            val tasteShifted = lastTasteFingerprint != null &&
                lastTasteFingerprint != currentFingerprint &&
                (System.currentTimeMillis() - loadedAtMs) > TASTE_SHIFT_COOLDOWN_MS

            if (!force && !loginChanged && !tasteShifted && !isStale() && hasData) return@withLock

            if (force || tasteShifted) rotationCounter++
            gotFreshData = false
            uiScope.launch { isLoading = true }
            try {
                synchronized(lock) {
                    parts.remove(if (loggedIn) SLOT_FEED_ANONYMOUS else SLOT_FEED_SIGNED_IN)
                }
                val feedSlot = if (loggedIn) SLOT_FEED_SIGNED_IN else SLOT_FEED_ANONYMOUS

                withContext(Dispatchers.IO) {
                    coroutineScope {
                        launch { safe { loadMoodChips(force) } }
                        launch { safe { loadTasteAndPersonalizedContent(recentSearches) } }
                        launch { safe { loadOfficialFeed(feedSlot, loggedIn) } }
                        launch { safe { loadNewReleases() } }
                    }
                    if (gotFreshData) {
                        loadedAtMs = System.currentTimeMillis()
                        loadedLoggedIn = loggedIn
                        lastTasteFingerprint = currentFingerprint
                        safe { saveToDisk() }
                    }
                }
            } finally {
                uiScope.launch { isLoading = false }
            }
        }
    }

    // ---------------- Interactive Mood Chips ----------------

    suspend fun selectMood(chip: GenreChip?) {
        val gen = ++moodRequestGen
        if (chip == null) {
            uiScope.launch {
                if (moodRequestGen != gen) return@launch
                selectedMood = null
                moodSections = emptyList()
                isMoodLoading = false
            }
            return
        }
        uiScope.launch {
            if (moodRequestGen != gen) return@launch
            selectedMood = chip.title
            moodSections = emptyList()
            isMoodLoading = true
        }
        try {
            val shelves = withTimeoutOrNull(8000L) { InnerTubeEngine.getGenreShelves(chip) } ?: emptyList()
            if (moodRequestGen != gen) return
            val mapped = shelves.mapNotNull { shelf ->
                shelf.toPersonalSection("mood_${chip.title}")?.let { sec ->
                    val cleanTracks = synchronized(lock) { sec.tracks.filterNot { it.id in dismissedIds } }
                    sec.copy(tracks = cleanTracks, tiles = rankForFreshness(sec.tiles))
                }
            }
            uiScope.launch {
                if (moodRequestGen == gen) moodSections = mapped
            }
        } finally {
            uiScope.launch {
                if (moodRequestGen == gen) isMoodLoading = false
            }
        }
    }

    private suspend fun loadMoodChips(force: Boolean = false) {
        if (!force && moodChips.isNotEmpty()) return
        val preferred = listOf("Energize", "Chill", "Focus", "Workout", "Feel Good", "Commute", "Party", "Romance", "Sleep")
        val sectionsMap = HomeCache.genreSections.ifEmpty {
            withTimeoutOrNull(6000L) { InnerTubeEngine.getMoodsAndGenres() }.orEmpty()
        }
        val all = sectionsMap.values.flatten().distinctBy { it.title.lowercase() }
        if (all.isEmpty()) return

        val prioritized = preferred.mapNotNull { want ->
            all.firstOrNull { it.title.contains(want, ignoreCase = true) }
        }
        val extras = (all - prioritized.toSet()).take(6)
        val result = (prioritized + extras).distinctBy { it.title }.take(12)
        uiScope.launch { moodChips = result }
    }

    // ---------------- Personalized Loaders ----------------

    /** Keeps official albums/singles, artist channels, and YouTube editorial/chart playlists. */
    private fun isOfficialTile(tile: PlaylistTile): Boolean {
        val id = tile.browseId
        val sub = tile.subtitle.lowercase()
        if (id.startsWith("UC") || id.startsWith("MPREb_") || id.startsWith("OLAK5uy_")) return true
        if (id.startsWith("VLPL4fGSI1pDJn") || id.startsWith("PL4fGSI1pDJn")) return true
        return sub.contains("youtube music") ||
            sub.contains("youtube charts") ||
            sub.contains("album") ||
            sub.contains("single") ||
            sub.contains("ep") ||
            sub.contains("chart")
    }

    private suspend fun loadOfficialFeed(slot: Int, signedIn: Boolean) {
        val mapped = mutableListOf<PersonalSection>()
        val subtitle = if (signedIn) "Picked for you" else "From YouTube Music"
        InnerTubeEngine.streamShelves(
            browseId = "FEmusic_home",
            maxPages = 3,
            allowPersonalShelves = true
        ) { page ->
            val pageSections = page.mapNotNull { shelf ->
                shelf.toPersonalSection(prefix = "feed", subtitle = subtitle)?.let { sec ->
                    if (sec.kind == PersonalSection.Kind.TILES) {
                        val official = rankForFreshness(sec.tiles.filter(::isOfficialTile))
                        if (official.size < 3) null else sec.copy(tiles = official)
                    } else {
                        sec
                    }
                }
            }
            mapped += pageSections
            publish(slot, mapped.toList())
        }
    }

    private suspend fun loadNewReleases() {
        val acc = mutableListOf<InnerTubeShelf>()
        InnerTubeEngine.streamShelves(
            browseId = "FEmusic_new_releases",
            maxPages = 1,
            allowPersonalShelves = false
        ) { acc += it }
        val mapped = acc.take(2).mapNotNull { shelf ->
            shelf.toPersonalSection("new", "Fresh releases")?.let { sec ->
                if (sec.kind == PersonalSection.Kind.TILES) {
                    val official = rankForFreshness(sec.tiles.filter(::isOfficialTile))
                    if (official.size < 3) null else sec.copy(tiles = official)
                } else {
                    sec
                }
            }
        }
        publish(SLOT_NEW_RELEASES, mapped)
    }

    private suspend fun loadTasteAndPersonalizedContent(recentSearches: List<String>) = coroutineScope {
        val monthly = runCatching { RecapRepository.getMonthlyRecap() }.getOrNull()
        val weekly = runCatching { RecapRepository.getWeeklyRecap() }.getOrNull()
        val nowPlaying = QueueManager.currentTrack
        val activeQueue = QueueManager.currentQueue.take(10)
        val recent = RecentlyPlayedManager.recentlyPlayedTracks.toList()
        val liked = LikedSongsManager.likedTracks.value.toList()
        val spotifyLibraryTracks = PlaylistManager.playlists.value
            .filter { it.id.startsWith("spotify_") }
            .flatMap { it.tracks.take(15) }
            .take(60)
        val year = currentYear()

        // Weighted artist affinity:
        // Currently playing > Recent plays & queue > Weekly recap > Monthly recap > Liked > Spotify library
        val artistWeights = LinkedHashMap<String, Pair<String, Int>>() // lower -> (displayName, weight)
        fun boostArtist(raw: String, weight: Int) {
            val clean = primaryArtist(raw)
            if (!isRealArtist(clean)) return
            val key = clean.lowercase()
            val prev = artistWeights[key]
            artistWeights[key] = (prev?.first ?: clean) to ((prev?.second ?: 0) + weight)
        }

        nowPlaying?.let { boostArtist(it.artist, 8) }
        activeQueue.forEach { boostArtist(it.artist, 2) }
        recent.take(15).forEachIndexed { idx, t -> boostArtist(t.artist, if (idx < 5) 5 else 3) }
        weekly?.topArtists?.forEach { boostArtist(it.artistName, 5) }
        monthly?.topArtists?.forEach { boostArtist(it.artistName, 3) }
        liked.take(25).forEach { boostArtist(it.artist, 2) }
        spotifyLibraryTracks.forEach { boostArtist(it.artist, 1) }

        val weightedArtists = artistWeights.values
            .sortedByDescending { it.second }
            .map { it.first }
            .take(10)

        val seedPool: List<Track> = buildList {
            if (nowPlaying != null) add(nowPlaying)
            addAll(recent)
            weekly?.topSongs?.forEach { add(Track(it.trackId, it.title, it.artist, it.thumbnailUrl)) }
            monthly?.topSongs?.forEach { add(Track(it.trackId, it.title, it.artist, it.thumbnailUrl)) }
            addAll(liked)
        }
        val recentIds = recent.take(15).map { it.id }.toSet()

        if (weightedArtists.isNotEmpty()) {
            // 1) Resolve Top Artists + fetch their Artist Pages (gives REAL similarArtists + official featuredPlaylists!)
            val topArtistTargets = weightedArtists.take(6)
            val artistRow = arrayOfNulls<PlaylistTile>(topArtistTargets.size)
            val discoveredSimilarArtists = mutableListOf<ArtistResult>()
            val officialFeaturedPlaylists = mutableListOf<PlaylistTile>()
            val artistGate = Semaphore(3)

            val artistJobs = topArtistTargets.mapIndexed { i, name ->
                launch {
                    safe {
                        val found = artistGate.withPermit {
                            withTimeoutOrNull(6000L) { InnerTubeEngine.searchArtists(name).firstOrNull() }
                        } ?: return@safe

                        val snapshotTiles = synchronized(lock) {
                            artistRow[i] = PlaylistTile(found.name, "Artist", found.browseId, found.thumbnailUrl.orEmpty())
                            artistRow.filterNotNull()
                        }
                        publish(
                            SLOT_ARTISTS,
                            listOf(
                                PersonalSection(
                                    id = "taste_artists",
                                    title = "Your Top Artists",
                                    subtitle = "Based on your listening",
                                    kind = PersonalSection.Kind.ARTISTS,
                                    tiles = snapshotTiles
                                )
                            )
                        )

                        // Fetch full artist page for top 4 artists (cached in ArtistPageCache)
                        if (i < 4) {
                            val page = ArtistPageCache.getPage(found.name) ?: artistGate.withPermit {
                                withTimeoutOrNull(7000L) { InnerTubeEngine.getArtistPage(found.browseId) }
                            }?.also { ArtistPageCache.putPage(found.name, it) }

                            if (page != null) {
                                synchronized(lock) {
                                    discoveredSimilarArtists.addAll(page.similarArtists)
                                    page.featuredPlaylists.forEach { pl ->
                                        officialFeaturedPlaylists.add(
                                            PlaylistTile(
                                                title = pl.title,
                                                subtitle = pl.artist.ifBlank { "Featuring ${found.name}" },
                                                browseId = pl.id,
                                                thumbnailUrl = pl.coverUrl
                                            )
                                        )
                                    }
                                    page.albums.take(2).forEach { alb ->
                                        officialFeaturedPlaylists.add(
                                            PlaylistTile(
                                                title = alb.title,
                                                subtitle = "${found.name} • Album",
                                                browseId = alb.id,
                                                thumbnailUrl = alb.coverUrl
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2) Wait for artist pages, then publish Similar Artists + Similar-Artist Playlists
            launch {
                artistJobs.forEach { it.join() }

                val knownLower = weightedArtists.map { it.lowercase() }.toSet()
                val uniqueSimilar = synchronized(lock) { discoveredSimilarArtists.toList() }
                    .distinctBy { it.browseId }
                    .filter { it.name.lowercase() !in knownLower }
                    .shuffled()

                if (uniqueSimilar.size >= 3) {
                    val anchorName = weightedArtists.first()
                    publish(
                        SLOT_SIMILAR_ARTISTS,
                        listOf(
                            PersonalSection(
                                id = "similar_artists_taste",
                                title = "Similar to $anchorName & Your Taste",
                                subtitle = "Artists you might love",
                                kind = PersonalSection.Kind.ARTISTS,
                                tiles = uniqueSimilar.take(14).map { a ->
                                    PlaylistTile(a.name, "Similar Artist", a.browseId, a.thumbnailUrl.orEmpty())
                                }
                            )
                        )
                    )
                }

                // 2a) Official "Featured On" playlists & albums from the artists you actually listen to
                val featuredTiles = rankForFreshness(
                    synchronized(lock) { officialFeaturedPlaylists.toList() }
                ).take(16)
                if (featuredTiles.size >= 3) {
                    val topPair = weightedArtists.take(2).joinToString(" & ")
                    publish(
                        SLOT_TASTE_PLAYLISTS,
                        listOf(
                            PersonalSection(
                                id = "taste_featured_playlists",
                                title = "Playlists for $topPair Fans",
                                subtitle = "Matches your listening",
                                kind = PersonalSection.Kind.TILES,
                                tiles = featuredTiles
                            )
                        )
                    )
                }

                // 2b) Scene / Indie / Vibe Playlists by pairing a top artist + discovered similar artist
                safe {
                    val rotatedSeeds = rotateList(weightedArtists, rotationCounter)
                    val seedA = rotatedSeeds.first()
                    val simA = uniqueSimilar.firstOrNull()?.name
                    val simB = uniqueSimilar.getOrNull(1)?.name

                    val sceneQueries = buildList {
                        if (!simA.isNullOrBlank()) add("$seedA $simA playlist")
                        if (!simB.isNullOrBlank()) add("$simB vibes mix playlist")
                        if (isEmpty()) add("$seedA similar artists playlist")
                    }.take(2)

                    val sceneTiles = mutableListOf<PlaylistTile>()
                    for (q in sceneQueries) {
                        val foundPls = withTimeoutOrNull(7000L) { InnerTubeEngine.searchPlaylists(q) }.orEmpty()
                        foundPls.forEach { pl ->
                            sceneTiles.add(PlaylistTile(pl.title, pl.artist, pl.id, pl.coverUrl))
                        }
                    }

                    // Also include featured playlists from the #1 similar artist's own page!
                    uniqueSimilar.firstOrNull()?.let { topSim ->
                        val simPage = ArtistPageCache.getPage(topSim.name) ?: withTimeoutOrNull(6000L) {
                            InnerTubeEngine.getArtistPage(topSim.browseId)
                        }?.also { ArtistPageCache.putPage(topSim.name, it) }
                        simPage?.featuredPlaylists?.forEach { pl ->
                            sceneTiles.add(PlaylistTile(pl.title, pl.artist.ifBlank { "Featuring ${topSim.name}" }, pl.id, pl.coverUrl))
                        }
                    }

                    val rankedScene = rankForFreshness(sceneTiles).take(16)
                    if (rankedScene.size >= 3) {
                        val label = simA?.let { "More Like $seedA & $it" } ?: "More Like $seedA"
                        publish(
                            SLOT_SCENE_PLAYLISTS,
                            listOf(
                                PersonalSection(
                                    id = "scene_similar_playlists",
                                    title = label,
                                    subtitle = "From similar artists",
                                    kind = PersonalSection.Kind.TILES,
                                    tiles = rankedScene
                                )
                            )
                        )
                    }
                }
            }

            // 3) Rotating "Because you listened to X" Radio Mixes
            val rotatedArtists = rotateList(weightedArtists, rotationCounter).take(3)
            val mixes = arrayOfNulls<PersonalSection>(rotatedArtists.size)
            rotatedArtists.forEachIndexed { i, name ->
                launch {
                    safe {
                        val artistSeeds = seedPool.filter {
                            primaryArtist(it.artist).equals(name, true) && it.id.startsWith("yt_")
                        }.distinctBy { it.id }
                        val seed = artistSeeds.getOrNull(rotationCounter % artistSeeds.size.coerceAtLeast(1))
                            ?: withTimeoutOrNull(6000L) { InnerTubeEngine.searchSongs(name).firstOrNull() }
                            ?: return@safe

                        val radio = withTimeoutOrNull(8000L) { InnerTubeEngine.getRadioTracks(seed.id) }.orEmpty()
                        val tracks = ContentSanitizer.filterSafeTracks(radio)
                            .filter { it.id != seed.id && it.id !in recentIds && it.id !in dismissedIds }
                            .distinctBy { it.id }
                            .take(20)
                        if (tracks.size >= 4) {
                            val snapshotMixes = synchronized(lock) {
                                mixes[i] = PersonalSection(
                                    id = "taste_mix_${name.lowercase()}",
                                    title = "Because you listened to $name",
                                    subtitle = "Fresh radio mix",
                                    kind = PersonalSection.Kind.TRACKS,
                                    tracks = tracks
                                )
                                mixes.filterNotNull()
                            }
                            publish(SLOT_MIXES, snapshotMixes)
                        }
                    }
                }
            }
        }

        // 4) Search-History Driven Playlists ("Based on your searches")
        val cleanSearches = recentSearches
            .map { it.trim() }
            .filter { it.length >= 3 }
            .distinctBy { it.lowercase() }
        val searchSeed = rotateList(cleanSearches, rotationCounter).firstOrNull()
        if (searchSeed != null) {
            launch {
                safe {
                    val fetched = withTimeoutOrNull(7500L) {
                        InnerTubeEngine.searchPlaylists("$searchSeed playlist")
                    }.orEmpty()
                    val tiles = rankForFreshness(
                        fetched.map { PlaylistTile(it.title, it.artist, it.id, it.coverUrl) }
                    ).take(14)
                    if (tiles.size >= 3) {
                        publish(
                            SLOT_SEARCH_PLAYLISTS,
                            listOf(
                                PersonalSection(
                                    id = "search_inspired_playlists",
                                    title = "Inspired by \"$searchSeed\"",
                                    subtitle = "From your searches",
                                    kind = PersonalSection.Kind.TILES,
                                    tiles = tiles
                                )
                            )
                        )
                    }
                }
            }
        }

        // 5) Personalized Music Videos (based on your top artists)
        launch {
            safe {
                val videoQueries = if (weightedArtists.isNotEmpty()) {
                    rotateList(weightedArtists, rotationCounter).take(2).map { "$it official music video" }
                } else {
                    listOf("trending music videos $year")
                }
                val collected = mutableListOf<Track>()
                for (q in videoQueries) {
                    val vids = withTimeoutOrNull(7000L) { InnerTubeEngine.searchVideos(q, maxPages = 1) }.orEmpty()
                    collected.addAll(vids)
                }
                val clean = ContentSanitizer.filterSafeTracks(collected)
                    .filterNot { it.id in dismissedIds }
                    .distinctBy { it.id }
                    .shuffled()
                    .take(20)
                if (clean.isNotEmpty()) {
                    uiScope.launch { personalizedVideos = clean }
                }
            }
        }
    }

    private fun rankForFreshness(tiles: List<PlaylistTile>): List<PlaylistTile> {
        val valid = tiles.distinctBy { it.browseId }.filterNot { it.browseId in dismissedIds }
        val (unseen, seen) = synchronized(lock) {
            valid.partition { it.browseId !in seenTileIds }
        }
        val ordered = unseen.shuffled() + seen.shuffled()
        synchronized(lock) {
            ordered.take(6).forEach { tile ->
                seenTileIds.remove(tile.browseId)
                seenTileIds.add(tile.browseId)
            }
            while (seenTileIds.size > MAX_SEEN_TILES) {
                val iter = seenTileIds.iterator()
                if (iter.hasNext()) { iter.next(); iter.remove() }
            }
        }
        return ordered
    }

    private fun <T> rotateList(list: List<T>, offset: Int): List<T> {
        if (list.size <= 1) return list
        val shift = ((offset % list.size) + list.size) % list.size
        return list.drop(shift) + list.take(shift)
    }

    private fun currentYear(): Int = runCatching { Year.now().value }.getOrDefault(2026)

    private fun isRealArtist(name: String): Boolean {
        val n = name.trim()
        return n.isNotBlank() && !n.equals("Unknown Artist", true) &&
            !n.equals("Various Artists", true) && !n.equals("YouTube Music", true)
    }

    private fun primaryArtist(raw: String): String =
        raw.split(", ", " & ", " feat.", " ft.", " x ", " X ").first()
            .removeSuffix(" - Topic").trim()

    private fun publish(slot: Int, list: List<PersonalSection>) {
        synchronized(lock) {
            parts[slot] = list
            gotFreshData = true
            publishJob?.cancel()
            publishJob = uiScope.launch {
                delay(300L)
                val snapshot = synchronized(lock) { flatten() }
                sections = snapshot
            }
        }
    }

    private fun flatten(): List<PersonalSection> {
        val seenSectionIds = HashSet<String>()
        val seenTiles = HashSet<String>()
        return parts.values.flatten().mapNotNull { s ->
            if (!seenSectionIds.add(s.id)) return@mapNotNull null
            val tracks = s.tracks.filterNot { it.id in dismissedIds }
            val tiles = s.tiles.filter { it.browseId !in dismissedIds && seenTiles.add(it.browseId) }
            val count = if (tracks.isNotEmpty()) tracks.size else tiles.size
            if (count < 3) null else s.copy(tracks = tracks, tiles = tiles)
        }
    }

    private suspend fun safe(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Personal home step failed: ${e.message}", e)
        }
    }

    // ---------------- Disk Cache ----------------

    private fun trackJson(t: Track) = JSONObject()
        .put("id", t.id).put("title", t.title).put("artist", t.artist)
        .put("thumb", t.thumbnailUrl).put("durationMs", t.durationMs)

    private fun trackFromJson(o: JSONObject) = Track(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        thumbnailUrl = o.optString("thumb"),
        durationMs = o.optLong("durationMs", 0L)
    )

    private fun tileJson(t: PlaylistTile) = JSONObject()
        .put("title", t.title).put("subtitle", t.subtitle).put("browseId", t.browseId).put("thumb", t.thumbnailUrl)

    private fun sectionJson(s: PersonalSection) = JSONObject()
        .put("id", s.id).put("title", s.title).put("subtitle", s.subtitle).put("kind", s.kind.name)
        .put("tracks", JSONArray(s.tracks.map(::trackJson)))
        .put("tiles", JSONArray(s.tiles.map(::tileJson)))

    private fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> =
        if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

    private fun sectionFromJson(o: JSONObject) = PersonalSection(
        id = o.optString("id"),
        title = o.optString("title"),
        subtitle = o.optString("subtitle"),
        kind = runCatching { PersonalSection.Kind.valueOf(o.optString("kind")) }.getOrDefault(PersonalSection.Kind.TILES),
        tracks = o.optJSONArray("tracks").mapObjects(::trackFromJson),
        tiles = o.optJSONArray("tiles").mapObjects {
            PlaylistTile(it.optString("title"), it.optString("subtitle"), it.optString("browseId"), it.optString("thumb"))
        }
    )

    private fun saveToDisk() {
        val target = file ?: return
        val root = JSONObject()
            .put("savedAt", loadedAtMs)
            .put("loggedIn", InnerTubeCookieManager.isLoggedIn)
            .put("rotation", rotationCounter)
        val slotsJson = JSONObject()
        synchronized(lock) {
            parts.forEach { (slot, list) -> slotsJson.put(slot.toString(), JSONArray(list.map(::sectionJson))) }
            root.put("seenTiles", JSONArray(seenTileIds.toList()))
            root.put("dismissed", JSONArray(dismissedIds.toList()))
        }
        root.put("slots", slotsJson)
        root.put("moodChips", JSONArray(moodChips.map { chip ->
            JSONObject().put("title", chip.title).put("browseId", chip.browseId).apply {
                chip.params?.let { put("params", it) }
                chip.colorHex?.let { put("color", it) }
            }
        }))
        root.put("videos", JSONArray(personalizedVideos.map(::trackJson)))
        val tmp = File(target.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    private fun restoreFromDisk(): RestoredCache? {
        val src = file?.takeIf { it.exists() } ?: return null
        val root = JSONObject(src.readText())
        val snapshot = synchronized(lock) {
            root.optJSONArray("seenTiles")?.let { arr ->
                for (i in 0 until arr.length()) seenTileIds.add(arr.optString(i))
            }
            root.optJSONArray("dismissed")?.let { arr ->
                for (i in 0 until arr.length()) dismissedIds.add(arr.optString(i))
            }
            root.optJSONObject("slots")?.let { slotsJson ->
                slotsJson.keys().forEach { key ->
                    key.toIntOrNull()?.let { slot ->
                        parts[slot] = slotsJson.getJSONArray(key).mapObjects(::sectionFromJson)
                    }
                }
            }
            flatten()
        }
        val cachedChips = root.optJSONArray("moodChips").mapObjects {
            GenreChip(
                title = it.optString("title"),
                browseId = it.optString("browseId"),
                params = it.optString("params").takeIf { p -> p.isNotBlank() },
                colorHex = it.optString("color").takeIf { c -> c.isNotBlank() }
            )
        }
        val cachedVideos = root.optJSONArray("videos").mapObjects(::trackFromJson)
        rotationCounter = root.optInt("rotation", 0)
        loadedAtMs = root.optLong("savedAt", 0L)
        if (root.has("loggedIn")) loadedLoggedIn = root.optBoolean("loggedIn")
        return RestoredCache(snapshot, cachedChips, cachedVideos)
    }
}
