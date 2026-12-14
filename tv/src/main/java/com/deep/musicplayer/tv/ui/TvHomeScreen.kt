package com.deep.musicplayer.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.deep.musicplayer.Album
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.HomeCache
import com.deep.musicplayer.data.innertube.PlaylistTile

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvHomeScreen(
    onTrackSelected: (Track) -> Unit,
    onPlaylistSelected: (PlaylistTile) -> Unit,
    onOpenLikedSongs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shelves = HomeCache.homeShelves
    var selectedFilter by remember { mutableStateOf("All") }

    LaunchedEffect(Unit) {
        if (HomeCache.homeShelves.isEmpty()) {
            HomeCache.load(force = true)
        }
    }

    val heroShelf = shelves.firstOrNull { it.tracks.isNotEmpty() || it.playlists.isNotEmpty() }
    val heroTrack = heroShelf?.tracks?.firstOrNull()
    val heroPlaylist = heroShelf?.playlists?.firstOrNull()

    val heroTitle = heroPlaylist?.title ?: heroTrack?.title ?: "Karan Aujla Radio"
    val heroSubtitle = heroPlaylist?.subtitle?.ifBlank { "Playlist • Made by Lyra • 50 songs" }
        ?: (heroTrack?.artist?.let { "Playlist • Made by Lyra • With $it and more" } ?: "Playlist • Made by Lyra • 50 songs")
    val heroImageUrl = heroPlaylist?.thumbnailUrl ?: heroTrack?.thumbnailUrl

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SpotifyTvColors.Background)
            .padding(horizontal = 32.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        // ===== HERO FEATURED BANNER SECTION (Spotify TV Image 3) =====
        item(key = "spotify_tv_home_hero") {
            TvSpotifyHomeHeroBanner(
                title = heroTitle,
                subtitle = heroSubtitle,
                imageUrl = heroImageUrl,
                selectedFilter = selectedFilter,
                onFilterSelected = { selectedFilter = it },
                onLikedSongsClick = onOpenLikedSongs,
                onHeroClick = {
                    if (heroPlaylist != null) {
                        onPlaylistSelected(heroPlaylist)
                    } else if (heroTrack != null) {
                        onTrackSelected(heroTrack)
                    }
                }
            )
        }

        // ===== "JUMP BACK IN" SECTION =====
        item(key = "spotify_tv_home_jump_back_in") {
            val firstTracks = shelves.flatMap { it.tracks }.take(10)
            if (firstTracks.isNotEmpty()) {
                TvHomeShelfSection(
                    title = "Jump back in",
                    tracks = firstTracks,
                    playlists = emptyList(),
                    onTrackSelected = onTrackSelected,
                    onPlaylistSelected = onPlaylistSelected
                )
            }
        }

        // ===== ADDITIONAL HOME SHELVES =====
        items(shelves.drop(1)) { shelf ->
            if (shelf.tracks.isNotEmpty() || shelf.playlists.isNotEmpty()) {
                TvHomeShelfSection(
                    title = shelf.title,
                    tracks = shelf.tracks,
                    playlists = shelf.playlists,
                    onTrackSelected = onTrackSelected,
                    onPlaylistSelected = onPlaylistSelected
                )
            }
        }
    }
}

/**
 * Spotify TV Style Hero Banner Section (Matches Image 3)
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvSpotifyHomeHeroBanner(
    title: String,
    subtitle: String,
    imageUrl: String?,
    selectedFilter: String,
    onFilterSelected: (String) -> Unit,
    onLikedSongsClick: () -> Unit,
    onHeroClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(SpotifyTvColors.CardBackground)
    ) {
        // Right Side Hero Background Image with Horizontal Gradient Fade
        if (!imageUrl.isNullOrBlank()) {
            Row(modifier = Modifier.fillMaxSize()) {
                Spacer(modifier = Modifier.weight(0.35f))

                Box(modifier = Modifier.weight(0.65f).fillMaxHeight()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Smooth horizontal gradient overlay for title text contrast
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        SpotifyTvColors.CardBackground,
                                        SpotifyTvColors.CardBackground.copy(alpha = 0.85f),
                                        SpotifyTvColors.CardBackground.copy(alpha = 0.30f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }
            }
        }

        // Left Side Content: Title, Subtitle, Filter Chips & Quick Launch Cards
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(540.dp)
                .padding(28.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = title,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = SpotifyTvColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Category Filter Pills: All, Music, Podcasts
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val filters = listOf("All", "Music", "Podcasts")
                filters.forEach { filter ->
                    val isSelected = selectedFilter == filter

                    Surface(
                        onClick = { onFilterSelected(filter) },
                        selected = isSelected,
                        shape = SelectableSurfaceDefaults.shape(shape = RoundedCornerShape(20.dp)),
                        scale = SelectableSurfaceDefaults.scale(focusedScale = 1.08f),
                        colors = SelectableSurfaceDefaults.colors(
                            containerColor = if (isSelected) Color.White else SpotifyTvColors.SurfacePill,
                            focusedContainerColor = Color.White,
                            contentColor = if (isSelected) Color.Black else Color.White,
                            focusedContentColor = Color.Black
                        ),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = filter,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Quick Access Cards Row: "Liked Songs" & Hero Radio Card
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvQuickAccessCard(
                    title = "Liked Songs",
                    isLikedSongs = true,
                    onClick = onLikedSongsClick
                )

                TvQuickAccessCard(
                    title = title,
                    thumbnailUrl = imageUrl,
                    isLikedSongs = false,
                    onClick = onHeroClick
                )
            }
        }
    }
}

@Composable
private fun TvHomeShelfSection(
    title: String,
    tracks: List<Track>,
    playlists: List<PlaylistTile>,
    onTrackSelected: (Track) -> Unit,
    onPlaylistSelected: (PlaylistTile) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Spacer(modifier = Modifier.height(14.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (tracks.isNotEmpty()) {
                items(tracks) { track ->
                    TvTrackCard(
                        track = track,
                        onClick = { onTrackSelected(track) }
                    )
                }
            } else {
                items(playlists) { tile ->
                    TvPlaylistCard(
                        tile = tile,
                        onClick = { onPlaylistSelected(tile) }
                    )
                }
            }
        }
    }
}
