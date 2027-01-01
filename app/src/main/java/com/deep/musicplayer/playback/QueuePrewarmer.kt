package com.deep.musicplayer.playback

import android.util.LruCache
import com.deep.musicplayer.data.innertube.BestPartSegment
import com.deep.musicplayer.data.innertube.TrackHeatmapResolver
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PrewarmedTrackData(
    val trackId: String,
    val streamUrl: String,
    val bestPart: BestPartSegment?,
    val canvasUrl: String?,
)

class QueuePrewarmer(
    private val scope: CoroutineScope,
    private val resolveAudioStream: suspend (trackId: String) -> String?,
) {
    private val readyCache = LruCache<String, PrewarmedTrackData>(12)
    private var monitorJob: Job? = null
    private var lastTriggeredForId: String? = null

    fun startMonitoring(
        positionMs: () -> Long,
        durationMs: () -> Long,
        nextTrackProvider: () -> Triple<String, String, String>?, // (id, title, artist)
        triggerLeadMs: Long = 18_000L,
        onNextReady: (PrewarmedTrackData) -> Unit,
    ) {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            while (isActive) {
                val dur = durationMs()
                val pos = positionMs()
                val remaining = dur - pos
                val next = nextTrackProvider()

                if (next != null && dur > 20_000L && remaining in 1L..triggerLeadMs) {
                    val (nextId, nextTitle, nextArtist) = next
                    if (lastTriggeredForId != nextId) {
                        lastTriggeredForId = nextId
                        val cached = readyCache.get(nextId)
                        if (cached != null) {
                            onNextReady(cached)
                        } else {
                            val streamUrl = runCatching { resolveAudioStream(nextId) }.getOrNull()
                            if (!streamUrl.isNullOrBlank()) {
                                val heatmap = runCatching {
                                    TrackHeatmapResolver.resolveBestPart(nextId, 0L)
                                }.getOrNull()
                                val canvas = runCatching {
                                    SpotifyCanvasVault.fetchForTrack(nextId, nextTitle, nextArtist).first
                                }.getOrNull()

                                val bundle = PrewarmedTrackData(
                                    trackId = nextId,
                                    streamUrl = streamUrl,
                                    bestPart = heatmap,
                                    canvasUrl = canvas,
                                )
                                readyCache.put(nextId, bundle)
                                onNextReady(bundle)
                            }
                        }
                    }
                }
                delay(1_500L)
            }
        }
    }

    fun get(trackId: String): PrewarmedTrackData? = readyCache.get(trackId)

    fun resetTrigger() {
        lastTriggeredForId = null
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
    }
}
