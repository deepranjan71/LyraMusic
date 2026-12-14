@file:OptIn(UnstableApi::class)

package com.deep.musicplayer.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.WindowManager
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MusicVideoOverlay(
    videoId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val quality by MusicVideoEngine.quality.collectAsStateWithLifecycle()
    var qualityMenuExpanded by remember(videoId) { mutableStateOf(false) }
    var isFullScreen by remember(videoId) { mutableStateOf(false) }
    var controlsVisible by remember(videoId) { mutableStateOf(true) }

    fun setFullScreen(fullScreen: Boolean) {
        isFullScreen = fullScreen
        context.findActivity()?.requestedOrientation = if (fullScreen) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(context) {
        onDispose {
            context.findActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler(enabled = isFullScreen) { setFullScreen(false) }

    LaunchedEffect(controlsVisible, qualityMenuExpanded) {
        if (controlsVisible && !qualityMenuExpanded) {
            delay(4_000)
            controlsVisible = false
        }
    }

    Box(modifier) {
        VideoTapArea(onTap = { controlsVisible = !controlsVisible })
        if (controlsVisible) {
            VideoControlBar(
                quality = quality,
                fullScreen = isFullScreen,
                expanded = qualityMenuExpanded,
                onExpandedChange = { qualityMenuExpanded = it },
                onToggleFullScreen = { setFullScreen(!isFullScreen) },
                modifier = Modifier.align(Alignment.TopEnd).zIndex(1f),
            )
        }
    }

    if (isFullScreen) {
        Dialog(
            onDismissRequest = { setFullScreen(false) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            DisposableEffect(dialogWindow) {
                dialogWindow?.let { window ->
                    window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
                    window.setDimAmount(1f)
                    window.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                    )
                    window.attributes = window.attributes.apply {
                        gravity = Gravity.FILL
                        width = WindowManager.LayoutParams.MATCH_PARENT
                        height = WindowManager.LayoutParams.MATCH_PARENT
                    }
                    window.decorView.post {
                        window.setLayout(
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT,
                        )
                    }
                    WindowInsetsControllerCompat(window, window.decorView).apply {
                        systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    }
                }
                onDispose { }
            }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidMusicVideo(
                    videoId = videoId,
                    fit = false,
                    onRenderedChanged = {},
                    modifier = Modifier.fillMaxSize(),
                    priority = 10,
                )
                VideoTapArea(onTap = { controlsVisible = !controlsVisible })
                if (controlsVisible) {
                    VideoControlBar(
                        quality = quality,
                        fullScreen = true,
                        expanded = qualityMenuExpanded,
                        onExpandedChange = { qualityMenuExpanded = it },
                        onToggleFullScreen = { setFullScreen(false) },
                        modifier = Modifier.align(Alignment.TopEnd).zIndex(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoTapArea(onTap: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap,
            )
    )
}

@Composable
private fun VideoControlBar(
    quality: MusicVideoQualityUi,
    fullScreen: Boolean,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onToggleFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val qualityLabel = when {
        quality.held == null -> "Auto" + (quality.activeHeight?.let { " (${it}p)" } ?: "")
        else -> "${quality.held}p"
    }

    Row(
        modifier = modifier.padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Surface(
                onClick = { onExpandedChange(true) },
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.65f),
            ) {
                Text(
                    text = qualityLabel,
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                modifier = Modifier.background(Color(0xFF1C1C1E)),
            ) {
                DropdownMenuItem(
                    text = { Text("Auto", color = if (quality.held == null) Color(0xFF1ED760) else Color.White) },
                    onClick = {
                        onExpandedChange(false)
                        MusicVideoEngine.setQuality(null)
                    },
                )
                quality.heights.distinct().sortedDescending().forEach { height ->
                    val label = when (height) {
                        2160 -> "4K (2160p)"
                        1440 -> "2K (1440p)"
                        1080 -> "FullHD (1080p)"
                        720 -> "HD (720p)"
                        else -> "${height}p"
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                label,
                                color = if (quality.held == height) Color(0xFF1ED760) else Color.White,
                            )
                        },
                        onClick = {
                            onExpandedChange(false)
                            MusicVideoEngine.setQuality(height)
                        },
                    )
                }
            }
        }

        IconButton(
            onClick = onToggleFullScreen,
            modifier = Modifier
                .size(32.dp)
                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp)),
        ) {
            Icon(
                imageVector = if (fullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = if (fullScreen) "Exit fullscreen" else "Fullscreen",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
