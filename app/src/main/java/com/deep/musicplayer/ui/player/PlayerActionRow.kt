package com.deep.musicplayer.ui.player

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun PlayerActionRow(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier
) {
    val isDark = true
    val iconColor = if (isDark) Color.White.copy(alpha = 0.85f) else Color(0xFF1C1C1E).copy(alpha = 0.85f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Lyrics
        IconButton(onClick = { actions.openLyrics() }) {
            Icon(
                imageVector = Icons.Default.Lyrics,
                contentDescription = "Lyrics",
                tint = iconColor,
                modifier = Modifier.size(24.dp)
            )
        }

        // 2. Download
        IconButton(onClick = { actions.download() }) {
            Icon(
                imageVector = if (state.isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                contentDescription = "Download",
                tint = if (state.isDownloaded) Color(0xFF4CAF50) else iconColor,
                modifier = Modifier.size(24.dp)
            )
        }

        // 3. Add to Playlist
        IconButton(onClick = { actions.addToPlaylist() }) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = "Add to Playlist",
                tint = iconColor,
                modifier = Modifier.size(24.dp)
            )
        }

        // 4. Like / Favorite
        IconButton(onClick = { actions.toggleLike() }) {
            Icon(
                imageVector = if (state.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = "Like",
                tint = if (state.isLiked) Color(0xFFFA233B) else iconColor,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
