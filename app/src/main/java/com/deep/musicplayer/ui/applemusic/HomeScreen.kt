package com.deep.musicplayer.ui.applemusic

import android.graphics.drawable.BitmapDrawable
import android.util.Log
import android.util.LruCache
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
import androidx.compose.foundation.clickable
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
import kotlin.random.Random
import java.util.Calendar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.rounded.ArrowUpward
import com.deep.musicplayer.data.innertube.YouTubeLibrarySyncManager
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.palette.graphics.Palette
import coil.Coil
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.FollowedArtistsManager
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------- Data Model for Top Carousel ----------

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

private val SeedCache = LruCache<String, Color>(64)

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
        SeedCache.get(key)?.let {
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
            SeedCache.put(key, found)
            seed = found
        }
    }

    val animatedColor by animateColorAsState(seed.shade(0.45f), tween(650), label = "ambient_tint")
    val gradientEndY = with(LocalDensity.current) { 460.dp.toPx() }
    Box(modifier = modifier.background(Color.Black)) {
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
                        endY = gradientEndY,
                    )
                )
        )
    }
}

// ---------- Screen Wrapper ----------

private const val SHELF_RECENT = "shelf_recent"
private const val SHELF_QUICK = "shelf_quick_picks"
private const val SHELF_PERSONALIZED = "shelf_personalized"
private const val SHELF_TRENDING = "shelf_top_trending"
private const val SHELF_TRENDING_FOR_YOU = "shelf_trending_for_you"
private const val SHELF_GLOBAL_TOP = "shelf_global_top_100"
private const val SHELF_POPULAR_ARTISTS = "shelf_popular_artists"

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
    val globalTop = HomeCache.globalTopSongsTracks
    val popularArtists = HomeCache.topArtists
    val homeShelves = HomeCache.homeShelves
    val personalSections = PersonalHome.sections
    val selectedMood = PersonalHome.selectedMood
    val moodSections = PersonalHome.moodSections
    val moodChips = PersonalHome.moodChips
    val isMoodLoading = PersonalHome.isMoodLoading
    val personalizedVideos = PersonalHome.personalizedVideos

    val recent by remember { derivedStateOf { RecentlyPlayedManager.recentlyPlayedTracks.take(12) } }
    val quick = remember(speedDial) { speedDial.take(12) }
    val liked = LikedSongsManager.likedTracks.value
    val allSyncedPlaylists = PlaylistManager.playlists.value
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

    // Taste-weighted blend of live official charts (boosts trending songs from artists you play/like/follow)
    val trendingForYou = remember(trending, globalTop, recent, liked, tasteRevision) {
        val chartPool = (trending + globalTop)
            .distinctBy { it.id }
            .filterNot { PersonalHome.isDismissed(it.id) }
        if (chartPool.isEmpty()) return@remember emptyList<Track>()

        val affinity = HashMap<String, Int>()
        fun addAffinity(rawArtist: String, weight: Int) {
            val primary = rawArtist.split(", ", " & ", " feat.", " ft.")
                .first().removeSuffix(" - Topic").trim().lowercase()
            if (primary.length >= 2) {
                affinity[primary] = (affinity[primary] ?: 0) + weight
            }
        }
        recent.forEach { addAffinity(it.artist, 3) }
        liked.take(40).forEach { addAffinity(it.artist, 2) }

        fun trackScore(track: Track): Int {
            val primary = track.artist.split(", ", " & ", " feat.", " ft.")
                .first().removeSuffix(" - Topic").trim()
            var score = affinity[primary.lowercase()] ?: 0
            if (FollowedArtistsManager.isFollowed(primary)) score += 6
            return score
        }

        val matched = chartPool.filter { trackScore(it) > 0 }
            .sortedByDescending { trackScore(it) }
        if (matched.size >= 4) {
            (matched + chartPool).distinctBy { it.id }.take(20)
        } else {
            emptyList()
        }
    }

    // Track queues mapped by shelf ID so tapping any personalized track plays its full shelf queue
    val dynamicTrackQueues = remember(personalSections, moodSections, selectedMood, homeShelves) {
        val active = if (selectedMood != null) moodSections else personalSections
        buildMap {
            active.filter { it.tracks.isNotEmpty() }.forEach { put(it.id, it.tracks) }
            homeShelves.filter { it.tracks.isNotEmpty() }.forEach { put("shelf_tracks_${it.title}", it.tracks) }
        }
    }

    val featuredItems = remember(
        speedDial, trending, globalTop, trendingForYou, personalSections,
        allSyncedPlaylists, spotifyHomeSections, recent, personalized, mixRefreshToken
    ) {
        val heroSeed = mixRefreshToken * 31 + Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val heroRng = Random(heroSeed)
        fun mix(id: String, eyebrow: String, title: String, source: List<Track>): FeaturedItem {
            val queue = source.distinctBy { it.id }.take(30)
            val names = queue.map { it.artist }.distinct().take(3).joinToString(", ")
            val arts = queue.take(4).map { it.thumbnailUrl.hiRes(544) }
            return FeaturedItem(
                id = id, eyebrow = eyebrow, title = title,
                subtitle = "${queue.size} songs \u2022 $names",
                art = arts.firstOrNull(),
                seed = Color(0xFF2B3A4A),
                tracks = queue,
                collage = if (arts.size >= 4) arts else emptyList(),
            )
        }

        val tastePlaylistCards = personalSections
            .filter { it.kind == PersonalSection.Kind.TILES && it.tiles.isNotEmpty() }
            .mapNotNull { sec ->
                sec.tiles.shuffled(heroRng).firstOrNull()?.let { tile ->
                    FeaturedItem(
                        id = "feat_pers_${tile.browseId}",
                        browseId = tile.browseId,
                        eyebrow = sec.title,
                        title = tile.title,
                        subtitle = tile.subtitle,
                        art = tile.thumbnailUrl.hiRes(544),
                        seed = Color(0xFF23293A),
                    )
                }
            }

        val personalMixCards = personalSections
            .filter { it.kind == PersonalSection.Kind.TRACKS && it.tracks.size >= 4 }
            .take(2)
            .map { sec -> mix("feat_${sec.id}", sec.subtitle.ifBlank { "Made for You" }, sec.title, sec.tracks) }

        val userSpotifySlides = allSyncedPlaylists
            .filter { it.id.startsWith("spotify_") && it.id != "spotify_liked" }
            .shuffled(heroRng)
            .take(2)
            .map { pl ->
                FeaturedItem(
                    id = "feat_usr_spot_${pl.id}",
                    browseId = pl.id,
                    eyebrow = "From Your Library",
                    title = pl.title,
                    subtitle = if (pl.tracks.isNotEmpty()) "${pl.tracks.size} songs \u2022 Spotify" else "Spotify Playlist",
                    art = pl.coverUrl.ifBlank { pl.tracks.firstOrNull()?.thumbnailUrl.orEmpty() }.hiRes(544),
                    seed = Color(0xFF1DB954),
                    tracks = pl.tracks,
                )
            }

        val spotifySlides = spotifyHomeSections.shuffled(heroRng).take(2).mapNotNull { section ->
            section.playlists.shuffled(heroRng).firstOrNull()?.let { album ->
                FeaturedItem(
                    id = "feat_spot_${album.id}",
                    browseId = album.id,
                    eyebrow = section.title,
                    title = album.title,
                    subtitle = album.artist,
                    art = album.coverUrl,
                    seed = Color(0xFF1DB954)
                )
            }
        }

        buildList {
            if (recent.size >= 4) add(mix("feat_recent", "Jump Back In", "Recently Played", recent))
            if (personalized.isNotEmpty()) add(mix("feat_personalized", "Made for You", "Your Daily Mix", personalized))
            addAll(tastePlaylistCards.take(2))
            addAll(userSpotifySlides.take(1))
            if (trendingForYou.isNotEmpty()) add(mix("feat_trending_you", "Matched to Your Taste", "Trending for You", trendingForYou))
            if (trending.isNotEmpty()) add(mix("feat_trending", "Live Charts", "Top Trending Songs", trending))
            addAll(spotifySlides.take(1))
            addAll(personalMixCards.take(1))
            addAll(userSpotifySlides.drop(1))
            if (globalTop.isNotEmpty()) add(mix("feat_global_top", "YouTube Charts", "Global Top 100", globalTop))
            if (speedDial.isNotEmpty()) add(mix("feat_speed", "On Repeat", "Your Quick Picks", speedDial))
        }.distinctBy { it.id }.take(8)
    }

    fun PersonalSection.toHomeShelf(): HomeShelf = when (kind) {
        PersonalSection.Kind.TRACKS, PersonalSection.Kind.CHART -> HomeShelf(
            id = id,
            title = title,
            style = ShelfStyle.Songs,
            items = tracks.take(12).map { t ->
                HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(544))
            }
        )
        PersonalSection.Kind.ARTISTS -> HomeShelf(
            id = id,
            title = title,
            style = ShelfStyle.Artists,
            items = tiles.map { tile ->
                HomeItem(tile.browseId, tile.title, tile.subtitle.ifBlank { "Artist" }, tile.thumbnailUrl.hiRes(544), circle = true)
            }
        )
        PersonalSection.Kind.TILES -> HomeShelf(
            id = id,
            title = title,
            style = ShelfStyle.Cards,
            items = tiles.map { tile ->
                HomeItem(tile.browseId, tile.title, tile.subtitle, tile.thumbnailUrl.hiRes(544))
            }
        )
    }

    val shelvesList = remember(
        selectedMood, moodSections, trending, trendingForYou, globalTop, popularArtists,
        personalized, recent, personalSections, allSyncedPlaylists, spotifyHomeSections,
        quick, personalizedVideos, homeShelves, mixRefreshToken
    ) {
        if (selectedMood != null) {
            return@remember moodSections.map { it.toHomeShelf() }
        }

        val rng = Random(mixRefreshToken * 97 + Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
        val seenTitles = HashSet<String>()

        // Pool of user's Spotify and YouTube Music playlists to scatter organically into card shelves across Home
        val userSpotifyPool = ArrayDeque(
            (
                allSyncedPlaylists
                    .filter { it.id.startsWith("spotify_") && it.id != "spotify_liked" }
                    .map { pl ->
                        HomeItem(
                            id = pl.id,
                            title = pl.title,
                            subtitle = if (pl.tracks.isNotEmpty()) "${pl.tracks.size} songs \u2022 Spotify" else "Spotify",
                            art = pl.coverUrl.ifBlank { pl.tracks.firstOrNull()?.thumbnailUrl.orEmpty() }.hiRes(544),
                            seed = Color(0xFF1DB954),
                        )
                    } +
                YouTubeLibrarySyncManager.ytPlaylists
                    .map { pl ->
                        HomeItem(
                            id = pl.id,
                            title = pl.title,
                            subtitle = if (pl.year.isNotBlank()) "${pl.year} \u2022 YouTube Music" else "YouTube Music",
                            art = pl.coverUrl.ifBlank { pl.tracks.firstOrNull()?.thumbnailUrl.orEmpty() }.hiRes(544),
                            seed = Color(0xFFFF0000),
                        )
                    }
            ).distinctBy { it.id }.shuffled(rng)
        )

        // Mixes 2-3 random user Spotify playlists into any playlist/card shelf at random positions
        fun blendSpotifyIntoShelf(shelf: HomeShelf, maxInject: Int = 3): HomeShelf {
            if (shelf.style != ShelfStyle.Cards || userSpotifyPool.isEmpty()) return shelf
            val base = shelf.items.toMutableList()
            val injected = mutableListOf<HomeItem>()
            repeat(minOf(maxInject, userSpotifyPool.size)) {
                injected.add(userSpotifyPool.removeFirst())
            }
            for (spotItem in injected) {
                if (base.any { it.id == spotItem.id }) continue
                val upperBound = minOf(base.size, 6).coerceAtLeast(1)
                val insertAt = rng.nextInt(1, upperBound + 1).coerceAtMost(base.size)
                base.add(insertAt, spotItem)
            }
            return shelf.copy(items = base.distinctBy { it.id })
        }

        // Convert Spotify Home recommendation shelves so we can interleave them all over Home
        val spotifySectionQueue = ArrayDeque(
            spotifyHomeSections
                .filter { it.playlists.isNotEmpty() }
                .map { section ->
                    val allArtists = section.playlists.all {
                        it.id.startsWith("spotify_artist_") || it.year == "Artist"
                    }
                    HomeShelf(
                        id = "shelf_spot_${section.title}",
                        title = section.title,
                        style = if (allArtists) ShelfStyle.Artists else ShelfStyle.Cards,
                        items = section.playlists.map { album ->
                            val isArtist = album.id.startsWith("spotify_artist_") || album.year == "Artist"
                            HomeItem(album.id, album.title, album.artist, album.coverUrl, Color(0xFF1DB954), circle = isArtist)
                        }
                    )
                }
                .shuffled(rng)
        )

        val baseShelves = mutableListOf<HomeShelf>()
        fun addBase(shelf: HomeShelf, allowSpotifyBlend: Boolean = true) {
            if (shelf.items.isNotEmpty() && seenTitles.add(shelf.title.lowercase().trim())) {
                val finalShelf = if (allowSpotifyBlend) blendSpotifyIntoShelf(shelf) else shelf
                baseShelves.add(finalShelf)
            }
        }

        // 1. Taste-Matched Trending + Picked for You + Jump Back In
        if (personalized.isNotEmpty()) {
            addBase(
                HomeShelf(
                    id = SHELF_PERSONALIZED,
                    title = "Picked for You",
                    style = ShelfStyle.Songs,
                    items = personalized.take(12).map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(544)) }
                ),
                allowSpotifyBlend = false
            )
        }
        if (recent.isNotEmpty()) {
            addBase(
                HomeShelf(
                    id = SHELF_RECENT,
                    title = "Jump Back In",
                    items = recent.map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(544)) }
                ),
                allowSpotifyBlend = false
            )
        }
        if (trendingForYou.isNotEmpty()) {
            addBase(
                HomeShelf(
                    id = SHELF_TRENDING_FOR_YOU,
                    title = "Trending for You",
                    style = ShelfStyle.Songs,
                    items = trendingForYou.take(12).map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(544)) }
                ),
                allowSpotifyBlend = false
            )
        }

        // 2. PersonalHome taste-graph shelves (Similar Artists, Playlists for Your Vibe,
        //    More Like X & Y, Because you listened to X, Inspired by searches, New Releases)
        personalSections.forEach { sec -> addBase(sec.toHomeShelf()) }

        // 3. Official Top Trending Songs & Popular Artists
        val safeTrending = trending.filterNot { PersonalHome.isDismissed(it.id) }
        if (safeTrending.isNotEmpty()) {
            addBase(
                HomeShelf(
                    id = SHELF_TRENDING,
                    title = "Top Trending Songs",
                    style = ShelfStyle.Songs,
                    items = safeTrending.take(16).map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(544)) }
                ),
                allowSpotifyBlend = false
            )
        }
        if (popularArtists.isNotEmpty()) {
            addBase(
                HomeShelf(
                    id = SHELF_POPULAR_ARTISTS,
                    title = "Popular Artists",
                    style = ShelfStyle.Artists,
                    items = popularArtists.map { a ->
                        HomeItem(a.browseId, a.name, "Trending Artist", a.thumbnailUrl.orEmpty().hiRes(544), circle = true)
                    }
                ),
                allowSpotifyBlend = false
            )
        }

        // 4. Global Top 100 Songs & Quick Picks
        val safeGlobal = globalTop.filterNot { PersonalHome.isDismissed(it.id) }
        if (safeGlobal.isNotEmpty()) {
            addBase(
                HomeShelf(
                    id = SHELF_GLOBAL_TOP,
                    title = "Global Top 100",
                    style = ShelfStyle.Songs,
                    items = safeGlobal.take(16).map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(544)) }
                ),
                allowSpotifyBlend = false
            )
        }
        if (quick.isNotEmpty()) {
            addBase(
                HomeShelf(
                    id = SHELF_QUICK,
                    title = "Quick Picks",
                    style = ShelfStyle.Songs,
                    items = quick.map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(544)) }
                ),
                allowSpotifyBlend = false
            )
        }

        // 5. Personalized Music Videos
        if (personalizedVideos.isNotEmpty()) {
            addBase(
                HomeShelf(
                    id = "shelf_music_videos",
                    title = "Music Videos for You",
                    style = ShelfStyle.Videos,
                    items = personalizedVideos.map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl) }
                ),
                allowSpotifyBlend = false
            )
        }

        // 6. Official Chart Track & Artist Shelves from HomeCache
        homeShelves.forEach { shelf ->
            val safeTracks = shelf.tracks.filterNot { PersonalHome.isDismissed(it.id) }
            if (safeTracks.isNotEmpty()) {
                addBase(
                    HomeShelf(
                        id = "shelf_tracks_${shelf.title}",
                        title = shelf.title,
                        style = ShelfStyle.Songs,
                        items = safeTracks.take(12).map { t -> HomeItem(t.id, t.title, t.artist, t.thumbnailUrl.hiRes(544)) }
                    ),
                    allowSpotifyBlend = false
                )
            } else if (shelf.playlists.isNotEmpty() && shelf.playlists.all { it.browseId.startsWith("UC") }) {
                addBase(
                    HomeShelf(
                        id = "shelf_artists_${shelf.title}",
                        title = shelf.title,
                        style = ShelfStyle.Artists,
                        items = shelf.playlists.map { tile ->
                            HomeItem(tile.browseId, tile.title, tile.subtitle.ifBlank { "Artist" }, tile.thumbnailUrl.hiRes(544), circle = true)
                        }
                    ),
                    allowSpotifyBlend = false
                )
            }
        }

        // 7. Blend any remaining user Spotify playlists into Spotify Home sections, then
        //    interleave Spotify Home sections randomly across the entire Home scroll
        val extraUserSpotifyShelves = mutableListOf<HomeShelf>()
        val interleavedSpot = spotifySectionQueue.map { blendSpotifyIntoShelf(it, maxInject = 2) }.toMutableList()

        // If user has many Spotify playlists left over, spread them into mixed shelves (never one giant Spotify row)
        if (userSpotifyPool.isNotEmpty()) {
            val ytPlaylists = allSyncedPlaylists
                .filterNot { it.id.startsWith("spotify_") }
                .map { pl ->
                    HomeItem(
                        id = pl.id,
                        title = pl.title,
                        subtitle = if (pl.tracks.isNotEmpty()) "${pl.tracks.size} songs \u2022 YouTube" else "YouTube",
                        art = pl.coverUrl.ifBlank { pl.tracks.firstOrNull()?.thumbnailUrl.orEmpty() }.hiRes(544),
                        seed = Color(0xFFFF0000),
                    )
                }
            val mixedLibraryItems = (userSpotifyPool.toList() + ytPlaylists).shuffled(rng)
            val labels = listOf("Your Mixes & Playlists", "More From Your Library", "Saved Rotation")
            mixedLibraryItems.chunked(8).forEachIndexed { idx, chunk ->
                if (chunk.isNotEmpty()) {
                    extraUserSpotifyShelves.add(
                        HomeShelf(
                            id = "shelf_mixed_lib_$idx",
                            title = labels.getOrElse(idx) { "Library Picks ${idx + 1}" },
                            style = ShelfStyle.Cards,
                            items = chunk.distinctBy { it.id }
                        )
                    )
                }
            }
        }

        val toInterleave = ArrayDeque((interleavedSpot + extraUserSpotifyShelves).shuffled(rng))
        val finalList = mutableListOf<HomeShelf>()
        baseShelves.forEachIndexed { idx, shelf ->
            finalList.add(shelf)
            // Drop a Spotify/Library shelf every 2 rows so they're spread all over Home
            if ((idx + 1) % 2 == 0 && toInterleave.isNotEmpty()) {
                val next = toInterleave.removeFirst()
                if (seenTitles.add(next.title.lowercase().trim())) {
                    finalList.add(next)
                }
            }
        }
        while (toInterleave.isNotEmpty()) {
            val next = toInterleave.removeFirst()
            if (seenTitles.add(next.title.lowercase().trim())) {
                finalList.add(next)
            }
        }

        finalList
    }

    val playFeatured: (FeaturedItem) -> Unit = { item ->
        when {
            item.tracks.isNotEmpty() -> onTrackSelected(item.tracks, 0)
            item.trackId != null -> onTrackSelected(
                listOf(
                    Track(
                        id = item.trackId,
                        title = item.title,
                        artist = item.subtitle,
                        thumbnailUrl = (item.collage.firstOrNull() ?: item.art)?.toString().orEmpty(),
                    )
                ), 0
            )
            item.browseId != null -> scope.launch {
                val tracks = withContext(Dispatchers.IO) {
                    if (item.browseId.startsWith("spotify_")) {
                        SpotifyRepository.getPlaylistTracks(item.browseId)
                    } else {
                        InnerTubeEngine.getPlaylistTracks(item.browseId)
                    }
                }
                if (tracks.isNotEmpty()) onTrackSelected(tracks, 0)
                else Toast.makeText(context, "Could not load playlist songs", Toast.LENGTH_SHORT).show()
            }
        }
    }

    HomeScreen(
        featured = featuredItems,
        shelves = shelvesList,
        moodChips = moodChips,
        selectedMood = selectedMood,
        isMoodLoading = isMoodLoading,
        hasUpdateAvailable = hasUpdateAvailable,
        onOpenSettings = onOpenSettings,
        onOpenUpdate = onOpenUpdate,
        onSelectMood = { chip ->
            scope.launch { PersonalHome.selectMood(chip) }
        },
        onPlayFeatured = playFeatured,
        onRefreshMix = { mixRefreshToken++ },
        onRefresh = {
            coroutineScope {
                val a = launch(Dispatchers.IO) { HomeCache.load(force = true) }
                val b = launch(Dispatchers.IO) { PersonalHome.load(force = true, context = context) }
                val c = if (SpotifyAuthManager.isLoggedIn) {
                    launch(Dispatchers.IO) {
                        runCatching { SpotifyRepository.getHomeScreenSections(forceRefresh = true) }
                            .getOrNull()?.let { updated ->
                                withContext(Dispatchers.Main) { spotifyHomeSections = updated }
                            }
                    }
                } else null
                a.join(); b.join(); c?.join()
            }
            mixRefreshToken++
        },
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
                        coverUrl = (item.collage.firstOrNull() ?: item.art)?.toString().orEmpty(),
                        year = "Mix", tracks = item.tracks,
                    )
                )
                item.trackId != null -> playFeatured(item)
                else -> onAlbumSelected(
                    Album(
                        id = item.browseId ?: item.id, title = item.title, artist = item.subtitle,
                        coverUrl = item.art?.toString().orEmpty(), year = "Playlist", tracks = emptyList(),
                    )
                )
            }
        },
        onOpenItem = { item, shelf ->
            val queue = when (shelf.id) {
                SHELF_TRENDING -> trending.filterNot { PersonalHome.isDismissed(it.id) }
                SHELF_TRENDING_FOR_YOU -> trendingForYou
                SHELF_GLOBAL_TOP -> globalTop.filterNot { PersonalHome.isDismissed(it.id) }
                SHELF_RECENT -> recent
                SHELF_PERSONALIZED -> personalized
                SHELF_QUICK -> quick
                else -> dynamicTrackQueues[shelf.id].orEmpty()
            }
            val idx = queue.indexOfFirst { it.id == item.id }
            val isBareYtVideoId = item.id.length == 11 &&
                item.id.all { it.isLetterOrDigit() || it == '_' || it == '-' }
            val isDirectTrack = shelf.id == SHELF_RECENT ||
                (item.id.startsWith("yt_") && !item.id.startsWith("yt_pl_")) ||
                isBareYtVideoId
            when {
                idx >= 0 -> onTrackSelected(queue, idx)
                isDirectTrack -> {
                    val track = Track(
                        id = item.id,
                        title = item.title,
                        artist = item.subtitle,
                        thumbnailUrl = item.art?.toString().orEmpty()
                    )
                    if (shelf.style == ShelfStyle.Videos) SettingsManager.toggleVideoMode(true)
                    onTrackSelected(listOf(track), 0)
                }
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
                shelf.style == ShelfStyle.Artists -> onArtistSelected(
                    Artist(id = item.id, name = item.title, imageUrl = item.art?.toString().orEmpty())
                )
                else -> onAlbumSelected(
                    Album(
                        id = item.id, title = item.title, artist = item.subtitle,
                        coverUrl = item.art?.toString().orEmpty(), year = "Playlist", tracks = emptyList()
                    )
                )
            }
        },
        onOpenShelf = { shelf ->
            val album = Album(
                id = shelf.id,
                title = shelf.title,
                artist = "YouTube Music",
                coverUrl = shelf.items.firstOrNull()?.art?.toString().orEmpty(),
                year = "${shelf.items.size} items",
                tracks = emptyList()
            )
            onAlbumSelected(album)
        }
    )
}

// ---------- Main HomeScreen Component ----------

@Composable
fun HomeScreen(
    featured: List<FeaturedItem>,
    shelves: List<HomeShelf>,
    moodChips: List<GenreChip> = emptyList(),
    selectedMood: String? = null,
    isMoodLoading: Boolean = false,
    hasUpdateAvailable: Boolean = false,
    onOpenSettings: () -> Unit = {},
    onOpenUpdate: () -> Unit = {},
    onSelectMood: (GenreChip?) -> Unit = {},
    onPlayFeatured: (FeaturedItem) -> Unit = {},
    onOpenFeatured: (FeaturedItem) -> Unit = {},
    onOpenItem: (HomeItem, HomeShelf) -> Unit,
    onRefreshMix: () -> Unit = {},
    onRefresh: suspend () -> Unit = { withContext(Dispatchers.IO) { HomeCache.load(force = true) } },
    onOpenShelf: (HomeShelf) -> Unit = {},
    onSync: () -> Unit = {},
    bottomInset: Dp = 120.dp
) {
    val context = LocalContext.current
    val pager = rememberPagerState(pageCount = { featured.size })
    val listState = rememberLazyListState()

    LaunchedEffect(featured.map { it.id }) {
        if (pager.currentPage != 0) pager.scrollToPage(0)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    val pullToRefreshState = rememberPullToRefreshState()
    if (pullToRefreshState.isRefreshing) {
        LaunchedEffect(pullToRefreshState.isRefreshing) {
            onRefresh()
            pullToRefreshState.endRefresh()
            Toast.makeText(context, "Feed refreshed", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .nestedScroll(pullToRefreshState.nestedScrollConnection)
    ) {
        AmbientTint(pager, featured, Modifier.fillMaxSize())

        val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarDissolve(),
            contentPadding = PaddingValues(top = statusBarTopPadding + 12.dp, bottom = bottomInset)
        ) {
            item(key = "home_top_bar") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 20.dp, top = 6.dp, bottom = 14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (hasUpdateAvailable) 148.dp else 100.dp)
                    ) {
                        Text(
                            text = "Home",
                            color = Color.White,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.8).sp,
                        )
                    }
                }
            }

            if (moodChips.isNotEmpty()) {
                item(key = "home_mood_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 22.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 18.dp)
                    ) {
                        item(key = "mood_all") {
                            val isSelected = selectedMood == null
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.10f))
                                    .border(
                                        0.8.dp,
                                        if (isSelected) Color.White else Color.White.copy(alpha = 0.22f),
                                        CircleShape
                                    )
                                    .clickable { onSelectMood(null) }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "All",
                                    color = if (isSelected) Color.Black else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        items(moodChips, key = { it.title }) { chip ->
                            val isSelected = selectedMood == chip.title
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color.White else Color.White.copy(alpha = 0.10f))
                                    .border(
                                        0.8.dp,
                                        if (isSelected) Color.White else Color.White.copy(alpha = 0.22f),
                                        CircleShape
                                    )
                                    .clickable { onSelectMood(if (isSelected) null else chip) }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = chip.title,
                                    color = if (isSelected) Color.Black else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (isMoodLoading && shelves.isEmpty()) {
                item(key = "mood_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 72.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = Color(0xFFFA233B),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp)
                        )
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
                            key = { featured.getOrNull(it)?.id ?: it },
                        ) { page ->
                            val item = featured.getOrNull(page) ?: return@HorizontalPager
                            FeaturedCard(
                                item = item,
                                offsetProvider = { (pager.currentPage - page) + pager.currentPageOffsetFraction },
                                onPlay = { onPlayFeatured(item) },
                                onClick = { onOpenFeatured(item) },
                                onRefresh = if (item.id == "feat_personalized") onRefreshMix else null,
                            )
                        }
                        PagerDots(pager, Modifier.padding(top = 14.dp))
                    }
                }
            }

            items(shelves, key = { it.id }) { shelf ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                ) {
                    ShelfHeader(shelf.title) { onOpenShelf(shelf) }
                    Spacer(Modifier.height(10.dp))
                    when (shelf.style) {
                        ShelfStyle.Songs -> SongsShelf(shelf, onOpenItem = { onOpenItem(it, shelf) })
                        ShelfStyle.Artists -> CardsRow(shelf, onOpenItem = { onOpenItem(it, shelf) }, size = 118.dp)
                        ShelfStyle.Cards -> CardsRow(shelf, onOpenItem = { onOpenItem(it, shelf) }, size = 148.dp)
                        ShelfStyle.Videos -> VideosRow(shelf, onOpenItem = { onOpenItem(it, shelf) })
                    }
                }
            }
        }

        @OptIn(ExperimentalMaterial3Api::class)
        PullToRefreshContainer(
            state = pullToRefreshState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(5f)
        )

        // Floating Top Action Cluster (pinned above list & pull-to-refresh, no Haze dependency)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(10f)
                .statusBarsPadding()
                .padding(top = 14.dp, end = 18.dp)
        ) {
            if (hasUpdateAvailable) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .staticHomeGlass(
                            shape = CircleShape,
                            surfaceAlpha = 0.14f,
                            borderTopAlpha = 0.36f,
                            borderBottomAlpha = 0.10f,
                        )
                        .background(Color(0xFF1ED760).copy(alpha = 0.22f), CircleShape)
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
                    .staticHomeGlass(
                        shape = CircleShape,
                        surfaceAlpha = 0.14f,
                        borderTopAlpha = 0.34f,
                        borderBottomAlpha = 0.10f,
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
                    .staticHomeGlass(
                        shape = CircleShape,
                        surfaceAlpha = 0.16f,
                        borderTopAlpha = 0.42f,
                        borderBottomAlpha = 0.10f,
                    )
                    .bouncyClick(onOpenSettings),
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
    }
}

// ---------- Sub-Components ----------

@Composable
private fun ShelfHeader(title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.4).sp
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun PagerDots(pager: PagerState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pager.pageCount) { idx ->
            val active = pager.currentPage == idx
            val width by animateDpAsState(if (active) 18.dp else 6.dp, label = "dotWidth")
            val color by animateColorAsState(if (active) Color.White else Color.White.copy(alpha = 0.25f), label = "dotColor")
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .height(6.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun FeaturedCard(
    item: FeaturedItem,
    offsetProvider: () -> Float,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    onRefresh: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val cardShape = RoundedCornerShape(20.dp)
    val parallaxShiftPx = with(LocalDensity.current) { 16.dp.toPx() }
    val cardWidthDp = LocalConfiguration.current.screenWidthDp.dp - 64.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .aspectRatio(0.85f)
            .graphicsLayer {
                val absOffset = abs(offsetProvider()).coerceIn(0f, 1f)
                val s = 1f - (absOffset * 0.055f)
                scaleX = s
                scaleY = s
                alpha = 1f - (absOffset * 0.22f)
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
        // 1. Parallax Artwork Layer (draw-layer only, no per-card RenderEffect blur)
        Box(modifier = Modifier.fillMaxSize()) {
            val parallaxModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.12f
                    scaleY = 1.12f
                    translationX = offsetProvider() * parallaxShiftPx
                }

            if (item.collage.size >= 4) {
                val half = cardWidthDp / 2
                Column(modifier = parallaxModifier) {
                    Row(Modifier.weight(1f)) {
                        SizedHomeArtImage(item.collage[0], null, half, half, modifier = Modifier.weight(1f).fillMaxHeight())
                        SizedHomeArtImage(item.collage[1], null, half, half, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(Modifier.weight(1f)) {
                        SizedHomeArtImage(item.collage[2], null, half, half, modifier = Modifier.weight(1f).fillMaxHeight())
                        SizedHomeArtImage(item.collage[3], null, half, half, modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            } else {
                SizedHomeArtImage(
                    url = item.art,
                    contentDescription = item.title,
                    widthDp = cardWidthDp,
                    heightDp = cardWidthDp / 1.04f,
                    modifier = parallaxModifier,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.85f)
                            ),
                            startY = 100f
                        )
                    )
            )
        }

        // 2. Top Specular Eyebrow Glass Tag
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFFE5D52A))
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            ) {
                Text(
                    text = item.eyebrow.uppercase(),
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp
                )
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(13.dp)
                )
            }

            if (onRefresh != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .staticHomeGlass(
                            shape = CircleShape,
                            surfaceAlpha = 0.14f,
                            borderTopAlpha = 0.28f,
                            borderBottomAlpha = 0.08f,
                        )
                        .bouncyClick {
                            onRefresh()
                            Toast.makeText(context, "Fresh Mixes Generated", Toast.LENGTH_SHORT).show()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh Mix",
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
                .staticHomeGlass(
                    shape = RoundedCornerShape(18.dp),
                    surfaceAlpha = 0.16f,
                    borderTopAlpha = 0.28f,
                    borderBottomAlpha = 0.08f,
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .bouncyClick(onPlay),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.Black,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun VideosRow(shelf: HomeShelf, onOpenItem: (HomeItem) -> Unit) {
    val uniqueItems = remember(shelf.items) { shelf.items.distinctBy { it.id } }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(uniqueItems, key = { it.id }) { item ->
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
                    SizedHomeArtImage(
                        url = item.art,
                        contentDescription = null,
                        widthDp = 220.dp,
                        heightDp = 124.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    color = Color.White.copy(alpha = 0.6f),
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
    val uniqueItems = remember(shelf.items) { shelf.items.distinctBy { it.id } }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(uniqueItems, key = { it.id }) { item ->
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
            SizedHomeArtImage(
                url = item.art,
                contentDescription = null,
                widthDp = size,
                heightDp = size,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = item.subtitle,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SongsShelf(
    shelf: HomeShelf,
    onOpenItem: (HomeItem) -> Unit,
    onMoreItem: (HomeItem) -> Unit = {}
) {
    val pages = remember(shelf.items) { shelf.items.distinctBy { it.id }.chunked(4) }
    if (pages.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { pages.size })

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 20.dp),
        pageSpacing = 14.dp,
        key = { pages.getOrNull(it)?.firstOrNull()?.id ?: it },
    ) { pageIdx ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .staticHomeGlass(
                    shape = RoundedCornerShape(22.dp),
                    surfaceAlpha = 0.08f,
                    borderTopAlpha = 0.18f,
                    borderBottomAlpha = 0.06f,
                )
                .padding(vertical = 4.dp)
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
        SizedHomeArtImage(
            url = item.art,
            contentDescription = null,
            widthDp = 52.dp,
            heightDp = 52.dp,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(item.seed.shade(0.5f)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMoreClick) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "More",
                tint = Color.White.copy(alpha = 0.6f)
            )
        }
    }
}
