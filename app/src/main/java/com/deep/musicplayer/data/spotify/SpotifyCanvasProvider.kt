package com.deep.musicplayer.data.spotify

import android.util.Log
import com.deep.musicplayer.ui.player.CanvasMetadataSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class SpotifyCanvasLookup(
    val url: String?,
    val reason: String,
)

object SpotifyCanvasProvider {
    private const val TAG = "SpotifyCanvasProvider"
    private const val OPERATION_CANVAS = "canvas"
    private val SPCLIENT_HOSTS = listOf(
        "https://spclient.wg.spotify.com/canvaz-cache/v0/canvases",
        "https://gew4-spclient.spotify.com/canvaz-cache/v0/canvases",
    )

    private val SPOTIFY_ID_REGEX = Regex("^[A-Za-z0-9]{22}$")
    private val CANVAS_MP4_REGEX = Regex("""https://canvaz\.scdn\.co/[^\s"'\\<>]+\.mp4""")

    private val canvasCache = ConcurrentHashMap<String, SpotifyCanvasLookup>()
    private val trackIdCache = ConcurrentHashMap<String, String>()

    suspend fun getCanvasWithDiagnostics(
        trackId: String,
        title: String,
        artist: String,
    ): SpotifyCanvasLookup = withContext(Dispatchers.IO) {
        if (!SpotifyAuthManager.isLoggedIn) {
            return@withContext SpotifyCanvasLookup(null, "Sp:loggedOut")
        }

        val cacheKey = "${trackId}|${title.lowercase(Locale.ROOT)}|${artist.lowercase(Locale.ROOT)}"
        canvasCache[cacheKey]?.let { return@withContext it }

        val token = SpotifyAuthManager.getValidAccessToken() ?: run {
            return@withContext SpotifyCanvasLookup(null, "Sp:noToken")
        }

        val clean = CanvasMetadataSanitizer.sanitize(title, artist)
        val (candidateIds, idReason) = resolveSpotifyCandidateIds(trackId, clean.title, clean.primaryArtist, token)
        if (candidateIds.isEmpty()) {
            return@withContext SpotifyCanvasLookup(null, "$idReason[${clean.title.take(12)}]")
        }

        var lastReason = "noCanvas"
        for (spId in candidateIds.take(3)) {
            val trackUri = "spotify:track:$spId"
            val (pfUrl, pfReason) = fetchViaPathfinder(trackUri, spId, token, allowHashRefresh = true)
            if (!pfUrl.isNullOrBlank()) {
                val hit = SpotifyCanvasLookup(pfUrl, "Sp:PF")
                canvasCache[cacheKey] = hit
                return@withContext hit
            }
            val (spUrl, spReason) = fetchViaSpClientProtobuf(trackUri, token)
            if (!spUrl.isNullOrBlank()) {
                val hit = SpotifyCanvasLookup(spUrl, "Sp:Proto")
                canvasCache[cacheKey] = hit
                return@withContext hit
            }
            lastReason = "$pfReason/$spReason"
        }

        val miss = SpotifyCanvasLookup(null, "Sp:$lastReason")
        if (lastReason.contains("200-empty")) canvasCache[cacheKey] = miss
        return@withContext miss
    }

    private suspend fun fetchViaPathfinder(
        trackUri: String,
        spotifyTrackId: String,
        token: String,
        allowHashRefresh: Boolean,
    ): Pair<String?, String> {
        return try {
            val variables = JSONObject().put("trackUri", trackUri).toString()
            val root = SpotifyAuthManager.queryPathfinder(
                operationName = OPERATION_CANVAS,
                sha256Hash = SpotifyAuthManager.canvasHash,
                variablesJson = variables,
                token = token,
            ) ?: return null to "PF-null(${SpotifyAuthManager.lastSyncError?.take(18).orEmpty()})"

            val errors = root.optJSONArray("errors")
            if (errors != null && errors.toString().contains("PersistedQueryNotFound", ignoreCase = true)) {
                if (allowHashRefresh && SpotifyAuthManager.refreshCanvasHash(spotifyTrackId)) {
                    val freshToken = SpotifyAuthManager.getValidAccessToken() ?: token
                    return fetchViaPathfinder(trackUri, spotifyTrackId, freshToken, allowHashRefresh = false)
                }
                return null to "PF-badHash"
            }

            val direct = root.optJSONObject("data")
                ?.optJSONObject("trackUnion")
                ?.optJSONObject("canvas")
                ?.optString("url")
                ?.takeIf { it.startsWith("http") }

            val found = direct ?: extractCanvasUrlFromJson(root)
            if (found != null) found to "OK" else null to "PF-empty"
        } catch (e: Exception) {
            Log.w(TAG, "Pathfinder canvas failed: ${e.message}")
            null to "PF-err"
        }
    }

    private suspend fun fetchViaSpClientProtobuf(trackUri: String, token: String): Pair<String?, String> {
        val protoPayload = encodeEntityCanvazRequest(trackUri)
        val clientToken = SpotifyAuthManager.getClientToken()
        var lastStatus = "err"

        for (endpoint in SPCLIENT_HOSTS) {
            try {
                val reqBuilder = Request.Builder()
                    .url(endpoint)
                    .post(protoPayload.toRequestBody("application/x-protobuf".toMediaType()))
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/protobuf")
                    .header("User-Agent", SpotifyAuthManager.USER_AGENT)
                    .header("App-platform", "WebPlayer")
                    .header("spotify-app-version", SpotifyAuthManager.APP_VERSION)

                if (!clientToken.isNullOrBlank()) {
                    reqBuilder.header("client-token", clientToken)
                }

                SpotifyAuthManager.sharedClient.newCall(reqBuilder.build()).execute().use { resp ->
                    lastStatus = "${resp.code}"
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        val ascii = bytes?.let { String(it, Charsets.ISO_8859_1) }.orEmpty()
                        val url = CANVAS_MP4_REGEX.find(ascii)?.value
                        if (!url.isNullOrBlank()) return url to "OK"
                        return null to "200-empty"
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "spclient host $endpoint failed: ${e.message}")
                lastStatus = "netErr"
            }
        }
        return null to "sp-$lastStatus"
    }

    private suspend fun resolveSpotifyCandidateIds(
        trackId: String,
        cleanTitle: String,
        primaryArtist: String,
        token: String,
    ): Pair<List<String>, String> {
        val direct = trackId.removePrefix("spotify_").removePrefix("spotify:track:")
        if (SPOTIFY_ID_REGEX.matches(direct)) return listOf(direct) to "direct"

        if (cleanTitle.isBlank()) return emptyList<String>() to "Sp:blankTitle"

        val queries = buildList {
            if (primaryArtist.isNotBlank()) add("$cleanTitle $primaryArtist")
            add(cleanTitle) // Fallback if artist metadata was wrong/missing
        }.distinct()

        val clientToken = SpotifyAuthManager.getClientToken()
        var lastReason = "Sp:0hits"

        for (query in queries) {
            val httpUrl = "https://api.spotify.com/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("type", "track")
                .addQueryParameter("limit", "6")
                .build()

            val reqBuilder = Request.Builder()
                .url(httpUrl)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", SpotifyAuthManager.USER_AGENT)
                .header("App-platform", "WebPlayer")
                .header("spotify-app-version", SpotifyAuthManager.APP_VERSION)
                .header("Accept", "application/json")

            if (!clientToken.isNullOrBlank()) {
                reqBuilder.header("client-token", clientToken)
            }

            try {
                SpotifyAuthManager.sharedClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastReason = "Sp:search${resp.code}"
                        return@use
                    }
                    val items = JSONObject(resp.body?.string().orEmpty())
                        .optJSONObject("tracks")?.optJSONArray("items")
                    if (items == null || items.length() == 0) {
                        lastReason = "Sp:0hits"
                        return@use
                    }

                    val scored = mutableListOf<Pair<String, Int>>()
                    val targetArtist = primaryArtist.lowercase(Locale.ROOT)
                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        val id = item.optString("id")
                        if (!SPOTIFY_ID_REGEX.matches(id)) continue

                        var score = 0
                        if (CanvasMetadataSanitizer.isSameTitle(item.optString("name"), cleanTitle)) {
                            score += 50
                        }
                        val artistsArr = item.optJSONArray("artists")
                        if (artistsArr != null && targetArtist.isNotBlank()) {
                            for (j in 0 until artistsArr.length()) {
                                val a = artistsArr.optJSONObject(j)?.optString("name").orEmpty().lowercase(Locale.ROOT)
                                if (a.contains(targetArtist) || targetArtist.contains(a)) {
                                    score += 40
                                    break
                                }
                            }
                        }
                        // Slight preference for popular releases (more likely to have a Canvas)
                        score += item.optInt("popularity", 0) / 10
                        scored += id to score
                    }

                    val ranked = scored.sortedByDescending { it.second }.map { it.first }.distinct()
                    if (ranked.isNotEmpty()) {
                        return ranked to "searchOK"
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Spotify search exception for '$query': ${e.message}")
                lastReason = "Sp:searchErr"
            }
        }

        return emptyList<String>() to lastReason
    }

    private fun encodeEntityCanvazRequest(trackUri: String): ByteArray {
        val uriBytes = trackUri.toByteArray(Charsets.UTF_8)
        val entity = ByteArrayOutputStream().apply {
            write(0x0A)
            writeVarint(uriBytes.size)
            write(uriBytes)
        }.toByteArray()
        return ByteArrayOutputStream().apply {
            write(0x0A)
            writeVarint(entity.size)
            write(entity)
        }.toByteArray()
    }

    private fun ByteArrayOutputStream.writeVarint(value: Int) {
        var v = value
        while ((v and 0x7F.inv()) != 0) {
            write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        write(v and 0x7F)
    }

    private fun extractCanvasUrlFromJson(node: Any?): String? {
        when (node) {
            is String -> if (node.startsWith("https://canvaz.scdn.co/") && node.contains(".mp4")) return node
            is JSONObject -> node.keys().forEach { k -> extractCanvasUrlFromJson(node.opt(k))?.let { return it } }
            is JSONArray -> for (i in 0 until node.length()) extractCanvasUrlFromJson(node.opt(i))?.let { return it }
        }
        return null
    }


    fun clearCache() {
        canvasCache.clear()
        trackIdCache.clear()
    }
}
