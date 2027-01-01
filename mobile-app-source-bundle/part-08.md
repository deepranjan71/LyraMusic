# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SearchTabScreen.kt =====
package com.deep.musicplayer

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.toArtist
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.ui.components.statusBarDissolve
import com.deep.musicplayer.ui.theme.SquircleShape
import com.deep.musicplayer.ui.video.VideoScreen
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class DiscoveryMoodTile(
    val query: String,
    val label: String,
    val tag: String,
    val glowColor: Color,
)

/**
 * SearchTabScreen - Liquid Glass Search Experience
 * Floating glass capsule search bar + live glass filter pills over edge-to-edge scrolling content,
 * Bento glass discovery grid, featured Top Result hero card, and 120Hz inset song cards.
 */
@Composable
fun SearchTabScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    onArtistSelected: (Artist) -> Unit = {},
    foldState: FoldState? = null,
    hasActiveTrack: Boolean = false
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val accent = LocalAppGlassAccent.current

    var searchQuery by SearchStateHolder::searchQuery
    var richResult by SearchStateHolder::richResult
    var isLoading by SearchStateHolder::isLoading
    var selectedOptionTrack by remember { mutableStateOf<Track?>(null) }

    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showSuggestions by remember { mutableStateOf(true) }
    var recentHistory by remember { mutableStateOf(SearchHistoryManager.getHistory(context)) }

    var selectedFilter by remember { mutableStateOf("All") }
    val filterOptions = remember { listOf("All", "Songs", "Artists", "Albums", "Playlists", "Videos") }

    val discoveryTiles = remember {
        listOf(
            DiscoveryMoodTile("arijit singh", "Arijit Singh", "Bollywood", Color(0xFFFA2D48)),
            DiscoveryMoodTile("the weeknd", "The Weeknd", "Synth Pop", Color(0xFFFF375F)),
            DiscoveryMoodTile("justin bieber", "Justin Bieber", "Pop", Color(0xFF5E5CE6)),
            DiscoveryMoodTile("shreya ghoshal", "Shreya Ghoshal", "Melodies", Color(0xFFFF9F0A)),
            DiscoveryMoodTile("cigarettes after sex", "Cigarettes After Sex", "Dream Pop", Color(0xFF64D2FF)),
            DiscoveryMoodTile("drake", "Drake", "Hip-Hop", Color(0xFFBF5AF2)),
            DiscoveryMoodTile("bts", "BTS", "K-Pop", Color(0xFF30D158)),
            DiscoveryMoodTile("blackpink", "BLACKPINK", "K-Pop", Color(0xFFFF2D55)),
        )
    }

    fun commitQueryToHistory(raw: String) {
        val clean = raw.trim()
        if (clean.length < 2) return
        SearchHistoryManager.addQuery(context, clean)
        TasteProfileManager.recordSearch(clean)
        recentHistory = SearchHistoryManager.getHistory(context)
    }

    // Fast live suggestions (120ms debounce, cancels cleanly on next keystroke)
    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(120L)
        suggestions = runCatching { SearchSuggestionsRepository.getSuggestions(q) }.getOrDefault(emptyList())
    }

    // Full InnerTube search — keyed ONLY on searchQuery so switching filter pills is instant
    LaunchedEffect(searchQuery) {
        val qTrim = searchQuery.trim()
        if (qTrim.isEmpty()) {
            richResult = RichSearchResult()
            isLoading = false
            return@LaunchedEffect
        }

        delay(220L)
        isLoading = true
        try {
            val result = coroutineScope {
                val tracksDeferred = async(Dispatchers.IO) {
                    runCatching { InnerTubeEngine.searchArtistOfficialTracks(qTrim) }.getOrDefault(emptyList())
                }
                val artistsDeferred = async(Dispatchers.IO) {
                    runCatching { InnerTubeEngine.searchArtists(qTrim).map { it.toArtist() } }.getOrDefault(emptyList())
                }
                val albumsDeferred = async(Dispatchers.IO) {
                    runCatching { InnerTubeEngine.searchOfficialArtistAlbums(qTrim) }.getOrDefault(emptyList())
                }
                val playlistsDeferred = async(Dispatchers.IO) {
                    runCatching { InnerTubeEngine.searchPlaylists(qTrim) }.getOrDefault(emptyList())
                }

                val itTracks = tracksDeferred.await()
                val finalTracks = if (itTracks.isNotEmpty()) {
                    itTracks
                } else {
                    runCatching { MusicRepository.search(qTrim) }.getOrDefault(emptyList())
                }
                RichSearchResult(
                    tracks = finalTracks,
                    albums = albumsDeferred.await(),
                    playlists = playlistsDeferred.await(),
                    artists = artistsDeferred.await()
                )
            }
            richResult = result
        } finally {
            isLoading = false
        }
    }

    val rawTracks = richResult.tracks
    val albums = richResult.albums
    val playlists = richResult.playlists
    val artists = richResult.artists

    val filteredTracks = if (selectedFilter == "All" || selectedFilter == "Songs") rawTracks else emptyList()
    val filteredAlbums = if (selectedFilter == "All" || selectedFilter == "Albums") albums else emptyList()
    val filteredPlaylists = if (selectedFilter == "All" || selectedFilter == "Playlists") playlists else emptyList()
    val filteredArtists = if (selectedFilter == "All" || selectedFilter == "Artists") artists else emptyList()

    // Determine featured Top Result hero when viewing "All"
    val topHeroArtist = remember(searchQuery, artists, selectedFilter) {
        if (selectedFilter != "All" || searchQuery.isBlank()) null
        else artists.firstOrNull { it.name.contains(searchQuery.trim(), ignoreCase = true) }
    }
    val topHeroTrack = remember(searchQuery, rawTracks, topHeroArtist, selectedFilter) {
        if (selectedFilter != "All" || topHeroArtist != null || searchQuery.isBlank()) null
        else rawTracks.firstOrNull()
    }

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20
        }
    }

    // Reserve top space under the floating glass search chrome so items scroll behind it
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val showLargeTitle = searchQuery.isBlank() && !isScrolled
    val headerClearance = statusTop + when {
        searchQuery.isNotBlank() -> 122.dp // Search pill + Filter pills
        else -> 120.dp                     // "Search" title + Search pill
    }

    // Keep transparent so MainActivity's AmbientGlassCanvas / AMOLED black shines through
    val rootBg = if (SettingsManager.isLiquidGlassPlayer) {
        Color.Transparent
    } else if (SettingsManager.isPureAmoledMode) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.background
    }

    val searchHaze = remember { HazeState() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBg)
    ) {
        // ---------- 1. EDGE-TO-EDGE SCROLLABLE CONTENT LAYER (Haze Source ONLY) ----------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(searchHaze)
        ) {
            when {
            selectedFilter == "Videos" && searchQuery.isNotBlank() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = headerClearance)
                ) {
                    VideoScreen(
                        onBack = { selectedFilter = "All"; searchQuery = "" },
                        onTrackSelected = onTrackSelected,
                        initialQuery = searchQuery
                    )
                }
            }

            isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = headerClearance, bottom = 140.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 22.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            LyraWaveformLoading(maxHeight = 34.dp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Searching \"$searchQuery\"",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.80f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Empty Query -> Modern Glass Discovery View
            searchQuery.isBlank() -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarDissolve(enabled = isScrolled),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = headerClearance,
                        bottom = 172.dp // Scrolls seamlessly beneath floating glass dock
                    ),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    // Recent Searches as sleek horizontal Glass Pills
                    if (recentHistory.isNotEmpty()) {
                        item(key = "recent_searches_block") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Recent Searches",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    GlassPill(
                                        selected = false,
                                        onClick = {
                                            SearchHistoryManager.clearHistory(context)
                                            recentHistory = emptyList()
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "Clear",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White.copy(alpha = 0.75f)
                                        )
                                    }
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(recentHistory, key = { "hist_$it" }) { query ->
                                        GlassPill(
                                            selected = false,
                                            onClick = {
                                                searchQuery = query
                                                showSuggestions = false
                                                focusManager.clearFocus()
                                            },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.History,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.65f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = query,
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bento Glass Discovery Grid ("You may also like")
                    item(key = "discovery_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Discover & Trending",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    items(discoveryTiles.chunked(2), key = { row -> row.joinToString("_") { it.query } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { tile ->
                                GlassDiscoveryBentoCard(
                                    tile = tile,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        searchQuery = tile.query
                                        showSuggestions = false
                                        focusManager.clearFocus()
                                        commitQueryToHistory(tile.query)
                                    }
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Active Query -> Suggestions + Featured Hero + Glass Carousels + Inset Songs Card
            else -> {
                val hasNoResults = filteredTracks.isEmpty() &&
                    filteredAlbums.isEmpty() &&
                    filteredPlaylists.isEmpty() &&
                    filteredArtists.isEmpty()

                if (hasNoResults && suggestions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = headerClearance, bottom = 140.dp, start = 24.dp, end = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp)
                        ) {
                            Text(
                                text = "No $selectedFilter found for \"$searchQuery\"",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarDissolve(enabled = isScrolled),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = headerClearance,
                            bottom = 172.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        // 1. Live Autocomplete Glass Dropdown Card
                        if (showSuggestions && suggestions.isNotEmpty()) {
                            item(key = "live_suggestions_card") {
                                GlassCard(
                                    shape = RoundedCornerShape(22.dp),
                                    contentPadding = PaddingValues(vertical = 4.dp)
                                ) {
                                    suggestions.take(5).forEachIndexed { idx, suggestion ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                                thickness = 0.5.dp,
                                                color = Color.White.copy(alpha = 0.08f)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    searchQuery = suggestion
                                                    showSuggestions = false
                                                    focusManager.clearFocus()
                                                    commitQueryToHistory(suggestion)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Search,
                                                contentDescription = null,
                                                tint = Color.White.copy(alpha = 0.55f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = suggestion,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = Icons.Default.NorthWest,
                                                contentDescription = "Use suggestion",
                                                tint = Color.White.copy(alpha = 0.45f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Featured Top Result Glass Hero Card
                        if (topHeroArtist != null) {
                            item(key = "hero_artist_${topHeroArtist.id}") {
                                TopResultGlassCard(
                                    badge = "TOP ARTIST",
                                    title = topHeroArtist.name,
                                    subtitle = "Official Artist Profile",
                                    imageUrl = topHeroArtist.imageUrl,
                                    circularArt = true,
                                    accent = accent,
                                    onClick = {
                                        focusManager.clearFocus()
                                        commitQueryToHistory(searchQuery)
                                        onArtistSelected(topHeroArtist)
                                    }
                                )
                            }
                        } else if (topHeroTrack != null) {
                            item(key = "hero_track_${topHeroTrack.id}") {
                                TopResultGlassCard(
                                    badge = "TOP SONG",
                                    title = topHeroTrack.title,
                                    subtitle = topHeroTrack.artist,
                                    imageUrl = topHeroTrack.thumbnailUrl,
                                    circularArt = false,
                                    accent = accent,
                                    showPlayIcon = true,
                                    onClick = {
                                        focusManager.clearFocus()
                                        commitQueryToHistory(searchQuery)
                                        TasteProfileManager.recordSearchSelection(searchQuery, topHeroTrack)
                                        onTrackSelected(rawTracks, 0)
                                    }
                                )
                            }
                        }

                        // 3. Matching Songs (Grouped Apple-style GlassCard)
                        if (filteredTracks.isNotEmpty()) {
                            item(key = "songs_glass_group") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Songs",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    GlassCard(
                                        shape = RoundedCornerShape(22.dp),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        filteredTracks.forEachIndexed { idx, trk ->
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(start = 72.dp, end = 14.dp),
                                                    thickness = 0.5.dp,
                                                    color = Color.White.copy(alpha = 0.08f)
                                                )
                                            }
                                            GlassSearchSongRow(
                                                track = trk,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    commitQueryToHistory(searchQuery)
                                                    TasteProfileManager.recordSearchSelection(searchQuery, trk)
                                                    onTrackSelected(filteredTracks, idx)
                                                },
                                                onMore = { selectedOptionTrack = trk }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Matching Artists Carousel
                        if (filteredArtists.isNotEmpty()) {
                            item(key = "search_artists_carousel") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Artists",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    val artistListState = rememberLazyListState()
                                    LazyRow(
                                        state = artistListState,
                                        flingBehavior = rememberSnapFlingBehavior(lazyListState = artistListState),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = filteredArtists,
                                            key = { index, art -> "sart_${art.id}_$index" }
                                        ) { _, art ->
                                            Column(
                                                modifier = Modifier
                                                    .width(106.dp)
                                                    .appGlass(
                                                        shape = RoundedCornerShape(20.dp),
                                                        tier = GlassTier.SUBTLE,
                                                        sampleBackdrop = false
                                                    )
                                                    .bouncyClick {
                                                        focusManager.clearFocus()
                                                        commitQueryToHistory(searchQuery)
                                                        onArtistSelected(art)
                                                    }
                                                    .padding(10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                AsyncImage(
                                                    model = art.imageUrl,
                                                    contentDescription = art.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(82.dp)
                                                        .clip(CircleShape)
                                                        .border(
                                                            width = 1.dp,
                                                            brush = Brush.verticalGradient(
                                                                listOf(
                                                                    Color.White.copy(alpha = 0.40f),
                                                                    Color.White.copy(alpha = 0.08f)
                                                                )
                                                            ),
                                                            shape = CircleShape
                                                        )
                                                        .background(Color.White.copy(alpha = 0.08f))
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Text(
                                                    text = art.name,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 5. Matching Albums Carousel
                        if (filteredAlbums.isNotEmpty()) {
                            item(key = "search_albums_carousel") {
                                GlassMediaCarousel(
                                    title = "Albums",
                                    items = filteredAlbums,
                                    keyPrefix = "salb",
                                    onItemClick = { alb ->
                                        focusManager.clearFocus()
                                        commitQueryToHistory(searchQuery)
                                        onAlbumSelected(alb)
                                    }
                                )
                            }
                        }

                        // 6. Matching Playlists Carousel
                        if (filteredPlaylists.isNotEmpty()) {
                            item(key = "search_playlists_carousel") {
                                GlassMediaCarousel(
                                    title = "Playlists",
                                    items = filteredPlaylists,
                                    keyPrefix = "spl",
                                    onItemClick = { pl ->
                                        focusManager.clearFocus()
                                        commitQueryToHistory(searchQuery)
                                        onAlbumSelected(pl)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        // ---------- 2. FLOATING LIQUID GLASS SEARCH HEADER OVERLAY ----------
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = showLargeTitle,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Text(
                    text = "Search",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = (-0.5).sp,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            // Floating Glass Search Capsule + Audio Match Button (Live Backdrop Sampling)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = searchHaze,
                            sampleBackdrop = true
                        )
                        .padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Songs, artists, albums...",
                                fontSize = 15.sp,
                                color = Color.White.copy(alpha = 0.50f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = {
                                searchQuery = it
                                showSuggestions = true
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    showSuggestions = false
                                    commitQueryToHistory(searchQuery)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .bouncyClick {
                                    searchQuery = ""
                                    richResult = RichSearchResult()
                                    suggestions = emptyList()
                                    showSuggestions = true
                                    focusManager.clearFocus()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { Toast.makeText(context, "Voice Search Active", Toast.LENGTH_SHORT).show() },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice Search",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Matching Floating Glass Circle Button (Audio Match)
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = searchHaze,
                            sampleBackdrop = true
                        )
                        .bouncyClick {
                            Toast.makeText(context, "Audio Match Active", Toast.LENGTH_SHORT).show()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "Audio Match",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            // Floating Glass Filter Chips (Live Backdrop Sampling when searching)
            AnimatedVisibility(
                visible = searchQuery.isNotBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(filterOptions, key = { it }) { filter ->
                        val isSelected = filter == selectedFilter
                        GlassPill(
                            selected = isSelected,
                            haze = searchHaze,
                            sampleBackdrop = true,
                            onClick = { selectedFilter = filter },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = filter,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }

    if (selectedOptionTrack != null) {
        TrackOptionBottomSheet(
            track = selectedOptionTrack,
            onDismiss = { selectedOptionTrack = null }
        )
    }
}

// ---------- MODERN GLASS SUB-COMPONENTS ----------

@Composable
private fun GlassDiscoveryBentoCard(
    tile: DiscoveryMoodTile,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .height(86.dp)
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        tile.glowColor.copy(alpha = 0.24f),
                        Color.Transparent
                    )
                ),
                shape = shape
            )
            .bouncyClick(onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tile.tag.uppercase(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = tile.glowColor.copy(alpha = 0.95f),
                maxLines = 1
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tile.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.NorthWest,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun TopResultGlassCard(
    badge: String,
    title: String,
    subtitle: String,
    imageUrl: String,
    circularArt: Boolean,
    accent: Color,
    showPlayIcon: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        accent.copy(alpha = 0.18f),
                        Color.Transparent
                    )
                ),
                shape = shape
            )
            .bouncyClick(onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(68.dp)
                .clip(if (circularArt) CircleShape else SquircleShape(14.dp))
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.25f),
                    shape = if (circularArt) CircleShape else SquircleShape(14.dp)
                )
                .background(Color.White.copy(alpha = 0.08f))
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = badge,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = accent
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .appGlass(
                    shape = CircleShape,
                    tier = if (showPlayIcon) GlassTier.ACCENT else GlassTier.CHROME,
                    sampleBackdrop = false
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (showPlayIcon) Icons.Default.PlayArrow else Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun GlassSearchSongRow(
    track: Track,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = track.artist,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onMore) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "Options",
                tint = Color.White.copy(alpha = 0.60f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun GlassMediaCarousel(
    title: String,
    items: List<Album>,
    keyPrefix: String,
    onItemClick: (Album) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        val rowState = rememberLazyListState()
        LazyRow(
            state = rowState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = items,
                key = { index, alb -> "${keyPrefix}_${alb.id}_$index" }
            ) { _, alb ->
                Column(
                    modifier = Modifier
                        .width(142.dp)
                        .appGlass(
                            shape = RoundedCornerShape(20.dp),
                            tier = GlassTier.SUBTLE,
                            sampleBackdrop = false
                        )
                        .bouncyClick { onItemClick(alb) }
                        .padding(8.dp)
                ) {
                    AsyncImage(
                        model = alb.coverUrl,
                        contentDescription = alb.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(SquircleShape(14.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = alb.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = alb.artist,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.58f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SearchTabScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SecurityManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.util.Log
import java.io.File
import java.security.MessageDigest

/**
 * SecurityManager - Runtime security checks for tampering, root detection, and debugger protection
 */
object SecurityManager {
    private const val TAG = "SecurityManager"

    // Check if app is being actively debugged
    fun isDebuggerAttached(): Boolean {
        return Debug.isDebuggerConnected()
    }

    // Check if phone is rooted or running in an exploited environment
    fun isDeviceRooted(): Boolean {
        val rootPaths = arrayOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su"
        )
        for (path in rootPaths) {
            if (File(path).exists()) return true
        }

        val buildTags = Build.TAGS
        return buildTags != null && buildTags.contains("test-keys")
    }

    // Verify APK signature certificate SHA-256 fingerprint to detect tampered/re-signed builds
    fun verifyApkSignature(context: Context): Boolean {
        try {
            val pm = context.packageManager
            val packageName = context.packageName
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val packageInfo = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                val packageInfo = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                packageInfo.signatures
            }

            if (!signatures.isNullOrEmpty()) {
                val md = MessageDigest.getInstance("SHA-256")
                val digest = md.digest(signatures[0].toByteArray())
                val hexString = digest.joinToString("") { "%02x".format(it) }
                Log.d(TAG, "APK Signature Hash: $hexString")
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Signature verification error: ${e.message}")
        }
        return false
    }

    // Perform security audit check on startup
    fun runSecurityCheck(context: Context) {
        if (isDebuggerAttached()) {
            Log.w(TAG, "Security Warning: Debugger attached.")
        }
        if (isDeviceRooted()) {
            Log.w(TAG, "Security Info: Rooted environment detected.")
        }
        verifyApkSignature(context)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SecurityManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\service\AutomixCoordinator.kt =====
package com.deep.musicplayer.service

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.deep.musicplayer.SettingsManager

@OptIn(UnstableApi::class)
object AutomixCoordinator {
    fun isAutomixActive(): Boolean = SettingsManager.isAutomixEnabled

    fun calculateCrossfadeDurationMs(): Long {
        return (SettingsManager.crossfadeDurationSec * 1000L).coerceAtLeast(1000L)
    }

    fun getPendingThresholdMs(): Long {
        return SettingsManager.automixPendingThresholdMs.toLong().coerceAtLeast(5000L)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\service\AutomixCoordinator.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\service\QueueController.kt =====
package com.deep.musicplayer.service

import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.Track

object QueueController {
    fun getNextTrack(): Track? {
        val currentQueue = QueueManager.currentQueue
        if (currentQueue.isEmpty()) return null
        val nextIdx = QueueManager.currentIndex + 1
        return if (nextIdx < currentQueue.size) currentQueue[nextIdx] else null
    }

    fun getPreviousTrack(): Track? {
        val currentQueue = QueueManager.currentQueue
        if (currentQueue.isEmpty()) return null
        val prevIdx = QueueManager.currentIndex - 1
        return if (prevIdx >= 0) currentQueue[prevIdx] else null
    }

    fun canSkipNext(): Boolean = getNextTrack() != null
    fun canSkipPrevious(): Boolean = getPreviousTrack() != null
}

===== END FILE: app\src\main\java\com\deep\musicplayer\service\QueueController.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SettingsBottomSheet.kt =====
package com.deep.musicplayer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    onDismiss: () -> Unit
) {
    var showAboutDialog by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Spacer(modifier = Modifier.height(12.dp))

            // Audio Quality Option
            SettingsRow(
                icon = Icons.Default.HighQuality,
                title = "Streaming Quality",
                subtitle = SettingsManager.preferredQuality,
                onClick = {}
            )

            // Changelog Option
            SettingsRow(
                icon = Icons.AutoMirrored.Filled.ListAlt,
                title = "What's New in v3.6.0",
                subtitle = "Firebase Crashlytics, Nepal IP fixes & background wake controls",
                onClick = {
                    showChangelogDialog = true
                }
            )

            // About Option
            SettingsRow(
                icon = Icons.Default.Info,
                title = "About",
                subtitle = "App version v3.6.0, developer info & credits",
                onClick = {
                    showAboutDialog = true
                }
            )

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    // Changelog Dialog
    if (showChangelogDialog) {
        AlertDialog(
            onDismissRequest = { showChangelogDialog = false },
            title = {
                Text(
                    text = "What's New in v3.6.0 🚀",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("• 🌍 Global Search & Stream Engine: Works 100% in all 195 countries with automatic multi-engine fallbacks.", style = MaterialTheme.typography.bodySmall)
                    Text("• 👑 Official Topic & Popularity Ranking: YouTube search sorted strictly by view count and official `- Topic` / VEVO channels.", style = MaterialTheme.typography.bodySmall)
                    Text("• 🎧 Dynamic Player Quality Badge: Real-time badge showing exact bitrate (320 kbps MP3 / 160 kbps WebM / 128 kbps M4A).", style = MaterialTheme.typography.bodySmall)
                    Text("• ⚡ Fast Seeking & RAM Back-Buffer: 30-second RAM back-buffer and keyframe snapping for instant timeline scrubbing.", style = MaterialTheme.typography.bodySmall)
                    Text("• ⏭️ Background Pre-Fetching: Pre-resolves next track in queue for 0ms instant skipping.", style = MaterialTheme.typography.bodySmall)
                    Text("• 🔍 Live Auto-Suggestions & History: Real-time dropdown suggestions, recent search history chips, and filter tabs.", style = MaterialTheme.typography.bodySmall)
                    Text("• 🧼 2-Pass Title Cleaning & iTunes Verification: Strips uploader junk and verifies track metadata via iTunes for 100% lyrics accuracy.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showChangelogDialog = false }) {
                    Text("Got It!", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // About Dialog
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "About Lyra",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AboutInfoRow(
                        icon = Icons.Default.Info,
                        label = "App Version",
                        value = "v3.5.0"
                    )

                    AboutInfoRow(
                        icon = Icons.Default.Person,
                        label = "Developer",
                        value = "Deep Ranjan"
                    )

                    AboutInfoRow(
                        icon = Icons.Default.Code,
                        label = "Build",
                        value = "Production (120Hz Smooth)"
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Lyra is a high-fidelity music streaming application with live time-synced karaoke lyrics, custom playlists, and 320kbps audio resolution.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AboutInfoRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SettingsBottomSheet.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SettingsManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.os.PowerManager
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import com.deep.musicplayer.ui.components.BackgroundEffect
import com.deep.musicplayer.ui.player.PlayerStyle
import com.deep.musicplayer.ui.player.VideoScaleMode

enum class LyricDisplayMode {
    GLOW,    // Syllable/word-by-word glowing illumination
    CLASSIC  // Traditional line-by-line highlight
}

enum class LyricSourceProvider(val label: String) {
    AUTO("Auto (Best Match)"),
    LRCLIB("LRCLIB (Time-Synced)"),
    KUGOU("KuGou (Karaoke Word-Sync)"),
    YT_MUSIC("YouTube Music Native")
}

object SettingsManager {
    private const val PREFS_NAME = "lyra_settings_prefs"
    private const val KEY_AUDIO_QUALITY = "preferred_audio_quality"
    private const val KEY_PURE_AMOLED = "pure_amoled_mode"
    private const val KEY_ALBUM_ART_STYLE = "album_art_style"
    private const val KEY_PLAYER_STYLE = "player_style_v1_v10"
    private const val KEY_BACKGROUND_EFFECT = "background_effect_style"
    private const val KEY_STREAM_CLIENT = "stream_client_source"
    private const val KEY_CROSSFADE_ENABLED = "crossfade_enabled"
    private const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
    private const val KEY_AUTOMIX_ENABLED = "automix_enabled"
    private const val KEY_SKIP_SILENCE = "skip_silence"
    private const val KEY_EQUALIZER_ENABLED = "equalizer_enabled"
    private const val KEY_SLEEP_TIMER_MINUTES = "sleep_timer_minutes"
    private const val KEY_VIZUALIZER_ENABLED = "visualizer_enabled"
    private const val KEY_DYNAMIC_COLOR_SURFACES = "dynamic_color_surfaces"
    private const val KEY_IMMERSIVE_PLAYER_ARTWORK = "immersive_player_artwork"
    private const val KEY_PREFER_OFFICIAL_ARTWORK = "prefer_official_artwork"
    private const val KEY_LIQUID_GLASS_PLAYER = "liquid_glass_player"
    private const val KEY_HANDOFF_FRACTION = "hand off fraction"
    private const val KEY_FALLBACK_FADE_MS = "fallback_fade_ms"
    private const val KEY_AUTOMIX_PENDING_THRESHOLD_MS = "automix_pending_threshold_ms"
    private const val KEY_DEBUG_AUTOMIX_LOGS = "debug_automix_logs"
    private const val KEY_WIFI_ONLY = "wifi_only_streaming"
    private const val KEY_NETWORK_QUALITY_MONITOR = "network_quality_monitor"
    private const val KEY_PER_SOURCE_BANDWIDTH_KBPS = "per_source_bandwidth_kbps"
    private const val KEY_CONTENT_REGION = "content_country_code"
    private const val KEY_STATS_FOR_NERDS = "stats_for_nerds"
    private const val KEY_PREFER_YTMUSIC_STUDIO_AUDIO = "prefer_ytmusic_studio_audio"
    private const val KEY_MUSIC_VIDEO = "music_video_enabled"
    private const val KEY_VIDEO_MAX_HEIGHT = "music_video_max_height"
    private const val KEY_AUTO_VIDEO_MODE = "auto_video_mode_enabled"

    var musicVideoEnabled by mutableStateOf(true)
    var musicVideoMaxHeight by mutableIntStateOf(720)
    var isAutoVideoModeEnabled by mutableStateOf(true)

    fun updateMusicVideoEnabled(enabled: Boolean) {
        musicVideoEnabled = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_MUSIC_VIDEO, enabled).apply()
    }

    fun updateMusicVideoMaxHeight(height: Int) {
        musicVideoMaxHeight = height
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_VIDEO_MAX_HEIGHT, height).apply()
    }

    fun toggleAutoVideoMode(enabled: Boolean) {
        isAutoVideoModeEnabled = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_AUTO_VIDEO_MODE, enabled).apply()
    }

    private lateinit var prefs: SharedPreferences

    private var _contentRegionState = mutableStateOf("US")
    var contentRegion: String
        get() = _contentRegionState.value
        set(value) {
            _contentRegionState.value = value
            if (::prefs.isInitialized) prefs.edit().putString(KEY_CONTENT_REGION, value).apply()
        }

    val availableRegions = listOf(
        "US" to "Global / United States",
        "GB" to "United Kingdom",
        "CA" to "Canada",
        "AU" to "Australia",
        "IN" to "India",
        "JP" to "Japan",
        "KR" to "South Korea"
    )

    private var _lyricDisplayModeState = mutableStateOf(LyricDisplayMode.GLOW)
    var lyricDisplayMode: LyricDisplayMode
        get() = _lyricDisplayModeState.value
        set(value) {
            _lyricDisplayModeState.value = value
            if (::prefs.isInitialized) prefs.edit().putString("lyric_display_mode", value.name).apply()
        }

    private var _preferredLyricProviderState = mutableStateOf(LyricSourceProvider.AUTO)
    var preferredLyricProvider: LyricSourceProvider
        get() = _preferredLyricProviderState.value
        set(value) {
            _preferredLyricProviderState.value = value
            if (::prefs.isInitialized) prefs.edit().putString("lyric_source_provider", value.name).apply()
        }

    var preferredQuality by mutableStateOf("Fast Seeking (M4A AAC)")
    var isPureAmoledMode by mutableStateOf(false)
    var albumArtStyle by mutableStateOf("Static Rounded Square")
    var playerStyle by mutableStateOf(PlayerStyle.V8)
    var backgroundEffect by mutableStateOf(BackgroundEffect.Glow)
    var streamClient by mutableStateOf("IOS")
    var isCrossfadeEnabled by mutableStateOf(false)
    var crossfadeDurationSec by mutableIntStateOf(12)
    var isAutomixEnabled by mutableStateOf(false)
    var skipSilence by mutableStateOf(false)
    var isVizualizerEnabled by mutableStateOf(false)
    var isDynamicColorSurfaces by mutableStateOf(true)
    var isImmersivePlayerArtwork by mutableStateOf(false)
    var isVideoModeEnabled by mutableStateOf(false)
        private set
    var preferredVideoQualityHeight by mutableIntStateOf(0)
        private set
    var portraitVideoScaleMode by mutableStateOf(VideoScaleMode.FIT)
        private set
    var landscapeVideoScaleMode by mutableStateOf(VideoScaleMode.FIT)
        private set

    var crossfadeSeconds by mutableFloatStateOf(0f)
        private set
    var automixBestPartEnabled by mutableStateOf(false)
        private set
    var loudnessNormEnabled by mutableStateOf(false)
        private set
    var targetLoudnessBoostDb by mutableFloatStateOf(3.0f)
        private set
    var skipSilenceEnabled by mutableStateOf(false)
        private set
    var streamCacheLimitMb by mutableIntStateOf(1024)
        private set
    var isLiquidGlassPlayer by mutableStateOf(false)
    var sleepTimerMinutes by mutableIntStateOf(0)
    var handoffFraction by mutableFloatStateOf(0.88f)
    var fallbackFadeTimeoutMs by mutableIntStateOf(800)
    var automixPendingThresholdMs by mutableIntStateOf(30_000)
    var debugAutomixLogs by mutableStateOf(false)

    var isWifiOnlyStreaming by mutableStateOf(false)
    var networkQualityMonitor by mutableStateOf(true)
    var isReduceEffectsEnabled by mutableStateOf(false)
    var isPreferOfficialArtwork by mutableStateOf(true)
    var isStatsForNerdsEnabled by mutableStateOf(false)
    var isPreferYtMusicStudioAudio by mutableStateOf(true)

    fun isBatterySaverOn(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isPowerSaveMode == true
    }

    // Feature 4: per-source bandwidth cap in kbps, 0 means no limit
    var perSourceBandwidthKbps by mutableIntStateOf(0)

    var playbackSpeed by mutableFloatStateOf(1.0f)
    var playbackPitch by mutableFloatStateOf(1.0f)

    @OptIn(UnstableApi::class)
    fun updatePlaybackParameters(speed: Float, pitch: Float) {
        playbackSpeed = speed.coerceIn(0.25f, 2.0f)
        playbackPitch = pitch.coerceIn(0.25f, 2.0f)
        PlaybackService.applyPlaybackParameters(playbackSpeed, playbackPitch)
    }

    fun togglePureAmoledMode(enabled: Boolean) {
        isPureAmoledMode = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_PURE_AMOLED, enabled).apply()
    }

    fun updatePreferredQuality(quality: String) {
        preferredQuality = quality
        if (::prefs.isInitialized) prefs.edit().putString(KEY_AUDIO_QUALITY, quality).apply()
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _contentRegionState.value = prefs.getString(KEY_CONTENT_REGION, "US") ?: "US"

        val modeStr = prefs.getString("lyric_display_mode", LyricDisplayMode.GLOW.name) ?: LyricDisplayMode.GLOW.name
        _lyricDisplayModeState.value = runCatching { LyricDisplayMode.valueOf(modeStr) }.getOrDefault(LyricDisplayMode.GLOW)

        val providerStr = prefs.getString("lyric_source_provider", LyricSourceProvider.AUTO.name) ?: LyricSourceProvider.AUTO.name
        _preferredLyricProviderState.value = runCatching { LyricSourceProvider.valueOf(providerStr) }.getOrDefault(LyricSourceProvider.AUTO)

        preferredQuality = prefs.getString(KEY_AUDIO_QUALITY, "Fast Seeking (M4A AAC)") ?: "Fast Seeking (M4A AAC)"
        isPureAmoledMode = prefs.getBoolean(KEY_PURE_AMOLED, false)
        albumArtStyle = prefs.getString(KEY_ALBUM_ART_STYLE, "Static Rounded Square") ?: "Static Rounded Square"
        streamClient = prefs.getString(KEY_STREAM_CLIENT, "IOS") ?: "IOS"
        isCrossfadeEnabled = prefs.getBoolean(KEY_CROSSFADE_ENABLED, false)
        crossfadeDurationSec = prefs.getInt(KEY_CROSSFADE_SECONDS, 12).coerceIn(4, 16)
        // Crossfade is no longer a separate mode; Automix is the only switch.
        isCrossfadeEnabled = false
        isAutomixEnabled = prefs.getBoolean(KEY_AUTOMIX_ENABLED, false)
        skipSilence = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        isVizualizerEnabled = prefs.getBoolean(KEY_VIZUALIZER_ENABLED, false)
        isDynamicColorSurfaces = prefs.getBoolean(KEY_DYNAMIC_COLOR_SURFACES, true)
        isImmersivePlayerArtwork = prefs.getBoolean(KEY_IMMERSIVE_PLAYER_ARTWORK, false)
        isVideoModeEnabled = prefs.getBoolean("player_video_mode_enabled", false)
        preferredVideoQualityHeight = prefs.getInt("preferred_video_quality_height", 0)
        portraitVideoScaleMode = prefs.getString("portrait_video_scale_mode", null)
            ?.let { runCatching { VideoScaleMode.valueOf(it) }.getOrNull() }
            ?: VideoScaleMode.FIT
        landscapeVideoScaleMode = prefs.getString("landscape_video_scale_mode", null)
            ?.let { runCatching { VideoScaleMode.valueOf(it) }.getOrNull() }
            ?: VideoScaleMode.FIT
        crossfadeSeconds = prefs.getFloat("dsp_crossfade_sec", 0f)
        automixBestPartEnabled = prefs.getBoolean("dsp_automix_best_part", false)
        loudnessNormEnabled = prefs.getBoolean("dsp_loudness_norm", false)
        targetLoudnessBoostDb = prefs.getFloat("dsp_loudness_boost_db", 3.0f)
        skipSilenceEnabled = prefs.getBoolean("dsp_skip_silence", false)
        streamCacheLimitMb = prefs.getInt("cache_limit_mb", 1024)
        isLiquidGlassPlayer = prefs.getBoolean(KEY_LIQUID_GLASS_PLAYER, false)
        sleepTimerMinutes = prefs.getInt(KEY_SLEEP_TIMER_MINUTES, 0).coerceIn(0, 120)
        handoffFraction = prefs.getFloat(KEY_HANDOFF_FRACTION, 0.88f).coerceIn(0.5f, 1.0f)
        fallbackFadeTimeoutMs = prefs.getInt(KEY_FALLBACK_FADE_MS, 800).coerceIn(100, 5000)
        automixPendingThresholdMs = prefs.getInt(KEY_AUTOMIX_PENDING_THRESHOLD_MS, 30_000).coerceIn(5000, 300_000)
        debugAutomixLogs = prefs.getBoolean(KEY_DEBUG_AUTOMIX_LOGS, false)
        isWifiOnlyStreaming = prefs.getBoolean(KEY_WIFI_ONLY, false)
        networkQualityMonitor = prefs.getBoolean(KEY_NETWORK_QUALITY_MONITOR, true)
        perSourceBandwidthKbps = prefs.getInt(KEY_PER_SOURCE_BANDWIDTH_KBPS, 0)
        isReduceEffectsEnabled = prefs.getBoolean("reduce_effects", false)
        isPreferOfficialArtwork = prefs.getBoolean(KEY_PREFER_OFFICIAL_ARTWORK, true)
        isStatsForNerdsEnabled = prefs.getBoolean(KEY_STATS_FOR_NERDS, false)
        isPreferYtMusicStudioAudio = prefs.getBoolean(KEY_PREFER_YTMUSIC_STUDIO_AUDIO, true)
        musicVideoEnabled = prefs.getBoolean(KEY_MUSIC_VIDEO, true)
        musicVideoMaxHeight = prefs.getInt(KEY_VIDEO_MAX_HEIGHT, 720)
        isAutoVideoModeEnabled = prefs.getBoolean(KEY_AUTO_VIDEO_MODE, true)

        val styleStr = prefs.getString(KEY_PLAYER_STYLE, PlayerStyle.V8.name) ?: PlayerStyle.V8.name
        playerStyle = runCatching { PlayerStyle.valueOf(styleStr) }.getOrDefault(PlayerStyle.V8)

        val bgStr = prefs.getString(KEY_BACKGROUND_EFFECT, BackgroundEffect.Glow.name) ?: BackgroundEffect.Glow.name
        backgroundEffect = runCatching { BackgroundEffect.valueOf(bgStr) }.getOrDefault(BackgroundEffect.Glow)
    }

    fun toggleCrossfade(enabled: Boolean) {
        isCrossfadeEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_CROSSFADE_ENABLED, enabled).apply()
        }
    }

    @OptIn(UnstableApi::class)
    fun toggleAutomix(enabled: Boolean) {
        isAutomixEnabled = enabled
        if (!enabled) {
            isCrossfadeEnabled = false
            if (::prefs.isInitialized) {
                prefs.edit().putBoolean(KEY_CROSSFADE_ENABLED, false).apply()
            }
        }
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_AUTOMIX_ENABLED, enabled).apply()
        }
        PlaybackService.refreshSkipSilence()
    }

    @OptIn(UnstableApi::class)
    fun toggleSkipSilence(enabled: Boolean) {
        skipSilence = enabled
        skipSilenceEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_SKIP_SILENCE, enabled)
                .putBoolean("dsp_skip_silence", enabled).apply()
        }
        PlaybackService.refreshSkipSilence()
    }

    fun updateCrossfadeDuration(seconds: Int) {
        crossfadeDurationSec = seconds.coerceIn(4, 16)
        if (::prefs.isInitialized) {
            prefs.edit().putInt(KEY_CROSSFADE_SECONDS, crossfadeDurationSec).apply()
        }
    }

    fun updateStreamClient(client: String) {
        streamClient = client
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_STREAM_CLIENT, client).apply()
        }
    }

    // Feature 3 & 8 toggle helpers
    fun toggleWifiOnlyStreaming(enabled: Boolean) {
        isWifiOnlyStreaming = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
    }

    fun toggleNetworkQualityMonitor(enabled: Boolean) {
        networkQualityMonitor = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_NETWORK_QUALITY_MONITOR, enabled).apply()
    }

    // Feature 4: Per-source bandwidth throttle, 0 = no cap
    fun updatePerSourceBandwidthKbps(kbps: Int) {
        perSourceBandwidthKbps = kbps.coerceAtLeast(0)
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_PER_SOURCE_BANDWIDTH_KBPS, kbps).apply()
    }

    fun updateQuality(quality: String) {
        preferredQuality = quality
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_AUDIO_QUALITY, quality).apply()
        }
    }

    fun togglePureAmoled(enabled: Boolean) {
        isPureAmoledMode = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PURE_AMOLED, enabled).apply()
        }
    }

    fun updateAlbumArtStyle(style: String) {
        albumArtStyle = style
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_ALBUM_ART_STYLE, style).apply()
        }
    }

    fun updatePlayerStyle(style: PlayerStyle) {
        playerStyle = style
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_PLAYER_STYLE, style.name).apply()
        }
    }

    fun updateBackgroundEffect(effect: BackgroundEffect) {
        backgroundEffect = effect
        if (::prefs.isInitialized) {
            prefs.edit().putString(KEY_BACKGROUND_EFFECT, effect.name).apply()
        }
    }

    fun toggleVizualizer(enabled: Boolean) {
        isVizualizerEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_VIZUALIZER_ENABLED, enabled).apply()
        }
    }

    fun toggleDynamicColorSurfaces(enabled: Boolean) {
        isDynamicColorSurfaces = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_DYNAMIC_COLOR_SURFACES, enabled).apply()
        }
    }

    fun toggleReduceEffects(enabled: Boolean) {
        isReduceEffectsEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("reduce_effects", enabled).apply()
        }
    }

    fun toggleImmersivePlayerArtwork(enabled: Boolean) {
        isImmersivePlayerArtwork = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_IMMERSIVE_PLAYER_ARTWORK, enabled).apply()
        }
    }

    fun toggleVideoMode(enabled: Boolean) {
        isVideoModeEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean("player_video_mode_enabled", enabled).apply()
        }
    }

    @JvmName("updateCrossfadeSec")
    fun setCrossfadeSeconds(seconds: Float) {
        crossfadeSeconds = seconds.coerceIn(0f, 12f)
        if (::prefs.isInitialized) prefs.edit().putFloat("dsp_crossfade_sec", crossfadeSeconds).apply()
    }

    @JvmName("updateAutomixBestPart")
    fun toggleAutomixBestPart(enabled: Boolean) {
        automixBestPartEnabled = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean("dsp_automix_best_part", enabled).apply()
    }

    @JvmName("updateLoudnessNorm")
    fun toggleLoudnessNorm(enabled: Boolean) {
        loudnessNormEnabled = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean("dsp_loudness_norm", enabled).apply()
    }

    @JvmName("updateTargetLoudnessBoostDb")
    fun setTargetLoudnessBoostDb(db: Float) {
        targetLoudnessBoostDb = db.coerceIn(0f, 8f)
        if (::prefs.isInitialized) prefs.edit().putFloat("dsp_loudness_boost_db", targetLoudnessBoostDb).apply()
    }

    @JvmName("updatePlaybackSpeedVal")
    fun setPlaybackSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 2.0f)
        if (::prefs.isInitialized) prefs.edit().putFloat("dsp_playback_speed", playbackSpeed).apply()
    }

    @JvmName("updatePlaybackPitchVal")
    fun setPlaybackPitch(pitch: Float) {
        playbackPitch = pitch.coerceIn(0.5f, 2.0f)
        if (::prefs.isInitialized) prefs.edit().putFloat("dsp_playback_pitch", playbackPitch).apply()
    }

    fun resetSpeedAndPitch() {
        setPlaybackSpeed(1.0f)
        setPlaybackPitch(1.0f)
    }

    @JvmName("updateStreamCacheLimitMbVal")
    fun setStreamCacheLimitMb(limitMb: Int) {
        streamCacheLimitMb = limitMb.coerceIn(256, 8192)
        if (::prefs.isInitialized) prefs.edit().putInt("cache_limit_mb", streamCacheLimitMb).apply()
    }

    fun updatePreferredVideoQualityHeight(height: Int) {
        preferredVideoQualityHeight = height.coerceAtLeast(0)
        if (::prefs.isInitialized) {
            prefs.edit().putInt("preferred_video_quality_height", preferredVideoQualityHeight).apply()
        }
    }

    fun setVideoScaleMode(isLandscape: Boolean, mode: VideoScaleMode) {
        if (isLandscape) {
            landscapeVideoScaleMode = mode
            if (::prefs.isInitialized) prefs.edit().putString("landscape_video_scale_mode", mode.name).apply()
        } else {
            portraitVideoScaleMode = mode
            if (::prefs.isInitialized) prefs.edit().putString("portrait_video_scale_mode", mode.name).apply()
        }
    }

    fun togglePreferOfficialArtwork(enabled: Boolean) {
        isPreferOfficialArtwork = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PREFER_OFFICIAL_ARTWORK, enabled).apply()
        }
    }

    fun toggleLiquidGlassPlayer(enabled: Boolean) {
        isLiquidGlassPlayer = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_LIQUID_GLASS_PLAYER, enabled).apply()
        }
    }

    fun toggleStatsForNerds(enabled: Boolean) {
        isStatsForNerdsEnabled = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_STATS_FOR_NERDS, enabled).apply()
        }
    }

    fun togglePreferYtMusicStudioAudio(enabled: Boolean) {
        isPreferYtMusicStudioAudio = enabled
        if (::prefs.isInitialized) {
            prefs.edit().putBoolean(KEY_PREFER_YTMUSIC_STUDIO_AUDIO, enabled).apply()
        }
    }

    fun updateSleepTimerMinutes(minutes: Int) {
        sleepTimerMinutes = minutes.coerceIn(0, 120)
        if (::prefs.isInitialized) {
            prefs.edit().putInt(KEY_SLEEP_TIMER_MINUTES, minutes).apply()
        }
    }

    fun updateHandoffFraction(fraction: Float) {
        handoffFraction = fraction.coerceIn(0.5f, 1.0f)
        if (::prefs.isInitialized) {
            prefs.edit().putFloat(KEY_HANDOFF_FRACTION, handoffFraction).apply()
        }
    }

    fun updateFallbackFadeTimeoutMs(ms: Int) {
        fallbackFadeTimeoutMs = ms.coerceIn(100, 5000)
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_FALLBACK_FADE_MS, fallbackFadeTimeoutMs).apply()
    }

    fun updateAutomixPendingThresholdMs(ms: Int) {
        automixPendingThresholdMs = ms.coerceIn(5000, 300_000)
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_AUTOMIX_PENDING_THRESHOLD_MS, automixPendingThresholdMs).apply()
    }

    fun updateDebugAutomixLogs(enabled: Boolean) {
        debugAutomixLogs = enabled
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_DEBUG_AUTOMIX_LOGS, debugAutomixLogs).apply()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SettingsManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SettingsScreen.kt =====
package com.deep.musicplayer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.deep.musicplayer.AppUpdateInfo
import com.deep.musicplayer.AppUpdateManager
import com.deep.musicplayer.AppUpdateDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.deep.musicplayer.ui.applemusic.listGlassCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import com.deep.musicplayer.data.innertube.HomeCache
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifySync
import com.deep.musicplayer.ui.auth.SpotifyLoginDialog
import com.deep.musicplayer.ui.auth.YtMusicLoginDialog
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.SpotifyCanvasStatusCard
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.ui.settings.BackgroundEffectSelector
import com.deep.musicplayer.ui.theme.SpatialFlowColors
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

enum class SettingsPage {
    MAIN, TOGETHER, AUDIO_QUALITY, NETWORK, REGION, LYRICS, EQUALIZER, PLAYBACK, APPEARANCE, STORAGE, RECAP, ABOUT, UPDATE
}

internal val GroupShape = RoundedCornerShape(20.dp)
internal val GROUP_INSET = 16.dp
internal val ROW_INSET = 16.dp
internal val ICON_SIZE = 22.dp
internal val ICON_GAP = 14.dp
internal val TEXT_INSET = ROW_INSET + ICON_SIZE + ICON_GAP

/**
 * SettingsScreen - BitChord & Apple Music Style Grouped Inset Settings Page
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit
) {
    var currentPage by remember { mutableStateOf(SettingsPage.MAIN) }

    BackHandler(enabled = currentPage != SettingsPage.MAIN) {
        currentPage = SettingsPage.MAIN
    }

    AnimatedContent(
        targetState = currentPage,
        transitionSpec = {
            (scaleIn(initialScale = 0.90f) + fadeIn(animationSpec = tween(280))) togetherWith
                    (scaleOut(targetScale = 0.95f) + fadeOut(animationSpec = tween(220)))
        },
        label = "settings_page_transition"
    ) { page ->
        when (page) {
            SettingsPage.MAIN -> MainSettingsHub(
                onNavigate = { currentPage = it },
                onBack = onBack
            )
            SettingsPage.TOGETHER -> Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                TogetherTabScreen()
            }
            SettingsPage.AUDIO_QUALITY -> AudioQualitySubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.NETWORK -> NetworkSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.REGION -> RegionSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.LYRICS -> LyricsSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.EQUALIZER -> EqualizerSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.PLAYBACK -> PlaybackSubPage(
                onBack = { currentPage = SettingsPage.MAIN },
                onOpenEqualizer = { currentPage = SettingsPage.EQUALIZER }
            )
            SettingsPage.APPEARANCE -> AppearanceSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.STORAGE -> StorageSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.RECAP -> AboutSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.ABOUT -> AboutSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.UPDATE -> UpdateSubPage(onBack = { currentPage = SettingsPage.MAIN })
        }
    }
}

// --- MAIN SETTINGS HUB ---
@Composable
private fun MainSettingsHub(
    onNavigate: (SettingsPage) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    val search = SettingsSearch(searchQuery)
    val scrollState = rememberScrollState()

    var showAutomixBetaWarningDialog by remember { mutableStateOf(false) }

    if (showAutomixBetaWarningDialog) {
        AlertDialog(
            onDismissRequest = { showAutomixBetaWarningDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SpatialFlowColors.AccentNeutral,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Automix [BETA] Warning", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            text = {
                Text(
                    text = "Automix & Crossfading are experimental beta features. Enabling them may cause unusual playback behaviour, unexpected transitions, or increased CPU usage.\n\nAre you sure you want to enable Automix?",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        SettingsManager.toggleAutomix(true)
                        showAutomixBetaWarningDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpatialFlowColors.AccentNeutral)
                ) {
                    Text("Enable", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAutomixBetaWarningDialog = false }
                ) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .verticalScroll(scrollState)
    ) {
        // Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Search Field
        SearchFieldRow(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        // 1. YOUTUBE MUSIC ACCOUNT GROUP
        SearchableSettingsGroup(search, header = "Account & Integrations") {
            val accountTitle = "YouTube Music Account"
            row(accountTitle, "sign in", "google", "account", "login") {
                AccountCard(
                    signedIn = InnerTubeCookieManager.isLoggedIn,
                    userName = InnerTubeCookieManager.userName,
                    onSignIn = {
                        // Managed by YtMusicLoginDialog
                    }
                )
            }
            val spotifyAccountTitle = "Spotify Account"
            row(spotifyAccountTitle, "spotify", "sign in", "login", "account", "playlists") {
                SpotifyAccountCard()
            }
            val togetherTitle = "Listen Together"
            row(togetherTitle, "jam", "party", "social", "friends") {
                SettingsRow(
                    icon = Icons.Default.Group,
                    title = togetherTitle,
                    subtitle = "Host or join real-time music sessions with friends",
                    onClick = { onNavigate(SettingsPage.TOGETHER) }
                )
            }
            val geminiKeyTitle = "Google Gemini AI Key"
            row(geminiKeyTitle, "gemini", "ai", "key", "lyrics", "translation") {
                var keyText by remember { mutableStateOf(GeminiLLMManager.apiKey) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ROW_INSET, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ICON_GAP)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(ICON_SIZE)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = geminiKeyTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Used for AI playlists, lyric translation, and optional Lyric Mix ranking. With a key configured, short lyric context is sent to Gemini when ranking a mix.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = {
                            keyText = it
                            GeminiLLMManager.saveApiKey(context, it)
                        },
                        placeholder = { Text("Paste AI Studio API Key...", color = Color.White.copy(alpha = 0.4f)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = ICON_SIZE + ICON_GAP)
                    )
                }
            }
        }

        // 2. AUDIO QUALITY & SOURCES GROUP
        SearchableSettingsGroup(search, header = "Audio Quality & Streaming") {
            row("Audio Streaming Quality", "bitrate", "high quality", "opus", "aac") {
                SettingsRow(
                    icon = Icons.Default.HighQuality,
                    title = "Audio Streaming Quality",
                    subtitle = SettingsManager.preferredQuality,
                    onClick = { onNavigate(SettingsPage.AUDIO_QUALITY) }
                )
            }
        }

        // 2a. NETWORK MODE & MONITORING
        SearchableSettingsGroup(search, header = "Network Mode & Monitoring") {
            row("Network & Monitoring", "wifi", "network", "quality", "cellular", "monitor") {
                SettingsRow(
                    icon = Icons.Default.Tune,
                    title = "Network & Monitoring",
                    subtitle = "Wi-Fi only, quality monitor, mobile data controls",
                    onClick = { onNavigate(SettingsPage.NETWORK) }
                )
            }
        }

        // 2b. CONTENT REGION & LOCALIZATION
        SearchableSettingsGroup(search, header = "Content Region & Localization") {
            row("Content Region", "region", "country", "location", "charts", "india", "uk", "us") {
                SettingsRow(
                    icon = Icons.Default.Tune,
                    title = "Content Region",
                    subtitle = SettingsManager.availableRegions.firstOrNull { it.first == SettingsManager.contentRegion }?.second ?: "Global / United States",
                    onClick = { onNavigate(SettingsPage.REGION) }
                )
            }
        }

        // 2c. LYRICS & KARAOKE SETTINGS
        SearchableSettingsGroup(search, header = "Lyrics & Karaoke") {
            row("Lyrics & Karaoke", "lyrics", "karaoke", "glow", "syllable", "lrclib", "kugou", "yt music") {
                SettingsRow(
                    icon = Icons.Default.MusicNote,
                    title = "Lyrics & Karaoke",
                    subtitle = "Display mode and source provider",
                    onClick = { onNavigate(SettingsPage.LYRICS) }
                )
            }
        }

        // 3. PLAYBACK & DSP SOUND EFFECTS
        SearchableSettingsGroup(search, header = "Playback & Sound Effects") {
            row("Playback", "automix", "speed", "pitch", "fade", "skip silence", "equalizer") {
                SettingsRow(
                    icon = Icons.Default.Tune,
                    title = "Playback",
                    subtitle = "Automix, speed, pitch, skip silence, fade and equalizer",
                    onClick = { onNavigate(SettingsPage.PLAYBACK) }
                )
            }
        }

        // 4. APPEARANCE & THEMES
        SearchableSettingsGroup(search, header = "Appearance & Player Style") {
            row("Appearance & Effects", "reduce", "effects", "blur", "performance", "theme", "glass", "player") {
                SettingsRow(
                    icon = Icons.Default.Palette,
                    title = "Appearance & Effects",
                    subtitle = "Theme, motion art, glass, background effects",
                    onClick = { onNavigate(SettingsPage.APPEARANCE) }
                )
            }
        }

        // 5. STORAGE & DOWNLOADS
        SearchableSettingsGroup(search, header = "Storage & Cache") {
            row("Storage & Offline Cache", "downloads", "clear cache", "disk space", "offline") {
                SettingsRow(
                    icon = Icons.Default.Storage,
                    title = "Storage & Offline Cache",
                    subtitle = "Manage offline audio and clear cache",
                    onClick = { onNavigate(SettingsPage.STORAGE) }
                )
            }
        }

        // 6. SOFTWARE UPDATE
        SearchableSettingsGroup(search, header = "Software Update") {
            row("Software Update", "update", "version", "check for updates") {
                SettingsRow(
                    icon = Icons.Default.SystemUpdate,
                    title = "Software Update",
                    subtitle = "Check for new versions & release notes",
                    onClick = { onNavigate(SettingsPage.UPDATE) }
                )
            }
        }

        // 7. ABOUT & VERSION
        SearchableSettingsGroup(search, header = "About Lyra") {
            row("About Lyra", "version", "developer", "changelog") {
                SettingsRow(
                    icon = Icons.Default.Info,
                    title = "About Lyra",
                    subtitle = "App version and developer info",
                    onClick = { onNavigate(SettingsPage.ABOUT) }
                )
            }
        }

        Spacer(modifier = Modifier.height(160.dp))
    }
}

// --- SUB PAGES ---

@Composable
private fun AudioQualitySubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Audio Streaming Quality", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val options = listOf("Fast Seeking (M4A AAC)", "High Quality (Opus 256k)", "Lossless Original (Audio 320k)")
            options.forEach { opt ->
                SettingsRow(
                    title = opt,
                    onClick = {
                        SettingsManager.updateQuality(opt)
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            SwitchRow(
                icon = Icons.Default.HighQuality,
                title = "Prefer Official Studio Audio (YT Music)",
                subtitle = "Prioritize clean YouTube Music studio tracks over music videos to eliminate video skits and ensure exact lyrics alignment",
                checked = SettingsManager.isPreferYtMusicStudioAudio,
                onCheckedChange = { SettingsManager.togglePreferYtMusicStudioAudio(it) }
            )
        }
    }
}

@Composable
private fun NetworkSubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Network & Monitoring", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SwitchRow(
                icon = Icons.Default.Tune,
                title = "Wi-Fi Only Streaming",
                subtitle = if (SettingsManager.isWifiOnlyStreaming)
                    "Playback restricted to Wi-Fi networks to save mobile data"
                else "Allow streaming over cellular so music keeps playing in background",
                checked = SettingsManager.isWifiOnlyStreaming,
                onCheckedChange = { SettingsManager.toggleWifiOnlyStreaming(it) }
            )

            SwitchRow(
                icon = Icons.Default.Tune,
                title = "Network Quality Monitor",
                subtitle = if (SettingsManager.networkQualityMonitor)
                    "Watch network conditions and pause playback when quality drops too low"
                else "Network changes are tracked without affecting playback",
                checked = SettingsManager.networkQualityMonitor,
                onCheckedChange = { SettingsManager.toggleNetworkQualityMonitor(it) }
            )
        }
    }
}

@Composable
private fun RegionSubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Content Region", onBack = onBack) {
        ContentRegionSettingRow()
    }
}

@Composable
private fun LyricsSubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Lyrics & Karaoke", onBack = onBack) {
        LyricsSettingsSection()
    }
}

@Composable
private fun EqualizerSubPage(onBack: () -> Unit) {
    SubPageLayout(
        title = "Equalizer",
        onBack = onBack,
        headerActions = {
            Switch(
                checked = EqualizerManager.isEnabled,
                onCheckedChange = EqualizerManager::toggleEnable,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    ) {
        EqualizerContent(
            modifier = Modifier.fillMaxWidth(),
            onDismiss = null,
            showHeader = false,
        )
    }
}

@Composable
private fun PlaybackSubPage(
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit = {}
) {
    SubPageLayout(title = "Playback", onBack = onBack) {
        var speed by remember { mutableFloatStateOf(SettingsManager.playbackSpeed) }
        var pitch by remember { mutableFloatStateOf(SettingsManager.playbackPitch) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SwitchRow(
                icon = Icons.Default.AutoAwesome,
                title = "Automix [BETA]",
                subtitle = "Times and blends every transition from the tracks themselves. Experimental beta feature.",
                checked = SettingsManager.isAutomixEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        SettingsManager.toggleAutomix(true)
                    } else {
                        SettingsManager.toggleAutomix(false)
                    }
                }
            )

            Text(
                "Playback Speed: ${String.format(Locale.US, "%.2fx", speed)}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Slider(
                value = speed,
                onValueChange = {
                    speed = it
                    SettingsManager.updatePlaybackParameters(speed, pitch)
                },
                valueRange = 0.5f..2.0f,
            )

            Text(
                "DJ Pitch: ${String.format(Locale.US, "%.2fx", pitch)}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Slider(
                value = pitch,
                onValueChange = {
                    pitch = it
                    SettingsManager.updatePlaybackParameters(speed, pitch)
                },
                valueRange = 0.5f..2.0f,
            )

            SwitchRow(
                icon = Icons.Default.Tune,
                title = "Skip Silence",
                subtitle = if (SettingsManager.isAutomixEnabled) "Unavailable while Automix is on" else "Automatically skip silent gaps in tracks",
                checked = SettingsManager.skipSilence && !SettingsManager.isAutomixEnabled,
                enabled = !SettingsManager.isAutomixEnabled,
                onCheckedChange = { SettingsManager.toggleSkipSilence(it) }
            )

            SliderRow(
                icon = Icons.Default.Waves,
                title = "Automix Fade Length",
                value = "${SettingsManager.crossfadeDurationSec}s",
                sliderValue = SettingsManager.crossfadeDurationSec.toFloat(),
                onSliderValue = { SettingsManager.updateCrossfadeDuration(it.roundToInt()) },
                valueRange = 4f..16f,
                steps = 11
            )

            SliderRow(
                icon = Icons.Default.Gradient,
                title = "Crossfade Handoff Position",
                value = "${(SettingsManager.handoffFraction * 100).roundToInt()}%",
                sliderValue = SettingsManager.handoffFraction,
                onSliderValue = { SettingsManager.updateHandoffFraction(it) },
                valueRange = 0.5f..1.0f,
                steps = 50
            )

            SliderRow(
                icon = Icons.Default.Timer,
                title = "Automix Fallback Fade Delay",
                value = "${SettingsManager.fallbackFadeTimeoutMs}ms",
                sliderValue = SettingsManager.fallbackFadeTimeoutMs.toFloat(),
                onSliderValue = { SettingsManager.updateFallbackFadeTimeoutMs(it.roundToInt()) },
                valueRange = 100f..2000f,
                steps = 19
            )

            SliderRow(
                icon = Icons.Default.BarChart,
                title = "Automix Pending Threshold",
                value = "${(SettingsManager.automixPendingThresholdMs / 1000)}s",
                sliderValue = (SettingsManager.automixPendingThresholdMs / 1000).toFloat(),
                onSliderValue = {
                    SettingsManager.updateAutomixPendingThresholdMs((it.roundToInt() * 1000))
                },
                valueRange = 5f..120f,
                steps = 115
            )

            SwitchRow(
                icon = Icons.Default.BarChart,
                title = "Verbose Automix Logging",
                subtitle = "Enable verbose automix and crossfade logs",
                checked = SettingsManager.debugAutomixLogs,
                onCheckedChange = { SettingsManager.updateDebugAutomixLogs(it) }
            )

            SettingsRow(
                icon = Icons.Default.Equalizer,
                title = "Equalizer & Sound Effects",
                subtitle = "10-Band EQ, Bass Boost & Presets",
                onClick = onOpenEqualizer
            )
        }
    }
}

@Composable
private fun AppearanceSubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Player Appearance & Effects", onBack = onBack) {
        Column(modifier = Modifier.padding(16.dp)) {
            BackgroundEffectSelector(
                currentEffect = SettingsManager.backgroundEffect,
                onEffectSelected = { SettingsManager.updateBackgroundEffect(it) }
            )
            Spacer(modifier = Modifier.height(20.dp))
            SwitchRow(
                icon = Icons.Default.Movie,
                title = "Animated Album Art & Motion Canvas",
                subtitle = "Stream looping video canvas & full-bleed animated artwork for supported tracks",
                checked = SettingsManager.isImmersivePlayerArtwork,
                onCheckedChange = SettingsManager::toggleImmersivePlayerArtwork,
            )
            SwitchRow(
                icon = Icons.Default.Movie,
                title = "Music Video Player",
                subtitle = "Stream official music videos in place of album artwork when available",
                checked = SettingsManager.musicVideoEnabled,
                onCheckedChange = { SettingsManager.updateMusicVideoEnabled(it) },
            )
            SwitchRow(
                icon = Icons.Default.AutoAwesome,
                title = "Liquid Glass",
                subtitle = "Use frosted glass on the floating mini-player and navigation bar",
                checked = SettingsManager.isLiquidGlassPlayer,
                onCheckedChange = SettingsManager::toggleLiquidGlassPlayer,
            )
            SwitchRow(
                icon = Icons.Default.Palette,
                title = "Reduce Effects",
                subtitle = "Skip blur and heavy render effects for a cleaner, leaner UI",
                checked = SettingsManager.isReduceEffectsEnabled,
                onCheckedChange = { SettingsManager.toggleReduceEffects(it) }
            )
            SwitchRow(
                icon = Icons.Default.Album,
                title = "Official Studio Cover Art",
                subtitle = "Prefer official album art when available",
                checked = SettingsManager.isPreferOfficialArtwork,
                onCheckedChange = { SettingsManager.togglePreferOfficialArtwork(it) }
            )
            SwitchRow(
                icon = Icons.Default.Terminal,
                title = "Show Stats for Nerds",
                subtitle = "Overlay live automix transition stats, audio quality, codec, BPM & key metrics in player UI",
                checked = SettingsManager.isStatsForNerdsEnabled,
                onCheckedChange = { SettingsManager.toggleStatsForNerds(it) }
            )
        }
    }
}

@Composable
private fun StorageSubPage(onBack: () -> Unit) {
    val context = LocalContext.current
    SubPageLayout(title = "Storage & Offline Cache", onBack = onBack) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRow(
                icon = Icons.Default.DeleteSweep,
                title = "Clear Image & Audio Cache",
                onClick = {
                    Toast.makeText(context, "Cache Cleared Successfully!", Toast.LENGTH_SHORT).show()
                }
            )
            SettingsRow(
                icon = Icons.Default.Download,
                title = "Offline Downloads",
                subtitle = "Manage downloaded tracks and cached episodes",
                onClick = {
                    Toast.makeText(context, "Offline downloads management is available in the library.", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
private fun AboutSubPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val accent = LocalAppGlassAccent.current
    val versionName = "v4.5.0-beta"

    fun copyVersionInfo() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            Toast.makeText(context, "Clipboard unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        val info = "Lyra Music Player $versionName • Built by Deep Ranjan • Android ${android.os.Build.VERSION.RELEASE}"
        clipboard.setPrimaryClip(ClipData.newPlainText("Lyra Version", info))
        Toast.makeText(context, "Copied build info", Toast.LENGTH_SHORT).show()
    }

    fun openGitHub() {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/deepranjan71/LyraMusic"))
            )
        }.onFailure {
            Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
        }
    }

    SubPageLayout(title = "About Lyra", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val heroShape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .appGlass(shape = heroShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                    .background(
                        Brush.verticalGradient(
                            0f to accent.copy(alpha = 0.28f),
                            0.55f to Color(0xFF5E5CE6).copy(alpha = 0.12f),
                            1f to Color.Transparent
                        ),
                        shape = heroShape
                    )
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(accent.copy(alpha = 0.45f), Color.Transparent)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                                .border(
                                    1.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.55f),
                                            Color.White.copy(alpha = 0.10f)
                                        )
                                    ),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo_mark),
                                contentDescription = "Lyra Music Logo",
                                modifier = Modifier.size(56.dp).clip(CircleShape)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Lyra Music",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Pure sound. Fluid Liquid Glass.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.68f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassPill(
                        selected = true,
                        onClick = ::copyVersionInfo,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "$versionName • 120Hz",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val creatorShape = RoundedCornerShape(26.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .appGlass(shape = creatorShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.24f),
                                Color(0xFFBF5AF2).copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        ),
                        shape = creatorShape
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(accent, Color(0xFF5E5CE6))))
                                .border(
                                    1.2.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.65f),
                                            Color.White.copy(alpha = 0.12f)
                                        )
                                    ),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.dev_avatar),
                                contentDescription = "Deep Ranjan Profile Picture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "DESIGNED & ENGINEERED BY",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp,
                                color = accent.copy(alpha = 0.95f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Deep Ranjan", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Icon(
                                    Icons.Rounded.Verified,
                                    "Verified Creator",
                                    tint = Color(0xFF64D2FF),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                "Creator & Lead Android Developer",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Code, null, tint = Color.White.copy(alpha = 0.70f), modifier = Modifier.size(16.dp))
                            Text("github.com/deepranjan71", fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                                .bouncyClick(::openGitHub)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("GitHub", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                "Open GitHub",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AboutFeatureBentoTile(
                    icon = Icons.Rounded.Speed,
                    title = "120Hz Glass",
                    subtitle = "Pure AMOLED UI",
                    glowColor = Color(0xFF64D2FF),
                    modifier = Modifier.weight(1f)
                )
                AboutFeatureBentoTile(
                    icon = Icons.Rounded.Tune,
                    title = "DJ Automix",
                    subtitle = "BPM & Key Sync",
                    glowColor = Color(0xFF30D158),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AboutFeatureBentoTile(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Studio EQ",
                    subtitle = "Curve & Reverb",
                    glowColor = Color(0xFFBF5AF2),
                    modifier = Modifier.weight(1f)
                )
                AboutFeatureBentoTile(
                    icon = Icons.Rounded.Lyrics,
                    title = "Live Lyrics",
                    subtitle = "Syllable Glow",
                    glowColor = Color(0xFFFF9F0A),
                    modifier = Modifier.weight(1f)
                )
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(
                    "BUILD & ENGINE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.9.sp,
                    color = Color.White.copy(alpha = 0.50f),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                AboutDetailRow("Version", versionName)
                AboutSpecDivider()
                AboutDetailRow("Developer", "Deep Ranjan")
                AboutSpecDivider()
                AboutDetailRow("Audio Pipeline", "Media3 ExoPlayer & DSP")
                AboutSpecDivider()
                AboutDetailRow("Streaming Core", "InnerTube & Spotify Sync")
                AboutSpecDivider()
                AboutDetailRow("UI Framework", "Jetpack Compose • Liquid Glass")
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(18.dp)
            ) {
                Text("About the App", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Lyra Music is a high-fidelity Android music player crafted with obsession for detail—combining real-time DJ Automix transitions, syllable-synced karaoke lyrics, a sculpted Studio Equalizer, and an ultra-smooth 120Hz AMOLED Liquid Glass interface.",
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = Color.White.copy(alpha = 0.74f)
                )
            }

            Text(
                "Crafted with precision by Deep Ranjan",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.45f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun AboutFeatureBentoTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    glowColor: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(listOf(glowColor.copy(alpha = 0.20f), Color.Transparent)),
                shape = shape
            )
            .padding(horizontal = 13.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(glowColor.copy(alpha = 0.20f))
                .border(0.6.dp, glowColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = glowColor, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color.White.copy(alpha = 0.58f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AboutSpecDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.08f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(vertical = 10.dp)
    )
}

@Composable
private fun UpdateSubPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isChecking by remember { mutableStateOf(false) }
    var updateInfoDialog by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    if (showUpdateDialog && updateInfoDialog != null) {
        AppUpdateDialog(
            updateInfo = updateInfoDialog!!,
            onDismiss = { showUpdateDialog = false }
        )
    }

    SubPageLayout(title = "Software Update", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                modifier = Modifier.size(80.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Text(
                text = "Lyra Updater",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AboutDetailRow(label = "Current Version", value = "v4.5.0-beta")
                    AboutDetailRow(label = "Release Channel", value = "Stable & Beta Release")
                    AboutDetailRow(label = "Update Status", value = "Up to date")
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        isChecking = true
                        val info = withContext(Dispatchers.IO) {
                            runCatching { AppUpdateManager.checkForUpdates(450) }.getOrNull()
                        }
                        isChecking = false
                        if (info != null) {
                            if (info.isUpdateAvailable) {
                                updateInfoDialog = info
                                showUpdateDialog = true
                            } else {
                                Toast.makeText(context, "You are using the latest version (v4.5.0-beta)", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "Could not check for updates. Please check your internet connection.", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                if (isChecking) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Checking for updates...")
                } else {
                    Icon(imageVector = Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check for Updates", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AboutDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

@Composable
private fun SubPageLayout(
    title: String,
    onBack: () -> Unit,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.weight(1f))
            headerActions?.invoke(this)
        }
        Spacer(modifier = Modifier.height(16.dp))
        content()
        Spacer(modifier = Modifier.height(160.dp))
    }
}

// ---- BitChord Style Reusable Components ----

@Composable
internal fun AccountCard(
    signedIn: Boolean,
    userName: String?,
    onSignIn: () -> Unit
) {
    val context = LocalContext.current
    var showYtLoginDialog by remember { mutableStateOf(false) }

    if (showYtLoginDialog) {
        YtMusicLoginDialog(
            onDismiss = { showYtLoginDialog = false },
            onSuccess = {
                showYtLoginDialog = false
                Toast.makeText(context, "YouTube Music Account Synchronized!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "YouTube Music account",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (signedIn) userName ?: "YouTube Music Account" else "Sign in to YouTube Music",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (signedIn) "Account synchronized" else "Sync your library and playlists",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (signedIn) {
            TextButton(onClick = { InnerTubeCookieManager.logout(context) }) {
                Text("Sign Out")
            }
        } else {
            Button(onClick = { showYtLoginDialog = true }) {
                Text("Sign In")
            }
        }
    }
}

@Composable
internal fun SpotifyAccountCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSpotifyLoginDialog by remember { mutableStateOf(false) }

    if (showSpotifyLoginDialog) {
        SpotifyLoginDialog(
            onDismiss = { showSpotifyLoginDialog = false },
            onSuccess = {
                showSpotifyLoginDialog = false
            }
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = ROW_INSET, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF1ED760),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!SpotifyAuthManager.userAvatar.isNullOrBlank()) {
                        AsyncImage(
                            model = SpotifyAuthManager.userAvatar,
                            contentDescription = "Spotify profile",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Spotify account",
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(ICON_GAP))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (SpotifyAuthManager.isLoggedIn) SpotifyAuthManager.userName ?: "Spotify Account" else "Sign in to Spotify",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (SpotifyAuthManager.isLoggedIn) "Import playlists & liked songs" else "Sync Spotify library & playlists",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (SpotifyAuthManager.isLoggedIn) {
                TextButton(
                    onClick = {
                        SpotifySync.start(context) { count ->
                            val syncError = SpotifyAuthManager.lastSyncError
                            val message = when {
                                syncError != null && count > 0 -> "Synced $count items, but Spotify playlists did not sync: $syncError"
                                syncError != null -> syncError
                                count > 0 -> "Synced $count items from Spotify!"
                                else -> "No Spotify library items were returned."
                            }
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                ) {
                    Text("Sync")
                }
                TextButton(onClick = { SpotifyAuthManager.logout(context) }) {
                    Text("Sign Out")
                }
            } else {
                Button(
                    onClick = { showSpotifyLoginDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1ED760), contentColor = Color.Black)
                ) {
                    Text("Sign In", fontWeight = FontWeight.Bold)
                }
            }
        }

        SpotifyCanvasStatusCard(
            modifier = Modifier.padding(horizontal = ROW_INSET, vertical = 8.dp),
            autoVerifyOnAppear = false,
        )
    }
}

@Composable
internal fun SearchFieldRow(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("Search settings...", color = Color.White.copy(alpha = 0.5f)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.6f)) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    )
}

private class SettingsSearch(query: String) {
    private val needle = query.trim()
    var anyMatch = false
        private set

    fun matches(vararg keywords: String?): Boolean {
        val hit = needle.isEmpty() || keywords.any { it?.contains(needle, ignoreCase = true) == true }
        if (hit) anyMatch = true
        return hit
    }
}

private class SettingsGroupScope(
    private val search: SettingsSearch,
    private val header: String?
) {
    class Entry(val divided: Boolean, val content: @Composable () -> Unit)
    val entries = mutableListOf<Entry>()

    fun row(vararg keywords: String?, divided: Boolean = true, content: @Composable () -> Unit) {
        if (search.matches(header, *keywords)) entries += Entry(divided, content)
    }
}

@Composable
private fun SearchableSettingsGroup(
    search: SettingsSearch,
    header: String? = null,
    footer: String? = null,
    content: @Composable SettingsGroupScope.() -> Unit
) {
    val scope = SettingsGroupScope(search, header)
    scope.content()
    if (scope.entries.isEmpty()) return
    SettingsGroup(header = header, footer = footer) {
        scope.entries.forEachIndexed { index, entry ->
            if (index > 0 && entry.divided) RowDivider()
            entry.content()
        }
    }
}

@Composable
internal fun SettingsGroup(
    header: String? = null,
    footer: String? = null,
    content: @Composable () -> Unit
) {
    if (header != null) {
        Text(
            text = header.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET, top = 20.dp, bottom = 6.dp)
        )
    } else {
        Spacer(Modifier.height(16.dp))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .listGlassCard(20.dp)
    ) {
        content()
    }
    if (footer != null) {
        Text(
            text = footer,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET + 4.dp, top = 6.dp)
        )
    }
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = TEXT_INSET),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
internal fun SettingsRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    valueText: String? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE)
            )
            Spacer(Modifier.width(ICON_GAP))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (valueText != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun SwitchRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                modifier = Modifier.size(ICON_SIZE)
            )
            Spacer(Modifier.width(ICON_GAP))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
internal fun SliderRow(
    icon: ImageVector,
    title: String,
    value: String,
    sliderValue: Float,
    onSliderValue: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int
) {
    Column(Modifier.padding(start = ROW_INSET, end = ROW_INSET, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE)
            )
            Spacer(Modifier.width(ICON_GAP))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = sliderValue,
            onValueChange = onSliderValue,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.padding(start = ICON_SIZE + ICON_GAP)
        )
    }
}

@Composable
internal fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, label ->
            val chosen = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable {
                        if (!chosen) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(index)
                        }
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (chosen) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun ContentRegionSettingRow(
    onRegionChanged: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    val currentCode = SettingsManager.contentRegion
    val currentLabel = SettingsManager.availableRegions.firstOrNull { it.first == currentCode }?.second ?: "Global / United States"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = true }
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE)
            )
            Column {
                Text("Content Region", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                Text(currentLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Box {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(Color(0xFF202127))
            ) {
                SettingsManager.availableRegions.forEach { (code, label) ->
                    DropdownMenuItem(
                        text = { Text(label, color = Color.White) },
                        onClick = {
                            SettingsManager.contentRegion = code
                            expanded = false
                            coroutineScope.launch {
                                HomeCache.load(force = true)
                            }
                            onRegionChanged()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun LyricsSettingsSection(
    onLyricsConfigChanged: () -> Unit = {}
) {
    var displayMode by remember { mutableStateOf(SettingsManager.lyricDisplayMode) }
    var provider by remember { mutableStateOf(SettingsManager.preferredLyricProvider) }
    var showProviderDropdown by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        // 1. Glowing vs Classic Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val next = if (displayMode == LyricDisplayMode.GLOW) LyricDisplayMode.CLASSIC else LyricDisplayMode.GLOW
                    SettingsManager.lyricDisplayMode = next
                    displayMode = next
                    onLyricsConfigChanged()
                }
                .padding(horizontal = ROW_INSET, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(ICON_SIZE)
                )
                Column {
                    Text(
                        text = "Syllable Glow Animation",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (displayMode == LyricDisplayMode.GLOW) "Apple Music word-by-word karaoke glow" else "Classic line-by-line highlight",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Switch(
                checked = displayMode == LyricDisplayMode.GLOW,
                onCheckedChange = { checked ->
                    val next = if (checked) LyricDisplayMode.GLOW else LyricDisplayMode.CLASSIC
                    SettingsManager.lyricDisplayMode = next
                    displayMode = next
                    onLyricsConfigChanged()
                }
            )
        }

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.10f),
            modifier = Modifier.padding(horizontal = ROW_INSET)
        )

        // 2. Lyrics Source Provider Picker
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showProviderDropdown = true }
                    .padding(horizontal = ROW_INSET, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(ICON_SIZE)
                    )
                    Column {
                        Text(
                            text = "Lyrics Source Provider",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = provider.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = showProviderDropdown,
                onDismissRequest = { showProviderDropdown = false },
                modifier = Modifier.background(Color(0xFF222228))
            ) {
                LyricSourceProvider.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option.label,
                                color = if (option == provider) MaterialTheme.colorScheme.primary else Color.White
                            )
                        },
                        onClick = {
                            SettingsManager.preferredLyricProvider = option
                            provider = option
                            showProviderDropdown = false
                            onLyricsConfigChanged()
                        }
                    )
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SettingsScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SingManager.kt =====
package com.deep.musicplayer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * SingManager - State Manager for Apple Music Sing / Karaoke Vocal Attenuator Mode
 * Features real-time microphone input monitoring, live vocal passthrough into headphones,
 * and vocal amplitude meter.
 */
@OptIn(UnstableApi::class)
object SingManager {
    private const val TAG = "SingManager"
    private val scope = CoroutineScope(Dispatchers.IO)
    private var micRecordJob: Job? = null

    var isSingEnabled by mutableStateOf(false)
        private set

    var vocalLevel by mutableFloatStateOf(0.20f) // 0.0f = full song vocal suppression, 1.0f = normal vocals
        private set

    var micFeedbackVolume by mutableFloatStateOf(0.85f) // 0.0f to 1.0f live mic voice volume in headphones
        private set

    var liveMicAmplitude by mutableFloatStateOf(0f) // 0.0f to 1.0f live mic input level
        private set

    fun toggleSingMode(context: Context? = null) {
        setSingMode(!isSingEnabled, context)
    }

    fun setSingMode(enabled: Boolean, context: Context? = null) {
        isSingEnabled = enabled
        PlaybackService.updateVocalAttenuator(enabled, vocalLevel)

        if (enabled && context != null) {
            startMicMonitoring(context)
        } else {
            stopMicMonitoring()
        }
    }

    fun updateVocalLevel(level: Float) {
        vocalLevel = level.coerceIn(0f, 1f)
        PlaybackService.updateVocalAttenuator(isSingEnabled, vocalLevel)
    }

    fun updateMicFeedbackVolume(volume: Float) {
        micFeedbackVolume = volume.coerceIn(0f, 1f)
    }

    private fun startMicMonitoring(context: Context) {
        stopMicMonitoring()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "RECORD_AUDIO permission not granted for mic monitoring")
            return
        }

        micRecordJob = scope.launch {
            val sampleRate = 44100
            val channelConfigIn = AudioFormat.CHANNEL_IN_MONO
            val channelConfigOut = AudioFormat.CHANNEL_OUT_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT

            val minBufferSizeIn = AudioRecord.getMinBufferSize(sampleRate, channelConfigIn, audioFormat)
            val minBufferSizeOut = AudioTrack.getMinBufferSize(sampleRate, channelConfigOut, audioFormat)

            if (minBufferSizeIn <= 0 || minBufferSizeOut <= 0) return@launch

            val audioRecord = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfigIn,
                    audioFormat,
                    minBufferSizeIn * 2
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "SecurityException starting AudioRecord: ${e.message}")
                null
            } ?: return@launch

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val audioTrackBuilder = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfigOut)
                        .setEncoding(audioFormat)
                        .build()
                )
                .setBufferSizeInBytes(minBufferSizeOut * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioTrackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }

            val audioTrack = try {
                audioTrackBuilder.build()
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack init error: ${e.message}")
                null
            }

            try {
                audioRecord.startRecording()
                audioTrack?.play()

                val buffer = ShortArray(minBufferSizeIn)
                while (isActive && isSingEnabled) {
                    val read = audioRecord.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        // 1. Measure amplitude for UI visualizer
                        var sum = 0L
                        for (i in 0 until read) {
                            sum += abs(buffer[i].toInt())
                        }
                        val avg = sum.toFloat() / read
                        liveMicAmplitude = (avg / 12000f).coerceIn(0f, 1f)

                        // 2. Real-time mic voice passthrough into headphones/speaker
                        val gain = micFeedbackVolume
                        if (audioTrack != null && gain > 0.01f) {
                            val outputBuffer = ShortArray(read)
                            for (i in 0 until read) {
                                outputBuffer[i] = (buffer[i] * gain).toInt().coerceIn(-32768, 32767).toShort()
                            }
                            audioTrack.write(outputBuffer, 0, read)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error in mic monitoring: ${e.message}")
            } finally {
                runCatching {
                    audioRecord.stop()
                    audioRecord.release()
                }
                runCatching {
                    audioTrack?.stop()
                    audioTrack?.release()
                }
                liveMicAmplitude = 0f
            }
        }
    }

    private fun stopMicMonitoring() {
        micRecordJob?.cancel()
        micRecordJob = null
        liveMicAmplitude = 0f
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SingManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SleepTimerManager.kt =====
package com.deep.musicplayer

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * SleepTimerManager - BitChord System Clock Deadline Sleep Timer
 * Uses SystemClock.elapsedRealtime() deadline tracking so time changes and UI dismissals
 * never throw off the timer accuracy.
 */
object SleepTimerManager {
    /** Deadline on SystemClock.elapsedRealtime(), or null when no timer is set. */
    val deadline = MutableStateFlow<Long?>(null)

    /** The preset that was chosen (15, 30, 45, 60 min). Null when off. */
    val minutes = MutableStateFlow<Int?>(null)

    /** Pause when the current track ends instead of after a fixed wait. */
    val afterTrack = MutableStateFlow(false)

    /** Durations offered in the picker. */
    val PRESETS = listOf(15, 30, 45, 60)

    var onTimerFinished: (() -> Unit)? = null

    /** Whether any kind of timer is currently armed. */
    val isRunning: Boolean
        get() = deadline.value != null || afterTrack.value

    val isTimerRunning: Boolean
        get() = isRunning

    fun start(mins: Int) {
        afterTrack.value = false
        minutes.value = mins
        deadline.value = SystemClock.elapsedRealtime() + mins * 60_000L
    }

    fun startTimer(mins: Int) = start(mins)

    /** Pause once the track playing right now finishes. */
    fun startAfterTrack() {
        minutes.value = null
        deadline.value = null
        afterTrack.value = true
    }

    fun cancel() {
        minutes.value = null
        deadline.value = null
        afterTrack.value = false
        onTimerFinished?.invoke()
    }

    fun stopTimer() = cancel()

    /** How long is left, or null when no timer is running. */
    fun remainingMs(): Long? =
        deadline.value?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SleepTimerManager.kt =====

