package com.deep.musicplayer.ui.player

import android.util.Log
import com.deep.musicplayer.ResolvedStream
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

object VideoStreamResolver {
    private const val TAG = "VideoStreamResolver"

    fun streams(videoId: String, maxHeight: Int = 720): Flow<ResolvedStream> = flow {
        val clients = listOf("ANDROID_VR", "IOS", "TVHTML5_SIMPLY_EMBEDDED_PLAYER", "WEB")
        val emittedUrls = HashSet<String>()
        for (client in clients) {
            try {
                val candidates = InnerTubeEngine.resolveVideoStreamCandidates(
                    videoId = videoId,
                    clientName = client,
                    maxHeight = maxHeight,
                )
                for (stream in candidates) {
                    if (stream.url.isNotBlank() && emittedUrls.add(stream.url)) {
                        emit(stream)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.d(TAG, "Client $client failed for video $videoId: ${e.message}")
            }
        }
    }
}
