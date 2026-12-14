package com.deep.musicplayer.tv.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.deep.musicplayer.Album
import com.deep.musicplayer.DownloadedSongsManager
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.Playlist
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.deep.musicplayer.data.innertube.YouTubeAccountSync
import com.deep.musicplayer.toAlbum
import kotlinx.coroutines.launch

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvLibraryScreen(
    onTrackSelected: (Track) -> Unit,
    onPlaylistSelected: (Album) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val likedTracks = LikedSongsManager.likedTracks.value
    val playlists = PlaylistManager.playlists.value
    val downloadedTracks = DownloadedSongsManager.downloadedTracks.value
    val isLoggedIn = InnerTubeCookieManager.isLoggedIn

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SpotifyTvColors.Background)
            .padding(horizontal = 32.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // ===== USER PROFILE & ACCOUNT SYNC BANNER =====
        item(key = "spotify_tv_library_account") {
            var isFocused by remember { mutableStateOf(false) }

            Surface(
                onClick = {
                    if (isLoggedIn) {
                        coroutineScope.launch {
                            Toast.makeText(context, "Syncing YouTube Music Library...", Toast.LENGTH_SHORT).show()
                            val count = YouTubeAccountSync.syncAccountData(context)
                            Toast.makeText(context, "Synced $count items!", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(16.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = SpotifyTvColors.CardBackground,
                    focusedContainerColor = SpotifyTvColors.CardFocused
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .onFocusChanged { isFocused = it.isFocused }
                    .then(
                        if (isFocused) Modifier.border(2.dp, SpotifyTvColors.BorderFocused, RoundedCornerShape(16.dp))
                        else Modifier.border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(SpotifyTvColors.GreenPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Account",
                                tint = Color.Black,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = if (isLoggedIn) InnerTubeCookieManager.userName ?: "YouTube Music Account" else "YouTube Music Signed Out",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = if (isLoggedIn) "Account Synchronized • Click to Re-Sync" else "Log in via Phone app to sync your Liked Songs & Playlists",
                                fontSize = 12.sp,
                                color = SpotifyTvColors.TextSecondary
                            )
                        }
                    }

                    if (isLoggedIn) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Sync",
                            tint = SpotifyTvColors.GreenPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        // ===== LIKED SONGS HERO TILE (Spotify Style) =====
        item(key = "spotify_tv_liked_songs_hero") {
            var isFocused by remember { mutableStateOf(false) }

            Surface(
                onClick = {
                    val likedAlbum = Album(
                        id = "LIKED_SONGS",
                        title = "Liked Songs",
                        artist = InnerTubeCookieManager.userName ?: "Deep Ranjan",
                        coverUrl = "",
                        tracks = likedTracks
                    )
                    onPlaylistSelected(likedAlbum)
                },
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(18.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = SpotifyTvColors.CardBackground,
                    focusedContainerColor = SpotifyTvColors.CardFocused
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .onFocusChanged { isFocused = it.isFocused }
                    .then(
                        if (isFocused) Modifier.border(2.dp, SpotifyTvColors.BorderFocused, RoundedCornerShape(18.dp))
                        else Modifier.border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(18.dp))
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(SpotifyTvColors.BlueGradientStart, Color(0xFF6B11FF))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Liked Songs",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(20.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Liked Songs",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Playlist • ${likedTracks.size} songs",
                            fontSize = 13.sp,
                            color = SpotifyTvColors.TextSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(SpotifyTvColors.GreenPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play Liked Songs",
                            tint = Color.Black,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        // ===== LIKED SONGS ROW =====
        if (likedTracks.isNotEmpty()) {
            item(key = "spotify_tv_liked_row") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Liked Tracks (${likedTracks.size})",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(likedTracks.take(15)) { track ->
                            TvTrackCard(
                                track = track,
                                onClick = { onTrackSelected(track) }
                            )
                        }
                    }
                }
            }
        }

        // ===== PLAYLISTS ROW =====
        if (playlists.isNotEmpty()) {
            item(key = "spotify_tv_playlists_row") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "My Playlists (${playlists.size})",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(playlists) { playlist ->
                            TvSpotifyLibraryPlaylistCard(
                                playlist = playlist,
                                onClick = { onPlaylistSelected(playlist.toAlbum()) }
                            )
                        }
                    }
                }
            }
        }

        // ===== DOWNLOADS ROW =====
        if (downloadedTracks.isNotEmpty()) {
            item(key = "spotify_tv_downloads_row") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Downloaded Songs (${downloadedTracks.size})",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(downloadedTracks) { track ->
                            TvTrackCard(
                                track = track,
                                onClick = { onTrackSelected(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvSpotifyLibraryPlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(16.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SpotifyTvColors.CardBackground,
            focusedContainerColor = SpotifyTvColors.CardFocused
        ),
        modifier = modifier
            .width(170.dp)
            .height(210.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .then(
                if (isFocused) Modifier.border(2.dp, SpotifyTvColors.BorderFocused, RoundedCornerShape(16.dp))
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
        ) {
            AsyncImage(
                model = playlist.tracks.firstOrNull()?.thumbnailUrl,
                contentDescription = playlist.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(12.dp))
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = playlist.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "${playlist.tracks.size} songs",
                fontSize = 12.sp,
                color = SpotifyTvColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
