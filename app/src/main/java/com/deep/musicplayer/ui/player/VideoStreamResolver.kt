package com.deep.musicplayer.ui.player

import android.util.Log
import com.deep.musicplayer.ResolvedStream
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

object VideoStreamResolver {
    private const val TAG = "VideoStreamResolver"

    fun streams(videoId: String, maxHeight: Int = 720): Flow<ResolvedStream> = flow {
        val clients = listOf("TVHTML5_SIMPLY_EMBEDDED_PLAYER", "ANDROID", "WEB", "IOS")
        for (client in clients) {
            try {
                val stream = InnerTubeEngine.resolveVideoStreamUrl(videoId, clientName = client)
                if (stream != null && stream.url.isNotBlank()) {
                    emit(stream)
                }
            } catch (e: Exception) {
                Log.d(TAG, "Client $client failed for video $videoId: ${e.message}")
            }
        }
    }
}
