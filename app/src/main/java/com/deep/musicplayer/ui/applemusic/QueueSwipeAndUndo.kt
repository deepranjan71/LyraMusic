package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.GlassQueueTrackCard
import com.deep.musicplayer.RemovedQueueItem
import com.deep.musicplayer.Track
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableGlassQueueRow(
    itemKey: String,
    track: Track,
    isCurrent: Boolean,
    isDragging: Boolean,
    isAnyDragging: Boolean,
    canSwipeRemove: Boolean,
    restoreRevision: Int,
    accent: Color,
    dragHandleModifier: Modifier,
    onClick: () -> Unit,
    onSwipedToRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val latestOnRemove by rememberUpdatedState(onSwipedToRemove)
    var hasFiredRemoval by remember(itemKey, restoreRevision) { mutableStateOf(false) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            val allowed = canSwipeRemove && !isDragging && !hasFiredRemoval
            if (target == SwipeToDismissBoxValue.EndToStart && allowed) {
                hasFiredRemoval = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                latestOnRemove()
                true
            } else {
                false
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * 0.28f },
    )

    // Ensure restored items always return to Settled instead of staying stuck off-screen
    LaunchedEffect(itemKey, restoreRevision) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    val cardShape = RoundedCornerShape(18.dp)
    val swipeActive = canSwipeRemove && !isDragging && !isAnyDragging

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = swipeActive,
        backgroundContent = {
            val isArmed = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
            val showBg = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            if (showBg) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(cardShape)
                        .background(
                            if (isArmed) Color(0xFFFF453A).copy(alpha = 0.85f)
                            else Color(0xFFFF453A).copy(alpha = 0.30f)
                        )
                        .border(
                            width = 0.75.dp,
                            color = Color.White.copy(alpha = if (isArmed) 0.34f else 0.14f),
                            shape = cardShape,
                        )
                        .padding(end = 20.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (isArmed) "Release" else "Remove",
                            color = Color.White,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.15).sp,
                        )
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove from queue",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
    ) {
        GlassQueueTrackCard(
            track = track,
            isCurrent = isCurrent,
            isDragging = isDragging,
            accent = accent,
            dragHandleModifier = dragHandleModifier,
            onClick = { if (!isAnyDragging) onClick() },
        )
    }
}

/**
 * Floating 4-second Liquid Glass Undo pill with a shrinking progress bar.
 * Place aligned to BottomCenter inside the queue overlay root Box.
 */
@Composable
fun QueueUndoToast(
    pending: RemovedQueueItem?,
    accent: Color,
    modifier: Modifier = Modifier,
    durationMs: Int = 4_000,
    onUndo: (RemovedQueueItem) -> Unit,
    onTimeout: (Long) -> Unit,
) {
    val progress = remember { Animatable(1f) }
    val latestOnTimeout by rememberUpdatedState(onTimeout)

    LaunchedEffect(pending?.token) {
        val current = pending ?: return@LaunchedEffect
        progress.snapTo(1f)
        progress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = durationMs, easing = LinearEasing),
        )
        delay(40L)
        latestOnTimeout(current.token)
    }

    AnimatedVisibility(
        visible = pending != null,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(180)),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(180)),
        modifier = modifier,
    ) {
        val item = pending ?: return@AnimatedVisibility
        val pillShape = RoundedCornerShape(20.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(pillShape)
                .background(Color(0xFF1A1921).copy(alpha = 0.90f))
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.36f),
                            Color.White.copy(alpha = 0.10f),
                        )
                    ),
                    shape = pillShape,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp, top = 11.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Removed from queue",
                        color = Color.White.copy(alpha = 0.62f),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.1).sp,
                    )
                    Text(
                        text = item.track.title,
                        color = Color.White,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(10.dp))

                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.34f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.34f), CircleShape)
                        .bouncyClick { onUndo(item) }
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo remove",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Undo",
                        color = Color.White,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.1).sp,
                    )
                }
            }

            // Shrinking 4-second countdown indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.10f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                        .background(accent.copy(alpha = 0.92f)),
                )
            }
        }
    }
}
