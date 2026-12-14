package com.deep.musicplayer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.MainActivity
import com.deep.musicplayer.PlaybackService
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(UnstableApi::class)
class MusicAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return

        when (action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                val serviceIntent = Intent(context, PlaybackService::class.java).apply {
                    this.action = ACTION_SERVICE_PLAY_PAUSE
                }
                ContextCompat.startForegroundService(context, serviceIntent)
                updateAllWidgets(context)
            }
            ACTION_WIDGET_NEXT -> {
                val next = QueueManager.moveToNext()
                if (next != null) {
                    val serviceIntent = Intent(context, PlaybackService::class.java).apply {
                        this.action = ACTION_SERVICE_PLAY_TRACK
                        putExtra(EXTRA_TRACK_ID, next.id)
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
                updateAllWidgets(context)
            }
            ACTION_WIDGET_PREVIOUS -> {
                val prev = QueueManager.moveToPrevious()
                if (prev != null) {
                    val serviceIntent = Intent(context, PlaybackService::class.java).apply {
                        this.action = ACTION_SERVICE_PLAY_TRACK
                        putExtra(EXTRA_TRACK_ID, prev.id)
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
                updateAllWidgets(context)
            }
            ACTION_WIDGET_LIKE -> {
                val current = QueueManager.currentTrack
                if (current != null) {
                    LikedSongsManager.toggleLike(current)
                }
                updateAllWidgets(context)
            }
            ACTION_WIDGET_UPDATE -> {
                updateAllWidgets(context)
            }
        }
    }

    companion object {
        const val TAG = "MusicAppWidgetProvider"

        const val ACTION_WIDGET_UPDATE = "com.deep.musicplayer.ACTION_WIDGET_UPDATE"
        const val ACTION_WIDGET_PLAY_PAUSE = "com.deep.musicplayer.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.deep.musicplayer.ACTION_WIDGET_NEXT"
        const val ACTION_WIDGET_PREVIOUS = "com.deep.musicplayer.ACTION_WIDGET_PREVIOUS"
        const val ACTION_WIDGET_LIKE = "com.deep.musicplayer.ACTION_WIDGET_LIKE"

        const val ACTION_SERVICE_PLAY_PAUSE = "com.deep.musicplayer.ACTION_SERVICE_PLAY_PAUSE"
        const val ACTION_SERVICE_PLAY_TRACK = "com.deep.musicplayer.ACTION_SERVICE_PLAY_TRACK"
        const val EXTRA_TRACK_ID = "extra_track_id"

        @Volatile
        var isPlaying: Boolean = false

        @Volatile
        var currentPositionMs: Long = 80000L // 01:20 default sample

        @Volatile
        var totalDurationMs: Long = 161000L // 02:41 default sample

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        fun updateAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = appWidgetManager.getAppWidgetIds(
                ComponentName(context, MusicAppWidgetProvider::class.java)
            )
            for (id in ids) {
                updateWidget(context, appWidgetManager, id)
            }
        }

        fun updateWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_music_player)

            val currentTrack = QueueManager.currentTrack

            // Text Info
            val titleText = currentTrack?.title?.ifBlank { "Missing U" } ?: "Missing U"
            val artistText = currentTrack?.artist?.ifBlank { "Sylvie" } ?: "Sylvie"

            views.setTextViewText(R.id.tv_title, titleText)
            views.setTextViewText(R.id.tv_artist, artistText)

            // Liked status
            val isLiked = currentTrack?.let { LikedSongsManager.isLiked(it) } ?: false
            val heartRes = if (isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            views.setImageViewResource(R.id.btn_like, heartRes)

            // Play/Pause State
            val playing = isPlaying
            if (playing) {
                views.setImageViewResource(R.id.iv_play_pause, R.drawable.ic_pause)
                views.setTextViewText(R.id.tv_play_pause, "Pause")
                views.setViewVisibility(R.id.iv_waveform, View.VISIBLE)
            } else {
                views.setImageViewResource(R.id.iv_play_pause, R.drawable.ic_play_arrow)
                views.setTextViewText(R.id.tv_play_pause, "Play")
                views.setViewVisibility(R.id.iv_waveform, View.GONE)
            }

            // Progress & Timers
            val posMs = currentPositionMs.coerceAtLeast(0L)
            val durMs = if (totalDurationMs > 0L) totalDurationMs else (currentTrack?.durationMs?.takeIf { it > 0L } ?: 161000L)
            val progressPercent = ((posMs.toFloat() / durMs.toFloat()) * 100).toInt().coerceIn(0, 100)

            views.setProgressBar(R.id.pb_progress, 100, progressPercent, false)
            views.setTextViewText(R.id.tv_elapsed, formatTimeMs(posMs))
            views.setTextViewText(R.id.tv_total, formatTimeMs(durMs))

            // PendingIntents
            val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            // Open App Intent
            val appIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val appPendingIntent = PendingIntent.getActivity(context, 0, appIntent, piFlags)
            views.setOnClickPendingIntent(R.id.widget_root, appPendingIntent)

            // Play/Pause
            val playPauseIntent = Intent(context, MusicAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_PLAY_PAUSE
            }
            views.setOnClickPendingIntent(R.id.btn_play_pause, PendingIntent.getBroadcast(context, 1, playPauseIntent, piFlags))

            // Next
            val nextIntent = Intent(context, MusicAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_NEXT
            }
            views.setOnClickPendingIntent(R.id.btn_next, PendingIntent.getBroadcast(context, 2, nextIntent, piFlags))

            // Previous
            val prevIntent = Intent(context, MusicAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_PREVIOUS
            }
            views.setOnClickPendingIntent(R.id.btn_prev, PendingIntent.getBroadcast(context, 3, prevIntent, piFlags))

            // Like
            val likeIntent = Intent(context, MusicAppWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_LIKE
            }
            views.setOnClickPendingIntent(R.id.btn_like, PendingIntent.getBroadcast(context, 4, likeIntent, piFlags))

            // Initial apply with default / placeholder artwork
            appWidgetManager.updateAppWidget(appWidgetId, views)

            // Load Artwork Asynchronously via Coil
            val thumbUrl = currentTrack?.thumbnailUrl
            if (!thumbUrl.isNullOrBlank()) {
                scope.launch {
                    val bitmap = loadBitmapFromUrl(context, thumbUrl)
                    if (bitmap != null) {
                        views.setImageViewBitmap(R.id.iv_artwork, bitmap)
                        appWidgetManager.updateAppWidget(appWidgetId, views)
                    }
                }
            } else {
                views.setImageViewResource(R.id.iv_artwork, R.drawable.ankur_cover)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private suspend fun loadBitmapFromUrl(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(500, 500)
                    .allowHardware(false)
                    .build()
                val imageLoader = ImageLoader(context)
                val result = imageLoader.execute(request)
                if (result is SuccessResult) {
                    return@withContext (result.drawable as? BitmapDrawable)?.bitmap
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error loading widget artwork: ${e.message}")
            }
            null
        }

        private fun formatTimeMs(ms: Long): String {
            val totalSeconds = (ms / 1000).coerceAtLeast(0)
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
