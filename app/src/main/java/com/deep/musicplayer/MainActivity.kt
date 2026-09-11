package com.deep.musicplayer

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {
    private var mediaController: MediaController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LikedSongsManager.init(applicationContext)
        DownloadedSongsManager.init(applicationContext)
        PlaylistManager.init(applicationContext)
        SettingsManager.init(applicationContext)
        RecentlyPlayedManager.init(applicationContext)

        val sessionToken = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()

        setContent {
            val isDark = isSystemInDarkTheme()

            val colorScheme = if (isDark) {
                darkColorScheme(
                    primary = Color(0xFFFA2D48),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFF2C1014),
                    onPrimaryContainer = Color(0xFFFFD8DC),
                    background = Color(0xFF121214),
                    onBackground = Color(0xFFF5F5F7),
                    surface = Color(0xFF1C1C1E),
                    onSurface = Color(0xFFFFFFFF),
                    surfaceVariant = Color(0xFF2C2C2E),
                    onSurfaceVariant = Color(0xFFA1A1A6)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFFFA2D48),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFFFD8DC),
                    onPrimaryContainer = Color(0xFF3B000C),
                    background = Color(0xFFFFFFFF),
                    onBackground = Color(0xFF1C1C1E),
                    surface = Color(0xFFF2F2F7),
                    onSurface = Color(0xFF000000),
                    surfaceVariant = Color(0xFFE5E5EA),
                    onSurfaceVariant = Color(0xFF6C6C70)
                )
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var isControllerReady by remember { mutableStateOf(false) }

                    DisposableEffect(Unit) {
                        val listener = Runnable {
                            mediaController = controllerFuture.get()
                            isControllerReady = true
                        }
                        controllerFuture.addListener(listener, ContextCompat.getMainExecutor(this@MainActivity))
                        onDispose {
                            MediaController.releaseFuture(controllerFuture)
                            mediaController = null
                        }
                    }

                    val controller = mediaController
                    if (isControllerReady && controller != null) {
                        AppleMusicRoot(controller = controller)
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Lyra",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                LyraWaveformLoading(maxHeight = 36.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppleMusicRoot(controller: MediaController) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf<Screen>(Screen.ListenNow) }
    var selectedAlbum by remember { mutableStateOf<Album?>(null) }
    var selectedArtist by remember { mutableStateOf<Artist?>(null) }
    var albumParentArtist by remember { mutableStateOf<Artist?>(null) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var isResolvingStream by remember { mutableStateOf(false) }

    var isPlaying by remember { mutableStateOf(controller.isPlaying) }
    var currentTrackTitle by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()) }
    var currentTrackArtist by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()) }
    var currentArtworkUri by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.artworkUri?.toString().orEmpty()) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var totalDuration by remember { mutableLongStateOf(0L) }
    var showPlayerSheet by remember { mutableStateOf(false) }

    // Step-by-step Back gesture handling
    BackHandler(enabled = showPlayerSheet || showSettingsScreen || selectedArtist != null || selectedAlbum != null || currentTab != Screen.ListenNow) {
        when {
            showPlayerSheet -> {
                showPlayerSheet = false
            }
            showSettingsScreen -> {
                showSettingsScreen = false
            }
            selectedAlbum != null -> {
                selectedAlbum = null
                if (albumParentArtist != null) {
                    selectedArtist = albumParentArtist
                    albumParentArtist = null
                }
            }
            selectedArtist != null -> {
                selectedArtist = null
            }
            currentTab != Screen.ListenNow -> {
                currentTab = Screen.ListenNow
            }
        }
    }

    fun playTrack(track: Track) {
        val qIndex = QueueManager.currentQueue.indexOfFirst { it.id == track.id }
        if (qIndex != -1) {
            QueueManager.jumpToIndex(qIndex)
        }
        RecentlyPlayedManager.addTrack(track)
        isResolvingStream = true
        coroutineScope.launch {
            val localFile = getLocalTrackFile(context, track)
            val streamUrl = if (localFile != null && localFile.exists()) {
                Uri.fromFile(localFile).toString()
            } else {
                MusicRepository.resolveStreamForTrack(track)
            }
            isResolvingStream = false
            if (!streamUrl.isNullOrEmpty()) {
                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(Uri.parse(streamUrl))
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .setArtworkUri(Uri.parse(track.thumbnailUrl))
                            .build()
                    ).build()
                controller.setMediaItem(mediaItem)
                controller.prepare()
                controller.play()
            } else {
                Toast.makeText(context, "Stream resolution failed (Offline / Not Downloaded)", Toast.LENGTH_SHORT).show()
                val next = QueueManager.moveToNext()
                if (next != null) playTrack(next)
            }
        }
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    totalDuration = controller.duration.coerceAtLeast(0L)
                } else if (state == Player.STATE_ENDED) {
                    val next = QueueManager.moveToNext()
                    if (next != null) {
                        playTrack(next)
                    } else {
                        // Queue ended -> Auto-extend queue with recommended similar songs!
                        coroutineScope.launch {
                            val lastTrack = QueueManager.currentTrack
                            val recommendations = if (lastTrack != null && lastTrack.artist.isNotBlank()) {
                                RecommendationEngine.generateArtistRadio(lastTrack.artist)
                            } else {
                                RecommendationEngine.getPersonalizedSuggestions()
                            }
                            if (recommendations.isNotEmpty()) {
                                QueueManager.appendTracks(recommendations)
                                val autoNext = QueueManager.moveToNext()
                                if (autoNext != null) {
                                    playTrack(autoNext)
                                }
                            }
                        }
                    }
                }
            }
            override fun onMediaMetadataChanged(metadata: MediaMetadata) {
                currentTrackTitle = metadata.title?.toString().orEmpty()
                currentTrackArtist = metadata.artist?.toString().orEmpty()
                currentArtworkUri = metadata.artworkUri?.toString().orEmpty()
                totalDuration = controller.duration.coerceAtLeast(0L)
            }
        }
        controller.addListener(listener)
        onDispose { controller.removeListener(listener) }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            currentPosition = controller.currentPosition.coerceAtLeast(0L)
            totalDuration = controller.duration.coerceAtLeast(0L)
            delay(400)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                Column {
                    if (currentTrackTitle.isNotBlank() || isResolvingStream) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showPlayerSheet = true },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f),
                            tonalElevation = 8.dp,
                            shadowElevation = 10.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = currentArtworkUri,
                                    contentDescription = currentTrackTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isResolvingStream) "Loading audio..." else currentTrackTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = currentTrackArtist.ifBlank { "Unknown Artist" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { if (isPlaying) controller.pause() else controller.play() }) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = "Toggle"
                                    )
                                }
                                IconButton(
                                    onClick = { val next = QueueManager.moveToNext(); if (next != null) playTrack(next) },
                                    enabled = QueueManager.hasNext()
                                ) {
                                    Icon(Icons.Default.SkipNext, contentDescription = "Next")
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = !showSettingsScreen,
                        enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(450)),
                        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(450))
                    ) {
                        NavigationBar(
                            containerColor = Color(0xFF0A0A0C),
                            tonalElevation = 8.dp
                        ) {
                            val tabs = listOf(Screen.ListenNow, Screen.Search, Screen.Library)
                            tabs.forEach { screen ->
                                NavigationBarItem(
                                    icon = { Icon(screen.icon, contentDescription = screen.title) },
                                    label = { Text(screen.title) },
                                    selected = currentTab == screen,
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                        unselectedIconColor = Color.White.copy(alpha = 0.6f),
                                        unselectedTextColor = Color.White.copy(alpha = 0.6f)
                                    ),
                                    onClick = {
                                        currentTab = screen
                                        selectedAlbum = null
                                        selectedArtist = null
                                    }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // Tab Content Area with Smooth Crossfade + Slide Transitions
                val tabList = remember { listOf(Screen.ListenNow, Screen.Search, Screen.Library) }
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = {
                        val isForward = tabList.indexOf(targetState) > tabList.indexOf(initialState)
                        (fadeIn(animationSpec = tween(400)) + slideInHorizontally(animationSpec = tween(400)) { if (isForward) it / 4 else -it / 4 }) togetherWith
                        (fadeOut(animationSpec = tween(350)) + slideOutHorizontally(animationSpec = tween(350)) { if (isForward) -it / 4 else it / 4 })
                    },
                    label = "tab_transition"
                ) { tab ->
                    when (tab) {
                        Screen.ListenNow -> {
                            AppleMusicHomeScreen(
                                onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                    QueueManager.setQueue(tracks, selectedIndex)
                                    playTrack(tracks[selectedIndex])
                                },
                                onAlbumSelected = { album: Album -> selectedAlbum = album },
                                onArtistSelected = { artist: Artist -> selectedArtist = artist },
                                onOpenSettings = { showSettingsScreen = true }
                            )
                        }
                        Screen.Search -> {
                            SearchTabScreen(
                                onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                    QueueManager.setQueue(tracks, selectedIndex)
                                    playTrack(tracks[selectedIndex])
                                },
                                onAlbumSelected = { album: Album -> selectedAlbum = album }
                            )
                        }
                        Screen.Library -> {
                            LibraryTabScreen(
                                onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                    QueueManager.setQueue(tracks, selectedIndex)
                                    playTrack(tracks[selectedIndex])
                                },
                                onAlbumSelected = { album: Album ->
                                    selectedAlbum = album
                                }
                            )
                        }
                    }
                }

                // Artist Detail Screen Overlay with Solid Full-Screen Surface
                AnimatedVisibility(
                    visible = selectedArtist != null,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(450)) + fadeIn(animationSpec = tween(450)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(400)) + fadeOut(animationSpec = tween(400))
                ) {
                    selectedArtist?.let { artistObj ->
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            ArtistDetailScreen(
                                artist = artistObj,
                                onBack = { selectedArtist = null },
                                onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                    QueueManager.setQueue(tracks, selectedIndex)
                                    playTrack(tracks[selectedIndex])
                                },
                                onAlbumSelected = { album: Album ->
                                    albumParentArtist = selectedArtist
                                    selectedAlbum = album
                                    selectedArtist = null
                                },
                                onArtistSelected = { artist: Artist ->
                                    selectedArtist = artist
                                }
                            )
                        }
                    }
                }

                // Album Detail Screen Overlay with Solid Full-Screen Surface
                AnimatedVisibility(
                    visible = selectedAlbum != null,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(450)) + fadeIn(animationSpec = tween(450)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(400)) + fadeOut(animationSpec = tween(400))
                ) {
                    selectedAlbum?.let { albumObj ->
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            AlbumDetailScreen(
                                album = albumObj,
                                onBack = {
                                    selectedAlbum = null
                                    if (albumParentArtist != null) {
                                        selectedArtist = albumParentArtist
                                        albumParentArtist = null
                                    }
                                },
                                onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                    QueueManager.setQueue(tracks, selectedIndex)
                                    playTrack(tracks[selectedIndex])
                                }
                            )
                        }
                    }
                }

                // Settings Screen Overlay with Solid Full-Screen Surface
                AnimatedVisibility(
                    visible = showSettingsScreen,
                    enter = slideInVertically(initialOffsetY = { it }, animationSpec = tween(450)) + fadeIn(animationSpec = tween(450)),
                    exit = slideOutVertically(targetOffsetY = { it }, animationSpec = tween(400)) + fadeOut(animationSpec = tween(400))
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        SettingsScreen(
                            onBack = { showSettingsScreen = false }
                        )
                    }
                }
            }
        }

        // Full-Screen Player Sheet Overlay placed at root level to cover entire screen (Mini player & Bottom Nav)
        val activePlayingTrack = remember(QueueManager.currentIndex, QueueManager.currentTrack, currentTrackTitle, currentTrackArtist, currentArtworkUri) {
            val qTrack = QueueManager.currentTrack
            if (qTrack != null) {
                qTrack.copy(
                    title = qTrack.title.ifBlank { currentTrackTitle },
                    artist = qTrack.artist.ifBlank { currentTrackArtist },
                    thumbnailUrl = qTrack.thumbnailUrl.ifBlank { currentArtworkUri }
                )
            } else if (currentTrackTitle.isNotBlank()) {
                Track(
                    id = controller.currentMediaItem?.mediaId ?: "active",
                    title = currentTrackTitle,
                    artist = currentTrackArtist.ifBlank { "Unknown Artist" },
                    thumbnailUrl = currentArtworkUri,
                    durationMs = totalDuration
                )
            } else {
                null
            }
        }

        AnimatedVisibility(
            visible = showPlayerSheet,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessLow
                )
            ) + fadeIn(animationSpec = tween(450)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(400)
            ) + fadeOut(animationSpec = tween(400))
        ) {
            AppleMusicPlayerSheet(
                track = activePlayingTrack,
                isPlaying = isPlaying,
                currentPositionMs = currentPosition,
                durationMs = totalDuration,
                hasPrevious = QueueManager.hasPrevious(),
                hasNext = QueueManager.hasNext(),
                onClose = { showPlayerSheet = false },
                onPlayPause = { if (isPlaying) controller.pause() else controller.play() },
                onPrevious = { val prev = QueueManager.moveToPrevious(); if (prev != null) playTrack(prev) },
                onNext = { val next = QueueManager.moveToNext(); if (next != null) playTrack(next) },
                onSeekTo = { pos -> controller.seekTo(pos); currentPosition = pos },
                onTrackSelectFromQueue = { index ->
                    val qTrack = QueueManager.currentQueue.getOrNull(index)
                    if (qTrack != null) {
                        QueueManager.setQueue(QueueManager.currentQueue, index)
                        playTrack(qTrack)
                    }
                }
            )
        }
    }
}

private fun getLocalTrackFile(context: Context, track: Track): File? {
    val fileName = "${track.title} - ${track.artist}.mp3".replace(Regex("[\\\\/:*?\"<>|]"), "")
    val lyraDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Lyra")
    val fileInAppDir = File(lyraDir, fileName)
    if (fileInAppDir.exists()) return fileInAppDir

    val publicMusicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
    val publicLyraDir = File(publicMusicDir, "Lyra")
    val fileInPublicDir = File(publicLyraDir, fileName)
    if (fileInPublicDir.exists()) return fileInPublicDir

    return null
}