package com.deep.musicplayer

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.deep.musicplayer.data.recap.RecapRepository
import com.deep.musicplayer.data.recap.RecapSummary
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifySync
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassDialogSurface
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.data.innertube.YouTubeLibrarySyncManager
import com.deep.musicplayer.ui.auth.YtMusicLoginDialog
import com.deep.musicplayer.ui.auth.SpotifyLoginDialog
import com.deep.musicplayer.ui.components.statusBarDissolve
import com.deep.musicplayer.ui.theme.SquircleShape
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Year

private val LibraryFilterLabels = listOf("All", "Playlists", "Liked", "YouTube", "Spotify", "Downloads", "Local")

@Composable
fun LibraryTabScreen(
    onTrackSelected: (List<Track>, Int) -> Unit,
    onAlbumSelected: (Album) -> Unit = {},
    onArtistSelected: (Artist) -> Unit = {}
) {
    val likedTracks = LikedSongsManager.likedTracks.value
    val customPlaylists = PlaylistManager.playlists.value
    val downloadedTracks = DownloadedSongsManager.downloadedTracks.value
    val recentTracks = RecentlyPlayedManager.recentlyPlayedTracks
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val accent = LocalAppGlassAccent.current

    var selectedFilter by remember { mutableStateOf("All") }
    var selectedOptionTrack by remember { mutableStateOf<Track?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showSpotifyLoginDialog by remember { mutableStateOf(false) }
    var showYtMusicLoginDialog by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var localTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var monthlyRecap by remember { mutableStateOf<RecapSummary?>(null) }

    var localPermissionGranted by remember {
        mutableStateOf(LocalMusicScanner.hasAudioPermission(context))
    }
    val requestAudioPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        localPermissionGranted = granted
        if (granted) {
            scope.launch(Dispatchers.IO) {
                val songs = LocalMusicScanner.loadSongs(context)
                withContext(Dispatchers.Main) {
                    localTracks = songs
                    if (selectedFilter != "Local") {
                        onAlbumSelected(
                            Album(
                                id = "local_music_playlist",
                                title = "Local Music",
                                artist = "Device Audio",
                                coverUrl = songs.firstOrNull()?.thumbnailUrl.orEmpty(),
                                year = "${songs.size} songs",
                                tracks = songs
                            )
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        monthlyRecap = runCatching { RecapRepository.getMonthlyRecap() }.getOrNull()
        if (YouTubeLibrarySyncManager.isLoggedIn && YouTubeLibrarySyncManager.ytPlaylists.isEmpty()) {
            scope.launch(Dispatchers.IO) {
                YouTubeLibrarySyncManager.syncIfLoggedIn()
            }
        }
    }

    LaunchedEffect(selectedFilter, localPermissionGranted) {
        if (selectedFilter == "Local" && localPermissionGranted && localTracks.isEmpty()) {
            localTracks = withContext(Dispatchers.IO) { LocalMusicScanner.loadSongs(context) }
        }
    }

    if (showSpotifyLoginDialog) {
        SpotifyLoginDialog(
            onDismiss = { showSpotifyLoginDialog = false },
            onSuccess = {
                showSpotifyLoginDialog = false
                SpotifySync.start(context)
            }
        )
    }

    if (showYtMusicLoginDialog) {
        YtMusicLoginDialog(
            onDismiss = { showYtMusicLoginDialog = false },
            onSuccess = {
                showYtMusicLoginDialog = false
                scope.launch(Dispatchers.IO) {
                    YouTubeLibrarySyncManager.syncIfLoggedIn(force = true)
                }
            }
        )
    }

    if (selectedFilter == "Spotify") {
        SpotifyScreen(
            onBack = { selectedFilter = "All" },
            onAlbumSelected = onAlbumSelected,
            onShowLogin = { showSpotifyLoginDialog = true }
        )
        return
    }

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 }
    }
    val libraryHaze = remember { HazeState() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerClearance = statusTop + 116.dp
    val rootBg = if (SettingsManager.isLiquidGlassPlayer) {
        Color.Transparent
    } else if (SettingsManager.isPureAmoledMode) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.background
    }

    val displayMinutes = remember(monthlyRecap, recentTracks.size) {
        val real = monthlyRecap?.totalMinutesListened ?: 0
        if (real > 0) real else recentTracks.size * 3
    }
    val displayPlays = remember(monthlyRecap, likedTracks.size, recentTracks.size) {
        val real = monthlyRecap?.totalSongsListened ?: 0
        if (real > 0) real else recentTracks.size + likedTracks.size
    }
    val topSongTitle = monthlyRecap?.topSongs?.firstOrNull()?.title
        ?: likedTracks.firstOrNull()?.title
        ?: recentTracks.firstOrNull()?.title
        ?: "Start Listening"
    val topSongArtist = monthlyRecap?.topSongs?.firstOrNull()?.artist
        ?: likedTracks.firstOrNull()?.artist
        ?: recentTracks.firstOrNull()?.artist
        ?: "Your top track appears here"
    val currentYear = remember { runCatching { Year.now().value }.getOrDefault(2026) }

    Box(modifier = Modifier.fillMaxSize().background(rootBg)) {
        // ---------- 1. SCROLLABLE HAZE SOURCE ----------
        Box(modifier = Modifier.fillMaxSize().haze(libraryHaze)) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarDissolve(enabled = isScrolled),
                contentPadding = PaddingValues(top = headerClearance, bottom = 172.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                when (selectedFilter) {
                    "All" -> {
                        // Listening Experience Glass Carousel
                        item(key = "listening_carousel") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                item(key = "listening_card_1") {
                                    GlassStatCard(
                                        glowColor = accent,
                                        eyebrow = "YOUR LISTENING EXPERIENCE",
                                        trailingIcon = Icons.Default.GraphicEq,
                                        bigValue = "$displayMinutes",
                                        bigLabel = "MINUTES LISTENED",
                                        bottomLeftTitle = SpotifyAuthManager.userName?.uppercase() ?: "LYRA LISTENER",
                                        bottomLeftSub = "$displayPlays plays · $currentYear",
                                        bottomRightLabel = "PLAYLISTS",
                                        bottomRightValue = "${customPlaylists.size}",
                                        onClick = {
                                            if (recentTracks.isNotEmpty()) {
                                                onTrackSelected(recentTracks.toList(), 0)
                                            }
                                        }
                                    )
                                }

                                item(key = "listening_card_2") {
                                    GlassStatCard(
                                        glowColor = Color(0xFF5E5CE6),
                                        eyebrow = "YOUR TOP TRACK",
                                        trailingIcon = Icons.Default.MusicNote,
                                        bigValue = "#1",
                                        bigLabel = "ON REPEAT",
                                        bottomLeftTitle = topSongTitle.uppercase(),
                                        bottomLeftSub = topSongArtist,
                                        bottomRightLabel = "LIKED",
                                        bottomRightValue = "${likedTracks.size}",
                                        onClick = {
                                            val target = likedTracks.firstOrNull() ?: recentTracks.firstOrNull()
                                            if (target != null) onTrackSelected(listOf(target), 0)
                                        }
                                    )
                                }
                            }
                        }

                        // Grouped Glass Category Rows (Downloads, Local Music, Spotify)
                        item(key = "category_glass_group") {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                GlassCategoryRow(
                                    icon = Icons.Default.Download,
                                    title = "Downloads",
                                    countText = "${downloadedTracks.size}",
                                    iconTint = Color(0xFF30D158),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onAlbumSelected(
                                            Album(
                                                id = "downloaded_songs_playlist",
                                                title = "Downloaded Songs",
                                                artist = "Offline Music",
                                                coverUrl = downloadedTracks.firstOrNull()?.thumbnailUrl.orEmpty(),
                                                year = "${downloadedTracks.size} songs",
                                                tracks = downloadedTracks
                                            )
                                        )
                                    }
                                )
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.08f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 66.dp, end = 16.dp)
                                )
                                GlassCategoryRow(
                                    icon = Icons.Default.Folder,
                                    title = "Local Music",
                                    countText = if (localTracks.isNotEmpty()) "${localTracks.size}" else "Device",
                                    iconTint = Color(0xFF64D2FF),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (!localPermissionGranted) {
                                            requestAudioPermission.launch(LocalMusicScanner.audioPermission())
                                        } else {
                                            scope.launch(Dispatchers.IO) {
                                                val songs = LocalMusicScanner.loadSongs(context)
                                                withContext(Dispatchers.Main) {
                                                    localTracks = songs
                                                    onAlbumSelected(
                                                        Album(
                                                            id = "local_music_playlist",
                                                            title = "Local Music",
                                                            artist = "Device Audio",
                                                            coverUrl = songs.firstOrNull()?.thumbnailUrl.orEmpty(),
                                                            year = "${songs.size} songs",
                                                            tracks = songs
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                )
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.08f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 66.dp, end = 16.dp)
                                )
                                GlassCategoryRow(
                                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    title = "Spotify",
                                    countText = if (SpotifyAuthManager.isLoggedIn) "Connected" else "Connect",
                                    iconTint = Color(0xFF1ED760),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedFilter = "Spotify"
                                    }
                                )
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.08f),
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 66.dp, end = 16.dp)
                                )
                                GlassCategoryRow(
                                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    title = "YouTube Music",
                                    countText = if (YouTubeLibrarySyncManager.isLoggedIn) {
                                        if (YouTubeLibrarySyncManager.ytPlaylists.isNotEmpty()) "${YouTubeLibrarySyncManager.ytPlaylists.size} playlists" else "Connected"
                                    } else "Connect",
                                    iconTint = Color(0xFFFF0000),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedFilter = "YouTube"
                                    }
                                )
                            }
                        }

                        // Playlists Header + Horizontal Glass Cards
                        item(key = "playlists_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Playlists",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    GlassPill(
                                        selected = false,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedFilter = "Playlists"
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text("Show all", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.80f))
                                    }
                                }

                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // + New Playlist
                                    item(key = "card_new_playlist") {
                                        GlassSquareActionCard(
                                            title = "New Playlist",
                                            icon = Icons.Default.Add,
                                            glowColor = Color.White,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                showCreatePlaylistDialog = true
                                            }
                                        )
                                    }

                                    // Liked Songs
                                    item(key = "card_liked_songs") {
                                        GlassSquareActionCard(
                                            title = "Liked Songs",
                                            subtitle = "${likedTracks.size} songs",
                                            icon = Icons.Default.Favorite,
                                            glowColor = Color(0xFFFA2D48),
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (likedTracks.isNotEmpty()) {
                                                    onAlbumSelected(
                                                        Album(
                                                            id = "liked_songs_playlist",
                                                            title = "Liked Songs",
                                                            artist = "Your Favorites",
                                                            coverUrl = likedTracks.first().thumbnailUrl,
                                                            year = "${likedTracks.size} songs",
                                                            tracks = likedTracks
                                                        )
                                                    )
                                                } else {
                                                    Toast.makeText(context, "No liked songs yet", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    }

                                    // Spotify Hub
                                    item(key = "card_spotify") {
                                        GlassSquareActionCard(
                                            title = "Spotify",
                                            subtitle = if (SpotifyAuthManager.isLoggedIn) "Library" else "Sign in",
                                            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                            glowColor = Color(0xFF1ED760),
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedFilter = "Spotify"
                                            }
                                        )
                                    }

                                    // YouTube Music Hub
                                    item(key = "card_yt_music") {
                                        GlassSquareActionCard(
                                            title = "YouTube",
                                            subtitle = if (YouTubeLibrarySyncManager.isLoggedIn) "Library" else "Sign in",
                                            icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                                            glowColor = Color(0xFFFF0000),
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedFilter = "YouTube"
                                            }
                                        )
                                    }

                                    // Synced YouTube Playlists
                                    itemsIndexed(
                                        items = YouTubeLibrarySyncManager.ytPlaylists,
                                        key = { index, album -> "yt_pl_card_${album.id}_$index" }
                                    ) { _, album ->
                                        GlassPlaylistSquareCard(
                                            album = album,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onAlbumSelected(album)
                                            }
                                        )
                                    }

                                    // Custom & Synced Playlists
                                    itemsIndexed(
                                        items = customPlaylists,
                                        key = { index, playlist -> "pl_card_${playlist.id}_$index" }
                                    ) { _, playlist ->
                                        val alb = playlist.toAlbum()
                                        GlassPlaylistSquareCard(
                                            album = alb,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onAlbumSelected(alb)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "Playlists" -> {
                        item(key = "all_playlists_group") {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                GlassCategoryRow(
                                    icon = Icons.Default.Add,
                                    title = "Create New Playlist",
                                    countText = "",
                                    iconTint = accent,
                                    onClick = { showCreatePlaylistDialog = true }
                                )
                                customPlaylists.forEach { playlist ->
                                    val alb = playlist.toAlbum()
                                    HorizontalDivider(
                                        color = Color.White.copy(alpha = 0.08f),
                                        thickness = 0.5.dp,
                                        modifier = Modifier.padding(start = 76.dp, end = 16.dp)
                                    )
                                    GlassAlbumListRow(
                                        album = alb,
                                        onClick = { onAlbumSelected(alb) }
                                    )
                                }
                            }
                        }
                    }

                    "YouTube" -> {
                        item(key = "yt_music_section") {
                            if (!YouTubeLibrarySyncManager.isLoggedIn) {
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    shape = RoundedCornerShape(22.dp),
                                    contentPadding = PaddingValues(20.dp)
                                ) {
                                    Text("YouTube Music Library", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Spacer(Modifier.height(6.dp))
                                    Text("Sign in to sync your YouTube Music playlists and liked tracks directly into Lyra.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f))
                                    Spacer(Modifier.height(14.dp))
                                    Button(
                                        onClick = { showYtMusicLoginDialog = true },
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF0000))
                                    ) {
                                        Text("Sign in to YouTube Music", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    val ytLiked = YouTubeLibrarySyncManager.ytLikedSongs
                                    if (ytLiked.isNotEmpty()) {
                                        GlassCard(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                            shape = RoundedCornerShape(22.dp),
                                            contentPadding = PaddingValues(16.dp)
                                        ) {
                                            GlassCategoryRow(
                                                icon = Icons.Default.Favorite,
                                                title = "YouTube Liked Songs",
                                                countText = "${ytLiked.size} songs",
                                                iconTint = Color(0xFFFF0000),
                                                onClick = {
                                                    onAlbumSelected(
                                                        Album(
                                                            id = "yt_liked_playlist",
                                                            title = "YouTube Liked Songs",
                                                            artist = "YouTube Music",
                                                            coverUrl = ytLiked.firstOrNull()?.thumbnailUrl.orEmpty(),
                                                            year = "${ytLiked.size} songs",
                                                            tracks = ytLiked
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    }

                                    GlassCard(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                        shape = RoundedCornerShape(22.dp),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        if (YouTubeLibrarySyncManager.ytPlaylists.isEmpty() && YouTubeLibrarySyncManager.isSyncing) {
                                            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator(color = Color.White)
                                            }
                                        } else if (YouTubeLibrarySyncManager.ytPlaylists.isEmpty()) {
                                            Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                                Text("No YouTube playlists found", color = Color.White.copy(alpha = 0.6f))
                                            }
                                        } else {
                                            YouTubeLibrarySyncManager.ytPlaylists.forEachIndexed { idx, album ->
                                                if (idx > 0) {
                                                    HorizontalDivider(
                                                        color = Color.White.copy(alpha = 0.08f),
                                                        thickness = 0.5.dp,
                                                        modifier = Modifier.padding(start = 76.dp, end = 16.dp)
                                                    )
                                                }
                                                GlassAlbumListRow(
                                                    album = album,
                                                    onClick = { onAlbumSelected(album) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Liked" -> {
                        item(key = "liked_tracks_group") {
                            GlassTracksCard(
                                emptyLabel = "Songs you like will appear here",
                                tracks = likedTracks,
                                onTrackClick = { idx -> onTrackSelected(likedTracks, idx) },
                                onMore = { selectedOptionTrack = it }
                            )
                        }
                    }

                    "Downloads" -> {
                        item(key = "downloaded_tracks_group") {
                            GlassTracksCard(
                                emptyLabel = "No offline downloads yet",
                                tracks = downloadedTracks,
                                onTrackClick = { idx -> onTrackSelected(downloadedTracks, idx) },
                                onMore = { selectedOptionTrack = it }
                            )
                        }
                    }

                    "Local" -> {
                        if (!localPermissionGranted) {
                            item(key = "local_perm_card") {
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                    shape = RoundedCornerShape(22.dp),
                                    contentPadding = PaddingValues(20.dp)
                                ) {
                                    Text("Access On-Device Audio", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Spacer(Modifier.height(6.dp))
                                    Text("Grant storage permission to scan and play your local MP3/FLAC music files.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f))
                                    Spacer(Modifier.height(14.dp))
                                    Button(
                                        onClick = { requestAudioPermission.launch(LocalMusicScanner.audioPermission()) },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                                    ) {
                                        Text("Allow Access", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            item(key = "local_tracks_group") {
                                GlassTracksCard(
                                    emptyLabel = "No local audio files found on device",
                                    tracks = localTracks,
                                    onTrackClick = { idx -> onTrackSelected(localTracks, idx) },
                                    onMore = { selectedOptionTrack = it }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---------- 2. FLOATING LIVE-GLASS HEADER (Sibling OUTSIDE .haze(libraryHaze)) ----------
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = !isScrolled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Library",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        letterSpacing = (-0.5).sp
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.CHROME,
                                haze = libraryHaze,
                                sampleBackdrop = true
                            )
                            .padding(horizontal = 5.dp, vertical = 4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (recentTracks.isNotEmpty()) {
                                    onAlbumSelected(
                                        Album(
                                            id = "recently_played_playlist",
                                            title = "Recently Played",
                                            artist = "Listening History",
                                            coverUrl = recentTracks.first().thumbnailUrl,
                                            year = "${recentTracks.size} songs",
                                            tracks = recentTracks.toList()
                                        )
                                    )
                                } else {
                                    Toast.makeText(context, "No listening history yet", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Default.History, "History", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .bouncyClick {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showSpotifyLoginDialog = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (!SpotifyAuthManager.userAvatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = SpotifyAuthManager.userAvatar,
                                    contentDescription = "Profile",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(Icons.Default.Person, "Profile", tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(LibraryFilterLabels, key = { it }) { filter ->
                    val active = filter == selectedFilter
                    GlassPill(
                        selected = active,
                        haze = libraryHaze,
                        sampleBackdrop = true,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedFilter = filter
                        },
                        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = filter,
                            color = if (active) Color.White else Color.White.copy(alpha = 0.80f),
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        Dialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text("New Playlist", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text("Name your new playlist", fontSize = 13.sp, color = Color.White.copy(alpha = 0.62f))
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (newPlaylistTitle.isEmpty()) {
                        Text("Late Night Drives...", color = Color.White.copy(alpha = 0.45f), fontSize = 15.sp)
                    }
                    BasicTextField(
                        value = newPlaylistTitle,
                        onValueChange = { newPlaylistTitle = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showCreatePlaylistDialog = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.70f))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = newPlaylistTitle.isNotBlank(),
                        onClick = {
                            PlaylistManager.createPlaylist(newPlaylistTitle.trim())
                            newPlaylistTitle = ""
                            showCreatePlaylistDialog = false
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                    ) {
                        Text("Create", fontWeight = FontWeight.Bold)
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

// ---------- LIQUID GLASS LIBRARY SUB-COMPONENTS ----------

@Composable
private fun GlassStatCard(
    glowColor: Color,
    eyebrow: String,
    trailingIcon: ImageVector,
    bigValue: String,
    bigLabel: String,
    bottomLeftTitle: String,
    bottomLeftSub: String,
    bottomRightLabel: String,
    bottomRightValue: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .width(276.dp)
            .height(154.dp)
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(
                    listOf(glowColor.copy(alpha = 0.24f), Color.Transparent)
                ),
                shape = shape
            )
            .bouncyClick(onClick)
            .padding(18.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = eyebrow,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = glowColor.copy(alpha = 0.95f),
                        letterSpacing = 0.8.sp
                    )
                    Icon(trailingIcon, null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(bigValue, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(bigLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.55f), letterSpacing = 0.6.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(bottomLeftTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(bottomLeftSub, fontSize = 11.sp, color = Color.White.copy(alpha = 0.60f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(bottomRightLabel, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.55f))
                    Text(bottomRightValue, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun GlassCategoryRow(
    icon: ImageVector,
    title: String,
    countText: String,
    iconTint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.18f))
                .border(0.6.dp, iconTint.copy(alpha = 0.40f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, title, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.weight(1f)
        )
        if (countText.isNotBlank()) {
            Text(
                text = countText,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.55f)
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.42f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun GlassSquareActionCard(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    glowColor: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .size(134.dp)
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(
                    listOf(glowColor.copy(alpha = 0.28f), Color.Transparent)
                ),
                shape = shape
            )
            .bouncyClick(onClick)
            .padding(14.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(38.dp)
                .clip(CircleShape)
                .background(glowColor.copy(alpha = 0.22f))
                .border(0.6.dp, glowColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, title, tint = if (glowColor == Color.White) Color.White else glowColor, modifier = Modifier.size(21.dp))
        }

        Column(modifier = Modifier.align(Alignment.BottomStart)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 11.sp, color = Color.White.copy(alpha = 0.62f), maxLines = 1)
            }
        }
    }
}

@Composable
private fun GlassPlaylistSquareCard(
    album: Album,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .size(134.dp)
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .bouncyClick(onClick)
    ) {
        if (album.coverUrl.isNotBlank()) {
            AsyncImage(
                model = album.coverUrl,
                contentDescription = album.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        0.30f to Color.Transparent,
                        1.00f to Color.Black.copy(alpha = 0.82f)
                    )
                )
                .padding(12.dp),
            contentAlignment = Alignment.BottomStart
        ) {
            Text(
                text = album.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GlassAlbumListRow(
    album: Album,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(SquircleShape(12.dp))
                .border(0.5.dp, Color.White.copy(alpha = 0.16f), SquircleShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (album.coverUrl.isNotBlank()) {
                AsyncImage(album.coverUrl, album.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Default.MusicNote, null, tint = Color.White.copy(alpha = 0.45f))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(album.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                album.year.ifBlank { album.artist.ifBlank { "Playlist" } },
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.58f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.42f), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun GlassTracksCard(
    emptyLabel: String,
    tracks: List<Track>,
    onTrackClick: (Int) -> Unit,
    onMore: (Track) -> Unit,
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(vertical = if (tracks.isEmpty()) 24.dp else 4.dp, horizontal = if (tracks.isEmpty()) 20.dp else 0.dp)
    ) {
        if (tracks.isEmpty()) {
            Text(emptyLabel, fontSize = 14.sp, color = Color.White.copy(alpha = 0.62f))
        } else {
            tracks.forEachIndexed { idx, track ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = Color.White.copy(alpha = 0.08f),
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(start = 74.dp, end = 14.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onTrackClick(idx) }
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
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, fontSize = 12.sp, color = Color.White.copy(alpha = 0.60f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { onMore(track) }) {
                        Icon(Icons.Default.MoreVert, "Options", tint = Color.White.copy(alpha = 0.60f), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
