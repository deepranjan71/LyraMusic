package com.deep.musicplayer.tv.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.deep.musicplayer.SettingsManager

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvSettingsScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isOfficialArt by remember { mutableStateOf(SettingsManager.isPreferOfficialArtwork) }
    var isAutomix by remember { mutableStateOf(SettingsManager.isAutomixEnabled) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(SpotifyTvColors.Background)
            .padding(horizontal = 32.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Settings",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(4.dp))
        }

        item {
            TvSettingTile(
                icon = Icons.Default.Image,
                title = "Official Studio Cover Art",
                subtitle = if (isOfficialArt) "iTunes & Deezer Studio Art Enabled (1200x1200px)" else "Original YouTube Thumbnails Enabled",
                onClick = {
                    SettingsManager.togglePreferOfficialArtwork(!isOfficialArt)
                    isOfficialArt = SettingsManager.isPreferOfficialArtwork
                    Toast.makeText(context, "Cover art setting updated!", Toast.LENGTH_SHORT).show()
                }
            )
        }

        item {
            TvSettingTile(
                icon = Icons.Default.AutoMode,
                title = "Smart Automix Crossfade",
                subtitle = if (isAutomix) "AI Beat-Matched Automix Enabled" else "Standard Playback Enabled",
                onClick = {
                    SettingsManager.isAutomixEnabled = !isAutomix
                    isAutomix = SettingsManager.isAutomixEnabled
                    Toast.makeText(context, "Automix setting updated!", Toast.LENGTH_SHORT).show()
                }
            )
        }

        item {
            TvSettingTile(
                icon = Icons.Default.Tv,
                title = "About Lyra TV",
                subtitle = "Version 4.5.0-tv • Spotify TV Theme & InnerTube Media Engine",
                onClick = { }
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvSettingTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(16.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SpotifyTvColors.CardBackground,
            focusedContainerColor = SpotifyTvColors.CardFocused
        ),
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .then(
                if (isFocused) Modifier.border(2.dp, SpotifyTvColors.BorderFocused, RoundedCornerShape(16.dp))
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = SpotifyTvColors.GreenPrimary,
                modifier = Modifier.size(28.dp)
            )

            Spacer(modifier = Modifier.width(20.dp))

            Column {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = SpotifyTvColors.TextSecondary
                )
            }
        }
    }
}
