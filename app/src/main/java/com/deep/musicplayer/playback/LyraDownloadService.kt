package com.deep.musicplayer.playback

import android.app.Notification
import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import com.deep.musicplayer.R

@UnstableApi
class LyraDownloadService : DownloadService(
    NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    CHANNEL_ID,
    R.string.download_channel_name,
    0,
) {
    private val notificationHelper by lazy {
        DownloadNotificationHelper(this, CHANNEL_ID)
    }

    override fun getDownloadManager(): DownloadManager =
        LyraMediaCache.getDownloadManager(this)

    override fun getScheduler(): Scheduler =
        PlatformScheduler(this, JOB_ID)

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification = notificationHelper.buildProgressNotification(
        this,
        R.drawable.ic_heart_filled,
        null,
        null,
        downloads,
        notMetRequirements,
    )

    companion object {
        private const val NOTIFICATION_ID = 2041
        private const val JOB_ID = 2042
        private const val CHANNEL_ID = "lyra_downloads"

        fun enqueueTrack(context: Context, trackId: String, streamUrl: String) {
            val req = DownloadRequest.Builder(trackId, Uri.parse(streamUrl))
                .setCustomCacheKey(trackId)
                .build()
            sendAddDownload(context, LyraDownloadService::class.java, req, /* foreground = */ true)
        }

        fun removeTrack(context: Context, trackId: String) {
            sendRemoveDownload(context, LyraDownloadService::class.java, trackId, /* foreground = */ false)
        }
    }
}
