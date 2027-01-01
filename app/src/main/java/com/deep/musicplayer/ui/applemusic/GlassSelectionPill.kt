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
