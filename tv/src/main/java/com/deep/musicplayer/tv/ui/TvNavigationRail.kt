package com.deep.musicplayer.tv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvNavigationRail(
    selectedTab: TvTab,
    onTabSelected: (TvTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .width(88.dp)
            .fillMaxHeight(),
        colors = SurfaceDefaults.colors(
            containerColor = SpotifyTvColors.Background
        ),
        shape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // App Brand Logo
            Surface(
                onClick = { onTabSelected(TvTab.HOME) },
                shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                colors = ClickableSurfaceDefaults.colors(containerColor = SpotifyTvColors.GreenPrimary),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = "Lyra TV",
                        tint = Color.Black,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Navigation Tabs
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TvTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab

                    Surface(
                        onClick = { onTabSelected(tab) },
                        selected = isSelected,
                        shape = SelectableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
                        scale = SelectableSurfaceDefaults.scale(focusedScale = 1.18f),
                        colors = SelectableSurfaceDefaults.colors(
                            containerColor = if (isSelected) Color.White.copy(alpha = 0.20f) else Color.Transparent,
                            focusedContainerColor = Color.White,
                            contentColor = if (isSelected) Color.White else Color.White.copy(alpha = 0.6f),
                            focusedContentColor = Color.Black
                        ),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
