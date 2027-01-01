package com.deep.musicplayer

import android.util.Log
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
        if (q.length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(120L)
        try {
            val results = SearchSuggestionsRepository.getSuggestions(q)
            if (searchQuery.trim() == q) suggestions = results
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SearchTabScreen", "Suggestion search failed for '$q': ${e.message}")
        }
    }

    // Run each category independently so a slow provider cannot hold back other results.
    LaunchedEffect(searchQuery) {
        val qTrim = searchQuery.trim()
        if (qTrim.length < 2) {
            richResult = RichSearchResult()
            isLoading = false
            return@LaunchedEffect
        }

        delay(220L)
        richResult = RichSearchResult()
        isLoading = true
        var completedSearches = 0

        fun finishSearchPart(hasResults: Boolean) {
            completedSearches++
            if (hasResults || completedSearches == 4) isLoading = false
        }

        launch {
            val tracks = try {
                withContext(Dispatchers.IO) { InnerTubeEngine.searchCleanSongs(qTrim) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("SearchTabScreen", "Song search failed for '$qTrim': ${e.message}")
                emptyList()
            }
            if (searchQuery.trim() == qTrim) {
                richResult = richResult.copy(tracks = tracks)
                finishSearchPart(tracks.isNotEmpty())
            }
        }

        launch {
            val artistResults = try {
                withContext(Dispatchers.IO) { InnerTubeEngine.searchArtists(qTrim) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("SearchTabScreen", "Artist search failed for '$qTrim': ${e.message}")
                emptyList()
            }
            if (searchQuery.trim() == qTrim) {
                val artists = artistResults.map { it.toArtist() }
                richResult = richResult.copy(artists = artists)
                finishSearchPart(artists.isNotEmpty())

                val matchedArtist = artistResults.firstOrNull {
                    it.name.equals(qTrim, ignoreCase = true)
                }
                if (matchedArtist != null) {
                    val artistPage = try {
                        withContext(Dispatchers.IO) { InnerTubeEngine.getArtistPage(matchedArtist.browseId) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("SearchTabScreen", "Artist discography search failed for '$qTrim': ${e.message}")
                        null
                    }
                    if (searchQuery.trim() == qTrim && artistPage != null) {
                        richResult = richResult.copy(
                            albums = (artistPage.albums + artistPage.singles + richResult.albums)
                                .distinctBy { it.id }
                        )
                    }
                }
            }
        }

        launch {
            val albums = try {
                withContext(Dispatchers.IO) { InnerTubeEngine.searchCleanAlbums(qTrim) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("SearchTabScreen", "Album search failed for '$qTrim': ${e.message}")
                emptyList()
            }
            if (searchQuery.trim() == qTrim) {
                richResult = richResult.copy(albums = (albums + richResult.albums).distinctBy { it.id })
                finishSearchPart(albums.isNotEmpty())
            }
        }

        launch {
            val playlists = try {
                withContext(Dispatchers.IO) { InnerTubeEngine.searchPlaylists(qTrim) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("SearchTabScreen", "Playlist search failed for '$qTrim': ${e.message}")
                emptyList()
            }
            if (searchQuery.trim() == qTrim) {
                richResult = richResult.copy(playlists = playlists)
                finishSearchPart(playlists.isNotEmpty())
            }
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

            isLoading && rawTracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty() -> {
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

                if (hasNoResults && suggestions.isEmpty() && !isLoading) {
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
                                                    .clickable {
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
                                .clickable {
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
                        .clickable {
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
            .clickable(onClick = onClick)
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
            .clickable(onClick = onClick)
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
                        .clickable { onItemClick(alb) }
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
