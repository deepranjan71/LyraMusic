package com.deep.musicplayer.ui.applemusic

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.ArtistRadioQueue
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.DownloadedSongsManager
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaybackQualityManager
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SleepTimerManager
import com.deep.musicplayer.TasteProfileManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.automix.AnalysisCache
import com.deep.musicplayer.automix.AutomixCompatibilityAnalyzer
import com.deep.musicplayer.automix.TrackAnalysis
import com.deep.musicplayer.downloadTrackToDevice
import com.deep.musicplayer.ui.components.HeldItem
import com.deep.musicplayer.ui.components.LongPressOrigin
import com.deep.musicplayer.ui.lyrics.LyricAdjustBottomSheet
import java.time.Year
import java.util.Locale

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
    val year = runCatching { Year.now().value.toString() }.getOrDefault("2026")
    val album = Album(
        id = "album_${trk.id}",
        title = trk.title,
        artist = trk.artist,
        coverUrl = trk.thumbnailUrl,
        year = year,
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
    val accent = LocalAppGlassAccent.current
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
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
        label = "menuSlide"
    )
    val scale by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "menuScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(170),
        label = "menuAlpha"
    )

    LaunchedEffect(Unit) { isVisible = true }

    // Hide the main popover while a sub-dialog is open so two glass modals don't stack
    if (!showPlaylistDialog && !showCreatePlaylistDialog && !showSongInfoDialog && !showSleepTimerDialog && !showLyricsOffsetSheet) {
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
                    .background(Color.Black.copy(alpha = 0.52f * alpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.CenterEnd
            ) {
                val cardShape = RoundedCornerShape(28.dp)
                // sampleBackdrop = false inside Dialog window prevents cross-window blank/self-blur
                Column(
                    modifier = Modifier
                        .width(316.dp)
                        .padding(end = 14.dp, top = 32.dp, bottom = 32.dp)
                        .graphicsLayer {
                            this.translationX = translationX
                            this.scaleX = scale
                            this.scaleY = scale
                            this.alpha = alpha
                        }
                        .appGlass(
                            shape = cardShape,
                            tier = GlassTier.DIALOG,
                            sampleBackdrop = false
                        )
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.08f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.25f)
                                )
                            ),
                            shape = cardShape
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 14.dp)
                ) {
                    // 0. Compact Track Preview Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val artUrl = heldItem?.artworkUrl?.takeIf { it.isNotBlank() } ?: track.thumbnailUrl
                        AsyncImage(
                            model = artUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(0.6.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(11.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = track.artist,
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 1. Top Tactile Glass Action Grid: Like | Dislike | Share
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MenuTopActionButton(
                            icon = if (isLiked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            label = if (isLiked) "Liked" else "Like",
                            tint = if (isLiked) Color(0xFFFFD60A) else Color.White,
                            highlighted = isLiked,
                            modifier = Modifier.weight(1f)
                        ) {
                            runAction { trk ->
                                val nowLiked = !LikedSongsManager.isLiked(trk)
                                LikedSongsManager.toggleLike(trk)
                                Toast.makeText(
                                    context,
                                    if (nowLiked) "Added to Favorites" else "Removed from Favorites",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }

                        MenuTopActionButton(
                            icon = Icons.Default.HeartBroken,
                            label = "Dislike",
                            tint = Color.White,
                            modifier = Modifier.weight(1f)
                        ) {
                            runAction { trk ->
                                if (LikedSongsManager.isLiked(trk)) {
                                    LikedSongsManager.toggleLike(trk)
                                }
                                TasteProfileManager.markTrackNotForMe(trk)
                                TasteProfileManager.flush()
                                actions.onSuggestLess(trk)
                                Toast.makeText(context, "Showing less like this", Toast.LENGTH_SHORT).show()
                            }
                        }

                        MenuTopActionButton(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            tint = Color.White,
                            modifier = Modifier.weight(1f)
                        ) {
                            runAction { trk -> shareTrack(context, trk) }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    SideMenuSeparator()

                    // 2. Playlists & Recommendations
                    SideMenuItemRow(
                        label = "Add to playlist",
                        icon = Icons.Rounded.PlaylistAdd
                    ) { showPlaylistDialog = true }

                    if (ctx.showRecommendationFeedback) {
                        SideMenuItemRow(
                            label = "Not for me",
                            icon = Icons.Default.HeartBroken
                        ) { runAction(actions.onSuggestLess) }

                        SideMenuItemRow(
                            label = "Hide ${track.artist}",
                            icon = Icons.Rounded.VisibilityOff
                        ) { runAction(actions.onHideArtist) }
                    }

                    SideMenuSeparator()

                    // 3. Queue & Playback Controls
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
                        icon = Icons.Rounded.Stars,
                        iconTint = accent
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
                        icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.ArrowCircleDown,
                        iconTint = if (isDownloaded) Color(0xFF30D158) else Color.White
                    ) {
                        runAction { trk ->
                            if (isDownloaded) {
                                Toast.makeText(context, "Track already downloaded offline", Toast.LENGTH_SHORT).show()
                            } else {
                                downloadTrackToDevice(context, trk)
                            }
                        }
                    }

                    if (isDownloaded) {
                        SideMenuItemRow(
                            label = "Remove download",
                            icon = Icons.Rounded.DeleteOutline,
                            iconTint = Color(0xFFFF453A)
                        ) {
                            runAction { trk ->
                                DownloadedSongsManager.removeDownloadedTrack(context, trk)
                                Toast.makeText(context, "Removed from offline storage", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    SideMenuSeparator()

                    // 4. Navigation & Info
                    SideMenuItemRow(
                        label = "Open album",
                        subtitle = track.title,
                        icon = Icons.Rounded.Album
                    ) { runAction(actions.onGoToAlbum) }

                    SideMenuItemRow(
                        label = "Open artist",
                        subtitle = track.artist,
                        icon = Icons.Rounded.Mic
                    ) { runAction(actions.onGoToArtist) }

                    SideMenuItemRow(
                        label = "Song Info",
                        icon = Icons.Rounded.Info
                    ) { showSongInfoDialog = true }

                    SideMenuSeparator()

                    // 5. Audio Tools
                    SideMenuItemRow(
                        label = "Equalizer & Sound Effects",
                        icon = Icons.Rounded.Equalizer
                    ) { runAction(actions.onEqualizer) }

                    SideMenuItemRow(
                        label = "Sleep timer",
                        subtitle = if (SleepTimerManager.isTimerRunning) "Timer active" else null,
                        icon = Icons.Rounded.Bedtime
                    ) { showSleepTimerDialog = true }

                    SideMenuItemRow(
                        label = "Lyrics offset",
                        icon = Icons.Rounded.Tune
                    ) { showLyricsOffsetSheet = true }

                    SideMenuItemRow(
                        label = "Copy debug log",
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

    // ---------- Glass Sub-Dialogs ----------

    if (showPlaylistDialog) {
        Dialog(
            onDismissRequest = { showPlaylistDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text("Add to Playlist", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appGlass(shape = CircleShape, tier = GlassTier.ACCENT, sampleBackdrop = false)
                        .bouncyClick { showCreatePlaylistDialog = true }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create New Playlist", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (userPlaylists.isEmpty()) {
                    Text(
                        text = "No custom playlists yet. Create one above!",
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp)) {
                        items(userPlaylists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        val added = PlaylistManager.addTrackToPlaylist(playlist.id, track)
                                        val msg = if (added) "Added to ${playlist.title}" else "Already in ${playlist.title}"
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        showPlaylistDialog = false
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = playlist.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${playlist.tracks.size} songs",
                                    color = Color.White.copy(alpha = 0.58f),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showPlaylistDialog = false }) {
                        Text("Close", color = Color.White.copy(alpha = 0.78f))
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
                Text("New Playlist", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (newPlaylistTitle.isEmpty()) {
                        Text("Playlist title...", color = Color.White.copy(alpha = 0.45f), fontSize = 15.sp)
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
                Spacer(modifier = Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showCreatePlaylistDialog = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.65f))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = newPlaylistTitle.isNotBlank(),
                        onClick = {
                            val created = PlaylistManager.createPlaylist(newPlaylistTitle.trim())
                            if (created != null) {
                                PlaylistManager.addTrackToPlaylist(created.id, track)
                                Toast.makeText(context, "Added to ${created.title}", Toast.LENGTH_SHORT).show()
                            }
                            newPlaylistTitle = ""
                            showCreatePlaylistDialog = false
                            showPlaylistDialog = false
                            onDismiss()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                    ) {
                        Text("Create & Add", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Real Track Metadata Glass Info Dialog (replaces hardcoded fake stats)
    if (showSongInfoDialog) {
        val analysis = remember(track.id) { AnalysisCache.get(track.id) }
        val durationLabel = remember(track.durationMs) {
            if (track.durationMs > 0L) {
                val sec = track.durationMs / 1000L
                String.format(Locale.US, "%d:%02d", sec / 60, sec % 60)
            } else "Stream"
        }
        val sourceLabel = remember(track.id, track.audioUri) {
            when {
                !track.audioUri.isNullOrBlank() -> "On-Device Storage"
                track.id.startsWith("spotify_") -> "Spotify Matched"
                track.id.startsWith("yt_") -> "YouTube Music"
                else -> "Lyra Stream"
            }
        }
        val bpmKeyLabel = remember(analysis) {
            if (analysis != null && analysis.status == TrackAnalysis.STATUS_READY) {
                val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(analysis.key) ?: analysis.key
                "${analysis.bpm.toInt()} BPM • $camelot"
            } else "Not analysed yet"
        }

        Dialog(
            onDismissRequest = {
                showSongInfoDialog = false
                onDismiss()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = track.thumbnailUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f), thickness = 0.5.dp)
                    Spacer(modifier = Modifier.height(10.dp))

                    SongInfoPopupRow("Source", sourceLabel)
                    SongInfoPopupRow("Duration", durationLabel)
                    SongInfoPopupRow("Audio Stream", PlaybackQualityManager.currentBitrateText.ifBlank { "Adaptive AAC/Opus" })
                    SongInfoPopupRow("Tempo & Key", bpmKeyLabel)
                    SongInfoPopupRow("Offline Status", if (isDownloaded) "Downloaded" else "Streaming")
                    SongInfoPopupRow("Track ID", track.id.removePrefix("yt_").take(14))

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            showSongInfoDialog = false
                            onDismiss()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text("Done", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showSleepTimerDialog) {
        var timerMinutes by remember { mutableFloatStateOf(30f) }
        Dialog(
            onDismissRequest = { showSleepTimerDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text("Sleep Timer", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "${timerMinutes.toInt()} Minutes",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Slider(
                    value = timerMinutes,
                    onValueChange = { timerMinutes = it },
                    valueRange = 5f..120f,
                    steps = 22,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                    )
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        if (SleepTimerManager.isTimerRunning) SleepTimerManager.stopTimer()
                        showSleepTimerDialog = false
                    }) {
                        Text(
                            if (SleepTimerManager.isTimerRunning) "Stop Timer" else "Cancel",
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            SleepTimerManager.startTimer(timerMinutes.toInt())
                            Toast.makeText(context, "Sleep timer set for ${timerMinutes.toInt()} mins", Toast.LENGTH_SHORT).show()
                            showSleepTimerDialog = false
                            onDismiss()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                    ) {
                        Text("Start Timer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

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
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.White.copy(alpha = 0.58f), fontSize = 13.sp)
        Text(text = value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MenuTopActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .appGlass(
                shape = RoundedCornerShape(16.dp),
                tier = if (highlighted) GlassTier.ACCENT else GlassTier.SUBTLE,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}

@Composable
private fun SideMenuItemRow(
    label: String,
    icon: ImageVector,
    subtitle: String? = null,
    iconTint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(15.dp))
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
                Spacer(modifier = Modifier.height(1.dp))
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        thickness = 0.5.dp,
        color = Color.White.copy(alpha = 0.10f)
    )
}

fun shareTrack(context: Context, track: Track) {
    val videoId = track.id.removePrefix("yt_")
    val text = "${track.title} \u2013 ${track.artist}\nhttps://music.youtube.com/watch?v=$videoId"
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    context.startActivity(Intent.createChooser(send, "Share song").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
