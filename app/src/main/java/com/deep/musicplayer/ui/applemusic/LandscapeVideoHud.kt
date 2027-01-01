package com.deep.musicplayer.ui.applemusic

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.ui.player.VideoScaleMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LandscapeVideoHud(
    title: String,
    artist: String,
    durationMs: Long,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPrevClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onCloseClick: () -> Unit,
    scaleMode: VideoScaleMode = VideoScaleMode.FIT,
    onScaleModeClick: () -> Unit = {},
    qualityLabel: String? = null,
    onQualityClick: () -> Unit = {},
    syncedLines: List<Pair<Long, String>> = emptyList(),
    onSetPlaybackSpeed: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val hostWindow = remember(context) { context.findHostActivity()?.window }

    var isVisible by remember { mutableStateOf(true) }
    var showFloatingLyrics by remember { mutableStateOf(true) }
    var isBoosted2x by remember { mutableStateOf(false) }
    var suppressNextTap by remember { mutableStateOf(false) }

    var activeMeterLabel by remember { mutableStateOf<String?>(null) }
    var activeMeterFraction by remember { mutableFloatStateOf(0.5f) }

    val activeLyricLine by remember(syncedLines, showFloatingLyrics) {
        derivedStateOf {
            if (!showFloatingLyrics || syncedLines.isEmpty()) return@derivedStateOf null
            val pos = positionProvider()
            syncedLines.lastOrNull { it.first <= pos }?.second?.takeIf { it.isNotBlank() }
        }
    }

    fun bumpHud() {
        isVisible = true
    }

    LaunchedEffect(isVisible, isPlaying) {
        if (isVisible && isPlaying) {
            delay(3500)
            isVisible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(durationMs, isPlaying) {
                detectTapGestures(
                    onPress = {
                        val boostJob = scope.launch {
                            delay(380L)
                            if (isPlaying) {
                                isBoosted2x = true
                                suppressNextTap = true
                                onSetPlaybackSpeed(2.0f)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        tryAwaitRelease()
                        boostJob.cancel()
                        if (isBoosted2x) {
                            isBoosted2x = false
                            onSetPlaybackSpeed(1.0f)
                        }
                    },
                    onTap = {
                        if (suppressNextTap) {
                            suppressNextTap = false
                            return@detectTapGestures
                        }
                        isVisible = !isVisible
                    },
                    onDoubleTap = { offset ->
                        val deltaMs = if (offset.x < size.width / 2f) -10_000L else 10_000L
                        val target = (positionProvider() + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
                        onSeek(target)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        bumpHud()
                    },
                )
            }
            .pointerInput(Unit) {
                var draggingLeft = false
                var currentLevel = 0.5f

                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        draggingLeft = startOffset.x < size.width / 2f
                        if (draggingLeft) {
                            val current = hostWindow?.attributes?.screenBrightness ?: -1f
                            currentLevel = if (current in 0f..1f) current else 0.5f
                            activeMeterLabel = "Brightness"
                        } else {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            currentLevel = curVol.toFloat() / maxVol.toFloat()
                            activeMeterLabel = "Volume"
                        }
                        activeMeterFraction = currentLevel
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val delta = -dragAmount / (size.height * 0.65f)
                        currentLevel = (currentLevel + delta).coerceIn(0.01f, 1f)
                        activeMeterFraction = currentLevel

                        if (draggingLeft) {
                            hostWindow?.let { win ->
                                val params = win.attributes
                                params.screenBrightness = currentLevel
                                win.attributes = params
                            }
                        } else {
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val targetVol = (currentLevel * maxVol).toInt().coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                        }
                    },
                    onDragEnd = { activeMeterLabel = null },
                    onDragCancel = { activeMeterLabel = null },
                )
            }
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .padding(32.dp)
            ) {
                // Top Right Controls
                Row(
                    modifier = Modifier.align(Alignment.TopEnd),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CinemaGlassPill(
                        text = if (showFloatingLyrics) "CC On" else "CC Off",
                        onClick = {
                            bumpHud()
                            showFloatingLyrics = !showFloatingLyrics
                        }
                    )
                    if (!qualityLabel.isNullOrBlank()) {
                        CinemaGlassPill(
                            text = qualityLabel,
                            onClick = {
                                bumpHud()
                                onQualityClick()
                            }
                        )
                    }
                    CinemaGlassPill(
                        text = scaleMode.shortLabel,
                        onClick = {
                            bumpHud()
                            onScaleModeClick()
                        }
                    )
                    CinemaGlassCircle(
                        icon = Icons.Rounded.Close,
                        onClick = onCloseClick
                    )
                }

                // Bottom Left Title & Artist
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(bottom = 80.dp)
                        .fillMaxWidth(0.5f)
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CinemaGlassCircle(
                        icon = Icons.Rounded.FastRewind,
                        size = 64.dp,
                        iconSize = 32.dp,
                        onClick = onPrevClick
                    )
                    CinemaGlassCircle(
                        icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        size = 80.dp,
                        iconSize = 40.dp,
                        onClick = onPlayPauseClick
                    )
                    CinemaGlassCircle(
                        icon = Icons.Rounded.FastForward,
                        size = 64.dp,
                        iconSize = 32.dp,
                        onClick = onNextClick
                    )
                }

                // Bottom Scrubber
                LandscapeScrubberRow(
                    durationMs = durationMs,
                    positionProvider = positionProvider,
                    onSeek = {
                        onSeek(it)
                        bumpHud()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }

        // Hold-to-2x Speed Pill (Top Center)
        AnimatedVisibility(
            visible = isBoosted2x,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 24.dp),
        ) {
            CinemaGlassPill(
                text = "2.0× Speed",
                onClick = {},
            )
        }

        // Brightness / Volume Vertical Meter Pill (Center)
        AnimatedVisibility(
            visible = activeMeterLabel != null,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(200)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            val isBrightness = activeMeterLabel == "Brightness"
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.64f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isBrightness) Icons.Rounded.Brightness6 else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = activeMeterLabel,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(activeMeterFraction.coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
                Text(
                    text = "${(activeMeterFraction * 100).toInt()}%",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Floating Synced Lyrics Caption Bar (shifts above the scrubber when HUD is open)
        AnimatedVisibility(
            visible = activeLyricLine != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 48.dp,
                    end = 48.dp,
                    bottom = if (isVisible) 104.dp else 22.dp,
                ),
        ) {
            Text(
                text = activeLyricLine.orEmpty(),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.54f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LandscapeScrubberRow(
    durationMs: Long,
    positionProvider: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var sliderPos by remember { mutableStateOf<Float?>(null) }
    var currentPos by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            currentPos = positionProvider()
            delay(250)
        }
    }

    val displayPos = sliderPos?.let { (it * durationMs).toLong() } ?: currentPos

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = formatLandscapeTime(displayPos),
            color = Color.White,
            fontSize = 14.sp
        )

        Slider(
            value = if (durationMs > 0) displayPos.toFloat() / durationMs.toFloat() else 0f,
            onValueChange = { sliderPos = it },
            onValueChangeFinished = {
                sliderPos?.let {
                    onSeek((it * durationMs).toLong())
                    sliderPos = null
                }
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
            ),
            modifier = Modifier.weight(1f)
        )

        Text(
            text = formatLandscapeTime(durationMs),
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 14.sp
        )
    }
}

@Composable
fun CinemaGlassCircle(
    icon: ImageVector,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun CinemaGlassPill(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SeekBurstBadge() {
    // Placeholder if needed
}

fun formatLandscapeTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return String.format("%d:%02d", m, s)
}
