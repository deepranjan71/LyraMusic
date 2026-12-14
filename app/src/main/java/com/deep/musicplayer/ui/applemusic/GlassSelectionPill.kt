package com.deep.musicplayer.ui.applemusic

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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

/**
 * GlassPillMotion - BitChord & Liquid Glass Selection Pill Physics
 * Manages dual-axis spring lift, travel spring, acceleration squashing & glass material hand-off.
 */
@Stable
class GlassPillMotion(
    private val scope: CoroutineScope,
    initialIndex: Int
) {
    var position by mutableFloatStateOf(initialIndex.toFloat())
        private set

    var liftX by mutableFloatStateOf(0f)
        private set

    var liftY by mutableFloatStateOf(0f)
        private set

    var deviation by mutableFloatStateOf(0f)
        private set

    var isDragging by mutableStateOf(false)
        private set

    private var targetIndex = initialIndex
    private var travelPos = initialIndex.toDouble()
    private var travelVel = 0.0
    private var travelTarget = travelPos
    private var travelFrom = travelPos
    private var running = false

    fun animateTo(next: Int) {
        if (next == targetIndex && !isDragging) return
        targetIndex = next
        travelFrom = travelPos
        travelTarget = next.toDouble()
        isDragging = false
        start()
    }

    fun startDrag(currentPos: Float) {
        isDragging = true
        travelPos = currentPos.toDouble()
        travelTarget = currentPos.toDouble()
        start()
    }

    fun dragTo(currentPos: Float) {
        if (isDragging) {
            travelTarget = currentPos.toDouble()
        }
    }

    fun release(next: Int) {
        animateTo(next)
    }

    private fun start() {
        if (running) return
        running = true
        scope.launch {
            var last = -1L
            try {
                while (true) {
                    val now = withFrameNanos { it }
                    val dt = if (last < 0) 0.0 else (now - last) / 1e9
                    last = now
                    if (!tick(dt)) break
                }
            } finally {
                running = false
            }
        }
    }

    private fun tick(dt: Double): Boolean {
        var settled = true

        // 1. Spring Travel
        val r = springStep(travelPos, travelVel, travelTarget, dt, 280.0, 31.4)
        travelPos = r.first
        travelVel = r.second
        if (abs(travelPos - travelTarget) < 0.003 && abs(travelVel) < 0.05) {
            travelPos = travelTarget
            travelVel = 0.0
        } else {
            settled = false
        }

        // 2. Lift Physics
        val targetLift = if (isDragging || !settled) 1.0 else 0.0
        liftX += ((targetLift - liftX) * (1 - exp(-dt / 0.08))).toFloat()
        liftY += ((targetLift - liftY) * (1 - exp(-dt / 0.08))).toFloat()

        // 3. Acceleration Squash & Stretch
        val speed = travelVel.toFloat()
        deviation += ((speed * 0.02f - deviation) * (1 - exp(-dt / 0.12))).toFloat()

        position = travelPos.toFloat()
        return !settled || isDragging || abs(liftX) > 0.01f
    }

    private companion object {
        fun springStep(
            x: Double,
            vel: Double,
            target: Double,
            dt: Double,
            stiffness: Double,
            damping: Double
        ): Pair<Double, Double> {
            var t = dt
            var px = x
            var pv = vel
            while (t > 0) {
                val step = if (t > 1 / 240.0) 1 / 240.0 else t
                val accel = -stiffness * (px - target) - damping * pv
                pv += accel * step
                px += pv * step
                t -= step
            }
            return px to pv
        }
    }
}

/**
 * Liquid Glass Selection Pill Component - GPU graphicsLayer Deferred Reads
 */
@Composable
fun GlassSelectionPill(
    motion: GlassPillMotion,
    accent: Color,
    modifier: Modifier = Modifier,
    glassEnabled: Boolean = true,
) {
    val isDragging = motion.isDragging

    Box(
        modifier = modifier
            .graphicsLayer {
                val dev = motion.deviation.coerceIn(-0.15f, 0.15f)
                scaleX = 1f + dev + motion.liftX * 0.08f
                scaleY = 1f - dev + motion.liftY * 0.12f
            }
            .clip(CircleShape)
            .background(
                if (glassEnabled) {
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (isDragging) 0.32f else 0.22f),
                            Color.White.copy(alpha = if (isDragging) 0.16f else 0.09f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.12f))
                    )
                }
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (glassEnabled) if (isDragging) 0.55f else 0.38f else 0.20f),
                        Color.White.copy(alpha = if (glassEnabled) 0.12f else 0.08f),
                        accent.copy(alpha = if (glassEnabled) if (isDragging) 0.45f else 0.20f else 0.24f)
                    )
                ),
                shape = CircleShape
            )
    )
}
