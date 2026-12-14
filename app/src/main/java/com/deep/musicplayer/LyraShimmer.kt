package com.deep.musicplayer

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.remember

fun Modifier.shimmerEffect(
    shape: Shape = RoundedCornerShape(12.dp)
): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "shimmerTransition")
    val x by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerX"
    )

    val shimmerColors = remember {
        listOf(
            Color(0x992C2C2E),
            Color(0xE63A3A3C),
            Color(0x992C2C2E)
        )
    }

    this
        .clip(shape)
        .drawWithCache {
            onDrawBehind {
                val w = size.width
                val start = -w + 2f * w * x
                drawRect(
                    Brush.linearGradient(
                        colors = shimmerColors,
                        start = Offset(start, 0f),
                        end = Offset(start + w, size.height)
                    )
                )
            }
        }
}

@Composable
fun LyraWaveformLoading(
    modifier: Modifier = Modifier,
    barCount: Int = 5,
    maxHeight: Dp = 32.dp
) {
    val transition = rememberInfiniteTransition(label = "waveform")
    val heights = (0 until barCount).map { index ->
        val duration = 400 + index * 120
        transition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar_$index"
        )
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEach { animHeight ->
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(maxHeight * animHeight.value)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFFA2D48))
            )
        }
    }
}

@Composable
fun HomeSkeletonScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Top Header Title Skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .height(36.dp)
                    .shimmerEffect(RoundedCornerShape(8.dp))
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .shimmerEffect(CircleShape)
            )
        }

        // Section Title Skeleton
        Box(
            modifier = Modifier
                .width(140.dp)
                .height(22.dp)
                .shimmerEffect(RoundedCornerShape(6.dp))
        )

        // Horizontal Album Cards Skeleton Row
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            repeat(3) {
                Column(modifier = Modifier.width(140.dp)) {
                    Box(
                        modifier = Modifier
                            .size(140.dp)
                            .shimmerEffect(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .width(110.dp)
                            .height(16.dp)
                            .shimmerEffect(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(80.dp)
                            .height(12.dp)
                            .shimmerEffect(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // Quick Picks 2x2 Grid Skeletons
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(22.dp)
                .shimmerEffect(RoundedCornerShape(6.dp))
        )

        repeat(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .shimmerEffect(RoundedCornerShape(10.dp))
                    )
                }
            }
        }

        // Track List Skeletons
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .shimmerEffect(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(16.dp)
                            .shimmerEffect(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.4f)
                            .height(12.dp)
                            .shimmerEffect(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}

@Composable
fun LyricsSkeletonScreen(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val widths = listOf(0.75f, 0.90f, 0.60f, 0.85f, 0.70f, 0.95f, 0.65f, 0.80f)
        widths.forEach { fraction ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(28.dp)
                    .shimmerEffect(RoundedCornerShape(8.dp))
            )
        }
    }
}
