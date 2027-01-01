package com.deep.musicplayer.data.spotify

import android.util.Log
import com.deep.musicplayer.Track
import com.deep.musicplayer.YouTubeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object SpotifyTrackMatcher {
    private const val TAG = "SpotifyTrackMatcher"

    // In-memory cache: "spotify_<id>" -> resolved playable YouTube Track
    private val resolvedCache = ConcurrentHashMap<String, Track>()
    private val ytToSpotifyId = ConcurrentHashMap<String, String>()

    // Keywords that indicate non-original versions unless the Spotify title itself contains them
    private val UNWANTED_TAGS = listOf(
        "slowed", "reverb", "8d audio", "nightcore", "sped up",
        "karaoke", "instrumental", "cover", "live", "remix", "bass boosted", "lyrics"
    )

    /**
     * Resolves a Spotify Track into a playable YouTube Music Track.
     * If the track is already a playable non-Spotify track, returns it unchanged.
     */
    suspend fun resolvePlayableTrack(track: Track): Track? = withContext(Dispatchers.IO) {
        if (!track.id.startsWith("spotify_")) return@withContext track

        resolvedCache[track.id]?.let { return@withContext it }

        val cleanTitle = normalizeTitle(track.title)
        val primaryArtist = track.artist.substringBefore(",").trim()
        val query = "$cleanTitle $primaryArtist".trim()

        val candidates = try {
            YouTubeRepository.search(query)
        } catch (e: Exception) {
            Log.e(TAG, "YouTube search failed for '$query': ${e.message}")
            emptyList()
        }

        if (candidates.isEmpty()) return@withContext null

        val best = candidates
            .map { candidate -> candidate to scoreCandidate(track, candidate) }
            .maxByOrNull { it.second }
            ?.first ?: candidates.first()

        // Preserve Spotify's crisp album cover and clean metadata if YouTube's thumbnail is missing
        val playable = best.copy(
            title = track.title,
            artist = track.artist,
            thumbnailUrl = track.thumbnailUrl.ifBlank { best.thumbnailUrl },
            durationMs = if (best.durationMs > 0L) best.durationMs else track.durationMs
        )

        resolvedCache[track.id] = playable
        ytToSpotifyId[playable.id] = track.id.removePrefix("spotify_").removePrefix("spotify:track:")
        Log.d(TAG, "Matched '${track.title}' -> YT ID '${playable.id}'")
        playable
    }

    /**
     * Scores a YouTube candidate against the target Spotify track (higher = better match).
     */
    private fun scoreCandidate(target: Track, candidate: Track): Int {
        var score = 0
        val targetTitleLower = target.title.lowercase()
        val candTitleLower = candidate.title.lowercase()
        val targetArtistLower = target.artist.substringBefore(",").trim().lowercase()
        val candArtistLower = candidate.artist.lowercase()

        // 1. Title similarity
        val cleanTarget = normalizeTitle(targetTitleLower)
        val cleanCand = normalizeTitle(candTitleLower)
        when {
            cleanCand == cleanTarget -> score += 50
            cleanCand.contains(cleanTarget) || cleanTarget.contains(cleanCand) -> score += 30
        }

        // 2. Artist match
        if (targetArtistLower.isNotBlank() &&
            (candArtistLower.contains(targetArtistLower) || candTitleLower.contains(targetArtistLower))
        ) {
            score += 35
        }

        // 3. Duration accuracy (critical when Spotify durationMs is available)
        if (target.durationMs > 0L && candidate.durationMs > 0L) {
            val diffSec = abs(target.durationMs - candidate.durationMs) / 1000L
            score += when {
                diffSec <= 2 -> 45   // Exact audio match
                diffSec <= 5 -> 30   // Minor intro/outro variance
                diffSec <= 12 -> 10  // Acceptable
                diffSec > 30 -> -60  // Likely music video skit, extended mix, or wrong track
                else -> -20
            }
        }

        // 4. Penalize unofficial edits (slowed/reverb/cover/live) unless requested by Spotify title
        for (tag in UNWANTED_TAGS) {
            if (candTitleLower.contains(tag) && !targetTitleLower.contains(tag)) {
                score -= 35
            }
        }

        return score
    }

    private fun normalizeTitle(raw: String): String {
        return raw
            .replace(Regex("""\((feat\.|ft\.|with).*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\[(feat\.|ft\.|with).*?]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s+(remastered|single version|album version).*""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    fun getResolvedTrack(spotifyId: String): Track? = resolvedCache[spotifyId]

    fun getSpotifyIdForYouTubeId(ytTrackId: String): String? = ytToSpotifyId[ytTrackId]

    fun invalidate(spotifyId: String) {
        resolvedCache.remove(spotifyId)
    }

    fun clearCache() {
        resolvedCache.clear()
        ytToSpotifyId.clear()
    }
}
