package com.deep.musicplayer.tv

import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.deep.musicplayer.Album
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaybackService
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.deep.musicplayer.tv.ui.*
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay

@UnstableApi
class TvMainActivity : ComponentActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController by mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sessionToken = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture = future

        future.addListener({
            try {
                mediaController = future.get()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, MoreExecutors.directExecutor())

        setContent {
            val controller = mediaController
            if (controller != null) {
                TvMusicRoot(controller = controller)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SpotifyTvColors.Background)
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        mediaController?.let { controller ->
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY,
                KeyEvent.KEYCODE_MEDIA_PAUSE,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                KeyEvent.KEYCODE_HEADSETHOOK -> {
                    if (controller.isPlaying) controller.pause() else controller.play()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    controller.seekToNext()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    controller.seekToPrevious()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    controller.seekTo((controller.currentPosition + 10_000L).coerceAtMost(controller.duration))
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    controller.seekTo((controller.currentPosition - 10_000L).coerceAtLeast(0L))
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        super.onDestroy()
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}

@UnstableApi
@Composable
fun TvMusicRoot(controller: MediaController) {
    var selectedTab by remember { mutableStateOf(TvTab.HOME) }
    var selectedAlbum by remember { mutableStateOf<Album?>(null) }

    // Explicit Track Holder to bypass controller async metadata lag
    var activeTrack by remember { mutableStateOf<Track?>(null) }

    var isPlaying by remember { mutableStateOf(controller.isPlaying) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var totalDuration by remember { mutableLongStateOf(0L) }

    BackHandler(enabled = selectedAlbum != null || selectedTab != TvTab.HOME) {
        if (selectedAlbum != null) selectedAlbum = null else selectedTab = TvTab.HOME
    }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(state: Int) {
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
            delay(1000)
        }
    }

    fun playTrack(track: Track) {
        activeTrack = track

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setArtworkUri(Uri.parse(track.thumbnailUrl))
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id)
            .setMediaMetadata(metadata)
            .build()

        QueueManager.setQueue(listOf(track), 0, "TV Playback")
        controller.stop()
        controller.setMediaItem(mediaItem)
        controller.prepare()
        controller.play()
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        val target = tracks.getOrElse(startIndex) { tracks.first() }
        activeTrack = target

        val metadata = MediaMetadata.Builder()
            .setTitle(target.title)
            .setArtist(target.artist)
            .setArtworkUri(Uri.parse(target.thumbnailUrl))
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(target.id)
            .setMediaMetadata(metadata)
            .build()

        QueueManager.setQueue(tracks, startIndex, "TV Playback")
        controller.stop()
        controller.setMediaItem(mediaItem)
        controller.prepare()
        controller.play()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SpotifyTvColors.Background)
    ) {
        // Universal Top Navigation Bar (Spotify TV Header across Home, Player, Album, Search & Library)
        TvTopNavBar(
            selectedTab = selectedTab,
            activeTrack = activeTrack,
            currentContextTitle = selectedAlbum?.title ?: "Liked Songs",
            onTabSelected = { tab ->
                selectedAlbum = null
                selectedTab = tab
            },
            onOpenPlayer = { selectedTab = TvTab.NOW_PLAYING },
            onBackFromPlayer = {
                if (selectedAlbum != null) {
                    // Return to active album view
                } else {
                    selectedTab = TvTab.HOME
                }
            }
        )

        // Main Viewport Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (selectedAlbum != null) {
                TvAlbumDetailScreen(
                    album = selectedAlbum!!,
                    onTrackSelected = { tracks, idx -> playQueue(tracks, idx) },
                    onBack = { selectedAlbum = null }
                )
            } else {
                when (selectedTab) {
                    TvTab.HOME -> {
                        TvHomeScreen(
                            onTrackSelected = { playTrack(it) },
                            onPlaylistSelected = { tile ->
                                selectedAlbum = Album(
                                    id = tile.browseId,
                                    title = tile.title,
                                    artist = tile.subtitle.ifBlank { "Playlist" },
                                    coverUrl = tile.thumbnailUrl
                                )
                            },
                            onOpenLikedSongs = {
                                selectedAlbum = Album(
                                    id = "LIKED_SONGS",
                                    title = "Liked Songs",
                                    artist = InnerTubeCookieManager.userName ?: "Deep Ranjan",
                                    coverUrl = "",
                                    tracks = LikedSongsManager.likedTracks.value
                                )
                            }
                        )
                    }
                    TvTab.SEARCH -> TvSearchScreen(onTrackSelected = { playTrack(it) })
                    TvTab.LIBRARY -> TvLibraryScreen(
                        onTrackSelected = { playTrack(it) },
                        onPlaylistSelected = { alb -> selectedAlbum = alb }
                    )
                    TvTab.SETTINGS -> TvSettingsScreen()
                    TvTab.NOW_PLAYING -> {
                        TvPlayerScreen(
                            currentTrack = activeTrack,
                            isPlaying = isPlaying,
                            currentPositionMs = currentPosition,
                            totalDurationMs = totalDuration,
                            onPlayPause = {
                                if (controller.isPlaying) controller.pause() else controller.play()
                            },
                            onNext = { controller.seekToNext() },
                            onPrevious = { controller.seekToPrevious() },
                            onSeekTo = {
                                controller.seekTo(it)
                                currentPosition = it
                            },
                            onSelectQueueIndex = { idx ->
                                val target = QueueManager.currentQueue.getOrNull(idx)
                                if (target != null) {
                                    playQueue(QueueManager.currentQueue, idx)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
