@file:OptIn(ExperimentalFoundationApi::class)

package com.deep.musicplayer.ui.applemusic

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeState

/**
 * Liquid Glass Queue Overlay with 120Hz GPU-only animation:
 * - Stationary live Haze backdrop fades on GPU alpha (zero RenderEffect translation stutter)
 * - Specular frosted glass sheet slides up with subtle scale + staggered inner reveal
 * - Hosts existing InlineQueueContent untouched so drag-to-reorder works natively
 */
@Composable
fun LiquidGlassQueueOverlay(
    ui: NowPlayingUi,
    displayArtist: String,
    seed: Color,
    haze: HazeState,
    topSafePadding: Dp,
    progressProvider: () -> Float,
    onDragFraction: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onPlayPause: () -> Unit,
    onClose: () -> Unit,
    queueContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sheetHeightPx by remember { mutableFloatStateOf(1600f) }

    val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    val glassTintTop = remember(seed) { seed.shade(0.24f, 0.30f) }
    val glassTintBottom = remember(seed) { seed.shade(0.08f, 0.18f) }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. STATIONARY LIVE FROSTED BACKDROP (Real Haze blur over video/artwork — GPU alpha only)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progressProvider().coerceIn(0f, 1f)
                    alpha = (p * 1.15f).coerceIn(0f, 1f)
                }
                .appGlass(
                    shape = RectangleShape,
                    tier = GlassTier.SHEET,
                    haze = haze,
                    sampleBackdrop = true,
                )
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClose,
                )
        )

        // 2. RISING LIQUID GLASS SHEET (Translucent smoked glass + specular rim over live blur)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxSize()
                .padding(top = topSafePadding + 10.dp)
                .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    val p = progressProvider().coerceIn(0f, 1f)
                    // Smooth cubic ease feel paired with spring physics
                    translationY = (1f - p) * size.height
                    val scale = 0.955f + (0.045f * p)
                    scaleX = scale
                    scaleY = scale
                    alpha = (p * 2.8f).coerceIn(0f, 1f)
                }
                .clip(sheetShape)
                // Luminous translucent glass fill — lets the blurred video glow through cleanly
                .background(
                    Brush.verticalGradient(
                        0.00f to glassTintTop.copy(alpha = 0.48f),
                        0.28f to Color(0xFF14141A).copy(alpha = 0.56f),
                        1.00f to glassTintBottom.copy(alpha = 0.72f),
                    )
                )
                // Specular top-edge refraction highlight
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = 0.36f),
                        0.12f to Color.White.copy(alpha = 0.14f),
                        0.55f to Color.White.copy(alpha = 0.04f),
                        1.00f to Color.Transparent,
                    ),
                    shape = sheetShape,
                )
        ) {
            // Subtle top-surface specular glass sheen
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.10f),
                            1.0f to Color.Transparent,
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                // 2a. Swipe-to-dismiss Grabber + Frosted Glass Now Playing Pill
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(sheetHeightPx) {
                            val tracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = { tracker.resetTracking() },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                    if (sheetHeightPx > 0f) {
                                        onDragFraction(dragAmount / sheetHeightPx)
                                    }
                                },
                                onDragEnd = { onDragEnd(tracker.calculateVelocity().y) },
                                onDragCancel = { onDragEnd(0f) },
                            )
                        }
                        .padding(top = 10.dp, bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Glass grabber pill
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.42f))
                    )

                    Spacer(Modifier.height(12.dp))

                    // Liquid Glass Now-Playing Header Pill (tight SansSerif typography)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .appGlass(
                                shape = RoundedCornerShape(22.dp),
                                tier = GlassTier.CHROME,
                                sampleBackdrop = false,
                            )
                            .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                            .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = ui.art,
                            contentDescription = ui.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(0.6.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(11.dp)),
                        )

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ui.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = (-0.25).sp,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee(),
                            )
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = displayArtist.replace(", ", " & "),
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.5.sp,
                                fontFamily = FontFamily.SansSerif,
                                letterSpacing = (-0.15).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .bouncyClick(onPlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (ui.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (ui.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .bouncyClick(onClose),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close queue",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.12f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )

                // 2b. Staggered Queue List Entrance (rises gently behind the sheet header)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .graphicsLayer {
                            val p = progressProvider().coerceIn(0f, 1f)
                            val reveal = ((p - 0.18f) / 0.82f).coerceIn(0f, 1f)
                            alpha = reveal
                            translationY = (1f - reveal) * 28.dp.toPx()
                        }
                ) {
                    queueContent()
                }
            }
        }
    }
}
