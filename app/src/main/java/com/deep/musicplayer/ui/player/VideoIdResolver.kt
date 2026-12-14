package com.deep.musicplayer.ui.player

import android.util.Log
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoIdResolver {
    private const val TAG = "VideoIdResolver"

    /**
     * Resolves a track title and artist to an official music video ID.
     * If trackId is already a valid 11-char YouTube ID, returns it directly.
     * Otherwise searches InnerTube for the official music video.
     */
    suspend fun resolve(trackId: String, title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val cleanId = trackId.removePrefix("yt_").removePrefix("ytid://")
        if (cleanId.length == 11 && cleanId.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
            return@withContext cleanId
        }
        if (title.isBlank()) return@withContext null

        val query = "$title $artist official music video"
        try {
            val results = InnerTubeEngine.searchSongs(query)
            val first = results.firstOrNull()
            if (first != null && first.id.isNotBlank()) {
                return@withContext first.id.removePrefix("yt_")
            }
        } catch (e: Exception) {
            Log.w(TAG, "VideoIdResolver failed for '$query': ${e.message}")
        }
        null
    }
}
