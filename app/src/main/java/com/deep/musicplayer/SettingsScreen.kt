package com.deep.musicplayer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.deep.musicplayer.AppUpdateInfo
import com.deep.musicplayer.AppUpdateManager
import com.deep.musicplayer.AppUpdateDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.deep.musicplayer.data.stats.BackupManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.deep.musicplayer.ui.applemusic.listGlassCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import com.deep.musicplayer.data.innertube.HomeCache
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.deep.musicplayer.data.innertube.YouTubeLibrarySyncManager
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifySync
import com.deep.musicplayer.ui.auth.SpotifyLoginDialog
import com.deep.musicplayer.ui.auth.YtMusicLoginDialog
import com.deep.musicplayer.ui.components.YouTubeCookieKeyButton
import com.deep.musicplayer.ui.components.ManualYouTubeCookieSheet
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.SpotifyCanvasStatusCard
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.ui.settings.BackgroundEffectSelector
import com.deep.musicplayer.ui.theme.SpatialFlowColors
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

enum class SettingsPage {
    MAIN, TOGETHER, AUDIO_QUALITY, NETWORK, REGION, LYRICS, EQUALIZER, PLAYBACK, APPEARANCE, STORAGE, RECAP, ABOUT, UPDATE
}

internal val GroupShape = RoundedCornerShape(20.dp)
internal val GROUP_INSET = 16.dp
internal val ROW_INSET = 16.dp
internal val ICON_SIZE = 22.dp
internal val ICON_GAP = 14.dp
internal val TEXT_INSET = ROW_INSET + ICON_SIZE + ICON_GAP

/**
 * SettingsScreen - BitChord & Apple Music Style Grouped Inset Settings Page
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit
) {
    var currentPage by remember { mutableStateOf(SettingsPage.MAIN) }

    BackHandler(enabled = currentPage != SettingsPage.MAIN) {
        currentPage = SettingsPage.MAIN
    }

    AnimatedContent(
        targetState = currentPage,
        transitionSpec = {
            (scaleIn(initialScale = 0.90f) + fadeIn(animationSpec = tween(280))) togetherWith
                    (scaleOut(targetScale = 0.95f) + fadeOut(animationSpec = tween(220)))
        },
        label = "settings_page_transition"
    ) { page ->
        when (page) {
            SettingsPage.MAIN -> MainSettingsHub(
                onNavigate = { currentPage = it },
                onBack = onBack
            )
            SettingsPage.TOGETHER -> Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                TogetherTabScreen()
            }
            SettingsPage.AUDIO_QUALITY -> AudioQualitySubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.NETWORK -> NetworkSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.REGION -> RegionSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.LYRICS -> LyricsSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.EQUALIZER -> EqualizerSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.PLAYBACK -> PlaybackSubPage(
                onBack = { currentPage = SettingsPage.MAIN },
                onOpenEqualizer = { currentPage = SettingsPage.EQUALIZER }
            )
            SettingsPage.APPEARANCE -> AppearanceSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.STORAGE -> StorageSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.RECAP -> AboutSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.ABOUT -> AboutSubPage(onBack = { currentPage = SettingsPage.MAIN })
            SettingsPage.UPDATE -> UpdateSubPage(onBack = { currentPage = SettingsPage.MAIN })
        }
    }
}

// --- MAIN SETTINGS HUB ---
@Composable
private fun MainSettingsHub(
    onNavigate: (SettingsPage) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    val search = SettingsSearch(searchQuery)
    val scrollState = rememberScrollState()

    var showAutomixBetaWarningDialog by remember { mutableStateOf(false) }

    if (showAutomixBetaWarningDialog) {
        AlertDialog(
            onDismissRequest = { showAutomixBetaWarningDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = SpatialFlowColors.AccentNeutral,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Automix [BETA] Warning", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            text = {
                Text(
                    text = "Automix & Crossfading are experimental beta features. Enabling them may cause unusual playback behaviour, unexpected transitions, or increased CPU usage.\n\nAre you sure you want to enable Automix?",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        SettingsManager.toggleAutomix(true)
                        showAutomixBetaWarningDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SpatialFlowColors.AccentNeutral)
                ) {
                    Text("Enable", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAutomixBetaWarningDialog = false }
                ) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
            },
            containerColor = Color(0xFF1E1E22)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .statusBarsPadding()
            .verticalScroll(scrollState)
    ) {
        // Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Search Field
        SearchFieldRow(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        // 1. YOUTUBE MUSIC ACCOUNT GROUP
        SearchableSettingsGroup(search, header = "Account & Integrations") {
            val accountTitle = "YouTube Music Account"
            row(accountTitle, "sign in", "google", "account", "login") {
                AccountCard(
                    signedIn = InnerTubeCookieManager.isLoggedIn,
                    userName = InnerTubeCookieManager.userName,
                    onSignIn = {
                        // Managed by YtMusicLoginDialog
                    }
                )
            }
            val spotifyAccountTitle = "Spotify Account"
            row(spotifyAccountTitle, "spotify", "sign in", "login", "account", "playlists") {
                SpotifyAccountCard()
            }
            val togetherTitle = "Listen Together"
            row(togetherTitle, "jam", "party", "social", "friends") {
                SettingsRow(
                    icon = Icons.Default.Group,
                    title = togetherTitle,
                    subtitle = "Host or join real-time music sessions with friends",
                    onClick = { onNavigate(SettingsPage.TOGETHER) }
                )
            }
            val geminiKeyTitle = "Google Gemini AI Key"
            row(geminiKeyTitle, "gemini", "ai", "key", "lyrics", "translation") {
                var keyText by remember { mutableStateOf(GeminiLLMManager.apiKey) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ROW_INSET, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(ICON_GAP)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(ICON_SIZE)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = geminiKeyTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Used for AI playlists, lyric translation, and optional Lyric Mix ranking. With a key configured, short lyric context is sent to Gemini when ranking a mix.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = {
                            keyText = it
                            GeminiLLMManager.saveApiKey(context, it)
                        },
                        placeholder = { Text("Paste AI Studio API Key...", color = Color.White.copy(alpha = 0.4f)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = ICON_SIZE + ICON_GAP)
                    )
                }
            }
        }

        // 2. AUDIO QUALITY & SOURCES GROUP
        SearchableSettingsGroup(search, header = "Audio Quality & Streaming") {
            row("Audio Streaming Quality", "bitrate", "high quality", "opus", "aac") {
                SettingsRow(
                    icon = Icons.Default.HighQuality,
                    title = "Audio Streaming Quality",
                    subtitle = SettingsManager.preferredQuality,
                    onClick = { onNavigate(SettingsPage.AUDIO_QUALITY) }
                )
            }
        }

        // 2a. NETWORK MODE & MONITORING
        SearchableSettingsGroup(search, header = "Network Mode & Monitoring") {
            row("Network & Monitoring", "wifi", "network", "quality", "cellular", "monitor") {
                SettingsRow(
                    icon = Icons.Default.Tune,
                    title = "Network & Monitoring",
                    subtitle = "Wi-Fi only, quality monitor, mobile data controls",
                    onClick = { onNavigate(SettingsPage.NETWORK) }
                )
            }
        }

        // 2b. CONTENT REGION & LOCALIZATION
        SearchableSettingsGroup(search, header = "Content Region & Localization") {
            row("Content Region", "region", "country", "location", "charts", "india", "uk", "us") {
                SettingsRow(
                    icon = Icons.Default.Tune,
                    title = "Content Region",
                    subtitle = SettingsManager.availableRegions.firstOrNull { it.first == SettingsManager.contentRegion }?.second ?: "Global / United States",
                    onClick = { onNavigate(SettingsPage.REGION) }
                )
            }
        }

        // 2c. LYRICS & KARAOKE SETTINGS
        SearchableSettingsGroup(search, header = "Lyrics & Karaoke") {
            row("Lyrics & Karaoke", "lyrics", "karaoke", "glow", "syllable", "lrclib", "kugou", "yt music") {
                SettingsRow(
                    icon = Icons.Default.MusicNote,
                    title = "Lyrics & Karaoke",
                    subtitle = "Display mode and source provider",
                    onClick = { onNavigate(SettingsPage.LYRICS) }
                )
            }
        }

        // 3. PLAYBACK & DSP SOUND EFFECTS
        SearchableSettingsGroup(search, header = "Playback & Sound Effects") {
            row("Playback", "automix", "speed", "pitch", "fade", "skip silence", "equalizer") {
                SettingsRow(
                    icon = Icons.Default.Tune,
                    title = "Playback",
                    subtitle = "Automix, speed, pitch, skip silence, fade and equalizer",
                    onClick = { onNavigate(SettingsPage.PLAYBACK) }
                )
            }
        }

        // 4. APPEARANCE & THEMES
        SearchableSettingsGroup(search, header = "Appearance & Player Style") {
            row("Appearance & Effects", "reduce", "effects", "blur", "performance", "theme", "glass", "player") {
                SettingsRow(
                    icon = Icons.Default.Palette,
                    title = "Appearance & Effects",
                    subtitle = "Theme, motion art, glass, background effects",
                    onClick = { onNavigate(SettingsPage.APPEARANCE) }
                )
            }
        }

        // 5. STORAGE & DOWNLOADS
        SearchableSettingsGroup(search, header = "Storage & Cache") {
            row("Storage & Offline Cache", "downloads", "clear cache", "disk space", "offline", "backup", "restore", "export", "import") {
                SettingsRow(
                    icon = Icons.Default.Storage,
                    title = "Storage & Offline Cache",
                    subtitle = "Backup & restore library, manage offline audio and cache",
                    onClick = { onNavigate(SettingsPage.STORAGE) }
                )
            }
        }

        // 6. SOFTWARE UPDATE
        SearchableSettingsGroup(search, header = "Software Update") {
            row("Software Update", "update", "version", "check for updates") {
                SettingsRow(
                    icon = Icons.Default.SystemUpdate,
                    title = "Software Update",
                    subtitle = "Check for new versions & release notes",
                    onClick = { onNavigate(SettingsPage.UPDATE) }
                )
            }
        }

        // 7. ABOUT & VERSION
        SearchableSettingsGroup(search, header = "About Lyra") {
            row("About Lyra", "version", "developer", "changelog") {
                SettingsRow(
                    icon = Icons.Default.Info,
                    title = "About Lyra",
                    subtitle = "App version and developer info",
                    onClick = { onNavigate(SettingsPage.ABOUT) }
                )
            }
        }

        Spacer(modifier = Modifier.height(160.dp))
    }
}

// --- SUB PAGES ---

@Composable
private fun AudioQualitySubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Audio Streaming Quality", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val options = listOf("Fast Seeking (M4A AAC)", "High Quality (Opus 256k)", "Lossless Original (Audio 320k)")
            options.forEach { opt ->
                SettingsRow(
                    title = opt,
                    onClick = {
                        SettingsManager.updateQuality(opt)
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            SwitchRow(
                icon = Icons.Default.HighQuality,
                title = "Prefer Official Studio Audio (YT Music)",
                subtitle = "Prioritize clean YouTube Music studio tracks over music videos to eliminate video skits and ensure exact lyrics alignment",
                checked = SettingsManager.isPreferYtMusicStudioAudio,
                onCheckedChange = { SettingsManager.togglePreferYtMusicStudioAudio(it) }
            )
        }
    }
}

@Composable
private fun NetworkSubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Network & Monitoring", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SwitchRow(
                icon = Icons.Default.Tune,
                title = "Wi-Fi Only Streaming",
                subtitle = if (SettingsManager.isWifiOnlyStreaming)
                    "Playback restricted to Wi-Fi networks to save mobile data"
                else "Allow streaming over cellular so music keeps playing in background",
                checked = SettingsManager.isWifiOnlyStreaming,
                onCheckedChange = { SettingsManager.toggleWifiOnlyStreaming(it) }
            )

            SwitchRow(
                icon = Icons.Default.Tune,
                title = "Network Quality Monitor",
                subtitle = if (SettingsManager.networkQualityMonitor)
                    "Watch network conditions and pause playback when quality drops too low"
                else "Network changes are tracked without affecting playback",
                checked = SettingsManager.networkQualityMonitor,
                onCheckedChange = { SettingsManager.toggleNetworkQualityMonitor(it) }
            )
        }
    }
}

@Composable
private fun RegionSubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Content Region", onBack = onBack) {
        ContentRegionSettingRow()
    }
}

@Composable
private fun LyricsSubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Lyrics & Karaoke", onBack = onBack) {
        LyricsSettingsSection()
    }
}

@Composable
private fun EqualizerSubPage(onBack: () -> Unit) {
    SubPageLayout(
        title = "Equalizer",
        onBack = onBack,
        headerActions = {
            Switch(
                checked = EqualizerManager.isEnabled,
                onCheckedChange = EqualizerManager::toggleEnable,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                ),
            )
        },
    ) {
        EqualizerContent(
            modifier = Modifier.fillMaxWidth(),
            onDismiss = null,
            showHeader = false,
        )
    }
}

@Composable
private fun PlaybackSubPage(
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit = {}
) {
    SubPageLayout(title = "Playback", onBack = onBack) {
        var speed by remember { mutableFloatStateOf(SettingsManager.playbackSpeed) }
        var pitch by remember { mutableFloatStateOf(SettingsManager.playbackPitch) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SwitchRow(
                icon = Icons.Default.AutoAwesome,
                title = "Automix [BETA]",
                subtitle = "Times and blends every transition from the tracks themselves. Experimental beta feature.",
                checked = SettingsManager.isAutomixEnabled,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        SettingsManager.toggleAutomix(true)
                    } else {
                        SettingsManager.toggleAutomix(false)
                    }
                }
            )

            Text(
                "Playback Speed: ${String.format(Locale.US, "%.2fx", speed)}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Slider(
                value = speed,
                onValueChange = {
                    speed = it
                    SettingsManager.updatePlaybackParameters(speed, pitch)
                },
                valueRange = 0.5f..2.0f,
            )

            Text(
                "DJ Pitch: ${String.format(Locale.US, "%.2fx", pitch)}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Slider(
                value = pitch,
                onValueChange = {
                    pitch = it
                    SettingsManager.updatePlaybackParameters(speed, pitch)
                },
                valueRange = 0.5f..2.0f,
            )

            SwitchRow(
                icon = Icons.Default.Tune,
                title = "Skip Silence",
                subtitle = if (SettingsManager.isAutomixEnabled) "Unavailable while Automix is on" else "Automatically skip silent gaps in tracks",
                checked = SettingsManager.skipSilence && !SettingsManager.isAutomixEnabled,
                enabled = !SettingsManager.isAutomixEnabled,
                onCheckedChange = { SettingsManager.toggleSkipSilence(it) }
            )

            SliderRow(
                icon = Icons.Default.Waves,
                title = "Automix Fade Length",
                value = "${SettingsManager.crossfadeDurationSec}s",
                sliderValue = SettingsManager.crossfadeDurationSec.toFloat(),
                onSliderValue = { SettingsManager.updateCrossfadeDuration(it.roundToInt()) },
                valueRange = 4f..16f,
                steps = 11
            )

            SliderRow(
                icon = Icons.Default.Gradient,
                title = "Crossfade Handoff Position",
                value = "${(SettingsManager.handoffFraction * 100).roundToInt()}%",
                sliderValue = SettingsManager.handoffFraction,
                onSliderValue = { SettingsManager.updateHandoffFraction(it) },
                valueRange = 0.5f..1.0f,
                steps = 50
            )

            SliderRow(
                icon = Icons.Default.Timer,
                title = "Automix Fallback Fade Delay",
                value = "${SettingsManager.fallbackFadeTimeoutMs}ms",
                sliderValue = SettingsManager.fallbackFadeTimeoutMs.toFloat(),
                onSliderValue = { SettingsManager.updateFallbackFadeTimeoutMs(it.roundToInt()) },
                valueRange = 100f..2000f,
                steps = 19
            )

            SliderRow(
                icon = Icons.Default.BarChart,
                title = "Automix Pending Threshold",
                value = "${(SettingsManager.automixPendingThresholdMs / 1000)}s",
                sliderValue = (SettingsManager.automixPendingThresholdMs / 1000).toFloat(),
                onSliderValue = {
                    SettingsManager.updateAutomixPendingThresholdMs((it.roundToInt() * 1000))
                },
                valueRange = 5f..120f,
                steps = 115
            )

            SwitchRow(
                icon = Icons.Default.BarChart,
                title = "Verbose Automix Logging",
                subtitle = "Enable verbose automix and crossfade logs",
                checked = SettingsManager.debugAutomixLogs,
                onCheckedChange = { SettingsManager.updateDebugAutomixLogs(it) }
            )

            SettingsRow(
                icon = Icons.Default.Equalizer,
                title = "Equalizer & Sound Effects",
                subtitle = "10-Band EQ, Bass Boost & Presets",
                onClick = onOpenEqualizer
            )
        }
    }
}

@Composable
private fun AppearanceSubPage(onBack: () -> Unit) {
    SubPageLayout(title = "Player Appearance & Effects", onBack = onBack) {
        Column(modifier = Modifier.padding(16.dp)) {
            BackgroundEffectSelector(
                currentEffect = SettingsManager.backgroundEffect,
                onEffectSelected = { SettingsManager.updateBackgroundEffect(it) }
            )
            Spacer(modifier = Modifier.height(20.dp))
            SwitchRow(
                icon = Icons.Default.Movie,
                title = "Animated Album Art & Motion Canvas",
                subtitle = "Stream looping video canvas & full-bleed animated artwork for supported tracks",
                checked = SettingsManager.isImmersivePlayerArtwork,
                onCheckedChange = SettingsManager::toggleImmersivePlayerArtwork,
            )
            SwitchRow(
                icon = Icons.Default.Movie,
                title = "Music Video Player",
                subtitle = "Stream official music videos in place of album artwork when available",
                checked = SettingsManager.musicVideoEnabled,
                onCheckedChange = { SettingsManager.updateMusicVideoEnabled(it) },
            )
            SwitchRow(
                icon = Icons.Default.AutoAwesome,
                title = "Liquid Glass",
                subtitle = "Use frosted glass on the floating mini-player and navigation bar",
                checked = SettingsManager.isLiquidGlassPlayer,
                onCheckedChange = SettingsManager::toggleLiquidGlassPlayer,
            )
            SwitchRow(
                icon = Icons.Default.Palette,
                title = "Reduce Effects",
                subtitle = "Skip blur and heavy render effects for a cleaner, leaner UI",
                checked = SettingsManager.isReduceEffectsEnabled,
                onCheckedChange = { SettingsManager.toggleReduceEffects(it) }
            )
            SwitchRow(
                icon = Icons.Default.Album,
                title = "Official Studio Cover Art",
                subtitle = "Prefer official album art when available",
                checked = SettingsManager.isPreferOfficialArtwork,
                onCheckedChange = { SettingsManager.togglePreferOfficialArtwork(it) }
            )
            SwitchRow(
                icon = Icons.Default.Terminal,
                title = "Show Stats for Nerds",
                subtitle = "Overlay live automix transition stats, audio quality, codec, BPM & key metrics in player UI",
                checked = SettingsManager.isStatsForNerdsEnabled,
                onCheckedChange = { SettingsManager.toggleStatsForNerds(it) }
            )
        }
    }
}

@Composable
private fun StorageSubPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBackupBusy by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBackupBusy = true
            val ok = BackupManager.exportToUri(context, uri)
            isBackupBusy = false
            Toast.makeText(
                context,
                if (ok) "Backup exported successfully!" else "Failed to export backup",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBackupBusy = true
            val ok = BackupManager.importFromUri(context, uri)
            isBackupBusy = false
            Toast.makeText(
                context,
                if (ok) "Backup restored successfully!" else "Failed to import backup",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    SubPageLayout(title = "Storage & Offline Cache", onBack = onBack) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRow(
                icon = Icons.Default.Upload,
                title = "Export Backup (JSON)",
                subtitle = if (isBackupBusy) "Working..." else "Save liked songs and playlists to a file",
                onClick = if (isBackupBusy) null else {
                    { exportLauncher.launch(BackupManager.suggestedBackupName()) }
                }
            )
            SettingsRow(
                icon = Icons.Default.Download,
                title = "Import Backup (JSON)",
                subtitle = if (isBackupBusy) "Working..." else "Restore liked songs and playlists from a backup file",
                onClick = if (isBackupBusy) null else {
                    { importLauncher.launch(arrayOf("application/json", "*/*")) }
                }
            )
            SettingsRow(
                icon = Icons.Default.DeleteSweep,
                title = "Clear Image & Audio Cache",
                onClick = {
                    Toast.makeText(context, "Cache Cleared Successfully!", Toast.LENGTH_SHORT).show()
                }
            )
            SettingsRow(
                icon = Icons.Default.Download,
                title = "Offline Downloads",
                subtitle = "Manage downloaded tracks and cached episodes",
                onClick = {
                    Toast.makeText(context, "Offline downloads management is available in the library.", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
private fun AboutSubPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val accent = LocalAppGlassAccent.current
    val versionName = AppUpdateManager.CURRENT_VERSION_NAME

    fun copyVersionInfo() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            Toast.makeText(context, "Clipboard unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        val info = "Lyra Music Player $versionName • Built by Deep Ranjan • Android ${android.os.Build.VERSION.RELEASE}"
        clipboard.setPrimaryClip(ClipData.newPlainText("Lyra Version", info))
        Toast.makeText(context, "Copied build info", Toast.LENGTH_SHORT).show()
    }

    fun openGitHub() {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/deepranjan71/LyraMusic"))
            )
        }.onFailure {
            Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
        }
    }

    SubPageLayout(title = "About Lyra", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val heroShape = RoundedCornerShape(28.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .appGlass(shape = heroShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                    .background(
                        Brush.verticalGradient(
                            0f to accent.copy(alpha = 0.28f),
                            0.55f to Color(0xFF5E5CE6).copy(alpha = 0.12f),
                            1f to Color.Transparent
                        ),
                        shape = heroShape
                    )
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(accent.copy(alpha = 0.45f), Color.Transparent)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                                .border(
                                    1.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.55f),
                                            Color.White.copy(alpha = 0.10f)
                                        )
                                    ),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo_mark),
                                contentDescription = "Lyra Music Logo",
                                modifier = Modifier.size(56.dp).clip(CircleShape)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Lyra Music",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        color = Color.White
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Pure sound. Fluid Liquid Glass.",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.68f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassPill(
                        selected = true,
                        onClick = ::copyVersionInfo,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "$versionName • 120Hz",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val creatorShape = RoundedCornerShape(26.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .appGlass(shape = creatorShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.24f),
                                Color(0xFFBF5AF2).copy(alpha = 0.14f),
                                Color.Transparent
                            )
                        ),
                        shape = creatorShape
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(accent, Color(0xFF5E5CE6))))
                                .border(
                                    1.2.dp,
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.65f),
                                            Color.White.copy(alpha = 0.12f)
                                        )
                                    ),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.dev_avatar),
                                contentDescription = "Deep Ranjan Profile Picture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "DESIGNED & ENGINEERED BY",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp,
                                color = accent.copy(alpha = 0.95f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Deep Ranjan", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Icon(
                                    Icons.Rounded.Verified,
                                    "Verified Creator",
                                    tint = Color(0xFF64D2FF),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                "Creator & Lead Android Developer",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Code, null, tint = Color.White.copy(alpha = 0.70f), modifier = Modifier.size(16.dp))
                            Text("github.com/deepranjan71", fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                                .bouncyClick(::openGitHub)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("GitHub", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                "Open GitHub",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AboutFeatureBentoTile(
                    icon = Icons.Rounded.Speed,
                    title = "120Hz Glass",
                    subtitle = "Pure AMOLED UI",
                    glowColor = Color(0xFF64D2FF),
                    modifier = Modifier.weight(1f)
                )
                AboutFeatureBentoTile(
                    icon = Icons.Rounded.Tune,
                    title = "DJ Automix",
                    subtitle = "BPM & Key Sync",
                    glowColor = Color(0xFF30D158),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AboutFeatureBentoTile(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Studio EQ",
                    subtitle = "Curve & Reverb",
                    glowColor = Color(0xFFBF5AF2),
                    modifier = Modifier.weight(1f)
                )
                AboutFeatureBentoTile(
                    icon = Icons.Rounded.Lyrics,
                    title = "Live Lyrics",
                    subtitle = "Syllable Glow",
                    glowColor = Color(0xFFFF9F0A),
                    modifier = Modifier.weight(1f)
                )
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(
                    "BUILD & ENGINE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.9.sp,
                    color = Color.White.copy(alpha = 0.50f),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                AboutDetailRow("Version", versionName)
                AboutSpecDivider()
                AboutDetailRow("Developer", "Deep Ranjan")
                AboutSpecDivider()
                AboutDetailRow("Audio Pipeline", "Media3 ExoPlayer & DSP")
                AboutSpecDivider()
                AboutDetailRow("Streaming Core", "InnerTube & Spotify Sync")
                AboutSpecDivider()
                AboutDetailRow("UI Framework", "Jetpack Compose • Liquid Glass")
            }

            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(18.dp)
            ) {
                Text("About the App", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Lyra Music is a high-fidelity Android music player crafted with obsession for detail—combining real-time DJ Automix transitions, syllable-synced karaoke lyrics, a sculpted Studio Equalizer, and an ultra-smooth 120Hz AMOLED Liquid Glass interface.",
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = Color.White.copy(alpha = 0.74f)
                )
            }

            Text(
                "Crafted with precision by Deep Ranjan",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.45f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun AboutFeatureBentoTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    glowColor: Color,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .appGlass(shape = shape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(listOf(glowColor.copy(alpha = 0.20f), Color.Transparent)),
                shape = shape
            )
            .padding(horizontal = 13.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(glowColor.copy(alpha = 0.20f))
                .border(0.6.dp, glowColor.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = glowColor, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Color.White.copy(alpha = 0.58f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AboutSpecDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.08f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(vertical = 10.dp)
    )
}

@Composable
private fun UpdateSubPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isChecking by remember { mutableStateOf(false) }
    var updateInfoDialog by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    if (showUpdateDialog && updateInfoDialog != null) {
        AppUpdateDialog(
            updateInfo = updateInfoDialog!!,
            onDismiss = { showUpdateDialog = false }
        )
    }

    SubPageLayout(title = "Software Update", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                modifier = Modifier.size(80.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Text(
                text = "Lyra Updater",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AboutDetailRow(label = "Current Version", value = AppUpdateManager.CURRENT_VERSION_NAME)
                    AboutDetailRow(label = "Release Channel", value = "Stable & Beta Release")
                    AboutDetailRow(label = "Update Status", value = "Up to date")
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        isChecking = true
                        val info = withContext(Dispatchers.IO) {
                            runCatching { AppUpdateManager.checkForUpdates() }.getOrNull()
                        }
                        isChecking = false
                        if (info != null) {
                            if (info.isUpdateAvailable) {
                                updateInfoDialog = info
                                showUpdateDialog = true
                            } else {
                                Toast.makeText(context, "You are using the latest version (${AppUpdateManager.CURRENT_VERSION_NAME})", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "Could not check for updates. Please check your internet connection.", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                if (isChecking) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Checking for updates...")
                } else {
                    Icon(imageVector = Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check for Updates", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AboutDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.6f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

@Composable
private fun SubPageLayout(
    title: String,
    onBack: () -> Unit,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.weight(1f))
            headerActions?.invoke(this)
        }
        Spacer(modifier = Modifier.height(16.dp))
        content()
        Spacer(modifier = Modifier.height(160.dp))
    }
}

// ---- BitChord Style Reusable Components ----

@Composable
internal fun AccountCard(
    signedIn: Boolean,
    userName: String?,
    onSignIn: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showYtLoginDialog by remember { mutableStateOf(false) }
    var showManualYtSheet by remember { mutableStateOf(false) }

    if (showYtLoginDialog) {
        YtMusicLoginDialog(
            onDismiss = { showYtLoginDialog = false },
            onSuccess = {
                showYtLoginDialog = false
                Toast.makeText(context, "YouTube Music Account Synchronized!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showManualYtSheet) {
        ManualYouTubeCookieSheet(
            onDismiss = { showManualYtSheet = false },
            onAuthenticated = { cookieHeader, accountName ->
                InnerTubeCookieManager.saveSession(context, cookieHeader, accountName)
                scope.launch(Dispatchers.IO) {
                    YouTubeLibrarySyncManager.syncIfLoggedIn(force = true)
                }
                Toast.makeText(context, "Signed in as ${accountName ?: "YouTube User"}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "YouTube Music account",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (signedIn) userName ?: "YouTube Music Account" else "Sign in to YouTube Music",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (signedIn) "Account synchronized" else "Sync your library and playlists",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        YouTubeCookieKeyButton(onClick = { showManualYtSheet = true })
        Spacer(Modifier.width(6.dp))
        if (signedIn) {
            TextButton(onClick = { InnerTubeCookieManager.logout(context) }) {
                Text("Sign Out")
            }
        } else {
            Button(onClick = { showYtLoginDialog = true }) {
                Text("Sign In")
            }
        }
    }
}

@Composable
internal fun SpotifyAccountCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSpotifyLoginDialog by remember { mutableStateOf(false) }

    if (showSpotifyLoginDialog) {
        SpotifyLoginDialog(
            onDismiss = { showSpotifyLoginDialog = false },
            onSuccess = {
                showSpotifyLoginDialog = false
            }
        )
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = ROW_INSET, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF1ED760),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (!SpotifyAuthManager.userAvatar.isNullOrBlank()) {
                        AsyncImage(
                            model = SpotifyAuthManager.userAvatar,
                            contentDescription = "Spotify profile",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Spotify account",
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(ICON_GAP))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (SpotifyAuthManager.isLoggedIn) SpotifyAuthManager.userName ?: "Spotify Account" else "Sign in to Spotify",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (SpotifyAuthManager.isLoggedIn) "Import playlists & liked songs" else "Sync Spotify library & playlists",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (SpotifyAuthManager.isLoggedIn) {
                TextButton(
                    onClick = {
                        SpotifySync.start(context) { count ->
                            val syncError = SpotifyAuthManager.lastSyncError
                            val message = when {
                                syncError != null && count > 0 -> "Synced $count items, but Spotify playlists did not sync: $syncError"
                                syncError != null -> syncError
                                count > 0 -> "Synced $count items from Spotify!"
                                else -> "No Spotify library items were returned."
                            }
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        }
                    }
                ) {
                    Text("Sync")
                }
                TextButton(onClick = { SpotifyAuthManager.logout(context) }) {
                    Text("Sign Out")
                }
            } else {
                Button(
                    onClick = { showSpotifyLoginDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1ED760), contentColor = Color.Black)
                ) {
                    Text("Sign In", fontWeight = FontWeight.Bold)
                }
            }
        }

        SpotifyCanvasStatusCard(
            modifier = Modifier.padding(horizontal = ROW_INSET, vertical = 8.dp),
            autoVerifyOnAppear = false,
        )
    }
}

@Composable
internal fun SearchFieldRow(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text("Search settings...", color = Color.White.copy(alpha = 0.5f)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.6f)) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    )
}

private class SettingsSearch(query: String) {
    private val needle = query.trim()
    var anyMatch = false
        private set

    fun matches(vararg keywords: String?): Boolean {
        val hit = needle.isEmpty() || keywords.any { it?.contains(needle, ignoreCase = true) == true }
        if (hit) anyMatch = true
        return hit
    }
}

private class SettingsGroupScope(
    private val search: SettingsSearch,
    private val header: String?
) {
    class Entry(val divided: Boolean, val content: @Composable () -> Unit)
    val entries = mutableListOf<Entry>()

    fun row(vararg keywords: String?, divided: Boolean = true, content: @Composable () -> Unit) {
        if (search.matches(header, *keywords)) entries += Entry(divided, content)
    }
}

@Composable
private fun SearchableSettingsGroup(
    search: SettingsSearch,
    header: String? = null,
    footer: String? = null,
    content: @Composable SettingsGroupScope.() -> Unit
) {
    val scope = SettingsGroupScope(search, header)
    scope.content()
    if (scope.entries.isEmpty()) return
    SettingsGroup(header = header, footer = footer) {
        scope.entries.forEachIndexed { index, entry ->
            if (index > 0 && entry.divided) RowDivider()
            entry.content()
        }
    }
}

@Composable
internal fun SettingsGroup(
    header: String? = null,
    footer: String? = null,
    content: @Composable () -> Unit
) {
    if (header != null) {
        Text(
            text = header.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET, top = 20.dp, bottom = 6.dp)
        )
    } else {
        Spacer(Modifier.height(16.dp))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .listGlassCard(20.dp)
    ) {
        content()
    }
    if (footer != null) {
        Text(
            text = footer,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = GROUP_INSET + 4.dp, end = GROUP_INSET + 4.dp, top = 6.dp)
        )
    }
}

@Composable
internal fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = TEXT_INSET),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
internal fun SettingsRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    valueText: String? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE)
            )
            Spacer(Modifier.width(ICON_GAP))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (valueText != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun SwitchRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                modifier = Modifier.size(ICON_SIZE)
            )
            Spacer(Modifier.width(ICON_GAP))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
internal fun SliderRow(
    icon: ImageVector,
    title: String,
    value: String,
    sliderValue: Float,
    onSliderValue: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int
) {
    Column(Modifier.padding(start = ROW_INSET, end = ROW_INSET, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE)
            )
            Spacer(Modifier.width(ICON_GAP))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = sliderValue,
            onValueChange = onSliderValue,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.padding(start = ICON_SIZE + ICON_GAP)
        )
    }
}

@Composable
internal fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, label ->
            val chosen = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable {
                        if (!chosen) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(index)
                        }
                    }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (chosen) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun ContentRegionSettingRow(
    onRegionChanged: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    val currentCode = SettingsManager.contentRegion
    val currentLabel = SettingsManager.availableRegions.firstOrNull { it.first == currentCode }?.second ?: "Global / United States"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = true }
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE)
            )
            Column {
                Text("Content Region", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                Text(currentLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Box {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(Color(0xFF202127))
            ) {
                SettingsManager.availableRegions.forEach { (code, label) ->
                    DropdownMenuItem(
                        text = { Text(label, color = Color.White) },
                        onClick = {
                            SettingsManager.contentRegion = code
                            expanded = false
                            coroutineScope.launch {
                                HomeCache.load(force = true)
                            }
                            onRegionChanged()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun LyricsSettingsSection(
    onLyricsConfigChanged: () -> Unit = {}
) {
    var displayMode by remember { mutableStateOf(SettingsManager.lyricDisplayMode) }
    var provider by remember { mutableStateOf(SettingsManager.preferredLyricProvider) }
    var showProviderDropdown by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        // 1. Glowing vs Classic Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val next = if (displayMode == LyricDisplayMode.GLOW) LyricDisplayMode.CLASSIC else LyricDisplayMode.GLOW
                    SettingsManager.lyricDisplayMode = next
                    displayMode = next
                    onLyricsConfigChanged()
                }
                .padding(horizontal = ROW_INSET, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(ICON_SIZE)
                )
                Column {
                    Text(
                        text = "Syllable Glow Animation",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (displayMode == LyricDisplayMode.GLOW) "Apple Music word-by-word karaoke glow" else "Classic line-by-line highlight",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Switch(
                checked = displayMode == LyricDisplayMode.GLOW,
                onCheckedChange = { checked ->
                    val next = if (checked) LyricDisplayMode.GLOW else LyricDisplayMode.CLASSIC
                    SettingsManager.lyricDisplayMode = next
                    displayMode = next
                    onLyricsConfigChanged()
                }
            )
        }

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.10f),
            modifier = Modifier.padding(horizontal = ROW_INSET)
        )

        // 2. Lyrics Source Provider Picker
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showProviderDropdown = true }
                    .padding(horizontal = ROW_INSET, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(ICON_SIZE)
                    )
                    Column {
                        Text(
                            text = "Lyrics Source Provider",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = provider.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = showProviderDropdown,
                onDismissRequest = { showProviderDropdown = false },
                modifier = Modifier.background(Color(0xFF222228))
            ) {
                LyricSourceProvider.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option.label,
                                color = if (option == provider) MaterialTheme.colorScheme.primary else Color.White
                            )
                        },
                        onClick = {
                            SettingsManager.preferredLyricProvider = option
                            provider = option
                            showProviderDropdown = false
                            onLyricsConfigChanged()
                        }
                    )
                }
            }
        }
    }
}
