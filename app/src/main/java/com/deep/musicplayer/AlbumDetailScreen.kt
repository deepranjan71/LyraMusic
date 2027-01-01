package com.deep.musicplayer

import android.util.Log
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.deep.musicplayer.automix.AutomixEngine
import com.deep.musicplayer.automix.LyricLinkStore
import com.deep.musicplayer.automix.LyricMixBuilder
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import com.deep.musicplayer.ui.applemusic.AlbumScreen
import com.deep.musicplayer.ui.applemusic.AlbumUi
import com.deep.musicplayer.ui.applemusic.AppleTrack
import com.deep.musicplayer.ui.applemusic.LyricMixRow
import com.deep.musicplayer.ui.applemusic.LyricMixState
import com.deep.musicplayer.automix.BestPartAutomixManager
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import dev.chrisbanes.haze.HazeState

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AlbumDetailScreen(
    album: Album,
    onBack: () -> Unit,
    onTrackSelected: (List<Track>, Int) -> Unit,
    sharedScope: SharedTransitionScope? = null,
    animScope: AnimatedVisibilityScope? = null,
) {
    val context = LocalContext.current
    val artworkRepo = remember { ArtworkRepository.getInstance(context) }

    val cachedTracks = remember(album.id) { AlbumCache.getTracks(album.id) ?: album.tracks }
    var displayAlbum by remember(album.id) { mutableStateOf(album) }
    var albumTracks by remember(album.id) { mutableStateOf(cachedTracks) }
    var isTracksLoading by remember(album.id) { mutableStateOf(cachedTracks.isEmpty()) }

    val albumArtState by rememberAlbumArt(artworkRepo, displayAlbum.artist, displayAlbum.title, fallbackUrl = displayAlbum.coverUrl)
    val coverUrl = albumArtState?.url ?: displayAlbum.coverUrl

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = coverUrl,
        defaultColors = DominantColors(primary = Color(0xFF1E293B), accent = Color(0xFF1ED760))
    )

    LaunchedEffect(album.id) {
        if (album.tracks.isNotEmpty()) {
            displayAlbum = album
            albumTracks = album.tracks
            AlbumCache.putTracks(album.id, album.tracks)
            isTracksLoading = false
        } else {
            val cached = AlbumCache.getTracks(album.id)
            if (!cached.isNullOrEmpty()) {
                albumTracks = cached
                isTracksLoading = false
            } else {
                isTracksLoading = true
                try {
                    val tracks = if (album.id.startsWith("spotify_")) {
                        runCatching { SpotifyRepository.getPlaylistTracks(album.id) }.getOrDefault(emptyList())
                    } else {
                        val cleanId = album.id.removePrefix("yt_pl_").removePrefix("yt_")
                        coroutineScope {
                            val d1 = async(Dispatchers.IO) { runCatching { InnerTubeEngine.getPlaylistTracks(cleanId) }.getOrDefault(emptyList()) }
                            val d2 = async(Dispatchers.IO) { runCatching { MusicRepository.getAlbumDetails(album.id) }.getOrDefault(emptyList()) }
                            val d3 = async(Dispatchers.IO) { runCatching { YouTubeRepository.getPlaylistTracks(cleanId) }.getOrDefault(emptyList()) }
                            val t1 = d1.await()
                            if (t1.isNotEmpty()) t1 else {
                                val t2 = d2.await()
                                if (t2.isNotEmpty()) t2 else d3.await()
                            }
                        }
                    }
                    if (tracks.isNotEmpty()) {
                        albumTracks = tracks
                        AlbumCache.putTracks(album.id, tracks)
                    }
                } catch (e: Exception) {
                    Log.e("AlbumDetailScreen", "Error loading album tracks for ${album.id}", e)
                } finally {
                    isTracksLoading = false
                }
            }
        }
    }

    LaunchedEffect(albumTracks) {
        if (albumTracks.isNotEmpty()) {
            SpotifyCanvasVault.prefetchTracks(context, albumTracks)
        }
    }

    var mixState by remember(album.id) { mutableStateOf<LyricMixState>(LyricMixState.Idle) }
    var mixOrder by remember(album.id) { mutableStateOf<List<Track>?>(null) }
    var automixWasOn by remember(album.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (isTracksLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            LyraWaveformLoading(maxHeight = 36.dp)
        }
    } else {
        val shownTracks = mixOrder ?: albumTracks
        val appleTracks = remember(shownTracks) {
            shownTracks.map { trk ->
                AppleTrack(
                    id = trk.id,
                    title = trk.title,
                    artist = trk.artist,
                    art = trk.thumbnailUrl,
                    explicit = false,
                    plays = null,
                    saved = LikedSongsManager.isLiked(trk)
                )
            }
        }

        val albumUi = AlbumUi(
            title = displayAlbum.title,
            artist = displayAlbum.artist,
            artistAvatar = coverUrl,
            meta = "${displayAlbum.year} • ${shownTracks.size} songs",
            art = coverUrl,
            seed = dominantColors.primary,
            tracks = appleTracks,
            footer = "℗ ${displayAlbum.year} Lyra Music Records"
        )

        val hazeState = remember { HazeState() }
        val inLibrary = LikedAlbumsManager.isLiked(displayAlbum)

        AlbumScreen(
            album = albumUi,
            inLibrary = inLibrary,
            nowPlayingId = QueueManager.currentTrack?.id,
            isPlaying = true,
            haze = hazeState,
            accent = dominantColors.accent,
            onBack = onBack,
            onPlayPause = {
                if (shownTracks.isNotEmpty()) onTrackSelected(shownTracks, 0)
            },
            onShuffle = {
                // shuffle breaks the word chain, so turn the mix off
                LyricLinkStore.clear(); mixOrder = null
                if (!automixWasOn) SettingsManager.isAutomixEnabled = false
                mixState = LyricMixState.Idle
                if (albumTracks.isNotEmpty()) onTrackSelected(albumTracks.shuffled(), 0)
            },
            onToggleLibrary = { LikedAlbumsManager.toggleLike(displayAlbum) },
            onTrackClick = { appleTrack ->
                val foundIndex = shownTracks.indexOfFirst { it.id == appleTrack.id }
                if (foundIndex != -1) onTrackSelected(shownTracks, foundIndex)
            },
            onBestPartAutomix = if (shownTracks.size >= 2) {
                {
                    if (BestPartAutomixManager.isBestPartAutomixActive) {
                        BestPartAutomixManager.stopBestPartAutomix()
                    } else {
                        BestPartAutomixManager.startBestPartAutomix(shownTracks, 0, onTrackSelected)
                    }
                }
            } else null,
            isBestPartAutomixActive = BestPartAutomixManager.isBestPartAutomixActive,
        )
    }
}
