package com.deep.musicplayer.tv.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager

enum class TvTab(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    SEARCH("Search", Icons.Default.Search),
    LIBRARY("Your Library", Icons.Default.LibraryMusic),
    NOW_PLAYING("Now Playing", Icons.Default.PlayCircleFilled),
    SETTINGS("Settings", Icons.Default.Settings)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvTopNavBar(
    selectedTab: TvTab,
    activeTrack: Track?,
    currentContextTitle: String = "Liked Songs",
    onTabSelected: (TvTab) -> Unit,
    onOpenPlayer: () -> Unit,
    onBackFromPlayer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLoggedIn = InnerTubeCookieManager.isLoggedIn
    val userName = InnerTubeCookieManager.userName

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp)
            .background(SpotifyTvColors.Background)
            .padding(horizontal = 32.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // ===== LEFT SIDE: Mini Player Pill OR Context Pill OR App Brand =====
        Box(
            modifier = Modifier.weight(1.1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (selectedTab == TvTab.NOW_PLAYING) {
                // Playback Context Pill (e.g. Liked Songs box on top left in Player screen)
                Surface(
                    onClick = onBackFromPlayer,
                    shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = SpotifyTvColors.SurfacePill,
                        focusedContainerColor = SpotifyTvColors.SurfacePillFocused
                    ),
                    modifier = Modifier.height(44.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(SpotifyTvColors.BlueGradientStart, Color(0xFF6B11FF))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Text(
                            text = currentContextTitle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else if (activeTrack != null) {
                // Spotify TV Top-Left Mini Player Chip
                Surface(
                    onClick = onOpenPlayer,
                    shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(14.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = SpotifyTvColors.SurfacePill,
                        focusedContainerColor = SpotifyTvColors.SurfacePillFocused
                    ),
                    modifier = Modifier.height(48.dp).widthIn(max = 260.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = activeTrack.thumbnailUrl,
                            contentDescription = activeTrack.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = activeTrack.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeTrack.artist,
                                fontSize = 11.sp,
                                color = SpotifyTvColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Icon(
                            imageVector = Icons.Default.Equalizer,
                            contentDescription = "Playing",
                            tint = SpotifyTvColors.GreenPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                // Brand Pill
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(SpotifyTvColors.GreenPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Lyra TV",
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Lyra",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // ===== CENTER: Navigation Links (Home, Search, Your Library) =====
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(2f)
        ) {
            val navTabs = listOf(TvTab.HOME, TvTab.SEARCH, TvTab.LIBRARY)

            navTabs.forEach { tab ->
                val isSelected = selectedTab == tab

                Surface(
                    onClick = { onTabSelected(tab) },
                    selected = isSelected,
                    shape = SelectableSurfaceDefaults.shape(shape = RoundedCornerShape(20.dp)),
                    scale = SelectableSurfaceDefaults.scale(focusedScale = 1.08f),
                    colors = SelectableSurfaceDefaults.colors(
                        containerColor = if (isSelected) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                        focusedContainerColor = Color.White,
                        contentColor = if (isSelected) Color.White else SpotifyTvColors.TextSecondary,
                        focusedContentColor = Color.Black
                    ),
                    modifier = Modifier.height(40.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.title,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tab.title,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // ===== RIGHT SIDE: Upgrade Green Pill, Settings, Profile Avatar =====
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1.1f)
        ) {
            Spacer(modifier = Modifier.weight(1f))

            // Spotify TV "Upgrade" Green Button
            Surface(
                onClick = {
                    Toast.makeText(context, "Premium Account Active!", Toast.LENGTH_SHORT).show()
                },
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(20.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = SpotifyTvColors.GreenPrimary,
                    focusedContainerColor = SpotifyTvColors.GreenFocused,
                    contentColor = Color.Black,
                    focusedContentColor = Color.Black
                ),
                modifier = Modifier.height(40.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = "Upgrade",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Upgrade",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Settings Gear Icon
            Surface(
                onClick = { onTabSelected(TvTab.SETTINGS) },
                selected = selectedTab == TvTab.SETTINGS,
                shape = SelectableSurfaceDefaults.shape(shape = CircleShape),
                scale = SelectableSurfaceDefaults.scale(focusedScale = 1.15f),
                colors = SelectableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.08f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black
                ),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // User Profile Avatar
            Surface(
                onClick = {
                    val statusStr = if (isLoggedIn) "Logged in as ${userName ?: "YouTube Music User"}" else "Not Logged In"
                    Toast.makeText(context, statusStr, Toast.LENGTH_SHORT).show()
                },
                shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.12f),
                    focusedContainerColor = SpotifyTvColors.GreenPrimary,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black
                ),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Profile",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
