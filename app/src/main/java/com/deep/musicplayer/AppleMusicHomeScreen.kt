package com.deep.musicplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun AppleMusicHomeScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit,
    onArtistSelected: (Artist) -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val featuredAlbums = HomeScreenCache.featuredAlbums
    val spotifyPlaylists = HomeScreenCache.spotifyPlaylists
    val trendingTracks = HomeScreenCache.trendingTracks
    val isCacheReady = HomeScreenCache.isInitialized

    var isLoading by remember { mutableStateOf(!isCacheReady) }
    var selectedOptionTrack by remember { mutableStateOf<Track?>(null) }
    var customPromptText by remember { mutableStateOf("") }
    var isGeneratingMood by remember { mutableStateOf(false) }
    var suggestedTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var similarToLastArtist by remember { mutableStateOf<List<Artist>>(emptyList()) }
    val lastArtistName = RecentlyPlayedManager.recentlyPlayedTracks.firstOrNull()?.artist.orEmpty()

    val topArtists = remember {
        listOf(
            Artist("1", "Justin Bieber", "https://c.saavncdn.com/artists/Justin_Bieber_500x500.jpg"),
            Artist("2", "Drake", "https://c.saavncdn.com/artists/Drake_500x500.jpg"),
            Artist("3", "Taylor Swift", "https://c.saavncdn.com/artists/Taylor_Swift_500x500.jpg"),
            Artist("4", "The Weeknd", "https://c.saavncdn.com/artists/The_Weeknd_500x500.jpg"),
            Artist("5", "Arijit Singh", "https://c.saavncdn.com/artists/Arijit_Singh_002_20230323062147_500x500.jpg"),
            Artist("6", "Dua Lipa", "https://c.saavncdn.com/artists/Dua_Lipa_500x500.jpg"),
            Artist("7", "Post Malone", "https://c.saavncdn.com/artists/Post_Malone_500x500.jpg"),
            Artist("8", "Ed Sheeran", "https://c.saavncdn.com/artists/Ed_Sheeran_500x500.jpg"),
            Artist("9", "Bruno Mars", "https://c.saavncdn.com/artists/Bruno_Mars_500x500.jpg"),
            Artist("10", "Billie Eilish", "https://c.saavncdn.com/artists/Billie_Eilish_500x500.jpg"),
            Artist("11", "A.R. Rahman", "https://c.saavncdn.com/artists/AR_Rahman_500x500.jpg"),
            Artist("12", "Sidhu Moose Wala", "https://c.saavncdn.com/artists/Sidhu_Moose_Wala_500x500.jpg"),
            Artist("13", "Travis Scott", "https://c.saavncdn.com/artists/Travis_Scott_500x500.jpg")
        )
    }

    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (!HomeScreenCache.isInitialized) {
            isLoading = true
            HomeScreenCache.refresh()
            isLoading = false
        } else {
            coroutineScope.launch {
                HomeScreenCache.refresh()
            }
        }
    }

    LaunchedEffect(RecentlyPlayedManager.recentlyPlayedTracks.size, LikedSongsManager.likedTracks.value.size) {
        coroutineScope.launch {
            suggestedTracks = RecommendationEngine.getPersonalizedSuggestions()
        }
    }

    LaunchedEffect(lastArtistName) {
        if (lastArtistName.isNotBlank() && lastArtistName != "Unknown Artist") {
            coroutineScope.launch {
                val catalog = MusicRepository.getArtistCatalog(lastArtistName)
                similarToLastArtist = catalog.similarArtists
            }
        }
    }

    if (isLoading && !isCacheReady) {
        HomeSkeletonScreen()
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        // 1. Top Header Row: "Listen Now" + Settings Gear Icon
        item(key = "header_title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Listen Now",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // 2. Redesigned AI DJ Master Hero Card
        item(key = "ai_dj_hero_card") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color(0xFF282038), Color(0xFF1B1626), Color(0xFF121218))
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Lyra AI DJ & Playlist Generator",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Custom Prompt Bar
                        OutlinedTextField(
                            value = customPromptText,
                            onValueChange = { customPromptText = it },
                            placeholder = { Text("Ask AI: e.g. 2am rain drive, 90s sangeet...", color = Color.White.copy(alpha = 0.7f)) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                                focusedContainerColor = Color.Black.copy(alpha = 0.25f),
                                unfocusedContainerColor = Color.Black.copy(alpha = 0.2f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            trailingIcon = {
                                if (customPromptText.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            val prompt = customPromptText.trim()
                                            isGeneratingMood = true
                                            coroutineScope.launch {
                                                val aiAlbum = GeminiLLMManager.generatePlaylistWithLLM(prompt)
                                                isGeneratingMood = false
                                                onAlbumSelected(aiAlbum)
                                            }
                                        }
                                    ) {
                                        Text("Generate", fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        if (isGeneratingMood) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                LyraWaveformLoading(maxHeight = 24.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Curating AI Playlist...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        } else {
                            // Mood & Category Chips (Including 🔥 Trending Songs Chip!)
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // 🔥 Trending Songs Chip
                                item {
                                    SuggestionChip(
                                        onClick = {
                                            if (trendingTracks.isNotEmpty()) {
                                                val cover = trendingTracks.first().thumbnailUrl
                                                val trendingAlbum = Album(
                                                    id = "trending_all_album",
                                                    title = "🔥 Trending Songs",
                                                    artist = "Top Daily Hits",
                                                    coverUrl = cover,
                                                    year = "2025",
                                                    tracks = trendingTracks
                                                )
                                                onAlbumSelected(trendingAlbum)
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = "🔥 Trending Songs",
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        },
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = Color.White.copy(alpha = 0.25f)
                                        ),
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                }

                                // AI Mood Chips
                                itemsIndexed(AIMoodRepository.defaultMoods) { _, mood ->
                                    SuggestionChip(
                                        onClick = {
                                            isGeneratingMood = true
                                            coroutineScope.launch {
                                                val aiAlbum = AIMoodRepository.generateMoodPlaylist(mood)
                                                isGeneratingMood = false
                                                onAlbumSelected(aiAlbum)
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = "${mood.icon} ${mood.name}",
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        },
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = Color.White.copy(alpha = 0.2f)
                                        ),
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // 3. Recently Played Carousel (0ms Instant Access)
        val recentTracks = RecentlyPlayedManager.recentlyPlayedTracks
        if (recentTracks.isNotEmpty()) {
            item(key = "recently_played_header") {
                SectionHeader(title = "Recently Played")
                val recentListState = rememberLazyListState()
                LazyRow(
                    state = recentListState,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = recentListState),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(recentTracks, key = { index, trk -> "recent_${trk.id}_$index" }) { index, trk ->
                        Column(
                            modifier = Modifier
                                .width(120.dp)
                                .clickable { onTrackSelected(recentTracks, index) }
                        ) {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.size(120.dp)
                            ) {
                                AsyncImage(
                                    model = trk.thumbnailUrl,
                                    contentDescription = trk.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = trk.title,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = trk.artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }

        // 3b. Personalized "Suggested For You" Carousel (Learns from user listening)
        if (suggestedTracks.isNotEmpty()) {
            item(key = "suggested_for_you_header") {
                SectionHeader(title = "✨ Suggested For You")
                val suggestedListState = rememberLazyListState()
                LazyRow(
                    state = suggestedListState,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = suggestedListState),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(suggestedTracks, key = { index, trk -> "sug_${trk.id}_$index" }) { index, trk ->
                        Column(
                            modifier = Modifier
                                .width(135.dp)
                                .clickable { onTrackSelected(suggestedTracks, index) }
                        ) {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                                modifier = Modifier
                                    .size(135.dp)
                                    .aspectRatio(1f)
                            ) {
                                AsyncImage(
                                    model = trk.thumbnailUrl,
                                    contentDescription = trk.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = trk.title,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = trk.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // 3c. Keep Listening (2-Row High-Density Grid)
        val keepListeningTracks = RecentlyPlayedManager.recentlyPlayedTracks
        if (keepListeningTracks.isNotEmpty()) {
            item(key = "keep_listening_header") {
                SectionHeader(title = "Keep Listening")
                val row1Tracks = keepListeningTracks.filterIndexed { idx, _ -> idx % 2 == 0 }
                val row2Tracks = keepListeningTracks.filterIndexed { idx, _ -> idx % 2 == 1 }

                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Row 1
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(row1Tracks) { _, trk ->
                            val index = keepListeningTracks.indexOf(trk)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .width(220.dp)
                                    .height(58.dp)
                                    .clickable { onTrackSelected(keepListeningTracks, index) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = trk.thumbnailUrl,
                                        contentDescription = trk.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = trk.title,
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = trk.artist,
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

                    // Row 2
                    if (row2Tracks.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(row2Tracks) { _, trk ->
                                val index = keepListeningTracks.indexOf(trk)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .width(220.dp)
                                        .height(58.dp)
                                        .clickable { onTrackSelected(keepListeningTracks, index) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = trk.thumbnailUrl,
                                            contentDescription = trk.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = trk.title,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = trk.artist,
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
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // 3d. Dynamic "Similar to <Artist>" Section (e.g. Similar to BTS, Similar to Arijit Singh)
        if (lastArtistName.isNotBlank() && similarToLastArtist.isNotEmpty()) {
            item(key = "similar_to_last_artist_header") {
                SectionHeader(title = "Similar to $lastArtistName")
                val simListState = rememberLazyListState()
                LazyRow(
                    state = simListState,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = simListState),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(similarToLastArtist, key = { index, simArtist -> "sim_home_${simArtist.id}_$index" }) { _, simArtist ->
                        Column(
                            modifier = Modifier
                                .width(100.dp)
                                .clickable { onArtistSelected(simArtist) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AsyncImage(
                                model = simArtist.imageUrl,
                                contentDescription = simArtist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(100.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = simArtist.name,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // 4. Featured Albums Carousel
        if (featuredAlbums.isNotEmpty()) {
            item(key = "featured_albums_header") {
                SectionHeader(title = "Featured Albums")
                val albumListState = rememberLazyListState()
                LazyRow(
                    state = albumListState,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = albumListState),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(featuredAlbums, key = { index, album -> "album_${album.id}_$index" }) { _, album ->
                        AlbumCard(album = album, onClick = { onAlbumSelected(album) })
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // 5. Spotify Featured Playlists Carousel
        if (spotifyPlaylists.isNotEmpty()) {
            item(key = "spotify_playlists_header") {
                SectionHeader(title = "Spotify Featured Playlists")
                val spotifyListState = rememberLazyListState()
                LazyRow(
                    state = spotifyListState,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = spotifyListState),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(spotifyPlaylists, key = { index, playlist -> "spotify_${playlist.id}_$index" }) { _, playlist ->
                        AlbumCard(album = playlist, onClick = { onAlbumSelected(playlist) })
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // 6. Favorite Artists
        if (topArtists.isNotEmpty()) {
            item(key = "top_artists_header") {
                SectionHeader(title = "Favorite Artists")
                val artistListState = rememberLazyListState()
                LazyRow(
                    state = artistListState,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = artistListState),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(topArtists, key = { index, artist -> "artist_${artist.id}_$index" }) { _, artist ->
                        Column(
                            modifier = Modifier
                                .width(104.dp)
                                .clickable { onArtistSelected(artist) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AsyncImage(
                                model = artist.imageUrl,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(104.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = artist.name,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // 7. Quick Picks 2x2 Grid
        if (trendingTracks.isNotEmpty()) {
            item(key = "quick_picks_header") {
                SectionHeader(title = "Quick Picks")
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    trendingTracks.take(4).chunked(2).forEach { rowTracks ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowTracks.forEach { track ->
                                val index = trendingTracks.indexOf(track)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(56.dp)
                                        .clickable { onTrackSelected(trendingTracks, index) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(6.dp)
                                    ) {
                                        AsyncImage(
                                            model = track.thumbnailUrl,
                                            contentDescription = track.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = track.title,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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

    // 3-Dots Track Options Bottom Sheet
    if (selectedOptionTrack != null) {
        TrackOptionBottomSheet(
            track = selectedOptionTrack,
            onDismiss = { selectedOptionTrack = null }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun AlbumCard(album: Album, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(148.dp)
            .clickable { onClick() }
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier
                .size(148.dp)
                .aspectRatio(1f)
        ) {
            AsyncImage(
                model = album.coverUrl,
                contentDescription = album.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = album.title,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = album.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}