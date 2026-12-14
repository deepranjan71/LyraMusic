package com.deep.musicplayer

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.toArtist
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.rememberFoldConnection
import com.deep.musicplayer.ui.video.VideoScreen
import com.deep.musicplayer.ui.theme.PixelExpressiveChip
import com.deep.musicplayer.ui.theme.SpatialFlowColors
import com.deep.musicplayer.ui.theme.SquircleShape
import com.deep.musicplayer.ui.video.VideoScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * SearchTabScreen - SpatialFlow Redesigned Search Screen
 * Capsule search bar, 2x2 Browse Categories Grid, vertical Recent History list,
 * real-time auto-complete recommendations list, and 100% InnerTube search results.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchTabScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    onArtistSelected: (Artist) -> Unit = {},
    foldState: FoldState? = null,
    hasActiveTrack: Boolean = false
) {
    val foldConnection = foldState?.let {
        rememberFoldConnection(
            fold = it,
            hasActiveTrack = hasActiveTrack,
            thresholdDp = 35f
        )
    }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by SearchStateHolder::searchQuery
    var richResult by SearchStateHolder::richResult
    var isLoading by SearchStateHolder::isLoading
    var selectedOptionTrack by remember { mutableStateOf<Track?>(null) }

    // Real-time Auto-complete suggestions
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var showSuggestions by remember { mutableStateOf(true) }

    // Recent search history (Vertical list)
    var recentHistory by remember { mutableStateOf(SearchHistoryManager.getHistory(context)) }

    // Categorized Search Filter Chips
    var selectedFilter by remember { mutableStateOf("All") }
    val filterOptions = listOf("All", "Songs", "Artists", "Playlists", "Videos")

    val youMayAlsoLike = remember {
        listOf(
            "arijit singh",
            "justin bieber",
            "shreya ghoshal",
            "jubin nautiyal",
            "the weeknd",
            "cigarettes after sex",
            "udit narayan",
            "drake"
        )
    }

    // Debounced Live Search-as-you-type (150ms) + Suggestions
    LaunchedEffect(searchQuery, selectedFilter) {
        if (searchQuery.isBlank()) {
            richResult = RichSearchResult()
            suggestions = emptyList()
            isLoading = false
            return@LaunchedEffect
        }

        coroutineScope.launch {
            suggestions = SearchSuggestionsRepository.getSuggestions(searchQuery)
        }

        delay(150)
        isLoading = true
        val qTrim = searchQuery.trim()

        val tracksDeferred = coroutineScope.async(Dispatchers.IO) { InnerTubeEngine.searchArtistOfficialTracks(qTrim) }
        val artistsDeferred = coroutineScope.async(Dispatchers.IO) {
            InnerTubeEngine.searchArtists(qTrim).map { it.toArtist() }
        }
        val albumsDeferred = coroutineScope.async(Dispatchers.IO) { InnerTubeEngine.searchOfficialArtistAlbums(qTrim) }
        val playlistsDeferred = coroutineScope.async(Dispatchers.IO) { InnerTubeEngine.searchPlaylists(qTrim) }

        val itTracks = tracksDeferred.await()
        val itArtists = artistsDeferred.await()
        val itAlbums = albumsDeferred.await()
        val itPlaylists = playlistsDeferred.await()

        richResult = RichSearchResult(
            tracks = if (itTracks.isNotEmpty()) itTracks else MusicRepository.search(qTrim),
            albums = itAlbums,
            playlists = itPlaylists,
            artists = itArtists
        )

        SearchHistoryManager.addQuery(context, qTrim)
        TasteProfileManager.recordSearch(qTrim)
        recentHistory = SearchHistoryManager.getHistory(context)
        isLoading = false
    }

    val rawTracks = richResult.tracks
    val albums = richResult.albums
    val playlists = richResult.playlists
    val artists = richResult.artists

    val filteredTracks = if (selectedFilter == "All" || selectedFilter == "Songs") rawTracks else emptyList()
    val filteredAlbums = if (selectedFilter == "All" || selectedFilter == "Albums") albums else emptyList()
    val filteredPlaylists = if (selectedFilter == "All" || selectedFilter == "Playlists") playlists else emptyList()
    val filteredArtists = if (selectedFilter == "All" || selectedFilter == "Artists") artists else emptyList()

    val isLight = false
    val isAmoled = SettingsManager.isPureAmoledMode
    val backgroundColor = if (isAmoled) Color.Black else SpatialFlowColors.BackgroundDark
    val textColor = Color.White
    val textVariantColor = Color.White.copy(alpha = 0.7f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(backgroundColor)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // 1. Top Search Header Row (Capsule Input + Voice / Audio Buttons)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it; showSuggestions = true },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Type to search", fontSize = 15.sp, color = textVariantColor) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = textVariantColor,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                richResult = RichSearchResult()
                                suggestions = emptyList()
                                showSuggestions = true
                                focusManager.clearFocus()
                            }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = textVariantColor, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = { Toast.makeText(context, "Voice Search Active", Toast.LENGTH_SHORT).show() }) {
                            Icon(Icons.Default.Mic, contentDescription = "Voice Search", tint = textColor, modifier = Modifier.size(20.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = if (isLight) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.25f),
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = if (isLight) Color(0xFFF2F2F7) else Color(0xFF1E1C2A).copy(alpha = 0.85f),
                    unfocusedContainerColor = if (isLight) Color(0xFFE5E5EA) else Color(0xFF1E1C2A).copy(alpha = 0.65f),
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    showSuggestions = false
                })
            )

            // Audio Visualizer Pill Button
            Surface(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .clickable { Toast.makeText(context, "Audio Match Active", Toast.LENGTH_SHORT).show() },
                color = if (isLight) Color(0xFFE5E5EA) else Color(0xFF1E1C2A).copy(alpha = 0.85f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "Visualizer", tint = textColor, modifier = Modifier.size(20.dp))
                }
            }
        }

        // 2. Pixel Expressive Categorized Search Filter Chips
        if (searchQuery.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filterOptions) { filter ->
                    val isSelected = filter == selectedFilter
                    PixelExpressiveChip(
                        text = filter,
                        isSelected = isSelected,
                        onClick = { selectedFilter = filter }
                    )
                }
            }


        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                selectedFilter == "Videos" -> {
                    VideoScreen(
                        onBack = { selectedFilter = "All"; searchQuery = "" },
                        onTrackSelected = onTrackSelected,
                        initialQuery = searchQuery
                    )
                }

                isLoading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LyraWaveformLoading(maxHeight = 36.dp)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Searching for \"$searchQuery\"...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }

                // 3. Search Query is Blank -> Render 2x2 Categories + Recent History + "You may also like"
                searchQuery.isBlank() -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (foldConnection != null) Modifier.nestedScroll(foldConnection) else Modifier),
                        contentPadding = PaddingValues(bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {


                        // Vertical Recent History List
                        if (recentHistory.isNotEmpty()) {
                            item(key = "search_recent_history_list") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Recent Searches", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = textColor)
                                    IconButton(onClick = {
                                        SearchHistoryManager.clearHistory(context)
                                        recentHistory = emptyList()
                                    }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear", tint = textVariantColor, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            items(recentHistory) { query ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            searchQuery = query
                                            showSuggestions = false
                                            focusManager.clearFocus()
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.History, contentDescription = null, tint = textVariantColor, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Text(query, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = textColor)
                                    }
                                    Icon(Icons.Default.NorthWest, contentDescription = "Select", tint = textVariantColor, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // "You may also like" Vertical Recommendations List (Matching Screenshot 1:1)
                        item(key = "search_recommendations_header") {
                            Text(
                                text = "You may also like",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = textVariantColor,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        items(youMayAlsoLike) { rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        searchQuery = rec
                                        showSuggestions = false
                                        focusManager.clearFocus()
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = textVariantColor, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Text(
                                        text = rec,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = textColor
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.NorthWest,
                                    contentDescription = "Select",
                                    tint = textVariantColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Live Auto-complete Dropdown Suggestions (When typing)
                suggestions.isNotEmpty() && searchQuery.isNotBlank() && rawTracks.isEmpty() -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (foldConnection != null) Modifier.nestedScroll(foldConnection) else Modifier),
                        contentPadding = PaddingValues(bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item {
                            Text(
                                text = "Suggestions",
                                style = MaterialTheme.typography.titleSmall,
                                color = SpatialFlowColors.AccentCyan,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        items(suggestions) { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        searchQuery = suggestion
                                        focusManager.clearFocus()
                                    }
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.NorthWest,
                                    contentDescription = "Select",
                                    tint = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                searchQuery.isNotBlank() -> {
                    if (filteredTracks.isEmpty() && filteredAlbums.isEmpty() && filteredPlaylists.isEmpty() && filteredArtists.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No $selectedFilter found for \"$searchQuery\"",
                                style = MaterialTheme.typography.bodyLarge,
                                color = textVariantColor
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (foldConnection != null) Modifier.nestedScroll(foldConnection) else Modifier),
                            contentPadding = PaddingValues(bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Suggestions Section
                            if (suggestions.isNotEmpty() && showSuggestions) {
                                itemsIndexed(suggestions, key = { _, s -> "sugg_$s" }) { _, suggestion ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                searchQuery = suggestion
                                                showSuggestions = false
                                                focusManager.clearFocus()
                                            }
                                            .padding(vertical = 12.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(
                                                imageVector = Icons.Default.Search,
                                                contentDescription = null,
                                                tint = textColor.copy(alpha = 0.7f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(16.dp))
                                            Text(
                                                text = suggestion,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.Medium,
                                                color = textColor
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.NorthWest,
                                            contentDescription = "Select",
                                            tint = textColor.copy(alpha = 0.6f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // 1. Matching Artists Carousel
                            if (filteredArtists.isNotEmpty()) {
                                item(key = "search_artists_header") {
                                    Text(
                                        text = "Artists",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = textColor,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    val searchArtistsListState = rememberLazyListState()
                                    LazyRow(
                                        state = searchArtistsListState,
                                        flingBehavior = rememberSnapFlingBehavior(lazyListState = searchArtistsListState),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        itemsIndexed(
                                            items = filteredArtists,
                                            key = { index, art -> "sart_${art.id}_$index" }
                                        ) { _, art ->
                                            Column(
                                                modifier = Modifier
                                                    .width(100.dp)
                                                    .clickable {
                                                        focusManager.clearFocus()
                                                        onArtistSelected(art)
                                                    },
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                AsyncImage(
                                                    model = art.imageUrl,
                                                    contentDescription = art.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(100.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                                )
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = art.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = textColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Matching Albums Carousel
                            if (filteredAlbums.isNotEmpty()) {
                                item(key = "search_albums_header") {
                                    Text(
                                        text = "Albums",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = textColor,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    val searchAlbumsListState = rememberLazyListState()
                                    LazyRow(
                                        state = searchAlbumsListState,
                                        flingBehavior = rememberSnapFlingBehavior(lazyListState = searchAlbumsListState),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = filteredAlbums,
                                            key = { index, alb -> "salb_${alb.id}_$index" }
                                        ) { _, alb ->
                                            Column(
                                                modifier = Modifier
                                                    .width(130.dp)
                                                    .clickable {
                                                        focusManager.clearFocus()
                                                        onAlbumSelected(alb)
                                                    }
                                            ) {
                                                Card(
                                                    shape = SquircleShape(12.dp),
                                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                                    modifier = Modifier
                                                        .size(130.dp)
                                                        .aspectRatio(1f)
                                                ) {
                                                    AsyncImage(
                                                        model = alb.coverUrl,
                                                        contentDescription = alb.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = alb.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = textColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = alb.artist,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = textVariantColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. Matching Playlists Carousel
                            if (filteredPlaylists.isNotEmpty()) {
                                item(key = "search_playlists_header") {
                                    Text(
                                        text = "Playlists",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = textColor,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    val searchPlaylistsListState = rememberLazyListState()
                                    LazyRow(
                                        state = searchPlaylistsListState,
                                        flingBehavior = rememberSnapFlingBehavior(lazyListState = searchPlaylistsListState),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = filteredPlaylists,
                                            key = { index, pl -> "spl_${pl.id}_$index" }
                                        ) { _, pl ->
                                            Column(
                                                modifier = Modifier
                                                    .width(130.dp)
                                                    .clickable {
                                                        focusManager.clearFocus()
                                                        onAlbumSelected(pl)
                                                    }
                                            ) {
                                                Card(
                                                    shape = SquircleShape(12.dp),
                                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                                    modifier = Modifier
                                                        .size(130.dp)
                                                        .aspectRatio(1f)
                                                ) {
                                                    AsyncImage(
                                                        model = pl.coverUrl,
                                                        contentDescription = pl.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = pl.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = textColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = pl.artist,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = textVariantColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Songs List Items
                            if (filteredTracks.isNotEmpty()) {
                                item(key = "search_songs_header") {
                                    Text(
                                        text = "Songs",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = textColor,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }

                                items(filteredTracks) { trk ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                focusManager.clearFocus()
                                                TasteProfileManager.recordSearchSelection(searchQuery, trk)
                                                onTrackSelected(listOf(trk), 0)
                                            },
                                        color = if (isLight) Color(0xFFF2F2F7) else Color(0xFF1E1C2A).copy(alpha = 0.45f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AsyncImage(
                                                model = trk.thumbnailUrl,
                                                contentDescription = trk.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = trk.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = textColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = trk.artist,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = textVariantColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { selectedOptionTrack = trk }) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "Options",
                                                    tint = textVariantColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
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
