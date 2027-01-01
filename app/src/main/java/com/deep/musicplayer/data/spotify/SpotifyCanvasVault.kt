package com.deep.musicplayer.data.spotify

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.Playlist
import com.deep.musicplayer.RecentlyPlayedManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.data.innertube.HomeCache
import com.deep.musicplayer.ui.player.CanvasMetadataSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private data class CanvasBatchTarget(
    val spotifyId: String,
    val originalTrackId: String,
    val title: String,
    val artist: String,
)

object SpotifyCanvasVault {
    private const val TAG = "SpotifyCanvasVault"
    private const val CACHE_FILE_NAME = "spotify_canvas_vault_v2.json"
    private const val BATCH_SIZE = 20
    // Songlink free tier is ~10 req/min; cap bulk sync to 8 per tap so live playback stays unthrottled
    private const val MAX_SONGLINK_PER_SYNC = 8

    private val SPOTIFY_ID_REGEX = Regex("^[A-Za-z0-9]{22}$")
    private val YT_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val SPCLIENT_ENDPOINTS = listOf(
        "https://spclient.wg.spotify.com/canvaz-cache/v0/canvases",
        "https://gew4-spclient.spotify.com/canvaz-cache/v0/canvases",
    )

    // Clean client with no Spotify cookies/headers for Songlink lookups
    private val songlinkClient = SpotifyAuthManager.sharedClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    var isSyncingCanvases by mutableStateOf(false)
        private set
    var cachedCanvasCount by mutableIntStateOf(0)
        private set
    var lastCanvasSyncStatus by mutableStateOf("")
        private set

    private val bySpotifyId = ConcurrentHashMap<String, String>()
    private val byTrackId = ConcurrentHashMap<String, String>()
    private val byMetaKey = ConcurrentHashMap<String, String>()
    private val ytToSpotifyId = ConcurrentHashMap<String, String>()

    private val checkedMissIds = ConcurrentHashMap.newKeySet<String>()
    private val songlinkMissIds = ConcurrentHashMap.newKeySet<String>()
    private val syncMutex = Mutex()
    private val initLock = Any()
    private val diskLock = Any()
    private var cacheFile: File? = null
    @Volatile private var initialized = false
    @Volatile private var songlinkCooldownUntilMs = 0L

    fun init(context: Context) {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            cacheFile = File(context.applicationContext.filesDir, CACHE_FILE_NAME)
            loadFromDisk()
            initialized = true
        }
    }

    private suspend fun setSyncUiState(
        syncing: Boolean? = null,
        count: Int? = null,
        status: String? = null,
    ) = withContext(Dispatchers.Main.immediate) {
        if (syncing != null) isSyncingCanvases = syncing
        if (count != null) cachedCanvasCount = count
        if (status != null) lastCanvasSyncStatus = status
    }

    /** Instant 0ms lookup by original trackId, Spotify ID, or sanitized metadata. */
    fun lookupCached(trackId: String, title: String, artist: String): String? {
        if (trackId.isNotBlank()) {
            byTrackId[trackId]?.let { return it }
        }
        extractSpotifyId(trackId)?.let { spId ->
            bySpotifyId[spId]?.let { return it }
        }
        val key = metaKey(title, artist)
        if (key.isNotBlank()) {
            byMetaKey[key]?.let { return it }
        }
        return null
    }

    /**
     * Zero-429 playlist prefetcher: call whenever any Spotify playlist or album opens.
     * Sends all `spotify_<id>` tracks directly to spclient in 1-2 Protobuf batches.
     */
    suspend fun prefetchTracks(context: Context, tracks: List<Track>) = withContext(Dispatchers.IO) {
        init(context)
        if (!SpotifyAuthManager.isLoggedIn || tracks.isEmpty()) return@withContext

        val targets = tracks.mapNotNull { t ->
            val spId = extractSpotifyId(t.id)
                ?: SpotifyTrackMatcher.getSpotifyIdForYouTubeId(t.id)
                ?: ytToSpotifyId[t.id]?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            if (bySpotifyId.containsKey(spId) || checkedMissIds.contains(spId)) return@mapNotNull null
            CanvasBatchTarget(spId, t.id, t.title, t.artist)
        }.distinctBy { it.spotifyId }

        if (targets.isEmpty()) return@withContext

        val token = SpotifyAuthManager.getValidAccessToken() ?: return@withContext
        val (found, _, _) = runBatchFetch(targets, token, updateStatus = false)
        if (found > 0) {
            saveToDisk()
            setSyncUiState(count = bySpotifyId.size)
            Log.i(TAG, "Prefetched +$found canvases from opened playlist (${bySpotifyId.size} total)")
        }
    }

    /**
     * Batch-syncs all direct Spotify IDs via spclient (zero /v1/ calls, zero 429)
     * plus up to 8 unmatched YouTube tracks via Songlink per tap.
     */
    suspend fun syncAllLibraryCanvases(
        context: Context,
        playlists: List<Playlist>,
        likedTracks: List<Track>,
        recentTracks: List<Track> = RecentlyPlayedManager.recentlyPlayedTracks.toList(),
        forceRescan: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        init(context)
        if (!SpotifyAuthManager.isLoggedIn) return@withContext

        syncMutex.withLock {
            if (forceRescan) {
                checkedMissIds.clear()
                songlinkMissIds.clear()
                ytToSpotifyId.entries.removeIf { it.value.isBlank() }
            }

            val token = SpotifyAuthManager.getValidAccessToken()
            if (token.isNullOrBlank()) {
                setSyncUiState(status = "No valid Spotify token")
                return@withLock
            }

            setSyncUiState(syncing = true)
            var newlyFound = 0
            var totalChecked = 0
            var lastHttpNote = "OK"

            try {
                val allTracks = linkedMapOf<String, Track>()
                fun addAll(list: List<Track>) {
                    for (t in list) {
                        val key = t.id.ifBlank { "${t.title}|${t.artist}" }
                        if (key.isNotBlank()) allTracks.putIfAbsent(key, t)
                    }
                }
                addAll(recentTracks)
                addAll(likedTracks)
                playlists.forEach { addAll(it.tracks) }
                addAll(HomeCache.speedDialTracks)

                val directTargets = linkedMapOf<String, CanvasBatchTarget>()
                val unmatchedYtTracks = mutableListOf<Track>()

                for (t in allTracks.values) {
                    if (lookupCached(t.id, t.title, t.artist) != null) continue

                    val knownSpId = extractSpotifyId(t.id)
                        ?: SpotifyTrackMatcher.getSpotifyIdForYouTubeId(t.id)
                        ?: ytToSpotifyId[t.id]?.takeIf { it.isNotBlank() }

                    if (knownSpId != null) {
                        if (!checkedMissIds.contains(knownSpId)) {
                            directTargets.putIfAbsent(
                                knownSpId,
                                CanvasBatchTarget(knownSpId, t.id, t.title, t.artist)
                            )
                        }
                    } else if (extractYouTubeId(t.id) != null && !songlinkMissIds.contains(t.id)) {
                        unmatchedYtTracks.add(t)
                    }
                }

                // Phase 1: Batch-fetch all known Spotify IDs straight from spclient (never hits /v1/ 429)
                if (directTargets.isNotEmpty()) {
                    val (found, checked, status) = runBatchFetch(directTargets.values.toList(), token)
                    newlyFound += found
                    totalChecked += checked
                    lastHttpNote = status
                    if (status == "HTTP 401" || status == "HTTP 403") {
                        setSyncUiState(status = "spclient rejected ($status)")
                        return@withLock
                    }
                }

                // Phase 2: Map up to 8 recent/liked yt_ tracks via Songlink (zero Spotify /v1/ calls)
                val ytBatchTargets = linkedMapOf<String, CanvasBatchTarget>()
                val toMatch = unmatchedYtTracks.take(MAX_SONGLINK_PER_SYNC)
                var matchedCount = 0
                var songlinkThrottled = false

                for ((idx, t) in toMatch.withIndex()) {
                    if (System.currentTimeMillis() < songlinkCooldownUntilMs) {
                        songlinkThrottled = true
                        break
                    }
                    setSyncUiState(status = "Matching songs (${idx + 1}/${toMatch.size})...")
                    val (spId, code) = resolveSpotifyIdViaSonglink(t.id)
                    if (code == 429) {
                        songlinkThrottled = true
                        songlinkCooldownUntilMs = System.currentTimeMillis() + 60_000L
                        break
                    }
                    if (spId != null) {
                        ytToSpotifyId[t.id] = spId
                        matchedCount++
                        if (!bySpotifyId.containsKey(spId) && !checkedMissIds.contains(spId)) {
                            ytBatchTargets.putIfAbsent(
                                spId,
                                CanvasBatchTarget(spId, t.id, t.title, t.artist)
                            )
                        }
                    } else if (code == 200 || code == 404) {
                        songlinkMissIds.add(t.id)
                    }
                    if (idx < toMatch.lastIndex) delay(450L)
                }

                if (ytBatchTargets.isNotEmpty()) {
                    val (found, checked, status) = runBatchFetch(ytBatchTargets.values.toList(), token)
                    newlyFound += found
                    totalChecked += checked
                    if (status != "OK") lastHttpNote = status
                }

                saveToDisk()
                val totalCached = bySpotifyId.size
                val remaining = (unmatchedYtTracks.size - toMatch.size).coerceAtLeast(0)
                val summary = when {
                    lastHttpNote != "OK" -> "$totalCached synced • $lastHttpNote"
                    songlinkThrottled -> "$totalCached synced ($matchedCount matched, live playback active)"
                    remaining > 0 -> "$totalCached synced (+$newlyFound new) • tap again or play any song"
                    else -> "$totalCached canvases synced ($totalChecked checked)"
                }
                setSyncUiState(count = totalCached, status = summary)
                Log.i(TAG, "Canvas sync done: +$newlyFound new, $totalCached total, ytMatched=$matchedCount/$totalChecked")
            } finally {
                setSyncUiState(syncing = false)
            }
        }
    }

    /**
     * Live on-demand Canvas lookup when playing ANY song (Spotify or YouTube).
     * Uses Vault -> direct ID -> Songlink (by YouTube videoId) -> spclient Protobuf.
     * Zero calls to rate-limited `api.spotify.com/v1/search`.
     */
    suspend fun fetchForTrack(
        trackId: String,
        title: String,
        artist: String,
    ): Pair<String?, String> = withContext(Dispatchers.IO) {
        lookupCached(trackId, title, artist)?.let { return@withContext it to "Sp:Vault" }
        if (!SpotifyAuthManager.isLoggedIn) return@withContext null to "Sp:loggedOut"

        val token = SpotifyAuthManager.getValidAccessToken()
            ?: return@withContext null to "Sp:noToken"

        var spId = extractSpotifyId(trackId)
            ?: SpotifyTrackMatcher.getSpotifyIdForYouTubeId(trackId)
            ?: ytToSpotifyId[trackId]?.takeIf { it.isNotBlank() }

        if (spId == null && extractYouTubeId(trackId) != null && !songlinkMissIds.contains(trackId)) {
            if (System.currentTimeMillis() < songlinkCooldownUntilMs) {
                return@withContext null to "Sp:cooldown"
            }
            val (resolvedId, code) = resolveSpotifyIdViaSonglink(trackId)
            if (code == 429) {
                songlinkCooldownUntilMs = System.currentTimeMillis() + 60_000L
                return@withContext null to "Sp:sl429"
            }
            if (resolvedId != null) {
                spId = resolvedId
                ytToSpotifyId[trackId] = resolvedId
            } else if (code == 200 || code == 404) {
                songlinkMissIds.add(trackId)
            }
        }

        if (spId.isNullOrBlank()) {
            return@withContext null to "Sp:noMatch"
        }

        var (foundMap, statusNote) = fetchBatchFromSpClient(listOf(spId), token)
        if (statusNote == "HTTP 401") {
            SpotifyAuthManager.invalidateAccessToken()
            val freshToken = SpotifyAuthManager.getValidAccessToken()
            if (!freshToken.isNullOrBlank()) {
                val retry = fetchBatchFromSpClient(listOf(spId), freshToken)
                foundMap = retry.first
                statusNote = retry.second
            }
        }
        val matchedUrl = foundMap[spId]

        if (!matchedUrl.isNullOrBlank()) {
            recordCanvas(spId, trackId, title, artist, matchedUrl)
            setSyncUiState(count = bySpotifyId.size)
            saveToDisk()
            return@withContext matchedUrl to "Sp:Live"
        }

        if (statusNote == "OK") checkedMissIds.add(spId)
        null to if (statusNote == "OK") "Sp:noCanvas" else "Sp:$statusNote"
    }

    suspend fun verifyTokenForCanvas(): String = withContext(Dispatchers.IO) {
        val token = SpotifyAuthManager.getValidAccessToken() ?: return@withContext "No access token"
        val testId = "0VjIjW4GlUZAMYd2vXMi3b"
        val (map, status) = fetchBatchFromSpClient(listOf(testId), token)
        if (!map[testId].isNullOrBlank()) {
            "Canvas active ✓ (${bySpotifyId.size} cached)"
        } else {
            "Canvas check: $status"
        }
    }

    fun clearVault() {
        bySpotifyId.clear()
        byTrackId.clear()
        byMetaKey.clear()
        ytToSpotifyId.clear()
        checkedMissIds.clear()
        songlinkMissIds.clear()
        cachedCanvasCount = 0
        runCatching { cacheFile?.delete() }
    }

    // ---------------- Songlink (YouTube videoId -> Exact Spotify Track ID) ----------------

    private fun resolveSpotifyIdViaSonglink(trackId: String): Pair<String?, Int> {
        val ytId = extractYouTubeId(trackId) ?: return null to 400
        val url = "https://api.song.link/v1-alpha.1/links".toHttpUrl().newBuilder()
            .addQueryParameter("url", "https://music.youtube.com/watch?v=$ytId")
            .addQueryParameter("userCountry", SettingsManager.contentRegion.ifBlank { "US" })
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "LyraMusic/4.5")
            .build()

        return try {
            songlinkClient.newCall(req).execute().use { resp ->
                if (resp.code == 429) return null to 429
                if (!resp.isSuccessful) return null to resp.code

                val root = JSONObject(resp.body?.string().orEmpty())
                val spotifyLink = root.optJSONObject("linksByPlatform")?.optJSONObject("spotify")
                    ?: return null to 200

                val fromUrl = spotifyLink.optString("url")
                    .substringAfter("/track/", "")
                    .substringBefore("?")
                    .substringBefore("/")
                val fromEntity = spotifyLink.optString("entityUniqueId")
                    .removePrefix("SPOTIFY_SONG::")

                val id = when {
                    SPOTIFY_ID_REGEX.matches(fromUrl) -> fromUrl
                    SPOTIFY_ID_REGEX.matches(fromEntity) -> fromEntity
                    else -> null
                }
                id to 200
            }
        } catch (e: Exception) {
            Log.w(TAG, "Songlink lookup failed for $ytId: ${e.message}")
            null to 0
        }
    }

    // ---------------- spclient Protobuf Batch Client ----------------

    private suspend fun runBatchFetch(
        targets: List<CanvasBatchTarget>,
        token: String,
        updateStatus: Boolean = true,
    ): Triple<Int, Int, String> {
        var foundCount = 0
        var checkedCount = 0
        var lastStatus = "OK"

        val chunks = targets.chunked(BATCH_SIZE)
        var activeToken = token
        for ((idx, chunk) in chunks.withIndex()) {
            if (updateStatus) setSyncUiState(status = "Fetching canvases (${idx + 1}/${chunks.size})...")
            var (foundMap, statusNote) = fetchBatchFromSpClient(
                spotifyIds = chunk.map { it.spotifyId },
                token = activeToken,
            )
            if (statusNote == "HTTP 401") {
                SpotifyAuthManager.invalidateAccessToken()
                val refreshed = SpotifyAuthManager.getValidAccessToken()
                if (!refreshed.isNullOrBlank()) {
                    activeToken = refreshed
                    val retry = fetchBatchFromSpClient(chunk.map { it.spotifyId }, activeToken)
                    foundMap = retry.first
                    statusNote = retry.second
                }
            }
            lastStatus = statusNote
            if (statusNote == "HTTP 401" || statusNote == "HTTP 403") {
                return Triple(foundCount, checkedCount, statusNote)
            }

            checkedCount += chunk.size
            for (target in chunk) {
                val url = foundMap[target.spotifyId]
                if (!url.isNullOrBlank()) {
                    recordCanvas(target.spotifyId, target.originalTrackId, target.title, target.artist, url)
                    foundCount++
                } else if (statusNote == "OK") {
                    checkedMissIds.add(target.spotifyId)
                }
            }
            if (idx < chunks.lastIndex) delay(200L)
        }
        return Triple(foundCount, checkedCount, lastStatus)
    }

    private fun recordCanvas(
        spotifyId: String,
        originalTrackId: String,
        title: String,
        artist: String,
        url: String,
    ) {
        bySpotifyId[spotifyId] = url
        if (originalTrackId.isNotBlank()) byTrackId[originalTrackId] = url
        val mk = metaKey(title, artist)
        if (mk.isNotBlank()) byMetaKey[mk] = url
    }

    private fun fetchBatchFromSpClient(
        spotifyIds: List<String>,
        token: String,
    ): Pair<Map<String, String>, String> {
        if (spotifyIds.isEmpty()) return emptyMap<String, String>() to "OK"

        val payload = encodeBatchEntityCanvazRequest(spotifyIds.map { "spotify:track:$it" })
        var lastStatus = "netErr"

        for (endpoint in SPCLIENT_ENDPOINTS) {
            try {
                val request = Request.Builder()
                    .url(endpoint)
                    .post(payload.toRequestBody("application/x-protobuf".toMediaType()))
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/protobuf")
                    .header("User-Agent", "Spotify/8.9.84 Android/34 (Pixel 8)")
                    .build()

                SpotifyAuthManager.sharedClient.newCall(request).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes() ?: ByteArray(0)
                        return decodeBatchEntityCanvazResponse(bytes) to "OK"
                    }
                    lastStatus = "HTTP ${resp.code}"
                    if (resp.code == 401 || resp.code == 403) {
                        return emptyMap<String, String>() to lastStatus
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "spclient $endpoint exception: ${e.message}")
                lastStatus = "netErr"
            }
        }
        return emptyMap<String, String>() to lastStatus
    }

    // ---------------- Zero-Dependency Protobuf Wire Codec ----------------

    private fun encodeBatchEntityCanvazRequest(trackUris: List<String>): ByteArray {
        val out = ByteArrayOutputStream()
        for (uri in trackUris) {
            val uriBytes = uri.toByteArray(Charsets.UTF_8)
            val entity = ByteArrayOutputStream().apply {
                write(0x0A)
                writeVarint(uriBytes.size)
                write(uriBytes)
            }.toByteArray()

            out.write(0x0A)
            out.writeVarint(entity.size)
            out.write(entity)
        }
        return out.toByteArray()
    }

    private fun decodeBatchEntityCanvazResponse(bytes: ByteArray): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var pos = 0
        val end = bytes.size

        while (pos < end) {
            val (tag, nextPos) = readVarint(bytes, pos, end) ?: break
            pos = nextPos
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()

            if (fieldNum == 1 && wireType == 2) {
                val (lenLong, bodyStart) = readVarint(bytes, pos, end) ?: break
                if (lenLong < 0L || lenLong > (end - bodyStart)) break
                val bodyEnd = (bodyStart + lenLong.toInt()).coerceAtMost(end)
                parseSingleCanvaz(bytes, bodyStart, bodyEnd)?.let { (spId, url) ->
                    result[spId] = url
                }
                pos = bodyEnd
            } else {
                pos = skipField(bytes, pos, end, wireType) ?: break
            }
        }
        return result
    }

    private fun parseSingleCanvaz(bytes: ByteArray, start: Int, end: Int): Pair<String, String>? {
        var pos = start
        var canvasUrl: String? = null
        var spotifyId: String? = null

        while (pos < end) {
            val (tag, nextPos) = readVarint(bytes, pos, end) ?: break
            pos = nextPos
            val fieldNum = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()

            if (wireType == 2) {
                val (lenLong, strStart) = readVarint(bytes, pos, end) ?: break
                if (lenLong < 0L || lenLong > (end - strStart)) break
                val strEnd = (strStart + lenLong.toInt()).coerceAtMost(end)
                val str = String(bytes, strStart, strEnd - strStart, Charsets.UTF_8)
                when {
                    (fieldNum == 2 || str.contains("canvaz.scdn.co")) &&
                        str.startsWith("https://") && str.contains(".mp4") -> canvasUrl = str
                    str.startsWith("spotify:track:") -> {
                        val id = str.removePrefix("spotify:track:")
                        if (SPOTIFY_ID_REGEX.matches(id)) spotifyId = id
                    }
                }
                pos = strEnd
            } else {
                pos = skipField(bytes, pos, end, wireType) ?: break
            }
        }
        return if (spotifyId != null && canvasUrl != null) spotifyId to canvasUrl else null
    }

    private fun readVarint(bytes: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
        var value = 0L
        var shift = 0
        var pos = start
        while (pos < end && shift < 64) {
            val b = bytes[pos++].toInt() and 0xFF
            value = value or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return value to pos
            shift += 7
        }
        return null
    }

    private fun skipField(bytes: ByteArray, pos: Int, end: Int, wireType: Int): Int? = when (wireType) {
        0 -> readVarint(bytes, pos, end)?.second
        1 -> (pos + 8).takeIf { it <= end }
        2 -> {
            val (len, next) = readVarint(bytes, pos, end) ?: return null
            (next + len.toInt()).takeIf { it <= end }
        }
        5 -> (pos + 4).takeIf { it <= end }
        else -> null
    }

    private fun ByteArrayOutputStream.writeVarint(value: Int) {
        var v = value
        while ((v and 0x7F.inv()) != 0) {
            write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        write(v and 0x7F)
    }

    // ---------------- Helpers & Disk Persistence ----------------

    private fun extractSpotifyId(raw: String): String? {
        val clean = raw.removePrefix("spotify_").removePrefix("spotify:track:")
        return clean.takeIf { SPOTIFY_ID_REGEX.matches(it) }
    }

    private fun extractYouTubeId(raw: String): String? {
        val clean = raw.removePrefix("yt_").removePrefix("ytid://")
        return clean.takeIf { YT_ID_REGEX.matches(it) && !raw.startsWith("spotify_") }
    }

    private fun metaKey(title: String, artist: String): String {
        val clean = CanvasMetadataSanitizer.sanitize(title, artist)
        val t = clean.title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        val a = clean.primaryArtist.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        return if (t.isBlank()) "" else "$t|$a"
    }

    private fun saveToDisk() {
        val target = cacheFile ?: return
        synchronized(diskLock) {
            runCatching {
                val root = JSONObject()
                fun mapToJson(m: Map<String, String>) = JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }
                root.put("byId", mapToJson(bySpotifyId))
                root.put("byTrackId", mapToJson(byTrackId))
                root.put("byMeta", mapToJson(byMetaKey))
                root.put("ytMap", mapToJson(ytToSpotifyId.filterValues { it.isNotBlank() }))

                val tmp = File(target.parentFile, "$CACHE_FILE_NAME.tmp")
                tmp.writeText(root.toString())
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
        }
    }

    private fun loadFromDisk() {
        val src = cacheFile?.takeIf { it.exists() } ?: return
        runCatching {
            val root = JSONObject(src.readText())
            fun loadMap(key: String, dest: ConcurrentHashMap<String, String>) {
                root.optJSONObject(key)?.let { obj ->
                    obj.keys().forEach { k -> dest[k] = obj.optString(k) }
                }
            }
            loadMap("byId", bySpotifyId)
            loadMap("byTrackId", byTrackId)
            loadMap("byMeta", byMetaKey)
            loadMap("ytMap", ytToSpotifyId)
            cachedCanvasCount = bySpotifyId.size
        }
    }
}
