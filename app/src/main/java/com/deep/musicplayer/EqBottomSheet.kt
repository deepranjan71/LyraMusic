package com.deep.musicplayer

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassDialogSurface
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import kotlin.math.abs
import kotlin.math.roundToInt

/* ───────────── Theme ───────────── */

private const val MAX_DB = 15f // matches EqualizerManager (-15..+15)
private val Muted = Color.White.copy(alpha = 0.58f)
private val TrackInactive = Color.White.copy(alpha = 0.14f)
private val WarnAmber = Color(0xFFFF9F0A)
private val SafeGreen = Color(0xFF30D158)
private val Surface1 = Color.White.copy(alpha = 0.06f)
private val Surface2 = Color.White.copy(alpha = 0.12f)
private val Cyan = Color(0xFF64D2FF)
private val Violet = Color(0xFFBF5AF2)
private val Hot = Color(0xFF64D2FF)
private val AccentBrush = Brush.horizontalGradient(listOf(Cyan, Violet, Hot))
private enum class EqControlMode(val label: String) {
    CURVE("Curve"), TONE("Tone"), BANDS("Bands")
}

/* ───────────── Preset categories (derived, no changes to AutoEqProfile) ───────────── */

private enum class EqCategory(val label: String) {
    ALL("All"), CUSTOM("Custom"), GENRE("Genre"), HEADPHONES("Headphones"), SCENE("Scene")
}

private val sceneNames = setOf(
    "Workout Pump", "Gaming Focus", "Movie Theater",
    "ASMR Whisper", "Sleep Sounds", "Focus & Study",
    "Night Mode", "Car Ride", "Phone Speaker Boost", "Warm & Smooth",
    "Cinematic Surround", "Wide Stage", "Studio Clarity", "Room Correction Lite", "Concert Hall"
)
private val deviceBrands = setOf(
    "Sony", "Apple", "Sennheiser", "Bose", "Audio-Technica", "AKG",
    "Samsung", "boAt", "Beats", "JBL"
)

private fun categoryOf(p: AutoEqProfile): EqCategory = when {
    p.brand in deviceBrands || p.name.startsWith("Harman") -> EqCategory.HEADPHONES
    p.name in sceneNames -> EqCategory.SCENE
    else -> EqCategory.GENRE
}

/* ───────────── Sheet ───────────── */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqBottomSheet(
    onDismiss: () -> Unit,
    currentAudioSessionId: Int = 0,
    recentTracks: List<Track> = emptyList()
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = LocalAppGlassAccent.current

    LaunchedEffect(Unit) { EqStudioDsp.init(context) }
    LaunchedEffect(currentAudioSessionId) {
        if (currentAudioSessionId != 0) {
            EqualizerManager.attachToAudioSession(currentAudioSessionId)
            EqStudioDsp.attachToSession(currentAudioSessionId)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        dragHandle = null,
        modifier = Modifier.fillMaxSize()
    ) {
        val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.93f)
                .appGlass(shape = sheetShape, tier = GlassTier.SHEET, sampleBackdrop = false)
                .background(
                    Brush.verticalGradient(
                        0f to accent.copy(alpha = 0.16f),
                        0.28f to Color(0xFF0A0A0E).copy(alpha = 0.92f),
                        1f to Color.Black
                    ),
                    shape = sheetShape
                )
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.30f))
                )
                EqualizerContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    hasSession = currentAudioSessionId != 0,
                    recentTracks = recentTracks,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

/**
 * Shared by EqBottomSheet and SettingsScreen's EqualizerSubPage.
 */
@Composable
fun EqualizerContent(
    modifier: Modifier = Modifier,
    hasSession: Boolean = true,
    recentTracks: List<Track> = emptyList(),
    onDismiss: (() -> Unit)? = null,
    showHeader: Boolean = true,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val accent = LocalAppGlassAccent.current

    LaunchedEffect(Unit) { EqStudioDsp.init(context) }

    var category by remember { mutableStateOf(EqCategory.ALL) }
    var presetQuery by remember { mutableStateOf("") }
    var activeCustomName by remember { mutableStateOf<String?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var controlMode by remember {
        mutableStateOf(
            when (EqualizerManager.controlMode) {
                "TONE" -> EqControlMode.TONE
                "BANDS" -> EqControlMode.BANDS
                else -> EqControlMode.CURVE
            }
        )
    }
    var toneX by remember { mutableFloatStateOf(EqualizerManager.toneX) }
    var toneY by remember { mutableFloatStateOf(EqualizerManager.toneY) }
    var focusedTone by remember { mutableStateOf(EqualizerManager.isToneFocused) }

    val profiles = remember { EqualizerManager.autoEqProfiles.distinctBy { it.name } }
    val suggestion = remember(recentTracks) {
        if (recentTracks.isEmpty()) null else EqualizerManager.suggestPreset(recentTracks)
    }
    val selectedPreset = EqualizerManager.selectedPreset
    val eqEnabled = EqualizerManager.isEnabled
    val isComparing = EqStudioDsp.isBypassedForCompare
    val peakBandDb = EqualizerManager.bandLevels.maxOrNull() ?: 0
    val effectivePeakDb = peakBandDb + EqStudioDsp.preampDb
    val hasClipRisk = eqEnabled && effectivePeakDb > 10
    val curveBrush = remember(accent) {
        Brush.horizontalGradient(listOf(accent, Color(0xFF64D2FF), Color(0xFFBF5AF2)))
    }

    Column(
        modifier
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onDismiss != null) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                            .bouncyClick(onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Studio EQ", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = when {
                            isComparing -> "Bypassed — listening to raw audio"
                            !eqEnabled -> "Equalizer turned off"
                            !hasSession -> "Play a track to audition changes"
                            activeCustomName != null -> "Custom • $activeCustomName"
                            else -> selectedPreset
                        },
                        color = if (isComparing) WarnAmber else Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HoldToComparePill(
                    enabled = eqEnabled,
                    isBypassed = isComparing,
                    onBypassChange = { bypass ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        EqStudioDsp.setCompareBypass(bypass)
                    }
                )
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = eqEnabled,
                    onCheckedChange = { EqualizerManager.toggleEnable(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accent,
                        uncheckedTrackColor = TrackInactive,
                        uncheckedThumbColor = Muted,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }
        }

        // Auto-suggest
        AnimatedVisibility(
                visible = suggestion != null && suggestion != selectedPreset,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
                if (suggestion != null) {
                    SuggestionCard(suggestion, accent) {
                        activeCustomName = null
                        EqualizerManager.applyPreset(suggestion)
                    }
                }
            }

            AnimatedVisibility(
                visible = hasClipRisk,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appGlass(
                            shape = RoundedCornerShape(18.dp),
                            tier = GlassTier.ACCENT,
                            accent = WarnAmber,
                            sampleBackdrop = false
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = WarnAmber, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("High Peak Gain (+$effectivePeakDb dB)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Normalize to keep your curve clean without clipping", color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
                    }
                    GlassPill(
                        selected = false,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            EqStudioDsp.normalizeHeadroom()
                            Toast.makeText(context, "Curve headroom normalized", Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Normalize", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EqControlMode.entries.forEach { mode ->
                    val selectedMode = mode == controlMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (selectedMode) Modifier.appGlass(
                                    shape = CircleShape,
                                    tier = GlassTier.ACCENT,
                                    accent = accent,
                                    sampleBackdrop = false
                                ) else Modifier.clip(CircleShape)
                            )
                            .bouncyClick {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlMode = mode
                                when (mode) {
                                    EqControlMode.TONE -> EqualizerManager.setTone(toneX, toneY, focusedTone)
                                    EqControlMode.BANDS -> EqualizerManager.controlMode = "BANDS"
                                    EqControlMode.CURVE -> EqualizerManager.controlMode = "CURVE"
                                }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            mode.label,
                            color = if (selectedMode) Color.White else Muted,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            when (controlMode) {
                EqControlMode.CURVE -> InteractiveCurveCard(
                    levels = EqualizerManager.bandLevels,
                    frequencies = EqualizerManager.bandFrequencies,
                    enabled = eqEnabled,
                    accent = accent,
                    curveBrush = curveBrush,
                    onBandChange = { index, level ->
                        activeCustomName = null
                        EqualizerManager.setBand(index, level)
                    }
                )

                EqControlMode.TONE -> GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Box(Modifier.fillMaxWidth()) {
                        TonePad(
                            x = toneX,
                            y = toneY,
                            enabled = eqEnabled,
                            accent = accent,
                            onChange = { x, y ->
                                activeCustomName = null
                                toneX = x
                                toneY = y
                                EqualizerManager.setTone(x, y, focusedTone)
                            }
                        )
                        Text(
                            "WARM",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp)
                        )
                        Text(
                            "BRIGHT",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)
                        )
                        Text(
                            "PUNCHY",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                        )
                        Text(
                            "SMOOTH",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassPill(
                                selected = !focusedTone,
                                onClick = {
                                    activeCustomName = null
                                    focusedTone = false
                                    EqualizerManager.setTone(toneX, toneY, false)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text("Broad", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            GlassPill(
                                selected = focusedTone,
                                onClick = {
                                    activeCustomName = null
                                    focusedTone = true
                                    EqualizerManager.setTone(toneX, toneY, true)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text("Focused", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text(
                            text = "Tilt ${toneX.roundToInt()} • Shape ${toneY.roundToInt()}",
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                }

                EqControlMode.BANDS -> GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Graphic Bands (dB)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (hasClipRisk) "Peak +$effectivePeakDb dB" else "Headroom OK",
                            color = if (hasClipRisk) WarnAmber else SafeGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EqualizerManager.bandLevels.forEachIndexed { index, level ->
                            VerticalBandSlider(
                                level = level,
                                frequency = EqualizerManager.bandFrequencies.getOrElse(index) { "" },
                                enabled = eqEnabled,
                                accent = accent,
                                onLevelChange = {
                                    activeCustomName = null
                                    EqualizerManager.setBand(index, it)
                                }
                            )
                        }
                    }
                }
            }

            GlassCard(shape = RoundedCornerShape(24.dp), contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Sound Enhancer", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPill(
                            selected = false,
                            onClick = { showSavePresetDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, null, tint = accent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        GlassPill(
                            selected = false,
                            onClick = {
                                activeCustomName = null
                                EqualizerManager.reset()
                                EqStudioDsp.resetExtras()
                                Toast.makeText(context, "Equalizer flattened", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text("Flat", color = Color.White.copy(alpha = 0.80f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                EnhancerSlider(
                    label = "Preamp / Loudness",
                    valueLabel = "+${EqStudioDsp.preampDb} dB",
                    value = EqStudioDsp.preampDb.toFloat(),
                    valueRange = 0f..10f,
                    enabled = eqEnabled,
                    accent = accent,
                    onChange = {
                        activeCustomName = null
                        EqStudioDsp.setPreamp(it.roundToInt())
                    }
                )
                EnhancerSlider(
                    label = "Bass Boost",
                    valueLabel = "${EqualizerManager.bassBoostStrength / 10}%",
                    value = EqualizerManager.bassBoostStrength.toFloat(),
                    valueRange = 0f..1000f,
                    enabled = eqEnabled,
                    accent = accent,
                    onChange = {
                        activeCustomName = null
                        EqualizerManager.setBass(it.roundToInt())
                    }
                )
                EnhancerSlider(
                    label = "3D Stage Virtualizer",
                    valueLabel = "${EqualizerManager.virtualizerStrength / 10}%",
                    value = EqualizerManager.virtualizerStrength.toFloat(),
                    valueRange = 0f..1000f,
                    enabled = eqEnabled,
                    accent = accent,
                    onChange = {
                        activeCustomName = null
                        EqualizerManager.setVirtual(it.roundToInt())
                    }
                )
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                Spacer(Modifier.height(12.dp))
                Text("Room Acoustics (Reverb)", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RoomReverbPreset.entries, key = { it.name }) { room ->
                        val active = EqStudioDsp.reverb == room
                        GlassPill(
                            selected = active,
                            onClick = {
                                if (eqEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeCustomName = null
                                    EqStudioDsp.setReverbPreset(room)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = room.label,
                                color = if (active) Color.White else Muted,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Presets & AutoEQ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (presetQuery.isEmpty()) {
                            Text(
                                "Search headphones, genres, scenes...",
                                color = Color.White.copy(alpha = 0.42f),
                                fontSize = 13.sp
                            )
                        }
                        BasicTextField(
                            value = presetQuery,
                            onValueChange = { presetQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (presetQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = Muted,
                            modifier = Modifier.size(18.dp).clickable { presetQuery = "" }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EqCategory.entries, key = { it.name }) { item ->
                        val active = item == category
                        GlassPill(
                            selected = active,
                            onClick = { category = item },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            val categoryTitle = if (item == EqCategory.CUSTOM && EqStudioDsp.customPresets.isNotEmpty()) {
                                "${item.label} (${EqStudioDsp.customPresets.size})"
                            } else item.label
                            Text(
                                categoryTitle,
                                color = if (active) Color.White else Muted,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                val query = presetQuery.trim()
                val matchingCustom = EqStudioDsp.customPresets.filter {
                    (category == EqCategory.ALL || category == EqCategory.CUSTOM) &&
                        (query.isEmpty() || it.name.contains(query, ignoreCase = true))
                }
                val matchingProfiles = remember(category, query, profiles) {
                    if (category == EqCategory.CUSTOM) emptyList()
                    else profiles.filter { profile ->
                        val categoryMatches = category == EqCategory.ALL || categoryOf(profile) == category
                        val queryMatches = query.isEmpty() ||
                            profile.name.contains(query, ignoreCase = true) ||
                            profile.brand.contains(query, ignoreCase = true)
                        categoryMatches && queryMatches
                    }
                }

                if (matchingCustom.isEmpty() && matchingProfiles.isEmpty()) {
                    GlassCard(shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(16.dp)) {
                        Text(
                            text = if (category == EqCategory.CUSTOM) {
                                "No saved presets yet — tap Save above to store your current sound."
                            } else {
                                "No presets match \"$presetQuery\""
                            },
                            color = Muted,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(matchingCustom, key = { "custom_${it.name}" }) { preset ->
                            PresetGlassCard(
                                name = preset.name,
                                subtitle = "Custom • +${preset.preampDb} dB",
                                levels = preset.bandLevels,
                                selected = activeCustomName == preset.name,
                                accent = accent,
                                curveBrush = curveBrush,
                                onDelete = {
                                    EqStudioDsp.deleteCustomPreset(preset.name)
                                    if (activeCustomName == preset.name) activeCustomName = null
                                },
                                onClick = {
                                    activeCustomName = preset.name
                                    EqStudioDsp.applyCustomPreset(preset)
                                }
                            )
                        }
                        items(matchingProfiles, key = { it.name }) { profile ->
                            PresetGlassCard(
                                name = profile.name,
                                subtitle = profile.brand,
                                levels = profile.bandLevels,
                                selected = activeCustomName == null && profile.name == selectedPreset,
                                accent = accent,
                                curveBrush = curveBrush,
                                onClick = {
                                    activeCustomName = null
                                    EqualizerManager.applyPreset(profile.name)
                                }
                            )
                        }
                    }
                }
            }

            if (showSavePresetDialog) {
                SaveCustomPresetDialog(
                    accent = accent,
                    onDismiss = { showSavePresetDialog = false },
                    onSave = { name ->
                        if (EqStudioDsp.saveCustomPreset(name)) {
                            activeCustomName = name.trim()
                            Toast.makeText(context, "Saved preset \"${name.trim()}\"", Toast.LENGTH_SHORT).show()
                        }
                        showSavePresetDialog = false
                    }
                )
            }
        }
    }

/* ───────────── Pieces ───────────── */

@Composable
private fun HoldToComparePill(
    enabled: Boolean,
    isBypassed: Boolean,
    onBypassChange: (Boolean) -> Unit,
) {
    val latestCallback by rememberUpdatedState(onBypassChange)
    val latestEnabled by rememberUpdatedState(enabled)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .appGlass(
                shape = CircleShape,
                tier = if (isBypassed) GlassTier.ACCENT else GlassTier.SUBTLE,
                accent = WarnAmber,
                sampleBackdrop = false
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false).consume()
                    if (!latestEnabled) return@awaitEachGesture
                    latestCallback(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        latestCallback(false)
                    }
                }
            }
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Icon(Icons.AutoMirrored.Rounded.CompareArrows, "Hold to compare raw audio", tint = Color.White, modifier = Modifier.size(15.dp))
        Text(if (isBypassed) "RAW" else "A/B", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun InteractiveCurveCard(
    levels: List<Int>,
    frequencies: List<String>,
    enabled: Boolean,
    accent: Color,
    curveBrush: Brush,
    onBandChange: (Int, Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val onChange by rememberUpdatedState(onBandChange)
    val currentLevels by rememberUpdatedState(levels)
    var activeIndex by remember { mutableIntStateOf(-1) }

    GlassCard(shape = RoundedCornerShape(24.dp), contentPadding = PaddingValues(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val activeLevel = levels.getOrNull(activeIndex)
            Text(
                text = if (activeLevel != null && activeIndex in frequencies.indices) {
                    "${frequencies[activeIndex]} • ${if (activeLevel > 0) "+" else ""}$activeLevel dB"
                } else "Touch & drag across curve to sculpt",
                color = if (activeLevel != null) accent else Muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text("±15 dB", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black.copy(alpha = 0.42f))
                .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(enabled, levels.size) {
                        if (!enabled || levels.isEmpty()) return@pointerInput
                        var previousIndex = -1
                        var previousDb = 0
                        fun update(point: Offset) {
                            val inset = 18.dp.toPx()
                            val usableWidth = (size.width - inset * 2).coerceAtLeast(1f)
                            val usableHeight = (size.height - inset * 2).coerceAtLeast(1f)
                            val x = ((point.x - inset) / usableWidth).coerceIn(0f, 1f)
                            val index = (x * (levels.size - 1)).roundToInt().coerceIn(0, levels.lastIndex)
                            val y = ((point.y - inset) / usableHeight).coerceIn(0f, 1f)
                            val db = ((1f - 2f * y) * MAX_DB).roundToInt().coerceIn(-15, 15)
                            activeIndex = index
                            var changed = false
                            val distance = abs(index - previousIndex)
                            if (previousIndex >= 0 && distance > 1) {
                                for (step in 1 until distance) {
                                    val fraction = step.toFloat() / distance
                                    val interpolatedIndex = previousIndex + (index - previousIndex) * step / distance
                                    val interpolatedDb = (previousDb + (db - previousDb) * fraction).roundToInt()
                                    if (currentLevels.getOrNull(interpolatedIndex) != interpolatedDb) {
                                        onChange(interpolatedIndex, interpolatedDb)
                                        changed = true
                                    }
                                }
                            }
                            if (currentLevels.getOrNull(index) != db) {
                                onChange(index, db)
                                changed = true
                            }
                            if (changed) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            previousIndex = index
                            previousDb = db
                        }
                        detectDragGestures(
                            onDragStart = ::update,
                            onDragEnd = {
                                activeIndex = -1
                                previousIndex = -1
                            },
                            onDragCancel = {
                                activeIndex = -1
                                previousIndex = -1
                            }
                        ) { change, _ ->
                            change.consume()
                            update(change.position)
                        }
                    }
                    .pointerInput(enabled, levels.size) {
                        if (!enabled || levels.isEmpty()) return@pointerInput
                        detectTapGestures { point ->
                            val inset = 18.dp.toPx()
                            val usableWidth = (size.width - inset * 2).coerceAtLeast(1f)
                            val usableHeight = (size.height - inset * 2).coerceAtLeast(1f)
                            val x = ((point.x - inset) / usableWidth).coerceIn(0f, 1f)
                            val index = (x * (levels.size - 1)).roundToInt().coerceIn(0, levels.lastIndex)
                            val y = ((point.y - inset) / usableHeight).coerceIn(0f, 1f)
                            onChange(index, ((1f - 2f * y) * MAX_DB).roundToInt().coerceIn(-15, 15))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
            ) {
                if (levels.size < 2) return@Canvas
                val inset = 18.dp.toPx()
                val width = size.width - inset * 2
                val height = size.height - inset * 2
                val zeroY = inset + height / 2f
                for (step in 0..4) {
                    val y = inset + height * (step / 4f)
                    drawLine(
                        Color.White.copy(alpha = if (step == 2) 0.22f else 0.07f),
                        Offset(inset, y),
                        Offset(size.width - inset, y),
                        if (step == 2) 1.2.dp.toPx() else 0.75.dp.toPx()
                    )
                }
                val points = levels.mapIndexed { index, db ->
                    Offset(
                        inset + width * index / (levels.size - 1),
                        zeroY - db / MAX_DB * height / 2f
                    )
                }
                points.forEach { point ->
                    drawLine(
                        Color.White.copy(alpha = 0.06f),
                        Offset(point.x, inset),
                        Offset(point.x, size.height - inset),
                        0.8.dp.toPx()
                    )
                }
                val spline = eqSmoothPath(points)
                val fill = Path().apply {
                    addPath(spline)
                    lineTo(points.last().x, zeroY)
                    lineTo(points.first().x, zeroY)
                    close()
                }
                drawPath(
                    fill,
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = if (enabled) 0.34f else 0.08f),
                            Color(0xFF64D2FF).copy(alpha = if (enabled) 0.10f else 0.02f),
                            Color.Transparent
                        ),
                        startY = inset,
                        endY = size.height - inset
                    )
                )
                drawPath(
                    spline,
                    if (enabled) curveBrush else Brush.horizontalGradient(listOf(Muted, Muted)),
                    style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                points.forEachIndexed { index, point ->
                    val focused = index == activeIndex
                    if (focused && enabled) drawCircle(accent.copy(alpha = 0.3f), 15.dp.toPx(), point)
                    drawCircle(
                        if (focused) accent else Color.White.copy(alpha = if (enabled) 0.95f else 0.35f),
                        if (focused) 6.5.dp.toPx() else 4.2.dp.toPx(),
                        point
                    )
                    drawCircle(Color.Black.copy(alpha = 0.55f), 2.dp.toPx(), point)
                }
            }
            Column(
                Modifier.align(Alignment.CenterStart).fillMaxHeight().padding(vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("+15", "+7.5", "0", "−7.5", "−15").forEach {
                    Text(it, color = Color.White.copy(alpha = 0.48f), fontSize = 8.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val stride = if (frequencies.size > 6) 2 else 1
            frequencies.forEachIndexed { index, label ->
                if (index % stride == 0 || index == frequencies.lastIndex) {
                    Text(label, color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun EnhancerSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accent: Color,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            color = Color.White.copy(alpha = if (enabled) 0.92f else 0.45f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(valueLabel, color = if (enabled) accent else Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = valueRange,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = accent,
            inactiveTrackColor = TrackInactive
        )
    )
}

@Composable
private fun PresetGlassCard(
    name: String,
    subtitle: String,
    levels: List<Int>,
    selected: Boolean,
    accent: Color,
    curveBrush: Brush,
    onDelete: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(136.dp)
            .appGlass(
                shape = RoundedCornerShape(20.dp),
                tier = if (selected) GlassTier.ACCENT else GlassTier.SUBTLE,
                accent = accent,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.fillMaxWidth()) {
            MiniCurve(levels, Modifier.fillMaxWidth().height(36.dp), selected, curveBrush)
            if (onDelete != null) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Delete preset",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.TopEnd).size(20.dp).clickable(onClick = onDelete)
                )
            }
        }
        Text(
            name,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.88f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(subtitle, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SaveCustomPresetDialog(
    accent: Color,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text("Save Custom Preset", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Saves bands, bass, stage, preamp and room reverb.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (name.isEmpty()) Text("Preset name", color = Color.White.copy(alpha = 0.42f), fontSize = 14.sp)
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = Muted) }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = name.isNotBlank(),
                    onClick = { onSave(name) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) {
                    Text("Save Preset", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun toneCurve(x: Float, y: Float, focused: Boolean): List<Int> {
    val last = EqualizerManager.bandFrequencies.lastIndex.coerceAtLeast(1)
    return EqualizerManager.bandFrequencies.indices.map { index ->
        val position = index / last.toFloat() * 2f - 1f
        val tilt = x * position
        val contourWeight = if (focused) {
            kotlin.math.exp(-(position * position) / 0.18f)
        } else {
            1f - kotlin.math.abs(position)
        }
        (tilt + y * contourWeight).roundToInt().coerceIn(-MAX_DB.toInt(), MAX_DB.toInt())
    }
}

@Composable
private fun TonePad(
    x: Float,
    y: Float,
    enabled: Boolean,
    accent: Color,
    onChange: (Float, Float) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val latestOnChange by rememberUpdatedState(onChange)
    val animatedX by animateFloatAsState(
        targetValue = x,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "tonePadX",
    )
    val animatedY by animateFloatAsState(
        targetValue = y,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "tonePadY",
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Surface1)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { point ->
                        val nextX = ((point.x / size.width) * 30f - 15f).coerceIn(-15f, 15f)
                        val nextY = (15f - (point.y / size.height) * 30f).coerceIn(-15f, 15f)
                        latestOnChange(nextX, nextY)
                    },
                ) { change, _ ->
                    change.consume()
                    val nextX = ((change.position.x / size.width) * 30f - 15f).coerceIn(-15f, 15f)
                    val nextY = (15f - (change.position.y / size.height) * 30f).coerceIn(-15f, 15f)
                    latestOnChange(nextX, nextY)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val spacingX = size.width / 10f
        val spacingY = size.height / 10f
        for (column in 0..10) {
            for (row in 0..10) {
                drawCircle(
                    color = Muted.copy(alpha = if (column == 5 || row == 5) 0.6f else 0.25f),
                    radius = 2.dp.toPx(),
                    center = Offset(column * spacingX, row * spacingY),
                )
            }
        }

        drawLine(Surface2, Offset(center.x, 0f), Offset(center.x, size.height), 1.dp.toPx())
        drawLine(Surface2, Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx())
        val puck = Offset(
            ((animatedX + 15f) / 30f * size.width).coerceIn(0f, size.width),
            ((15f - animatedY) / 30f * size.height).coerceIn(0f, size.height),
        )
        drawCircle(accent.copy(alpha = if (enabled) 0.32f else 0.12f), 24.dp.toPx(), puck)
        drawCircle(Color.White.copy(alpha = if (enabled) 1f else 0.45f), 10.dp.toPx(), puck)
    }
}

@Composable
private fun VerticalBandSlider(
    level: Int,
    frequency: String,
    enabled: Boolean,
    accent: Color,
    onLevelChange: (Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val latestOnChange by rememberUpdatedState(onLevelChange)
    val latestLevel by rememberUpdatedState(level)
    val animatedLevel by animateFloatAsState(
        targetValue = level.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "eqBand$frequency",
    )
    Column(
        Modifier.width(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (level > 0) "+$level" else "$level",
            color = if (enabled && level != 0) accent else Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(142.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    fun levelAt(y: Float): Int {
                        val inset = 8.dp.toPx()
                        val fraction = ((y - inset) / (size.height - inset * 2f)).coerceIn(0f, 1f)
                        return ((1f - 2f * fraction) * MAX_DB)
                            .roundToInt()
                            .coerceIn(-MAX_DB.toInt(), MAX_DB.toInt())
                    }

                    detectDragGestures(
                        onDragStart = { latestOnChange(levelAt(it.y)) },
                    ) { change, _ ->
                        change.consume()
                        val newLevel = levelAt(change.position.y)
                        if (newLevel != latestLevel) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnChange(newLevel)
                        }
                    }
                },
        ) {
            val trackWidth = 5.dp.toPx()
            val centerX = size.width / 2f
            val top = 8.dp.toPx()
            val bottom = size.height - top
            val centerY = size.height / 2f
            val knobY = centerY - animatedLevel / MAX_DB * (size.height / 2f - top)
            drawRoundRect(
                color = Surface2,
                topLeft = Offset(centerX - trackWidth / 2f, top),
                size = Size(trackWidth, bottom - top),
                cornerRadius = CornerRadius(trackWidth / 2f),
            )
            drawLine(
                color = Muted.copy(alpha = 0.6f),
                start = Offset(centerX - 7.dp.toPx(), centerY),
                end = Offset(centerX + 7.dp.toPx(), centerY),
                strokeWidth = 1.dp.toPx(),
            )
            if (abs(animatedLevel) > 0.05f) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(centerX - trackWidth / 2f, minOf(centerY, knobY)),
                    size = Size(trackWidth, abs(centerY - knobY)),
                    cornerRadius = CornerRadius(trackWidth / 2f),
                )
            }
            drawCircle(Color.Black.copy(alpha = 0.24f), 7.dp.toPx(), Offset(centerX, knobY + 1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = if (enabled) 1f else 0.45f), 6.dp.toPx(), Offset(centerX, knobY))
        }
        Text(
            text = frequency,
            color = Muted,
            fontSize = 9.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun SuggestionCard(name: String, accent: Color, onApply: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appGlass(
                shape = RoundedCornerShape(20.dp),
                tier = GlassTier.ACCENT,
                accent = accent,
                sampleBackdrop = false
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = accent, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Suggested from your recent tracks", color = Muted, fontSize = 12.sp)
            Text(name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Button(
            onClick = onApply,
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            shape = CircleShape
        ) { Text("Apply") }
    }
}

@Composable
private fun StrengthSlider(label: String, value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Row {
        Text(label, color = Color.White, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text("${value / 10}%", color = Cyan, fontWeight = FontWeight.SemiBold)
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        valueRange = 0f..1000f,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Violet,
            inactiveTrackColor = Surface2
        )
    )
}

@Composable
private fun CategoryTabs(selected: EqCategory, onSelect: (EqCategory) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Surface1).padding(4.dp)) {
        EqCategory.values().forEach { c ->
            val active = c == selected
            val bg by animateColorAsState(if (active) Surface2 else Color.Transparent, label = "tab")
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .clickable { onSelect(c) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(c.label, color = if (active) Color.White else Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun PresetCard(profile: AutoEqProfile, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) BorderStroke(1.5.dp, AccentBrush) else BorderStroke(1.dp, Surface2)
    Column(
        Modifier
            .width(128.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Surface2 else Surface1)
            .border(border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MiniCurve(profile.bandLevels, Modifier.fillMaxWidth().height(36.dp), selected)
        Column {
            Text(
                profile.name,
                color = if (selected) Color.White else Color.White.copy(.85f),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, minLines = 2
            )
            Text(profile.brand, color = Muted, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MiniCurve(
    levels: List<Int>,
    modifier: Modifier,
    highlighted: Boolean,
    curveBrush: Brush = AccentBrush,
) {
    Canvas(modifier) {
        if (levels.size < 2) return@Canvas
        val stepX = size.width / (levels.size - 1)
        val mid = size.height / 2
        val amp = size.height / 2 - 4.dp.toPx()
        val pts = levels.mapIndexed { i, g -> Offset(i * stepX, mid - g / MAX_DB * amp) }
        drawLine(Surface2, Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx())
        drawPath(
            eqSmoothPath(pts),
            brush = if (highlighted) curveBrush else Brush.horizontalGradient(listOf(Muted, Muted)),
            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** Smooth curve through points using horizontal-tangent cubic segments (never overshoots). */
private fun eqSmoothPath(pts: List<Offset>): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        val a = pts[i - 1]
        val b = pts[i]
        val mx = (a.x + b.x) / 2f
        cubicTo(mx, a.y, mx, b.y, b.x, b.y)
    }
}
