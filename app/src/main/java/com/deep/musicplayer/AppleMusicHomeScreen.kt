package com.deep.musicplayer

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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

    if (isLoading && !isCacheReady) {
        HomeSkeletonScreen()
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        // Top Header Row: "Listen Now" + Settings Icon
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

        // 1a. Featured Albums Carousel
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

        // 1b. Spotify Featured Playlists Carousel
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

        // 2. Favorite Artists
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

        // 3. Quick Picks 2x2 Grid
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
                Spacer(modifier = Modifier.height(24.dp))
            }

            // 4. Trending Today
            item(key = "trending_today_header") { SectionHeader(title = "Trending Today") }
            itemsIndexed(
                items = trendingTracks,
                key = { index, track -> "trending_${track.id}_$index" }
            ) { index, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTrackSelected(trendingTracks, index) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { selectedOptionTrack = track }) {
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