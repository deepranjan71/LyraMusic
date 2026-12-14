package com.deep.musicplayer.ui.player

import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt

/**
 * Transparent video layer. Draw your artwork BEHIND it: while loading (or if the video is
 * unavailable) the artwork stays visible, and the video fades in once the first frame renders.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun AndroidMusicVideo(
    videoId: String,
    fit: Boolean,
    onRenderedChanged: (Boolean) -> Unit,
    modifier: Modifier,
    priority: Int = 1,
    onStatusChanged: (MusicVideoEngine.Status) -> Unit = {},
) {
    var view by remember { mutableStateOf<TextureView?>(null) }
    DisposableEffect(view, videoId, priority) {
        val target = view
        val release =
            if (target != null && videoId.isNotBlank()) MusicVideoEngine.claim(target, priority) else null
        onDispose { release?.invoke() }
    }

    val frameOn by MusicVideoEngine.frameOn.collectAsStateWithLifecycle()
    val aspect by MusicVideoEngine.aspect.collectAsStateWithLifecycle()
    val playing by MusicVideoEngine.playing.collectAsStateWithLifecycle()
    val status by MusicVideoEngine.status.collectAsStateWithLifecycle()
    val shownVideoId by MusicVideoEngine.shownVideoId.collectAsStateWithLifecycle()
    val rendered = view != null && (
        frameOn === view ||
            (status == MusicVideoEngine.Status.READY && shownVideoId == videoId)
        )

    val awake = rendered && playing
    LaunchedEffect(view, awake) { view?.keepScreenOn = awake }

    val reportRendered by rememberUpdatedState(onRenderedChanged)
    LaunchedEffect(rendered) { reportRendered(rendered) }
    DisposableEffect(Unit) { onDispose { reportRendered(false) } }

    val reportStatus by rememberUpdatedState(onStatusChanged)
    LaunchedEffect(status) { reportStatus(status) }

    val alpha by animateFloatAsState(
        targetValue = if (rendered) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "musicVideoAlpha",
    )

    Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { context ->
                TextureView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    isOpaque = false
                    this.alpha = 0f
                    view = this
                }
            },
            update = { it.alpha = alpha },
            onRelease = { if (view === it) view = null },
            modifier = Modifier.layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = if (constraints.hasBoundedHeight) {
                    constraints.maxHeight
                } else {
                    (width / aspect).roundToInt()
                }
                val boundsAspect = width.toFloat() / height.coerceAtLeast(1)
                val wider = boundsAspect > aspect
                val (w, h) = if (wider == fit) {
                    (height * aspect).roundToInt() to height
                } else {
                    width to (width / aspect).roundToInt()
                }
                val placeable = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
                layout(width, height) {
                    placeable.place((width - w) / 2, (height - h) / 2)
                }
            },
        )
    }
}
