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
import androidx.compose.ui.draw.drawWithCache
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
    sampleBackdrop: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(topStart = topCornerRadius, topEnd = topCornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .appGlass(shape = shape, tier = GlassTier.SHEET, sampleBackdrop = sampleBackdrop)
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
fun Modifier.glassSpecular(shape: Shape, strength: Float = 1f): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val topFill = Brush.verticalGradient(
        0.00f to Color.White.copy(alpha = 0.30f * strength),
        0.14f to Color.Transparent,
    )
    val sheenFill = Brush.verticalGradient(
        0.14f to Color.Transparent,
        0.34f to Color.White.copy(alpha = 0.06f * strength),
    )
    val rimBrush = Brush.verticalGradient(
        0.00f to Color.White.copy(alpha = 0.54f * strength),
        0.30f to Color.Transparent,
    )
    val rimStroke = Stroke(width = 1.dp.toPx())
    onDrawBehind {
        drawOutline(outline = outline, brush = topFill)
        drawOutline(outline = outline, brush = sheenFill)
        drawOutline(outline = outline, brush = rimBrush, style = rimStroke)
    }
}

/** Subtle bottom inner shade for glass depth. */
fun Modifier.innerShadow(shape: Shape, strength: Float = 1f): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val shadeBrush = Brush.verticalGradient(
        0.55f to Color.Transparent,
        1.00f to Color.Black.copy(alpha = 0.14f * strength),
    )
    onDrawBehind {
        drawOutline(outline = outline, brush = shadeBrush)
    }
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

fun Modifier.glossyGlass(
    hazeState: HazeState?,
    shape: Shape = CircleShape,
    tintColor: Color = Color.White.copy(alpha = 0.15f),
    blurRadius: Dp = 18.dp,
    glossAlpha: Float = 0.22f
): Modifier = composed {
    val base = if (hazeState != null && SettingsManager.isLiquidGlassPlayer && !SettingsManager.isReduceEffectsEnabled) {
        this
            .clip(shape)
            .hazeChild(
                state = hazeState,
                shape = shape,
                style = HazeStyle(
                    tint = tintColor.copy(alpha = 0.42f),
                    blurRadius = blurRadius,
                    noiseFactor = 0.04f
                )
            )
    } else {
        this
            .clip(shape)
            .background(tintColor.copy(alpha = 0.42f), shape)
    }

    base
        .background(
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to Color.White.copy(alpha = glossAlpha),
                    0.45f to Color.White.copy(alpha = 0.05f),
                    1.00f to Color.Black.copy(alpha = 0.08f)
                )
            ),
            shape = shape
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.45f),
                    Color.White.copy(alpha = 0.12f),
                    Color.White.copy(alpha = 0.05f)
                )
            ),
            shape = shape
        )
}

/** Page background: artwork color dissolving into true #000000 AMOLED black. */
fun detailBackground(seed: Color): Brush = Brush.verticalGradient(
    0.00f to seed.shade(0.50f),
    0.32f to seed.shade(0.32f),
    0.60f to seed.shade(0.12f),
    1.00f to if (SettingsManager.isPureAmoledMode) Color.Black else Color(0xFF0A0A0C),
)
