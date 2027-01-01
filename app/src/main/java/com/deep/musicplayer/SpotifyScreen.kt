package com.deep.musicplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import kotlinx.coroutines.launch

private val SpotifyGreen = Color(0xFF1DB954)
private val SpotifyBackground = Color(0xFF121212)
private val SpotifySurface = Color(0xFF242424)

@Composable
fun SpotifyScreen(
    onBack: () -> Unit,
    onAlbumSelected: (Album) -> Unit,
    onShowLogin: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val playlists = PlaylistManager.playlists.value
    val spotifyPlaylists = remember(playlists) {
        playlists
            .filter { it.id.startsWith("spotify_") && it.id != "spotify_liked" }
            .map { it.toAlbum() }
    }
    val likedSongs = remember(playlists) {
        playlists.firstOrNull { it.id == "spotify_liked" }?.toAlbum()
    }

    var search by remember { mutableStateOf("") }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf("Recently added") }
    var isRefreshing by remember { mutableStateOf(false) }
    val isLoggedIn = SpotifyAuthManager.isLoggedIn
    val syncError = SpotifyAuthManager.lastSyncError

    suspend fun refreshPlaylists(showResult: Boolean) {
        if (isRefreshing) return
        isRefreshing = true
        try {
            val result = SpotifyAuthManager.refreshUserPlaylists()
            if (showResult) {
                val message = when {
                    result != null -> "Loaded ${result.size} Spotify playlists"
                    else -> SpotifyAuthManager.lastSyncError ?: "Unable to load Spotify playlists"
                }
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            }
        } finally {
            isRefreshing = false
        }
    }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn && spotifyPlaylists.isEmpty()) refreshPlaylists(showResult = false)
    }

    val visiblePlaylists = remember(spotifyPlaylists, search, sortMode) {
        val matching = spotifyPlaylists.filter {
            it.title.contains(search, ignoreCase = true) ||
                it.artist.contains(search, ignoreCase = true)
        }
        when (sortMode) {
            "A–Z" -> matching.sortedBy { it.title.lowercase() }
            "Creator" -> matching.sortedWith(
                compareBy<Album> { it.artist.lowercase() }.thenBy { it.title.lowercase() }
            )
            else -> matching
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SpotifyBackground),
        contentPadding = PaddingValues(bottom = 160.dp),
    ) {
        item(key = "spotify_library_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF20543A), SpotifyBackground),
                            endY = 500f,
                        )
                    )
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { refreshPlaylists(showResult = true) }
                            },
                            enabled = !isRefreshing && isLoggedIn,
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = SpotifyGreen,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Refresh playlists",
                                    tint = Color.White,
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShowLogin()
                                },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                        ) {
                            if (!SpotifyAuthManager.userAvatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = SpotifyAuthManager.userAvatar,
                                    contentDescription = "Spotify account",
                                    modifier = Modifier.clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = "Connect Spotify",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = "Your Library",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = SpotifyAuthManager.userName?.let { "Spotify • $it" } ?: "Your Spotify playlists",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 14.sp,
                )
            }
        }

        item(key = "spotify_search_and_sort") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Find in your library", color = Color.White.copy(alpha = 0.55f)) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = SpotifyGreen,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = SpotifySurface,
                        unfocusedContainerColor = SpotifySurface,
                        cursorColor = SpotifyGreen,
                    ),
                )
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(Icons.Default.Sort, contentDescription = "Sort playlists", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        listOf("Recently added", "A–Z", "Creator").forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    sortMode = option
                                    sortMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        }

        if (likedSongs != null) {
            item(key = "spotify_liked_songs") {
                LikedSongsCard(
                    album = likedSongs,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAlbumSelected(likedSongs)
                    },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }

        item(key = "spotify_playlist_section") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Playlists", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${visiblePlaylists.size} playlists • $sortMode",
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 13.sp,
                    )
                }
                Surface(shape = CircleShape, color = SpotifyGreen.copy(alpha = 0.18f)) {
                    Text(
                        text = "SPOTIFY",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = SpotifyGreen,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    )
                }
            }
        }

        if (!syncError.isNullOrBlank() && visiblePlaylists.isNotEmpty()) {
        item(key = "spotify_sync_error") {
            Text(
                text = syncError,
                color = Color(0xFFFFD180),
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF3B3020))
                    .padding(12.dp),
            )
        }
        }

        if (visiblePlaylists.isEmpty() && search.isNotBlank()) {
        item(key = "spotify_search_empty") {
            Text(
                text = "No playlists match “$search”",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 14.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 32.dp),
            )
        }
        } else if (visiblePlaylists.isEmpty()) {
            item(key = "spotify_empty_state") {
                EmptySpotifyLibrary(
                    isLoggedIn = isLoggedIn,
                    isLoading = isRefreshing,
                    error = syncError,
                    onConnect = onShowLogin,
                    onRefresh = { scope.launch { refreshPlaylists(showResult = true) } },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                )
            }
        } else {
            items(
                items = visiblePlaylists.chunked(2),
                key = { row -> row.joinToString("|") { it.id } },
            ) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { album ->
                        SpotifyPlaylistCard(
                            album = album,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAlbumSelected(album)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LikedSongsCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SpotifySurface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF5C3DE8), Color(0xFFB7A8F5)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Favorite, contentDescription = null, tint = Color.White, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Liked Songs", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "${album.tracks.size} liked songs",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun SpotifyPlaylistCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(SpotifySurface),
            contentAlignment = Alignment.Center,
        ) {
            if (album.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = album.coverUrl,
                    contentDescription = album.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(Color(0xFF176B3A), SpotifySurface))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            album.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            album.tracks.takeIf { it.isNotEmpty() }?.let { "Playlist • ${it.size} songs" }
                ?: "Playlist • ${album.artist.ifBlank { "Spotify" }}",
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptySpotifyLibrary(
    isLoggedIn: Boolean,
    isLoading: Boolean,
    error: String?,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SpotifySurface)
            .padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = SpotifyGreen)
            Spacer(Modifier.height(16.dp))
            Text("Loading your Spotify playlists…", color = Color.White.copy(alpha = 0.75f))
        } else {
            Icon(
                if (isLoggedIn) Icons.Default.MusicNote else Icons.Default.Person,
                contentDescription = null,
                tint = SpotifyGreen,
                modifier = Modifier.size(34.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                if (isLoggedIn) "No playlists found" else "Connect your Spotify account",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                error ?: if (isLoggedIn) "Refresh to fetch playlists from your library." else "Sign in to see your Spotify library here.",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = if (isLoggedIn) onRefresh else onConnect,
                colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
            ) {
                Text(if (isLoggedIn) "Refresh playlists" else "Connect Spotify", fontWeight = FontWeight.Bold)
            }
        }
    }
}
