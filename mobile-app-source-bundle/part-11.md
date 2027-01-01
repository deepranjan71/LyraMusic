# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\HomeScreen.kt =====
package com.deep.musicplayer.ui.applemusic

import android.graphics.drawable.BitmapDrawable
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.abs
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.rounded.ArrowUpward
import com.deep.musicplayer.data.innertube.GenreChip
import com.deep.musicplayer.data.innertube.PersonalHome
import com.deep.musicplayer.data.innertube.PersonalSection
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.Coil
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.HomeItem
import com.deep.musicplayer.HomeShelf
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.MusicApp
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.RecentlyPlayedManager
import com.deep.musicplayer.RecommendationEngine
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.ShelfStyle
import com.deep.musicplayer.SpotifyHomeSection
import com.deep.musicplayer.SpotifyRepository
import com.deep.musicplayer.TasteProfileManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.HomeCache
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifySync
import com.deep.musicplayer.toAlbum
import com.deep.musicplayer.ui.components.statusBarDissolve
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

// ---------- Data Model for Top Carousel ----------

import androidx.compose.ui.graphics.Shape

/**
 * Lightweight AMOLED-friendly glass surface for scrolling Home cards.
 * Avoids allocating per-card RenderEffect blur passes during fast 120Hz flings.
 */
fun Modifier.staticHomeGlass(
    shape: Shape,
    surfaceAlpha: Float = 0.08f,
    borderTopAlpha: Float = 0.20f,
    borderBottomAlpha: Float = 0.06f,
): Modifier = this
    .clip(shape)
    .background(Color(0xFF101014).copy(alpha = 0.72f))
    .background(
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = surfaceAlpha),
                Color.White.copy(alpha = surfaceAlpha * 0.42f),
            )
        )
    )
    .border(
        width = 0.75.dp,
        brush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = borderTopAlpha),
                Color.White.copy(alpha = borderBottomAlpha),
            )
        ),
        shape = shape,
    )

private val SeedCache = ConcurrentHashMap<String, Color>()

data class FeaturedItem(
    val id: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val art: Any?,
    val seed: Color = Color(0xFF1E293B),
    val browseId: String? = null,
    val trackId: String? = null,
    val tracks: List<Track> = emptyList(),
    val collage: List<Any?> = emptyList(),
)

// ---------- Ambient Backing ----------

@Composable
private fun AmbientTint(pager: PagerState, featured: List<FeaturedItem>, modifier: Modifier = Modifier) {
    if (featured.isEmpty()) return
    val curr = featured.getOrNull(pager.currentPage.coerceIn(0, featured.size - 1))
    val key = curr?.art?.toString()
    var seed by remember { mutableStateOf(curr?.seed ?: Color(0xFF1E293B)) }

    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        SeedCache[key]?.let {
            seed = it
            return@LaunchedEffect
        }
        val found = withContext(Dispatchers.IO) {
            runCatching {
                val ctx = MusicApp.instance
                val art = curr?.art?.toString().orEmpty()
                if (art.isBlank()) return@runCatching null
                val req = ImageRequest.Builder(ctx).data(art).size(48).allowHardware(false).build()
                val dr = Coil.imageLoader(ctx).execute(req).drawable
                val bmp = (dr as? BitmapDrawable)?.bitmap ?: return@runCatching null
                Palette.from(bmp).maximumColorCount(8).generate().getDominantColor(0)
                    .takeIf { it != 0 }?.let { Color(it) }
            }.getOrNull()
        }
        if (found != null) {
            SeedCache[key] = found
            seed = found
        }
    }

    val animatedColor by animateColorAsState(seed.shade(0.45f), tween(650), label = "ambient_tint")
    Box(modifier.background(Color.Black)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(460.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            animatedColor.copy(alpha = 0.58f),
                            animatedColor.copy(alpha = 0.20f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = 1350f,
                    )
                )
        )
    }
}

// ---------- Screen Wrapper ----------

private const val SHELF_RECENT = "shelf_recent"
private const val SHELF_QUICK = "shelf_quick_picks"
private const val SHELF_PERSONALIZED = "shelf_personalized"

@Composable
fun AppleMusicHomeScreenWrapper(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit,
    onArtistSelected: (Artist) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    hasUpdateAvailable: Boolean = false,
    onOpenUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        launch {
            if (!HomeCache.isLoaded || HomeCache.isStale()) {
                HomeCache.load()
            }
        }
        launch {
            PersonalHome.load(force = false, context = context)
        }
    }

    val speedDial = HomeCache.speedDialTracks
    val trending = HomeCache.trendingSongsTracks
    val homeShelves = HomeCache.homeShelves
    val personalSections = PersonalHome.sections
    val selectedMood = PersonalHome.selectedMood
    val moodSections = PersonalHome.moodSections
    val moodChips = PersonalHome.moodChips
    val isMoodLoading = PersonalHome.isMoodLoading
    val personalizedVideos = PersonalHome.personalizedVideos

    val recent = RecentlyPlayedManager.recentlyPlayedTracks.take(12)
    val quick = speedDial.take(12)
    val liked = LikedSongsManager.likedTracks.value
    val spotifyPlaylists = PlaylistManager.playlists.value
        .filter { it.id.startsWith("spotify_") && it.id != "spotify_liked" }
    val tasteRevision = TasteProfileManager.revision
    var personalized by remember { mutableStateOf(emptyList<Track>()) }
    var mixRefreshToken by remember { mutableIntStateOf(0) }
    var spotifyHomeSections by remember { mutableStateOf<List<SpotifyHomeSection>>(emptyList()) }

    LaunchedEffect(SpotifyAuthManager.isLoggedIn, SpotifyAuthManager.spDcCookie) {
        if (SpotifyAuthManager.isLoggedIn) {
            val hasSyncedPlaylists = PlaylistManager.playlists.value.any { it.id.startsWith("spotify_") }
            if (!hasSyncedPlaylists) SpotifySync.start(context)
            spotifyHomeSections = SpotifyRepository.getHomeScreenSections()
        } else {
            spotifyHomeSections = emptyList()
        }
    }

    LaunchedEffect(tasteRevision, recent.firstOrNull()?.id, liked.firstOrNull()?.id, mixRefreshToken) {
        delay(600)
        val hasTasteData = TasteProfileManager.snapshot().let {
            it.tracks.isNotEmpty() || it.searches.isNotEmpty()
        }
        personalized = if (hasTasteData || recent.isNotEmpty() || liked.isNotEmpty()) {
            RecommendationEngine.getPersonalizedSuggestions()
        } else {
            emptyList()
        }
    }

    // Track queues mapped by shelf ID so tapping any personalized track plays its full shelf queue
    val dynamicTrackQueues = remember(personalSections, moodSections, selectedMood) {
        val active = if (selectedMood != null) moodSections else personalSections
        active.filter { it.tracks.isNotEmpty() }.associate { it.id to it.tracks }
    }

    val dataSigKey = remember(
        speedDial.size, trending.size, homeShelves.size, recent.size,
        personalSections.size, personalSections.firstOrNull()?.id,
        selectedMood, moodSections.size, personalizedVideos.size,
        tasteRevision, mixRefreshToken, personalized.size,
        spotifyPlaylists.size, spotifyHomeSections.size
    ) {
        "${speedDial.size}:${homeShelves.size}:${personalSections.size}:${personalSections.firstOrNull()?.id}:$selectedMood:${moodSections.size}:$tasteRevision:$mixRefreshToken:${personalized.size}:${personalizedVideos.size}"
    }

    val featuredItems = remember(dataSigKey) {
        fun mix(id: String, eyebrow: String, title: String, source: List<Track>): FeaturedItem {
            val queue = source.distinctBy { it.id }.take(30)
            val names = queue.map { it.artist }.distinct().take(3).joinToString(", ")
            val arts = queue.take(4).map { it.thumbnailUrl.hiRes(500) }
            return FeaturedItem(
                id = id, eyebrow = eyebrow, title = title,
                subtitle = "${queue.size} songs \u2022 $names",
                art = arts.firstOrNull(),
                seed = Color(0xFF2B3A4A),
                tracks = queue,
                collage = if (arts.size >= 4) arts else emptyList(),
            )
        }

        // Pull fresh featured playlists from PersonalHome (vibe + search + artist discovery) first!
        val personalPlaylistCards = personalSections
            .filter { it.kind == PersonalSection.Kind.TILES && it.tiles.isNotEmpty() }
            .mapNotNull { sec ->
                sec.tiles.firstOrNull()?.let { tile ->
                    FeaturedItem(
                        id = "feat_pers_${tile.browseId}",
                        browseId = tile.browseId,
                        eyebrow = sec.title,
                        title = tile.title,
                        subtitle = tile.subtitle,
                        art = tile.thumbnailUrl.hiRes(),
                        seed = Color(0xFF23293A),
                    )
                }
            }

        val personalMixCards = personalSections
            .filter { it.kind == PersonalSection.Kind.TRACKS && it.tracks.size >= 4 }
            .take(2)
            .map { sec -> mix("feat_${sec.id}", sec.subtitle.ifBlank { "Made for You" }, sec.title, sec.tracks) }

        val spotifySlides = spotifyHomeSections.take(2).mapNotNull { section ->
            section.playlists.firstOrNull()?.let { album ->
                FeaturedItem(
                    id = "feat_spot_${album.id}",
                    eyebrow = section.title,
                    title = album.title,
                    subtitle = album.artist,
                    art = album.coverUrl,
                    seed = Color(0xFF1DB954)
                )
            }
        }

        val globalPlaylistCards = homeShelves.mapNotNull { shelf ->
            shelf.playlists.firstOrNull()?.let { pl ->
                FeaturedItem(
                    id = "feat_pl_${pl.browseId}", browseId = pl.browseId, eyebrow = shelf.title,
                    title = pl.title, subtitle = pl.subtitle,
                    art = pl.thumbnailUrl.hiRes(), seed = Color(0xFF1E3A2B),
                )
            }
        }

        buildList {
            if (personalized.isNotEmpty()) add(mix("feat_personalized", "Made for You", "Your Daily Mix", personalized))
            addAll(personalPlaylistCards.take(3))
            addAll(personalMixCards)
            addAll(spotifySlides)
            if (speedDial.isNotEmpty()) add(mix("feat_speed", "On Repeat", "Your Quick Picks", speedDial))
            if (recent.size >= 4) add(mix("feat_recent", "Jump Back In", "Recently Played", recent))
            addAll(globalPlaylistCards.take(2))
        }.distinctBy { it.id }.take(8)
    }

    fun PersonalSection.toHomeShelf(): HomeShelf = when (kind) {
        PersonalSection.Kind.TRACKS, PersonalSection.Kind.CHART -> HomeShelf(
            id = id,
            title = title,
            style = ShelfStyle.Songs,
            items = tracks.take(12).map { t ->
                HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(200))
            }
        )
        PersonalSection.Kind.ARTISTS -> HomeShelf(
            id = id,
            title = title,
            style = ShelfStyle.Artists,
            items = tiles.map { tile ->
                HomeItem(tile.browseId, tile.title, tile.subtitle.ifBlank { "Artist" }, tile.thumbnailUrl.hiRes(400), circle = true)
            }
        )
        PersonalSection.Kind.TILES -> HomeShelf(
            id = id,
            title = title,
            style = ShelfStyle.Cards,
            items = tiles.map { tile ->
                HomeItem(tile.browseId, tile.title, tile.subtitle, tile.thumbnailUrl.hiRes(400))
            }
        )
    }

    val shelvesList = remember(dataSigKey, SpotifyAuthManager.isLoggedIn) {
        // When a Mood/Vibe pill is active, render ONLY that mood's live shelves!
        if (selectedMood != null) {
            return@remember moodSections.map { it.toHomeShelf() }
        }

        val list = mutableListOf<HomeShelf>()
        val seenTitles = HashSet<String>()
        fun addUnique(shelf: HomeShelf) {
            if (shelf.items.isNotEmpty() && seenTitles.add(shelf.title.lowercase().trim())) {
                list.add(shelf)
            }
        }

        // 1. Personalized Mix & Quick Picks (user's immediate listening loop)
        if (personalized.isNotEmpty()) {
            addUnique(
                HomeShelf(
                    id = SHELF_PERSONALIZED,
                    title = "Picked for You",
                    style = ShelfStyle.Songs,
                    items = personalized.take(12).map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(200)) }
                )
            )
        }
        if (recent.isNotEmpty()) {
            addUnique(
                HomeShelf(
                    id = SHELF_RECENT,
                    title = "Jump Back In",
                    items = recent.map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(400)) }
                )
            )
        }

        // 2. Dynamic PersonalHome shelves (Time-of-day playlists, Your Top Artists, Because you listened to X,
        //    Inspired by your searches, Fresh Mixes, YouTube Music FEmusic_home, New Releases)
        personalSections.forEach { sec -> addUnique(sec.toHomeShelf()) }

        // 3. Synced Playlists (Spotify + YouTube)
        val allPlaylists = PlaylistManager.playlists.value.filter { it.id != "spotify_liked" }
        if (allPlaylists.isNotEmpty()) {
            addUnique(
                HomeShelf(
                    id = "shelf_synced_all_playlists",
                    title = "Your Synced Playlists",
                    items = allPlaylists.map { pl ->
                        val isSpot = pl.id.startsWith("spotify_")
                        HomeItem(
                            id = pl.id,
                            title = pl.title,
                            subtitle = if (pl.tracks.isNotEmpty()) "${pl.tracks.size} songs \u2022 ${if (isSpot) "Spotify" else "YouTube"}" else if (isSpot) "Spotify" else "YouTube",
                            art = pl.coverUrl.ifBlank { pl.tracks.firstOrNull()?.thumbnailUrl.orEmpty() }.hiRes(400),
                            seed = if (isSpot) Color(0xFF1DB954) else Color(0xFFFF0000),
                        )
                    }
                )
            )
        }

        // 4. Spotify Home Recommendation Shelves
        spotifyHomeSections.forEach { section ->
            if (section.playlists.isNotEmpty()) {
                addUnique(
                    HomeShelf(
                        id = "shelf_spot_${section.title}",
                        title = section.title,
                        items = section.playlists.map { album ->
                            val isArtist = album.id.startsWith("spotify_artist_") || album.year == "Artist"
                            HomeItem(album.id, album.title, album.artist, album.coverUrl, Color(0xFF1DB954), circle = isArtist)
                        }
                    )
                )
            }
        }

        // 5. Speed Dial Quick Picks
        if (quick.isNotEmpty()) {
            addUnique(
                HomeShelf(
                    id = SHELF_QUICK,
                    title = "Quick Picks",
                    style = ShelfStyle.Songs,
                    items = quick.map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(200)) }
                )
            )
        }

        // 6. Personalized Music Videos (from user's top artists — zero hardcoded fallback videos)
        if (personalizedVideos.isNotEmpty()) {
            addUnique(
                HomeShelf(
                    id = "shelf_music_videos",
                    title = "Music Videos for You",
                    style = ShelfStyle.Videos,
                    items = personalizedVideos.map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl) }
                )
            )
        }

        // 7. Rotating Global & Genre Playlists from HomeCache
        homeShelves.forEach { shelf ->
            if (shelf.playlists.isNotEmpty()) {
                addUnique(
                    HomeShelf(
                        id = "shelf_${shelf.title}",
                        title = shelf.title,
                        items = shelf.playlists.map { tile ->
                            HomeItem(tile.browseId, tile.title, tile.subtitle, tile.thumbnailUrl.hiRes(400))
                        }
                    )
                )
            }
        }
        list
    }

    val mainHaze = remember { HazeState() }

    val playFeatured: (FeaturedItem) -> Unit = { item ->
        val id = item.trackId
        val tIdx = trending.indexOfFirst { it.id == id }
        val sIdx = speedDial.indexOfFirst { it.id == id }
        when {
            item.browseId != null -> scope.launch {
                val tracks = withContext(Dispatchers.IO) { InnerTubeEngine.getPlaylistTracks(item.browseId) }
                if (tracks.isNotEmpty()) onTrackSelected(tracks, 0)
                else Toast.makeText(context, "Could not load playlist songs", Toast.LENGTH_SHORT).show()
            }
            item.tracks.isNotEmpty() -> onTrackSelected(item.tracks, 0)
            tIdx >= 0 -> onTrackSelected(trending, tIdx)
            sIdx >= 0 -> onTrackSelected(speedDial, sIdx)
            speedDial.isNotEmpty() -> onTrackSelected(speedDial, 0)
        }
    }

    HomeScreen(
        featured = if (selectedMood == null) featuredItems else emptyList(),
        shelves = shelvesList,
        profileAvatar = SpotifyAuthManager.userAvatar.orEmpty(),
        haze = mainHaze,
        moodChips = moodChips,
        selectedMood = selectedMood,
        isMoodLoading = isMoodLoading,
        onSelectMood = { chip -> scope.launch { PersonalHome.selectMood(chip) } },
        onFreshDiscovery = {
            scope.launch {
                PersonalHome.load(force = true, context = context)
                HomeCache.load(force = true)
                mixRefreshToken++
            }
        },
        onDismissItem = { id -> PersonalHome.dismissItem(id) },
        onPlayFeatured = playFeatured,
        onRefreshMix = { mixRefreshToken++ },
        onSync = {
            scope.launch {
                PersonalHome.load(force = true, context = context)
                if (SpotifyAuthManager.isLoggedIn) {
                    SpotifySync.start(context)
                    spotifyHomeSections = SpotifyRepository.getHomeScreenSections(forceRefresh = true)
                }
            }
        },
        onOpenFeatured = { item ->
            when {
                item.tracks.isNotEmpty() -> onAlbumSelected(
                    Album(
                        id = item.id, title = item.title, artist = item.subtitle,
                        coverUrl = (item.collage.firstOrNull() ?: item.art).toString(),
                        year = "Mix", tracks = item.tracks,
                    )
                )
                item.trackId != null -> playFeatured(item)
                else -> onAlbumSelected(
                    Album(
                        id = item.browseId ?: item.id, title = item.title, artist = item.subtitle,
                        coverUrl = item.art.toString(), year = "Playlist", tracks = emptyList(),
                    )
                )
            }
        },
        onOpenItem = { item, shelf ->
            val queue = when (shelf.id) {
                SHELF_RECENT -> recent
                SHELF_PERSONALIZED -> personalized
                SHELF_QUICK -> quick
                else -> dynamicTrackQueues[shelf.id].orEmpty()
            }
            val idx = queue.indexOfFirst { it.id == item.id }
            when {
                idx >= 0 -> onTrackSelected(queue, idx)
                item.circle || item.id.startsWith("spotify_artist_") || item.id.startsWith("UC") -> onArtistSelected(
                    Artist(id = item.id, name = item.title, imageUrl = item.art?.toString().orEmpty())
                )
                item.id.startsWith("spotify_") -> {
                    val playlist = PlaylistManager.playlists.value.firstOrNull { it.id == item.id }
                    onAlbumSelected(
                        playlist?.toAlbum() ?: Album(
                            id = item.id, title = item.title, artist = item.subtitle,
                            coverUrl = item.art?.toString().orEmpty(), year = "Spotify", tracks = emptyList()
                        )
                    )
                }
                shelf.style == ShelfStyle.Songs || shelf.style == ShelfStyle.Videos -> {
                    val track = Track(item.id, item.title, item.subtitle, item.art.toString())
                    if (shelf.style == ShelfStyle.Videos) SettingsManager.updateMusicVideoEnabled(true)
                    onTrackSelected(listOf(track), 0)
                }
                else -> onAlbumSelected(
                    Album(
                        id = item.id, title = item.title, artist = item.subtitle,
                        coverUrl = item.art.toString(), year = "Playlist", tracks = emptyList()
                    )
                )
            }
        },
        hasUpdateAvailable = hasUpdateAvailable,
        onOpenUpdate = onOpenUpdate,
        onProfile = onOpenSettings,
    )
}

// ---------- Screen ----------

@Composable
fun HomeScreen(
    featured: List<FeaturedItem>,
    shelves: List<HomeShelf>,
    profileAvatar: Any?,
    haze: HazeState,
    moodChips: List<GenreChip> = emptyList(),
    selectedMood: String? = null,
    isMoodLoading: Boolean = false,
    onSelectMood: (GenreChip?) -> Unit = {},
    onFreshDiscovery: () -> Unit = {},
    onDismissItem: (String) -> Unit = {},
    hasUpdateAvailable: Boolean = false,
    onPlayFeatured: (FeaturedItem) -> Unit,
    onOpenFeatured: (FeaturedItem) -> Unit,
    onOpenItem: (HomeItem, HomeShelf) -> Unit,
    onRefreshMix: () -> Unit = {},
    onOpenShelf: (HomeShelf) -> Unit = {},
    onSync: () -> Unit = {},
    onOpenUpdate: () -> Unit = {},
    onProfile: () -> Unit = {},
    bottomInset: Dp = 190.dp,
) {
    val context = LocalContext.current
    val songMenuState = rememberSongMenuState()
    var recommendationFeedbackTrackId by remember { mutableStateOf<String?>(null) }
    val pager = rememberPagerState(pageCount = { featured.size })
    val listState = rememberLazyListState()
    val showInlineBar by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 140 }
    }

    var isRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(haze)) {
            AmbientTint(pager, featured, Modifier.fillMaxSize())

            @OptIn(ExperimentalMaterial3Api::class)
            val pullToRefreshState = rememberPullToRefreshState()
            if (pullToRefreshState.isRefreshing) {
                LaunchedEffect(true) {
                    isRefreshing = true
                    withContext(Dispatchers.IO) {
                        HomeCache.load(force = true)
                    }
                    onRefreshMix()
                    onSync()
                    delay(800)
                    isRefreshing = false
                    pullToRefreshState.endRefresh()
                    Toast.makeText(context, "Feed refreshed", Toast.LENGTH_SHORT).show()
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(pullToRefreshState.nestedScrollConnection)
            ) {
                val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarDissolve(),
                    contentPadding = PaddingValues(top = statusBarTopPadding + 12.dp, bottom = bottomInset)
                ) {
                item(key = "home_header") {
                    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
                    val greeting = remember(hour) {
                        when (hour) {
                            in 5..11 -> "Good morning"
                            in 12..17 -> "Good afternoon"
                            else -> "Good evening"
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp, end = 20.dp, top = 6.dp, bottom = 14.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth(0.68f)) {
                            Text(
                                text = greeting,
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Listen Now",
                                color = Color.White,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.6).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (moodChips.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(end = 18.dp)
                            ) {
                                item(key = "mood_all") {
                                    GlassPill(
                                        selected = selectedMood == null,
                                        sampleBackdrop = false,
                                        onClick = { onSelectMood(null) },
                                        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "For You",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = if (selectedMood == null) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }

                                item(key = "mood_fresh") {
                                    GlassPill(
                                        selected = false,
                                        sampleBackdrop = false,
                                        onClick = {
                                            onSelectMood(null)
                                            onFreshDiscovery()
                                            Toast.makeText(context, "Loading fresh playlists...", Toast.LENGTH_SHORT).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = "Fresh playlists",
                                            tint = Color(0xFFFA233B),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Fresh", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                items(moodChips, key = { "mood_${it.title}" }) { chip ->
                                    val active = selectedMood == chip.title
                                    GlassPill(
                                        selected = active,
                                        sampleBackdrop = false,
                                        onClick = { onSelectMood(if (active) null else chip) },
                                        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = chip.title,
                                            color = if (active) Color.White else Color.White.copy(alpha = 0.80f),
                                            fontSize = 13.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (featured.isNotEmpty()) {
                    item(key = "home_featured_carousel") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HorizontalPager(
                                state = pager,
                                contentPadding = PaddingValues(horizontal = 24.dp),
                                pageSpacing = 14.dp,
                                beyondViewportPageCount = 1,
                            ) { page ->
                                val pageOffset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                FeaturedCard(
                                    item = featured[page],
                                    pageOffset = pageOffset,
                                    onPlay = { onPlayFeatured(featured[page]) },
                                    onClick = { onOpenFeatured(featured[page]) },
                                    onRefresh = if (featured[page].id == "feat_personalized") onRefreshMix else null,
                                )
                            }
                            PagerDots(pager, Modifier.padding(top = 14.dp))
                        }
                    }
                }

                items(
                    items = shelves,
                    key = { it.id },
                    contentType = { it.style }
                ) { shelf ->
                    Box(Modifier.fillMaxWidth().animateItem()) {
                        Shelf(
                            shelf = shelf,
                            onOpenItem = { onOpenItem(it, shelf) },
                            onOpenShelf = onOpenShelf,
                            onMoreItem = { item ->
                                recommendationFeedbackTrackId =
                                    if (shelf.id == SHELF_PERSONALIZED) item.id else null
                                songMenuState.show(
                                    Track(
                                        id = item.id,
                                        title = item.title,
                                        artist = item.subtitle,
                                        thumbnailUrl = item.art?.toString().orEmpty()
                                    )
                                )
                            }
                        )
                    }
                }
                }

                @OptIn(ExperimentalMaterial3Api::class)
                PullToRefreshContainer(
                    state = pullToRefreshState,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        }

        // 2. Floating Live-Glass Top Action Cluster (Sibling OUTSIDE .haze(haze) -> zero self-blur)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 14.dp, end = 18.dp)
        ) {
            if (hasUpdateAvailable) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.ACCENT,
                            haze = haze,
                            accent = Color(0xFF1ED760),
                            sampleBackdrop = true
                        )
                        .bouncyClick(onOpenUpdate),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = "Software Update Available",
                        tint = Color(0xFF1ED760),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = haze,
                        sampleBackdrop = true
                    )
                    .bouncyClick(onSync),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = "Sync feed",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(19.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = haze,
                        sampleBackdrop = true
                    )
                    .border(
                        width = 0.85.dp,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.42f),
                                Color.White.copy(alpha = 0.08f)
                            )
                        ),
                        shape = CircleShape
                    )
                    .bouncyClick(onProfile),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        SongMenuHost(
            state = songMenuState,
            actions = SongMenuActions(
                onPlayNext = { trk ->
                    QueueManager.addNext(trk)
                    Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
                },
                onPlayLast = { trk ->
                    QueueManager.addTrack(trk)
                    Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
                },
                onAddToLibrary = { trk ->
                    LikedSongsManager.toggleLike(trk)
                    Toast.makeText(context, "Added to Library", Toast.LENGTH_SHORT).show()
                },
                onToggleFavorite = { trk ->
                    LikedSongsManager.toggleLike(trk)
                    val isFav = LikedSongsManager.isLiked(trk)
                    Toast.makeText(
                        context,
                        if (isFav) "Added to Favorites" else "Removed from Favorites",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onSuggestLess = { trk ->
                    if (recommendationFeedbackTrackId == trk.id) {
                        TasteProfileManager.markTrackNotForMe(trk)
                        TasteProfileManager.flush()
                        onDismissItem(trk.id)
                        Toast.makeText(context, "Got it! Showing less like this.", Toast.LENGTH_SHORT).show()
                    } else {
                        onDismissItem(trk.id)
                        Toast.makeText(context, "Feedback recorded", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        )
    }
}

// ---------- Inner Components ----------

@Composable
private fun FeaturedCard(
    item: FeaturedItem,
    pageOffset: Float,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    onRefresh: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val cardHaze = remember { HazeState() }
    val cardShape = RoundedCornerShape(26.dp)

    val absOffset = abs(pageOffset).coerceIn(0f, 1f)
    val scale = 1f - (absOffset * 0.055f)
    val alpha = 1f - (absOffset * 0.22f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.04f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(cardShape)
            .background(item.seed)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.16f)
                    )
                ),
                shape = cardShape
            )
            .bouncyClick(onClick)
    ) {
        // 1. Parallax Artwork Layer (local Haze source ONLY -> real glass blur with zero self-blur)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(cardHaze)
        ) {
            val parallaxModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.12f
                    scaleY = 1.12f
                    translationX = pageOffset * 42f
                }

            if (item.collage.size >= 4) {
                Column(modifier = parallaxModifier) {
                    Row(Modifier.weight(1f)) {
                        AsyncImage(item.collage[0], null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                        AsyncImage(item.collage[1], null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                    }
                    Row(Modifier.weight(1f)) {
                        AsyncImage(item.collage[2], null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                        AsyncImage(item.collage[3], null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop)
                    }
                }
            } else {
                AsyncImage(
                    model = item.art,
                    contentDescription = item.title,
                    modifier = parallaxModifier,
                    contentScale = ContentScale.Crop,
                )
            }

            // Soft vignette for contrast without muddying the artwork center
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.22f),
                            0.42f to Color.Transparent,
                            0.76f to Color.Black.copy(alpha = 0.38f),
                            1.00f to Color.Black.copy(alpha = 0.72f),
                        )
                    )
            )
        }

        // 2. Top Row: Frosted Eyebrow Pill + Optional Refresh Circle
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.eyebrow.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = cardHaze,
                            sampleBackdrop = true
                        )
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = item.eyebrow.uppercase(),
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }

            if (onRefresh != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = cardHaze,
                            sampleBackdrop = true
                        )
                        .bouncyClick {
                            onRefresh()
                            Toast.makeText(context, "Refreshing mix...", Toast.LENGTH_SHORT).show()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh mix",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // 3. Bottom Frosted Glass Footer Deck (Title + Subtitle + Crisp Play Button)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
                .appGlass(
                    shape = RoundedCornerShape(18.dp),
                    tier = GlassTier.CHROME,
                    haze = cardHaze,
                    sampleBackdrop = true
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.subtitle,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // High-contrast tactile white Play button inside the glass deck
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .bouncyClick(onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.Black,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun PagerDots(pager: PagerState, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pager.pageCount) { i ->
            val active = i == pager.currentPage
            val width by animateDpAsState(
                targetValue = if (active) 22.dp else 6.dp,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                label = "dotWidth"
            )
            Box(
                Modifier
                    .width(width)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) Color.White.copy(alpha = 0.95f)
                        else Color.White.copy(alpha = 0.24f)
                    ),
            )
        }
    }
}

/** Hairline divider + bold title + chevron, like Apple Music's section headers. */
@Composable
private fun Shelf(
    shelf: HomeShelf,
    onOpenItem: (HomeItem) -> Unit,
    onOpenShelf: (HomeShelf) -> Unit,
    onMoreItem: (HomeItem) -> Unit = {}
) {
    Column(Modifier.padding(top = 28.dp)) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(0.5.dp)
                .background(Color.White.copy(alpha = 0.14f)),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .bouncyClick { onOpenShelf(shelf) }
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                shelf.title,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(0.45f),
                modifier = Modifier.size(22.dp)
            )
        }
        when (shelf.style) {
            ShelfStyle.Songs -> SongsShelf(shelf, onOpenItem, onMoreItem)
            ShelfStyle.Artists -> CardsRow(shelf, onOpenItem, size = 138.dp)
            ShelfStyle.Cards -> CardsRow(shelf, onOpenItem, size = 150.dp)
            ShelfStyle.Videos -> VideosRow(shelf, onOpenItem)
        }
    }
}

@Composable
private fun VideosRow(shelf: HomeShelf, onOpenItem: (HomeItem) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(shelf.items, key = { it.id }) { item ->
            Column(
                Modifier
                    .width(220.dp)
                    .bouncyClick { onOpenItem(item) }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .background(item.seed.shade(0.5f))
                ) {
                    AsyncImage(
                        model = item.art,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CardsRow(shelf: HomeShelf, onOpenItem: (HomeItem) -> Unit, size: Dp) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(shelf.items, key = { it.id }) { item ->
            ShelfCard(item, size) { onOpenItem(item) }
        }
    }
}

@Composable
private fun ShelfCard(item: HomeItem, size: Dp, onClick: () -> Unit) {
    val shape = if (item.circle) CircleShape else RoundedCornerShape(14.dp)
    val align = if (item.circle) TextAlign.Center else TextAlign.Start
    Column(
        Modifier.width(size).bouncyClick(onClick),
        horizontalAlignment = if (item.circle) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
                .background(item.seed.shade(0.5f))
        ) {
            AsyncImage(
                model = item.art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = item.subtitle,
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align,
        )
    }
}

/** Swipeable pages of 4 song rows each, snapping like Apple Music's song lists. */
@Composable
private fun SongsShelf(
    shelf: HomeShelf,
    onOpenItem: (HomeItem) -> Unit,
    onMoreItem: (HomeItem) -> Unit = {}
) {
    val pages = remember(shelf.items) { shelf.items.chunked(4) }
    if (pages.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { pages.size })

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 20.dp),
        pageSpacing = 14.dp,
    ) { pageIdx ->
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
        ) {
            pages[pageIdx].forEachIndexed { idx, item ->
                if (idx > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 74.dp, end = 14.dp),
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.08f)
                    )
                }
                SongRowItem(
                    item = item,
                    onClick = { onOpenItem(item) },
                    onMoreClick = { onMoreItem(item) }
                )
            }
        }
    }
}

@Composable
private fun SongRowItem(
    item: HomeItem,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .bouncyClick(onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.art,
            contentDescription = null,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(item.seed.shade(0.5f)),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                item.subtitle,
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "More options",
                tint = Color.White.copy(alpha = 0.6f),
            )
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\HomeScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\LandscapeVideoHud.kt =====
package com.deep.musicplayer.ui.applemusic

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.ui.player.VideoScaleMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LandscapeVideoHud(
    title: String,
    artist: String,
    durationMs: Long,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPrevClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onCloseClick: () -> Unit,
    scaleMode: VideoScaleMode = VideoScaleMode.FIT,
    onScaleModeClick: () -> Unit = {},
    qualityLabel: String? = null,
    onQualityClick: () -> Unit = {},
    syncedLines: List<Pair<Long, String>> = emptyList(),
    onSetPlaybackSpeed: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val hostWindow = remember(context) { context.findHostActivity()?.window }

    var isVisible by remember { mutableStateOf(true) }
    var showFloatingLyrics by remember { mutableStateOf(true) }
    var isBoosted2x by remember { mutableStateOf(false) }
    var suppressNextTap by remember { mutableStateOf(false) }

    var activeMeterLabel by remember { mutableStateOf<String?>(null) }
    var activeMeterFraction by remember { mutableFloatStateOf(0.5f) }

    val activeLyricLine by remember(syncedLines, showFloatingLyrics) {
        derivedStateOf {
            if (!showFloatingLyrics || syncedLines.isEmpty()) return@derivedStateOf null
            val pos = positionProvider()
            syncedLines.lastOrNull { it.first <= pos }?.second?.takeIf { it.isNotBlank() }
        }
    }

    fun bumpHud() {
        isVisible = true
    }

    LaunchedEffect(isVisible, isPlaying) {
        if (isVisible && isPlaying) {
            delay(3500)
            isVisible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(durationMs, isPlaying) {
                detectTapGestures(
                    onPress = {
                        val boostJob = scope.launch {
                            delay(380L)
                            if (isPlaying) {
                                isBoosted2x = true
                                suppressNextTap = true
                                onSetPlaybackSpeed(2.0f)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        tryAwaitRelease()
                        boostJob.cancel()
                        if (isBoosted2x) {
                            isBoosted2x = false
                            onSetPlaybackSpeed(1.0f)
                        }
                    },
                    onTap = {
                        if (suppressNextTap) {
                            suppressNextTap = false
                            return@detectTapGestures
                        }
                        isVisible = !isVisible
                    },
                    onDoubleTap = { offset ->
                        val deltaMs = if (offset.x < size.width / 2f) -10_000L else 10_000L
                        val target = (positionProvider() + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
                        onSeek(target)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bumpHud()
                    },
                )
            }
            .pointerInput(Unit) {
                var draggingLeft = false
                var currentLevel = 0.5f

                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        draggingLeft = startOffset.x < size.width / 2f
                        if (draggingLeft) {
                            val current = hostWindow?.attributes?.screenBrightness ?: -1f
                            currentLevel = if (current in 0f..1f) current else 0.5f
                            activeMeterLabel = "Brightness"
                        } else {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            currentLevel = curVol.toFloat() / maxVol.toFloat()
                            activeMeterLabel = "Volume"
                        }
                        activeMeterFraction = currentLevel
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val delta = -dragAmount / (size.height * 0.65f)
                        currentLevel = (currentLevel + delta).coerceIn(0.01f, 1f)
                        activeMeterFraction = currentLevel

                        if (draggingLeft) {
                            hostWindow?.let { win ->
                                val params = win.attributes
                                params.screenBrightness = currentLevel
                                win.attributes = params
                            }
                        } else {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val targetVol = (currentLevel * maxVol).toInt().coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                        }
                    },
                    onDragEnd = { activeMeterLabel = null },
                    onDragCancel = { activeMeterLabel = null },
                )
            }
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .padding(32.dp)
            ) {
                // Top Right Controls
                Row(
                    modifier = Modifier.align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CinemaGlassPill(
                        text = if (showFloatingLyrics) "CC On" else "CC Off",
                        onClick = {
                            bumpHud()
                            showFloatingLyrics = !showFloatingLyrics
                        }
                    )
                    if (!qualityLabel.isNullOrBlank()) {
                        CinemaGlassPill(
                            text = qualityLabel,
                            onClick = {
                                bumpHud()
                                onQualityClick()
                            }
                        )
                    }
                    CinemaGlassPill(
                        text = scaleMode.shortLabel,
                        onClick = {
                            bumpHud()
                            onScaleModeClick()
                        }
                    )
                    CinemaGlassCircle(
                        icon = Icons.Rounded.Close,
                        onClick = onCloseClick
                    )
                }

                // Bottom Left Title & Artist
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 80.dp)
                        .fillMaxWidth(0.5f)
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CinemaGlassCircle(
                        icon = Icons.Rounded.FastRewind,
                        size = 64.dp,
                        iconSize = 32.dp,
                        onClick = onPrevClick
                    )
                    CinemaGlassCircle(
                        icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        size = 80.dp,
                        iconSize = 40.dp,
                        onClick = onPlayPauseClick
                    )
                    CinemaGlassCircle(
                        icon = Icons.Rounded.FastForward,
                        size = 64.dp,
                        iconSize = 32.dp,
                        onClick = onNextClick
                    )
                }

                // Bottom Scrubber
                LandscapeScrubberRow(
                    durationMs = durationMs,
                    positionProvider = positionProvider,
                    onSeek = {
                        onSeek(it)
                        bumpHud()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        // Hold-to-2x Speed Pill (Top Center)
        AnimatedVisibility(
            visible = isBoosted2x,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp),
        ) {
            CinemaGlassPill(
                text = "2.0× Speed",
                onClick = {},
            )
        }

        // Brightness / Volume Vertical Meter Pill (Center)
        AnimatedVisibility(
            visible = activeMeterLabel != null,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            val isBrightness = activeMeterLabel == "Brightness"
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.64f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isBrightness) Icons.Rounded.Brightness6 else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = activeMeterLabel,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(activeMeterFraction.coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
                Text(
                    text = "${(activeMeterFraction * 100).toInt()}%",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Floating Synced Lyrics Caption Bar (shifts above the scrubber when HUD is open)
        AnimatedVisibility(
            visible = activeLyricLine != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 48.dp,
                    end = 48.dp,
                    bottom = if (isVisible) 104.dp else 22.dp,
                ),
        ) {
            Text(
                text = activeLyricLine.orEmpty(),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.54f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LandscapeScrubberRow(
    durationMs: Long,
    positionProvider: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var sliderPos by remember { mutableStateOf<Float?>(null) }
    var currentPos by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            currentPos = positionProvider()
            delay(250)
        }
    }

    val displayPos = sliderPos?.let { (it * durationMs).toLong() } ?: currentPos

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = formatLandscapeTime(displayPos),
            color = Color.White,
            fontSize = 14.sp
        )

        Slider(
            value = if (durationMs > 0) displayPos.toFloat() / durationMs.toFloat() else 0f,
            onValueChange = { sliderPos = it },
            onValueChangeFinished = {
                sliderPos?.let {
                    onSeek((it * durationMs).toLong())
                    sliderPos = null
                }
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
            ),
            modifier = Modifier.weight(1f)
        )

        Text(
            text = formatLandscapeTime(durationMs),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 14.sp
        )
    }
}

@Composable
fun CinemaGlassCircle(
    icon: ImageVector,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun CinemaGlassPill(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SeekBurstBadge() {
    // Placeholder if needed
}

fun formatLandscapeTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return String.format("%d:%02d", m, s)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\LandscapeVideoHud.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\LiquidGlassQueueOverlay.kt =====
@file:OptIn(ExperimentalFoundationApi::class)

package com.deep.musicplayer.ui.applemusic

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeState

/**
 * Liquid Glass Queue Overlay with 120Hz GPU-only animation:
 * - Stationary live Haze backdrop fades on GPU alpha (zero RenderEffect translation stutter)
 * - Specular frosted glass sheet slides up with subtle scale + staggered inner reveal
 * - Hosts existing InlineQueueContent untouched so drag-to-reorder works natively
 */
@Composable
fun LiquidGlassQueueOverlay(
    ui: NowPlayingUi,
    displayArtist: String,
    seed: Color,
    haze: HazeState,
    topSafePadding: Dp,
    progressProvider: () -> Float,
    onDragFraction: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onClose: () -> Unit,
    queueContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sheetHeightPx by remember { mutableFloatStateOf(1600f) }

    val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    val glassTintTop = remember(seed) { seed.shade(0.24f, 0.30f) }
    val glassTintBottom = remember(seed) { seed.shade(0.08f, 0.18f) }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. STATIONARY LIVE FROSTED BACKDROP (Real Haze blur over video/artwork — GPU alpha only)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progressProvider().coerceIn(0f, 1f)
                    alpha = (p * 1.15f).coerceIn(0f, 1f)
                }
                .appGlass(
                    shape = RectangleShape,
                    tier = GlassTier.SHEET,
                    haze = haze,
                    sampleBackdrop = true,
                )
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                )
        )

        // 2. RISING LIQUID GLASS SHEET (Translucent smoked glass + specular rim over live blur)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxSize()
                .padding(top = topSafePadding + 10.dp)
                .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    val p = progressProvider().coerceIn(0f, 1f)
                    // Smooth cubic ease feel paired with spring physics
                    translationY = (1f - p) * (size.height * 0.92f)
                    val scale = 0.955f + (0.045f * p)
                    scaleX = scale
                    scaleY = scale
                    alpha = (p * 2.8f).coerceIn(0f, 1f)
                }
                .clip(sheetShape)
                // Luminous translucent glass fill — lets the blurred video glow through cleanly
                .background(
                    Brush.verticalGradient(
                        0.00f to glassTintTop.copy(alpha = 0.48f),
                        0.28f to Color(0xFF14141A).copy(alpha = 0.56f),
                        1.00f to glassTintBottom.copy(alpha = 0.72f),
                    )
                )
                // Specular top-edge refraction highlight
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = 0.36f),
                        0.12f to Color.White.copy(alpha = 0.14f),
                        0.55f to Color.White.copy(alpha = 0.04f),
                        1.00f to Color.Transparent,
                    ),
                    shape = sheetShape,
                )
        ) {
            // Subtle top-surface specular glass sheen
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.10f),
                            1.0f to Color.Transparent,
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                // 2a. Swipe-to-dismiss Grabber + Frosted Glass Now Playing Pill
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(sheetHeightPx) {
                            val tracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = { tracker.resetTracking() },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    if (sheetHeightPx > 0f) {
                                        onDragFraction(dragAmount / sheetHeightPx)
                                    }
                                },
                                onDragEnd = { onDragEnd(tracker.calculateVelocity().y) },
                                onDragCancel = { onDragEnd(0f) },
                            )
                        }
                        .padding(top = 10.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Glass grabber pill
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.42f))
                    )

                    Spacer(Modifier.height(12.dp))

                    // Liquid Glass Now-Playing Header Pill (tight SansSerif typography)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .appGlass(
                                shape = RoundedCornerShape(22.dp),
                                tier = GlassTier.CHROME,
                                sampleBackdrop = false,
                            )
                            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = ui.art,
                            contentDescription = ui.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(0.6.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(11.dp)),
                        )

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ui.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = (-0.25).sp,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee(),
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = displayArtist.replace(", ", " & "),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = (-0.15).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .bouncyClick(onPlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (ui.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .bouncyClick(onClose),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close queue",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.12f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )

                // 2b. Staggered Queue List Entrance (rises gently behind the sheet header)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .graphicsLayer {
                            val p = progressProvider().coerceIn(0f, 1f)
                            val reveal = ((p - 0.18f) / 0.82f).coerceIn(0f, 1f)
                            alpha = reveal
                            translationY = (1f - reveal) * 28.dp.toPx()
                        }
                ) {
                    queueContent()
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\LiquidGlassQueueOverlay.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\LyricMixRow.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface LyricMixState {
    object Idle : LyricMixState
    data class Building(val done: Int, val total: Int) : LyricMixState
    data class Ready(val links: Int, val songs: Int) : LyricMixState
    object NoLinks : LyricMixState
}

/** Pill shown under the Play / Shuffle row for Best Part Automix. */
@Composable
fun BestPartMixRow(
    isActive: Boolean,
    songCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = if (isActive) "⚡ Best Part Automix ON" else "⚡ Best Part Automix"
    val subtitle = if (isActive) {
        "Playing $songCount peak highlights with 5s DJ crossfades · tap to turn off"
    } else {
        "Start 5s before best part & DJ crossfade through peak highlights"
    }

    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) Color(0xFF00E676).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f))
            .bouncyClick(onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = if (isActive) Color(0xFF00E676) else Color.White,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Color.White.copy(alpha = 0.70f), fontSize = 12.sp)
        }
    }
}

@Composable
fun LyricMixRow(
    state: LyricMixState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = state is LyricMixState.Ready
    BestPartMixRow(
        isActive = active,
        songCount = (state as? LyricMixState.Ready)?.songs ?: 0,
        onClick = onClick,
        modifier = modifier
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\LyricMixRow.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\NowPlayingHero.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

enum class NowPlayingLayout { Card, Hero }

@Composable
fun NowPlaying(
    style: NowPlayingLayout,
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
    heroImage: Any? = null,
) {
    FullScreenCanvasPlayer(ui, seed, actions, modifier = modifier)
}

@Composable
fun NowPlayingHero(
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
    heroImage: Any? = null,
) {
    FullScreenCanvasPlayer(ui, seed, actions, modifier = modifier)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\NowPlayingHero.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\PlayerModels.kt =====
package com.deep.musicplayer.ui.applemusic

import com.deep.musicplayer.cleanYouTubeArt

data class NextUp(val trackId: String, val title: String, val art: Any?)

data class NowPlayingUi(
    val trackId: String,
    val title: String,
    val artist: String,
    val art: Any?,
    val isPlaying: Boolean,
    val positionMs: Long = 0L,
    val durationMs: Long,
    val isFavorite: Boolean = false,
    val next: NextUp? = null,
    val sourceSubtitle: String = "Quick picks",
    val positionProvider: () -> Long = { positionMs },
)

data class NowPlayingActions(
    val onPlayPause: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onSeek: (Long) -> Unit = {},
    val onToggleFavorite: () -> Unit = {},
    val onArtistClick: (String) -> Unit = {},
    val onMore: () -> Unit = {},
    val onLyrics: () -> Unit = {},
    val onDevices: () -> Unit = {},
    val onQueue: () -> Unit = {},
    val onEqualizer: () -> Unit = {},
    val onCollapse: () -> Unit = {},
    val onHome: () -> Unit = {},
    val onSearch: () -> Unit = {},
)

/**
 * Ask YouTube Music's image CDN for a bigger square instead of the tiny default.
 */
fun String?.hiRes(px: Int = 1200): String? {
    if (this == null) return null
    return cleanYouTubeArt(this, px) ?: this
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\PlayerModels.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\PlaylistMenu.kt =====
package com.deep.musicplayer.ui.applemusic

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.downloadTrackToDevice

@Stable
class PlaylistMenuState {
    var isVisible by mutableStateOf(false)
        private set
    fun show() { isVisible = true }
    fun dismiss() { isVisible = false }
}

@Composable
fun rememberPlaylistMenuState() = remember { PlaylistMenuState() }

@Composable
fun PlaylistMenuHost(
    state: PlaylistMenuState,
    title: String,
    artist: String,
    tracks: List<Track>,
) {
    if (!state.isVisible) return
    val context = LocalContext.current
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val userPlaylists = PlaylistManager.playlists.value

    Dialog(
        onDismissRequest = { state.dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable(onClick = { state.dismiss() }),
            contentAlignment = Alignment.TopEnd
        ) {
            val menuAlpha by animateFloatAsState(
                targetValue = 1f,
                animationSpec = tween(180),
                label = "menuAlpha"
            )
            val scale by animateFloatAsState(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 340f),
                label = "menuScale"
            )

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF1C1C1E).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                modifier = Modifier
                    .padding(top = 70.dp, end = 16.dp)
                    .width(260.dp)
                    .graphicsLayer {
                        alpha = menuAlpha
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable(enabled = false) {}
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    PlaylistMenuItem(
                        icon = Icons.Rounded.PlaylistAdd,
                        label = "Add to playlist",
                        onClick = { showPlaylistDialog = true }
                    )
                    PlaylistMenuItem(
                        icon = Icons.Rounded.QueuePlayNext,
                        label = "Play next",
                        onClick = {
                            state.dismiss()
                            QueueManager.addTracksNext(tracks)
                            Toast.makeText(context, "Added ${tracks.size} tracks to play next", Toast.LENGTH_SHORT).show()
                        }
                    )
                    PlaylistMenuItem(
                        icon = Icons.Rounded.PlaylistPlay,
                        label = "Add to queue",
                        onClick = {
                            state.dismiss()
                            QueueManager.appendTracks(tracks)
                            Toast.makeText(context, "Added ${tracks.size} tracks to queue", Toast.LENGTH_SHORT).show()
                        }
                    )
                    PlaylistMenuItem(
                        icon = Icons.Rounded.Download,
                        label = "Download all",
                        onClick = {
                            state.dismiss()
                            tracks.forEach { downloadTrackToDevice(context, it) }
                            Toast.makeText(context, "Downloading all ${tracks.size} tracks...", Toast.LENGTH_SHORT).show()
                        }
                    )
                    PlaylistMenuItem(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = {
                            state.dismiss()
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, "Check out '$title' by $artist on Lyra Music!")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Playlist"))
                        }
                    )
                }
            }
        }
    }

    if (showPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("Add to Playlist", color = Color.White) },
            text = {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            showPlaylistDialog = false
                            showCreateDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF1ED760))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create New Playlist", color = Color(0xFF1ED760), fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                    userPlaylists.forEach { pl ->
                        TextButton(
                            onClick = {
                                showPlaylistDialog = false
                                tracks.forEach { trk -> PlaylistManager.addTrackToPlaylist(pl.id, trk) }
                                Toast.makeText(context, "Added ${tracks.size} tracks to ${pl.title}", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(pl.title, color = Color.White, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistDialog = false }) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("Playlist name", color = Color.White.copy(alpha = 0.4f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF1ED760),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            val created = PlaylistManager.createPlaylist(newPlaylistName.trim())
                            val newId = created?.id ?: return@TextButton
                            tracks.forEach { trk -> PlaylistManager.addTrackToPlaylist(newId, trk) }
                            Toast.makeText(context, "Created playlist & added ${tracks.size} tracks", Toast.LENGTH_SHORT).show()
                            newPlaylistName = ""
                            showCreateDialog = false
                        }
                    }
                ) {
                    Text("Create", color = Color(0xFF1ED760), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }
}

@Composable
private fun PlaylistMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\PlaylistMenu.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\QueueSwipeAndUndo.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.GlassQueueTrackCard
import com.deep.musicplayer.RemovedQueueItem
import com.deep.musicplayer.Track
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableGlassQueueRow(
    itemKey: String,
    track: Track,
    isCurrent: Boolean,
    isDragging: Boolean,
    isAnyDragging: Boolean,
    canSwipeRemove: Boolean,
    restoreRevision: Int,
    accent: Color,
    dragHandleModifier: Modifier,
    onClick: () -> Unit,
    onSwipedToRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val latestOnRemove by rememberUpdatedState(onSwipedToRemove)
    var hasFiredRemoval by remember(itemKey, restoreRevision) { mutableStateOf(false) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            val allowed = canSwipeRemove && !isDragging && !isAnyDragging && !hasFiredRemoval
            if (target == SwipeToDismissBoxValue.EndToStart && allowed) {
                hasFiredRemoval = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                latestOnRemove()
                true
            } else {
                false
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.36f },
    )

    // Ensure restored items always return to Settled instead of staying stuck off-screen
    LaunchedEffect(itemKey, restoreRevision) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    val cardShape = RoundedCornerShape(18.dp)
    val swipeActive = canSwipeRemove && !isDragging && !isAnyDragging

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = swipeActive,
        backgroundContent = {
            val isArmed = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
            val showBg = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            if (showBg) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(cardShape)
                        .background(
                            if (isArmed) Color(0xFFFF453A).copy(alpha = 0.85f)
                            else Color(0xFFFF453A).copy(alpha = 0.30f)
                        )
                        .border(
                            width = 0.75.dp,
                            color = Color.White.copy(alpha = if (isArmed) 0.34f else 0.14f),
                            shape = cardShape,
                        )
                        .padding(end = 20.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (isArmed) "Release" else "Remove",
                            color = Color.White,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.15).sp,
                        )
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove from queue",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
    ) {
        GlassQueueTrackCard(
            track = track,
            isCurrent = isCurrent,
            isDragging = isDragging,
            accent = accent,
            dragHandleModifier = dragHandleModifier,
            onClick = { if (!isAnyDragging) onClick() },
        )
    }
}

/**
 * Floating 4-second Liquid Glass Undo pill with a shrinking progress bar.
 * Place aligned to BottomCenter inside the queue overlay root Box.
 */
@Composable
fun QueueUndoToast(
    pending: RemovedQueueItem?,
    accent: Color,
    modifier: Modifier = Modifier,
    durationMs: Int = 4_000,
    onUndo: (RemovedQueueItem) -> Unit,
    onTimeout: (Long) -> Unit,
) {
    val progress = remember { Animatable(1f) }
    val latestOnTimeout by rememberUpdatedState(onTimeout)

    LaunchedEffect(pending?.token) {
        val current = pending ?: return@LaunchedEffect
        progress.snapTo(1f)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
        )
        delay(40L)
        latestOnTimeout(current.token)
    }

    AnimatedVisibility(
        visible = pending != null,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(180)),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(180)),
        modifier = modifier,
    ) {
        val item = pending ?: return@AnimatedVisibility
        val pillShape = RoundedCornerShape(20.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(pillShape)
                .background(Color(0xFF1A1921).copy(alpha = 0.90f))
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.36f),
                            Color.White.copy(alpha = 0.10f),
                        )
                    ),
                    shape = pillShape,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp, top = 11.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Removed from queue",
                        color = Color.White.copy(alpha = 0.62f),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.1).sp,
                    )
                    Text(
                        text = item.track.title,
                        color = Color.White,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(10.dp))

                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.34f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.34f), CircleShape)
                        .bouncyClick { onUndo(item) }
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo remove",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Undo",
                        color = Color.White,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.1).sp,
                    )
                }
            }

            // Shrinking 4-second countdown indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.10f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                        .background(accent.copy(alpha = 0.92f)),
                )
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\QueueSwipeAndUndo.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\SizedHomeArtImage.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale

@Composable
fun SizedHomeArtImage(
    url: String?,
    contentDescription: String?,
    widthDp: Dp,
    heightDp: Dp = widthDp,
    allowRgb565: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val widthPx = remember(widthDp, density) { with(density) { widthDp.roundToPx().coerceAtLeast(1) } }
    val heightPx = remember(heightDp, density) { with(density) { heightDp.roundToPx().coerceAtLeast(1) } }

    val request = remember(url, widthPx, heightPx, allowRgb565) {
        ImageRequest.Builder(context)
            .data(url)
            .size(widthPx, heightPx)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(allowRgb565)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\SizedHomeArtImage.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\SongMenu.kt =====
package com.deep.musicplayer.ui.applemusic

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.ArtistRadioQueue
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.DownloadedSongsManager
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaybackQualityManager
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SleepTimerManager
import com.deep.musicplayer.TasteProfileManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.automix.AnalysisCache
import com.deep.musicplayer.automix.AutomixCompatibilityAnalyzer
import com.deep.musicplayer.automix.TrackAnalysis
import com.deep.musicplayer.downloadTrackToDevice
import com.deep.musicplayer.ui.components.HeldItem
import com.deep.musicplayer.ui.components.LongPressOrigin
import com.deep.musicplayer.ui.lyrics.LyricAdjustBottomSheet
import java.time.Year
import java.util.Locale

data class SongMenuContext(
    val inLibrary: Boolean = false,
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false,
    val hasAlbum: Boolean = true,
    val hasArtist: Boolean = true,
    val playlistName: String? = null,
    val showRecommendationFeedback: Boolean = false,
)

object MusicNavigator {
    var onOpenAlbum: ((Album) -> Unit)? = null
    var onOpenArtist: ((Artist) -> Unit)? = null
    var onOpenTogether: (() -> Unit)? = null
}

val defaultOnGoToAlbum: (Track) -> Unit = { trk ->
    val year = runCatching { Year.now().value.toString() }.getOrDefault("2026")
    val album = Album(
        id = "album_${trk.id}",
        title = trk.title,
        artist = trk.artist,
        coverUrl = trk.thumbnailUrl,
        year = year,
        tracks = listOf(trk)
    )
    MusicNavigator.onOpenAlbum?.invoke(album)
}

val defaultOnGoToArtist: (Track) -> Unit = { trk ->
    val artist = Artist(
        id = "artist_${trk.artist.lowercase()}",
        name = trk.artist,
        imageUrl = trk.thumbnailUrl
    )
    MusicNavigator.onOpenArtist?.invoke(artist)
}

data class SongMenuActions(
    val onPlayNext: (Track) -> Unit = {},
    val onPlayLast: (Track) -> Unit = {},
    val onAddToLibrary: (Track) -> Unit = {},
    val onAddToPlaylist: (Track) -> Unit = {},
    val onToggleFavorite: (Track) -> Unit = {},
    val onToggleDownload: (Track) -> Unit = {},
    val onGoToAlbum: (Track) -> Unit = defaultOnGoToAlbum,
    val onGoToArtist: (Track) -> Unit = defaultOnGoToArtist,
    val onEqualizer: (Track) -> Unit = {},
    val onStartStation: (Track) -> Unit = {},
    val onViewCredits: (Track) -> Unit = {},
    val onSpeedPitch: (Track) -> Unit = {},
    val onShare: (Track) -> Unit = {},
    val onSuggestLess: (Track) -> Unit = {},
    val onHideArtist: (Track) -> Unit = {},
    val onRemoveFromPlaylist: (Track) -> Unit = {},
    val onDeleteFromLibrary: (Track) -> Unit = {},
    val onPlayBestPart: (Track) -> Unit = {},
)

@Stable
class SongMenuState {
    var track by mutableStateOf<Track?>(null)
        private set
    fun show(t: Track) { track = t }
    fun dismiss() { track = null }
}

@Composable
fun rememberSongMenuState() = remember { SongMenuState() }

@Composable
fun SongMenuHost(
    state: SongMenuState,
    actions: SongMenuActions,
    onDismiss: () -> Unit = {},
    contextFor: (Track) -> SongMenuContext = { SongMenuContext() },
) {
    val track = state.track ?: return
    val ctx = remember(track.id) { contextFor(track) }
    val heldItem = remember(track.id) { LongPressOrigin.consume() }

    fun runAction(action: (Track) -> Unit) {
        state.dismiss()
        onDismiss()
        action(track)
    }

    AppleMusicContextMenuPopover(
        track = track,
        heldItem = heldItem,
        ctx = ctx,
        actions = actions,
        onDismiss = {
            state.dismiss()
            onDismiss()
        },
        runAction = ::runAction
    )
}

@Composable
fun AppleMusicContextMenuPopover(
    track: Track,
    heldItem: HeldItem?,
    ctx: SongMenuContext,
    actions: SongMenuActions,
    onDismiss: () -> Unit,
    runAction: ((Track) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val accent = LocalAppGlassAccent.current
    var isVisible by remember { mutableStateOf(false) }

    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showSongInfoDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showLyricsOffsetSheet by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var lyricsOffsetMs by remember { mutableLongStateOf(0L) }

    val userPlaylists = PlaylistManager.playlists.value
    val isLiked = LikedSongsManager.isLiked(track)
    val isDownloaded = DownloadedSongsManager.isDownloaded(track)

    val translationX by animateFloatAsState(
        targetValue = if (isVisible) 0f else 180f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
        label = "menuSlide"
    )
    val scale by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "menuScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(170),
        label = "menuAlpha"
    )

    LaunchedEffect(Unit) { isVisible = true }

    // Hide the main popover while a sub-dialog is open so two glass modals don't stack
    if (!showPlaylistDialog && !showCreatePlaylistDialog && !showSongInfoDialog && !showSleepTimerDialog && !showLyricsOffsetSheet) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = true
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f * alpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.CenterEnd
            ) {
                val cardShape = RoundedCornerShape(28.dp)
                // sampleBackdrop = false inside Dialog window prevents cross-window blank/self-blur
                Column(
                    modifier = Modifier
                        .width(316.dp)
                        .padding(end = 14.dp, top = 32.dp, bottom = 32.dp)
                        .graphicsLayer {
                            this.translationX = translationX
                            this.scaleX = scale
                            this.scaleY = scale
                            this.alpha = alpha
                        }
                        .appGlass(
                            shape = cardShape,
                            tier = GlassTier.DIALOG,
                            sampleBackdrop = false
                        )
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.08f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.25f)
                                )
                            ),
                            shape = cardShape
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 14.dp)
                ) {
                    // 0. Compact Track Preview Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val artUrl = heldItem?.artworkUrl?.takeIf { it.isNotBlank() } ?: track.thumbnailUrl
                        AsyncImage(
                            model = artUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(0.6.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(11.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track.artist,
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 1. Top Tactile Glass Action Grid: Like | Dislike | Share
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MenuTopActionButton(
                            icon = if (isLiked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            label = if (isLiked) "Liked" else "Like",
                            tint = if (isLiked) Color(0xFFFFD60A) else Color.White,
                            highlighted = isLiked,
                            modifier = Modifier.weight(1f)
                        ) {
                            runAction { trk ->
                                val nowLiked = !LikedSongsManager.isLiked(trk)
                                LikedSongsManager.toggleLike(trk)
                                Toast.makeText(
                                    context,
                                    if (nowLiked) "Added to Favorites" else "Removed from Favorites",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        MenuTopActionButton(
                            icon = Icons.Default.HeartBroken,
                            label = "Dislike",
                            tint = Color.White,
                            modifier = Modifier.weight(1f)
                        ) {
                            runAction { trk ->
                                if (LikedSongsManager.isLiked(trk)) {
                                    LikedSongsManager.toggleLike(trk)
                                }
                                TasteProfileManager.markTrackNotForMe(trk)
                                TasteProfileManager.flush()
                                actions.onSuggestLess(trk)
                                Toast.makeText(context, "Showing less like this", Toast.LENGTH_SHORT).show()
                            }
                        }

                        MenuTopActionButton(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            tint = Color.White,
                            modifier = Modifier.weight(1f)
                        ) {
                            runAction { trk -> shareTrack(context, trk) }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    SideMenuSeparator()

                    // 2. Playlists & Recommendations
                    SideMenuItemRow(
                        label = "Add to playlist",
                        icon = Icons.Rounded.PlaylistAdd
                    ) { showPlaylistDialog = true }

                    if (ctx.showRecommendationFeedback) {
                        SideMenuItemRow(
                            label = "Not for me",
                            icon = Icons.Default.HeartBroken
                        ) { runAction(actions.onSuggestLess) }

                        SideMenuItemRow(
                            label = "Hide ${track.artist}",
                            icon = Icons.Rounded.VisibilityOff
                        ) { runAction(actions.onHideArtist) }
                    }

                    SideMenuSeparator()

                    // 3. Queue & Playback Controls
                    SideMenuItemRow(
                        label = "Start radio",
                        icon = Icons.Rounded.RssFeed
                    ) {
                        runAction { trk ->
                            val radioQueue = ArtistRadioQueue(artistName = trk.artist, initialTrack = trk)
                            QueueManager.setQueue(radioQueue)
                            Toast.makeText(context, "Started ${trk.artist} Radio", Toast.LENGTH_SHORT).show()
                        }
                    }

                    SideMenuItemRow(
                        label = "Play Best Part",
                        icon = Icons.Rounded.Stars,
                        iconTint = accent
                    ) {
                        runAction { trk ->
                            val bestMs = BestPartCalculator.calculateBestPartMs(trk)
                            Toast.makeText(context, "Jumping to Best Part (${bestMs / 1000}s)", Toast.LENGTH_SHORT).show()
                            actions.onPlayBestPart(trk)
                        }
                    }

                    SideMenuItemRow(
                        label = "Play next",
                        icon = Icons.Rounded.QueuePlayNext
                    ) {
                        runAction { trk ->
                            QueueManager.addNext(trk)
                            Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
                        }
                    }

                    SideMenuItemRow(
                        label = "Add to queue",
                        icon = Icons.Rounded.QueueMusic
                    ) {
                        runAction { trk ->
                            QueueManager.addTrack(trk)
                            Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
                        }
                    }

                    SideMenuItemRow(
                        label = if (isDownloaded) "Downloaded" else "Download",
                        icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.ArrowCircleDown,
                        iconTint = if (isDownloaded) Color(0xFF30D158) else Color.White
                    ) {
                        runAction { trk ->
                            if (isDownloaded) {
                                Toast.makeText(context, "Track already downloaded offline", Toast.LENGTH_SHORT).show()
                            } else {
                                downloadTrackToDevice(context, trk)
                            }
                        }
                    }

                    if (isDownloaded) {
                        SideMenuItemRow(
                            label = "Remove download",
                            icon = Icons.Rounded.DeleteOutline,
                            iconTint = Color(0xFFFF453A)
                        ) {
                            runAction { trk ->
                                DownloadedSongsManager.removeDownloadedTrack(context, trk)
                                Toast.makeText(context, "Removed from offline storage", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    SideMenuSeparator()

                    // 4. Navigation & Info
                    SideMenuItemRow(
                        label = "Open album",
                        subtitle = track.title,
                        icon = Icons.Rounded.Album
                    ) { runAction(actions.onGoToAlbum) }

                    SideMenuItemRow(
                        label = "Open artist",
                        subtitle = track.artist,
                        icon = Icons.Rounded.Mic
                    ) { runAction(actions.onGoToArtist) }

                    SideMenuItemRow(
                        label = "Song Info",
                        icon = Icons.Rounded.Info
                    ) { showSongInfoDialog = true }

                    SideMenuSeparator()

                    // 5. Audio Tools
                    SideMenuItemRow(
                        label = "Equalizer & Sound Effects",
                        icon = Icons.Rounded.Equalizer
                    ) { runAction(actions.onEqualizer) }

                    SideMenuItemRow(
                        label = "Sleep timer",
                        subtitle = if (SleepTimerManager.isTimerRunning) "Timer active" else null,
                        icon = Icons.Rounded.Bedtime
                    ) { showSleepTimerDialog = true }

                    SideMenuItemRow(
                        label = "Lyrics offset",
                        icon = Icons.Rounded.Tune
                    ) { showLyricsOffsetSheet = true }

                    SideMenuItemRow(
                        label = "Copy debug log",
                        icon = Icons.Rounded.BugReport
                    ) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val logText = "Track: ${track.title} | Artist: ${track.artist} | ID: ${track.id} | Bitrate: ${PlaybackQualityManager.currentBitrateText}"
                        clipboard.setPrimaryClip(ClipData.newPlainText("Lyra Track Log", logText))
                        Toast.makeText(context, "Copied track log to clipboard", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
            }
        }
    }

    // ---------- Glass Sub-Dialogs ----------

    if (showPlaylistDialog) {
        Dialog(
            onDismissRequest = { showPlaylistDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text("Add to Playlist", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appGlass(shape = CircleShape, tier = GlassTier.ACCENT, sampleBackdrop = false)
                        .bouncyClick { showCreatePlaylistDialog = true }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create New Playlist", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (userPlaylists.isEmpty()) {
                    Text(
                        text = "No custom playlists yet. Create one above!",
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(userPlaylists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        val added = PlaylistManager.addTrackToPlaylist(playlist.id, track)
                                        val msg = if (added) "Added to ${playlist.title}" else "Already in ${playlist.title}"
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        showPlaylistDialog = false
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = playlist.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${playlist.tracks.size} songs",
                                    color = Color.White.copy(alpha = 0.58f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showPlaylistDialog = false }) {
                        Text("Close", color = Color.White.copy(alpha = 0.78f))
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        Dialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text("New Playlist", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (newPlaylistTitle.isEmpty()) {
                        Text("Playlist title...", color = Color.White.copy(alpha = 0.45f), fontSize = 15.sp)
                    }
                    BasicTextField(
                        value = newPlaylistTitle,
                        onValueChange = { newPlaylistTitle = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showCreatePlaylistDialog = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.65f))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = newPlaylistTitle.isNotBlank(),
                        onClick = {
                            val created = PlaylistManager.createPlaylist(newPlaylistTitle.trim())
                            if (created != null) {
                                PlaylistManager.addTrackToPlaylist(created.id, track)
                                Toast.makeText(context, "Added to ${created.title}", Toast.LENGTH_SHORT).show()
                            }
                            newPlaylistTitle = ""
                            showCreatePlaylistDialog = false
                            showPlaylistDialog = false
                            onDismiss()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                    ) {
                        Text("Create & Add", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Real Track Metadata Glass Info Dialog (replaces hardcoded fake stats)
    if (showSongInfoDialog) {
        val analysis = remember(track.id) { AnalysisCache.get(track.id) }
        val durationLabel = remember(track.durationMs) {
            if (track.durationMs > 0L) {
                val sec = track.durationMs / 1000L
                String.format(Locale.US, "%d:%02d", sec / 60, sec % 60)
            } else "Stream"
        }
        val sourceLabel = remember(track.id, track.audioUri) {
            when {
                !track.audioUri.isNullOrBlank() -> "On-Device Storage"
                track.id.startsWith("spotify_") -> "Spotify Matched"
                track.id.startsWith("yt_") -> "YouTube Music"
                else -> "Lyra Stream"
            }
        }
        val bpmKeyLabel = remember(analysis) {
            if (analysis != null && analysis.status == TrackAnalysis.STATUS_READY) {
                val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(analysis.key) ?: analysis.key
                "${analysis.bpm.toInt()} BPM • $camelot"
            } else "Not analysed yet"
        }

        Dialog(
            onDismissRequest = {
                showSongInfoDialog = false
                onDismiss()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f), thickness = 0.5.dp)
                    Spacer(modifier = Modifier.height(10.dp))

                    SongInfoPopupRow("Source", sourceLabel)
                    SongInfoPopupRow("Duration", durationLabel)
                    SongInfoPopupRow("Audio Stream", PlaybackQualityManager.currentBitrateText.ifBlank { "Adaptive AAC/Opus" })
                    SongInfoPopupRow("Tempo & Key", bpmKeyLabel)
                    SongInfoPopupRow("Offline Status", if (isDownloaded) "Downloaded" else "Streaming")
                    SongInfoPopupRow("Track ID", track.id.removePrefix("yt_").take(14))

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            showSongInfoDialog = false
                            onDismiss()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text("Done", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showSleepTimerDialog) {
        var timerMinutes by remember { mutableFloatStateOf(30f) }
        Dialog(
            onDismissRequest = { showSleepTimerDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text("Sleep Timer", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "${timerMinutes.toInt()} Minutes",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Slider(
                    value = timerMinutes,
                    onValueChange = { timerMinutes = it },
                    valueRange = 5f..120f,
                    steps = 22,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                    )
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        if (SleepTimerManager.isTimerRunning) SleepTimerManager.stopTimer()
                        showSleepTimerDialog = false
                    }) {
                        Text(
                            if (SleepTimerManager.isTimerRunning) "Stop Timer" else "Cancel",
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            SleepTimerManager.startTimer(timerMinutes.toInt())
                            Toast.makeText(context, "Sleep timer set for ${timerMinutes.toInt()} mins", Toast.LENGTH_SHORT).show()
                            showSleepTimerDialog = false
                            onDismiss()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                    ) {
                        Text("Start Timer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showLyricsOffsetSheet) {
        LyricAdjustBottomSheet(
            currentOffsetMs = lyricsOffsetMs,
            onOffsetChanged = { newOffset ->
                lyricsOffsetMs = newOffset
                Toast.makeText(context, "Lyrics offset: ${newOffset}ms", Toast.LENGTH_SHORT).show()
            },
            onSearchLyrics = { title, artist ->
                Toast.makeText(context, "Searching lyrics for $title - $artist...", Toast.LENGTH_SHORT).show()
            },
            onDismiss = {
                showLyricsOffsetSheet = false
                onDismiss()
            }
        )
    }
}

@Composable
private fun SongInfoPopupRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.58f), fontSize = 13.sp)
        Text(text = value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MenuTopActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .appGlass(
                shape = RoundedCornerShape(16.dp),
                tier = if (highlighted) GlassTier.ACCENT else GlassTier.SUBTLE,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun SideMenuItemRow(
    label: String,
    icon: ImageVector,
    subtitle: String? = null,
    iconTint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(15.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SideMenuSeparator() {
    HorizontalDivider(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.10f)
    )
}

fun shareTrack(context: Context, track: Track) {
    val videoId = track.id.removePrefix("yt_")
    val text = "${track.title} \u2013 ${track.artist}\nhttps://music.youtube.com/watch?v=$videoId"
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    context.startActivity(Intent.createChooser(send, "Share song").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\SongMenu.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\SpotifyCanvasStatusCard.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.launch

private val SpotifyGreen = Color(0xFF1ED760)
private val StatusWarn = Color(0xFFFF9F0A)

/**
 * Liquid Glass Spotify Canvas Status & Diagnostics Card.
 * Drop into both SettingsScreen (Spotify section) and SpotifyLoginDialog.
 */
@Composable
fun SpotifyCanvasStatusCard(
    modifier: Modifier = Modifier,
    autoVerifyOnAppear: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isLoggedIn = SpotifyAuthManager.isLoggedIn
    val isSyncing = SpotifyCanvasVault.isSyncingCanvases
    val cachedCount = SpotifyCanvasVault.cachedCanvasCount
    val syncStatus = SpotifyCanvasVault.lastCanvasSyncStatus

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        SpotifyCanvasVault.init(context)
    }

    LaunchedEffect(isLoggedIn, autoVerifyOnAppear) {
        if (autoVerifyOnAppear && isLoggedIn && testResult == null) {
            isTesting = true
            testResult = SpotifyCanvasVault.verifyTokenForCanvas()
            isTesting = false
        }
    }

    val isHealthy = testResult?.contains("active", ignoreCase = true) == true
    val isError = testResult != null && !isHealthy
    val glowColor = when {
        isError -> StatusWarn
        isHealthy || cachedCount > 0 -> SpotifyGreen
        else -> Color(0xFF64D2FF)
    }

    val cardShape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .appGlass(shape = cardShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(
                    listOf(
                        glowColor.copy(alpha = 0.20f),
                        Color.Transparent
                    )
                ),
                shape = cardShape
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Top Row: Icon + Title + Live Count Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(glowColor.copy(alpha = 0.20f))
                        .border(0.75.dp, glowColor.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = glowColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Spotify Video Canvas",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            !isLoggedIn -> "Sign in with sp_dc to sync Canvas loops"
                            isSyncing -> syncStatus.ifBlank { "Syncing library canvases..." }
                            syncStatus.isNotBlank() -> syncStatus
                            cachedCount > 0 -> "$cachedCount Canvas videos synced"
                            else -> "Ready to fetch 9:16 looping canvases"
                        },
                        color = if (cachedCount > 0 && !isSyncing) SpotifyGreen else Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (cachedCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SpotifyGreen.copy(alpha = 0.18f))
                            .border(0.6.dp, SpotifyGreen.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$cachedCount",
                            color = SpotifyGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Live Diagnostic Result Pill (shown after running Test Canvas)
            AnimatedVisibility(
                visible = testResult != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val badgeColor = if (isHealthy) SpotifyGreen else StatusWarn
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(0.6.dp, badgeColor.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = testResult.orEmpty(),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isLoggedIn) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)

                // Action Pills: Test Canvas | Sync Canvases
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Test Canvas Pill
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.CHROME,
                                sampleBackdrop = false
                            )
                            .bouncyClick {
                                if (isTesting) return@bouncyClick
                                scope.launch {
                                    isTesting = true
                                    testResult = SpotifyCanvasVault.verifyTokenForCanvas()
                                    isTesting = false
                                }
                            }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircleOutline,
                                contentDescription = "Test Canvas",
                                tint = SpotifyGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTesting) "Testing..." else "Test Canvas",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    // 2. Batch Sync Library Canvases Pill
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.ACCENT,
                                accent = SpotifyGreen,
                                sampleBackdrop = false
                            )
                            .bouncyClick {
                                if (isSyncing) return@bouncyClick
                                scope.launch {
                                    SpotifyCanvasVault.syncAllLibraryCanvases(
                                        context = context,
                                        playlists = PlaylistManager.playlists.value,
                                        likedTracks = LikedSongsManager.likedTracks.value,
                                        forceRescan = true,
                                    )
                                }
                            }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Sync Canvases",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSyncing) "Syncing..." else "Sync Library",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\SpotifyCanvasStatusCard.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\VideoQualityPickerOverlay.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.ui.player.ResolvedVideoCanvas
import com.deep.musicplayer.ui.player.VideoScaleMode

@Composable
fun VideoQualityPickerOverlay(
    qualities: List<ResolvedVideoCanvas>,
    activeQuality: ResolvedVideoCanvas?,
    onSelectQuality: (ResolvedVideoCanvas) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(26.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.60f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 270.dp, max = 340.dp)
                .heightIn(max = 420.dp)
                .padding(horizontal = 20.dp)
                .clip(cardShape)
                .background(Color(0xFF14141A).copy(alpha = 0.94f))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.34f),
                            Color.White.copy(alpha = 0.08f),
                        )
                    ),
                    shape = cardShape,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.HighQuality,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Video Quality",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = (-0.25).sp,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .bouncyClick(onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(
                    items = qualities,
                    key = { "${it.qualityHeight}_${it.qualityFps}_${it.isHls}" },
                ) { option ->
                    val isSelected = activeQuality?.url == option.url
                    val rowShape = RoundedCornerShape(14.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(
                                if (isSelected) Color.White.copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.04f)
                            )
                            .border(
                                width = if (isSelected) 0.9.dp else 0.5.dp,
                                color = if (isSelected) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.10f),
                                shape = rowShape,
                            )
                            .clickable {
                                onSelectQuality(option)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.qualityLabel,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = (-0.2).sp,
                            )
                            val meta = buildString {
                                if (option.isHls) append("Adaptive bitrate")
                                else {
                                    if (option.codecLabel.isNotBlank()) append(option.codecLabel)
                                    if (option.qualityFps >= 50) {
                                        if (isNotEmpty()) append(" • ")
                                        append("${option.qualityFps}fps")
                                    }
                                }
                            }
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    color = Color.White.copy(alpha = 0.58f),
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.SansSerif,
                                )
                            }
                        }

                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoScaleModePickerOverlay(
    activeMode: VideoScaleMode,
    onSelectMode: (VideoScaleMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(26.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.60f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 270.dp, max = 340.dp)
                .heightIn(max = 440.dp)
                .padding(horizontal = 20.dp)
                .clip(cardShape)
                .background(Color(0xFF14141A).copy(alpha = 0.94f))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.34f),
                            Color.White.copy(alpha = 0.08f),
                        )
                    ),
                    shape = cardShape,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AspectRatio,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Video Aspect & Fill",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = (-0.25).sp,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .bouncyClick(onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(
                    items = VideoScaleMode.entries,
                    key = { it.name },
                ) { mode ->
                    val isSelected = mode == activeMode
                    val rowShape = RoundedCornerShape(14.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(
                                if (isSelected) Color.White.copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.04f)
                            )
                            .border(
                                width = if (isSelected) 0.9.dp else 0.5.dp,
                                color = if (isSelected) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.10f),
                                shape = rowShape,
                            )
                            .clickable {
                                onSelectMode(mode)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = (-0.2).sp,
                            )
                            Text(
                                text = mode.subtitle,
                                color = Color.White.copy(alpha = 0.58f),
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.SansSerif,
                            )
                        }

                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\VideoQualityPickerOverlay.kt =====

