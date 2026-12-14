package com.deep.musicplayer.data.innertube

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * PlaybackTracker - Reports listening activity to YouTube Music
 * Sends 3-ping sequence (videostatsPlaybackUrl, atrUrl, videostatsWatchtimeUrl)
 * so YouTube Music recommendations dynamically adapt to the user's listening activity.
 */
object PlaybackTracker {
    private const val TAG = "PlaybackTracker"
    private const val REPORT_INTERVAL_SECONDS = 30L
    private const val OPEN_ATTEMPTS = 3
    private const val OPEN_RETRY_DELAY_MS = 2000L

    private val VIDEO_ID = Regex("""[A-Za-z0-9_-]{11}""")

    private class Session(
        val videoId: String,
        val cpn: String,
        val tracking: InnerTubeEngine.PlaybackTracking
    ) {
        var reportedSeconds = 0L
        var flushingTo = 0L
        var atrSent = false
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Mutex()

    private val _registeredPlays = MutableStateFlow(0)
    val registeredPlays: StateFlow<Int> = _registeredPlays.asStateFlow()

    @Volatile
    private var session: Session? = null

    @Volatile
    private var opening: String? = null

    /**
     * Call when [videoId] becomes audible.
     */
    fun onPlaying(videoId: String) {
        val cleanId = videoId.removePrefix("yt_")
        if (!VIDEO_ID.matches(cleanId)) return
        if (session?.videoId == cleanId || opening == cleanId) return

        opening = cleanId
        scope.launch {
            try {
                openWithRetries(cleanId)
            } finally {
                if (opening == cleanId) opening = null
            }
        }
    }

    /**
     * Call when the queue moves to a different track.
     */
    fun onTrackChanged(positionSeconds: Long) {
        val closing = session ?: return
        session = null

        scope.launch {
            runCatching { flush(closing, positionSeconds, final = true) }
                .onFailure { Log.w(TAG, "Final watchtime ping failed for ${closing.videoId}: ${it.message}") }
        }
    }

    /**
     * Periodic progress report for the current track.
     */
    fun onProgress(videoId: String, positionSeconds: Long) {
        val cleanId = videoId.removePrefix("yt_")
        val current = session ?: return
        if (current.videoId != cleanId) return

        if (!current.atrSent && positionSeconds >= current.tracking.atrAfterSeconds) {
            current.atrSent = true
            val atrUrl = current.tracking.atrUrl
            if (atrUrl != null) {
                scope.launch {
                    runCatching { InnerTubeEngine.pingAtr(atrUrl, current.cpn) }
                        .onFailure { Log.w(TAG, "ATR ping failed for $cleanId: ${it.message}") }
                }
            }
        }

        if (positionSeconds - maxOf(current.reportedSeconds, current.flushingTo) < REPORT_INTERVAL_SECONDS) return

        scope.launch {
            runCatching { flush(current, positionSeconds) }
                .onFailure { Log.w(TAG, "Watchtime ping failed for $cleanId: ${it.message}") }
        }
    }

    /**
     * Close out current play session on playback finish.
     */
    fun onPlaybackFinished(positionSeconds: Long) {
        val closing = session ?: return
        session = null

        scope.launch {
            withContext(NonCancellable) {
                runCatching { flush(closing, positionSeconds, final = true) }
                    .onFailure { Log.w(TAG, "Closing watchtime ping failed for ${closing.videoId}: ${it.message}") }
            }
        }
    }

    private suspend fun openWithRetries(videoId: String) {
        repeat(OPEN_ATTEMPTS) { attempt ->
            if (opening != videoId) return

            val settled = try {
                open(videoId)
            } catch (e: Exception) {
                Log.w(TAG, "History registration failed for $videoId (attempt ${attempt + 1}/$OPEN_ATTEMPTS): ${e.message}")
                false
            }

            if (settled) return
            if (attempt < OPEN_ATTEMPTS - 1) delay(OPEN_RETRY_DELAY_MS)
        }
    }

    private suspend fun open(videoId: String): Boolean = lock.withLock {
        val tracking = InnerTubeEngine.playbackTracking(videoId)
        if (tracking == null) {
            Log.d(TAG, "No playback tracking for $videoId")
            return@withLock true
        }

        val fresh = Session(videoId, InnerTubeEngine.newCpn(), tracking)
        val status = InnerTubeEngine.pingPlayback(tracking.playbackUrl, fresh.cpn)
        session = fresh
        _registeredPlays.value++
        Log.d(TAG, "History entry created for $videoId (HTTP $status)")
        true
    }

    private suspend fun flush(target: Session, positionSeconds: Long, final: Boolean = false) {
        val url = target.tracking.watchtimeUrl ?: return
        if (!final && positionSeconds <= target.reportedSeconds) return

        target.flushingTo = maxOf(target.flushingTo, positionSeconds)

        lock.withLock {
            val status = InnerTubeEngine.pingWatchtime(url, target.cpn, positionSeconds, final)
            target.reportedSeconds = maxOf(target.reportedSeconds, positionSeconds)
            Log.d(TAG, "Watchtime ${positionSeconds}s reported for ${target.videoId} (final=$final, HTTP $status)")
        }
    }
}
