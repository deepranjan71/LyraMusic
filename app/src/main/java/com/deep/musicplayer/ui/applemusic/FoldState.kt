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
                    val vy = if (abs(consumed.y) > 0f) consumed.y else available.y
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
