package com.deep.musicplayer.ui.applemusic

import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.playback.LyraMediaCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val CacheCapOptionsMb = listOf(512, 1024, 2048, 4096)
private val SpeedPresets = listOf(0.75f, 1.0f, 1.25f, 1.5f)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioDspAndCacheSheet(
    accent: Color,
    onApplyDspLive: () -> Unit,
    onOpenEqualizer: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val crossfadeSec = SettingsManager.crossfadeSeconds
    val automixEnabled = SettingsManager.automixBestPartEnabled
    val loudnessEnabled = SettingsManager.loudnessNormEnabled
    val boostDb = SettingsManager.targetLoudnessBoostDb
    val skipSilence = SettingsManager.skipSilenceEnabled
    val speed = SettingsManager.playbackSpeed
    val pitch = SettingsManager.playbackPitch
    val cacheCapMb = SettingsManager.streamCacheLimitMb

    var streamCacheBytes by remember { mutableLongStateOf(0L) }
    var downloadCacheBytes by remember { mutableLongStateOf(0L) }
    var isClearingCache by remember { mutableStateOf(false) }
    var cacheFeedback by remember { mutableStateOf<String?>(null) }
    var capChangedNeedsRestart by remember { mutableStateOf(false) }

    // Read current cache sizes off the main thread when the sheet opens
    LaunchedEffect(Unit) {
        val (streamUsed, downloadUsed) = withContext(Dispatchers.IO) {
            val s = runCatching { LyraMediaCache.getStreamCache(context, cacheCapMb).cacheSpace }.getOrDefault(0L)
            val d = runCatching { LyraMediaCache.getDownloadCache(context).cacheSpace }.getOrDefault(0L)
            s to d
        }
        streamCacheBytes = streamUsed
        downloadCacheBytes = downloadUsed
    }

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Black,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent,
                        )
                    ),
                    shape = sheetShape,
                )
                .navigationBarsPadding(),
        ) {
            // Top Specular Grabber
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.34f)),
                )
            }

            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Audio DSP & Cache",
                        color = Color.White,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                    )
                    Text(
                        text = "Live sound processing and storage limits",
                        color = Color.White.copy(alpha = 0.54f),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        letterSpacing = (-0.1).sp,
                    )
                }

                if (onOpenEqualizer != null) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(0.7.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                            .bouncyClick {
                                onDismiss()
                                onOpenEqualizer()
                            }
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = "Open 5-band EQ",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "5-Band EQ",
                            color = Color.White,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .bouncyClick(onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Scrollable AMOLED Glass Sections
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. TRANSITIONS & AUTOMIX
                AmoledGlassSectionCard(
                    title = "Transitions & Automix",
                    icon = Icons.Rounded.AutoAwesome,
                    accent = accent,
                ) {
                    DspSliderRow(
                        label = "Crossfade",
                        valueText = if (crossfadeSec < 0.5f) "Off" else "${crossfadeSec.roundToInt()}s",
                        value = crossfadeSec,
                        valueRange = 0f..12f,
                        steps = 11,
                        accent = accent,
                        onValueChange = { raw ->
                            val snapped = raw.roundToInt().toFloat()
                            if (snapped != crossfadeSec) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                SettingsManager.setCrossfadeSeconds(snapped)
                            }
                        },
                    )

                    GlassCardDivider()

                    DspToggleRow(
                        title = "Best-Part Automix",
                        subtitle = "Transitions around each track's peak YouTube Most-Replayed hook",
                        checked = automixEnabled,
                        accent = accent,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            SettingsManager.toggleAutomixBestPart(checked)
                            if (checked && SettingsManager.crossfadeSeconds < 1f) {
                                SettingsManager.setCrossfadeSeconds(4f)
                            }
                        },
                    )
                }

                // 2. AUDIO ENHANCEMENT (LOUDNESS + SKIP SILENCE)
                AmoledGlassSectionCard(
                    title = "Audio Enhancement",
                    icon = Icons.Rounded.GraphicEq,
                    accent = accent,
                ) {
                    DspToggleRow(
                        title = "Loudness Normalization",
                        subtitle = "Balances quieter tracks via LoudnessEnhancer gain stage",
                        checked = loudnessEnabled,
                        accent = accent,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            SettingsManager.toggleLoudnessNorm(checked)
                            onApplyDspLive()
                        },
                    )

                    AnimatedVisibility(
                        visible = loudnessEnabled,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column {
                            Spacer(Modifier.height(6.dp))
                            DspSliderRow(
                                label = "Target Boost Ceiling",
                                valueText = String.format(Locale.US, "+%.1f dB", boostDb),
                                value = boostDb,
                                valueRange = 0f..8f,
                                steps = 15,
                                accent = accent,
                                onValueChange = { raw ->
                                    val snapped = (raw * 2f).roundToInt() / 2f
                                    if (snapped != boostDb) {
                                        SettingsManager.setTargetLoudnessBoostDb(snapped)
                                        onApplyDspLive()
                                    }
                                },
                            )
                        }
                    }

                    GlassCardDivider()

                    DspToggleRow(
                        title = "Skip Silence",
                        subtitle = "Trims silent dead-air gaps at track intros and outros",
                        checked = skipSilence,
                        accent = accent,
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            SettingsManager.toggleSkipSilence(checked)
                            onApplyDspLive()
                        },
                    )
                }

                // 3. TEMPO & PITCH
                val isModifiedTempo = speed != 1.0f || pitch != 1.0f
                AmoledGlassSectionCard(
                    title = "Speed & Pitch",
                    icon = Icons.Rounded.Speed,
                    accent = accent,
                    trailingHeader = if (isModifiedTempo) {
                        {
                            Row(
                                modifier = Modifier
                                    .height(26.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.24f))
                                    .border(0.7.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                                    .bouncyClick {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        SettingsManager.resetSpeedAndPitch()
                                        onApplyDspLive()
                                    }
                                    .padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = "Reset speed and pitch",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Reset",
                                    color = Color.White,
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    } else null,
                ) {
                    DspSliderRow(
                        label = "Playback Speed",
                        valueText = String.format(Locale.US, "%.2f×", speed),
                        value = speed,
                        valueRange = 0.5f..2.0f,
                        steps = 29,
                        accent = accent,
                        onValueChange = { raw ->
                            val snapped = (raw * 20f).roundToInt() / 20f
                            if (snapped != speed) {
                                SettingsManager.setPlaybackSpeed(snapped)
                                onApplyDspLive()
                            }
                        },
                    )

                    Spacer(Modifier.height(6.dp))

                    // Quick Speed Preset Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpeedPresets.forEach { preset ->
                            val selected = abs(speed - preset) < 0.01f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) accent.copy(alpha = 0.34f)
                                        else Color.White.copy(alpha = 0.07f)
                                    )
                                    .border(
                                        width = 0.75.dp,
                                        color = if (selected) Color.White.copy(alpha = 0.42f)
                                        else Color.White.copy(alpha = 0.14f),
                                        shape = CircleShape,
                                    )
                                    .bouncyClick {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        SettingsManager.setPlaybackSpeed(preset)
                                        onApplyDspLive()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${preset}×",
                                    color = Color.White,
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }

                    GlassCardDivider()

                    DspSliderRow(
                        label = "Pitch Shift",
                        valueText = String.format(Locale.US, "%.2f×", pitch),
                        value = pitch,
                        valueRange = 0.5f..2.0f,
                        steps = 29,
                        accent = accent,
                        onValueChange = { raw ->
                            val snapped = (raw * 20f).roundToInt() / 20f
                            if (snapped != pitch) {
                                SettingsManager.setPlaybackPitch(snapped)
                                onApplyDspLive()
                            }
                        },
                    )
                }

                // 4. STORAGE & SMART CACHE CAP
                AmoledGlassSectionCard(
                    title = "Stream Cache & Storage",
                    icon = Icons.Rounded.Storage,
                    accent = accent,
                ) {
                    val capBytes = cacheCapMb.toLong() * 1024L * 1024L
                    val fillFraction = if (capBytes > 0L) {
                        (streamCacheBytes.toFloat() / capBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Stream Cache Used",
                            color = Color.White.copy(alpha = 0.86f),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "${formatStorageBytes(streamCacheBytes)} / ${formatMbCap(cacheCapMb)}",
                            color = Color.White,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(Modifier.height(7.dp))

                    // Usage Progress Bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fillFraction)
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = "Offline Downloads (protected): ${formatStorageBytes(downloadCacheBytes)}",
                        color = Color.White.copy(alpha = 0.56f),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.5.sp,
                    )

                    GlassCardDivider()

                    Text(
                        text = "Max Stream Cache Limit",
                        color = Color.White.copy(alpha = 0.86f),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CacheCapOptionsMb.forEach { capMb ->
                            val selected = cacheCapMb == capMb
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) accent.copy(alpha = 0.34f)
                                        else Color.White.copy(alpha = 0.07f)
                                    )
                                    .border(
                                        width = 0.8.dp,
                                        color = if (selected) Color.White.copy(alpha = 0.44f)
                                        else Color.White.copy(alpha = 0.14f),
                                        shape = CircleShape,
                                    )
                                    .bouncyClick {
                                        if (capMb != cacheCapMb) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            SettingsManager.setStreamCacheLimitMb(capMb)
                                            capChangedNeedsRestart = true
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = formatMbCap(capMb),
                                    color = Color.White,
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }

                    if (capChangedNeedsRestart) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "New LRU cap takes effect the next time Lyra starts.",
                            color = accent.copy(alpha = 0.90f),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.5.sp,
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Clear Temporary Stream Cache Button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFFF453A).copy(alpha = if (isClearingCache) 0.14f else 0.22f))
                            .border(
                                width = 0.8.dp,
                                color = Color(0xFFFF453A).copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable(enabled = !isClearingCache) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isClearingCache = true
                                scope.launch {
                                    val freed = withContext(Dispatchers.IO) {
                                        runCatching {
                                            LyraMediaCache.clearStreamCacheBytes(context, cacheCapMb)
                                        }.getOrDefault(0L)
                                    }
                                    val remaining = withContext(Dispatchers.IO) {
                                        runCatching {
                                            LyraMediaCache.getStreamCache(context, cacheCapMb).cacheSpace
                                        }.getOrDefault(0L)
                                    }
                                    streamCacheBytes = remaining
                                    isClearingCache = false
                                    cacheFeedback = if (freed > 0L) {
                                        "Cleared ${formatStorageBytes(freed)} • Downloads untouched"
                                    } else {
                                        "Stream cache is already empty"
                                    }
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear stream cache",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isClearingCache) "Clearing Cache..." else "Clear Temporary Stream Cache",
                            color = Color.White,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.15).sp,
                        )
                    }

                    if (!cacheFeedback.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = cacheFeedback.orEmpty(),
                            color = Color.White.copy(alpha = 0.72f),
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 11.5.sp,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun AmoledGlassSectionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    trailingHeader: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF0C0C10))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.065f),
                        Color.White.copy(alpha = 0.020f),
                    )
                )
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.06f),
                    )
                ),
                shape = shape,
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = Color.White,
                fontFamily = FontFamily.SansSerif,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                modifier = Modifier.weight(1f),
            )
            trailingHeader?.invoke()
        }

        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun DspToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontFamily = FontFamily.SansSerif,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.56f),
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent,
                uncheckedThumbColor = Color.White.copy(alpha = 0.80f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                uncheckedBorderColor = Color.White.copy(alpha = 0.24f),
            ),
        )
    }
}

@Composable
private fun DspSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    accent: Color,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.90f),
                fontFamily = FontFamily.SansSerif,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.15).sp,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            ) {
                Text(
                    text = valueText,
                    color = Color.White,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun GlassCardDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.08f),
        thickness = 0.6.dp,
        modifier = Modifier.padding(vertical = 10.dp),
    )
}

private fun formatMbCap(mb: Int): String =
    if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"

private fun formatStorageBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb)
    }
}
