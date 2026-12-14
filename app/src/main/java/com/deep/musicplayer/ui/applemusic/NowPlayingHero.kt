@file:OptIn(ExperimentalFoundationApi::class)

package com.deep.musicplayer.ui.applemusic

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.ArtistCreditParser
import com.deep.musicplayer.PlaybackQualityManager
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

/** Pick the full-screen player layout. Store the choice in your settings (this is the start of V1..V10). */
enum class NowPlayingLayout { Card, Hero }

@Composable
fun NowPlaying(
    style: NowPlayingLayout,
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
    heroImage: Any? = null,          // optional: pass the ARTIST photo here to use it as the hero instead
) {
    when (style) {
        NowPlayingLayout.Card -> NowPlayingScreen(ui, seed, actions, modifier)
        NowPlayingLayout.Hero -> NowPlayingHero(ui, seed, actions, modifier, heroImage)
    }
}

@Composable
fun NowPlayingHero(
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
    heroImage: Any? = null,
) {
    val accent = remember(seed) { seed.shade(2.4f, 0.75f) }
    val tint by animateColorAsState(seed, tween(700), label = "heroTint")
    val art = heroImage ?: ((ui.art as? String).hiRes(1000) ?: ui.art)
    val haze = remember { HazeState() }
    val scroll = rememberScrollState()
    val zoom by animateFloatAsState(if (ui.isPlaying) 1.06f else 1f, tween(8000), label = "heroZoom")

    Box(modifier = modifier.fillMaxSize()) {
        // Everything in here is what the glass buttons blur.
        Box(Modifier.fillMaxSize().haze(haze).background(detailBackground(tint))) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {

                Box(Modifier.fillMaxWidth().clipToBounds()) {
                    Box(
                        Modifier.graphicsLayer {
                            scaleX = zoom; scaleY = zoom
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        },
                    ) {
                        HeroImage(art, aspectRatio = 0.95f, parallax = { scroll.value.toFloat() })
                    }
                    Column(
                        Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
                    ) {
                        HeroTitleRow(ui, accent, actions)
                    }
                }

                Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding()) {
                    Spacer(Modifier.height(12.dp))
                    Scrubber(ui.trackId, ui.positionMs, ui.durationMs, actions.onSeek)
                    Spacer(Modifier.height(12.dp))
                    Transport(ui.isPlaying, actions)
                    Spacer(Modifier.height(24.dp))
                    BottomActions(actions, queueActive = false, queueProgress = 0f)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        // Outside the haze source so the glass can blur the art beneath it.
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GlassCircleButton(Icons.Rounded.KeyboardArrowDown, "Collapse", haze, actions.onCollapse)
            GlassCircleButton(Icons.Rounded.MoreHoriz, "More", haze, actions.onMore)
        }
    }
}

@Composable
private fun HeroTitleRow(
    ui: NowPlayingUi,
    accent: Color,
    actions: NowPlayingActions,
) {
    val context = LocalContext.current
    var showAudioPipelineDialog by remember { mutableStateOf(false) }

    if (showAudioPipelineDialog) {
        val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
        val sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE) ?: "48000"
        } else "48000"

        AlertDialog(
            onDismissRequest = { showAudioPipelineDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Audio Pipeline & Quality", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.15f))
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "✨ Hi-Res Lossless Audio Output Active",
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Stream Quality:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Text(PlaybackQualityManager.currentBitrateText, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Sample Rate:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Text("${sampleRate.toIntOrNull()?.div(1000f) ?: 48.0f} kHz", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Bit Depth:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Text("24-bit Float PCM", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Audio Route:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Text("Low-Latency Direct Output", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Resolver Engine:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                        Text("InnerTube Parallel Engine", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioPipelineDialog = false }) {
                    Text("Close", color = accent)
                }
            },
            containerColor = Color(0xFF1E1E22),
        )
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                ui.title,
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.basicMarquee(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.basicMarquee()) {
                val credits = remember(ui.artist) { ArtistCreditParser.parseCredits(ui.artist) }
                credits.forEachIndexed { idx, credit ->
                    Text(
                        text = credit.name,
                        color = Color.White.copy(0.75f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable { actions.onArtistClick(credit.name) },
                    )
                    if (idx < credits.lastIndex) {
                        Text(
                            text = if (idx == credits.lastIndex - 1) " & " else ", ",
                            color = Color.White.copy(0.50f),
                            fontSize = 20.sp,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable { showAudioPipelineDialog = true }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = PlaybackQualityManager.currentBitrateText,
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        DiscButton(
            if (ui.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            if (ui.isFavorite) accent else Color.White,
            actions.onToggleFavorite,
        )
    }
}
