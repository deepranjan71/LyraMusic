package com.deep.musicplayer

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Picture-in-Picture (PiP) mini-player activity.
 *
 * Shows a lightweight Compose overlay above the existing [PlaybackService] player so
 * users get a persistent mini-player UI without switching apps. Actual audio playback
 * continues in the foreground service regardless of this activity being hidden.
 */
class PiPActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Enter PiP mode once the window has a valid rect; not in onCreate where the
        // layout isn't attached yet. Post to the main looper so the surface is ready.
        Handler(Looper.getMainLooper()).post {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val width = resources.displayMetrics.widthPixels.coerceAtLeast(64)
                    val height = resources.displayMetrics.heightPixels.coerceAtLeast(90)
                    enterPictureInPictureMode(
                        PictureInPictureParams.Builder()
                            .setAspectRatio(Rational(width, height))
                            .build()
                    )
                }
            } catch (e: Exception) {
                Log.w("PiPActivity", "cannot enter PiP: ${e.message}")
            }
        }
        setContent { CompositionSurface() }
    }

    override fun onResume() {
        super.onResume()
        enterPiPIfSupported()
    }

    private fun enterPiPIfSupported() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val width = resources.displayMetrics.widthPixels.coerceAtLeast(64)
        val height = resources.displayMetrics.heightPixels.coerceAtLeast(90)
        try {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(width, height))
                    .build()
            )
        } catch (e: Exception) {
            Log.w("PiPActivity", "cannot enter PiP: ${e.message}")
        }
    }

    override fun onStop() { super.onStop(); cleanup() }
    override fun onDestroy() { super.onDestroy(); cleanup() }
    private fun cleanup() {}

    companion object {
        private const val EXTRA_TRACK_ID = "pi_extra_track_id"
        private const val EXTRA_POSITION_MS = "pi_extra_position_ms"

        fun launchForTrack(ctx: Context, trackId: String, positionMs: Long): Boolean {
            val activity = ctx as? Activity ?: return false
            return try {
                ctx.startActivity(
                    Intent(ctx, PiPActivity::class.java).apply {
                        putExtra(EXTRA_TRACK_ID, trackId)
                        putExtra(EXTRA_POSITION_MS, positionMs)
                    }
                )
                true
            } catch (e: Exception) {
                Log.w("PiPActivity", "launch failed: ${e.message}")
                false
            }
        }
    }
}

@Composable
private fun CompositionSurface() {
    var running by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (scope.isActive) {
            try {
                val track = QueueManager.currentTrack
                title = track?.title ?: ""
                artist = track?.artist ?: ""
                running = true
            } catch (_: Exception) { running = false }
            delay(500L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.5f))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Lyra · PiP",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(0.7f)
                )
                Icon(
                    imageVector = if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (running) "Playing" else "Pause",
                    tint = Color.White
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = title.ifEmpty { "Now Playing" },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(0.9f),
                maxLines = 1,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = artist.ifEmpty { "— Lyra Music Player —" },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(0.7f),
                maxLines = 1,
                fontSize = 12.sp
            )
        }
    }
}
