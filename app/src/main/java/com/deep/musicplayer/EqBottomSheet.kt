package com.deep.musicplayer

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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/* ───────────── Theme ───────────── */

private val SheetBg = Color(0xFF0D0E12)
private val Surface1 = Color(0xFF161822)
private val Surface2 = Color(0xFF212438)
private val Cyan = Color(0xFFE5E5EA)
private val Violet = Color(0xFFB8BBC2)
private val Hot = Color(0xFF686C74)
private val Muted = Color(0xFF8A8AA8)
private val AccentBrush = Brush.horizontalGradient(listOf(Cyan, Violet, Hot))

private const val MAX_DB = 15f // matches EqualizerManager (-15..+15)
private enum class EqControlMode { TONE, BANDS }

/* ───────────── Preset categories (derived, no changes to AutoEqProfile) ───────────── */

private enum class EqCategory(val label: String) {
    ALL("All"), GENRE("Genre"), HEADPHONES("Headphones"), SCENE("Scene")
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
    recentTracks: List<Track> = emptyList() // feeds EqualizerManager.suggestPreset()
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Hook the audio effects to the player once (or when the session changes)
    LaunchedEffect(currentAudioSessionId) {
        if (currentAudioSessionId != 0) EqualizerManager.attachToAudioSession(currentAudioSessionId)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetBg,
        modifier = Modifier.fillMaxSize()
    ) {
        EqualizerContent(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            hasSession = currentAudioSessionId != 0,
            recentTracks = recentTracks,
            onDismiss = onDismiss
        )
    }
}

/**
 * Public so SettingsScreen's EqualizerSubPage can keep calling EqualizerContent().
 * It does NOT scroll by itself: the parent decides (the sheet above, or your settings page).
 */
@Composable
fun EqualizerContent(
    modifier: Modifier = Modifier,
    hasSession: Boolean = true,
    recentTracks: List<Track> = emptyList(),
    onDismiss: (() -> Unit)? = null,
    showHeader: Boolean = true,
) {
    var category by remember { mutableStateOf(EqCategory.ALL) }
    var controlMode by remember {
        mutableStateOf(if (EqualizerManager.controlMode == "TONE") EqControlMode.TONE else EqControlMode.BANDS)
    }
    var toneX by remember { mutableFloatStateOf(EqualizerManager.toneX) }
    var toneY by remember { mutableFloatStateOf(EqualizerManager.toneY) }
    var focusedTone by remember { mutableStateOf(EqualizerManager.isToneFocused) }

    val profiles = remember { EqualizerManager.autoEqProfiles.distinctBy { it.name } }
    val suggestion = remember(recentTracks) {
        if (recentTracks.isEmpty()) null else EqualizerManager.suggestPreset(recentTracks)
    }
    val selected = EqualizerManager.selectedPreset

    Column(
        modifier
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (showHeader) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (hasSession) "Drag the nodes to sculpt your sound" else "Start playing a track to hear changes",
                        color = Muted, fontSize = 12.sp
                    )
                }
                Switch(
                    checked = EqualizerManager.isEnabled,
                    onCheckedChange = { EqualizerManager.toggleEnable(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Violet,
                        uncheckedTrackColor = Surface2,
                        uncheckedThumbColor = Muted,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }
        }

        // Auto-suggest
        AnimatedVisibility(
            visible = suggestion != null && suggestion != selected,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            if (suggestion != null) SuggestionCard(suggestion) { EqualizerManager.applyPreset(suggestion) }
        }

        // Curve
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(Surface1)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EqControlMode.entries.forEach { mode ->
                val selectedMode = mode == controlMode
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(if (selectedMode) Surface2 else Color.Transparent)
                        .clickable {
                            controlMode = mode
                            if (mode == EqControlMode.TONE) {
                                EqualizerManager.setTone(toneX, toneY, focusedTone)
                            } else {
                                EqualizerManager.controlMode = "BANDS"
                            }
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (mode == EqControlMode.TONE) "Tone" else "Manual",
                        color = if (selectedMode) Color.White else Muted,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        if (controlMode == EqControlMode.TONE) {
            TonePad(
                x = toneX,
                y = toneY,
                enabled = EqualizerManager.isEnabled,
                onChange = { x, y ->
                    toneX = x
                    toneY = y
                    EqualizerManager.setTone(x, y, focusedTone)
                },
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Broad",
                    color = if (!focusedTone) Color.White else Muted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            focusedTone = false
                            EqualizerManager.setTone(toneX, toneY, false)
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Text(
                    "Focused",
                    color = if (focusedTone) Color.White else Muted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            focusedTone = true
                            EqualizerManager.setTone(toneX, toneY, true)
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            Text(
                "Tilt  •  ${toneX.roundToInt()}     Shape  •  ${toneY.roundToInt()}",
                color = Muted,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Surface1)
                    .padding(vertical = 16.dp),
            ) {
                Text(
                    "Frequency bands · dB",
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    EqualizerManager.bandLevels.forEachIndexed { index, level ->
                        VerticalBandSlider(
                            level = level,
                            frequency = EqualizerManager.bandFrequencies[index],
                            enabled = EqualizerManager.isEnabled,
                            onLevelChange = { EqualizerManager.setBand(index, it) },
                        )
                    }
                }
            }
        }

        // Bass + Virtualizer
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Surface1).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StrengthSlider("Bass Boost", EqualizerManager.bassBoostStrength, EqualizerManager.isEnabled) {
                EqualizerManager.setBass(it)
            }
            StrengthSlider("Virtualizer", EqualizerManager.virtualizerStrength, EqualizerManager.isEnabled) {
                EqualizerManager.setVirtual(it)
            }
        }

        // Presets
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Presets",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { EqualizerManager.reset() }) {
                Text("Reset", color = Cyan)
            }
        }
        CategoryTabs(category) { category = it }
        val shown = remember(category, profiles) {
            if (category == EqCategory.ALL) profiles else profiles.filter { categoryOf(it) == category }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(shown, key = { it.name }) { p ->
                PresetCard(p, selected = p.name == selected) { EqualizerManager.applyPreset(p.name) }
            }
        }
    }
}

/* ───────────── Pieces ───────────── */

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
        drawCircle(Violet.copy(alpha = if (enabled) 0.32f else 0.12f), 24.dp.toPx(), puck)
        drawCircle(Color.White.copy(alpha = if (enabled) 1f else 0.45f), 10.dp.toPx(), puck)
    }
}

@Composable
private fun VerticalBandSlider(
    level: Int,
    frequency: String,
    enabled: Boolean,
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
            color = if (enabled && level != 0) Cyan else Muted,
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
                    color = Violet,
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
private fun SuggestionCard(name: String, onApply: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Violet.copy(.28f), Hot.copy(.18f))))
            .border(1.dp, Violet.copy(.5f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(AccentBrush), contentAlignment = Alignment.Center) {
            Text("✦", color = Color.White, fontSize = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Suggested from your recent tracks", color = Muted, fontSize = 12.sp)
            Text(name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Button(
            onClick = onApply,
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            shape = RoundedCornerShape(50)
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
private fun MiniCurve(levels: List<Int>, modifier: Modifier, highlighted: Boolean) {
    Canvas(modifier) {
        if (levels.size < 2) return@Canvas
        val stepX = size.width / (levels.size - 1)
        val mid = size.height / 2
        val amp = size.height / 2 - 4.dp.toPx()
        val pts = levels.mapIndexed { i, g -> Offset(i * stepX, mid - g / MAX_DB * amp) }
        drawLine(Surface2, Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx())
        drawPath(
            eqSmoothPath(pts),
            brush = if (highlighted) AccentBrush else Brush.horizontalGradient(listOf(Muted, Muted)),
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
