package com.deep.musicplayer.ui.player

import android.util.Log
import com.deep.musicplayer.ResolvedStream
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.YouTubeRepository
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class PlayerVisualMode {
    VIDEO,           // Video ON -> Full Music Video first (falls back to Spotify Canvas only if Canvas is ON & no MV exists)
    SPOTIFY_CANVAS,  // Video OFF + Canvas ON -> Spotify Video Canvas strictly prioritized
    ALBUM_ART,       // Video OFF + Canvas OFF -> Static album art only (no video loaded)
}

data class ResolvedVideoCanvas(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val isNativeCanvas: Boolean,
    val isFullMusicVideo: Boolean = false,
    val videoId: String? = null,
    val loopStartMs: Long = 0L,
    val loopDurationMs: Long = 14_000L,
    val sourceLabel: String = "Canvas",
    val qualityHeight: Int = 0,
    val qualityFps: Int = 30,
    val qualityLabel: String = "Auto",
    val codecLabel: String = "",
    val isHls: Boolean = false,
)

data class CanvasResolveOutcome(
    val candidates: List<ResolvedVideoCanvas>,
    val debugSummary: String,
    val autoVideoModeActive: Boolean = false
)

object VideoCanvasResolver {
    private const val TAG = "VideoCanvasResolver"
    private const val NEGATIVE_CACHE_TTL_MS = 5 * 60 * 1000L // 5 minutes TTL for negative lookups
    private val negativeLookups = ConcurrentHashMap<String, Long>()

    private fun isNegativeCached(key: String): Boolean {
        val timestamp = negativeLookups[key] ?: return false
        if (System.currentTimeMillis() - timestamp > NEGATIVE_CACHE_TTL_MS) {
            negativeLookups.remove(key)
            return false
        }
        return true
    }

    private fun cacheNegativeLookup(key: String) {
        if (key.isNotBlank()) {
            negativeLookups[key] = System.currentTimeMillis()
        }
    }

    fun clearNegativeCache() {
        negativeLookups.clear()
    }

    suspend fun resolveWithDiagnostics(
        trackId: String,
        title: String,
        artist: String,
        bestPartMs: Long = 0L,
        visualMode: PlayerVisualMode,
        allowCanvasFallback: Boolean = false,
    ): CanvasResolveOutcome = withContext(Dispatchers.IO) {
        // 3. Both Video & Canvas OFF -> Pure Album Art (zero network calls)
        if (visualMode == PlayerVisualMode.ALBUM_ART) {
            return@withContext CanvasResolveOutcome(
                candidates = emptyList(),
                autoVideoModeActive = false,
                debugSummary = "Album Art",
            )
        }

        val clean = CanvasMetadataSanitizer.sanitize(title, artist)
        val normKey = "${clean.title.lowercase().trim()}|${clean.primaryArtist.lowercase().trim()}"

        if (visualMode == PlayerVisualMode.VIDEO && isNegativeCached(normKey) && !allowCanvasFallback) {
            Log.d(TAG, "Skipping repeat failed MV lookup for '$normKey' (negative cached TTL)")
            return@withContext CanvasResolveOutcome(
                candidates = emptyList(),
                autoVideoModeActive = false,
                debugSummary = "MV:NotFound",
            )
        }

        val results = mutableListOf<ResolvedVideoCanvas>()
        val notes = mutableListOf<String>()
        val rawYtId = trackId.removePrefix("yt_").removePrefix("ytid://")

        // 1. VIDEO MODE ENABLED -> Resolve full Official Music Video first
        if (visualMode == PlayerVisualMode.VIDEO) {
            var resolvedMvId: String? = null
            var mvStreams: List<ResolvedStream> = emptyList()

            // 1a. Check if the currently playing YouTube track IS already a genuine Music Video
            if (rawYtId.length == 11 && !trackId.startsWith("spotify_")) {
                val direct = runCatching {
                    InnerTubeEngine.resolveVideoDetailsWithKind(rawYtId)
                }.getOrNull()

                if (direct != null && direct.isGenuineMusicVideo && direct.streams.isNotEmpty()) {
                    resolvedMvId = rawYtId
                    mvStreams = direct.streams
                    notes += "MV:Direct(${mvStreams.size})"
                }
            }

            // 1b. Otherwise (ATV audio track or Spotify track), search YouTube for the Official Music Video
            var searchedId: String? = null
            if (mvStreams.isEmpty()) {
                searchedId = runCatching {
                    InnerTubeEngine.findOfficialMusicVideoId(clean.title, clean.primaryArtist)
                }.getOrNull()

                if (!searchedId.isNullOrBlank()) {
                    val searchedDetails = runCatching {
                        InnerTubeEngine.resolveVideoDetailsWithKind(searchedId)
                    }.getOrNull()
                    if (searchedDetails != null && searchedDetails.streams.isNotEmpty()) {
                        resolvedMvId = searchedId
                        mvStreams = searchedDetails.streams
                        notes += "MV:Search(${mvStreams.size})"
                    }
                }
            }

            // 1c. NewPipeExtractor fallback when InnerTube video endpoints return 403/ciphered/empty
            if (mvStreams.isEmpty()) {
                val fallbackId = searchedId?.takeIf { it.length == 11 }
                    ?: rawYtId.takeIf { it.length == 11 && !trackId.startsWith("spotify_") }
                if (!fallbackId.isNullOrBlank()) {
                    val maxCap = SettingsManager.preferredVideoQualityHeight.takeIf { it > 0 } ?: 720
                    val np = runCatching {
                        YouTubeRepository.resolveVideoWithNewPipe(fallbackId, maxCap)
                    }.getOrNull()
                    if (np != null && np.url.isNotBlank()) {
                        val isHls = np.url.contains(".m3u8", ignoreCase = true)
                        results += ResolvedVideoCanvas(
                            url = np.url,
                            headers = np.headers,
                            isNativeCanvas = false,
                            isFullMusicVideo = true,
                            videoId = fallbackId,
                            sourceLabel = if (isHls) "Video • Auto" else "Video • ${np.height}p",
                            qualityHeight = np.height,
                            qualityLabel = if (isHls) "Auto" else "${np.height}p",
                            isHls = isHls,
                        )
                        Log.i(TAG, "Resolved MV candidate for '$normKey' via NewPipe: ${np.height}p")
                        return@withContext CanvasResolveOutcome(
                            candidates = results,
                            autoVideoModeActive = true,
                            debugSummary = "MV:NewPipe(${np.height}p)",
                        )
                    }
                }
            }

            if (mvStreams.isNotEmpty() && resolvedMvId != null) {
                for (s in mvStreams) {
                    results += ResolvedVideoCanvas(
                        url = s.url,
                        headers = s.headers,
                        isNativeCanvas = false,
                        isFullMusicVideo = true,
                        videoId = resolvedMvId,
                        sourceLabel = if (s.isHls) "Video • Auto" else "Video • ${s.qualityLabel}",
                        qualityHeight = s.height,
                        qualityFps = s.fps,
                        qualityLabel = s.qualityLabel,
                        codecLabel = s.label.orEmpty(),
                        isHls = s.isHls,
                    )
                }
                Log.i(TAG, "Resolved ${results.size} MV candidate streams for '$normKey'")
                return@withContext CanvasResolveOutcome(
                    candidates = results.distinctBy { it.url },
                    autoVideoModeActive = true,
                    debugSummary = notes.joinToString(" • "),
                )
            }

            notes += "MV:NotFound"
            cacheNegativeLookup(normKey)

            // If no MV exists and Canvas is disabled, stop here and show Album Art
            if (!allowCanvasFallback) {
                Log.i(TAG, "No video candidates found for '$normKey' -> Album Art fallback")
                return@withContext CanvasResolveOutcome(
                    candidates = emptyList(),
                    autoVideoModeActive = false,
                    debugSummary = "No Video",
                )
            }
        }

        // 2. VIDEO DISABLED + CANVAS ENABLED -> Prioritize Spotify Video Canvas exclusively
        val (spotifyCanvasUrl, spNote) = SpotifyCanvasVault.fetchForTrack(
            trackId = trackId,
            title = title,
            artist = artist,
        )
        notes += spNote

        if (!spotifyCanvasUrl.isNullOrBlank()) {
            results += ResolvedVideoCanvas(
                url = spotifyCanvasUrl,
                isNativeCanvas = true,
                isFullMusicVideo = false,
                sourceLabel = "Spotify Canvas",
            )
        }

        val outcome = CanvasResolveOutcome(
            candidates = results.distinctBy { it.url },
            autoVideoModeActive = false,
            debugSummary = if (results.isNotEmpty()) "Spotify Canvas" else notes.joinToString(" • "),
        )
        Log.i(TAG, "Resolved outcome for '$normKey': ${outcome.debugSummary}")
        outcome
    }
}
