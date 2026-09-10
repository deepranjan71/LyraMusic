package com.deep.musicplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

private data class SearchCategory(
    val name: String,
    val query: String,
    val gradient: List<Color>
)

@Composable
fun SearchTabScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {}
) {
    val focusManager = LocalFocusManager.current

    var searchQuery by SearchStateHolder::searchQuery
    var richResult by SearchStateHolder::richResult
    var isLoading by SearchStateHolder::isLoading
    var selectedOptionTrack by remember { mutableStateOf<Track?>(null) }

    val trendingSearches = remember {
        listOf(
            "Arijit Singh",
            "Taylor Swift",
            "Karan Aujla",
            "The Weeknd",
            "Diljit Dosanjh",
            "Justin Bieber",
            "Badshah",
            "Pritam"
        )
    }

    val categories = remember {
        listOf(
            SearchCategory("Bollywood Hits", "Bollywood Top 20", listOf(Color(0xFF833AB4), Color(0xFFFD1D1D))),
            SearchCategory("Punjabi Fire", "Punjabi Latest Hits", listOf(Color(0xFFFF416C), Color(0xFFFF4B2B))),
            SearchCategory("Pop Worldwide", "Global Pop Hits", listOf(Color(0xFF2193B0), Color(0xFF6DD5ED))),
            SearchCategory("Hip-Hop & Rap", "Indian Hip Hop", listOf(Color(0xFF11998E), Color(0xFF38EF7D))),
            SearchCategory("Chill & Lo-Fi", "Chill Beats LoFi", listOf(Color(0xFF00B4DB), Color(0xFF0083B0))),
            SearchCategory("Romance", "Romantic Melodies", listOf(Color(0xFFEE9CA7), Color(0xFFFFDDE1))),
            SearchCategory("Workout Energy", "Workout Motivation Songs", listOf(Color(0xFFF7971E), Color(0xFFFFD200))),
            SearchCategory("Party Hits", "Party Dance Songs", listOf(Color(0xFFDA22FF), Color(0xFF9733EE))),
            SearchCategory("EDM & Electronic", "EDM Dance Hits", listOf(Color(0xFF00F2FE), Color(0xFF4FACFE))),
            SearchCategory("Classical & Retro", "Old Hindi Retro Classics", listOf(Color(0xFF6A11CB), Color(0xFF2575FC)))
        )
    }

    // Debounced Live Search-as-you-type (150ms) with Parallel Rich Results
    LaunchedEffect(searchQuery) {
        if (searchQuery.isBlank()) {
            richResult = RichSearchResult()
            isLoading = false
            return@LaunchedEffect
        }
        delay(150)
        isLoading = true
        richResult = MusicRepository.searchRich(searchQuery.trim())
        isLoading = false
    }

    val tracks = richResult.tracks
    val albums = richResult.albums
    val playlists = richResult.playlists

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Search Input Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Songs, artists, albums, playlists...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = {
                        searchQuery = ""
                        richResult = RichSearchResult()
                        focusManager.clearFocus()
                    }) {
                        Icon(
                            imageVector = Icons.Default.Clear,
                            contentDescription = "Clear",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
        )

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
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
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                searchQuery.isNotBlank() -> {
                    if (tracks.isEmpty() && albums.isEmpty() && playlists.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No results found for \"$searchQuery\"",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // 1. Matching Albums Carousel
                            if (albums.isNotEmpty()) {
                                item(key = "search_albums_header") {
                                    Text(
                                        text = "Albums",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = albums,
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
                                                    shape = RoundedCornerShape(12.dp),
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
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = alb.artist,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Matching Playlists Carousel
                            if (playlists.isNotEmpty()) {
                                item(key = "search_playlists_header") {
                                    Text(
                                        text = "Playlists",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        itemsIndexed(
                                            items = playlists,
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
                                                    shape = RoundedCornerShape(12.dp),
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
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. Songs List
                            if (tracks.isNotEmpty()) {
                                item(key = "results_songs_header") {
                                    Text(
                                        text = "Songs",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }

                                itemsIndexed(
                                    items = tracks,
                                    key = { index, trk -> "search_${trk.id}_$index" }
                                ) { index, trk ->
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                focusManager.clearFocus()
                                                onTrackSelected(tracks, index)
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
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
                                                    .size(52.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = trk.title,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = trk.artist,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { selectedOptionTrack = trk }) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "Options",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    // Default State: Trending Chips & Category Grid
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 120.dp)
                    ) {
                        // 1. Trending Searches
                        item(key = "trending_section") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Trending Searches",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                itemsIndexed(trendingSearches) { _, query ->
                                    SuggestionChip(
                                        onClick = {
                                            searchQuery = query
                                        },
                                        label = { Text(query, fontWeight = FontWeight.Medium) },
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // 2. Browse Categories Header
                        item(key = "categories_header") {
                            Text(
                                text = "Browse Categories",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }

                        // 3. Category Cards Grid
                        item(key = "categories_grid") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                categories.chunked(2).forEach { rowCategories ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowCategories.forEach { category ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(84.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        brush = Brush.horizontalGradient(
                                                            colors = category.gradient
                                                        )
                                                    )
                                                    .clickable {
                                                        searchQuery = category.query
                                                    }
                                                    .padding(14.dp),
                                                contentAlignment = Alignment.BottomStart
                                            ) {
                                                Text(
                                                    text = category.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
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

    // 3-Dots Options Bottom Sheet
    if (selectedOptionTrack != null) {
        TrackOptionBottomSheet(
            track = selectedOptionTrack,
            onDismiss = { selectedOptionTrack = null }
        )
    }
}