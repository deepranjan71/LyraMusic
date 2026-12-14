package com.deep.musicplayer.ui.applemusic

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.downloadTrackToDevice

@Stable
class PlaylistMenuState {
    var isVisible by mutableStateOf(false)
        private set
    fun show() { isVisible = true }
    fun dismiss() { isVisible = false }
}

@Composable
fun rememberPlaylistMenuState() = remember { PlaylistMenuState() }

@Composable
fun PlaylistMenuHost(
    state: PlaylistMenuState,
    title: String,
    artist: String,
    tracks: List<Track>,
) {
    if (!state.isVisible) return
    val context = LocalContext.current
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    val userPlaylists = PlaylistManager.playlists.value

    Dialog(
        onDismissRequest = { state.dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.4f))
                .clickable(onClick = { state.dismiss() }),
            contentAlignment = Alignment.TopEnd
        ) {
            val menuAlpha by animateFloatAsState(
                targetValue = 1f,
                animationSpec = tween(180),
                label = "menuAlpha"
            )
            val scale by animateFloatAsState(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 340f),
                label = "menuScale"
            )

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF1C1C1E).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                modifier = Modifier
                    .padding(top = 70.dp, end = 16.dp)
                    .width(260.dp)
                    .graphicsLayer {
                        alpha = menuAlpha
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable(enabled = false) {}
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    PlaylistMenuItem(
                        icon = Icons.Rounded.PlaylistAdd,
                        label = "Add to playlist",
                        onClick = { showPlaylistDialog = true }
                    )
                    PlaylistMenuItem(
                        icon = Icons.Rounded.QueuePlayNext,
                        label = "Play next",
                        onClick = {
                            state.dismiss()
                            QueueManager.addTracksNext(tracks)
                            Toast.makeText(context, "Added ${tracks.size} tracks to play next", Toast.LENGTH_SHORT).show()
                        }
                    )
                    PlaylistMenuItem(
                        icon = Icons.Rounded.PlaylistPlay,
                        label = "Add to queue",
                        onClick = {
                            state.dismiss()
                            QueueManager.appendTracks(tracks)
                            Toast.makeText(context, "Added ${tracks.size} tracks to queue", Toast.LENGTH_SHORT).show()
                        }
                    )
                    PlaylistMenuItem(
                        icon = Icons.Rounded.Download,
                        label = "Download all",
                        onClick = {
                            state.dismiss()
                            tracks.forEach { downloadTrackToDevice(context, it) }
                            Toast.makeText(context, "Downloading all ${tracks.size} tracks...", Toast.LENGTH_SHORT).show()
                        }
                    )
                    PlaylistMenuItem(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = {
                            state.dismiss()
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, "Check out '$title' by $artist on Lyra Music!")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Playlist"))
                        }
                    )
                }
            }
        }
    }

    if (showPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("Add to Playlist", color = Color.White) },
            text = {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            showPlaylistDialog = false
                            showCreateDialog = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF1ED760))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create New Playlist", color = Color(0xFF1ED760), fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                    userPlaylists.forEach { pl ->
                        TextButton(
                            onClick = {
                                showPlaylistDialog = false
                                tracks.forEach { trk -> PlaylistManager.addTrackToPlaylist(pl.id, trk) }
                                Toast.makeText(context, "Added ${tracks.size} tracks to ${pl.title}", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(pl.title, color = Color.White, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistDialog = false }) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist", color = Color.White) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("Playlist name", color = Color.White.copy(alpha = 0.4f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF1ED760),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            val created = PlaylistManager.createPlaylist(newPlaylistName.trim())
                            val newId = created?.id ?: return@TextButton
                            tracks.forEach { trk -> PlaylistManager.addTrackToPlaylist(newId, trk) }
                            Toast.makeText(context, "Created playlist & added ${tracks.size} tracks", Toast.LENGTH_SHORT).show()
                            newPlaylistName = ""
                            showCreateDialog = false
                        }
                    }
                ) {
                    Text("Create", color = Color(0xFF1ED760), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }
}

@Composable
private fun PlaylistMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
