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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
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
        if (key == null || SeedCache.containsKey(key)) return@LaunchedEffect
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
        if (found != null) { SeedCache[key] = found; seed = found }
    }

    val animatedColor by animateColorAsState(seed.shade(0.42f), tween(600), label = "ambient_tint")
    Box(
        modifier
            .background(Color.Black)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(440.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            animatedColor.copy(alpha = 0.55f),
                            animatedColor.copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = 1300f,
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
    LaunchedEffect(Unit) {
        if (!HomeCache.isLoaded || HomeCache.isStale()) {
            HomeCache.load()
        }
    }

    val speedDial = HomeCache.speedDialTracks
    val trending = HomeCache.trendingSongsTracks
    val homeShelves = HomeCache.homeShelves
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recent = RecentlyPlayedManager.recentlyPlayedTracks.take(12)
    val quick = speedDial.take(12)
    val liked = LikedSongsManager.likedTracks.value
    val spotifyPlaylists = PlaylistManager.playlists.value
        .filter { it.id.startsWith("spotify_") && it.id != "spotify_liked" }
    val tasteRevision = TasteProfileManager.revision
    var personalized by remember { mutableStateOf(emptyList<Track>()) }
    var mixRefreshToken by remember { mutableIntStateOf(0) }
    var spotifyHomeSections by remember { mutableStateOf<List<SpotifyHomeSection>>(emptyList()) }
    var recommendedVideos by remember { mutableStateOf(emptyList<Track>()) }

    LaunchedEffect(Unit) {
        try {
            recommendedVideos = withContext(Dispatchers.IO) {
                InnerTubeEngine.searchVideos("trending music videos", maxPages = 2)
            }
        } catch (e: Exception) {
            Log.w("HomeScreen", "Unable to load recommended music videos", e)
        }
    }

    LaunchedEffect(SpotifyAuthManager.isLoggedIn, SpotifyAuthManager.spDcCookie) {
        if (SpotifyAuthManager.isLoggedIn) {
            val hasSyncedPlaylists = PlaylistManager.playlists.value.any { it.id.startsWith("spotify_") }
            if (!hasSyncedPlaylists) {
                SpotifySync.start(context)
            }
            spotifyHomeSections = SpotifyRepository.getHomeScreenSections()
        } else {
            spotifyHomeSections = emptyList()
        }
    }

    LaunchedEffect(tasteRevision, recent.firstOrNull()?.id, liked.firstOrNull()?.id, mixRefreshToken) {
        delay(900)
        val hasTasteData = TasteProfileManager.snapshot().let {
            it.tracks.isNotEmpty() || it.searches.isNotEmpty()
        }
        personalized = if (hasTasteData || recent.isNotEmpty() || liked.isNotEmpty()) {
            RecommendationEngine.getPersonalizedSuggestions()
        } else {
            emptyList()
        }
    }

    val dataSigKey = remember(
        speedDial.size, trending.size, homeShelves.size, recent.size,
        speedDial.firstOrNull()?.id, trending.firstOrNull()?.id,
        recent.firstOrNull()?.id, tasteRevision, mixRefreshToken,
        personalized.size, recommendedVideos.size, spotifyPlaylists.size, spotifyHomeSections.size
    ) {
        "${speedDial.size}:${trending.size}:${homeShelves.size}:${recent.size}:${speedDial.firstOrNull()?.id}:${recent.firstOrNull()?.id}:$tasteRevision:$mixRefreshToken:${personalized.size}:${spotifyPlaylists.size}"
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

        val playlistCards = homeShelves.mapNotNull { shelf ->
            shelf.playlists.firstOrNull()?.let { pl ->
                FeaturedItem(
                    id = "feat_pl_${pl.browseId}", browseId = pl.browseId, eyebrow = shelf.title,
                    title = pl.title, subtitle = pl.subtitle,
                    art = pl.thumbnailUrl.hiRes(), seed = Color(0xFF1E3A2B),
                )
            }
        }

        val spotifySlides = spotifyHomeSections.take(3).mapNotNull { section ->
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

        val artistMixes = (speedDial + trending).distinctBy { it.id }
            .groupBy { it.artist }
            .filter { it.key.isNotBlank() && it.value.size >= 2 }
            .entries.sortedByDescending { it.value.size }
            .take(2)
            .map { (artist, tracks) -> mix("feat_artist_$artist", "Made for You", "$artist Mix", tracks) }

        val list = buildList {
            if (personalized.isNotEmpty()) {
                add(mix("feat_personalized", "Made for You", "Your Mix", personalized))
            }
            addAll(spotifySlides)
            if (trending.isNotEmpty()) add(mix("feat_trending", "New & Trending", "Trending Now", trending))
            if (speedDial.isNotEmpty()) add(mix("feat_speed", "Top Picks for You", "Your Quick Picks Mix", speedDial))
            addAll(playlistCards.take(2))
            addAll(artistMixes)
            if (recent.size >= 4) add(mix("feat_recent", "Jump Back In", "Recently Played", recent))
            addAll(playlistCards.drop(2))
        }.distinctBy { it.id }.take(8)

        list.ifEmpty {
            listOf(
                FeaturedItem(
                    id = "feat_fallback", eyebrow = "Listen Now",
                    title = "Daily Supermix", subtitle = "Curated Hits & Radio",
                    art = "https://i.ytimg.com/vi/tQ0yjYUFKAE/sddefault.jpg",
                    seed = Color(0xFF1C1D24),
                )
            )
        }
    }

    val shelvesList = remember(dataSigKey, SpotifyAuthManager.isLoggedIn) {
        val list = mutableListOf<HomeShelf>()

        if (recent.isNotEmpty()) {
            list.add(
                HomeShelf(
                    id = SHELF_RECENT, title = "Recently Played",
                    items = recent.map { t ->
                        HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(400))
                    },
                )
            )
        }

        if (personalized.isNotEmpty()) {
            list.add(
                HomeShelf(
                    id = SHELF_PERSONALIZED,
                    title = "Your Mix",
                    style = ShelfStyle.Songs,
                    items = personalized.take(12).map { track ->
                        HomeItem(track.id, track.title, track.artist, track.thumbnailUrl.hiRes(200))
                    },
                )
            )
        }

        // 2. Synced Playlists (Spotify + YouTube)
        val allPlaylists = PlaylistManager.playlists.value.filter { it.id != "spotify_liked" }
        if (allPlaylists.isNotEmpty()) {
            val hasSpotify = allPlaylists.any { it.id.startsWith("spotify_") }
            val hasYouTube = allPlaylists.any { !it.id.startsWith("spotify_") }
            val shelfTitle = when {
                hasSpotify && hasYouTube -> "Spotify & YouTube Synced Playlists"
                hasSpotify -> "Your Spotify Playlists (${allPlaylists.size})"
                else -> "Your Synced Playlists"
            }
            list.add(
                HomeShelf(
                    id = "shelf_synced_all_playlists",
                    title = shelfTitle,
                    items = allPlaylists.map { playlist ->
                        val isSpotify = playlist.id.startsWith("spotify_")
                        HomeItem(
                            id = playlist.id,
                            title = playlist.title,
                            subtitle = if (isSpotify) {
                                if (playlist.tracks.isNotEmpty()) "${playlist.tracks.size} songs \u2022 Spotify" else "Spotify Playlist"
                            } else {
                                if (playlist.tracks.isNotEmpty()) "${playlist.tracks.size} songs \u2022 YouTube" else "YouTube Playlist"
                            },
                            art = playlist.coverUrl.ifBlank {
                                playlist.tracks.firstOrNull()?.thumbnailUrl.orEmpty()
                            }.hiRes(400),
                            seed = if (isSpotify) Color(0xFF1DB954) else Color(0xFFFF0000),
                        )
                    }
                )
            )
        }

        // 3. Spotify Recommendation Shelves (Made For You, Popular Mixes, Jump Back In, Discover Weekly, etc.)
        if (spotifyHomeSections.isNotEmpty()) {
            spotifyHomeSections.forEach { section ->
                if (section.playlists.isNotEmpty()) {
                    list.add(
                        HomeShelf(
                            id = "shelf_spot_${section.title}",
                            title = section.title,
                            items = section.playlists.map { album ->
                                val isArtist = album.id.startsWith("spotify_artist_") || album.year == "Artist"
                                HomeItem(
                                    id = album.id,
                                    title = album.title,
                                    subtitle = album.artist,
                                    art = album.coverUrl,
                                    seed = Color(0xFF1DB954),
                                    circle = isArtist
                                )
                            }
                        )
                    )
                }
            }
        }

        if (quick.isNotEmpty()) {
            list.add(
                HomeShelf(
                    id = SHELF_QUICK, title = "Quick Picks", style = ShelfStyle.Songs,
                    items = quick.map { t ->
                        HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(200))
                    },
                )
            )
        }

        val topArtists = listOf(
            Artist("1", "Justin Bieber", "https://i.ytimg.com/vi/tQ0yjYUFKAE/sddefault.jpg"),
            Artist("2", "Drake", "https://i.ytimg.com/vi/uxpDa-c-4Mc/sddefault.jpg"),
            Artist("3", "Taylor Swift", "https://i.ytimg.com/vi/b1kbLwvqugk/sddefault.jpg"),
            Artist("4", "The Weeknd", "https://i.ytimg.com/vi/4NRXx6U8ABQ/sddefault.jpg"),
            Artist("5", "Arijit Singh", "https://i.ytimg.com/vi/v2385tJ2o7s/sddefault.jpg"),
            Artist("6", "Dua Lipa", "https://i.ytimg.com/vi/BC19kwABFwc/sddefault.jpg")
        )
        list.add(
            HomeShelf(
                id = "shelf_artists", title = "Favorite Artists", style = ShelfStyle.Artists,
                items = topArtists.map { a ->
                    HomeItem(a.id, a.name, "Artist", a.imageUrl, Color(0xFF1E293B), circle = true)
                },
            )
        )

        val fallbackMusicVideos = listOf(
            HomeItem("yt_GqWYJT-iMTw", "Animal", "KATSEYE", "https://i.ytimg.com/vi/GqWYJT-iMTw/sddefault.jpg"),
            HomeItem("yt_tQ0yjYUFKAE", "Peaches", "Justin Bieber", "https://i.ytimg.com/vi/tQ0yjYUFKAE/sddefault.jpg"),
            HomeItem("yt_uxpDa-c-4Mc", "God's Plan", "Drake", "https://i.ytimg.com/vi/uxpDa-c-4Mc/sddefault.jpg"),
            HomeItem("yt_4NRXx6U8ABQ", "Blinding Lights", "The Weeknd", "https://i.ytimg.com/vi/4NRXx6U8ABQ/sddefault.jpg")
        )
        val musicVideos = (
            recommendedVideos.map { track ->
                HomeItem(
                    id = track.id,
                    title = track.title,
                    subtitle = track.artist,
                    art = track.thumbnailUrl,
                )
            } + fallbackMusicVideos
        ).distinctBy { it.id }.take(30)
        list.add(
            HomeShelf(
                id = "shelf_music_videos", title = "Music videos", style = ShelfStyle.Videos,
                items = musicVideos
            )
        )

        homeShelves.forEach { shelf ->
            if (shelf.playlists.isNotEmpty()) {
                list.add(
                    HomeShelf(
                        id = "shelf_${shelf.title}", title = shelf.title,
                        items = shelf.playlists.map { tile ->
                            HomeItem(tile.browseId, tile.title, tile.subtitle, tile.thumbnailUrl.hiRes(400))
                        },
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
                val tracks = withContext(Dispatchers.IO) {
                    InnerTubeEngine.getPlaylistTracks(item.browseId)
                }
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
        featured = featuredItems,
        shelves = shelvesList,
        profileAvatar = SpotifyAuthManager.userAvatar.orEmpty(),
        haze = mainHaze,
        onPlayFeatured = playFeatured,
        onRefreshMix = { mixRefreshToken++ },
        onSync = {
            scope.launch {
                SpotifySync.start(context)
                spotifyHomeSections = SpotifyRepository.getHomeScreenSections(forceRefresh = true)
            }
        },
        onOpenFeatured = { item ->
            when {
                item.tracks.isNotEmpty() -> onAlbumSelected(
                    Album(
                        id = item.id, title = item.title, artist = item.subtitle,
                        coverUrl = (item.collage.firstOrNull() ?: item.art).toString(),
                        year = "2026", tracks = item.tracks,
                    )
                )
                item.trackId != null -> playFeatured(item)
                else -> onAlbumSelected(
                    Album(
                        id = item.browseId ?: item.id, title = item.title, artist = item.subtitle,
                        coverUrl = item.art.toString(), year = "2025", tracks = emptyList(),
                    )
                )
            }
        },
        onOpenItem = { item, shelf ->
            val queue = when (shelf.id) {
                SHELF_RECENT -> recent
                SHELF_PERSONALIZED -> personalized
                SHELF_QUICK -> quick
                else -> emptyList()
            }
            val idx = queue.indexOfFirst { it.id == item.id }
            when {
                idx >= 0 -> onTrackSelected(queue, idx)
                item.circle || item.id.startsWith("spotify_artist_") -> onArtistSelected(
                    Artist(id = item.id, name = item.title, imageUrl = item.art?.toString().orEmpty())
                )
                item.id.startsWith("spotify_") -> {
                    val playlist = PlaylistManager.playlists.value
                        .firstOrNull { it.id == item.id }
                    if (playlist != null) {
                        onAlbumSelected(playlist.toAlbum())
                    } else {
                        onAlbumSelected(
                            Album(
                                id = item.id,
                                title = item.title,
                                artist = item.subtitle,
                                coverUrl = item.art?.toString().orEmpty(),
                                year = "Spotify",
                                tracks = emptyList()
                            )
                        )
                    }
                }
                shelf.style == ShelfStyle.Songs || shelf.style == ShelfStyle.Videos -> {
                    val track = Track(
                        id = item.id,
                        title = item.title,
                        artist = item.subtitle,
                        thumbnailUrl = item.art.toString()
                    )
                    if (shelf.style == ShelfStyle.Videos) {
                        SettingsManager.updateMusicVideoEnabled(true)
                    }
                    onTrackSelected(listOf(track), 0)
                }
                else -> onAlbumSelected(
                    Album(
                        id = item.id,
                        title = item.title,
                        artist = item.subtitle,
                        coverUrl = item.art.toString(),
                        year = "Playlist",
                        tracks = emptyList()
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
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp, end = 18.dp, top = 4.dp, bottom = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "≈",
                                color = Color.White,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.offset(y = (-2).dp)
                            )

                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.12f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    if (hasUpdateAvailable) {
                                        IconButton(
                                            onClick = onOpenUpdate,
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = "Software Update Available",
                                                tint = Color(0xFF1ED760),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }

                                    IconButton(
                                        onClick = onSync,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Upload,
                                            contentDescription = "Sync",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .bouncyClick(onProfile),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = profileAvatar,
                                            contentDescription = "Profile",
                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
                        val greeting = remember(hour) {
                            when (hour) {
                                in 5..11 -> "Good morning"
                                in 12..17 -> "Good afternoon"
                                else -> "Good evening"
                            }
                        }

                        Text(
                            text = greeting,
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Top Picks for You",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                    }
                }

                if (featured.isNotEmpty()) {
                    item {
                        HorizontalPager(
                            state = pager,
                            contentPadding = PaddingValues(start = 20.dp, end = 80.dp),
                            pageSpacing = 12.dp,
                        ) { page ->
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            FeaturedCard(
                                item = featured[page],
                                pageOffset = offset,
                                onPlay = { onPlayFeatured(featured[page]) },
                                onClick = { onOpenFeatured(featured[page]) },
                                onRefresh = if (featured[page].id == "feat_personalized") onRefreshMix else null,
                            )
                        }
                        PagerDots(pager, Modifier.padding(top = 14.dp))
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
                        Toast.makeText(context, "Got it! Showing less like this.", Toast.LENGTH_SHORT).show()
                    } else {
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
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val cardWidth = (screenWidth - 72.dp) * 0.82f

    val scale = 1f - (abs(pageOffset) * 0.06f).coerceIn(0f, 0.12f)
    val alpha = 1f - (abs(pageOffset) * 0.15f).coerceIn(0f, 0.25f)

    Box(
        modifier = Modifier
            .width(cardWidth)
            .aspectRatio(0.91f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(RoundedCornerShape(18.dp))
            .background(item.seed)
            .bouncyClick(onClick)
    ) {
        if (item.collage.size >= 4) {
            Column(Modifier.fillMaxSize()) {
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
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }

        // Stronger bottom-heavy scrim gradient so titles remain easily readable
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.35f to Color.Transparent,
                            0.70f to Color.Black.copy(alpha = 0.45f),
                            1.00f to Color.Black.copy(alpha = 0.82f),
                        )
                    )
                )
        )

        if (onRefresh != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .bouncyClick {
                        onRefresh()
                        Toast.makeText(context, "Refreshing mix...", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(Modifier.weight(1f).padding(end = 10.dp)) {
                if (item.eyebrow.isNotBlank()) {
                    Text(
                        item.eyebrow,
                        color = Color.White.copy(0.85f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    item.title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        item.subtitle,
                        color = Color.White.copy(0.75f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .bouncyClick(onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(28.dp))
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
                targetValue = if (active) 16.dp else 6.dp,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
                label = "dotWidth"
            )
            Box(
                Modifier
                    .width(width)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (active) 0.95f else 0.28f)),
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
        pageSpacing = 16.dp,
    ) { pageIdx ->
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            pages[pageIdx].forEach { item ->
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
