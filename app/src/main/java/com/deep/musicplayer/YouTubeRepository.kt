package com.deep.musicplayer

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.TimeUnit

object YouTubeRepository {
    private const val TAG = "YouTubeRepository"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private var isInitialized = false

    fun init() {
        if (isInitialized) return
        try {
            NewPipe.init(object : Downloader() {
                override fun execute(request: Request): Response {
                    val builder = okhttp3.Request.Builder().url(request.url())
                    request.headers().forEach { (key, values) ->
                        values.forEach { valStr -> builder.addHeader(key, valStr) }
                    }
                    val resp = client.newCall(builder.build()).execute()
                    val bodyString = resp.body?.string().orEmpty()
                    val headerMap = mutableMapOf<String, List<String>>()
                    resp.headers.names().forEach { name ->
                        headerMap[name] = resp.headers.values(name)
                    }
                    return Response(resp.code, resp.message, headerMap, bodyString, request.url())
                }
            })
            isInitialized = true
        } catch (e: Exception) {
            Log.e(TAG, "NewPipe init failed: ${e.message}")
        }
    }

    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        init()
        if (query.isBlank()) return@withContext emptyList()
        val tracks = mutableListOf<Track>()
        try {
            val service = ServiceList.YouTube
            val extractor: SearchExtractor = service.getSearchExtractor(query)
            extractor.fetchPage()

            val items = extractor.initialPage.items
            for (item in items) {
                if (item is StreamInfoItem) {
                    val rawUrl = item.url.orEmpty()
                    val id = "yt_" + rawUrl.substringAfter("v=").substringBefore("&")
                    val title = item.name.orEmpty()
                    val artist = item.uploaderName.orEmpty()
                    val thumb = item.thumbnails?.firstOrNull()?.url.orEmpty()
                    val duration = item.duration * 1000L
                    if (title.isNotBlank() && id.isNotBlank() && id != "yt_") {
                        tracks.add(Track(id, title, artist.ifBlank { "YouTube Music" }, thumb, duration))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "YouTube search error: ${e.message}")
        }
        tracks
    }

    suspend fun resolveStream(videoId: String): String? = withContext(Dispatchers.IO) {
        init()
        val cleanId = videoId.removePrefix("yt_")
        val videoUrl = "https://www.youtube.com/watch?v=$cleanId"
        try {
            val service = ServiceList.YouTube
            val extractor: StreamExtractor = service.getStreamExtractor(videoUrl)
            extractor.fetchPage()

            val audioStreams: List<AudioStream> = extractor.audioStreams
            if (!audioStreams.isNullOrEmpty()) {
                val sorted = audioStreams.sortedByDescending { it.averageBitrate }
                return@withContext sorted.firstOrNull()?.content
            }
        } catch (e: Exception) {
            Log.e(TAG, "YouTube resolveStream error: ${e.message}")
        }
        null
    }

    suspend fun searchAndResolve(query: String): String? = withContext(Dispatchers.IO) {
        val searchResults = search(query)
        val firstTrack = searchResults.firstOrNull() ?: return@withContext null
        resolveStream(firstTrack.id)
    }
}