@file:OptIn(ExperimentalFoundationApi::class)

package com.deep.musicplayer.ui.applemusic

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.deep.musicplayer.canvas.OpenTuneCanvas
import com.deep.musicplayer.ui.player.CanvasArtworkPlayer
import com.deep.musicplayer.ui.player.CanvasContentMode
import com.deep.musicplayer.ui.player.MusicVideoEngine
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.TogetherSessionManager
import com.deep.musicplayer.automix.AutoMixVisualFeed
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.deep.musicplayer.ui.theme.Motion
import androidx.compose.material.icons.filled.Earbuds
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.collectAsState
import com.deep.musicplayer.cleanYouTubeArt
import com.deep.musicplayer.lyrics.EnhancedLrcParser
import com.deep.musicplayer.lyrics.SyllableLyricLine
import com.deep.musicplayer.lyrics.WordTimestamp
import com.deep.musicplayer.ui.components.AppleMusicAnimatedArtwork
import com.deep.musicplayer.ui.components.AppleMusicFluidBackdrop
import com.deep.musicplayer.ui.components.AppleMusicTactileArtwork
import com.deep.musicplayer.ui.components.StatsForNerdsOverlay
import com.deep.musicplayer.ui.lyrics.AppleMusicSyllableLine
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.AppleMusicSlider
import com.deep.musicplayer.ArtistCreditParser
import kotlin.math.roundToInt
import com.deep.musicplayer.LrcLine
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.PlaybackQualityManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.YouTubeRepository
import com.deep.musicplayer.automix.AnalysisCache
import com.deep.musicplayer.automix.AutomixCompatibilityAnalyzer
import com.deep.musicplayer.automix.AutomixEngine
import com.deep.musicplayer.automix.TrackAnalysis
import com.deep.musicplayer.openAudioOutputSwitcher
import com.deep.musicplayer.ui.player.AndroidMusicVideo
import com.deep.musicplayer.ui.player.MusicVideoOverlay
import com.deep.musicplayer.ui.player.CanvasArtwork
import com.deep.musicplayer.ui.player.CanvasArtworkPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

// ---------- Inputs ----------

data class NextUp(val trackId: String, val title: String, val art: Any?)

data class NowPlayingUi(
    val trackId: String,
    val title: String,
    val artist: String,
    val art: Any?,
    val isPlaying: Boolean,
    val positionMs: Long = 0L,
    val durationMs: Long,
    val isFavorite: Boolean = false,
    val next: NextUp? = null,
    val sourceSubtitle: String = "Quick picks",
    val positionProvider: () -> Long = { positionMs },
)

data class NowPlayingActions(
    val onPlayPause: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onSeek: (Long) -> Unit = {},
    val onToggleFavorite: () -> Unit = {},
    val onArtistClick: (String) -> Unit = {},
    val onMore: () -> Unit = {},
    val onLyrics: () -> Unit = {},
    val onDevices: () -> Unit = {},
    val onQueue: () -> Unit = {},
    val onEqualizer: () -> Unit = {},
    val onCollapse: () -> Unit = {},
    val onHome: () -> Unit = {},
    val onSearch: () -> Unit = {},
)

// ---------- Screen ----------

@Composable
fun NowPlayingScreen(
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    modifier: Modifier = Modifier,
    immersiveArtwork: Boolean = false,
    sharedArtwork: Boolean = false,
    /** 0f = normal player, 1f = queue mode (art shrinks into the header, queue list fills the space). */
    queueProgress: Float = 0f,
    /** Reports the window position of the small-artwork slot so the shared artwork can morph into it. */
    onQueueArtSlot: (Offset) -> Unit = {},
    queueContent: @Composable () -> Unit = {},
) {
    val accent = remember(seed) { seed.shade(2.4f, 0.75f) }
    val visualState by AutoMixVisualFeed.state.collectAsState()
    val bigArt = (ui.art as? String).hiRes(900) ?: ui.art
    var canvasVideoUrl by remember(ui.trackId) { mutableStateOf<String?>(null) }
    var showMusicVideo by remember { mutableStateOf(false) }

    LaunchedEffect(ui.trackId, ui.title, ui.artist) {
        if (ui.trackId.isBlank()) {
            canvasVideoUrl = null
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            try {
                val canvas = OpenTuneCanvas.getBySongArtist(ui.title, ui.artist)
                val canvasUrl = canvas?.preferredAnimationUrl
                if (!canvasUrl.isNullOrBlank()) {
                    canvasVideoUrl = canvasUrl
                } else if (ui.trackId.startsWith("yt_")) {
                    val resolved = YouTubeRepository.resolveStreamDetails(ui.trackId)
                    if (resolved != null && resolved.url.isNotBlank() && resolved.url.contains(".mp4")) {
                        canvasVideoUrl = resolved.url
                    }
                }
            } catch (e: Exception) {
                Log.w("NowPlayingScreen", "Failed to resolve video canvas: ${e.message}")
            }
        }
    }

    val isImmersiveActive = immersiveArtwork || !canvasVideoUrl.isNullOrBlank()
    val heroProgress by animateFloatAsState(
        targetValue = if (isImmersiveActive && bigArt != null) 1f else 0f,
        animationSpec = tween(420),
        label = "fullBleedArtwork",
    )
    val density = LocalDensity.current
    val statusBarHeight = with(density) { WindowInsets.statusBars.getTop(this).toDp() }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize()
    ) {
        val statusInset = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val navigationInset = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val availablePlayerHeight = maxHeight - statusInset - navigationInset
        val artWidth = minOf(
            (maxWidth - 40.dp).coerceAtLeast(0.dp),
            (availablePlayerHeight - 530.dp).coerceAtLeast(120.dp),
        )
        val heroHeight = statusBarHeight + 54.dp + artWidth + 26.dp

        AmbientBackdrop(bigArt, seed, isImmersiveActive, canvasVideoUrl)
        if (heroProgress > 0f) {
            HeroImage(
                model = bigArt,
                aspectRatio = (maxWidth / heroHeight).coerceAtLeast(0.1f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer { alpha = heroProgress * (1f - queueProgress.coerceIn(0f, 1f)) },
            )
        }

        val q = queueProgress.coerceIn(0f, 1f)
        val queueOpen = q > 0f

        // Full-screen queue: scrubber / transport / volume / lyrics all fold away completely,
        // so the list gets the whole screen between the header and the bottom edge.
        val controlsFraction: () -> Float = { q }

        // With q == 0 these are equal gaps (== Arrangement.SpaceEvenly). As q -> 1 the gaps vanish
        // and the queue list (weight) takes all the free space, so the layout morphs continuously.
        val gapW = (1f - q).coerceAtLeast(0.0001f)
        val listW = (q * 6f).coerceAtLeast(0.0001f)

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val gap: @Composable () -> Unit = { Spacer(Modifier.weight(gapW)) }
            val fadeAway = if (queueOpen) Modifier.collapseVertically { q } else Modifier

            gap()

            // 1. Top Drag Handle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = actions.onCollapse
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(width = 36.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(0.35f))
                )
            }

            if (visualState?.mixActive == true) {
                val vState = visualState!!
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF00E676).copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF00E676),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "⚡ Automix Mixing: ${vState.outgoing.title} ➔ ${vState.incoming.title}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            gap()

            // 2. Artwork (shrinks to nothing in queue mode; the small art lives in the title row)
            Box(
                Modifier
                    .width(artWidth)
                    .height(artWidth * (1f - q))
                    .graphicsLayer { alpha = 1f - heroProgress },
                contentAlignment = Alignment.Center
            ) {
                if (!sharedArtwork) {
                    Artwork(bigArt, ui.isPlaying, seed, canvasVideoUrl, showMusicVideo = showMusicVideo, trackId = ui.trackId)
                }
            }

            gap()

            // 2.5 Live Automix Status & Audio Quality Info Line
            Box(fadeAway) {
                AutomixAudioPipelineInfoRow(
                    ui = ui,
                    accent = accent
                )
            }

            // 2.6 "Best Part" Pill Button
            var bestPartMs by remember(ui.trackId) { mutableLongStateOf(0L) }
            LaunchedEffect(ui.trackId, ui.title, ui.artist) {
                val currentTrack = QueueManager.currentTrack
                val trk = currentTrack ?: Track(id = ui.trackId, title = ui.title, artist = ui.artist, thumbnailUrl = "", durationMs = ui.durationMs)
                val lines = LyricsRepository.getSyncedLyrics(ui.title, ui.artist)
                val bestStart = BestPartCalculator.resolveAndCalculate(trk, lines)
                bestPartMs = bestStart.startMs
            }

            Box(fadeAway) {
                Surface(
                    onClick = {
                        val seekTarget = if (bestPartMs > 0L) bestPartMs else 30_000L
                        actions.onSeek(seekTarget)
                    },
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Best Part",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            gap()

            // 3. Track Title, Artist Name & More (...) Button  (doubles as the queue header)
            TitleRow(
                ui, accent, actions,
                queueProgress = q,
                onArtSlot = onQueueArtSlot,
                fallbackArt = if (sharedArtwork) null else bigArt,
            )

            // 4. Single-line Lyrics Snippet Preview with Smart Audio Waveform Alignment
            InlineSingleLineLyricRow(
                title = ui.title,
                artist = ui.artist,
                positionMs = ui.positionMs,
                positionProvider = ui.positionProvider,
                trackId = ui.trackId,
                onClick = actions.onLyrics,
                modifier = fadeAway,
                gap = gap,
            )

            gap()

            // 4.5 INLINE QUEUE (replaces the artwork area, Apple Music style)
            if (queueOpen) {
                Box(
                    Modifier
                        .weight(listW)
                        .fillMaxWidth()
                        .clipToBounds()
                        // rides up from the bottom edge of the screen
                        .graphicsLayer {
                            alpha = (q * 3f).coerceAtMost(1f)
                            translationY = (1f - q) * size.height
                        }
                ) { queueContent() }
            }

            // 5. Scrubber Progress Track + Time Labels
            Box(
                if (queueOpen) Modifier.collapseVertically(fraction = controlsFraction) else Modifier
            ) { Scrubber(trackId = ui.trackId, positionMs = ui.positionMs, durationMs = ui.durationMs, onSeek = actions.onSeek, positionProvider = ui.positionProvider) }

            gap()

            // 6. Transport Controls (Rewind, Play/Pause, Fast-Forward)
            Box(
                if (queueOpen) Modifier.collapseVertically(fraction = controlsFraction) else Modifier
            ) { Transport(ui.isPlaying, actions) }

            gap()

            // 7. System Volume Slider Row
            Box(fadeAway) { SystemVolumeRow(accent) }

            gap()

            // 8. Bottom Action Dock (Lyrics, Headphones/Person Pill, Queue) + Device Name
            Box(fadeAway) {
                BottomActions(
                    actions,
                    queueActive = q > 0.5f,
                    queueProgress = q,
                    showMusicVideo = showMusicVideo,
                    onToggleVideo = {
                        showMusicVideo = !showMusicVideo
                        Log.d("NowPlayingScreen", "Video toggle clicked, new state: $showMusicVideo")
                    }
                )
            }

            gap()
        }

        if (SettingsManager.isStatsForNerdsEnabled) {
            StatsForNerdsOverlay(
                ui = ui,
                accent = accent,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 44.dp, start = 12.dp, end = 12.dp)
            )
        }
    }
}

/**
 * Shrinks this item's height by [fraction] (0 = natural size, 1 = gone) and fades it out.
 * Reads [fraction] in layout/draw only, so animating it never recomposes.
 */
private fun Modifier.collapseVertically(
    onNaturalHeight: ((Int) -> Unit)? = null,
    fraction: () -> Float,
): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        onNaturalHeight?.invoke(placeable.height)
        val h = (placeable.height * (1f - fraction())).roundToInt().coerceAtLeast(0)
        layout(placeable.width, h) { placeable.place(0, 0) }
    }
    .clipToBounds()
    .graphicsLayer { alpha = 1f - fraction() }

// ---------- Pieces ----------

@Composable
private fun AmbientBackdrop(art: Any?, seed: Color, immersive: Boolean, videoUrl: String? = null) {
    Box(Modifier.fillMaxSize()) {
        if (!videoUrl.isNullOrBlank()) {
            CanvasArtworkPlayer(
                canvas = CanvasArtwork(url = videoUrl),
                isPlaying = true,
                modifier = Modifier.fillMaxSize(),
                bottomFade = 0.5f,
                contentMode = CanvasContentMode.CROP
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
            )
        } else {
            AppleMusicFluidBackdrop(
                dominantColor = seed,
                secondaryColor = seed.shade(0.4f)
            )
        }
    }
}

/** Shrinks when paused and springs back when playing, like Apple Music. */
@Composable
private fun Artwork(
    art: Any?,
    playing: Boolean,
    seed: Color,
    videoUrl: String? = null,
    showMusicVideo: Boolean = false,
    trackId: String = ""
) {
    val artUrlStr = art?.toString().orEmpty()
    val effectiveVideoUrl = videoUrl ?: artUrlStr.takeIf { it.contains(".mp4") || it.contains(".m3u8") }
    val boxModifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1f)

    Box(
        modifier = boxModifier,
        contentAlignment = Alignment.Center
    ) {
        // 1) Artwork layer: always present underneath
        if (!effectiveVideoUrl.isNullOrBlank()) {
            AppleMusicAnimatedArtwork(
                staticArtworkUrl = art?.toString(),
                videoCanvasUrl = effectiveVideoUrl,
                isPlaying = playing,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(26.dp)
            )
        } else {
            AppleMusicTactileArtwork(
                artworkUrl = art?.toString(),
                isPlaying = playing,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2) Music video layer: on top, fades in after the first frame
        if (showMusicVideo && trackId.isNotBlank()) {
            val cleanId = trackId.removePrefix("yt_").removePrefix("ytid://")
            AndroidMusicVideo(
                videoId = cleanId,
                fit = true,
                onRenderedChanged = {},
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(26.dp))
            )
            MusicVideoOverlay(
                videoId = cleanId,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun AutomixAudioPipelineInfoRow(
    ui: NowPlayingUi,
    accent: Color
) {
    val context = LocalContext.current
    var showAudioPipelineDialog by remember { mutableStateOf(false) }

    val currentTrack = QueueManager.currentTrack
    val nextTrack = QueueManager.peekNext()

    // Observe updateTrigger so analysis updates refresh UI live
    val trigger = AnalysisCache.updateTrigger

    val currentAnalysis = remember(ui.trackId, trigger) {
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

    if (showAudioPipelineDialog) {
        AudioPipelineDialog(accent = accent, sampleRateText = sampleRateText) {
            showAudioPipelineDialog = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { showAudioPipelineDialog = true }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Line 1: SampleRate • Bitrate • Stereo
        Text(
            text = "$sampleRateText • $bitrateText • Stereo",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Line 2: Live Automix Updates
        if (SettingsManager.isAutomixEnabled) {
            val thisSongText = if (currentAnalysis == null || currentAnalysis.status == TrackAnalysis.STATUS_PENDING) {
                "analysing..."
            } else {
                val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(currentAnalysis.key) ?: currentAnalysis.key
                "${currentAnalysis.bpm.toInt()} BPM ($camelot)"
            }

            val nextSongText = if (nextTrack == null) {
                "none"
            } else if (nextAnalysis == null || nextAnalysis.status == TrackAnalysis.STATUS_PENDING) {
                "analysing..."
            } else {
                val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(nextAnalysis.key) ?: nextAnalysis.key
                "${nextAnalysis.bpm.toInt()} BPM ($camelot)"
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Automix • this song: $thisSongText • next: $nextSongText",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.60f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AudioPipelineDialog(
    accent: Color,
    sampleRateText: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Audio Pipeline & Quality", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.15f))
                        .padding(12.dp)
                ) {
                    Text(
                        text = "✨ Hi-Res Lossless Audio Output Active",
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Stream Quality:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    Text(PlaybackQualityManager.currentBitrateText, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Sample Rate:", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    Text(sampleRateText, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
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
            TextButton(onClick = onDismiss) {
                Text("Close", color = accent)
            }
        },
        containerColor = Color(0xFF1E1E22)
    )
}

@Composable
private fun TitleRow(
    ui: NowPlayingUi,
    accent: Color,
    actions: NowPlayingActions,
    queueProgress: Float = 0f,
    onArtSlot: (Offset) -> Unit = {},
    fallbackArt: Any? = null,
) {
    val titleSize = (26f - 9f * queueProgress).sp
    val artistSize = (18f - 3f * queueProgress).sp
    val context = LocalContext.current
    var showAudioPipelineDialog by remember { mutableStateOf(false) }

    if (showAudioPipelineDialog) {
        val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
        val sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE) ?: "48000"
        } else "48000"

        AudioPipelineDialog(accent = accent, sampleRateText = "${sampleRate.toIntOrNull()?.div(1000f) ?: 48.0f} kHz") {
            showAudioPipelineDialog = false
        }
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Slot the artwork shrinks into when the queue opens
        if (queueProgress > 0f) {
            Box(
                Modifier
                    .size(56.dp * queueProgress)
                    .onGloballyPositioned { onArtSlot(it.positionInRoot()) }
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = actions.onQueue)
            ) {
                if (fallbackArt != null) {
                    AsyncImage(
                        model = fallbackArt,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = queueProgress },
                    )
                }
            }
            Spacer(Modifier.width(12.dp * queueProgress))
        }
        Column(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = ui.trackId to ui.title,
                transitionSpec = {
                    (fadeIn(Motion.fade(380)) + slideInVertically { it / 8 })
                        .togetherWith(fadeOut(Motion.fade(280)) + slideOutVertically { -it / 10 })
                        .using(SizeTransform(clip = false))
                },
                label = "titleAnimation"
            ) { (_, title) ->
                Text(
                    title, color = Color.White, fontSize = titleSize, fontWeight = FontWeight.Bold,
                    maxLines = 1, modifier = Modifier.basicMarquee(),
                )
            }
            AnimatedContent(
                targetState = ui.trackId to ui.artist,
                transitionSpec = {
                    (fadeIn(Motion.fade(420)) + slideInVertically { it / 8 })
                        .togetherWith(fadeOut(Motion.fade(300)) + slideOutVertically { -it / 10 })
                        .using(SizeTransform(clip = false))
                },
                label = "artistAnimation"
            ) { (_, artist) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.basicMarquee()) {
                    val credits = remember(artist) { ArtistCreditParser.parseCredits(artist) }
                    credits.forEachIndexed { idx, credit ->
                        Text(
                            text = credit.name,
                            color = Color.White.copy(0.70f),
                            fontSize = artistSize,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { actions.onArtistClick(credit.name) }
                        )
                        if (idx < credits.lastIndex) {
                            Text(
                                text = if (idx == credits.lastIndex - 1) " & " else ", ",
                                color = Color.White.copy(0.50f),
                                fontSize = artistSize
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { showAudioPipelineDialog = true }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = PlaybackQualityManager.currentBitrateText,
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        DiscButton(
            if (ui.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            if (ui.isFavorite) accent else Color.White, actions.onToggleFavorite,
        )
        Spacer(Modifier.width(10.dp))
        DiscButton(Icons.Rounded.MoreHoriz, Color.White, actions.onMore)
    }
}

@Composable
internal fun DiscButton(
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(0.18f))
            .bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
}

@Composable
internal fun Scrubber(
    trackId: String,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    onSeek: (Long) -> Unit = {},
    positionProvider: () -> Long = { positionMs },
) {
    val currentPosMs = positionProvider()
    var sliderValue by remember(trackId) { mutableStateOf<Float?>(null) }
    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
    val currentPosition = (currentPosMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val displayFraction = sliderValue ?: currentPosition
    val shownMs = (displayFraction * safeDuration).toLong()

    val remainingMs = (durationMs - currentPosMs).coerceAtLeast(0L)
    val isMixing = SettingsManager.isAutomixEnabled && remainingMs in 500L..25000L

    Column(Modifier.fillMaxWidth()) {
        AppleMusicSlider(
            currentValue = (sliderValue ?: currentPosition) * safeDuration,
            totalValue = safeDuration,
            onSeek = { targetMs ->
                onSeek(targetMs.toLong().coerceIn(0L, durationMs))
                sliderValue = null
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
            activeColor = Color.White,
            inactiveColor = Color.White.copy(alpha = 0.22f)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTime(shownMs),
                color = Color.White.copy(0.60f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )

            if (isMixing) {
                Text(
                    text = "⚡ Mixing",
                    color = Color.White.copy(0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }

            Text(
                text = "-" + formatTime((durationMs - shownMs).coerceAtLeast(0L)),
                color = Color.White.copy(0.60f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun SystemVolumeRow(accent: Color) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }

    var maxVolume by remember { mutableIntStateOf(audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15) }
    var currentVolume by remember { mutableIntStateOf(audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8) }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                audioManager?.let {
                    currentVolume = it.getStreamVolume(AudioManager.STREAM_MUSIC)
                    maxVolume = it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                }
            }
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (currentVolume == 0) Icons.Rounded.VolumeMute else Icons.Rounded.VolumeDown,
            contentDescription = "Volume Low",
            tint = Color.White.copy(alpha = 0.70f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        AppleMusicSlider(
            currentValue = currentVolume.toFloat(),
            totalValue = maxVolume.coerceAtLeast(1).toFloat(),
            onSeek = { targetVal ->
                val newVol = targetVal.roundToInt().coerceIn(0, maxVolume)
                currentVolume = newVol
                audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
            },
            modifier = Modifier
                .weight(1f)
                .height(36.dp),
            activeColor = Color.White,
            inactiveColor = Color.White.copy(alpha = 0.22f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.VolumeUp,
            contentDescription = "Volume High",
            tint = Color.White.copy(alpha = 0.70f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun Transport(
    playing: Boolean,
    a: NowPlayingActions,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.FastRewind, "Previous", tint = Color.White,
            modifier = Modifier.size(52.dp).bouncyClick(a.onPrevious)
        )
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (playing) "Pause" else "Play", tint = Color.White,
            modifier = Modifier.size(76.dp).bouncyClick(a.onPlayPause),
        )
        Icon(
            Icons.Rounded.FastForward, "Next", tint = Color.White,
            modifier = Modifier.size(52.dp).bouncyClick(a.onNext)
        )
    }
}

@Composable
private fun InlineSingleLineLyricRow(
    title: String,
    artist: String,
    positionMs: Long = 0L,
    positionProvider: () -> Long = { positionMs },
    trackId: String = "",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    gap: @Composable () -> Unit = {},
) {
    var rawLrc by remember(title, artist) { mutableStateOf<String?>(null) }
    var syllableLines by remember(title, artist) { mutableStateOf<List<SyllableLyricLine>>(emptyList()) }
    var lyricsLines by remember(title, artist) { mutableStateOf<List<LrcLine>>(emptyList()) }

    LaunchedEffect(title, artist) {
        if (title.isBlank()) {
            syllableLines = emptyList()
            lyricsLines = emptyList()
            return@LaunchedEffect
        }
        val raw = LyricsRepository.getRawLrcContent(title, artist)
        if (!raw.isNullOrBlank()) {
            rawLrc = raw
            syllableLines = EnhancedLrcParser.parse(raw)
        }
        if (syllableLines.isEmpty()) {
            lyricsLines = LyricsRepository.getSyncedLyrics(title, artist)
            if (lyricsLines.isNotEmpty()) {
                syllableLines = lyricsLines.map { line ->
                    SyllableLyricLine(
                        lineStartMs = line.timestampMs,
                        lineEndMs = line.timestampMs + 3500L,
                        words = listOf(WordTimestamp(line.text, line.timestampMs, line.timestampMs + 3500L))
                    )
                }
            }
        }
    }

    // Smart Audio Alignment: Analyze audio waveforms to calculate audible start offset and beat alignment
    val audioAnalysis = remember(trackId) {
        if (trackId.isNotBlank()) AutomixEngine.analyzeTrack(Track(id = trackId, title = title, artist = artist, durationMs = 0L, thumbnailUrl = ""))
        else null
    }

    val audioStartOffsetMs = remember(audioAnalysis) {
        if (audioAnalysis != null && audioAnalysis.audibleStartTime > 0.0) {
            (audioAnalysis.audibleStartTime * 1000.0).toLong()
        } else 0L
    }

    val activeSyllableLine = remember(positionProvider(), syllableLines) {
        if (syllableLines.isEmpty()) null
        else {
            val pos = (positionProvider() - audioStartOffsetMs).coerceAtLeast(0L)
            val idx = syllableLines.indexOfLast { pos >= it.lineStartMs }
            val safeIdx = if (idx == -1) 0 else idx
            syllableLines.getOrNull(safeIdx)
        }
    }

    if (activeSyllableLine != null) {
        val alignedPosProvider = { (positionProvider() - audioStartOffsetMs).coerceAtLeast(0L) }
        gap()
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                AppleMusicSyllableLine(
                    line = activeSyllableLine,
                    positionProvider = alignedPosProvider,
                    isActiveLine = true,
                    onLineClick = onClick,
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    paddingVertical = 0.dp,
                    paddingHorizontal = 0.dp,
                    accentGlowColor = Color.White.copy(alpha = 0.85f)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Expand Lyrics",
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

enum class AudioOutputKind {
    PHONE_SPEAKER,
    EARBUDS,
    HEADPHONES,
    BLUETOOTH_SPEAKER
}

data class AudioOutputInfo(
    val name: String,
    val kind: AudioOutputKind
)

@Composable
internal fun BottomActions(
    a: NowPlayingActions,
    queueActive: Boolean = false,
    queueProgress: Float = 0f,
    showMusicVideo: Boolean = false,
    onToggleVideo: () -> Unit = {}
) {
    val hide = Modifier.graphicsLayer { alpha = 1f - queueProgress }
    val hidden = queueProgress >= 1f
    val context = LocalContext.current
    val audioOutputInfo = rememberAudioOutputInfo()
    val outputDeviceName = audioOutputInfo.name
    val outputKind = audioOutputInfo.kind

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Lyrics Quote / Chat Icon
            Box(hide) { BottomIcon(Icons.Rounded.FormatQuote, "Lyrics", if (hidden) ({}) else a.onLyrics) }

            // 2. Equalizer Icon
            Box(hide) { BottomIcon(Icons.Rounded.GraphicEq, "Equalizer", if (hidden) ({}) else a.onEqualizer) }

            // 3. Audio Output Device Icon
            Box(hide) {
                BottomIcon(
                    icon = when (outputKind) {
                        AudioOutputKind.EARBUDS -> Icons.Default.Earbuds
                        AudioOutputKind.HEADPHONES -> Icons.Default.Headphones
                        AudioOutputKind.BLUETOOTH_SPEAKER -> Icons.Default.Speaker
                        AudioOutputKind.PHONE_SPEAKER -> Icons.Default.Headphones
                    },
                    description = "Audio Output Device",
                    onClick = if (hidden) ({}) else { { openAudioOutputSwitcher(context) } },
                    active = outputKind == AudioOutputKind.EARBUDS || outputKind == AudioOutputKind.HEADPHONES || outputKind == AudioOutputKind.BLUETOOTH_SPEAKER
                )
            }

            // 4. Music Video Toggle Icon
            Box(hide) {
                BottomIcon(
                    icon = Icons.Rounded.Videocam,
                    description = "Toggle Music Video",
                    onClick = if (hidden) ({}) else onToggleVideo,
                    active = showMusicVideo
                )
            }

            // 5. Listen Together / Person Icon
            Box(hide) {
                BottomIcon(
                    icon = Icons.Default.Person,
                    description = "Listen Together",
                    onClick = if (hidden) ({}) else { { MusicNavigator.onOpenTogether?.invoke() } },
                    active = TogetherSessionManager.activeSession.value != null
                )
            }

            // 6. Queue Music List Icon
            BottomIcon(Icons.AutoMirrored.Rounded.QueueMusic, "Queue", a.onQueue, active = queueActive)
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Active Audio Output Device Name (e.g., "This phone" or "AirPods Pro")
        Text(
            text = outputDeviceName,
            modifier = hide,
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BottomIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    active: Boolean = false,
) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = Color.White.copy(0.85f), modifier = Modifier.size(26.dp)) }
}

@Composable
fun rememberAudioOutputInfo(): AudioOutputInfo {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var info by remember { mutableStateOf(getAudioOutputInfo(audioManager)) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                info = getAudioOutputInfo(audioManager)
            }
        }
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction("android.bluetooth.adapter.action.STATE_CHANGED")
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
            addAction("android.media.AUDIO_BECOMING_NOISY")
            addAction("android.media.action.HDMI_AUDIO_PLUG")
        }
        try {
            context.registerReceiver(receiver, filter)
        } catch (_: Exception) {}

        var deviceCallback: AudioDeviceCallback? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioManager != null) {
            deviceCallback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    info = getAudioOutputInfo(audioManager)
                }
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    info = getAudioOutputInfo(audioManager)
                }
            }
            try {
                audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
            } catch (_: Exception) {}
        }

        onDispose {
            try { context.unregisterReceiver(receiver) } catch (_: Exception) {}
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && deviceCallback != null) {
                try { audioManager?.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) {}
            }
        }
    }

    return info
}

private fun getAudioOutputInfo(audioManager: AudioManager?): AudioOutputInfo {
    if (audioManager == null) return AudioOutputInfo("This phone", AudioOutputKind.PHONE_SPEAKER)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val activeDevice = devices.firstOrNull { device ->
            val type = device.type
            type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (type == 26 || type == 27))
        }
        if (activeDevice != null) {
            val productName = activeDevice.productName?.toString()?.trim().orEmpty()
            val lowerName = productName.lowercase(Locale.US)
            val kind = when {
                lowerName.contains("buds") || lowerName.contains("airpods") || lowerName.contains("earbuds") || lowerName.contains("earphone") || lowerName.contains("tws") -> AudioOutputKind.EARBUDS
                activeDevice.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || activeDevice.type == AudioDeviceInfo.TYPE_WIRED_HEADSET -> AudioOutputKind.HEADPHONES
                activeDevice.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> AudioOutputKind.EARBUDS
                else -> AudioOutputKind.EARBUDS
            }
            val displayName = if (productName.isNotBlank() && !productName.equals("Android", ignoreCase = true)) {
                productName
            } else when (kind) {
                AudioOutputKind.EARBUDS -> "Earbuds"
                AudioOutputKind.HEADPHONES -> "Headphones"
                else -> "Bluetooth Audio"
            }
            return AudioOutputInfo(displayName, kind)
        }
    }
    return AudioOutputInfo("This phone", AudioOutputKind.PHONE_SPEAKER)
}

private fun formatTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
}

/**
 * Ask YouTube Music's image CDN for a bigger square instead of the tiny default.
 */
fun String?.hiRes(px: Int = 1200): String? {
    if (this == null) return null
    return cleanYouTubeArt(this, px) ?: this
}
