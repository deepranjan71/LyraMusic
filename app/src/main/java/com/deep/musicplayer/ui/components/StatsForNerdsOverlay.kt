package com.deep.musicplayer.ui.components

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.PlaybackQualityManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.automix.AnalysisCache
import com.deep.musicplayer.automix.AutoMixVisualFeed
import com.deep.musicplayer.automix.AutomixCompatibilityAnalyzer
import com.deep.musicplayer.automix.AutomixEngine
import com.deep.musicplayer.automix.TrackAnalysis
import com.deep.musicplayer.ui.applemusic.NowPlayingUi
import java.util.Locale

@Composable
fun StatsForNerdsOverlay(
    ui: NowPlayingUi,
    accent: Color,
    modifier: Modifier = Modifier
) {
    if (!SettingsManager.isStatsForNerdsEnabled) return

    val context = LocalContext.current
    var isExpanded by remember { mutableStateOf(true) }

    // Live state observables
    val visualState by AutoMixVisualFeed.state.collectAsState()
    val trigger = AnalysisCache.updateTrigger

    val currentTrack = QueueManager.currentTrack
    val nextTrack = QueueManager.peekNext()

    val currentAnalysis = remember(ui.trackId, currentTrack?.id, trigger) {
        currentTrack?.let { AnalysisCache.get(it.id) ?: AutomixEngine.analyzeTrack(it) }
    }
    val nextAnalysis = remember(nextTrack?.id, trigger) {
        nextTrack?.let { AnalysisCache.get(it.id) ?: AutomixEngine.analyzeTrack(it) }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val sampleRateText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val sr = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
        if (sr != null) "${sr.toIntOrNull()?.div(1000f) ?: 48.0f} kHz" else "48.0 kHz"
    } else "48.0 kHz"

    val bitrateText = PlaybackQualityManager.currentBitrateText.ifBlank { "AAC 256kbps" }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0F1117).copy(alpha = 0.92f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // Header bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { isExpanded = !isExpanded }
                ) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = "Stats",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Stats for Nerds",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color.White,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (visualState?.mixActive == true) Color(0xFF00E676) else accent)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { isExpanded = !isExpanded },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Toggle Expand",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { SettingsManager.toggleStatsForNerds(false) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Stats",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .padding(top = 8.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // SECTION 1: SONG & AUDIO QUALITY
                    StatSectionHeader(title = "AUDIO PIPELINE & QUALITY", accent = accent)

                    StatRow("Codec / Bitrate", bitrateText)
                    StatRow("Sample Rate", "$sampleRateText • Stereo • 24-bit Float PCM")
                    StatRow("Stream Engine", "InnerTube Resolver (${SettingsManager.streamClient})")
                    StatRow("Track ID", ui.trackId.ifBlank { "N/A" })
                    StatRow(
                        "Position / Duration",
                        "${formatTime(ui.positionMs)} / ${formatTime(ui.durationMs)}"
                    )
                    val bestPartStr = remember(ui.trackId, currentTrack?.id) {
                        val trk = currentTrack ?: Track(id = ui.trackId, title = ui.title, artist = ui.artist, thumbnailUrl = "", durationMs = ui.durationMs)
                        val ms = BestPartCalculator.calculateBestPartMs(trk)
                        if (ms > 0L) formatTime(ms) else "0:30"
                    }
                    StatRow("Best Part", bestPartStr)
                    StatRow(
                        "Network Mode",
                        if (SettingsManager.isWifiOnlyStreaming) "WiFi Only" else "Cellular + WiFi"
                    )

                    // SECTION 2: AUTOMIX & DJ TRANSITION INFO
                    StatSectionHeader(title = "AUTOMIX & DJ METRICS", accent = accent)

                    StatRow(
                        "Automix Status",
                        if (SettingsManager.isAutomixEnabled) {
                            "ENABLED [Phase: ${visualState?.phase?.name ?: "IDLE"}]"
                        } else {
                            "DISABLED"
                        }
                    )

                    val currentKeyStr = currentAnalysis?.key?.let { key ->
                        val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(key)
                        if (camelot != null) "$key ($camelot)" else key
                    } ?: "N/A"

                    StatRow(
                        "Current Track Tempo",
                        if (currentAnalysis != null && currentAnalysis.status == TrackAnalysis.STATUS_READY) {
                            "${String.format(Locale.US, "%.1f", currentAnalysis.bpm)} BPM | Key: $currentKeyStr"
                        } else {
                            "Analyzing audio..."
                        }
                    )

                    if (currentAnalysis != null && currentAnalysis.status == TrackAnalysis.STATUS_READY) {
                        StatRow(
                            "Confidence & Vocals",
                            "Beat: ${(currentAnalysis.beatConfidence * 100).toInt()}% | Key: ${(currentAnalysis.keyConfidence * 100).toInt()}% | Vocals: ${(currentAnalysis.vocalProbability * 100).toInt()}%"
                        )
                    }

                    if (nextTrack != null) {
                        val nextKeyStr = nextAnalysis?.key?.let { key ->
                            val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(key)
                            if (camelot != null) "$key ($camelot)" else key
                        } ?: "N/A"

                        StatRow("Next Track", nextTrack.title)
                        StatRow(
                            "Next Track Tempo",
                            if (nextAnalysis != null && nextAnalysis.status == TrackAnalysis.STATUS_READY) {
                                "${String.format(Locale.US, "%.1f", nextAnalysis.bpm)} BPM | Key: $nextKeyStr"
                            } else {
                                "Analyzing next track..."
                            }
                        )

                        if (currentAnalysis?.status == TrackAnalysis.STATUS_READY && nextAnalysis?.status == TrackAnalysis.STATUS_READY) {
                            val match = AutomixCompatibilityAnalyzer.scoreTransition(currentAnalysis, nextAnalysis)
                            val percent = (match.totalScore * 100).toInt()
                            val reason = match.reasons.firstOrNull() ?: "Harmonic Mix"
                            StatRow("Harmonic Match Score", "$percent% ($reason)")
                        }
                    } else {
                        StatRow("Next Track", "None in Queue")
                    }

                    StatRow(
                        "Transition Rules",
                        "Fade: ${SettingsManager.crossfadeDurationSec}s | Handoff: ${(SettingsManager.handoffFraction * 100).toInt()}% | Delay: ${SettingsManager.fallbackFadeTimeoutMs}ms"
                    )

                    if (visualState != null) {
                        val v = visualState!!
                        StatRow("Outgoing", v.outgoing.title.ifBlank { "N/A" })
                        StatRow("Incoming", v.incoming.title.ifBlank { "N/A" })
                        StatRow(
                            "Live Crossfade",
                            "Overlap: ${String.format(Locale.US, "%.2fs", v.audioSeconds)} | Art Progress: ${(v.artworkProgress * 100).toInt()}%"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatSectionHeader(title: String, accent: Color) {
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = title,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = accent,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 0.5.sp
    )
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.60f),
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.42f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.95f),
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.58f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}
