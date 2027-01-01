package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.launch

private val SpotifyGreen = Color(0xFF1ED760)
private val StatusWarn = Color(0xFFFF9F0A)

/**
 * Liquid Glass Spotify Canvas Status & Diagnostics Card.
 * Drop into both SettingsScreen (Spotify section) and SpotifyLoginDialog.
 */
@Composable
fun SpotifyCanvasStatusCard(
    modifier: Modifier = Modifier,
    autoVerifyOnAppear: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isLoggedIn = SpotifyAuthManager.isLoggedIn
    val isSyncing = SpotifyCanvasVault.isSyncingCanvases
    val cachedCount = SpotifyCanvasVault.cachedCanvasCount
    val syncStatus = SpotifyCanvasVault.lastCanvasSyncStatus

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        SpotifyCanvasVault.init(context)
    }

    LaunchedEffect(isLoggedIn, autoVerifyOnAppear) {
        if (autoVerifyOnAppear && isLoggedIn && testResult == null) {
            isTesting = true
            testResult = SpotifyCanvasVault.verifyTokenForCanvas()
            isTesting = false
        }
    }

    val isHealthy = testResult?.contains("active", ignoreCase = true) == true
    val isError = testResult != null && !isHealthy
    val glowColor = when {
        isError -> StatusWarn
        isHealthy || cachedCount > 0 -> SpotifyGreen
        else -> Color(0xFF64D2FF)
    }

    val cardShape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .appGlass(shape = cardShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(
                    listOf(
                        glowColor.copy(alpha = 0.20f),
                        Color.Transparent
                    )
                ),
                shape = cardShape
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Top Row: Icon + Title + Live Count Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(glowColor.copy(alpha = 0.20f))
                        .border(0.75.dp, glowColor.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = glowColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Spotify Video Canvas",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            !isLoggedIn -> "Sign in with sp_dc to sync Canvas loops"
                            isSyncing -> syncStatus.ifBlank { "Syncing library canvases..." }
                            syncStatus.isNotBlank() -> syncStatus
                            cachedCount > 0 -> "$cachedCount Canvas videos synced"
                            else -> "Ready to fetch 9:16 looping canvases"
                        },
                        color = if (cachedCount > 0 && !isSyncing) SpotifyGreen else Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (cachedCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SpotifyGreen.copy(alpha = 0.18f))
                            .border(0.6.dp, SpotifyGreen.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$cachedCount",
                            color = SpotifyGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Live Diagnostic Result Pill (shown after running Test Canvas)
            AnimatedVisibility(
                visible = testResult != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val badgeColor = if (isHealthy) SpotifyGreen else StatusWarn
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(0.6.dp, badgeColor.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = testResult.orEmpty(),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isLoggedIn) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)

                // Action Pills: Test Canvas | Sync Canvases
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Test Canvas Pill
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.CHROME,
                                sampleBackdrop = false
                            )
                            .bouncyClick {
                                if (isTesting) return@bouncyClick
                                scope.launch {
                                    isTesting = true
                                    testResult = SpotifyCanvasVault.verifyTokenForCanvas()
                                    isTesting = false
                                }
                            }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircleOutline,
                                contentDescription = "Test Canvas",
                                tint = SpotifyGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTesting) "Testing..." else "Test Canvas",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    // 2. Batch Sync Library Canvases Pill
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.ACCENT,
                                accent = SpotifyGreen,
                                sampleBackdrop = false
                            )
                            .bouncyClick {
                                if (isSyncing) return@bouncyClick
                                scope.launch {
                                    SpotifyCanvasVault.syncAllLibraryCanvases(
                                        context = context,
                                        playlists = PlaylistManager.playlists.value,
                                        likedTracks = LikedSongsManager.likedTracks.value,
                                        forceRescan = true,
                                    )
                                }
                            }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Sync Canvases",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSyncing) "Syncing..." else "Sync Library",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
