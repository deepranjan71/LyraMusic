package com.deep.musicplayer

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.deep.musicplayer.ui.applemusic.hiRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

// ---------------------------------------------------------------------------
// Model
// ---------------------------------------------------------------------------

/** [seedArgb] is a ready-made dominant color when the source provides one (Apple does). */
data class Art(val url: String, val seedArgb: Int? = null, val source: String)

val Art.seedColor: Color? get() = seedArgb?.let { Color(it) }

interface ArtSource {
    val name: String
    suspend fun album(artist: String, album: String): Art?
    /** [knownTrack]: a song title we KNOW this artist made. Lets a source avoid same-name artists. */
    suspend fun artist(name: String, knownTrack: String? = null): Art?
    suspend fun track(artist: String, title: String): Art? = album(artist, title)
}

fun cleanYouTubeArt(url: String?, px: Int = 1200): String? {
    if (url.isNullOrBlank()) return null
    return when {
        url.contains("googleusercontent.com") || url.contains("ggpht.com") -> {
            if (url.contains("=w") || url.contains("=s")) {
                url.replace(Regex("=(w\\d+-h\\d+|s\\d+)[^?]*$"), "=w$px-h$px-l90-rj")
                    .replace(Regex("=w\\d+-h\\d+"), "=w$px-h$px-l90-rj")
            } else {
                "$url=w$px-h$px-l90-rj"
            }
        }
        url.contains("i.ytimg.com") || url.contains("img.youtube.com") -> {
            if (url.contains("default")) {
                url.replace(Regex("/(sd|hq|mq|hq720)?default\\.jpg"), "/maxresdefault.jpg")
            } else url
        }
        else -> url
    }
}

private const val SIZE = 1200

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

internal class Http(private val client: OkHttpClient) {
    suspend fun getJson(url: HttpUrl, headers: Map<String, String> = emptyMap()): JSONObject? =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
                client.newCall(req).execute().use { r ->
                    if (r.isSuccessful) r.body?.string()?.let(::JSONObject) else null
                }
            }.getOrNull()
        }
}

internal fun norm(s: String): String {
    val n = s.lowercase()
        .replace(Regex("\\(.*?\\)|\\[.*?]"), " ")        // drop "(Deluxe)", "[Remastered]"
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
    // Symbol-only names (e.g. "¥$", "!!!") must not collapse to one shared empty cache key.
    return n.ifEmpty { s.lowercase().trim() }
}

/**
 * YouTube-style names -> names the music services know.
 * Returns the full cleaned name first, then the primary artist of a collab, e.g.
 * "Tame Impala - Topic" -> ["Tame Impala"], "Arijit Singh, Pritam" -> ["Arijit Singh, Pritam", "Arijit Singh"].
 */
internal fun artistCandidates(raw: String): List<String> {
    val base = raw.trim()
        .replace(Regex("(?i)\\s*-\\s*topic$"), "")
        .replace(Regex("(?i)\\s*(official artist channel|official|vevo)$"), "")
        .trim().ifEmpty { raw.trim() }
    val primary = base.split(Regex("(?i)\\s*(,|&|\\bfeat\\.?\\s|\\bft\\.?\\s|\\bfeaturing\\b)\\s*")).first().trim()
    return listOf(base, primary).filter { it.isNotEmpty() }.distinct()
}

/** Loose match so "Swimming" matches "Swimming (Deluxe)", but "Love" doesn't match "Lovesick Blues". */
internal fun sameName(a: String, b: String): Boolean {
    val x = norm(a); val y = norm(b)
    if (x.isEmpty() || y.isEmpty()) return false
    return x == y
}

private inline fun JSONArray.firstOrNull(predicate: (JSONObject) -> Boolean): JSONObject? {
    for (i in 0 until length()) optJSONObject(i)?.let { if (predicate(it)) return it }
    return null
}

// ---------------------------------------------------------------------------
// Source 1: Apple Music API (needs a developer token; supplies bgColor too)
// ---------------------------------------------------------------------------

class AppleMusicSource internal constructor(
    internal val http: Http,
    private val storefront: String,
    private val token: suspend () -> String?,     // return null to disable this source
) : ArtSource {
    constructor(client: OkHttpClient, storefront: String = "us", token: suspend () -> String?) :
        this(Http(client), storefront, token)

    override val name = "apple"

    private suspend fun search(term: String, type: String): JSONArray? {
        val t = token() ?: return null
        val url = "https://api.music.apple.com/v1/catalog/$storefront/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("types", type)
            .addQueryParameter("limit", "5")
            .build()
        return http.getJson(url, mapOf("Authorization" to "Bearer $t"))
            ?.optJSONObject("results")?.optJSONObject(type)?.optJSONArray("data")
    }

    private fun toArt(attrs: JSONObject): Art? {
        val aw = attrs.optJSONObject("artwork") ?: return null
        val template = aw.optString("url").takeIf { it.isNotBlank() } ?: return null
        val url = template.replace("{w}", "$SIZE").replace("{h}", "$SIZE")
        val seed = aw.optString("bgColor").takeIf { it.length == 6 }
            ?.let { runCatching { 0xFF000000.toInt() or it.toInt(16) }.getOrNull() }
        return Art(url, seed, name)
    }

    override suspend fun album(artist: String, album: String): Art? =
        search("$artist $album", "albums")
            ?.firstOrNull { o ->
                o.optJSONObject("attributes")?.let { sameName(it.optString("artistName"), artist) && sameName(it.optString("name"), album) } == true
            }?.optJSONObject("attributes")?.let(::toArt)

    /** Artist artwork may be absent or permission-gated: if so this returns null and we fall through. */
    override suspend fun artist(name: String, knownTrack: String?): Art? =
        search(name, "artists")
            ?.firstOrNull { o -> o.optJSONObject("attributes")?.let { sameName(it.optString("name"), name) } == true }
            ?.optJSONObject("attributes")?.let(::toArt)
}

// ---------------------------------------------------------------------------
// Source 2: iTunes Search API (no key; albums only)
// ---------------------------------------------------------------------------

class ITunesSource internal constructor(private val http: Http) : ArtSource {
    constructor(client: OkHttpClient) : this(Http(client))

    override val name = "itunes"

    override suspend fun album(artist: String, album: String): Art? {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", "$artist $album")
            .addQueryParameter("entity", "album")
            .addQueryParameter("limit", "5")
            .build()
        val hit = http.getJson(url)?.optJSONArray("results")?.firstOrNull {
            sameName(it.optString("artistName"), artist) && sameName(it.optString("collectionName"), album)
        } ?: return null
        val small = hit.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: return null
        return Art(small.replace(Regex("\\d+x\\d+bb"), "${SIZE}x${SIZE}bb"), null, name)
    }

    override suspend fun track(artist: String, title: String): Art? {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", "$artist $title")
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "5")
            .build()
        val json = http.getJson(url) ?: return null
        val results = json.optJSONArray("results") ?: return null
        val candidates = artistCandidates(artist)
        val hit = results.firstOrNull { o ->
            val itunesArtist = o.optString("artistName")
            val aMatch = candidates.any { sameName(itunesArtist, it) } || sameName(itunesArtist, artist)
            val tMatch = sameName(o.optString("trackName"), title) || sameName(o.optString("collectionName"), title)
            aMatch && tMatch
        } ?: return null
        val small = hit.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: return null
        return Art(small.replace(Regex("\\d+x\\d+bb"), "${SIZE}x${SIZE}bb"), null, name)
    }

    override suspend fun artist(name: String, knownTrack: String?): Art? = null     // iTunes has no artist photos
}

// ---------------------------------------------------------------------------
// Source 3: Deezer public API (no key; artist photos + covers)
// ---------------------------------------------------------------------------

class DeezerSource internal constructor(private val http: Http) : ArtSource {
    constructor(client: OkHttpClient) : this(Http(client))

    override val name = "deezer"

    // Deezer serves a generic grey placeholder when it has no picture; its URL has an empty hash segment.
    private fun String.isPlaceholder() = isBlank() || contains("//-") || Regex("/(artist|cover)//").containsMatchIn(this)

    override suspend fun album(artist: String, album: String): Art? {
        val url = "https://api.deezer.com/search/album".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $album").build()
        val hit = http.getJson(url)?.optJSONArray("data")?.firstOrNull {
            sameName(it.optJSONObject("artist")?.optString("name").orEmpty(), artist) &&
                sameName(it.optString("title"), album)
        } ?: return null
        val cover = hit.optString("cover_xl")
        return if (cover.isPlaceholder()) null else Art(cover, null, name)
    }

    override suspend fun track(artist: String, title: String): Art? {
        val url = "https://api.deezer.com/search/track".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$artist $title").build()
        val json = http.getJson(url) ?: return null
        val data = json.optJSONArray("data") ?: return null
        val candidates = artistCandidates(artist)
        val hit = data.firstOrNull { o ->
            val deezerArtist = o.optJSONObject("artist")?.optString("name").orEmpty()
            val aMatch = candidates.any { sameName(deezerArtist, it) } || sameName(deezerArtist, artist)
            val tMatch = sameName(o.optString("title"), title)
            aMatch && tMatch
        } ?: return null
        val cover = hit.optJSONObject("album")?.optString("cover_xl").orEmpty()
        return if (cover.isPlaceholder()) null else Art(cover, null, name)
    }

    override suspend fun artist(name: String, knownTrack: String?): Art? {
        // Best path: go through a track we KNOW this artist made, so same-name artists can't collide.
        if (!knownTrack.isNullOrBlank()) {
            val trackUrl = "https://api.deezer.com/search/track".toHttpUrl().newBuilder()
                .addQueryParameter("q", "artist:\"$name\" track:\"$knownTrack\"").build()
            val owner = http.getJson(trackUrl)?.optJSONArray("data")?.firstOrNull {
                sameName(it.optJSONObject("artist")?.optString("name").orEmpty(), name)
            }?.optJSONObject("artist")
            val pic = owner?.optString("picture_xl").orEmpty()
            if (pic.isNotBlank() && !pic.isPlaceholder()) return Art(pic, null, this.name)
        }

        // Otherwise: among exact-name matches take the most popular (most fans), not just the first.
        val url = "https://api.deezer.com/search/artist".toHttpUrl().newBuilder()
            .addQueryParameter("q", name).build()
        val data = http.getJson(url)?.optJSONArray("data") ?: return null
        var best: JSONObject? = null
        for (i in 0 until data.length()) {
            val o = data.optJSONObject(i) ?: continue
            if (!sameName(o.optString("name"), name)) continue
            if (best == null || o.optInt("nb_fan") > best.optInt("nb_fan")) best = o
        }
        val pic = best?.optString("picture_xl").orEmpty()
        return if (pic.isPlaceholder()) null else Art(pic, null, this.name)
    }
}

// ---------------------------------------------------------------------------
// Cache: memory (LRU) + SharedPreferences so URLs survive restarts
// ---------------------------------------------------------------------------

interface ArtCache {
    fun get(key: String): Art?
    fun put(key: String, art: Art)
}

class MemoryAndPrefsCache(context: Context) : ArtCache {
    private val mem = LruCache<String, Art>(500)
    private val prefs = context.applicationContext.getSharedPreferences("artwork_cache", Context.MODE_PRIVATE)

    override fun get(key: String): Art? = mem.get(key) ?: prefs.getString(key, null)?.let { raw ->
        val p = raw.split('\t')
        if (p.size < 3) null else Art(p[0], p[1].toIntOrNull(), p[2]).also { mem.put(key, it) }
    }

    override fun put(key: String, art: Art) {
        mem.put(key, art)
        prefs.edit().putString(key, "${art.url}\t${art.seedArgb ?: ""}\t${art.source}").apply()
    }
}

// ---------------------------------------------------------------------------
// Repository: cache -> sources in priority order -> optional fallback URL (YouTube)
// ---------------------------------------------------------------------------

class ArtworkRepository(
    private val sources: List<ArtSource>,
    private val cache: ArtCache,
    private val missTtlMs: Long = 6 * 60 * 60 * 1000L,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<Art?>>()
    private val missUntil = ConcurrentHashMap<String, Long>()

    private fun albumKey(artist: String, album: String) =
        "v2:album:${norm(artistCandidates(artist).firstOrNull() ?: artist)}|${norm(album)}"
    private fun artistKey(name: String) =
        "v2:artist:${norm(artistCandidates(name).firstOrNull() ?: name)}"
    private fun trackKey(artist: String, title: String) =
        "v2:track:${norm(artistCandidates(artist).firstOrNull() ?: artist)}|${norm(title)}"

    /** Synchronous cache lookup, so UI can show the right image on the first frame. */
    fun peekAlbum(artist: String, album: String): Art? = cache.get(albumKey(artist, album))
    fun peekArtist(name: String): Art? = cache.get(artistKey(name))
    fun peekTrack(artist: String, title: String): Art? = cache.get(trackKey(artist, title))

    suspend fun album(artist: String, album: String, fallbackUrl: String? = null): Art? {
        val names = artistCandidates(artist).ifEmpty { listOf(artist) }
        val cleanFallback = cleanYouTubeArt(fallbackUrl)
        return resolve(albumKey(artist, album), cleanFallback) { source ->
            names.firstNotNullOfOrNull { source.album(it, album) }
        }
    }

    suspend fun artist(name: String, knownTrack: String? = null, fallbackUrl: String? = null): Art? {
        val names = artistCandidates(name).ifEmpty { listOf(name) }
        val cleanFallback = cleanYouTubeArt(fallbackUrl)
        return resolve(artistKey(name), cleanFallback) { source ->
            names.firstNotNullOfOrNull { source.artist(it, knownTrack) }
        }
    }

    suspend fun track(artist: String, title: String, fallbackUrl: String? = null): Art? {
        val names = artistCandidates(artist).ifEmpty { listOf(artist) }
        val cleanFallback = cleanYouTubeArt(fallbackUrl)
        return resolve(trackKey(artist, title), cleanFallback) { source ->
            names.firstNotNullOfOrNull { source.track(it, title) }
        }
    }

    private suspend fun resolve(key: String, fallbackUrl: String?, query: suspend (ArtSource) -> Art?): Art? {
        cache.get(key)?.let { return it }
        val fallback = fallbackUrl?.let { Art(it, null, "youtube") }

        if ((missUntil[key] ?: 0L) > System.currentTimeMillis()) return fallback

        val job = inFlight.getOrPut(key) {
            scope.async {
                var found: Art? = null
                for (s in sources) {
                    found = runCatching { query(s) }.getOrNull()
                    if (found != null) break
                }
                found?.also { cache.put(key, it) }
            }
        }
        val result = try { job.await() } finally { inFlight.remove(key, job) }
        if (result == null) missUntil[key] = System.currentTimeMillis() + missTtlMs
        return result ?: fallback
    }

    companion object {
        private var instance: ArtworkRepository? = null

        fun getInstance(context: Context): ArtworkRepository {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val client = OkHttpClient.Builder().build()
                    val repo = ArtworkRepository(
                        sources = listOf(
                            AppleMusicSource(client, "us") { null },
                            ITunesSource(client),
                            DeezerSource(client)
                        ),
                        cache = MemoryAndPrefsCache(context)
                    )
                    instance = repo
                    repo
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Compose helpers
// ---------------------------------------------------------------------------

@Composable
fun rememberAlbumArt(
    repo: ArtworkRepository, artist: String, album: String, fallbackUrl: String? = null,
): State<Art?> = produceState(
    initialValue = if (SettingsManager.isPreferOfficialArtwork) repo.peekAlbum(artist, album) else cleanYouTubeArt(fallbackUrl, px = 1200)?.let { Art(it, null, "youtube") },
    artist, album, fallbackUrl, SettingsManager.isPreferOfficialArtwork
) {
    if (!SettingsManager.isPreferOfficialArtwork) {
        value = cleanYouTubeArt(fallbackUrl, px = 1200)?.let { Art(it, null, "youtube") }
        return@produceState
    }
    value = repo.album(artist, album, fallbackUrl)
}

@Composable
fun rememberArtistArt(
    repo: ArtworkRepository, name: String, knownTrack: String? = null, fallbackUrl: String? = null,
): State<Art?> = produceState(
    initialValue = if (SettingsManager.isPreferOfficialArtwork) repo.peekArtist(name) else cleanYouTubeArt(fallbackUrl, px = 1200)?.let { Art(it, null, "youtube") },
    name, knownTrack, fallbackUrl, SettingsManager.isPreferOfficialArtwork
) {
    if (!SettingsManager.isPreferOfficialArtwork) {
        value = cleanYouTubeArt(fallbackUrl, px = 1200)?.let { Art(it, null, "youtube") }
        return@produceState
    }
    value = repo.artist(name, knownTrack, fallbackUrl)
}

@Composable
fun rememberArtistPhoto(
    name: String,
    fallbackUrl: String? = null
): State<String?> {
    val context = LocalContext.current
    val repo = remember { ArtworkRepository.getInstance(context) }
    val initialUrl = remember(name, SettingsManager.isPreferOfficialArtwork, fallbackUrl) {
        val cleanFallback = cleanYouTubeArt(fallbackUrl, px = 1200)
        if (!SettingsManager.isPreferOfficialArtwork) return@remember cleanFallback
        repo.peekArtist(name)?.url ?: cleanFallback
    }

    return produceState(initialUrl, name, fallbackUrl, SettingsManager.isPreferOfficialArtwork) {
        val cleanFallback = cleanYouTubeArt(fallbackUrl, px = 1200)
        if (!SettingsManager.isPreferOfficialArtwork) {
            value = cleanFallback
            return@produceState
        }
        val art = repo.artist(name, fallbackUrl = cleanFallback)
        value = art?.url ?: cleanFallback
    }
}

@Composable
fun rememberHighResTrackArt(
    track: Track?,
    fallbackUrl: String? = track?.thumbnailUrl
): State<String?> {
    val context = LocalContext.current
    val repo = remember { ArtworkRepository.getInstance(context) }
    val initialUrl = remember(track?.id, SettingsManager.isPreferOfficialArtwork, fallbackUrl) {
        if (track == null) return@remember null
        val cleanedFallback = cleanYouTubeArt(fallbackUrl ?: track.thumbnailUrl, px = 1200)
        if (!SettingsManager.isPreferOfficialArtwork) return@remember cleanedFallback
        if (track.artist.isBlank() || track.artist.equals("Unknown Artist", true) || track.title.isBlank()) {
            return@remember cleanedFallback
        }
        repo.peekTrack(track.artist, track.title)?.url
            ?: repo.peekAlbum(track.artist, track.title)?.url
            ?: cleanedFallback
    }

    return produceState(initialUrl, track?.id, track?.artist, track?.title, SettingsManager.isPreferOfficialArtwork, fallbackUrl) {
        if (track == null) {
            value = null
            return@produceState
        }
        val cleanedFallback = cleanYouTubeArt(fallbackUrl ?: track.thumbnailUrl, px = 1200)
        if (!SettingsManager.isPreferOfficialArtwork) {
            value = cleanedFallback
            return@produceState
        }
        if (track.artist.isBlank() || track.artist.equals("Unknown Artist", true) || track.title.isBlank()) {
            value = cleanedFallback
            return@produceState
        }
        val studioArt = runCatching {
            repo.track(track.artist, track.title, fallbackUrl = cleanedFallback)
                ?: repo.album(track.artist, track.title, fallbackUrl = cleanedFallback)
        }.getOrNull()
        value = studioArt?.url ?: cleanedFallback
    }
}
