package com.deep.musicplayer.ui.applemusic

import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import coil.request.ImageRequest
import com.deep.musicplayer.ui.applemusic.AmoledBlack
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.DownloadedSongsManager
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.downloadTrackToDevice
import com.deep.musicplayer.ui.components.statusBarDissolve
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

@Composable
fun ArtistScreen(
    artist: ArtistUi,
    albums: List<Album> = emptyList(),
    nowPlayingId: String?,
    isPlaying: Boolean,
    haze: HazeState,
    accent: Color,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onShuffle: () -> Unit,
    onToggleFollow: () -> Unit,
    onTrackClick: (AppleTrack) -> Unit,
    onAlbumClick: (Album) -> Unit = {},
    onArtistClick: (Artist) -> Unit = {},
    bottomInset: Dp = 180.dp,
) {
    val context = LocalContext.current
    val songMenuState = rememberSongMenuState()
    val listState = rememberLazyListState()
    val scrollOffset by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else 0f
        }
    }



    val backdropRequest = remember(artist.photo) {
        ImageRequest.Builder(context)
            .data(artist.photo)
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

        // 2. Main Content Container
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

                // Hero Header Area
                item {
                    Box(Modifier.fillMaxWidth()) {
                        HeroImage(artist.photo, aspectRatio = 0.88f, parallax = { scrollOffset })
                        Column(
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CenteredTitle(artist.name)
                            Spacer(Modifier.height(2.dp))
                            Text(artist.monthlyListeners, color = Color.White.copy(0.6f), fontSize = 13.sp)
                        }
                    }
                }

                // Action Buttons Row (Shuffle, Play, Follow/Star)
                item {
                    ActionRow(
                        isPlaying = isPlaying,
                        seed = artist.seed,
                        secondaryIcon = if (artist.following) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        secondaryDescription = if (artist.following) "Following" else "Follow",
                        onPlayPause = onPlayPause,
                        onShuffle = onShuffle,
                        onSecondary = onToggleFollow,
                    )
                }

                // Recent Album Highlighted Card Tile (Above Top Songs)
                if (artist.recentAlbum != null) {
                    item {
                        RecentAlbumTile(
                            album = artist.recentAlbum,
                            latestTrack = artist.latestRelease,
                            artistName = artist.name,
                            onClick = {
                                val targetAlbum = artist.recentAlbum
                                if (targetAlbum != null) {
                                    onAlbumClick(targetAlbum)
                                }
                            },
                            onAdd = {
                                val targetAlbum = artist.recentAlbum
                                if (targetAlbum != null) {
                                    Toast.makeText(context, "Added ${targetAlbum.title} to Library", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }

                // Top Songs Section ("Top songs")
                if (artist.popular.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Top songs")
                    }

                    itemsIndexed(artist.popular.take(10), key = { _, t -> t.id }) { i, track ->
                        ArtistTrackRow(
                            index = i + 1,
                            track = track,
                            isCurrent = track.id == nowPlayingId,
                            isPlaying = isPlaying,
                            accent = accent,
                            onClick = { onTrackClick(track) },
                            onMore = { songMenuState.show(track.toTrack()) },
                            showDivider = i != artist.popular.take(10).lastIndex,
                        )
                    }
                }

                // Albums Section ("Albums")
                val displayAlbums = artist.albums.ifEmpty { albums }
                if (displayAlbums.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Albums", onShowAll = {})
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(displayAlbums) { album ->
                                AlbumRowCard(
                                    title = album.title,
                                    subtitle = "Album • ${album.year.ifBlank { "2026" }}",
                                    coverUrl = album.coverUrl,
                                    onClick = { onAlbumClick(album) }
                                )
                            }
                        }
                    }
                }

                // Singles & EPs Section ("Singles & EPs")
                if (artist.singles.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Singles & EPs", onShowAll = {})
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(artist.singles) { single ->
                                AlbumRowCard(
                                    title = single.title,
                                    subtitle = "Single • ${single.year.ifBlank { "2026" }}",
                                    coverUrl = single.coverUrl,
                                    onClick = { onAlbumClick(single) }
                                )
                            }
                        }
                    }
                }

                // From your library Section ("From your library")
                if (artist.fromLibrary.isNotEmpty()) {
                    item {
                        SectionHeader(title = "From your library")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(artist.fromLibrary) { libAlbum ->
                                AlbumRowCard(
                                    title = libAlbum.title,
                                    subtitle = libAlbum.year,
                                    coverUrl = libAlbum.coverUrl,
                                    onClick = { onAlbumClick(libAlbum) }
                                )
                            }
                        }
                    }
                }

                // Featured On Section ("Featured on")
                if (artist.featuredOn.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Featured on", onShowAll = {})
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(artist.featuredOn) { featured ->
                                AlbumRowCard(
                                    title = featured.title,
                                    subtitle = "Playlist • YouTube Music",
                                    coverUrl = featured.coverUrl,
                                    onClick = { onAlbumClick(featured) }
                                )
                            }
                        }
                    }
                }

                // Playlists by Artist Section ("Playlists by [Artist Name]")
                if (artist.artistPlaylists.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Playlists by ${artist.name}", onShowAll = {})
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(artist.artistPlaylists) { playlist ->
                                AlbumRowCard(
                                    title = playlist.title,
                                    subtitle = "Playlist • ${artist.name}",
                                    coverUrl = playlist.coverUrl,
                                    onClick = { onAlbumClick(playlist) }
                                )
                            }
                        }
                    }
                }

                // Fans Might Also Like Section ("Fans might also like")
                if (artist.similarArtists.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Fans might also like", onShowAll = {})
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(artist.similarArtists) { similar ->
                                SimilarArtistCard(
                                    artist = similar,
                                    onClick = { onArtistClick(similar) }
                                )
                            }
                        }
                    }
                }

                // About Artist Bio Section ("About [Artist Name]")
                if (artist.bio.isNotBlank()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 24.dp)
                        ) {
                            Text(
                                text = "About ${artist.name}",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = artist.bio,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        DetailTopBar(
            haze = haze,
            onBack = onBack,
            onShare = { shareArtist(context, artist.name) },
            onProfile = {}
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



@Composable
fun SectionHeader(
    title: String,
    onShowAll: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        if (onShowAll != null) {
            Text(
                text = "Show all",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { onShowAll() }
            )
        }
    }
}

@Composable
fun AlbumRowCard(
    title: String,
    subtitle: String,
    coverUrl: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(140.dp)
            .clickable { onClick() }
    ) {
        AsyncImage(
            model = coverUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(140.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.1f))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            color = Color.White.copy(alpha = 0.60f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SimilarArtistCard(
    artist: Artist,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(120.dp)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AsyncImage(
            model = artist.imageUrl,
            contentDescription = artist.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.1f))
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = artist.name,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Artist",
            color = Color.White.copy(alpha = 0.60f),
            fontSize = 12.sp
        )
    }
}

private fun shareArtist(context: Context, artistName: String) {
    val sendIntent: Intent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, "Listen to $artistName on Lyra Music")
        type = "text/plain"
    }
    context.startActivity(Intent.createChooser(sendIntent, null))
}
