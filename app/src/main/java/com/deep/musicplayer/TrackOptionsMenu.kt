package com.deep.musicplayer

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.ui.applemusic.SongMenuActions
import com.deep.musicplayer.ui.applemusic.SongMenuContext
import com.deep.musicplayer.ui.applemusic.SongMenuHost
import com.deep.musicplayer.ui.applemusic.SongMenuState
import com.deep.musicplayer.ui.applemusic.shareTrack
import java.util.Locale

/**
 * Universal Apple Music 3-Dot Song Menu Sheet - Delegates to SongMenuHost
 * Fully wired across all screens: Search, Library, Home, Artist, Album, Queue, ExpandablePlayer.
 */
@Composable
fun TrackOptionBottomSheet(
    track: Track?,
    onDismiss: () -> Unit
) {
    if (track == null) return
    val context = LocalContext.current

    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showSongCreditsDialog by remember { mutableStateOf(false) }
    var showSpeedPitchDialog by remember { mutableStateOf(false) }
    var newPlaylistTitle by remember { mutableStateOf("") }

    val userPlaylists = PlaylistManager.playlists.value

    val songMenuState = remember {
        SongMenuState().apply { show(track) }
    }

    LaunchedEffect(track.id) {
        songMenuState.show(track)
    }

    val actions = remember(track, context) {
        SongMenuActions(
            onPlayNext = { trk ->
                QueueManager.addNext(trk)
                Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
                onDismiss()
            },
            onPlayLast = { trk ->
                QueueManager.addTrack(trk)
                Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
                onDismiss()
            },
            onAddToLibrary = { trk ->
                if (!LikedSongsManager.isLiked(trk)) {
                    LikedSongsManager.toggleLike(trk)
                    Toast.makeText(context, "Added to Library", Toast.LENGTH_SHORT).show()
                }
                onDismiss()
            },
            onAddToPlaylist = { trk ->
                showPlaylistDialog = true
            },
            onToggleFavorite = { trk ->
                LikedSongsManager.toggleLike(trk)
                val isFav = LikedSongsManager.isLiked(trk)
                Toast.makeText(context, if (isFav) "Added to Favorites" else "Removed from Favorites", Toast.LENGTH_SHORT).show()
                onDismiss()
            },
            onToggleDownload = { trk ->
                if (DownloadedSongsManager.isDownloaded(trk)) {
                    DownloadedSongsManager.removeDownloadedTrack(context, trk)
                    Toast.makeText(context, "Removed download", Toast.LENGTH_SHORT).show()
                } else {
                    downloadTrackToDevice(context, trk)
                    Toast.makeText(context, "Downloading ${trk.title}...", Toast.LENGTH_SHORT).show()
                }
                onDismiss()
            },
            onStartStation = { trk ->
                val radioQueue = ArtistRadioQueue(artistName = trk.artist, initialTrack = trk)
                QueueManager.setQueue(radioQueue)
                Toast.makeText(context, "Started ${trk.artist} Radio", Toast.LENGTH_SHORT).show()
                onDismiss()
            },
            onShare = { trk ->
                shareTrack(context, trk)
                onDismiss()
            },
            onViewCredits = { trk ->
                showSongCreditsDialog = true
            },
            onSpeedPitch = { trk ->
                showSpeedPitchDialog = true
            },
            onSuggestLess = { trk ->
                showSongCreditsDialog = true
            },
            onDeleteFromLibrary = { trk ->
                if (LikedSongsManager.isLiked(trk)) {
                    LikedSongsManager.toggleLike(trk)
                    Toast.makeText(context, "Deleted from Library", Toast.LENGTH_SHORT).show()
                }
                onDismiss()
            }
        )
    }

    SongMenuHost(
        state = songMenuState,
        actions = actions,
        onDismiss = onDismiss,
        contextFor = { trk ->
            SongMenuContext(
                inLibrary = LikedSongsManager.isLiked(trk),
                isFavorite = LikedSongsManager.isLiked(trk),
                isDownloaded = DownloadedSongsManager.isDownloaded(trk)
            )
        }
    )

    // Select Playlist Dialog
    if (showPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("Add to Playlist") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            showCreatePlaylistDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create New Playlist")
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (userPlaylists.isEmpty()) {
                        Text(
                            text = "No custom playlists yet. Create one above!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${playlist.tracks.size} songs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    // Create Playlist Dialog
    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("New Playlist") },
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
                    Text("Create & Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Song Credits & Details Dialog
    if (showSongCreditsDialog) {
        AlertDialog(
            onDismissRequest = {
                showSongCreditsDialog = false
                onDismiss()
            },
            title = { Text("Song Credits & Details") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Title: ${track.title}", fontWeight = FontWeight.Bold)
                    Text("Artist: ${track.artist}")
                    Text("Audio Quality: ${PlaybackQualityManager.currentBitrateText}")
                    Text("Track ID: ${track.id}")
                    Text("Audio Source: YouTube Music InnerTube Stream")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showSongCreditsDialog = false
                    onDismiss()
                }) {
                    Text("Close")
                }
            }
        )
    }

    // Speed & DJ Pitch Controls Dialog
    if (showSpeedPitchDialog) {
        var speed by remember { mutableFloatStateOf(SettingsManager.playbackSpeed) }
        var pitch by remember { mutableFloatStateOf(SettingsManager.playbackPitch) }

        AlertDialog(
            onDismissRequest = {
                showSpeedPitchDialog = false
                onDismiss()
            },
            title = { Text("Speed & DJ Pitch Controls", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("DJ Presets:", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                speed = 1.25f; pitch = 1.25f
                                SettingsManager.updatePlaybackParameters(1.25f, 1.25f)
                            },
                            label = { Text("⚡ Nightcore") }
                        )
                        AssistChip(
                            onClick = {
                                speed = 0.85f; pitch = 0.85f
                                SettingsManager.updatePlaybackParameters(0.85f, 0.85f)
                            },
                            label = { Text("🌙 Vaporwave") }
                        )
                        AssistChip(
                            onClick = {
                                speed = 1.0f; pitch = 1.0f
                                SettingsManager.updatePlaybackParameters(1.0f, 1.0f)
                            },
                            label = { Text("🎵 Normal") }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text("Speed: ${String.format(Locale.US, "%.2fx", speed)}")
                    Slider(
                        value = speed,
                        onValueChange = {
                            speed = it
                            SettingsManager.updatePlaybackParameters(speed, pitch)
                        },
                        valueRange = 0.5f..2.0f
                    )

                    Text("Pitch: ${String.format(Locale.US, "%.2fx", pitch)}")
                    Slider(
                        value = pitch,
                        onValueChange = {
                            pitch = it
                            SettingsManager.updatePlaybackParameters(speed, pitch)
                        },
                        valueRange = 0.5f..2.0f
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showSpeedPitchDialog = false
                    onDismiss()
                }) {
                    Text("Done")
                }
            }
        )
    }
}
