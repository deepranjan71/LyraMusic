package com.deep.musicplayer

import android.util.Base64
import android.util.Log
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.TimeZone

data class SpotifyHomeSection(
    val title: String,
    val playlists: List<Album>
)

object SpotifyRepository {
    private const val TAG = "SpotifyRepository"
    private const val HASH_GET_ALBUM = "46ae954ef2d2fe7732b4b2b4022157b2e18b7ea84f70591ceb164e4de1b5d5d3"

    @Volatile
    var lastPlaylistError: String? = null
        private set

    @Volatile private var cachedHomeSections: List<SpotifyHomeSection> = emptyList()
    @Volatile private var homeCacheExpiry: Long = 0L

    @Volatile private var guestAccessToken: String? = null
    @Volatile private var guestTokenExpiryTime: Long = 0L

    fun clearCache() {
        cachedHomeSections = emptyList()
        homeCacheExpiry = 0L
        guestAccessToken = null
        guestTokenExpiryTime = 0L
        lastPlaylistError = null
    }

    private suspend fun getAccessToken(): String? = withContext(Dispatchers.IO) {
        val userToken = SpotifyAuthManager.getValidAccessToken()
        if (!userToken.isNullOrBlank()) {
            return@withContext userToken
        }

        if (guestAccessToken != null && System.currentTimeMillis() < guestTokenExpiryTime) {
            return@withContext guestAccessToken
        }

        // 1. Public Spotify web player guest token
        try {
            val request = Request.Builder()
                .url("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
                .addHeader("User-Agent", SpotifyAuthManager.USER_AGENT)
                .build()

            SpotifyAuthManager.sharedClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.contains("accessToken")) {
                    val token = JSONObject(body).optString("accessToken")
                    if (token.isNotBlank()) {
                        guestAccessToken = token
                        guestTokenExpiryTime = System.currentTimeMillis() + 3_600_000L
                        return@withContext guestAccessToken
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Spotify web guest token failed: ${e.message}")
        }

        null
    }

    suspend fun getFeaturedPlaylists(): List<Album> = withContext(Dispatchers.IO) {
        val token = getAccessToken()
        val playlists = mutableListOf<Album>()

        if (token != null) {
            try {
                val request = Request.Builder()
                    .url("https://api.spotify.com/v1/browse/featured-playlists?limit=15")
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("User-Agent", SpotifyAuthManager.USER_AGENT)
                    .build()

                SpotifyAuthManager.sharedClient.newCall(request).execute().use { response ->
                    val json = JSONObject(response.body?.string().orEmpty().ifBlank { "{}" })
                    val items = json.optJSONObject("playlists")?.optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val item = items.optJSONObject(i) ?: continue
                            val images = item.optJSONArray("images")
                            val coverUrl = if (images != null && images.length() > 0) {
                                images.optJSONObject(0)?.optString("url").orEmpty()
                            } else ""

                            val rawName = item.optString("name")
                            val desc = item.optString("description").take(40)
                            if (rawName.isNotBlank()) {
                                playlists.add(
                                    Album(
                                        id = "spotify_${item.optString("id")}",
                                        title = rawName,
                                        artist = desc.ifBlank { "Spotify Playlist" },
                                        coverUrl = coverUrl,
                                        year = "Spotify"
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "getFeaturedPlaylists error: ${e.message}")
            }
        }

        if (playlists.isEmpty()) playlists.addAll(getFallbackSpotifyPlaylists())
        playlists
    }

    suspend fun getGenrePlaylists(category: String): List<Album> = withContext(Dispatchers.IO) {
        val token = getAccessToken()
        val playlists = mutableListOf<Album>()

        if (token != null) {
            try {
                val encodedCat = URLEncoder.encode(category, "UTF-8")
                val request = Request.Builder()
                    .url("https://api.spotify.com/v1/search?q=$encodedCat&type=playlist&limit=15")
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("User-Agent", SpotifyAuthManager.USER_AGENT)
                    .build()

                SpotifyAuthManager.sharedClient.newCall(request).execute().use { response ->
                    val json = JSONObject(response.body?.string().orEmpty().ifBlank { "{}" })
                    val items = json.optJSONObject("playlists")?.optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val item = items.optJSONObject(i) ?: continue
                            val images = item.optJSONArray("images")
                            val coverUrl = if (images != null && images.length() > 0) {
                                images.optJSONObject(0)?.optString("url").orEmpty()
                            } else ""

                            val rawName = item.optString("name")
                            val desc = item.optString("description").take(40)
                            if (rawName.isNotBlank()) {
                                playlists.add(
                                    Album(
                                        id = "spotify_${item.optString("id")}",
                                        title = rawName,
                                        artist = desc.ifBlank { "Spotify Playlist" },
                                        coverUrl = coverUrl,
                                        year = "Spotify"
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "getGenrePlaylists error: ${e.message}")
            }
        }

        if (playlists.isEmpty()) playlists.addAll(getFeaturedPlaylists())
        playlists
    }

    /**
     * Fetches all tracks inside a Spotify Playlist or Spotify Album via Pathfinder GraphQL.
     */
    suspend fun getPlaylistTracks(playlistId: String): List<Track> = withContext(Dispatchers.IO) {
        if (playlistId == "spotify_liked") {
            return@withContext SpotifyAuthManager.fetchLikedSongs()
        }
        if (!playlistId.startsWith("spotify_")) {
            return@withContext MusicRepository.getAlbumDetails(playlistId)
        }

        lastPlaylistError = null
        val token = getAccessToken()
        val tracks = mutableListOf<Track>()

        // 1. Handle Spotify Album cards from Home shelves (`spotify_album_<id>`)
        if (playlistId.startsWith("spotify_album_")) {
            val albumId = playlistId.removePrefix("spotify_album_")
            if (!token.isNullOrBlank()) {
                tracks.addAll(getAlbumTracksPathfinder(albumId, token))
            }
            return@withContext tracks.distinctBy { it.id }
        }

        // 2. Handle Spotify Playlist cards (`spotify_<id>`)
        val cleanId = playlistId.removePrefix("spotify_")
        if (!token.isNullOrBlank()) {
            tracks.addAll(fetchPlaylistTracksPathfinder(cleanId, token))
        }

        // 3. Fallback: Public Embed HTML + Pathfinder continuation
        if (tracks.isEmpty()) {
            val (_, embedTracks) = getPlaylistTracksFromEmbedAndPathfinder(cleanId)
            tracks.addAll(embedTracks)
        }

        // 4. Last-resort fallback: Search YouTube Music for playlist title
        if (tracks.isEmpty()) {
            try {
                val playlistTitle = PlaylistManager.playlists.value
                    .firstOrNull { it.id == playlistId }?.title ?: "Spotify Playlist"
                tracks.addAll(YouTubeRepository.search(playlistTitle))
            } catch (_: Exception) {}
        }

        tracks.distinctBy { it.id }
    }

    /**
     * Fetches all tracks inside a Spotify Album via Pathfinder `getAlbum`.
     */
    private suspend fun getAlbumTracksPathfinder(albumId: String, token: String): List<Track> {
        val out = mutableListOf<Track>()
        var offset = 0
        val limit = 100

        while (true) {
            val variables = """{"uri":"spotify:album:$albumId","locale":"","offset":$offset,"limit":$limit}"""
            val root = SpotifyAuthManager.queryPathfinder(
                operationName = "getAlbum",
                sha256Hash = HASH_GET_ALBUM,
                variablesJson = variables,
                token = token
            ) ?: break

            val albumUnion = root.optJSONObject("data")?.optJSONObject("albumUnion") ?: break
            val albumCover = albumUnion.optJSONObject("coverArt")
                ?.optJSONArray("sources")
                ?.let { sources ->
                    var best = ""
                    for (k in 0 until sources.length()) {
                        val u = sources.optJSONObject(k)?.optString("url").orEmpty()
                        if (u.isNotBlank()) best = u
                    }
                    best
                }
                .orEmpty()

            val tracksObj = albumUnion.optJSONObject("tracks") ?: break
            val items = tracksObj.optJSONArray("items") ?: break

            for (i in 0 until items.length()) {
                val trackData = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                val parsed = SpotifyAuthManager.parsePathfinderTrack(trackData) ?: continue
                out.add(
                    if (parsed.thumbnailUrl.isBlank()) parsed.copy(thumbnailUrl = albumCover)
                    else parsed
                )
            }

            val total = tracksObj.optInt("totalCount", 0)
            offset += items.length()
            if (items.length() == 0 || offset >= total) break
        }
        return out
    }

    private suspend fun fetchPlaylistTracksPathfinder(
        playlistId: String,
        token: String,
        startOffset: Int = 0
    ): List<Track> {
        val out = mutableListOf<Track>()
        var offset = startOffset
        val limit = 100

        while (true) {
            val variables = """{"uri":"spotify:playlist:$playlistId","offset":$offset,"limit":$limit,"enableWatchFeedEntrypoint":false}"""
            val root = SpotifyAuthManager.queryPathfinder(
                operationName = "fetchPlaylist",
                sha256Hash = SpotifyAuthManager.HASH_FETCH_PLAYLIST,
                variablesJson = variables,
                token = token
            ) ?: break

            val content = root.optJSONObject("data")
                ?.optJSONObject("playlistV2")
                ?.optJSONObject("content") ?: break

            val items = content.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val data = items.optJSONObject(i)
                    ?.optJSONObject("itemV2")
                    ?.optJSONObject("data") ?: continue
                SpotifyAuthManager.parsePathfinderTrack(data)?.let(out::add)
            }

            val total = content.optInt("totalCount", 0)
            offset += items.length()
            if (items.length() == 0 || offset >= total) break
        }
        return out
    }

    suspend fun getPlaylistTracksFromEmbedAndPathfinder(cleanId: String): Pair<String, List<Track>> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        var playlistTitle = "Spotify Playlist"
        var sessionToken: String? = null

        try {
            val req = Request.Builder()
                .url("https://open.spotify.com/embed/playlist/$cleanId")
                .addHeader("User-Agent", SpotifyAuthManager.USER_AGENT)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()

            val html = SpotifyAuthManager.sharedClient.newCall(req).execute().use { it.body?.string().orEmpty() }
            if (html.isNotBlank()) {
                val scriptRegex = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                val match = scriptRegex.find(html)
                if (match != null) {
                    val root = JSONObject(match.groupValues[1])
                    val props = root.optJSONObject("props")?.optJSONObject("pageProps")
                    val state = props?.optJSONObject("state")
                    val stateData = state?.optJSONObject("data")?.optJSONObject("entity") ?: props?.optJSONObject("entity")

                    if (stateData != null) {
                        playlistTitle = stateData.optString("name")
                            .ifBlank { stateData.optString("title").ifBlank { "Spotify Playlist" } }
                        val playlistCover = stateData.optJSONObject("coverArt")
                            ?.optJSONArray("sources")
                            ?.optJSONObject(0)
                            ?.optString("url")
                            .orEmpty()
                        val trackListJson = stateData.optJSONArray("trackList") ?: stateData.optJSONArray("tracks")

                        if (trackListJson != null) {
                            for (i in 0 until trackListJson.length()) {
                                val obj = trackListJson.optJSONObject(i) ?: continue
                                val title = obj.optString("title").ifBlank { obj.optString("name") }
                                val subtitle = obj.optString("subtitle").ifBlank {
                                    val arr = obj.optJSONArray("artists")
                                    val list = mutableListOf<String>()
                                    if (arr != null) {
                                        for (a in 0 until arr.length()) {
                                            val n = arr.optJSONObject(a)?.optString("name").orEmpty()
                                            if (n.isNotBlank()) list.add(n)
                                        }
                                    }
                                    list.joinToString(" & ")
                                }
                                val id = obj.optString("uri").substringAfterLast(":", "")
                                    .ifBlank { obj.optString("uid") }
                                    .ifBlank { obj.optString("id") }
                                    .ifBlank { "embed_${title.hashCode()}" }
                                val coverUrl = obj.optString("coverUrl").ifBlank { playlistCover }
                                val durationMs = obj.optLong("duration", 0L)
                                    .takeIf { it > 0L }
                                    ?: obj.optLong("duration_ms", 0L)

                                if (title.isNotBlank() && title != "Spotify") {
                                    tracks.add(
                                        Track(
                                            id = "spotify_$id",
                                            title = title.trim(),
                                            artist = subtitle.trim().ifBlank { "Spotify Artist" },
                                            thumbnailUrl = coverUrl,
                                            durationMs = durationMs
                                        )
                                    )
                                }
                            }
                        }
                    }

                    sessionToken = state?.optJSONObject("settings")
                        ?.optJSONObject("session")
                        ?.optString("accessToken")
                        ?.ifBlank { null }
                }
            }

            if (tracks.size >= 100 && !sessionToken.isNullOrBlank()) {
                tracks.addAll(fetchPlaylistTracksPathfinder(cleanId, sessionToken, tracks.size))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Embed scraper error: ${e.message}")
        }

        Pair(playlistTitle, tracks)
    }

    private fun getFallbackSpotifyPlaylists(): List<Album> = listOf(
        Album(
            id = "spotify_37i9dQZF1DXcBWIGoYBM5M",
            title = "Today's Top Hits",
            artist = "Spotify • 34,000,000 saves",
            coverUrl = "https://i.scdn.co/image/ab67706f000000035a228383f9479b1836f32e91",
            year = "Spotify"
        ),
        Album(
            id = "spotify_37i9dQZF1DX4W3aL1SuBPk",
            title = "Top 50 — Global",
            artist = "Spotify • Daily World Charts",
            coverUrl = "https://i.scdn.co/image/ab67706f000000037a50e1837b02c3405f63d043",
            year = "Spotify"
        ),
        Album(
            id = "spotify_37i9dQZF1DX0XUfTFmBDM0",
            title = "Hot Hits Hindi",
            artist = "Spotify • Top Bollywood Hits",
            coverUrl = "https://i.scdn.co/image/ab67706f000000033fa265a77f7223b28b50669e",
            year = "Spotify"
        ),
        Album(
            id = "spotify_37i9dQZF1DXbYM391M333X",
            title = "Mega Hit Mix",
            artist = "Spotify • Best Hits 2020s",
            coverUrl = "https://i.scdn.co/image/ab67706f0000000358826720e3fb846747b6a48f",
            year = "Spotify"
        )
    )

    /**
     * Fetches Spotify Home Screen shelves (Made For You, Daily Mixes, Discover Weekly, etc.)
     * grouped by shelf title so Lyra Music's Home screen can render horizontal rows.
     */
    suspend fun getHomeScreenSections(forceRefresh: Boolean = false): List<SpotifyHomeSection> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh && cachedHomeSections.isNotEmpty() && System.currentTimeMillis() < homeCacheExpiry) {
                return@withContext cachedHomeSections
            }

            val token = SpotifyAuthManager.getValidAccessToken() ?: return@withContext emptyList()

            // 1. Fast path: Query Pathfinder over HTTP directly (no WebView startup cost)
            val fastHttp = fetchHomeSectionsInternal(token)
            var resolved = fastHttp.orEmpty()

            // 2. Fallback: Only spin up headless WebView if hash rotated (null) or HTTP returned empty
            if (resolved.isEmpty()) {
                val refreshed = SpotifyAuthManager.refreshHomeHash()
                val captured = SpotifyAuthManager.lastCapturedHomeJson
                val parsedFromCapture = if (!captured.isNullOrBlank()) {
                    runCatching { parseHomeRootJson(JSONObject(captured)) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                resolved = if (parsedFromCapture.isNotEmpty()) {
                    parsedFromCapture
                } else if (refreshed) {
                    val freshToken = SpotifyAuthManager.getValidAccessToken() ?: token
                    fetchHomeSectionsInternal(freshToken).orEmpty()
                } else {
                    emptyList()
                }
            }

            if (resolved.isNotEmpty()) {
                cachedHomeSections = resolved
                homeCacheExpiry = System.currentTimeMillis() + (30 * 60_000L)
            }
            Log.d(TAG, "Loaded ${resolved.size} Spotify Home shelves (${resolved.sumOf { it.playlists.size }} items)")
            resolved
        }

    /**
     * Returns null if PersistedQueryNotFound occurred (signaling a hash refresh),
     * or a list of parsed SpotifyHomeSection rows.
     */
    private suspend fun fetchHomeSectionsInternal(token: String): List<SpotifyHomeSection>? {
        val timeZone = TimeZone.getDefault().id
        val variables = """{"timeZone":"$timeZone","sp_t":"","facet":"","sectionItemsLimit":20}"""

        val root = SpotifyAuthManager.queryPathfinder(
            operationName = "home",
            sha256Hash = SpotifyAuthManager.homeHash,
            variablesJson = variables,
            token = token
        ) ?: return emptyList()

        val errors = root.optJSONArray("errors")
        if (errors != null && errors.toString().contains("PersistedQueryNotFound")) {
            Log.w(TAG, "Spotify home query hash rotated; triggering WebView refresh.")
            return null
        }

        return parseHomeRootJson(root)
    }

    private fun parseHomeRootJson(root: JSONObject): List<SpotifyHomeSection> {
        val rawSections = root.optJSONObject("data")
            ?.optJSONObject("home")
            ?.optJSONObject("sectionContainer")
            ?.optJSONObject("sections")
            ?.optJSONArray("items") ?: return emptyList()

        val result = mutableListOf<SpotifyHomeSection>()

        for (i in 0 until rawSections.length()) {
            val section = rawSections.optJSONObject(i) ?: continue
            val sectionData = section.optJSONObject("data")
            val sectionType = sectionData?.optString("__typename").orEmpty()

            val shelfTitle = sectionData?.optJSONObject("title")
                ?.optString("text")
                ?.trim()
                .orEmpty()
                .ifBlank {
                    if (sectionType == "HomeShortsSectionData") "Spotify Shortcuts"
                    else "Recommended For You"
                }

            val sectionItems = section.optJSONObject("sectionItems")
                ?.optJSONArray("items") ?: continue

            val shelfCards = mutableListOf<Album>()
            for (j in 0 until sectionItems.length()) {
                val contentWrapper = sectionItems.optJSONObject(j)
                    ?.optJSONObject("content") ?: continue
                val data = contentWrapper.optJSONObject("data") ?: continue
                val typeName = data.optString("__typename")

                if (typeName !in listOf("Playlist", "Album", "Artist")) continue

                val uri = data.optString("uri")
                val id = uri.substringAfterLast(":")
                val name = data.optString("name")
                    .ifBlank { data.optJSONObject("profile")?.optString("name").orEmpty() }
                    .trim()
                if (id.isBlank() || name.isBlank()) continue

                val subtitle = when (typeName) {
                    "Playlist" -> data.optString("description")
                        .replace(Regex("<[^>]*>"), "")
                        .trim()
                        .ifBlank { "Spotify Mix" }
                    "Album" -> {
                        val artistName = data.optJSONObject("artists")
                            ?.optJSONArray("items")
                            ?.optJSONObject(0)
                            ?.optJSONObject("profile")
                            ?.optString("name")
                            .orEmpty()
                        if (artistName.isNotBlank()) "Album • $artistName" else "Album"
                    }
                    "Artist" -> "Artist"
                    else -> "Spotify"
                }

                val coverSources = data.optJSONObject("images")
                    ?.optJSONArray("items")
                    ?.optJSONObject(0)
                    ?.optJSONArray("sources")
                    ?: data.optJSONObject("coverArt")?.optJSONArray("sources")
                    ?: data.optJSONObject("visuals")
                        ?.optJSONObject("avatarImage")
                        ?.optJSONArray("sources")

                var coverUrl = ""
                if (coverSources != null) {
                    for (k in 0 until coverSources.length()) {
                        val u = coverSources.optJSONObject(k)?.optString("url").orEmpty()
                        if (u.isNotBlank()) coverUrl = u
                    }
                }

                val idPrefix = when (typeName) {
                    "Album" -> "spotify_album_"
                    "Artist" -> "spotify_artist_"
                    else -> "spotify_"
                }

                shelfCards.add(
                    Album(
                        id = "$idPrefix$id",
                        title = name,
                        artist = subtitle,
                        coverUrl = coverUrl,
                        year = typeName
                    )
                )
            }

            if (shelfCards.isNotEmpty()) {
                result.add(
                    SpotifyHomeSection(
                        title = shelfTitle,
                        playlists = shelfCards.distinctBy { it.id }
                    )
                )
            }
        }

        return result
    }
}
