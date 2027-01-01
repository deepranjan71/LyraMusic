@file:OptIn(ExperimentalSharedTransitionApi::class, UnstableApi::class)
package com.deep.musicplayer

import com.deep.musicplayer.ui.onboarding.OnboardingScreen
import com.deep.musicplayer.ui.theme.LyraMusicTheme

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import android.view.Display
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.SystemClock
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import androidx.core.app.ActivityCompat
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlin.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import androidx.compose.runtime.CompositionLocalProvider
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.LocalAppHazeState
import com.deep.musicplayer.ui.applemusic.AlbumScreen
import com.deep.musicplayer.ui.applemusic.AmbientGlassCanvas
import com.deep.musicplayer.ui.applemusic.AppleMusicHomeScreenWrapper
import com.deep.musicplayer.ui.applemusic.ArtistScreen
import com.deep.musicplayer.ui.applemusic.FoldState
import com.deep.musicplayer.ui.applemusic.FoldingTabBar
import com.deep.musicplayer.ui.applemusic.MusicNavigator
import com.deep.musicplayer.ui.applemusic.NavTab
import com.deep.musicplayer.ui.applemusic.TabBarContainerHeight
import com.deep.musicplayer.ui.applemusic.TabBarHorizontalInset
import com.deep.musicplayer.ui.applemusic.TabBarVerticalInset
import com.deep.musicplayer.ui.applemusic.rememberFoldConnection
import com.deep.musicplayer.ui.player.MusicVideoEngine
import com.deep.musicplayer.ui.recap.RecapScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {
    private var mediaController: MediaController? = null

    var isInPipMode by mutableStateOf(false)
        private set

    fun updatePipParams(shouldAutoEnter: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(shouldAutoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        setPictureInPictureParams(builder.build())
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O until Build.VERSION_CODES.S &&
            SettingsManager.isVideoModeEnabled &&
            mediaController?.isPlaying == true &&
            QueueManager.currentTrack != null
        ) {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }

        EqualizerManager.init(this)
        EqStudioDsp.init(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }

        consumeIntentData(intent)

        if (QueueManager.currentQueue.isEmpty()) {
            lifecycleScope.launch(Dispatchers.IO) {
                val savedState = QueuePersistenceHelper.loadQueueState(applicationContext)
                if (savedState != null && savedState.queue.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        if (QueueManager.currentQueue.isEmpty()) {
                            QueueManager.setQueue(savedState.queue, savedState.currentIndex)
                        }
                    }
                }
            }
        }

        val sessionToken = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()

        setContent {
            val isPureAmoled = SettingsManager.isPureAmoledMode
            val activeTrack = QueueManager.currentTrack
            val activeDominantColors = rememberDominantColors(
                context = LocalContext.current,
                artworkUri = activeTrack?.thumbnailUrl.orEmpty()
            )

            LyraMusicTheme(
                pureBlack = isPureAmoled,
                themeColor = activeDominantColors.primary
            ) {
                val prefs = remember { getSharedPreferences("AppSettings", MODE_PRIVATE) }
                var showOnboarding by remember {
                    mutableStateOf(!prefs.getBoolean("has_seen_onboarding_lyra", false))
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (showOnboarding) {
                        OnboardingScreen(
                            onComplete = {
                                showOnboarding = false
                            }
                        )
                    } else {
                        var isControllerReady by remember { mutableStateOf(false) }

                        DisposableEffect(Unit) {
                            val listener = Runnable {
                                runCatching { controllerFuture.get() }
                                    .onSuccess {
                                        mediaController = it
                                        isControllerReady = true
                                    }
                                    .onFailure {
                                        Log.e("MainActivity", "MediaController bind failed: ${it.message}", it)
                                    }
                            }
                            controllerFuture.addListener(listener, ContextCompat.getMainExecutor(this@MainActivity))
                            onDispose {
                                MediaController.releaseFuture(controllerFuture)
                                mediaController = null
                            }
                        }

                        val controller = mediaController
                        if (isControllerReady && controller != null) {
                            AppleMusicRoot(
                                controller = controller,
                                activeDominantColors = activeDominantColors
                            )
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
                                        color = MaterialTheme.colorScheme.onBackground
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

    private fun applyHighRefreshRate() {
        try {
            val displayManager = getSystemService(DISPLAY_SERVICE) as? DisplayManager
            val displayObj = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            val maxRate = displayObj?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 120f
            if (maxRate > 60f) {
                window.attributes = window.attributes.apply {
                    preferredRefreshRate = maxRate
                }
            }
        } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        // Run once when activity resumes, not during onCreate which blocks first frame
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !highRefreshAppliedThisSession) {
            highRefreshAppliedThisSession = true
            applyHighRefreshRate()
        }
    }
    private var highRefreshAppliedThisSession = false

    private fun consumeIntentData(intent: Intent?) {
        val data = intent?.dataString ?: intent?.getStringExtra(Intent.EXTRA_TEXT) ?: return
        if (data.isNotBlank() && (data.contains("http://") || data.contains("https://"))) {
            lifecycleScope.launch(Dispatchers.IO) {
                val res = PlaylistImporter.importFromUrl(data)
                if (res.success) {
                    val pl = PlaylistManager.playlists.value.firstOrNull { it.title == res.playlistTitle }
                    if (pl != null && pl.tracks.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            QueueManager.setQueue(pl.tracks, 0, pl.title)
                            Toast.makeText(applicationContext, "Opened '${pl.title}'!", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntentData(intent)
    }
}

@OptIn(UnstableApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun AppleMusicRoot(
    controller: MediaController,
    activeDominantColors: DominantColors
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf<Screen>(Screen.ListenNow) }
    var selectedAlbum by remember { mutableStateOf<Album?>(null) }
    var selectedArtist by remember { mutableStateOf<Artist?>(null) }
    var albumParentArtist by remember { mutableStateOf<Artist?>(null) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var availableUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isResolvingStream by remember { mutableStateOf(false) }

    var isPlaying by remember { mutableStateOf(controller.isPlaying) }
    var activeMediaItemId by remember { mutableStateOf(controller.currentMediaItem?.mediaId) }
    var currentTrackTitle by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()) }
    var currentTrackArtist by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()) }
    var currentArtworkUri by remember { mutableStateOf(controller.currentMediaItem?.mediaMetadata?.artworkUri?.toString().orEmpty()) }
    val positionState = remember { mutableLongStateOf(0L) }
    val positionProvider = remember(controller) { { positionState.longValue } }
    var seekLockUntilMs by remember { mutableLongStateOf(0L) }

    val onSeekTo: (Long) -> Unit = { pos ->
        val durationMs = controller.duration.takeIf { it > 0L }
        val safePos = if (durationMs != null) pos.coerceIn(0L, durationMs) else pos.coerceAtLeast(0L)
        val mediaItemIndex = controller.currentMediaItemIndex
        when {
            mediaItemIndex >= 0 && controller.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM) -> {
                positionState.longValue = safePos
                seekLockUntilMs = SystemClock.elapsedRealtime() + 650L
                controller.seekTo(mediaItemIndex, safePos)
            }
            controller.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM) -> {
                positionState.longValue = safePos
                seekLockUntilMs = SystemClock.elapsedRealtime() + 650L
                controller.seekTo(safePos)
            }
            else -> {
                Log.w("MainActivity", "Seek ignored: the active media item does not expose a seek command")
                positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
            }
        }
    }
    var totalDuration by remember { mutableLongStateOf(0L) }
    val playerSheetState = rememberPlayerSheetState()
    val isPlayerExpanded by remember {
        derivedStateOf { playerSheetState.progress.value > 0.1f }
    }

    DisposableEffect(controller) {
        MusicVideoEngine.attach(controller)
        onDispose { MusicVideoEngine.attach(null) }
    }

    DisposableEffect(Unit) {
        MusicNavigator.onOpenAlbum = { album ->
            coroutineScope.launch { playerSheetState.collapse() }
            selectedAlbum = album
        }
        MusicNavigator.onOpenArtist = { artist ->
            coroutineScope.launch { playerSheetState.collapse() }
            selectedArtist = artist
        }
        onDispose {
            MusicNavigator.onOpenAlbum = null
            MusicNavigator.onOpenArtist = null
        }
    }

    // Step-by-step Back gesture handling
    BackHandler(
        enabled = showUpdateDialog || showEqualizerSheet || isPlayerExpanded ||
            showSettingsScreen || selectedArtist != null || selectedAlbum != null ||
            currentTab != Screen.ListenNow
    ) {
        when {
            showUpdateDialog -> showUpdateDialog = false
            showEqualizerSheet -> showEqualizerSheet = false
            isPlayerExpanded -> coroutineScope.launch { playerSheetState.collapse() }
            showSettingsScreen -> showSettingsScreen = false
            selectedAlbum != null -> {
                selectedAlbum = null
                if (albumParentArtist != null) {
                    selectedArtist = albumParentArtist
                    albumParentArtist = null
                }
            }
            selectedArtist != null -> selectedArtist = null
            currentTab != Screen.ListenNow -> currentTab = Screen.ListenNow
        }
    }

    fun playTrack(track: Track, broadcast: Boolean = true) {
        activeMediaItemId = track.id
        currentTrackTitle = track.title
        currentTrackArtist = track.artist
        currentArtworkUri = track.thumbnailUrl

        if (broadcast && TogetherSessionManager.activeSession.value?.isHost == true) {
            TogetherSessionManager.broadcastPlaybackState(track, true, 0L)
        }
        val qIndex = QueueManager.currentQueue.indexOfFirst { it.id == track.id }
        if (qIndex != -1) {
            QueueManager.jumpToIndex(qIndex)
        }
        RecentlyPlayedManager.addTrack(track)

        coroutineScope.launch {
            val uriStr = withContext(Dispatchers.IO) {
                val localTrackUri = track.audioUri?.takeIf { it.isNotBlank() }
                val localFile = DownloadedSongsManager.getLocalTrackFile(context, track)
                    ?: getLocalTrackFile(context, track)
                when {
                    localTrackUri != null -> localTrackUri
                    localFile != null && localFile.exists() -> Uri.fromFile(localFile).toString()
                    track.id.startsWith("yt_") -> "ytid://${track.id.removePrefix("yt_")}"
                    track.id.startsWith("http://") || track.id.startsWith("https://") ||
                        track.id.startsWith("content://") || track.id.startsWith("file://") ||
                        track.id.startsWith("ytid://") -> track.id
                    else -> "ytid://${track.id}"
                }
            }

            val mediaItem = MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(Uri.parse(uriStr))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setArtworkUri(Uri.parse(track.thumbnailUrl))
                        .build()
                ).build()

            if (!PlaybackService.requestTrackPlayback(track, mediaItem)) {
                controller.setMediaItem(mediaItem)
                controller.prepare()
                controller.play()
            }
        }
    }

    LaunchedEffect(Unit) {
        coroutineScope.launch(Dispatchers.IO) {
            try {
                val updateInfo = AppUpdateManager.checkForUpdates(BuildConfig.VERSION_CODE)
                if (updateInfo != null && updateInfo.isUpdateAvailable) {
                    withContext(Dispatchers.Main) {
                        availableUpdateInfo = updateInfo
                        showUpdateDialog = true
                        AppUpdateManager.showUpdateNotification(context, updateInfo)
                    }
                }
            } catch (e: Exception) {
                Log.w("MainActivity", "Background update check error: ${e.message}")
            }
        }
    }

    DisposableEffect(controller) {
        SleepTimerManager.onTimerFinished = {
            controller.pause()
        }
        QueueManager.onRepeatModeChanged = { mode ->
            controller.repeatMode = when (mode) {
                1 -> Player.REPEAT_MODE_ALL
                2 -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
        TogetherSessionManager.onRemotePlaybackEvent = { remoteTrack, remoteIsPlaying, remoteSeekMs ->
            val currentTrack = QueueManager.currentTrack
            if (currentTrack?.id != remoteTrack.id) {
                QueueManager.setQueue(listOf(remoteTrack), 0)
                playTrack(remoteTrack, broadcast = false)
            }
            if (remoteIsPlaying && !controller.isPlaying) {
                controller.play()
            } else if (!remoteIsPlaying && controller.isPlaying) {
                controller.pause()
            }
            if (abs(controller.currentPosition - remoteSeekMs) > 800) {
                controller.seekTo(remoteSeekMs)
            }
        }
        onDispose {
            SleepTimerManager.onTimerFinished = null
            QueueManager.onRepeatModeChanged = null
            TogetherSessionManager.onRemotePlaybackEvent = null
        }
    }

    LaunchedEffect(QueueManager.currentIndex, QueueManager.currentTrack) {
        QueueManager.currentTrack?.let { trk ->
            currentTrackTitle = trk.title
            currentTrackArtist = trk.artist
            currentArtworkUri = trk.thumbnailUrl
        }
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (TogetherSessionManager.activeSession.value?.isHost == true) {
                    QueueManager.currentTrack?.let { trk ->
                        TogetherSessionManager.broadcastPlaybackState(trk, playing, controller.currentPosition)
                    }
                }
            }
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (SystemClock.elapsedRealtime() >= seekLockUntilMs) {
                    positionState.longValue = newPosition.positionMs.coerceAtLeast(0L)
                }
                totalDuration = controller.duration.coerceAtLeast(0L)
                if (TogetherSessionManager.activeSession.value?.isHost == true) {
                    QueueManager.currentTrack?.let { trk ->
                        TogetherSessionManager.broadcastPlaybackState(trk, controller.isPlaying, newPosition.positionMs)
                    }
                }
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                activeMediaItemId = mediaItem?.mediaId
                val metadata = mediaItem?.mediaMetadata
                val qTrack = QueueManager.currentTrack
                val metaTitle = metadata?.title?.toString()?.takeIf { it.isNotBlank() }
                val metaArtist = metadata?.artist?.toString()?.takeIf { it.isNotBlank() }
                val metaArtwork = metadata?.artworkUri?.toString()?.takeIf { it.isNotBlank() }

                if (metaTitle != null) currentTrackTitle = metaTitle else if (qTrack != null && qTrack.title.isNotBlank()) currentTrackTitle = qTrack.title
                if (metaArtist != null) currentTrackArtist = metaArtist else if (qTrack != null && qTrack.artist.isNotBlank()) currentTrackArtist = qTrack.artist
                if (metaArtwork != null) currentArtworkUri = metaArtwork else if (qTrack != null && qTrack.thumbnailUrl.isNotBlank()) currentArtworkUri = qTrack.thumbnailUrl

                qTrack?.let(TasteProfileManager::recordTrackStarted)
                totalDuration = controller.duration.coerceAtLeast(0L)
                if (SystemClock.elapsedRealtime() >= seekLockUntilMs) {
                    positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    totalDuration = controller.duration.coerceAtLeast(0L)
                }
            }
            override fun onMediaMetadataChanged(metadata: MediaMetadata) {
                metadata.title?.toString()?.takeIf { it.isNotBlank() }?.let { currentTrackTitle = it }
                metadata.artist?.toString()?.takeIf { it.isNotBlank() }?.let { currentTrackArtist = it }
                metadata.artworkUri?.toString()?.takeIf { it.isNotBlank() }?.let { currentArtworkUri = it }
                totalDuration = controller.duration.coerceAtLeast(0L)
            }
        }
        controller.addListener(listener)
        onDispose { controller.removeListener(listener) }
    }

    LaunchedEffect(controller, isPlaying, isPlayerExpanded) {
        if (isPlaying) {
            if (isPlayerExpanded) {
                while (isPlaying && isPlayerExpanded) {
                    if (SystemClock.elapsedRealtime() >= seekLockUntilMs) {
                        positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
                    }
                    val latestDur = controller.duration.coerceAtLeast(0L)
                    if (latestDur != totalDuration) totalDuration = latestDur
                    delay(50L)
                }
            } else {
                while (isPlaying && !isPlayerExpanded) {
                    if (SystemClock.elapsedRealtime() >= seekLockUntilMs) {
                        positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
                    }
                    val latestDur = controller.duration.coerceAtLeast(0L)
                    if (latestDur != totalDuration) totalDuration = latestDur
                    delay(500L)
                }
            }
        } else {
            if (android.os.SystemClock.elapsedRealtime() >= seekLockUntilMs) {
                positionState.longValue = controller.currentPosition.coerceAtLeast(0L)
            }
            val latestDur = controller.duration.coerceAtLeast(0L)
            if (latestDur != totalDuration) totalDuration = latestDur
        }
    }

    val activePlayingTrack = remember(activeMediaItemId, QueueManager.currentIndex, QueueManager.currentTrack, currentTrackTitle, currentTrackArtist, currentArtworkUri) {
        val qTrack = QueueManager.currentTrack
        val baseTrack = qTrack
            ?: QueueManager.currentQueue.firstOrNull { it.id == activeMediaItemId }
            ?: QueueManager.currentQueue.getOrNull(QueueManager.currentIndex.coerceAtLeast(0))
            ?: QueueManager.currentQueue.firstOrNull()

        if (baseTrack != null) {
            val titleStr = baseTrack.title.ifBlank { currentTrackTitle }.ifBlank { "Now Playing" }
            val artistStr = baseTrack.artist.ifBlank { currentTrackArtist }.ifBlank { "Unknown Artist" }
            val artStr = baseTrack.thumbnailUrl.ifBlank { currentArtworkUri }
            baseTrack.copy(
                id = baseTrack.id,
                title = titleStr,
                artist = artistStr,
                thumbnailUrl = artStr,
                audioUri = baseTrack.audioUri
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

    LaunchedEffect(controller, activePlayingTrack?.id) {
        val track = activePlayingTrack
        if (track == null) {
            TasteProfileManager.flush()
            return@LaunchedEffect
        }

        var previousPosition = controller.currentPosition.coerceAtLeast(0L)
        var listenedThisSession = 0L
        var furthestPosition = previousPosition
        var sessionDuration = track.durationMs
        try {
            while (true) {
                delay(1_000)
                if (controller.isPlaying && controller.currentMediaItem?.mediaId == track.id) {
                    controller.duration.takeIf { it > 0L }?.let { sessionDuration = it }
                    val current = controller.currentPosition.coerceAtLeast(0L)
                    val elapsed = current - previousPosition
                    if (elapsed in 500L..3_000L) {
                        listenedThisSession += elapsed
                        TasteProfileManager.recordListeningTime(track, elapsed)
                    }
                    furthestPosition = maxOf(furthestPosition, current)
                    previousPosition = current
                } else {
                    previousPosition = controller.currentPosition.coerceAtLeast(0L)
                }
            }
        } finally {
            TasteProfileManager.recordTrackOutcome(track, listenedThisSession, furthestPosition, sessionDuration)
            TasteProfileManager.flush()
        }
    }

    val mainHazeState = remember { HazeState() }
    val navTabs = remember {
        listOf(
            NavTab(id = "ListenNow", label = "Home", icon = Screen.ListenNow.icon),
            NavTab(id = "Explore", label = "Explore", icon = Screen.Explore.icon),
            NavTab(id = "Search", label = "Search", icon = Screen.Search.icon),
            NavTab(id = "Library", label = "Library", icon = Screen.Library.icon)
        )
    }

    val hasActiveTrack = activePlayingTrack != null || QueueManager.currentTrack != null || currentTrackTitle.isNotBlank() || isResolvingStream
    val fold = remember { FoldState() }
    val foldConnection = rememberFoldConnection(fold, hasActiveTrack && SettingsManager.isLiquidGlassPlayer)

    LaunchedEffect(hasActiveTrack, currentTab) {
        if (!hasActiveTrack) {
            fold.snapTo(0f)
        } else {
            fold.animateTo(this, 0f)
        }
    }

    CompositionLocalProvider(
        LocalAppHazeState provides mainHazeState,
        LocalAppGlassAccent provides activeDominantColors.accent
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .haze(mainHazeState)
                    .nestedScroll(foldConnection)
            ) {
                // Prevent descendants inside the .haze(mainHazeState) source from self-sampling it.
                CompositionLocalProvider(LocalAppHazeState provides null) {
                    AmbientGlassCanvas(
                        primaryColor = activeDominantColors.primary,
                        secondaryColor = activeDominantColors.secondary
                    )
                    // Tab Content Area with Smooth Physics-Based Crossfade + Subtle Slide Transitions
                    val tabList = remember { listOf(Screen.ListenNow, Screen.Explore, Screen.Search, Screen.Library) }
                    val springSpec = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)
                    val intOffsetSpringSpec = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)

                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            val isForward = tabList.indexOf(targetState) > tabList.indexOf(initialState)
                            val slideDistance = 140
                            (fadeIn(animationSpec = springSpec) +
                                    slideInHorizontally(animationSpec = intOffsetSpringSpec) { if (isForward) slideDistance else -slideDistance }) togetherWith
                                    (fadeOut(animationSpec = springSpec) +
                                            slideOutHorizontally(animationSpec = intOffsetSpringSpec) { if (isForward) -slideDistance else slideDistance })
                        },
                        label = "tab_transition"
                    ) { tab ->
                        when (tab) {
                            Screen.ListenNow -> {
                                AppleMusicHomeScreenWrapper(
                                    onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                        QueueManager.setQueue(tracks, selectedIndex)
                                        tracks.getOrNull(selectedIndex)?.let { playTrack(it) }
                                    },
                                    onAlbumSelected = { album: Album -> selectedAlbum = album },
                                    onArtistSelected = { artist: Artist -> selectedArtist = artist },
                                    onOpenSettings = { showSettingsScreen = true },
                                    hasUpdateAvailable = (availableUpdateInfo?.isUpdateAvailable == true),
                                    onOpenUpdate = {
                                        if (availableUpdateInfo?.isUpdateAvailable == true) {
                                            showUpdateDialog = true
                                        }
                                    }
                                )
                            }
                            Screen.Explore -> {
                                ExploreTabScreen(
                                    onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                        QueueManager.setQueue(tracks, selectedIndex)
                                        tracks.getOrNull(selectedIndex)?.let { playTrack(it) }
                                    },
                                    onAlbumSelected = { album: Album -> selectedAlbum = album },
                                    foldState = fold,
                                    hasActiveTrack = hasActiveTrack
                                )
                            }
                            Screen.Search -> {
                                SearchTabScreen(
                                    onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                        QueueManager.setQueue(tracks, selectedIndex)
                                        tracks.getOrNull(selectedIndex)?.let { playTrack(it) }
                                    },
                                    onAlbumSelected = { album: Album -> selectedAlbum = album },
                                    onArtistSelected = { artist: Artist -> selectedArtist = artist },
                                    foldState = fold,
                                    hasActiveTrack = hasActiveTrack
                                )
                            }
                            Screen.Recap -> {
                                RecapScreen(
                                    onDismiss = { currentTab = Screen.ListenNow },
                                    onTrackSelected = { tracks, selectedIndex ->
                                        QueueManager.setQueue(tracks, selectedIndex)
                                        tracks.getOrNull(selectedIndex)?.let { playTrack(it) }
                                    }
                                )
                            }
                            Screen.Together -> {
                                TogetherTabScreen()
                            }
                            Screen.Library -> {
                                LibraryTabScreen(
                                    onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                        QueueManager.setQueue(tracks, selectedIndex)
                                        tracks.getOrNull(selectedIndex)?.let { playTrack(it) }
                                    },
                                    onAlbumSelected = { album: Album ->
                                        selectedAlbum = album
                                    },
                                    onArtistSelected = { artist: Artist ->
                                        selectedArtist = artist
                                    }
                                )
                            }
                        }
                    }

                    // SpatialFlow Fragment Zoom-In Depth Transitions (fragment_zoom_in.xml)
                    // Artist Detail Screen Overlay
                    AnimatedContent(
                        targetState = selectedArtist,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeIn(animationSpec = tween(280))) togetherWith
                                    (scaleOut(targetScale = 0.95f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeOut(animationSpec = tween(220)))
                        },
                        label = "artist_transition"
                    ) { artistObj ->
                        if (artistObj != null) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.background
                            ) {
                                ArtistDetailScreen(
                                    artist = artistObj,
                                    onBack = { selectedArtist = null },
                                    onTrackSelected = { tracks: List<Track>, selectedIndex: Int ->
                                        QueueManager.setQueue(tracks, selectedIndex)
                                        tracks.getOrNull(selectedIndex)?.let { playTrack(it) }
                                    },
                                    onAlbumSelected = { album: Album ->
                                        albumParentArtist = artistObj
                                        selectedAlbum = album
                                        selectedArtist = null
                                    },
                                    onArtistSelected = { newArtist: Artist ->
                                        selectedArtist = newArtist
                                    }
                                )
                            }
                        }
                    }

                    // Album Detail Screen Overlay
                    AnimatedContent(
                        targetState = selectedAlbum,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeIn(animationSpec = tween(280))) togetherWith
                                    (scaleOut(targetScale = 0.95f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeOut(animationSpec = tween(220)))
                        },
                        label = "album_transition"
                    ) { albumObj ->
                        if (albumObj != null) {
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
                                        tracks.getOrNull(selectedIndex)?.let { playTrack(it) }
                                    }
                                )
                            }
                        }
                    }

                    // Settings Screen Overlay
                    AnimatedContent(
                        targetState = showSettingsScreen,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeIn(animationSpec = tween(280))) togetherWith
                                    (scaleOut(targetScale = 0.95f, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)) + fadeOut(animationSpec = tween(220)))
                        },
                        label = "settings_transition"
                    ) { isVisible ->
                        if (isVisible) {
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
            }

            // Floating Glass Tab Bar: folds into a compact Home/Search capsule on scroll,
            // and follows the player sheet drag (slides down + fades) instead of running on a timer.
            val barHidePx = with(LocalDensity.current) { 120.dp.toPx() }

            AnimatedVisibility(
                visible = !showSettingsScreen,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = TabBarHorizontalInset, vertical = TabBarVerticalInset)
                    .graphicsLayer {
                        val p = playerSheetState.progress.value
                        translationY = p * barHidePx
                        alpha = 1f - p
                    }
            ) {
                FoldingTabBar(
                    tabs = navTabs,
                    selectedId = when (currentTab) {
                        Screen.ListenNow -> "ListenNow"
                        Screen.Explore -> "Explore"
                        Screen.Search -> "Search"
                        Screen.Library -> "Library"
                        else -> "ListenNow"
                    },
                    haze = mainHazeState,
                    accent = Color(0xFFFA233B),
                    fold = { fold.fraction },
                    onUnfold = { fold.animateTo(coroutineScope, 0f) },
                    glassEnabled = SettingsManager.isLiquidGlassPlayer,
                    onSelect = { navTab ->
                        val screen = when (navTab.id) {
                            "ListenNow" -> Screen.ListenNow
                            "Explore" -> Screen.Explore
                            "Search" -> Screen.Search
                            "Library" -> Screen.Library
                            else -> Screen.ListenNow
                        }
                        currentTab = screen
                        selectedAlbum = null
                        selectedArtist = null
                    }
                )
            }

            // Single-Progress GPU Shared Artwork Expandable Player Sheet
            if (hasActiveTrack && !showSettingsScreen) {
                ExpandablePlayer(
                    state = playerSheetState,
                    track = activePlayingTrack,
                    isPlaying = isPlaying,
                    isBuffering = isResolvingStream,
                    currentPositionMs = 0L,
                    positionProvider = positionProvider,
                    durationMs = totalDuration,
                    onPlayPause = { if (isPlaying) controller.pause() else controller.play() },
                    onNext = { val next = QueueManager.moveToNext(); if (next != null) playTrack(next) },
                    onPrevious = {
                        if (controller.currentPosition > 3_000L) {
                            controller.seekTo(0L)
                            positionState.longValue = 0L
                        } else {
                            val prev = QueueManager.moveToPrevious()
                            if (prev != null) playTrack(prev) else {
                                controller.seekTo(0L)
                                positionState.longValue = 0L
                            }
                        }
                    },
                    onSeekTo = onSeekTo,
                    onTrackSelected = { track -> playTrack(track) },
                    onArtistSelected = { artist ->
                        coroutineScope.launch { playerSheetState.collapse() }
                        selectedArtist = artist
                    },
                    onHomeClick = {
                        coroutineScope.launch { playerSheetState.collapse() }
                        currentTab = Screen.ListenNow
                        selectedAlbum = null
                        selectedArtist = null
                    },
                    onSearchClick = {
                        coroutineScope.launch { playerSheetState.collapse() }
                        currentTab = Screen.Search
                        selectedAlbum = null
                        selectedArtist = null
                    },
                    onOpenEqualizer = { showEqualizerSheet = true },
                    bottomBarHeight = TabBarContainerHeight,
                    haze = mainHazeState,
                    foldState = fold
                )
            }

            if (showEqualizerSheet) {
                EqBottomSheet(
                    onDismiss = { showEqualizerSheet = false },
                    recentTracks = RecentlyPlayedManager.recentlyPlayedTracks
                )
            }

            if (showUpdateDialog && availableUpdateInfo != null) {
                AppUpdateDialog(
                    updateInfo = availableUpdateInfo!!,
                    onDismiss = { showUpdateDialog = false }
                )
            }
        }
    }
}

private fun getLocalTrackFile(context: Context, track: Track): File? {
    val sanitizedTitle = track.title.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
    val sanitizedArtist = track.artist.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
    val possibleNames = listOf(
        "$sanitizedTitle - $sanitizedArtist.mp3",
        "$sanitizedTitle.mp3",
        "${track.title} - ${track.artist}.mp3".replace(Regex("[\\\\/:*?\"<>|]"), "")
    )

    val appLyraDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Lyra")
    for (name in possibleNames) {
        val f = File(appLyraDir, name)
        if (f.exists() && f.length() > 0) return f
    }

    val publicLyraDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Lyra")
    for (name in possibleNames) {
        val f = File(publicLyraDir, name)
        if (f.exists() && f.length() > 0) return f
    }

    val internalDir = File(context.filesDir, "downloads")
    for (name in possibleNames) {
        val f = File(internalDir, name)
        if (f.exists() && f.length() > 0) return f
    }

    return null
}
