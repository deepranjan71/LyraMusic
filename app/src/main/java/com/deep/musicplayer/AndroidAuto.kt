package com.deep.musicplayer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.core.graphics.PathParser
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaLibraryService.LibraryParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Android Auto (and any other MediaBrowser client: Google Assistant, Wear OS, Bluetooth
 * head units) sees the app through this class.
 *
 * It only builds the browse tree and resolves "play this" requests into a queue; the
 * actual playback is still done by [PlaybackService] / [QueueManager].
 *
 * Browse tree (Android Auto shows at most 4 root items, as bottom tabs)
 *   lyra:root
 *   ├─ For You              lyra:foryou     personalised mix, cached
 *   ├─ Recent               lyra:recent
 *   ├─ Liked                lyra:liked
 *   └─ Library              lyra:library
 *        ├─ Playlists       lyra:playlists  ->  lyra:playlist:<id>   (grid with covers)
 *        └─ Downloads       lyra:downloads
 *
 * Playable ids look like  lyra:track/<encoded context>/<encoded track id>.
 * Android Auto only sends a single media id when the user taps a song, so the
 * context (which list the song was in) is encoded in the id. That lets us rebuild
 * the whole list as the queue, so "next" continues through the list.
 *
 * All functions are meant to be called on the main thread (the managers expose Compose
 * state); only [search] hops to IO.
 */
@UnstableApi
object AndroidAutoLibrary {
    private const val TAG = "AndroidAuto"

    const val ROOT = "lyra:root"
    const val FOR_YOU = "lyra:foryou"
    const val LIBRARY = "lyra:library"
    const val RECENT_ROOT = "lyra:recent_root"
    const val RECENT = "lyra:recent"
    const val LIKED = "lyra:liked"
    const val DOWNLOADS = "lyra:downloads"
    const val PLAYLISTS = "lyra:playlists"
    const val EQUALIZER = "lyra:equalizer"
    const val EQ_TOGGLE = "lyra:eq_toggle"
    private const val EQ_PRESET_PREFIX = "lyra:eq_preset:"
    const val QUEUE = "lyra:queue"
    const val SEARCH = "lyra:search"
    private const val PLAYLIST_PREFIX = "lyra:playlist:"
    private const val TRACK_PREFIX = "lyra:track/"

    /** Android Auto shows long lists poorly; it also limits what can be sent over binder. */
    private const val MAX_BROWSE_ITEMS = 100
    private const val MAX_SEARCH_RESULTS = 25

    // Content style hints understood by Android Auto (documented MediaBrowser extras).
    private const val KEY_SEARCH_SUPPORTED = "android.media.browse.SEARCH_SUPPORTED"
    private const val KEY_STYLE_BROWSABLE = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
    private const val KEY_STYLE_PLAYABLE = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
    private const val STYLE_LIST = 1
    private const val STYLE_GRID = 2
    private const val STYLE_CATEGORY_LIST = 3

    private const val FOR_YOU_TTL_MS = 15 * 60 * 1000L
    private const val FOR_YOU_TIMEOUT_MS = 4_000L

    data class PlayRequest(val queue: List<Track>, val startIndex: Int, val title: String?)

    @Volatile private var forYouTracks: List<Track> = emptyList()
    @Volatile private var forYouLoadedAt = 0L

    @Volatile private var lastSearchQuery: String = ""
    @Volatile private var lastSearchResults: List<Track> = emptyList()

    // ---------------------------------------------------------------- roots

    fun rootParams(): LibraryParams = LibraryParams.Builder()
        .setExtras(Bundle().apply {
            putBoolean(KEY_SEARCH_SUPPORTED, true)
            putInt(KEY_STYLE_BROWSABLE, STYLE_LIST)
            putInt(KEY_STYLE_PLAYABLE, STYLE_LIST)
        })
        .build()

    fun rootItem(): MediaItem = folder(ROOT, "Lyra")

    /** Returned when the system asks for the "recent" root (resume where you left off). */
    fun recentRootItem(): MediaItem = folder(RECENT_ROOT, "Recent")

    // ------------------------------------------------------------- browsing

    /** Children of [parentId], or null if the id is unknown. Not paginated. */
    suspend fun children(parentId: String): List<MediaItem>? = when {
        parentId == ROOT -> rootChildren()
        parentId == LIBRARY -> libraryChildren()
        parentId == FOR_YOU -> loadForYou().take(MAX_BROWSE_ITEMS).map { trackItem(FOR_YOU, it) }
        parentId == RECENT_ROOT -> {
            val last = RecentlyPlayedManager.recentlyPlayedTracks.firstOrNull()
                ?: QueueManager.currentTrack
            listOfNotNull(last).map { trackItem(RECENT, it) }
        }
        parentId == PLAYLISTS -> PlaylistManager.playlists.value
            .filter { it.id.isNotBlank() && it.tracks.isNotEmpty() }
            .map { playlist ->
                folder(
                    id = PLAYLIST_PREFIX + playlist.id,
                    title = playlist.title.ifBlank { "Playlist" },
                    subtitle = countLabel(playlist.tracks.size),
                    type = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                    artwork = playlist.coverUrl.ifBlank { playlist.tracks.firstOrNull()?.thumbnailUrl },
                    icon = AutoIcons.Kind.PLAYLIST,
                    iconIsTile = true
                )
            }
        parentId == EQUALIZER -> equalizerChildren()
        isTrackFolder(parentId) -> tracksFor(parentId).take(MAX_BROWSE_ITEMS).map { trackItem(parentId, it) }
        else -> null
    }

    /** Single item lookup (Android Auto uses it to refresh now-playing / deep links). */
    fun item(mediaId: String): MediaItem? {
        parseTrackId(mediaId)?.let { (ctx, trackId) ->
            tracksFor(ctx).firstOrNull { it.id == trackId }?.let { return trackItem(ctx, it) }
        }
        when (mediaId) {
            ROOT -> return rootItem()
            RECENT_ROOT -> return recentRootItem()
        }
        if (mediaId == PLAYLISTS || mediaId == LIBRARY || isTrackFolder(mediaId)) {
            return (rootChildren() + libraryChildren()).firstOrNull { it.mediaId == mediaId }
                ?: folder(mediaId, titleFor(mediaId) ?: "Lyra")
        }
        // Raw track id (what the player reports as the current media id).
        QueueManager.currentQueue.firstOrNull { it.id == mediaId }?.let { return trackItem(QUEUE, it) }
        return null
    }

    fun searchResultItems(): List<MediaItem> =
        lastSearchResults.map { trackItem(SEARCH, it) }

    // --------------------------------------------------------------- search

    /** Searches and remembers the result so [searchResultItems] and play-by-id can use it. */
    suspend fun search(query: String): List<Track> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        if (q.equals(lastSearchQuery, ignoreCase = true) && lastSearchResults.isNotEmpty()) {
            return lastSearchResults
        }
        val results = withContext(Dispatchers.IO) {
            try {
                MusicRepository.search(q).ifEmpty { YouTubeRepository.search(q) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search failed for '$q': ${e.message}")
                emptyList()
            }
        }.distinctBy { it.id }.take(MAX_SEARCH_RESULTS)
        lastSearchQuery = q
        lastSearchResults = results
        return results
    }

    // ----------------------------------------------------- play requests

    /** True if [item] is something this library should resolve (vs. a plain in-app item). */
    fun isLibraryRequest(item: MediaItem): Boolean =
        item.mediaId.startsWith("lyra:") ||
            (item.mediaId.isEmpty() && item.requestMetadata.searchQuery != null)

    /**
     * Turns a tapped item or a voice command into a queue.
     *  - tapped song          -> its whole list, starting at that song
     *  - tapped folder/play   -> the folder from the top
     *  - "play <something>"   -> search results
     *  - "play music" (blank) -> recent, then liked songs
     */
    suspend fun resolvePlay(item: MediaItem): PlayRequest? {
        val id = item.mediaId

        parseTrackId(id)?.let { (ctx, trackId) ->
            if (ctx == FOR_YOU) loadForYou()
            val list = tracksFor(ctx)
            val index = list.indexOfFirst { it.id == trackId }
            if (index >= 0) return PlayRequest(list, index, titleFor(ctx))
        }

        if (id == EQ_TOGGLE) {
            if (EqualizerManager.isEnabled) {
                EqualizerManager.isEnabled = false
            } else {
                EqualizerManager.isEnabled = true
                EqualizerManager.applyPreset(EqualizerManager.selectedPreset)
            }
            PlaybackService.updateCustomLayoutFromService()
            return null
        }

        if (id.startsWith(EQ_PRESET_PREFIX)) {
            val preset = id.removePrefix(EQ_PRESET_PREFIX)
            EqualizerManager.isEnabled = true
            EqualizerManager.applyPreset(preset)
            PlaybackService.updateCustomLayoutFromService()
            return null
        }

        if (id == RECENT_ROOT) return fromFolder(RECENT)
        if (id == PLAYLISTS || id == LIBRARY || id == EQUALIZER) return null
        if (id == FOR_YOU) loadForYou()
        if (isTrackFolder(id)) return fromFolder(id)

        val query = item.requestMetadata.searchQuery
        if (id.isEmpty() && query != null) {
            if (query.isNotBlank()) {
                val results = search(query)
                if (results.isNotEmpty()) return PlayRequest(results, 0, "Search: ${query.trim()}")
            }
            return fromFolder(RECENT) ?: fromFolder(LIKED)
        }
        return null
    }

    private fun fromFolder(ctx: String): PlayRequest? {
        val list = tracksFor(ctx)
        return if (list.isEmpty()) null else PlayRequest(list, 0, titleFor(ctx))
    }

    // -------------------------------------------------------------- helpers

    /** One page of [items]; a non-positive [pageSize] (or Int.MAX_VALUE) means "everything". */
    fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return items
        val from = (page.toLong().coerceAtLeast(0L) * pageSize).coerceAtMost(items.size.toLong()).toInt()
        val to = (from.toLong() + pageSize).coerceAtMost(items.size.toLong()).toInt()
        return items.subList(from, to)
    }

    /** Four items = four bottom tabs in Android Auto, each with its own glyph. */
    private fun rootChildren(): List<MediaItem> = listOf(
        folder(FOR_YOU, "For You", icon = AutoIcons.Kind.FOR_YOU),
        folder(RECENT, "Recent", icon = AutoIcons.Kind.RECENT),
        folder(LIKED, "Liked", icon = AutoIcons.Kind.LIKED),
        folder(
            LIBRARY, "Library",
            icon = AutoIcons.Kind.LIBRARY,
            childBrowsableStyle = STYLE_CATEGORY_LIST
        )
    )

    private fun libraryChildren(): List<MediaItem> = listOf(
        folder(
            PLAYLISTS, "Playlists",
            subtitle = "${PlaylistManager.playlists.value.size} playlists",
            type = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
            icon = AutoIcons.Kind.PLAYLIST,
            iconIsTile = true,
            childBrowsableStyle = STYLE_GRID
        ),
        folder(
            DOWNLOADS, "Downloads",
            subtitle = countLabel(DownloadedSongsManager.downloadedTracks.value.size),
            icon = AutoIcons.Kind.DOWNLOADS,
            iconIsTile = true
        ),
        folder(
            EQUALIZER, "Equalizer & Sound Effects",
            subtitle = if (EqualizerManager.isEnabled) "On: ${EqualizerManager.selectedPreset}" else "Off",
            icon = AutoIcons.Kind.LIBRARY
        )
    )

    private fun equalizerChildren(): List<MediaItem> = listOf(
        folder(
            id = EQ_TOGGLE,
            title = if (EqualizerManager.isEnabled) "Status: Equalizer ON" else "Status: Equalizer OFF",
            subtitle = if (EqualizerManager.isEnabled) "Current Preset: ${EqualizerManager.selectedPreset} · Tap to Disable" else "Tap to Enable",
            icon = AutoIcons.Kind.LIBRARY
        )
    ) + listOf(
        "Flat / Reference",
        "Bass Boost",
        "Electronic / EDM",
        "Hip-Hop / Rap",
        "Rock / Metal",
        "Pop / Commercial",
        "Classical / Acoustic",
        "Vocal / Podcast",
        "Lo-Fi Chill",
        "Jazz Night"
    ).map { preset ->
        val active = EqualizerManager.isEnabled && EqualizerManager.selectedPreset == preset
        folder(
            id = EQ_PRESET_PREFIX + preset,
            title = if (active) "✓ $preset" else preset,
            subtitle = if (active) "Active EQ Preset" else "Tap to apply preset",
            icon = AutoIcons.Kind.LIBRARY
        )
    }

    /**
     * Personalised mix. Cached for 15 minutes and capped by a timeout so the tab never hangs
     * on a slow mobile connection; falls back to recent + liked songs.
     */
    private suspend fun loadForYou(): List<Track> {
        val fresh = forYouTracks.isNotEmpty() &&
            SystemClock.elapsedRealtime() - forYouLoadedAt < FOR_YOU_TTL_MS
        if (fresh) return forYouTracks

        val loaded = try {
            withTimeoutOrNull(FOR_YOU_TIMEOUT_MS) {
                withContext(Dispatchers.IO) { RecommendationEngine.getPersonalizedSuggestions() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "For You failed: ${e.message}")
            null
        }.orEmpty().distinctBy { it.id }.take(50)

        if (loaded.isNotEmpty()) {
            forYouTracks = loaded
            forYouLoadedAt = SystemClock.elapsedRealtime()
            return loaded
        }
        val fallback = (RecentlyPlayedManager.recentlyPlayedTracks.toList() +
            LikedSongsManager.likedTracks.value.shuffled()).distinctBy { it.id }.take(30)
        if (fallback.isNotEmpty()) forYouTracks = fallback // not timestamped: retried next time
        return forYouTracks
    }

    private fun isTrackFolder(id: String): Boolean =
        id == FOR_YOU || id == RECENT || id == LIKED || id == DOWNLOADS || id == QUEUE ||
            id == SEARCH || id.startsWith(PLAYLIST_PREFIX)

    private fun tracksFor(ctx: String): List<Track> = when {
        ctx == FOR_YOU -> forYouTracks
        ctx == RECENT -> RecentlyPlayedManager.recentlyPlayedTracks.toList()
        ctx == LIKED -> LikedSongsManager.likedTracks.value
        ctx == DOWNLOADS -> DownloadedSongsManager.downloadedTracks.value
        ctx == QUEUE -> QueueManager.currentQueue
        ctx == SEARCH -> lastSearchResults
        ctx.startsWith(PLAYLIST_PREFIX) -> {
            val playlistId = ctx.removePrefix(PLAYLIST_PREFIX)
            PlaylistManager.playlists.value.firstOrNull { it.id == playlistId }?.tracks.orEmpty()
        }
        else -> emptyList()
    }

    private fun titleFor(ctx: String): String? = when {
        ctx == FOR_YOU -> "For You"
        ctx == RECENT -> "Recently Played"
        ctx == LIKED -> "Liked Songs"
        ctx == DOWNLOADS -> "Downloads"
        ctx == QUEUE -> "Up Next"
        ctx == PLAYLISTS -> "Playlists"
        ctx == SEARCH -> "Search"
        ctx.startsWith(PLAYLIST_PREFIX) -> {
            val playlistId = ctx.removePrefix(PLAYLIST_PREFIX)
            PlaylistManager.playlists.value.firstOrNull { it.id == playlistId }?.title
        }
        else -> null
    }

    private fun countLabel(count: Int) = if (count == 1) "1 song" else "$count songs"

    private fun playableId(ctx: String, trackId: String) =
        TRACK_PREFIX + Uri.encode(ctx) + "/" + Uri.encode(trackId)

    /** (context, trackId) for a playable id, or null if [mediaId] is not one. */
    private fun parseTrackId(mediaId: String): Pair<String, String>? {
        if (!mediaId.startsWith(TRACK_PREFIX)) return null
        val parts = mediaId.removePrefix(TRACK_PREFIX).split('/', limit = 2)
        if (parts.size != 2) return null
        return Uri.decode(parts[0]) to Uri.decode(parts[1])
    }

    private fun trackItem(ctx: String, track: Track): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setArtworkUri(browseArt(track.thumbnailUrl).takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(Bundle().apply {
                if (track.durationMs > 0L) putLong("durationMs", track.durationMs)
            })
        return MediaItem.Builder()
            .setMediaId(playableId(ctx, track.id))
            .setMediaMetadata(metadata.build())
            .build()
    }

    private fun folder(
        id: String,
        title: String,
        subtitle: String? = null,
        type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        artwork: String? = null,
        icon: AutoIcons.Kind? = null,
        iconIsTile: Boolean = false,
        childBrowsableStyle: Int = STYLE_LIST,
        childPlayableStyle: Int = STYLE_LIST
    ): MediaItem {
        val extras = Bundle().apply {
            putInt(KEY_STYLE_BROWSABLE, childBrowsableStyle)
            putInt(KEY_STYLE_PLAYABLE, childPlayableStyle)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(type)
            .setExtras(extras)
        val cover = artwork?.let(::browseArt)?.takeIf { it.isNotBlank() }
        if (cover != null) {
            metadata.setArtworkUri(Uri.parse(cover))
        } else if (icon != null) {
            AutoIcons.png(icon, iconIsTile)?.let {
                metadata.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            }
        }
        return MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata.build()).build()
    }

    /**
     * Car screens show covers at roughly 150-250 px. Asking the CDN for that size instead of
     * the 500 px+ thumbnails the app stores makes lists load and scroll noticeably faster.
     */
    private fun browseArt(url: String): String {
        if (url.isBlank()) return url
        return url
            .replace(Regex("=w\\d+-h\\d+"), "=w256-h256")
            .replace("sddefault.jpg", "hqdefault.jpg")
    }
}

/**
 * Tab / folder icons drawn at runtime (Material glyph paths), so no image resources are needed.
 * Tabs get a plain white glyph (the car tints it); nested folders get a coloured tile.
 */
private object AutoIcons {
    enum class Kind(val path: String, val top: Int, val bottom: Int) {
        FOR_YOU(
            "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z",
            0xFFFF6A88.toInt(), 0xFFFF3B5C.toInt()
        ),
        RECENT(
            "M13,3c-4.97,0 -9,4.03 -9,9L1,12l3.89,3.89 0.07,0.14L9,12L6,12c0,-3.87 3.13,-7 7,-7s7,3.13 7,7 -3.13,7 -7,7c-1.93,0 -3.68,-0.79 -4.94,-2.06l-1.42,1.42C8.27,19.99 10.51,21 13,21c4.97,0 9,-4.03 9,-9s-4.03,-9 -9,-9zM12,8v5l4.28,2.54 0.72,-1.21 -3.5,-2.08L13.5,8L12,8z",
            0xFF5B8CFF.toInt(), 0xFF3C5BFF.toInt()
        ),
        LIKED(
            "M12,21.35l-1.45,-1.32C5.4,15.36 2,12.28 2,8.5 2,5.42 4.42,3 7.5,3c1.74,0 3.41,0.81 4.5,2.09C13.09,3.81 14.76,3 16.5,3 19.58,3 22,5.42 22,8.5c0,3.78 -3.4,6.86 -8.55,11.54L12,21.35z",
            0xFFFF5E7E.toInt(), 0xFFE0245E.toInt()
        ),
        LIBRARY(
            "M20,2L8,2c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2L22,4c0,-1.1 -0.9,-2 -2,-2zM18,7h-3v5.5c0,1.38 -1.12,2.5 -2.5,2.5S10,13.88 10,12.5s1.12,-2.5 2.5,-2.5c0.57,0 1.08,0.19 1.5,0.51L14,5h4v2zM4,6L2,6v14c0,1.1 0.9,2 2,2h14v-2L4,20L4,6z",
            0xFF9B6BFF.toInt(), 0xFF6C3CFF.toInt()
        ),
        PLAYLIST(
            "M15,6H3v2h12V6zM15,10H3v2h12v-2zM3,16h8v-2H3v2zM17,6v8.18c-0.31,-0.11 -0.65,-0.18 -1,-0.18 -1.66,0 -3,1.34 -3,3s1.34,3 3,3 3,-1.34 3,-3V8h3V6h-5z",
            0xFF9B6BFF.toInt(), 0xFF6C3CFF.toInt()
        ),
        DOWNLOADS(
            "M19,9h-4V3H9v6H5l7,7 7,-7zM5,18v2h14v-2H5z",
            0xFF34D399.toInt(), 0xFF059669.toInt()
        )
    }

    private val cache = ConcurrentHashMap<String, ByteArray>()

    fun png(kind: Kind, tile: Boolean): ByteArray? {
        val key = "${kind.name}/$tile"
        cache[key]?.let { return it }
        return try {
            render(kind, tile).also { cache[key] = it }
        } catch (e: Exception) {
            Log.w("AndroidAuto", "Icon render failed for $key: ${e.message}")
            null
        }
    }

    private fun render(kind: Kind, tile: Boolean): ByteArray {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        if (tile) {
            paint.shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(), kind.top, kind.bottom, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 56f, 56f, paint)
            paint.shader = null
        }

        val glyph = if (tile) 136f else 208f
        val path = PathParser.createPathFromPathData(kind.path)
        val matrix = Matrix().apply {
            setScale(glyph / 24f, glyph / 24f)
            postTranslate((size - glyph) / 2f, (size - glyph) / 2f)
        }
        path.transform(matrix)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawPath(path, paint)

        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}
