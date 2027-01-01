# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\AudioDspAndCacheSheet.kt =====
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

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\AudioDspAndCacheSheet.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\DetailKit.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import com.deep.musicplayer.ui.components.longPressMenuClickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.Album
import com.deep.musicplayer.Artist
import com.deep.musicplayer.Track
import dev.chrisbanes.haze.HazeState
import java.util.Locale

// ---------- Models ----------

data class AppleTrack(
    val id: String,
    val title: String,
    val artist: String,
    val art: Any? = null,
    val explicit: Boolean = false,
    val plays: Long? = null,
    val saved: Boolean = false,
)

fun AppleTrack.toTrack(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    thumbnailUrl = art?.toString().orEmpty()
)

data class ArtistUi(
    val name: String,
    val monthlyListeners: String,
    val photo: Any?,
    val avatar: Any?,
    val seed: Color,
    val likedCount: Int,
    val following: Boolean,
    val popular: List<AppleTrack>,
    val latestRelease: AppleTrack? = null,
    val recentAlbum: Album? = null,
    val albums: List<Album> = emptyList(),
    val singles: List<Album> = emptyList(),
    val fromLibrary: List<Album> = emptyList(),
    val featuredOn: List<Album> = emptyList(),
    val artistPlaylists: List<Album> = emptyList(),
    val similarArtists: List<Artist> = emptyList(),
    val bio: String = ""
)

data class AlbumUi(
    val title: String,
    val artist: String,
    val artistAvatar: Any?,
    val meta: String,
    val art: Any?,
    val seed: Color,
    val tracks: List<AppleTrack>,
    val footer: String,
)

// ---------- Hero ----------

/** Image that bleeds under the status bar and dissolves into the page background. */
@Composable
fun HeroImage(
    model: Any?,
    aspectRatio: Float,
    modifier: Modifier = Modifier,
    parallax: () -> Float = { 0f },
) {
    key(model?.toString()) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .graphicsLayer {
                    translationY = parallax() * 0.5f
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.00f to Color.Black,
                        0.55f to Color.Black,
                        1.00f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
        )
    }
}

// ---------- Top bar (floating glass back / more) ----------

@Composable
fun GlassCircleButton(
    icon: ImageVector,
    description: String,
    haze: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(44.dp)
            .glass(haze, CircleShape)
            .bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** Place this OUTSIDE the hazeSource box so the glass can blur the hero behind it. */
@Composable
fun DetailTopBar(
    haze: HazeState,
    onBack: () -> Unit,
    onShare: () -> Unit = {},
    onProfile: () -> Unit = {},
    onMore: () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassCircleButton(Icons.Rounded.ArrowBackIosNew, "Back", haze, onBack)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassCircleButton(Icons.Rounded.Share, "Share", haze, onShare)
            GlassCircleButton(Icons.Rounded.MoreHoriz, "More", haze, onMore)
        }
    }
}

// ---------- Action row: shuffle | wide white play button | secondary ----------

@Composable
fun ActionRow(
    isPlaying: Boolean,
    seed: Color,
    secondaryIcon: ImageVector,
    secondaryDescription: String,
    onPlayPause: () -> Unit,
    onShuffle: () -> Unit,
    onSecondary: () -> Unit,
    onLyricMix: (() -> Unit)? = null,
    isLyricMixBuilding: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Lyric Mix Button (if enabled)
        if (onLyricMix != null) {
            Box(
                Modifier
                    .size(48.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.ACCENT,
                        accent = Color(0xFF1ED760),
                        sampleBackdrop = false
                    )
                    .bouncyClick(onClick = { if (!isLyricMixBuilding) onLyricMix() }),
                contentAlignment = Alignment.Center,
            ) {
                if (isLyricMixBuilding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color(0xFF1ED760),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = "Lyric Mix",
                        tint = Color(0xFF1ED760),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 2. Shuffle Button (Translucent Circle)
        Box(
            Modifier
                .size(48.dp)
                .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                .bouncyClick(onShuffle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        // 3. Wide White Pill Play Button (with Play icon and "Play" / "Pause" text)
        Row(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clip(CircleShape)
                .background(Color.White)
                .bouncyClick(onPlayPause),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.Black,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isPlaying) "Pause" else "Play",
                color = Color.Black,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        // 4. Secondary Action Button (Translucent Circle)
        Box(
            Modifier
                .size(48.dp)
                .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                .bouncyClick(onSecondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                secondaryIcon,
                contentDescription = secondaryDescription,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun TonalCircle(icon: ImageVector, description: String, bg: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(bg).bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

// ---------- Latest Release / Recent Album Frosted Border Card Tile ----------

@Composable
fun RecentAlbumTile(
    album: Album?,
    latestTrack: AppleTrack? = null,
    artistName: String = "",
    onClick: () -> Unit = {},
    onAdd: () -> Unit = {}
) {
    if (album == null && latestTrack == null) return
    val title = album?.title ?: latestTrack?.title ?: return
    val art = album?.coverUrl ?: latestTrack?.art

    val yearRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b")
    val yearStr = yearRegex.find(album?.year.orEmpty())?.value
        ?: yearRegex.find(album?.title.orEmpty())?.value
        ?: album?.year?.takeIf { it.isNotBlank() && it != "Album" && !it.contains("song", ignoreCase = true) }
        ?: ""

    val topMeta = if (album != null) {
        if (yearStr.isNotBlank()) "Album • $yearStr" else "Album"
    } else {
        "Single"
    }
    val bottomMeta = if (album != null) "Recent Album" else "Latest Release"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .appGlass(shape = RoundedCornerShape(22.dp), tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .bouncyClick(onClick)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = art,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(68.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.1f))
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = topMeta,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = bottomMeta,
                    color = Color.White.copy(alpha = 0.70f),
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                    .bouncyClick(onAdd),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add to Library",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
fun LatestReleaseTile(
    latest: AppleTrack?,
    artistName: String,
    onClick: () -> Unit = {}
) {
    RecentAlbumTile(
        album = null,
        latestTrack = latest,
        artistName = artistName,
        onClick = onClick,
        onAdd = onClick
    )
}

// ---------- Rows ----------

@Composable
fun ExplicitBadge() {
    Box(
        Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        Text("E", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun EqualizerBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq")
    val bars = listOf(0, 200, 400).map { delay ->
        transition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(durationMillis = 600, delayMillis = delay, easing = LinearEasing),
                RepeatMode.Reverse,
            ),
            label = "bar$delay",
        )
    }
    Row(
        modifier.height(12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { bar ->
            Box(
                Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(if (playing) bar.value else 0.35f)
                    .background(color, RoundedCornerShape(1.dp)),
            )
        }
    }
}

private fun Long.spaced(): String =
    String.format(Locale.US, "%,d", this).replace(',', ' ')

/** Song row that ALWAYS displays the singer/artist name under the track title. */
@Composable
fun ArtistSongRow(
    index: Int,
    title: String,
    artist: String,
    art: Any?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMore: () -> Unit,
    explicit: Boolean = false,
    extra: String? = null,
    showDivider: Boolean = true,
) {
    val subtitle = listOfNotNull(artist.takeIf { it.isNotBlank() }, extra).joinToString(" \u2022 ")

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .longPressMenuClickable(
                        title = title,
                        subtitle = subtitle,
                        artworkUrl = art?.toString(),
                        onClick = onClick,
                        onLongClick = onMore
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                    if (isCurrent) EqualizerBars(isPlaying, accent)
                    else Text("$index", color = Color.White.copy(0.70f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                if (art != null) {
                    AsyncImage(
                        model = art,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(0.08f)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        title, color = if (isCurrent) accent else Color.White, fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (explicit) { ExplicitBadge(); Spacer(Modifier.width(4.dp)) }
                        Text(
                            subtitle, color = Color.White.copy(0.55f), fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Box(Modifier.size(36.dp).bouncyClick(onMore), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MoreVert, "More", tint = Color.White.copy(0.60f), modifier = Modifier.size(20.dp))
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 48.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.14f)
            )
        }
    }
}

/** "Popular" row on the artist screen: index | thumbnail | title + artist name | 3-dot options menu. */
@Composable
fun ArtistTrackRow(
    index: Int,
    track: AppleTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMore: () -> Unit,
    showDivider: Boolean = true,
) {
    ArtistSongRow(
        index = index,
        title = track.title,
        artist = track.artist,
        art = track.art,
        isCurrent = isCurrent,
        isPlaying = isPlaying,
        accent = accent,
        onClick = onClick,
        onMore = onMore,
        explicit = track.explicit,
        extra = track.plays?.spaced(),
        showDivider = showDivider
    )
}

/** Album / Playlist track row: index | thumbnail | title + artist | saved check | 3-dot options menu. */
@Composable
fun AlbumTrackRow(
    index: Int,
    track: AppleTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
    onMore: () -> Unit,
    showThumbnail: Boolean = true,
    fallbackArt: Any? = null,
    showDivider: Boolean = true,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .bouncyClick(onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                if (isCurrent) EqualizerBars(isPlaying, accent)
                else Text("$index", color = Color.White.copy(0.70f), fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            val artUrl = track.art?.toString()?.takeIf { it.isNotBlank() } ?: fallbackArt
            if (showThumbnail && artUrl != null) {
                AsyncImage(
                    model = artUrl,
                    contentDescription = null,
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(0.08f)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    track.title, color = if (isCurrent) accent else Color.White,
                    fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (track.artist.isNotBlank() && track.artist != "Unknown Artist") {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (track.explicit) { ExplicitBadge(); Spacer(Modifier.width(4.dp)) }
                        Text(
                            track.artist,
                            color = Color.White.copy(0.55f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (track.saved) {
                Icon(Icons.Rounded.CheckCircle, "In library", tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
            }
            Box(
                Modifier.size(36.dp).bouncyClick(onMore),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.MoreVert, "More", tint = Color.White.copy(0.60f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 48.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.14f)
            )
        }
    }
}

@Composable
fun CenteredTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title, modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold),
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\DetailKit.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\FoldState.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Width of the folded Home/Search capsule. */
val FoldedTabWidth = 100.dp

/** Height of the navigation bar and mini-player when unfolded. */
val UnfoldedBarHeight = 64.dp

/** Height of the navigation bar and mini-player when folded. */
val FoldedBarHeight = 48.dp

/** Outer horizontal inset shared by the mini-player and floating tab bar. */
val TabBarHorizontalInset = 12.dp

/** Vertical inset applied around the floating tab bar. */
val TabBarVerticalInset = 4.dp

/** Full height of the navigation tab bar when unfolded including vertical padding. */
val TabBarContainerHeight = 64.dp + TabBarVerticalInset + TabBarVerticalInset

/** Visible spacing between the mini-player and the navigation capsule. */
val DockGap = 8.dp

/** Clearance inset for the folded mini-player. */
val FoldReserve = 68.dp

/** Maps overall fold (0..1) onto a sub-range with smoothstep. */
fun foldPhase(f: Float, start: Float, end: Float): Float {
    val t = ((f - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Stable
class FoldState {
    /** 0 = stacked (mini above tab bar), 1 = folded (one row). */
    var fraction by mutableFloatStateOf(0f)
        private set

    private val animatable = Animatable(0f)
    private var job: Job? = null
    private var targetValue: Float = 0f

    fun animateTo(
        scope: CoroutineScope,
        target: Float,
        initialVelocity: Float = 0f
    ) {
        val clampedTarget = target.coerceIn(0f, 1f)
        // Prevent canceling and recreating the animation if we are already aiming for this target
        if (targetValue == clampedTarget && job?.isActive == true) return

        targetValue = clampedTarget
        job?.cancel()
        job = scope.launch {
            animatable.snapTo(fraction)
            animatable.animateTo(
                targetValue = clampedTarget,
                initialVelocity = initialVelocity,
                animationSpec = spring(
                    dampingRatio = 0.82f,   // Spring bounce
                    stiffness = 180f        // Reduced collapsing speed
                )
            ) {
                fraction = value.coerceIn(0f, 1f)
            }
        }
    }

    fun settle(scope: CoroutineScope, target: Float = if (fraction > 0.45f) 1f else 0f) {
        animateTo(scope, target)
    }

    fun snapTo(target: Float) {
        job?.cancel()
        targetValue = target.coerceIn(0f, 1f)
        fraction = targetValue
    }
}

/**
 * BitChord FloatingTabBarScrollConnection:
 * Accumulates scroll deltas without invalidating layout on every touch event.
 * Triggers clean 120 FPS spring animations with zero scroll hitching.
 */
@Composable
fun rememberFoldConnection(
    fold: FoldState,
    hasActiveTrack: Boolean = false,
    thresholdDp: Float = 32f
): NestedScrollConnection {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thresholdPx = with(density) { thresholdDp.dp.toPx() }

    return remember(fold, hasActiveTrack, thresholdPx) {
        object : NestedScrollConnection {
            private var accumulatedScroll = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!hasActiveTrack || source != NestedScrollSource.UserInput) return Offset.Zero

                val scrollDelta = available.y

                // Reset accumulation on direction change
                if ((accumulatedScroll > 0 && scrollDelta < 0) || (accumulatedScroll < 0 && scrollDelta > 0)) {
                    accumulatedScroll = 0f
                }
                accumulatedScroll += scrollDelta

                // Scrolling down -> Fold into compact dock
                if (accumulatedScroll <= -thresholdPx && fold.fraction < 0.95f) {
                    fold.animateTo(scope, 1f, initialVelocity = -scrollDelta / 50f)
                    accumulatedScroll = 0f
                }
                // Scrolling up -> Unfold back into full tab bar
                else if (accumulatedScroll >= thresholdPx && fold.fraction > 0.05f) {
                    fold.animateTo(scope, 0f, initialVelocity = -scrollDelta / 50f)
                    accumulatedScroll = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (hasActiveTrack) {
                    val vy = available.y
                    if (vy < -250f && fold.fraction < 0.95f) {
                        fold.animateTo(scope, 1f, initialVelocity = -vy / 1000f)
                    } else if (vy > 250f && fold.fraction > 0.05f) {
                        fold.animateTo(scope, 0f, initialVelocity = -vy / 1000f)
                    }
                }
                return Velocity.Zero
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\FoldState.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\FullScreenCanvasPlayer.kt =====
@file:OptIn(ExperimentalFoundationApi::class, UnstableApi::class)

package com.deep.musicplayer.ui.applemusic

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.AppleMusicSlider
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.MainActivity
import com.deep.musicplayer.PlaybackQualityManager
import com.deep.musicplayer.PlaybackService
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import com.deep.musicplayer.ui.player.LoopingVideoCanvas
import com.deep.musicplayer.ui.player.PlayerVisualMode
import com.deep.musicplayer.ui.player.ResolvedVideoCanvas
import com.deep.musicplayer.ui.player.VideoCanvasResolver
import com.deep.musicplayer.ui.player.VideoScaleMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FullScreenCanvasPlayer(
    ui: NowPlayingUi,
    seed: Color,
    actions: NowPlayingActions,
    isSheetVisible: Boolean = true,
    isQueueOpen: Boolean = false,
    queueProgressProvider: () -> Float = { 0f },
    onQueueDrag: (Float) -> Unit = {},
    onQueueDragEnd: (Float) -> Unit = {},
    queueContent: @Composable ColumnScope.() -> Unit = {},
    onDislike: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val playerHaze = remember { HazeState() }
    val bigArt = (ui.art as? String).hiRes(1080) ?: ui.art

    // Instant zero-latency mount on frame 0 when queue opens or is dragging
    val isQueueMounted by remember { derivedStateOf { isQueueOpen || queueProgressProvider() > 0f } }

    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topSafePadding = cutoutTop.coerceAtLeast(24.dp)

    val videoModeEnabled = SettingsManager.isVideoModeEnabled
    val canvasEnabled = SettingsManager.isImmersivePlayerArtwork

    val visualMode = remember(videoModeEnabled, canvasEnabled) {
        when {
            videoModeEnabled -> PlayerVisualMode.VIDEO
            canvasEnabled -> PlayerVisualMode.SPOTIFY_CANVAS
            else -> PlayerVisualMode.ALBUM_ART
        }
    }

    var canvasCandidates by remember(ui.trackId, visualMode) {
        mutableStateOf<List<ResolvedVideoCanvas>>(emptyList())
    }
    var isPlayingFullVideo by remember(ui.trackId, visualMode) { mutableStateOf(false) }
    var canvasStatus by remember(ui.trackId, visualMode) {
        mutableStateOf(
            when (visualMode) {
                PlayerVisualMode.VIDEO -> "Loading Video..."
                PlayerVisualMode.SPOTIFY_CANVAS -> "Spotify Canvas"
                PlayerVisualMode.ALBUM_ART -> "Album Art"
            }
        )
    }
    var showQualityPicker by remember { mutableStateOf(false) }
    var showScaleModePicker by remember { mutableStateOf(false) }
    var showDspSheet by remember { mutableStateOf(false) }
    var videoRefreshNonce by remember(ui.trackId) { mutableIntStateOf(0) }
    var selectedQualityUrl by remember(ui.trackId) { mutableStateOf<String?>(null) }

    val availableVideoQualities = remember(canvasCandidates) {
        canvasCandidates.filter { it.isFullMusicVideo }
    }

    val preferredHeight = SettingsManager.preferredVideoQualityHeight
    val activeVideoQuality = remember(availableVideoQualities, selectedQualityUrl, preferredHeight) {
        if (availableVideoQualities.isEmpty()) return@remember null
        selectedQualityUrl?.let { url ->
            availableVideoQualities.firstOrNull { it.url == url }
        } ?: when (preferredHeight) {
            0 -> availableVideoQualities.firstOrNull { it.isHls }
                ?: availableVideoQualities.firstOrNull { it.qualityHeight <= 1080 }
                ?: availableVideoQualities.first()
            else -> availableVideoQualities.firstOrNull { it.qualityHeight == preferredHeight }
                ?: availableVideoQualities
                    .filter { !it.isHls && it.qualityHeight > 0 }
                    .minByOrNull { Math.abs(it.qualityHeight - preferredHeight) }
                ?: availableVideoQualities.first()
        }
    }

    var bestPartMs by remember(ui.trackId) { mutableLongStateOf(0L) }
    var hapticsEnabled by remember { mutableStateOf(true) }
    var isDisliked by remember(ui.trackId) { mutableStateOf(false) }
    var displayArtist by remember(ui.trackId, ui.artist) { mutableStateOf(ui.artist) }
    var fitToScreen by remember { mutableStateOf(false) }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var landscapeFitMode by remember { mutableStateOf(true) }
    var portraitCleanView by remember { mutableStateOf(false) }

    val activeVideoScaleMode = if (isLandscape) {
        SettingsManager.landscapeVideoScaleMode
    } else {
        SettingsManager.portraitVideoScaleMode
    }

    fun setLandscapeMode(landscape: Boolean) {
        val activity = context.findHostActivity() ?: return
        activity.requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        }
    }

    BackHandler(enabled = isLandscape) {
        setLandscapeMode(false)
    }

    val view = LocalView.current
    DisposableEffect(isLandscape, view) {
        val window = context.findHostActivity()?.window
        if (window != null && isLandscape) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (window != null && isLandscape) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.show(WindowInsetsCompat.Type.navigationBars())
                if (!isSheetVisible) {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }
        }
    }

    LaunchedEffect(isSheetVisible) {
        if (!isSheetVisible) {
            val activity = context.findHostActivity()
            if (activity != null && activity.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    LaunchedEffect(videoModeEnabled, isLandscape) {
        if (!videoModeEnabled && isLandscape) {
            setLandscapeMode(false)
        }
    }

    // Lightweight 16x16 artwork sample used as a luminous color-bloom backing inside the feathered glass
    val softBloomRequest = remember(ui.art) {
        ImageRequest.Builder(context)
            .data(ui.art)
            .size(16)
            .crossfade(300)
            .build()
    }

    // Upgrade single-artist YouTube credits (e.g. "Khan" -> "Khan & Noor & Yaani Karnawat")
    LaunchedEffect(ui.trackId) {
        if (ui.trackId.startsWith("yt_") && !ui.artist.contains("&") && !ui.artist.contains(",")) {
            val full = InnerTubeEngine.fetchFullArtistCredits(ui.trackId)
            if (!full.isNullOrBlank() && full.length > displayArtist.length) {
                displayArtist = full
            }
        }
    }

    var syncedLyricsLines by remember(ui.trackId) { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }

    LaunchedEffect(ui.trackId, ui.title, ui.artist) {
        val lines = withContext(Dispatchers.IO) {
            runCatching { LyricsRepository.getSyncedLyrics(ui.title, ui.artist) }.getOrDefault(emptyList())
        }
        syncedLyricsLines = lines.map { it.timestampMs to it.text }
    }

    val hostActivity = remember(context) { context.findHostActivity() as? MainActivity }
    val isInPip = hostActivity?.isInPipMode == true
    val canAutoEnterPip = videoModeEnabled && isPlayingFullVideo && ui.isPlaying && isSheetVisible

    LaunchedEffect(canAutoEnterPip) {
        hostActivity?.updatePipParams(canAutoEnterPip)
    }

    LaunchedEffect(ui.trackId, ui.title, ui.artist, visualMode, canvasEnabled, videoRefreshNonce) {
        if (ui.trackId.isBlank() || visualMode == PlayerVisualMode.ALBUM_ART) {
            canvasCandidates = emptyList()
            isPlayingFullVideo = false
            canvasStatus = "Album Art"
            return@LaunchedEffect
        }

        canvasStatus = if (visualMode == PlayerVisualMode.VIDEO) "Loading Video..." else "Finding Canvas..."

        val calculatedBestMs = withContext(Dispatchers.IO) {
            val trk = QueueManager.currentTrack ?: Track(
                id = ui.trackId,
                title = ui.title,
                artist = ui.artist,
                thumbnailUrl = ui.art?.toString().orEmpty(),
                durationMs = ui.durationMs,
            )
            val lines = runCatching { LyricsRepository.getSyncedLyrics(ui.title, ui.artist) }.getOrDefault(emptyList())
            BestPartCalculator.resolveAndCalculate(trk, lines).startMs
        }
        bestPartMs = calculatedBestMs

        val outcome = VideoCanvasResolver.resolveWithDiagnostics(
            trackId = ui.trackId,
            title = ui.title,
            artist = ui.artist,
            bestPartMs = calculatedBestMs,
            visualMode = visualMode,
            allowCanvasFallback = canvasEnabled,
        )
        isPlayingFullVideo = outcome.autoVideoModeActive
        canvasCandidates = outcome.candidates
        if (outcome.candidates.isEmpty()) {
            canvasStatus = outcome.debugSummary
        }
    }

    // Derive whether to show the centered sharp rounded-square cover card
    val showCenteredArtCard = (visualMode == PlayerVisualMode.ALBUM_ART || (!videoModeEnabled && canvasCandidates.isEmpty())) && !isLandscape && !isInPip

    // Adaptive glass ink & translucent tint (never solid opaque black)
    val isLightPalette = remember(seed) {
        val chroma = maxOf(seed.red, seed.green, seed.blue) - minOf(seed.red, seed.green, seed.blue)
        chroma > 0.14f && seed.luminance() > 0.55f
    }
    val glassTintTarget = remember(seed, isLightPalette) {
        if (isLightPalette) seed.shade(0.62f, 0.38f) else Color(0xFF0A0A0E)
    }
    val glassTint by animateColorAsState(glassTintTarget, tween(500), label = "canvasGlassTint")

    val primaryInk by animateColorAsState(
        targetValue = if (isLightPalette) Color(0xFF141414) else Color.White,
        animationSpec = tween(400),
        label = "primaryInk",
    )
    val chipFill = if (isLightPalette) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.14f)
    val chipBorder = if (isLightPalette) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.18f)
    val transportSideFill = if (isLightPalette) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.16f)
    val playPillFill by animateColorAsState(
        targetValue = if (isLightPalette) seed.shade(0.42f, 0.72f) else Color.White,
        animationSpec = tween(450),
        label = "playPillFill",
    )
    val playPillIconTint = if (isLightPalette) Color.White else Color.Black

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. VISUAL STAGE BACKGROUND (Captured by playerHaze)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { portraitCleanView = !portraitCleanView } }
                .graphicsLayer {
                    val p = queueProgressProvider().coerceIn(0f, 1f)
                    val scale = 1f - (0.055f * p)
                    scaleX = scale
                    scaleY = scale
                }
                .haze(playerHaze)
        ) {
            // Rich dark AMOLED-anchored gradient underneath (visible whenever both Video & Canvas are OFF)
            DarkAlbumArtBackdrop(seed = seed)

            // Mount LoopingVideoCanvas only when Video or Spotify Canvas is active
            AnimatedVisibility(
                visible = !showCenteredArtCard,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.fillMaxSize(),
            ) {
                LoopingVideoCanvas(
                    artworkUrl = bigArt,
                    candidates = canvasCandidates,
                    selectedQuality = if (isPlayingFullVideo) activeVideoQuality else null,
                    isPlaying = ui.isPlaying,
                    isVisible = isSheetVisible,
                    isInPip = isInPip,
                    blurArtwork = videoModeEnabled,
                    audioPositionProvider = ui.positionProvider,
                    scaleMode = when {
                        isInPip -> VideoScaleMode.FIT
                        isPlayingFullVideo -> activeVideoScaleMode
                        else -> VideoScaleMode.FILL
                    },
                    onStatusChanged = { canvasStatus = it },
                    onRequestRefreshStreams = { videoRefreshNonce++ },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (!isInPip && !isLandscape) {
            AnimatedVisibility(
                visible = !portraitCleanView,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!showCenteredArtCard) {
                        // Soft frosted color-bloom masked cleanly via DstIn (for full-bleed video/canvas)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0.00f to Color.Transparent,
                                            0.50f to Color.Transparent,
                                            0.62f to Color.Black.copy(alpha = 0.25f),
                                            0.76f to Color.Black.copy(alpha = 0.65f),
                                            0.90f to Color.Black.copy(alpha = 0.88f),
                                            1.00f to Color.Black,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                        ) {
                            if (videoModeEnabled) {
                                AsyncImage(
                                    model = softBloomRequest,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(if (isLightPalette) 0.42f else 0.34f),
                                )
                            }
                        }

                        // Smooth smoky glass tint
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.00f to Color.Transparent,
                                        0.48f to Color.Transparent,
                                        0.60f to glassTint.copy(alpha = 0.22f),
                                        0.72f to glassTint.copy(alpha = 0.52f),
                                        0.85f to glassTint.copy(alpha = 0.78f),
                                        1.00f to glassTint.copy(alpha = 0.92f),
                                    )
                                )
                        )
                    }

                    // Top readability vignette
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.32f),
                                    1.0f to Color.Transparent,
                                )
                            )
                    )

                    // PLAYER CHROME LAYER — Top Bar, Middle Stage Artwork, and Lower Controls Stack
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = queueProgressProvider().coerceIn(0f, 1f)
                                alpha = (1f - p * 2.3f).coerceIn(0f, 1f)
                                val scale = 1f - (0.04f * p)
                                scaleX = scale
                                scaleY = scale
                                translationY = p * 24.dp.toPx()
                            }
                    ) {
                        // Top Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = topSafePadding + 10.dp, start = 18.dp, end = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TopCanvasCircleButton(
                                icon = Icons.Rounded.KeyboardArrowDown,
                                description = "Collapse player",
                                haze = playerHaze,
                                onClick = actions.onCollapse,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (videoModeEnabled && isPlayingFullVideo) {
                                    TopCanvasCircleButton(
                                        icon = Icons.Rounded.Fullscreen,
                                        description = "Full landscape video",
                                        haze = playerHaze,
                                        onClick = { setLandscapeMode(true) },
                                    )
                                }
                                TopCanvasCircleButton(
                                    icon = Icons.Rounded.MoreVert,
                                    description = "More options",
                                    haze = playerHaze,
                                    onClick = actions.onMore,
                                )
                            }
                        }

                        // Middle Portrait Stage: Centered sharp square artwork when both Video & Canvas are OFF
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (showCenteredArtCard) {
                                CenteredSharpArtworkCard(
                                    artworkUrl = bigArt,
                                    contentDescription = ui.title,
                                    seed = seed,
                                    isPlaying = ui.isPlaying,
                                    onSwipeNext = actions.onNext,
                                    onSwipePrevious = actions.onPrevious,
                                )
                            }
                        }

                        // Lower Controls Pinned
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(bottom = 20.dp),
                        ) {
                            // 1. Bigger Title & Artist
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp),
                            ) {
                                Text(
                                    text = ui.title,
                                    color = primaryInk,
                                    fontSize = 32.sp,
                                    lineHeight = 36.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = (-0.6).sp,
                                    maxLines = 1,
                                    modifier = Modifier.basicMarquee(),
                                )
                                Spacer(Modifier.height(6.dp))
                                val formattedArtist = remember(displayArtist) {
                                    displayArtist.replace(", ", " & ")
                                }
                                Text(
                                    text = formattedArtist,
                                    color = primaryInk.copy(alpha = 0.86f),
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { actions.onArtistClick(displayArtist) },
                                )
                            }

                            Spacer(Modifier.height(18.dp))

                            // Action Pills Row
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                item(key = "like_dislike_split") {
                                    val leftPillShape = RoundedCornerShape(
                                        topStart = 21.dp, bottomStart = 21.dp,
                                        topEnd = 6.dp, bottomEnd = 6.dp
                                    )
                                    val rightPillShape = RoundedCornerShape(
                                        topStart = 6.dp, bottomStart = 6.dp,
                                        topEnd = 21.dp, bottomEnd = 21.dp
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .height(42.dp)
                                                .appGlass(shape = leftPillShape, tier = GlassTier.CHROME, haze = playerHaze, sampleBackdrop = true)
                                                .background(chipFill, leftPillShape)
                                                .border(0.75.dp, chipBorder, leftPillShape)
                                                .clickable {
                                                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    isDisliked = false
                                                    actions.onToggleFavorite()
                                                }
                                                .padding(horizontal = 15.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (ui.isFavorite) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                                contentDescription = "Like",
                                                tint = primaryInk,
                                                modifier = Modifier.size(19.dp),
                                            )
                                            Text(
                                                text = if (ui.isFavorite) "Liked" else "Like",
                                                color = primaryInk,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .height(42.dp)
                                                .appGlass(shape = rightPillShape, tier = GlassTier.CHROME, haze = playerHaze, sampleBackdrop = true)
                                                .background(chipFill, rightPillShape)
                                                .border(0.75.dp, chipBorder, rightPillShape)
                                                .clickable {
                                                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    isDisliked = !isDisliked
                                                    onDislike()
                                                }
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                                                contentDescription = "Dislike",
                                                tint = primaryInk,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }

                                item(key = "chip_video") {
                                    CanvasActionPill(
                                        icon = if (videoModeEnabled) Icons.Rounded.OndemandVideo else Icons.Rounded.PlayCircleOutline,
                                        label = if (videoModeEnabled) (if (isPlayingFullVideo) "Video Active" else "Video ON") else "Video OFF",
                                        ink = if (videoModeEnabled) Color.Black else primaryInk,
                                        fill = if (videoModeEnabled) Color.White else chipFill,
                                        border = if (videoModeEnabled) Color.White else chipBorder,
                                        haze = playerHaze,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            SettingsManager.toggleVideoMode(!videoModeEnabled)
                                        },
                                    )
                                }

                                item(key = "chip_lyrics") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.Lyrics,
                                        label = "Lyrics",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = actions.onLyrics,
                                    )
                                }

                                item(key = "chip_queue") {
                                    CanvasActionPill(
                                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                                        label = "Queue",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = actions.onQueue,
                                    )
                                }

                                item(key = "chip_best_part") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.AutoAwesome,
                                        label = "Best Part",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = { actions.onSeek(if (bestPartMs > 0L) bestPartMs else 30_000L) },
                                    )
                                }

                                item(key = "chip_audio_dsp") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.Tune,
                                        label = "Audio DSP",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = { showDspSheet = true },
                                    )
                                }

                                item(key = "chip_eq") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.GraphicEq,
                                        label = "EQ",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = actions.onEqualizer,
                                    )
                                }

                                item(key = "chip_output") {
                                    CanvasActionPill(
                                        icon = Icons.Rounded.Speaker,
                                        label = "Output",
                                        ink = primaryInk,
                                        fill = chipFill,
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = {
                                            val intent = Intent("com.android.settings.panel.action.MEDIA_OUTPUT").apply {
                                                putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)
                                            }
                                            runCatching { context.startActivity(intent) }
                                        },
                                    )
                                }

                                item(key = "chip_canvas") {
                                    CanvasActionPill(
                                        icon = if (canvasEnabled) Icons.Rounded.Movie else Icons.Rounded.Image,
                                        label = when {
                                            videoModeEnabled && isPlayingFullVideo -> "Video Active"
                                            canvasEnabled -> if (canvasStatus.contains("Canvas", ignoreCase = true)) canvasStatus else "Canvas On"
                                            else -> "Canvas Off"
                                        },
                                        ink = primaryInk,
                                        fill = if (canvasEnabled && !videoModeEnabled) chipFill else chipFill.copy(alpha = 0.08f),
                                        border = chipBorder,
                                        haze = playerHaze,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            SettingsManager.toggleImmersivePlayerArtwork(!canvasEnabled)
                                        },
                                    )
                                }

                                if (isPlayingFullVideo) {
                                    item(key = "chip_video_scale") {
                                        CanvasActionPill(
                                            icon = Icons.Rounded.AspectRatio,
                                            label = activeVideoScaleMode.shortLabel,
                                            ink = primaryInk,
                                            fill = chipFill,
                                            border = chipBorder,
                                            haze = playerHaze,
                                            onClick = { showScaleModePicker = true },
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(16.dp))

                            CanvasScrubberBlock(
                                trackId = ui.trackId,
                                positionProvider = ui.positionProvider,
                                durationMs = ui.durationMs,
                                activeTrackColor = if (isLightPalette) playPillFill else Color.White,
                                inactiveTrackColor = primaryInk.copy(alpha = 0.24f),
                                ink = primaryInk,
                                codecFill = chipFill,
                                onSeek = actions.onSeek,
                                modifier = Modifier.padding(horizontal = 22.dp),
                            )

                            Spacer(Modifier.height(18.dp))

                            // 3. Taller Stadium Transport Pills with Larger Icons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(74.dp)
                                        .appGlass(shape = CircleShape, tier = GlassTier.CHROME, haze = playerHaze, sampleBackdrop = true)
                                        .background(transportSideFill, CircleShape)
                                        .border(0.75.dp, chipBorder, CircleShape)
                                        .bouncyClick {
                                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            actions.onPrevious()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastRewind,
                                        contentDescription = "Previous",
                                        tint = primaryInk,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1.22f)
                                        .height(74.dp)
                                        .clip(CircleShape)
                                        .background(playPillFill)
                                        .bouncyClick {
                                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            actions.onPlayPause()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (ui.isPlaying) "Pause" else "Play",
                                        tint = playPillIconTint,
                                        modifier = Modifier.size(44.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(74.dp)
                                        .appGlass(shape = CircleShape, tier = GlassTier.CHROME, haze = playerHaze, sampleBackdrop = true)
                                        .background(transportSideFill, CircleShape)
                                        .border(0.75.dp, chipBorder, CircleShape)
                                        .bouncyClick {
                                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            actions.onNext()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastForward,
                                        contentDescription = "Next",
                                        tint = primaryInk,
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isInPip && isLandscape) {
            LandscapeVideoHud(
                title = ui.title,
                artist = displayArtist,
                durationMs = ui.durationMs,
                positionProvider = ui.positionProvider,
                isPlaying = ui.isPlaying,
                onPlayPauseClick = actions.onPlayPause,
                onNextClick = actions.onNext,
                onPrevClick = actions.onPrevious,
                onSeek = actions.onSeek,
                onCloseClick = { setLandscapeMode(false) },
                scaleMode = activeVideoScaleMode,
                onScaleModeClick = { showScaleModePicker = true },
                qualityLabel = if (videoModeEnabled && availableVideoQualities.isNotEmpty()) (activeVideoQuality?.qualityLabel ?: "Quality") else null,
                onQualityClick = { showQualityPicker = true },
                syncedLines = syncedLyricsLines,
                onSetPlaybackSpeed = { speed ->
                    SettingsManager.updatePlaybackParameters(speed, SettingsManager.playbackPitch)
                }
            )
        }

        if (showQualityPicker && availableVideoQualities.isNotEmpty()) {
            VideoQualityPickerOverlay(
                qualities = availableVideoQualities,
                activeQuality = activeVideoQuality,
                onSelectQuality = { chosen ->
                    selectedQualityUrl = chosen.url
                    SettingsManager.updatePreferredVideoQualityHeight(if (chosen.isHls) 0 else chosen.qualityHeight)
                },
                onDismiss = { showQualityPicker = false },
            )
        }

        if (showScaleModePicker && isPlayingFullVideo) {
            VideoScaleModePickerOverlay(
                activeMode = activeVideoScaleMode,
                onSelectMode = { chosen ->
                    SettingsManager.setVideoScaleMode(isLandscape = isLandscape, mode = chosen)
                },
                onDismiss = { showScaleModePicker = false },
            )
        }

        if (showDspSheet) {
            AudioDspAndCacheSheet(
                accent = seed,
                onApplyDspLive = {
                    @Suppress("OPT_IN_USAGE")
                    PlaybackService.applyLiveAudioDsp()
                },
                onOpenEqualizer = actions.onEqualizer,
                onDismiss = { showDspSheet = false },
            )
        }

        // 5. LIQUID GLASS QUEUE OVERLAY
        if (isQueueMounted) {
            LiquidGlassQueueOverlay(
                ui = ui,
                displayArtist = displayArtist,
                seed = seed,
                haze = playerHaze,
                topSafePadding = topSafePadding,
                progressProvider = queueProgressProvider,
                onDragFraction = onQueueDrag,
                onDragEnd = onQueueDragEnd,
                onPlayPause = actions.onPlayPause,
                onClose = actions.onQueue,
                queueContent = {
                    Column { queueContent() }
                },
            )
        }
    }
}

@Composable
private fun DarkAlbumArtBackdrop(
    seed: Color,
    modifier: Modifier = Modifier,
) {
    val topGlow = remember(seed) { seed.shade(0.28f, 0.34f) }
    val midTone = remember(seed) { seed.shade(0.11f, 0.18f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.00f to topGlow,
                    0.38f to midTone,
                    0.74f to Color(0xFF07070A),
                    1.00f to Color.Black,
                )
            )
    ) {
        // Subtle radial color lift behind the centered cover art
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        0.0f to seed.copy(alpha = 0.24f),
                        0.55f to seed.copy(alpha = 0.06f),
                        1.0f to Color.Transparent,
                    )
                )
        )
    }
}

@Composable
private fun CenteredSharpArtworkCard(
    artworkUrl: Any?,
    contentDescription: String,
    seed: Color,
    isPlaying: Boolean,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val cardShape = RoundedCornerShape(24.dp)

    // Kept unkeyed on trackId so the throw-out -> spring-in transition finishes cleanly when the track swaps
    val offsetX = remember { Animatable(0f) }
    val cardAlpha = remember { Animatable(1f) }
    var cardWidthPx by remember { mutableFloatStateOf(900f) }
    var isCommittingSkip by remember { mutableStateOf(false) }

    val latestOnNext by rememberUpdatedState(onSwipeNext)
    val latestOnPrev by rememberUpdatedState(onSwipePrevious)

    // Apple Music-inspired play/pause spring scale on GPU layer
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.87f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 320f,
            visibilityThreshold = 0.001f,
        ),
        label = "centeredArtPlayScale",
    )

    val sharpRequest = remember(artworkUrl) {
        ImageRequest.Builder(context)
            .data(artworkUrl)
            .crossfade(220)
            .build()
    }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle directional glass skip badges peeking behind the artwork as you pull
        SwipeSkipEdgeBadge(
            icon = Icons.Rounded.SkipPrevious,
            isRightEdge = false,
            progressProvider = {
                val w = cardWidthPx.coerceAtLeast(1f)
                (offsetX.value / (w * 0.28f)).coerceIn(0f, 1.15f)
            },
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp),
        )

        SwipeSkipEdgeBadge(
            icon = Icons.Rounded.SkipNext,
            isRightEdge = true,
            progressProvider = {
                val w = cardWidthPx.coerceAtLeast(1f)
                (-offsetX.value / (w * 0.28f)).coerceIn(0f, 1.15f)
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
        )

        // Swipable Sharp Cover Card
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 340.dp)
                .aspectRatio(1f)
                .onSizeChanged { if (it.width > 0) cardWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    val tracker = VelocityTracker()
                    var crossedThreshold = false

                    detectHorizontalDragGestures(
                        onDragStart = {
                            if (isCommittingSkip) return@detectHorizontalDragGestures
                            tracker.resetTracking()
                            crossedThreshold = false
                            scope.launch {
                                offsetX.stop()
                                cardAlpha.snapTo(1f)
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (isCommittingSkip) return@detectHorizontalDragGestures
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)

                            val w = cardWidthPx.coerceAtLeast(1f)
                            // Gentle rubber-band resistance past 42% card width
                            val resistance = if (abs(offsetX.value) > w * 0.42f) 0.45f else 1f
                            val nextX = (offsetX.value + dragAmount * resistance)
                                .coerceIn(-w * 0.78f, w * 0.78f)

                            val nowCrossed = abs(nextX) >= w * 0.26f
                            if (nowCrossed && !crossedThreshold) {
                                crossedThreshold = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (!nowCrossed && crossedThreshold) {
                                crossedThreshold = false
                            }

                            scope.launch { offsetX.snapTo(nextX) }
                        },
                        onDragEnd = {
                            if (isCommittingSkip) return@detectHorizontalDragGestures
                            val vx = tracker.calculateVelocity().x
                            val w = cardWidthPx.coerceAtLeast(1f)
                            val distThreshold = w * 0.26f
                            val velThreshold = 850f

                            val goNext = offsetX.value < -distThreshold ||
                                (vx < -velThreshold && offsetX.value < -w * 0.08f)
                            val goPrev = offsetX.value > distThreshold ||
                                (vx > velThreshold && offsetX.value > w * 0.08f)

                            if (goNext || goPrev) {
                                val exitDir = if (goNext) -1f else 1f
                                scope.launch {
                                    isCommittingSkip = true
                                    try {
                                        // 1. Throw current cover off-screen smoothly
                                        val fadeOutJob = launch {
                                            cardAlpha.animateTo(0f, tween(135, easing = FastOutLinearInEasing))
                                        }
                                        offsetX.animateTo(
                                            targetValue = exitDir * w * 1.12f,
                                            animationSpec = tween(145, easing = FastOutLinearInEasing),
                                        )
                                        fadeOutJob.join()

                                        // 2. Trigger skip while off-screen
                                        if (goNext) latestOnNext() else latestOnPrev()

                                        // 3. Stage incoming cover slightly from the opposite side and spring to center
                                        offsetX.snapTo(-exitDir * w * 0.36f)
                                        val fadeInJob = launch {
                                            cardAlpha.animateTo(1f, tween(200))
                                        }
                                        offsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.80f,
                                                stiffness = 340f,
                                                visibilityThreshold = 0.5f,
                                            ),
                                        )
                                        fadeInJob.join()
                                    } finally {
                                        isCommittingSkip = false
                                    }
                                }
                            } else {
                                // Elastic snap back to center on cancelled swipe
                                scope.launch {
                                    cardAlpha.snapTo(1f)
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.72f,
                                            stiffness = 420f,
                                            visibilityThreshold = 0.5f,
                                        ),
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            if (isCommittingSkip) return@detectHorizontalDragGestures
                            scope.launch {
                                cardAlpha.snapTo(1f)
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = 420f,
                                    ),
                                )
                            }
                        },
                    )
                }
                .graphicsLayer {
                    val w = cardWidthPx.coerceAtLeast(1f)
                    val dragFraction = (offsetX.value / w).coerceIn(-1.2f, 1.2f)
                    val dragScale = 1f - (abs(dragFraction) * 0.065f).coerceAtMost(0.08f)

                    translationX = offsetX.value
                    rotationZ = dragFraction * 5.2f
                    scaleX = playScale * dragScale
                    scaleY = playScale * dragScale
                    alpha = (cardAlpha.value * (1f - (abs(dragFraction) * 0.28f))).coerceIn(0f, 1f)
                }
                .shadow(
                    elevation = if (isPlaying) 28.dp else 14.dp,
                    shape = cardShape,
                    ambientColor = seed.copy(alpha = 0.55f),
                    spotColor = Color.Black.copy(alpha = 0.85f),
                )
                .clip(cardShape)
                .background(Color(0xFF141418))
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.06f),
                        )
                    ),
                    shape = cardShape,
                ),
        ) {
            AsyncImage(
                model = sharpRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SwipeSkipEdgeBadge(
    icon: ImageVector,
    isRightEdge: Boolean,
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(44.dp)
            .graphicsLayer {
                val p = progressProvider()
                val armed = p >= 1f
                alpha = ((p - 0.12f) / 0.88f).coerceIn(0f, 1f)
                val s = if (armed) 1.08f else (0.72f + 0.28f * p.coerceIn(0f, 1f))
                scaleX = s
                scaleY = s
                translationX = (if (isRightEdge) 10.dp.toPx() else -10.dp.toPx()) * (1f - p.coerceIn(0f, 1f))
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .border(0.8.dp, Color.White.copy(alpha = 0.34f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = if (isRightEdge) "Next track" else "Previous track",
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TopCanvasCircleButton(
    icon: ImageVector,
    description: String,
    haze: HazeState,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .appGlass(shape = CircleShape, tier = GlassTier.CHROME, haze = haze, sampleBackdrop = true)
            .background(Color.Black.copy(alpha = 0.24f), CircleShape)
            .border(0.85.dp, Color.White.copy(alpha = 0.30f), CircleShape)
            .bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(25.dp),
        )
    }
}

@Composable
private fun CanvasActionPill(
    icon: ImageVector,
    label: String,
    ink: Color,
    fill: Color,
    border: Color,
    haze: HazeState,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(42.dp)
            .appGlass(shape = CircleShape, tier = GlassTier.CHROME, haze = haze, sampleBackdrop = true)
            .background(fill, CircleShape)
            .border(0.75.dp, border, CircleShape)
            .bouncyClick(onClick)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = ink, modifier = Modifier.size(16.dp))
        Text(text = label, color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun CanvasScrubberBlock(
    trackId: String,
    positionProvider: () -> Long,
    durationMs: Long,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    ink: Color,
    codecFill: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPosMs = positionProvider()
    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
    val codecLabel = remember(PlaybackQualityManager.currentBitrateText) {
        val raw = PlaybackQualityManager.currentBitrateText
        when {
            raw.contains("OPUS", ignoreCase = true) -> "OPUS"
            raw.contains("FLAC", ignoreCase = true) -> "FLAC"
            raw.contains("MP3", ignoreCase = true) -> "MP3"
            else -> "AAC"
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        AppleMusicSlider(
            currentValue = currentPosMs.toFloat().coerceIn(0f, safeDuration),
            totalValue = safeDuration,
            onSeek = { targetMs -> onSeek(targetMs.toLong().coerceIn(0L, durationMs)) },
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp),
            activeColor = activeTrackColor,
            inactiveColor = inactiveTrackColor,
        )

        Spacer(Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatCanvasTime(currentPosMs),
                color = ink.copy(alpha = 0.88f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(codecFill)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.HighQuality,
                    contentDescription = null,
                    tint = ink.copy(alpha = 0.90f),
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = codecLabel,
                    color = ink.copy(alpha = 0.92f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    text = "-" + formatCanvasTime((durationMs - currentPosMs).coerceAtLeast(0L)),
                    color = ink.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun formatCanvasTime(ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
}

fun Context.findHostActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\FullScreenCanvasPlayer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\GlassKit.kt =====
package com.deep.musicplayer.ui.applemusic

import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.ui.theme.Motion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeChild

/** Pure AMOLED canvas shared across all tabs and detail screens. */
val AmoledBlack = Color(0xFF000000)

/** Provided once in MainActivity so every screen, card, bar, sheet, and dialog can sample live blur. */
val LocalAppHazeState = compositionLocalOf<HazeState?> { null }

/** Dynamic artwork/theme accent for active glass pills and highlights. */
val LocalAppGlassAccent = compositionLocalOf { Color(0xFFFA233B) }

enum class GlassTier {
    /** Cards, mood chips, playlist tiles, settings groups (lightweight for 120Hz lists). */
    SUBTLE,
    /** Floating tab bar, mini-player, search bar, circular top-bar buttons. */
    CHROME,
    /** Modal bottom sheets (Queue, EQ, SongMenu, SettingsBottomSheet). */
    SHEET,
    /** Floating dialogs (Update, Spotify/YT Login). */
    DIALOG,
    /** Active / accent-tinted glass pills and buttons. */
    ACCENT
}

@Immutable
data class GlassSpec(
    val blurRadius: Dp,
    val tint: Color,
    val fallbackFill: Color,
    val borderWidth: Dp,
    val specularStrength: Float,
    val shadowStrength: Float,
    val noiseFactor: Float
)

fun glassSpecFor(tier: GlassTier, accent: Color = Color(0xFFFA233B)): GlassSpec {
    val baseDark = if (SettingsManager.isPureAmoledMode) Color.Black else Color(0xFF121216)
    return when (tier) {
        GlassTier.SUBTLE -> GlassSpec(
            blurRadius = 14.dp,
            tint = baseDark.copy(alpha = 0.36f),
            fallbackFill = Color(0xFF141418).copy(alpha = 0.84f),
            borderWidth = 0.65.dp,
            specularStrength = 0.55f,
            shadowStrength = 0.45f,
            noiseFactor = 0.02f
        )
        GlassTier.CHROME -> GlassSpec(
            blurRadius = 22.dp,
            tint = baseDark.copy(alpha = 0.32f),
            fallbackFill = Color(0xFF181920).copy(alpha = 0.88f),
            borderWidth = 0.75.dp,
            specularStrength = 1.0f,
            shadowStrength = 0.75f,
            noiseFactor = 0.03f
        )
        GlassTier.SHEET -> GlassSpec(
            blurRadius = 28.dp,
            tint = baseDark.copy(alpha = 0.68f),
            fallbackFill = Color(0xFF0E0E12).copy(alpha = 0.95f),
            borderWidth = 0.85.dp,
            specularStrength = 0.85f,
            shadowStrength = 0.80f,
            noiseFactor = 0.03f
        )
        GlassTier.DIALOG -> GlassSpec(
            blurRadius = 32.dp,
            tint = baseDark.copy(alpha = 0.74f),
            fallbackFill = Color(0xFF14141A).copy(alpha = 0.96f),
            borderWidth = 0.9.dp,
            specularStrength = 0.95f,
            shadowStrength = 0.85f,
            noiseFactor = 0.03f
        )
        GlassTier.ACCENT -> GlassSpec(
            blurRadius = 18.dp,
            tint = accent.copy(alpha = 0.28f),
            fallbackFill = accent.copy(alpha = 0.34f),
            borderWidth = 0.8.dp,
            specularStrength = 1.0f,
            shadowStrength = 0.55f,
            noiseFactor = 0.02f
        )
    }
}

/**
 * Unified Liquid Glass modifier (Haze 0.7.x compatible).
 * Set [sampleBackdrop] = false for items inside a fast-scrolling LazyColumn/LazyRow
 * so they still get crisp glass rim lighting & specular depth at locked 120Hz without
 * spawning dozens of per-item backdrop blur passes.
 */
fun Modifier.appGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    tier: GlassTier = GlassTier.CHROME,
    haze: HazeState? = null,
    accent: Color? = null,
    sampleBackdrop: Boolean = tier != GlassTier.SUBTLE,
    enabled: Boolean = true,
): Modifier = composed {
    val resolvedHaze = haze ?: LocalAppHazeState.current
    val resolvedAccent = accent ?: LocalAppGlassAccent.current
    val spec = remember(tier, resolvedAccent, SettingsManager.isPureAmoledMode) {
        glassSpecFor(tier, resolvedAccent)
    }
    val useRealBlur = enabled &&
        sampleBackdrop &&
        resolvedHaze != null &&
        SettingsManager.isLiquidGlassPlayer &&
        !SettingsManager.isReduceEffectsEnabled

    val base = if (useRealBlur && resolvedHaze != null) {
        this
            .clip(shape)
            .hazeChild(
                state = resolvedHaze,
                shape = shape,
                style = HazeStyle(
                    tint = spec.tint,
                    blurRadius = spec.blurRadius,
                    noiseFactor = spec.noiseFactor
                )
            )
    } else {
        this
            .clip(shape)
            .background(spec.fallbackFill, shape)
    }

    base
        .border(
            width = spec.borderWidth,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.34f * spec.specularStrength),
                    Color.White.copy(alpha = 0.05f),
                    Color.White.copy(alpha = 0.18f * spec.specularStrength),
                ),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
            shape = shape,
        )
        .glassSpecular(shape, spec.specularStrength)
        .innerShadow(shape, spec.shadowStrength)
}

/** Existing call-site compatible Liquid Glass modifier. */
fun Modifier.glass(
    haze: HazeState,
    shape: Shape,
    tint: Color = Color.White.copy(alpha = 0.05f),
    blur: Dp = 24.dp,
    strength: Float = 1f,
): Modifier = composed {
    val useRealBlur = SettingsManager.isLiquidGlassPlayer && !SettingsManager.isReduceEffectsEnabled
    val base = if (useRealBlur) {
        this
            .clip(shape)
            .hazeChild(
                state = haze,
                shape = shape,
                style = HazeStyle(
                    tint = tint,
                    blurRadius = blur,
                    noiseFactor = 0.03f
                )
            )
    } else {
        this
            .clip(shape)
            .background(Color(0xFF1A1B22).copy(alpha = 0.88f), shape)
    }

    base
        .border(
            width = 0.75.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(0.38f * strength),
                    Color.White.copy(0.06f),
                    Color.White.copy(0.22f * strength),
                ),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
            shape = shape,
        )
        .glassSpecular(shape, strength)
        .innerShadow(shape, strength)
}

/** Existing call-site compatible surface for floating player and navigation dock. */
@Composable
fun Modifier.liquidGlassSurface(
    haze: HazeState,
    shape: Shape,
    tintAlpha: Float = 0.32f,
): Modifier {
    val useRealBlur = SettingsManager.isLiquidGlassPlayer && !SettingsManager.isReduceEffectsEnabled
    val tint = if (SettingsManager.isPureAmoledMode) {
        Color.Black.copy(alpha = tintAlpha)
    } else {
        Color(0xFF121212).copy(alpha = tintAlpha)
    }
    val base = if (useRealBlur) {
        clip(shape).hazeChild(
            state = haze,
            shape = shape,
            style = HazeStyle(
                tint = tint,
                blurRadius = 18.dp,
                noiseFactor = 0.025f,
            ),
        )
    } else {
        clip(shape).background(Color(0xFF181920).copy(alpha = 0.90f), shape)
    }
    return base
        .border(
            width = 0.75.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.28f),
                    Color.White.copy(alpha = 0.06f),
                    Color.White.copy(alpha = 0.16f),
                ),
                start = Offset.Zero,
                end = Offset.Infinite,
            ),
            shape = shape,
        )
        .glassSpecular(shape, strength = 0.95f)
        .innerShadow(shape, strength = 0.65f)
}

/**
 * In-List Glass Card Modifier.
 * Lightweight specular glass styling (no per-row live backdrop blur shader)
 * so long scrolling lists stay locked at 120Hz while letting AmbientGlassCanvas shine through.
 */
fun Modifier.listGlassCard(
    cornerRadius: Dp = 20.dp,
    accentTint: Color = Color.White
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    accentTint.copy(alpha = 0.11f),
                    accentTint.copy(alpha = 0.04f)
                )
            ),
            shape
        )
        .border(
            width = 0.75.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f),
                    Color.White.copy(alpha = 0.06f),
                    Color.White.copy(alpha = 0.14f)
                )
            ),
            shape = shape
        )
}

// ---------- Reusable App-Wide Glass Containers ----------

/** Use for cards on Home, Explore, Library, Settings, Recap, and Together tabs. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    tier: GlassTier = GlassTier.SUBTLE,
    sampleBackdrop: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .appGlass(shape = shape, tier = tier, sampleBackdrop = sampleBackdrop)
            .padding(contentPadding),
        content = content
    )
}

/** Use inside ModalBottomSheet(containerColor = Color.Transparent, dragHandle = null). */
@Composable
fun GlassSheetSurface(
    modifier: Modifier = Modifier,
    topCornerRadius: Dp = 28.dp,
    showHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(topStart = topCornerRadius, topEnd = topCornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .appGlass(shape = shape, tier = GlassTier.SHEET, sampleBackdrop = true)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showHandle) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.30f))
            )
        }
        content()
    }
}

/** Use for AppUpdateDialog, SpotifyLoginDialog, YtMusicLoginDialog, and alerts. */
@Composable
fun GlassDialogSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        color = Color.Transparent,
        shape = shape,
        modifier = modifier.appGlass(shape = shape, tier = GlassTier.DIALOG, sampleBackdrop = false)
    ) {
        Column(modifier = Modifier.padding(20.dp), content = content)
    }
}

/** Pill chip for moods, genres, search filters, and active tags. */
@Composable
fun GlassPill(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    haze: HazeState? = null,
    sampleBackdrop: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .bouncyClick(onClick)
            .appGlass(
                shape = CircleShape,
                tier = if (selected) GlassTier.ACCENT else GlassTier.SUBTLE,
                haze = haze,
                sampleBackdrop = sampleBackdrop
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content
    )
}

/** Specular top rim light for thick glass surfaces. */
fun Modifier.glassSpecular(shape: Shape, strength: Float = 1f): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    drawOutline(
        outline = outline,
        brush = Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = 0.30f * strength),
            0.14f to Color.Transparent,
        ),
    )
    drawOutline(
        outline = outline,
        brush = Brush.verticalGradient(
            0.14f to Color.Transparent,
            0.34f to Color.White.copy(alpha = 0.06f * strength),
        ),
    )
    drawOutline(
        outline = outline,
        brush = Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = 0.54f * strength),
            0.30f to Color.Transparent,
        ),
        style = Stroke(width = 1.dp.toPx()),
    )
}

/** Subtle bottom inner shade for glass depth. */
fun Modifier.innerShadow(shape: Shape, strength: Float = 1f): Modifier = drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    drawOutline(
        outline = outline,
        brush = Brush.verticalGradient(
            0.55f to Color.Transparent,
            1.00f to Color.Black.copy(alpha = 0.14f * strength),
        ),
    )
}

fun Modifier.bouncyClick(onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = if (pressed) tween(90, easing = FastOutSlowInEasing) else Motion.bouncy(),
        label = "pressScale"
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = null, onClick = onClick)
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bouncyClickable(
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (pressed) tween(90, easing = FastOutSlowInEasing) else Motion.bouncy(),
        label = "pressScale"
    )
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = source,
            indication = null,
            onClick = onClick,
            onLongClick = if (onLongClick != null) {
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            } else null
        )
}

fun Color.shade(value: Float, saturation: Float = 1f): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(toArgb(), hsv)
    hsv[1] = (hsv[1] * saturation).coerceIn(0f, 1f)
    hsv[2] = (hsv[2] * value).coerceIn(0f, 1f)
    return Color(AndroidColor.HSVToColor(hsv))
}

/** Page background: artwork color dissolving into true #000000 AMOLED black. */
fun detailBackground(seed: Color): Brush = Brush.verticalGradient(
    0.00f to seed.shade(0.50f),
    0.32f to seed.shade(0.32f),
    0.60f to seed.shade(0.12f),
    1.00f to if (SettingsManager.isPureAmoledMode) Color.Black else Color(0xFF0A0A0C),
)

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\GlassKit.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\GlassSelectionPill.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.SettingsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

@Stable
class GlassPillMotion(
    private val scope: CoroutineScope,
    initialIndex: Int = 0,
) {
    private val anim = Animatable(initialIndex.toFloat())
    private var settleJob: Job? = null

    var position by mutableFloatStateOf(initialIndex.toFloat())
        private set

    var isDragging by mutableStateOf(false)
        private set

    /** Horizontal drag delta used to drive liquid stretch while scrubbing tabs. */
    var dragVelocity by mutableFloatStateOf(0f)
        private set

    fun animateTo(index: Int) {
        val target = index.toFloat()
        settleJob?.cancel()
        settleJob = scope.launch {
            anim.snapTo(position)
            anim.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = 0.74f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) {
                position = value
            }
        }
    }

    fun startDrag(step: Float) {
        settleJob?.cancel()
        isDragging = true
        dragVelocity = 0f
        position = step
    }

    fun dragTo(step: Float) {
        dragVelocity = (step - position).coerceIn(-0.45f, 0.45f)
        position = step
    }

    fun release(targetIndex: Int) {
        isDragging = false
        dragVelocity = 0f
        animateTo(targetIndex)
    }
}

/**
 * Liquid selection lens that rides inside GlassTabBar.
 * Swells slightly when dragged and stretches along the movement axis like iOS Liquid Glass.
 */
@Composable
fun GlassSelectionPill(
    motion: GlassPillMotion,
    accent: Color,
    glassEnabled: Boolean = SettingsManager.isLiquidGlassPlayer,
    modifier: Modifier = Modifier,
) {
    val activeDrag = motion.isDragging
    val velocityStretch = abs(motion.dragVelocity).coerceIn(0f, 0.25f)

    val scaleX by animateFloatAsState(
        targetValue = if (activeDrag) 1.08f + velocityStretch * 0.45f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "pillScaleX",
    )
    val scaleY by animateFloatAsState(
        targetValue = if (activeDrag) 1.10f - velocityStretch * 0.22f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "pillScaleY",
    )

    val fillBrush = if (glassEnabled) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (activeDrag) 0.28f else 0.19f),
                accent.copy(alpha = if (activeDrag) 0.22f else 0.14f),
                Color.White.copy(alpha = if (activeDrag) 0.14f else 0.08f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.10f),
            ),
        )
    }

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (activeDrag) 0.65f else 0.42f),
            accent.copy(alpha = 0.24f),
            Color.White.copy(alpha = 0.20f),
        ),
        start = Offset.Zero,
        end = Offset.Infinite,
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                this.scaleX = scaleX
                this.scaleY = scaleY
            }
            .clip(CircleShape)
            .background(fillBrush, CircleShape)
            .border(width = 0.85.dp, brush = rimBrush, shape = CircleShape)
            .drawBehind {
                if (!glassEnabled) return@drawBehind
                val outline = CircleShape.createOutline(size, layoutDirection, this)
                // Crisp top Fresnel meniscus highlight
                drawOutline(
                    outline = outline,
                    brush = Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = if (activeDrag) 0.55f else 0.36f),
                        0.38f to Color.Transparent,
                    ),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\GlassSelectionPill.kt =====

