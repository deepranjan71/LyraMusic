package com.deep.musicplayer.ui.applemusic

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.request.ImageRequest
import com.deep.musicplayer.ui.applemusic.AmoledBlack
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.DownloadedSongsManager
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.downloadTrackToDevice
import com.deep.musicplayer.ui.components.statusBarDissolve
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

@Composable
fun AlbumScreen(
    album: AlbumUi,
    inLibrary: Boolean,
    nowPlayingId: String?,
    isPlaying: Boolean,
    haze: HazeState,
    accent: Color,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onShuffle: () -> Unit,
    onToggleLibrary: () -> Unit,
    onTrackClick: (AppleTrack) -> Unit,
    onArtistClick: () -> Unit = {},
    onLyricMix: (() -> Unit)? = null,
    isLyricMixBuilding: Boolean = false,
    onBestPartAutomix: (() -> Unit)? = null,
    isBestPartAutomixActive: Boolean = false,
    bottomInset: Dp = 180.dp,
) {
    val context = LocalContext.current
    val songMenuState = rememberSongMenuState()
    val playlistMenuState = rememberPlaylistMenuState()
    val listState = rememberLazyListState()
    val scrollOffset by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f
        }
    }
    val albumIsPlaying = isPlaying && album.tracks.any { it.id == nowPlayingId }

    val backdropRequest = remember(album.art) {
        ImageRequest.Builder(context)
            .data(album.art)
            .size(64)
            .crossfade(250)
            .build()
    }

    Box(Modifier.fillMaxSize().background(AmoledBlack)) {
        // 1. Lightweight Blurred Ambient Header Glow (16x faster GPU blur)
        AsyncImage(
            model = backdropRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.60f)
                .blur(48.dp)
                .alpha(0.55f)
        )

        // 2. Seamless Dissolve to Pure #000000 AMOLED Black
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color.Black.copy(alpha = 0.15f),
                            0.38f to Color.Black.copy(alpha = 0.65f),
                            0.60f to AmoledBlack,
                            1.00f to AmoledBlack
                        )
                    )
                )
        )

        // 2. Main Seamless Content Container
        Box(
            Modifier
                .fillMaxSize()
                .haze(haze)
        ) {
            val isHeroScrolledPast by remember {
                derivedStateOf {
                    listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 500
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarDissolve(enabled = isHeroScrolledPast),
                contentPadding = PaddingValues(top = 0.dp, bottom = bottomInset)
            ) {

                item {
                    Box(Modifier.fillMaxWidth()) {
                        HeroImage(album.art, aspectRatio = 1f, parallax = { scrollOffset })
                        Column(
                            Modifier.align(Alignment.BottomCenter),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CenteredTitle(album.title)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                Modifier.bouncyClick(onArtistClick),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = album.artistAvatar,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp).clip(CircleShape).background(Color.White.copy(0.15f)),
                                    contentScale = ContentScale.Crop,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(album.artist, color = Color.White.copy(0.85f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(album.meta, color = Color.White.copy(0.55f), fontSize = 13.sp)
                        }
                    }
                }

                item {
                    ActionRow(
                        isPlaying = albumIsPlaying,
                        seed = album.seed,
                        secondaryIcon = if (inLibrary) Icons.Rounded.Check else Icons.Rounded.Add,
                        secondaryDescription = if (inLibrary) "In library" else "Add to library",
                        onPlayPause = onPlayPause,
                        onShuffle = onShuffle,
                        onSecondary = onToggleLibrary,
                        onLyricMix = onLyricMix,
                        isLyricMixBuilding = isLyricMixBuilding,
                        onBestPartAutomix = onBestPartAutomix,
                        isBestPartAutomixActive = isBestPartAutomixActive,
                    )
                }

                itemsIndexed(album.tracks, key = { _, t -> t.id }) { i, track ->
                    AlbumTrackRow(
                        index = i + 1,
                        track = track,
                        isCurrent = track.id == nowPlayingId,
                        isPlaying = isPlaying,
                        accent = accent,
                        onClick = { onTrackClick(track) },
                        onMore = { songMenuState.show(track.toTrack()) },
                        showThumbnail = true,
                        fallbackArt = album.art,
                        showDivider = i != album.tracks.lastIndex,
                    )
                }

                item {
                    Text(
                        album.footer, color = Color.White.copy(0.5f), fontSize = 12.sp,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                    )
                }
            }
        }

        DetailTopBar(haze, onBack = onBack, onMore = { playlistMenuState.show() })

        PlaylistMenuHost(
            state = playlistMenuState,
            title = album.title,
            artist = album.artist,
            tracks = album.tracks.map { it.toTrack() }
        )

        SongMenuHost(
            state = songMenuState,
            actions = SongMenuActions(
                onPlayNext = { trk ->
                    QueueManager.addNext(trk)
                    Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
                },
                onPlayLast = { trk ->
                    QueueManager.addTrack(trk)
                    Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
                },
                onAddToLibrary = { trk ->
                    LikedSongsManager.toggleLike(trk)
                    Toast.makeText(context, "Added to Library", Toast.LENGTH_SHORT).show()
                },
                onToggleFavorite = { trk ->
                    LikedSongsManager.toggleLike(trk)
                    val isFav = LikedSongsManager.isLiked(trk)
                    Toast.makeText(context, if (isFav) "Added to Favorites" else "Removed from Favorites", Toast.LENGTH_SHORT).show()
                },
                onToggleDownload = { trk ->
                    if (DownloadedSongsManager.isDownloaded(trk)) {
                        Toast.makeText(context, "Song already downloaded", Toast.LENGTH_SHORT).show()
                    } else {
                        downloadTrackToDevice(context, trk)
                        Toast.makeText(context, "Downloading ${trk.title}...", Toast.LENGTH_SHORT).show()
                    }
                },
                onShare = { trk -> shareTrack(context, trk) }
            ),
            contextFor = { trk ->
                SongMenuContext(
                    inLibrary = LikedSongsManager.isLiked(trk),
                    isFavorite = LikedSongsManager.isLiked(trk),
                    isDownloaded = DownloadedSongsManager.isDownloaded(trk)
                )
            }
        )
    }
}
