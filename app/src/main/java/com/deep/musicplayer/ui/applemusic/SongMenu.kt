package com.deep.musicplayer.ui.applemusic

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.ArtistRadioQueue
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.DownloadedSongsManager
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaybackQualityManager
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.SleepTimerManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.downloadTrackToDevice
import com.deep.musicplayer.ui.components.HeldItem
import com.deep.musicplayer.ui.components.LongPressOrigin
import com.deep.musicplayer.ui.lyrics.LyricAdjustBottomSheet

data class SongMenuContext(
    val inLibrary: Boolean = false,
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false,
    val hasAlbum: Boolean = true,
    val hasArtist: Boolean = true,
    val playlistName: String? = null,
    val showRecommendationFeedback: Boolean = false,
)

object MusicNavigator {
    var onOpenAlbum: ((Album) -> Unit)? = null
    var onOpenArtist: ((Artist) -> Unit)? = null
    var onOpenTogether: (() -> Unit)? = null
}

val defaultOnGoToAlbum: (Track) -> Unit = { trk ->
    val album = Album(
        id = "album_${trk.id}",
        title = trk.title,
        artist = trk.artist,
        coverUrl = trk.thumbnailUrl,
        year = "2026",
        tracks = listOf(trk)
    )
    MusicNavigator.onOpenAlbum?.invoke(album)
}

val defaultOnGoToArtist: (Track) -> Unit = { trk ->
    val artist = Artist(
        id = "artist_${trk.artist.lowercase()}",
        name = trk.artist,
        imageUrl = trk.thumbnailUrl
    )
    MusicNavigator.onOpenArtist?.invoke(artist)
}

data class SongMenuActions(
    val onPlayNext: (Track) -> Unit = {},
    val onPlayLast: (Track) -> Unit = {},
    val onAddToLibrary: (Track) -> Unit = {},
    val onAddToPlaylist: (Track) -> Unit = {},
    val onToggleFavorite: (Track) -> Unit = {},
    val onToggleDownload: (Track) -> Unit = {},
    val onGoToAlbum: (Track) -> Unit = defaultOnGoToAlbum,
    val onGoToArtist: (Track) -> Unit = defaultOnGoToArtist,
    val onEqualizer: (Track) -> Unit = {},
    val onStartStation: (Track) -> Unit = {},
    val onViewCredits: (Track) -> Unit = {},
    val onSpeedPitch: (Track) -> Unit = {},
    val onShare: (Track) -> Unit = {},
    val onSuggestLess: (Track) -> Unit = {},
    val onHideArtist: (Track) -> Unit = {},
    val onRemoveFromPlaylist: (Track) -> Unit = {},
    val onDeleteFromLibrary: (Track) -> Unit = {},
    val onPlayBestPart: (Track) -> Unit = {},
)

@Stable
class SongMenuState {
    var track by mutableStateOf<Track?>(null)
        private set
    fun show(t: Track) { track = t }
    fun dismiss() { track = null }
}

@Composable
fun rememberSongMenuState() = remember { SongMenuState() }

/**
 * Universal One-Sided Glass Blur Context Menu.
 * Docks as a frosted glass floating card on the right side of the screen,
 * matching the user's design layout with 100% interactive options.
 */
@Composable
fun SongMenuHost(
    state: SongMenuState,
    actions: SongMenuActions,
    onDismiss: () -> Unit = {},
    contextFor: (Track) -> SongMenuContext = { SongMenuContext() },
) {
    val track = state.track ?: return
    val ctx = remember(track.id) { contextFor(track) }
    val heldItem = remember(track.id) { LongPressOrigin.consume() }

    fun runAction(action: (Track) -> Unit) {
        state.dismiss()
        onDismiss()
        action(track)
    }

    AppleMusicContextMenuPopover(
        track = track,
        heldItem = heldItem,
        ctx = ctx,
        actions = actions,
        onDismiss = {
            state.dismiss()
            onDismiss()
        },
        runAction = ::runAction
    )
}

@Composable
fun AppleMusicContextMenuPopover(
    track: Track,
    heldItem: HeldItem?,
    ctx: SongMenuContext,
    actions: SongMenuActions,
    onDismiss: () -> Unit,
    runAction: ((Track) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var isVisible by remember { mutableStateOf(false) }

    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showSongInfoDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showLyricsOffsetSheet by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }
    var lyricsOffsetMs by remember { mutableLongStateOf(0L) }

    val userPlaylists = PlaylistManager.playlists.value
    val isLiked = LikedSongsManager.isLiked(track)
    val isDownloaded = DownloadedSongsManager.isDownloaded(track)

    val translationX by animateFloatAsState(
        targetValue = if (isVisible) 0f else 180f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 340f),
        label = "menuSlide"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(180),
        label = "menuAlpha"
    )

    LaunchedEffect(Unit) {
        isVisible = true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.CenterEnd
        ) {
            // One-Sided Glass Card Docked on the Right
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF1D1D21).copy(alpha = 0.94f),
                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.18f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .width(310.dp)
                    .padding(end = 16.dp, top = 32.dp, bottom = 32.dp)
                    .graphicsLayer {
                        this.translationX = translationX
                        this.alpha = alpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {} // Intercept click inside card
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp)
                ) {
                    // 1. Top Action Grid: Like | Dislike | Share
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MenuTopActionButton(
                            icon = if (isLiked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            label = "Like",
                            tint = if (isLiked) Color(0xFFFFCC00) else Color.White
                        ) {
                            runAction { trk ->
                                LikedSongsManager.toggleLike(trk)
                                Toast.makeText(context, if (!isLiked) "Added to Favorites" else "Removed from Favorites", Toast.LENGTH_SHORT).show()
                            }
                        }

                        MenuTopActionButton(
                            icon = Icons.Default.HeartBroken,
                            label = "Dislike",
                            tint = Color.White
                        ) {
                            runAction { trk ->
                                if (LikedSongsManager.isLiked(trk)) {
                                    LikedSongsManager.toggleLike(trk)
                                    Toast.makeText(context, "Removed from Library", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Song disliked", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        MenuTopActionButton(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            tint = Color.White
                        ) {
                            runAction { trk -> shareTrack(context, trk) }
                        }
                    }

                    // 3. Playlists & Queue Controls
                    SideMenuItemRow(
                        label = "Add to playlist",
                        icon = Icons.Rounded.PlaylistAdd
                    ) {
                        showPlaylistDialog = true
                    }

                    if (ctx.showRecommendationFeedback) {
                        SideMenuItemRow(
                            label = "Not for me",
                            icon = Icons.Default.HeartBroken
                        ) {
                            runAction(actions.onSuggestLess)
                        }

                        SideMenuItemRow(
                            label = "Hide ${track.artist}",
                            icon = Icons.Rounded.VisibilityOff
                        ) {
                            runAction(actions.onHideArtist)
                        }
                    }

                    SideMenuSeparator()

                    SideMenuItemRow(
                        label = "Start radio",
                        icon = Icons.Rounded.RssFeed
                    ) {
                        runAction { trk ->
                            val radioQueue = ArtistRadioQueue(artistName = trk.artist, initialTrack = trk)
                            QueueManager.setQueue(radioQueue)
                            Toast.makeText(context, "Started ${trk.artist} Radio", Toast.LENGTH_SHORT).show()
                        }
                    }

                    SideMenuItemRow(
                        label = "Play Best Part",
                        icon = Icons.Rounded.Stars
                    ) {
                        runAction { trk ->
                            val bestMs = BestPartCalculator.calculateBestPartMs(trk)
                            Toast.makeText(context, "Jumping to Best Part (${bestMs / 1000}s)", Toast.LENGTH_SHORT).show()
                            actions.onPlayBestPart(trk)
                        }
                    }

                    SideMenuItemRow(
                        label = "Play next",
                        icon = Icons.Rounded.QueuePlayNext
                    ) {
                        runAction { trk ->
                            QueueManager.addNext(trk)
                            Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
                        }
                    }

                    SideMenuItemRow(
                        label = "Add to queue",
                        icon = Icons.Rounded.QueueMusic
                    ) {
                        runAction { trk ->
                            QueueManager.addTrack(trk)
                            Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
                        }
                    }

                    SideMenuItemRow(
                        label = if (isDownloaded) "Downloaded" else "Download",
                        icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.ArrowCircleDown
                    ) {
                        runAction { trk ->
                            if (isDownloaded) {
                                Toast.makeText(context, "Track already downloaded offline", Toast.LENGTH_SHORT).show()
                            } else {
                                downloadTrackToDevice(context, trk)
                            }
                        }
                    }

                    SideMenuItemRow(
                        label = "Remove from cache",
                        icon = Icons.Rounded.DeleteOutline
                    ) {
                        runAction { trk ->
                            DownloadedSongsManager.removeDownloadedTrack(context, trk)
                            Toast.makeText(context, "Removed track from local storage", Toast.LENGTH_SHORT).show()
                        }
                    }

                    SideMenuSeparator()

                    // 4. Open Album, Artist & Song Info
                    SideMenuItemRow(
                        label = "Open album",
                        subtitle = track.title,
                        icon = Icons.Rounded.Album
                    ) {
                        runAction(actions.onGoToAlbum)
                    }

                    SideMenuItemRow(
                        label = "Open artist",
                        subtitle = track.artist,
                        icon = Icons.Rounded.Mic
                    ) {
                        runAction { trk ->
                            actions.onGoToArtist(trk)
                        }
                    }

                    SideMenuItemRow(
                        label = "Song Info",
                        icon = Icons.Rounded.Info
                    ) {
                        showSongInfoDialog = true
                    }

                    SideMenuSeparator()

                    // 5. Tools & Logs
                    SideMenuItemRow(
                        label = "Equalizer & Sound Effects",
                        icon = Icons.Rounded.Equalizer
                    ) {
                        runAction(actions.onEqualizer)
                    }

                    SideMenuItemRow(
                        label = "Sleep timer",
                        icon = Icons.Rounded.Bedtime
                    ) {
                        showSleepTimerDialog = true
                    }

                    SideMenuItemRow(
                        label = "Lyrics offset",
                        icon = Icons.Rounded.Tune
                    ) {
                        showLyricsOffsetSheet = true
                    }

                    SideMenuItemRow(
                        label = "Copy log",
                        icon = Icons.Rounded.BugReport
                    ) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val logText = "Track: ${track.title} | Artist: ${track.artist} | ID: ${track.id} | Bitrate: ${PlaybackQualityManager.currentBitrateText}"
                        clipboard.setPrimaryClip(ClipData.newPlainText("Lyra Track Log", logText))
                        Toast.makeText(context, "Copied track log to clipboard", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
            }
        }
    }

    // Select Playlist Dialog
    if (showPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("Add to Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showCreatePlaylistDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create New Playlist", color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (userPlaylists.isEmpty()) {
                        Text(
                            text = "No custom playlists yet. Create one above!",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(0.6f)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                            items(userPlaylists) { playlist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val added = PlaylistManager.addTrackToPlaylist(playlist.id, track)
                                            val msg = if (added) "Added to ${playlist.title}" else "Already in ${playlist.title}"
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            showPlaylistDialog = false
                                            onDismiss()
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = playlist.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${playlist.tracks.size} songs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(0.6f)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistDialog = false }) {
                    Text("Close", color = Color.White)
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }

    // Create Playlist Dialog
    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("New Playlist", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistTitle,
                    onValueChange = { newPlaylistTitle = it },
                    label = { Text("Playlist Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newPlaylistTitle.isNotBlank()) {
                        val created = PlaylistManager.createPlaylist(newPlaylistTitle)
                        if (created != null) {
                            PlaylistManager.addTrackToPlaylist(created.id, track)
                            Toast.makeText(context, "Added to ${created.title}", Toast.LENGTH_SHORT).show()
                        }
                        newPlaylistTitle = ""
                        showCreatePlaylistDialog = false
                        showPlaylistDialog = false
                        onDismiss()
                    }
                }) {
                    Text("Create & Add", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel", color = Color.White.copy(0.6f))
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }

    // Song Info Dialog (Matching Apple Music style from screenshot)
    if (showSongInfoDialog) {
        Dialog(
            onDismissRequest = {
                showSongInfoDialog = false
                onDismiss()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF1C1C1E),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(0.90f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Song Info",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(18.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
                    Spacer(modifier = Modifier.height(12.dp))

                    SongInfoPopupRow("Album", track.title)
                    SongInfoPopupRow("Release date", "2024-06-26")
                    SongInfoPopupRow("Plays / views", "12M")
                    SongInfoPopupRow("Likes", "106K")
                    SongInfoPopupRow("Comments", "944")

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            showSongInfoDialog = false
                            onDismiss()
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A3A3C)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = "Done",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // Sleep Timer Dialog
    if (showSleepTimerDialog) {
        var timerMinutes by remember { mutableFloatStateOf(30f) }
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("Sleep Timer", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${timerMinutes.toInt()} Minutes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(12.dp))
                    Slider(
                        value = timerMinutes,
                        onValueChange = { timerMinutes = it },
                        valueRange = 5f..120f,
                        steps = 22
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    SleepTimerManager.startTimer(timerMinutes.toInt())
                    Toast.makeText(context, "Sleep timer set for ${timerMinutes.toInt()} mins", Toast.LENGTH_SHORT).show()
                    showSleepTimerDialog = false
                    onDismiss()
                }) {
                    Text("Start Timer", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) {
                    Text("Cancel", color = Color.White.copy(0.6f))
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }

    // Lyrics Offset Bottom Sheet
    if (showLyricsOffsetSheet) {
        LyricAdjustBottomSheet(
            currentOffsetMs = lyricsOffsetMs,
            onOffsetChanged = { newOffset ->
                lyricsOffsetMs = newOffset
                Toast.makeText(context, "Lyrics offset: ${newOffset}ms", Toast.LENGTH_SHORT).show()
            },
            onSearchLyrics = { title, artist ->
                Toast.makeText(context, "Searching lyrics for $title - $artist...", Toast.LENGTH_SHORT).show()
            },
            onDismiss = {
                showLyricsOffsetSheet = false
                onDismiss()
            }
        )
    }
}

@Composable
private fun SongInfoPopupRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 14.sp
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MenuTopActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

@Composable
private fun SideMenuItemRow(
    label: String,
    icon: ImageVector,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SideMenuSeparator() {
    HorizontalDivider(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp),
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.12f)
    )
}

/** Basic share sheet. Track ids from InnerTubeEngine are "yt_<videoId>", so the prefix is stripped. */
fun shareTrack(context: Context, track: Track) {
    val videoId = track.id.removePrefix("yt_")
    val text = "${track.title} \u2013 ${track.artist}\nhttps://music.youtube.com/watch?v=$videoId"
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    context.startActivity(Intent.createChooser(send, "Share song").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
