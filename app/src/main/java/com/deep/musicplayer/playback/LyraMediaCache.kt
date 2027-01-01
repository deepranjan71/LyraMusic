package com.deep.musicplayer.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.DownloadManager
import java.io.File
import java.util.TreeSet
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
private class ResizableLruCacheEvictor(initialMaxBytes: Long) : CacheEvictor {
    private val lock = Any()
    private val leastRecentlyUsed = TreeSet<CacheSpan> { lhs, rhs ->
        val delta = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
        if (delta == 0L) lhs.compareTo(rhs) else if (delta < 0L) -1 else 1
    }
    private var currentSize = 0L
    @Volatile private var maxBytes = initialMaxBytes
    @Volatile private var cacheRef: Cache? = null

    override fun requiresCacheSpanTouches(): Boolean = true
    override fun onCacheInitialized() {}

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        cacheRef = cache
        if (length != C.LENGTH_UNSET.toLong()) {
            evictCache(cache, length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        cacheRef = cache
        synchronized(lock) {
            leastRecentlyUsed.add(span)
            currentSize += span.length
        }
        evictCache(cache, 0L)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        synchronized(lock) {
            if (leastRecentlyUsed.remove(span)) {
                currentSize -= span.length
            }
        }
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun updateMaxBytes(newMaxBytes: Long) {
        maxBytes = newMaxBytes
        cacheRef?.let { evictCache(it, 0L) }
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        var lastAttempted: CacheSpan? = null
        while (true) {
            // Release our lock before calling cache.removeSpan to avoid lock inversion with SimpleCache.
            val victim = synchronized(lock) {
                if (currentSize + requiredSpace <= maxBytes || leastRecentlyUsed.isEmpty()) {
                    null
                } else {
                    leastRecentlyUsed.first()
                }
            } ?: break
            if (victim === lastAttempted) break
            lastAttempted = victim
            runCatching { cache.removeSpan(victim) }
        }
    }
}

@UnstableApi
object LyraMediaCache {
    @Volatile private var dbProvider: StandaloneDatabaseProvider? = null
    @Volatile private var streamCache: SimpleCache? = null
    @Volatile private var streamEvictor: ResizableLruCacheEvictor? = null
    @Volatile private var downloadCache: SimpleCache? = null
    @Volatile private var downloadManager: DownloadManager? = null

    private fun database(context: Context): StandaloneDatabaseProvider {
        return dbProvider ?: synchronized(this) {
            dbProvider ?: StandaloneDatabaseProvider(context.applicationContext).also { dbProvider = it }
        }
    }

    /** Temporary streaming cache with configurable LRU limit (512 MB – 4 GB). */
    fun getStreamCache(context: Context, maxSizeMb: Int): SimpleCache {
        val capBytes = maxSizeMb.coerceIn(256, 8192).toLong() * 1024L * 1024L
        streamCache?.let { existing ->
            streamEvictor?.updateMaxBytes(capBytes)
            return existing
        }
        return synchronized(this) {
            val dir = File(context.cacheDir, "lyra_stream_cache").apply { mkdirs() }
            streamCache?.also {
                streamEvictor?.updateMaxBytes(capBytes)
            } ?: run {
                val evictor = ResizableLruCacheEvictor(capBytes)
                streamEvictor = evictor
                SimpleCache(dir, evictor, database(context)).also { streamCache = it }
            }
        }
    }

    fun updateStreamCacheLimitMb(maxSizeMb: Int) {
        val capBytes = maxSizeMb.coerceIn(256, 8192).toLong() * 1024L * 1024L
        streamEvictor?.updateMaxBytes(capBytes)
    }

    /** Permanent offline downloads cache — NoOpCacheEvictor prevents auto-deletion. */
    fun getDownloadCache(context: Context): SimpleCache {
        return downloadCache ?: synchronized(this) {
            val base = context.getExternalFilesDir(null) ?: context.filesDir
            val dir = File(base, "lyra_offline_downloads").apply { mkdirs() }
            downloadCache ?: SimpleCache(
                dir,
                NoOpCacheEvictor(),
                database(context),
            ).also { downloadCache = it }
        }
    }

    /**
     * Read chain: Permanent Downloads -> LRU Streaming Cache -> Upstream HTTP.
     * Downloaded tracks play instantly offline with zero network calls.
     */
    fun buildPlaybackDataSourceFactory(
        context: Context,
        upstreamHttpFactory: DataSource.Factory,
        streamCacheLimitMb: Int,
        cacheKeyFactory: CacheKeyFactory = CacheKeyFactory.DEFAULT,
    ): DataSource.Factory {
        val streamReadWrite = CacheDataSource.Factory()
            .setCache(getStreamCache(context, streamCacheLimitMb))
            .setUpstreamDataSourceFactory(upstreamHttpFactory)
            .setCacheKeyFactory(cacheKeyFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        return CacheDataSource.Factory()
            .setCache(getDownloadCache(context))
            .setUpstreamDataSourceFactory(streamReadWrite)
            .setCacheKeyFactory(cacheKeyFactory)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun getDownloadManager(
        context: Context,
        upstreamHttpFactory: DataSource.Factory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true),
    ): DownloadManager {
        return downloadManager ?: synchronized(this) {
            downloadManager ?: DownloadManager(
                context.applicationContext,
                database(context),
                getDownloadCache(context),
                upstreamHttpFactory,
                Executors.newFixedThreadPool(3),
            ).apply {
                maxParallelDownloads = 3
            }.also { downloadManager = it }
        }
    }

    fun clearStreamCacheBytes(context: Context, maxSizeMb: Int): Long {
        val cache = getStreamCache(context, maxSizeMb)
        val keys = cache.keys.toList()
        var freed = cache.cacheSpace
        keys.forEach { runCatching { cache.removeResource(it) } }
        freed -= cache.cacheSpace
        return freed.coerceAtLeast(0L)
    }
}
