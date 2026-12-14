package com.deep.musicplayer.data.innertube

import android.content.Context
import android.util.Log
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaylistManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

object YouTubeAccountSync {
    private const val TAG = "YouTubeAccountSync"

    suspend fun syncAccountData(context: Context): Int = withContext(Dispatchers.IO) {
        if (!InnerTubeCookieManager.isLoggedIn) return@withContext 0
        var totalSynced = 0
        try {
            Log.d(TAG, "Starting YouTube Music Account Sync...")

            // 0. Fetch real account user name
            val realName = InnerTubeEngine.fetchAccountName()
            if (!realName.isNullOrBlank() && realName != "null") {
                withContext(Dispatchers.Main) {
                    InnerTubeCookieManager.saveSession(context, InnerTubeCookieManager.cookieString.orEmpty(), realName)
                }
            }

            // 1. Fetch user Liked Songs
            val liked = InnerTubeEngine.fetchUserLikedSongs()
            if (liked.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    LikedSongsManager.syncFromYouTube(liked)
                }
                totalSynced += liked.size
                Log.d(TAG, "Synced ${liked.size} Liked Songs from YouTube Music!")
            }

            // 2. Fetch user Playlists and populate tracks for accurate song count
            val userPlaylists = InnerTubeEngine.fetchUserPlaylists()
            if (userPlaylists.isNotEmpty()) {
                val gate = Semaphore(4)
                val populatedPlaylists = coroutineScope {
                    userPlaylists.map { alb ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                val tracks = InnerTubeEngine.getPlaylistTracks(alb.id)
                                alb.copy(
                                    tracks = tracks,
                                    coverUrl = alb.coverUrl.ifBlank { tracks.firstOrNull()?.thumbnailUrl.orEmpty() },
                                    year = if (tracks.isNotEmpty()) "${tracks.size} songs" else "Playlist"
                                )
                            }
                        }
                    }.awaitAll()
                }
                withContext(Dispatchers.Main) {
                    PlaylistManager.syncFromYouTube(populatedPlaylists)
                }
                totalSynced += populatedPlaylists.size
                Log.d(TAG, "Synced ${populatedPlaylists.size} Playlists from YouTube Music!")
            }

            // 3. Refresh Home Cache so home page and library display new playlists/tracks
            HomeCache.refresh()
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing YouTube Music account data: ${e.message}", e)
        }
        return@withContext totalSynced
    }
}
