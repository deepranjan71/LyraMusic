package com.deep.musicplayer.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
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
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvAlbumDetailScreen(
    album: Album,
    onTrackSelected: (List<Track>, Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tracks by remember { mutableStateOf(album.tracks) }
    var isLoading by remember { mutableStateOf(album.tracks.isEmpty()) }
    val userName = InnerTubeCookieManager.userName ?: "Deep Ranjan"
    val isLikedSongs = album.id == "LIKED_SONGS" || album.title.equals("Liked Songs", ignoreCase = true)

    LaunchedEffect(album.id) {
        if (album.tracks.isEmpty() && !isLikedSongs) {
            isLoading = true
            val fetched = withContext(Dispatchers.IO) {
                InnerTubeEngine.getPlaylistTracks(album.id)
            }
            tracks = fetched
            isLoading = false
        } else {
            isLoading = false
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(SpotifyTvColors.Background)
            .padding(horizontal = 32.dp, vertical = 12.dp)
    ) {
        // ===== LEFT COLUMN: Large Cover, Metadata & Play/Shuffle Buttons (Matches Image 1) =====
        Column(
            modifier = Modifier
                .width(340.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.Center
        ) {
            // Large Artwork Container
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isLikedSongs) {
                            Brush.verticalGradient(
                                listOf(SpotifyTvColors.BlueGradientStart, Color(0xFF6B11FF))
                            )
                        } else {
                            Brush.verticalGradient(listOf(SpotifyTvColors.CardBackground, SpotifyTvColors.CardBackground))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isLikedSongs) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Liked Songs",
                        tint = Color.White,
                        modifier = Modifier.size(96.dp)
                    )
                } else if (!album.coverUrl.isNullOrBlank() || tracks.firstOrNull()?.thumbnailUrl != null) {
                    AsyncImage(
                        model = album.coverUrl.ifBlank { tracks.firstOrNull()?.thumbnailUrl },
                        contentDescription = album.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(80.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Title
            Text(
                text = album.title,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Subtitle Line 1: User Profile Avatar + User Name
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(SpotifyTvColors.GreenPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = userName,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = userName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Subtitle Line 2: Playlist / Album • Song count
            Text(
                text = "Playlist • ${tracks.size} songs",
                fontSize = 13.sp,
                color = SpotifyTvColors.TextSecondary
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Action Buttons Row: Shuffle Button & Big Green Play Button
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Shuffle Icon Button
                Surface(
                    onClick = {
                        if (tracks.isNotEmpty()) {
                            val shuffled = tracks.shuffled()
                            onTrackSelected(shuffled, 0)
                        }
                    },
                    shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = SpotifyTvColors.SurfacePill,
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Big Green Spotify Play Button
                Surface(
                    onClick = {
                        if (tracks.isNotEmpty()) {
                            onTrackSelected(tracks, 0)
                        }
                    },
                    shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = SpotifyTvColors.GreenPrimary,
                        focusedContainerColor = SpotifyTvColors.GreenFocused,
                        contentColor = Color.Black,
                        focusedContentColor = Color.Black
                    ),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play",
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(36.dp))

        // ===== RIGHT COLUMN: Vertical Scrollable Track List (Matches Image 1) =====
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Loading playlist tracks...",
                        color = SpotifyTvColors.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            } else if (tracks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No songs in this playlist",
                        color = SpotifyTvColors.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(tracks) { index, track ->
                        TvSpotifyTrackRow(
                            track = track,
                            onClick = { onTrackSelected(tracks, index) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Spotify TV Track Row Component (Matches Image 1)
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvSpotifyTrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SpotifyTvColors.CardBackground,
            focusedContainerColor = SpotifyTvColors.CardFocused
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .then(
                if (isFocused) Modifier.border(2.dp, SpotifyTvColors.BorderFocused, RoundedCornerShape(12.dp))
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.04f), RoundedCornerShape(12.dp))
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Track Thumbnail
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
            )

            Spacer(modifier = Modifier.width(14.dp))

            // Track Title & Artist
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = track.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (track.title.contains("explicit", ignoreCase = true)) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.2f))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "E",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = track.artist,
                    fontSize = 13.sp,
                    color = SpotifyTvColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Liked Green Checkmark Circle
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(SpotifyTvColors.GreenPrimary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Liked",
                    tint = Color.Black,
                    modifier = Modifier.size(14.dp)
                )
            }

            // Three Dots Option Button (when row is focused)
            if (isFocused) {
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                    imageVector = Icons.Default.MoreHoriz,
                    contentDescription = "Options",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
