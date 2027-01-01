package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.ui.theme.Motion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import com.deep.musicplayer.Track
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ACCESSORY_TITLE_SIZE = 13.sp
private val ACCESSORY_TITLE_WEIGHT = FontWeight.W700
private val ACCESSORY_TITLE_TRACKING = 0.15.sp
private val ACCESSORY_ARTIST_SIZE = 12.sp
private val ACCESSORY_ARTIST_TRACKING = 0.35.sp

private val ACCESSORY_ART_SIZE = 30.4.dp
private val ACCESSORY_ART_CORNER = 5.7.dp
private val EXPANDED_GLYPH_SIZE = 29.dp

data class NavTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

@Composable
fun GlassTabBar(
    tabs: List<NavTab>,
    selectedId: String?,
    haze: HazeState,
    accent: Color,
    onSelect: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    contentAlpha: () -> Float = { 1f },
    glassEnabled: Boolean = true,
) {
    if (tabs.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val selectedIndex = tabs.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val latestTabs by rememberUpdatedState(tabs)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)

    val motion = remember { GlassPillMotion(scope, selectedIndex) }
    var hoveredIndex by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex) {
        if (!motion.isDragging) {
            hoveredIndex = selectedIndex
            motion.animateTo(selectedIndex)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .height(height)
            .then(
                if (glassEnabled) Modifier.liquidGlassSurface(haze, CircleShape)
                else Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF202127).copy(alpha = 0.80f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.15f), CircleShape)
            )
    ) {
        val totalWidthPx = with(density) { this@BoxWithConstraints.maxWidth.toPx() }
        val tabWidthPx = totalWidthPx / tabs.size.coerceAtLeast(1)
        val tabWidthDp = this@BoxWithConstraints.maxWidth / tabs.size.coerceAtLeast(1)
        val latestTabWidthPx by rememberUpdatedState(tabWidthPx)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha() }
                .pointerInput(tabs, totalWidthPx) {
                    detectTapGestures { offset ->
                        val currentTabs = latestTabs
                        if (currentTabs.isEmpty()) return@detectTapGestures
                        val step = (offset.x / latestTabWidthPx).coerceIn(0f, currentTabs.lastIndex.toFloat())
                        val idx = step.toInt().coerceIn(0, currentTabs.lastIndex)
                        hoveredIndex = idx
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnSelect(currentTabs[idx])
                        motion.animateTo(idx)
                    }
                }
                .pointerInput(tabs, totalWidthPx) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val currentTabs = latestTabs
                            if (currentTabs.isEmpty()) return@detectDragGestures
                            val step = (offset.x / latestTabWidthPx).coerceIn(0f, currentTabs.lastIndex.toFloat())
                            motion.startDrag(step)
                            val idx = step.toInt().coerceIn(0, currentTabs.lastIndex)
                            if (idx != hoveredIndex) {
                                hoveredIndex = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val currentTabs = latestTabs
                            if (currentTabs.isEmpty()) return@detectDragGestures
                            val finalIdx = hoveredIndex.coerceIn(0, currentTabs.lastIndex)
                            latestOnSelect(currentTabs[finalIdx])
                            motion.release(finalIdx)
                        },
                        onDragCancel = {
                            motion.release(latestSelectedIndex)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val currentTabs = latestTabs
                            if (currentTabs.isEmpty()) return@detectDragGestures
                            val currentStep = (change.position.x / latestTabWidthPx).coerceIn(0f, currentTabs.lastIndex.toFloat())
                            motion.dragTo(currentStep)
                            val newIdx = currentStep.toInt().coerceIn(0, currentTabs.lastIndex)
                            if (newIdx != hoveredIndex) {
                                hoveredIndex = newIdx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                }
        ) {
            GlassSelectionPill(
                motion = motion,
                accent = accent,
                glassEnabled = glassEnabled,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (motion.position * tabWidthPx + 4.dp.toPx()).roundToInt(),
                            y = 4.dp.roundToPx()
                        )
                    }
                    .width((tabWidthDp - 8.dp).coerceAtLeast(10.dp))
                    .height((height - 8.dp).coerceAtLeast(10.dp))
            )

            Row(Modifier.fillMaxSize()) {
                val defaultContentColor = Color.White.copy(0.65f)

                tabs.forEachIndexed { idx, tab ->
                    val isActive = if (motion.isDragging) idx == hoveredIndex else tab.id == selectedId
                    val tint by animateColorAsState(
                        targetValue = if (isActive) accent else defaultContentColor,
                        animationSpec = Motion.snappy(),
                        label = "tabTint"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            color = tint,
                            fontSize = 10.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FoldingTabBar(
    tabs: List<NavTab>,
    selectedId: String?,
    haze: HazeState,
    accent: Color,
    fold: () -> Float,
    onSelect: (NavTab) -> Unit,
    onUnfold: () -> Unit,
    modifier: Modifier = Modifier,
    glassEnabled: Boolean = true,
) {
    val f = foldPhase(fold(), 0f, 1f)
    val mainTabs = remember(tabs) { tabs.filter { it.id != "Search" } }
    val homeTab = remember(tabs) { tabs.firstOrNull { it.id == "ListenNow" } ?: tabs.first() }
    val searchTab = remember(tabs) { tabs.firstOrNull { it.id == "Search" } ?: tabs.last() }

    val currentHeight = androidx.compose.ui.unit.lerp(UnfoldedBarHeight, FoldedBarHeight, f)

    Box(modifier = modifier.fillMaxWidth()) {
        if (f < 0.98f) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = lerp(1f, 0.18f, f)
                        scaleY = lerp(1f, 0.95f, f)
                        transformOrigin = TransformOrigin(0f, 0.5f) // Right to Left collapsing
                        alpha = (1f - foldPhase(f, 0.25f, 0.82f)).coerceIn(0f, 1f)
                    },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassTabBar(
                    tabs = mainTabs,
                    selectedId = selectedId,
                    haze = haze,
                    accent = accent,
                    onSelect = onSelect,
                    modifier = Modifier.weight(1f),
                    height = currentHeight,
                    glassEnabled = glassEnabled,
                )

                Spacer(modifier = Modifier.size(currentHeight))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(currentHeight)
        ) {
            if (f > 0.15f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .graphicsLayer {
                            alpha = foldPhase(f, 0.20f, 0.80f)
                            scaleX = lerp(0.80f, 1f, f)
                            scaleY = lerp(0.80f, 1f, f)
                        }
                ) {
                    DetachedTabButton(
                        tab = homeTab,
                        selected = selectedId == "ListenNow",
                        haze = haze,
                        accent = accent,
                        size = currentHeight,
                        glassEnabled = glassEnabled,
                        onClick = { onSelect(homeTab); onUnfold() }
                    )
                }
            }

            Box(
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                DetachedTabButton(
                    tab = searchTab,
                    selected = selectedId == "Search",
                    haze = haze,
                    accent = accent,
                    size = currentHeight,
                    glassEnabled = glassEnabled,
                    onClick = { onSelect(searchTab) }
                )
            }
        }
    }
}

/** Search (or any single action) as its own glass circle button. */
@Composable
fun DetachedTabButton(
    tab: NavTab,
    selected: Boolean,
    haze: HazeState,
    accent: Color,
    size: Dp = 48.dp,
    glassEnabled: Boolean = SettingsManager.isLiquidGlassPlayer,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(size)
            .appGlass(
                shape = CircleShape,
                tier = if (selected) GlassTier.ACCENT else GlassTier.CHROME,
                haze = haze,
                accent = accent,
                enabled = glassEnabled
            )
            .bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun GlassNowPlaying(
    track: Track?,
    isInline: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean = false,
    contentColor: Color = Color.White,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit = {},
    onExpand: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val titleStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = ACCESSORY_TITLE_SIZE,
        fontWeight = ACCESSORY_TITLE_WEIGHT,
        letterSpacing = ACCESSORY_TITLE_TRACKING,
    )
    val artistStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = ACCESSORY_ARTIST_SIZE,
        letterSpacing = ACCESSORY_ARTIST_TRACKING,
    )
    val glyphSlot = if (isInline) 32.dp else 40.dp
    val glyphSize = if (isInline) 24.dp else EXPANDED_GLYPH_SIZE

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.clickable(onClick = onExpand)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 16.dp,
                    end = if (isInline) 8.dp else 12.dp,
                    top = 4.dp,
                    bottom = 4.dp,
                ),
        ) {
            Box(
                modifier = Modifier
                    .size(width = ACCESSORY_ART_SIZE, height = ACCESSORY_ART_SIZE)
                    .clip(RoundedCornerShape(ACCESSORY_ART_CORNER))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = track?.thumbnailUrl,
                    contentDescription = track?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(if (isInline) 8.dp else 9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = track?.title?.ifBlank { "Now Playing" } ?: "Not Playing",
                    style = titleStyle,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track?.artist?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
                    style = artistStyle,
                    color = contentColor.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isLoading) {
                Box(Modifier.size(glyphSlot), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = contentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(if (isInline) 18.dp else 20.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(glyphSlot),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = contentColor,
                        modifier = Modifier.size(glyphSize),
                    )
                }
            }
            if (!isInline) {
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(glyphSlot),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = contentColor,
                        modifier = Modifier.size(glyphSize)
                    )
                }
            }
        }
    }
}
