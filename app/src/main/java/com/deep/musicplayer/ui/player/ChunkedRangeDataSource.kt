package com.deep.musicplayer.ui.player

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import kotlinx.coroutines.runBlocking
import java.io.IOException
import kotlin.math.min

data class RefreshedVideoStream(
    val url: String,
    val headers: Map<String, String> = emptyMap()
)

@UnstableApi
class ChunkedRangeDataSource(
    private val upstream: HttpDataSource,
    private val chunkSize: Long = DEFAULT_CHUNK_SIZE_BYTES,
    private val onRefreshStream: (suspend (String) -> RefreshedVideoStream?)? = null
) : DataSource {

    companion object {
        const val TAG = "ChunkedRangeDataSource"
        const val DEFAULT_CHUNK_SIZE_BYTES = 2L * 1024L * 1024L // 2 MB for video (avoids ~80 req/min throttling)
        private const val MAX_REFRESH_ATTEMPTS = 2
    }

    private var dataSpec: DataSpec? = null
    private var activeUrl: String = ""
    private var activeHeaders: Map<String, String> = emptyMap()
    private var bytesRemaining: Long = 0
    private var currentChunkRemaining: Long = 0
    private var opened = false
    private var bytesTransferred: Long = 0
    private var refreshAttempts = 0
    private var bytesSinceRefresh = 0L
    @Volatile private var closed = false

    @UnstableApi
    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        this.activeUrl = dataSpec.uri.toString()
        this.activeHeaders = dataSpec.httpRequestHeaders
        bytesRemaining = dataSpec.length
        bytesTransferred = 0
        refreshAttempts = 0
        bytesSinceRefresh = 0L
        closed = false

        if (activeUrl.contains(".m3u8", ignoreCase = true)) {
            opened = true
            val len = upstream.open(dataSpec)
            currentChunkRemaining = len
            return len
        }

        return openNextChunk(dataSpec)
    }

    private fun parseTotalLengthFromContentRange(headers: Map<String, List<String>>): Long? {
        val value = headers.entries
            .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value
            ?.firstOrNull()
            ?: return null
        val totalStr = value.substringAfterLast('/', "").trim()
        return totalStr.takeIf { it != "*" }?.toLongOrNull()?.takeIf { it > 0L }
    }

    private fun openNextChunk(originalSpec: DataSpec): Long {
        while (true) {
            if (closed) throw IOException("DataSource closed")
            val position = originalSpec.position + bytesTransferred
            val length = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
                C.LENGTH_UNSET.toLong()
            } else {
                bytesRemaining
            }

            val chunkLength = if (length == C.LENGTH_UNSET.toLong()) {
                chunkSize
            } else {
                min(chunkSize, length)
            }

            var chunkSpec = originalSpec.buildUpon()
                .setUri(Uri.parse(activeUrl))
                .setPosition(position)
                .setLength(chunkLength)

            if (activeHeaders.isNotEmpty()) {
                chunkSpec.setHttpRequestHeaders(activeHeaders)
            }
            val spec = chunkSpec.build()

            try {
                val openedLength = upstream.open(spec)
                if (openedLength == 0L) {
                    closeCurrentChunk()
                    currentChunkRemaining = 0L
                    bytesRemaining = 0L
                    return 0L
                }
                currentChunkRemaining = openedLength
                opened = true
                if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
                    val headers = upstream.responseHeaders
                    val hasContentRange = headers.keys.any { it.equals("Content-Range", ignoreCase = true) }
                    val total = parseTotalLengthFromContentRange(headers)
                    if (total != null) {
                        if (total <= position) {
                            closeCurrentChunk()
                            currentChunkRemaining = 0L
                            bytesRemaining = 0L
                            return 0L
                        }
                        bytesRemaining = total - position
                        return bytesRemaining
                    }
                    if (!hasContentRange && openedLength != C.LENGTH_UNSET.toLong()) {
                        bytesRemaining = openedLength
                        return openedLength
                    }
                    return C.LENGTH_UNSET.toLong()
                }
                return bytesRemaining
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode == 416 && bytesTransferred > 0L) {
                    closeCurrentChunk()
                    currentChunkRemaining = 0L
                    bytesRemaining = 0L
                    return 0L
                }
                if (e.responseCode == 403 || e.responseCode == 410 || e.responseCode == 400) {
                    val code = e.responseCode
                    val msg = e.message
                    val headersCopy = e.headerFields
                    closeCurrentChunk()

                    val currentItag = runCatching { Uri.parse(activeUrl).getQueryParameter("itag") }.getOrNull()

                    if (!closed && refreshAttempts < MAX_REFRESH_ATTEMPTS && onRefreshStream != null) {
                        refreshAttempts++
                        Log.w(TAG, "Chunk HTTP $code at byte $position (itag=$currentItag) — refreshing (attempt $refreshAttempts)")
                        val refreshed = runCatching { runBlocking { onRefreshStream(activeUrl) } }.getOrNull()
                        if (closed) throw IOException("DataSource closed")
                        val refreshedItag = refreshed?.url?.let { runCatching { Uri.parse(it).getQueryParameter("itag") }.getOrNull() }

                        // Only swap in-place if the byte layout (itag) matches; otherwise let ExoPlayer switch candidate cleanly
                        val sameFormat = currentItag.isNullOrBlank() || refreshedItag == currentItag
                        if (refreshed != null && refreshed.url.isNotBlank() && sameFormat) {
                            activeUrl = refreshed.url
                            if (refreshed.headers.isNotEmpty()) {
                                activeHeaders = refreshed.headers
                            }
                            bytesSinceRefresh = 0L
                            continue
                        }
                    }

                    throw HttpDataSource.InvalidResponseCodeException(
                        code,
                        msg,
                        null,
                        headersCopy,
                        spec,
                        Util.EMPTY_BYTE_ARRAY,
                    )
                }
                throw e
            } catch (e: Exception) {
                throw e
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (closed) return C.RESULT_END_OF_INPUT

        if (activeUrl.contains(".m3u8", ignoreCase = true)) {
            return upstream.read(buffer, offset, length)
        }

        if (currentChunkRemaining == 0L) {
            closeCurrentChunk()
            if (bytesRemaining != C.LENGTH_UNSET.toLong() && bytesRemaining <= 0) {
                return C.RESULT_END_OF_INPUT
            }
            val spec = dataSpec ?: return C.RESULT_END_OF_INPUT
            if (openNextChunk(spec) == 0L) {
                return C.RESULT_END_OF_INPUT
            }
        }

        val bytesToRead = if (currentChunkRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            min(length.toLong(), currentChunkRemaining).toInt()
        }
        val bytesRead = upstream.read(buffer, offset, bytesToRead)
        if (bytesRead == C.RESULT_END_OF_INPUT) {
            if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
                return C.RESULT_END_OF_INPUT
            }
            throw IOException("Unexpected end of input")
        }

        if (currentChunkRemaining != C.LENGTH_UNSET.toLong()) {
            currentChunkRemaining -= bytesRead
        }
        bytesTransferred += bytesRead
        bytesSinceRefresh += bytesRead
        if (refreshAttempts > 0 && bytesSinceRefresh >= 512L * 1024L) {
            refreshAttempts = 0
        }

        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead
        }

        return bytesRead
    }

    private fun closeCurrentChunk() {
        if (opened) {
            runCatching { upstream.close() }
            opened = false
        }
    }

    override fun getUri(): Uri? = if (activeUrl.isNotBlank()) Uri.parse(activeUrl) else upstream.uri

    override fun close() {
        closed = true
        closeCurrentChunk()
    }
}
