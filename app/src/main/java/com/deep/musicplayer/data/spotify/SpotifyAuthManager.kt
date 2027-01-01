package com.deep.musicplayer.data.spotify

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.Album
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.LyraHttpClient
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.SpotifyRepository
import com.deep.musicplayer.Track
import com.deep.musicplayer.ui.auth.clearSpotifyWebSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object SpotifySync {
    private const val TAG = "SpotifySync"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)

    fun start(context: Context, onComplete: ((Int) -> Unit)? = null) {
        val appCtx = context.applicationContext
        if (System.currentTimeMillis() < SpotifyAuthManager.rateLimitedUntil) {
            val remainingSec = (SpotifyAuthManager.rateLimitedUntil - System.currentTimeMillis()) / 1000L
            val hours = (remainingSec / 3600).coerceAtLeast(1)
            val msg = "Spotify rate limited. Try again in ${hours}h."
            Log.w(TAG, msg)
            scope.launch(Dispatchers.Main) {
                Toast.makeText(appCtx, msg, Toast.LENGTH_LONG).show()
                onComplete?.invoke(0)
            }
            return
        }

        if (!running.compareAndSet(false, true)) {
            Log.d(TAG, "Spotify sync is already running, ignoring duplicate request.")
            scope.launch(Dispatchers.Main) { onComplete?.invoke(0) }
            return
        }

        scope.launch {
            try {
                val count = SpotifyAuthManager.syncSpotifyUserLibrary(appCtx)
                withContext(Dispatchers.Main) { onComplete?.invoke(count) }
            } finally {
                running.set(false)
            }
        }
    }
}

object SpotifyAuthManager {
    private const val TAG = "SpotifyAuthManager"
    private const val PREF_NAME = "spotify_auth_prefs"
    private const val KEY_COOKIES = "spotify_cookies"
    private const val KEY_SP_DC = "spotify_sp_dc"
    private const val KEY_ACCESS_TOKEN = "spotify_access_token"
    private const val KEY_EXPIRY_TIME = "spotify_expiry_time"
    private const val KEY_USER_NAME = "spotify_user_name"
    private const val KEY_USER_AVATAR = "spotify_user_avatar"
    private const val KEY_RATE_LIMITED_UNTIL = "spotify_rate_limited_until"
    private const val KEY_LIKED_HASH = "spotify_liked_tracks_hash"
    private const val KEY_HOME_HASH = "spotify_home_hash"
    private const val KEY_CANVAS_HASH = "spotify_canvas_hash"
    internal const val HASH_CANVAS = "575138ab27cd5c1b3e54da54d0a7cc8d85485402de26340c2145f0f6bb5e7a9f"
    private const val CANVAS_HASH_REFRESH_COOLDOWN_MS = 10 * 60 * 1000L
    private val SHA256_HEX_REGEX = Regex("^[a-fA-F0-9]{64}$")

    @Volatile private var likedTracksHash: String = HASH_FETCH_LIBRARY_TRACKS
    @Volatile internal var homeHash: String = "eb3fba2d388cf4fc4d69681757a58584d9538a3b515ea742e9cc9465807340be"
        private set

    @Volatile internal var canvasHash: String = HASH_CANVAS
        private set

    @Volatile private var lastCanvasHashRefreshMs: Long = 0L

    internal const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
    internal const val APP_VERSION = "1.2.45.454.g5619141f"
    internal const val DEFAULT_CLIENT_ID = "65b708073fc0480ea92a077233ca87bd"
    internal const val PATHFINDER_URL = "https://api-partner.spotify.com/pathfinder/v1/query"

    // Pathfinder Persisted Query Hashes
    internal const val HASH_LIBRARY_V3 = "17d801ba80f3a3d7405966641818c334fe32158f97e9e8b38f1a92f764345df9"
    internal const val HASH_FETCH_LIBRARY_TRACKS = "131a15889485360271128489803f78979f9a7813767710a00a08415210b3c1b3"
    internal const val HASH_FETCH_PLAYLIST = "19ff1327c29e99c208c86d7a9d8f1929cfdf3d3202a0ff4253c821f1901aa94d"

    internal val sharedClient: OkHttpClient = LyraHttpClient.base.newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var appContext: Context? = null
    private val harvestMutex = Mutex()

    @Volatile var clientId: String? = null
        private set

    @Volatile private var clientToken: String? = null
    @Volatile private var clientTokenExpiry: Long = 0L

    @Volatile var rateLimitedUntil: Long = 0L
        private set

    var isLoggedIn by mutableStateOf(false)
        private set
    var userName by mutableStateOf<String?>(null)
        private set
    var userAvatar by mutableStateOf<String?>(null)
        private set
    var spDcCookie by mutableStateOf<String?>(null)
        private set
    var rawCookies by mutableStateOf<String?>(null)
        private set
    var lastSyncError by mutableStateOf<String?>(null)
        private set

    @Volatile private var accessToken: String? = null
    @Volatile private var tokenExpiryTime: Long = 0L

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        rawCookies = prefs.getString(KEY_COOKIES, null)
        spDcCookie = prefs.getString(KEY_SP_DC, null)
        accessToken = prefs.getString(KEY_ACCESS_TOKEN, null)
        tokenExpiryTime = prefs.getLong(KEY_EXPIRY_TIME, 0L)
        userName = prefs.getString(KEY_USER_NAME, null)
        userAvatar = prefs.getString(KEY_USER_AVATAR, null)
        rateLimitedUntil = prefs.getLong(KEY_RATE_LIMITED_UNTIL, 0L)
        likedTracksHash = prefs.getString(KEY_LIKED_HASH, HASH_FETCH_LIBRARY_TRACKS) ?: HASH_FETCH_LIBRARY_TRACKS
        homeHash = prefs.getString(KEY_HOME_HASH, homeHash) ?: homeHash
        canvasHash = prefs.getString(KEY_CANVAS_HASH, HASH_CANVAS) ?: HASH_CANVAS
        isLoggedIn = !spDcCookie.isNullOrBlank() || (!accessToken.isNullOrBlank() && System.currentTimeMillis() < tokenExpiryTime)
    }

    fun hasSpDc(cookies: String?): Boolean = !cookies.isNullOrBlank() && cookies.contains("sp_dc=")

    fun extractSpDc(cookies: String?): String? {
        if (cookies.isNullOrBlank()) return null
        return cookies.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("sp_dc=") }
            ?.substringAfter("sp_dc=")
            ?.substringBefore(";")
            ?.trim()
    }

    fun saveSession(
        context: Context,
        cookies: String,
        token: String?,
        name: String?,
        avatar: String?,
        expiresInSeconds: Long = 3600L,
        exactExpiryMs: Long? = null
    ) {
        appContext = context.applicationContext
        rawCookies = cookies
        val extractedSpDc = extractSpDc(cookies) ?: cookies.trim().removePrefix("sp_dc=").substringBefore(";").trim()
        spDcCookie = extractedSpDc
        if (!token.isNullOrBlank()) {
            accessToken = token
            tokenExpiryTime = exactExpiryMs?.takeIf { it > System.currentTimeMillis() }
                ?: (System.currentTimeMillis() + (expiresInSeconds * 1000L))
        }
        userName = name
        userAvatar = avatar
        rateLimitedUntil = 0L
        isLoggedIn = true

        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COOKIES, cookies)
            .putString(KEY_SP_DC, extractedSpDc)
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putLong(KEY_EXPIRY_TIME, tokenExpiryTime)
            .putString(KEY_USER_NAME, userName)
            .putString(KEY_USER_AVATAR, userAvatar)
            .remove(KEY_RATE_LIMITED_UNTIL)
            .apply()
    }

    internal fun invalidateAccessToken() {
        accessToken = null
        tokenExpiryTime = 0L
        appContext?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.remove(KEY_ACCESS_TOKEN)
            ?.remove(KEY_EXPIRY_TIME)
            ?.apply()
    }

    fun logout(context: Context) {
        isLoggedIn = false
        userName = null
        userAvatar = null
        spDcCookie = null
        rawCookies = null
        accessToken = null
        tokenExpiryTime = 0L
        clientId = null
        clientToken = null
        clientTokenExpiry = 0L
        rateLimitedUntil = 0L
        lastSyncError = null
        lastCapturedHomeJson = null
        canvasHash = HASH_CANVAS
        lastCanvasHashRefreshMs = 0L
        SpotifyCanvasVault.clearVault()
        SpotifyCanvasProvider.clearCache()
        SpotifyTrackMatcher.clearCache()
        SpotifyRepository.clearCache()
        runCatching { clearSpotifyWebSession() }

        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    internal suspend fun refreshHomeHash(): Boolean = withContext(Dispatchers.IO) {
        val dc = spDcCookie?.trim()?.removePrefix("sp_dc=")?.substringBefore(";")?.trim()
            ?: extractSpDc(rawCookies)
        val ctx = appContext ?: return@withContext false
        if (dc.isNullOrBlank()) return@withContext false

        harvestMutex.withLock {
            val h = withContext(Dispatchers.Main) { harvest(ctx, dc) }
            if (h != null) {
                accessToken = h.first
                tokenExpiryTime = h.second
                clientId = h.third
                withContext(Dispatchers.Main) {
                    saveSession(ctx, rawCookies ?: "sp_dc=$dc", accessToken, userName, userAvatar, exactExpiryMs = h.second)
                }
                return@withContext true
            }
            false
        }
    }

    internal suspend fun refreshCanvasHash(spotifyTrackId: String? = null): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now - lastCanvasHashRefreshMs < CANVAS_HASH_REFRESH_COOLDOWN_MS) {
            return@withContext false
        }

        val dc = spDcCookie?.trim()?.removePrefix("sp_dc=")?.substringBefore(";")?.trim()
            ?: extractSpDc(rawCookies)
        val ctx = appContext ?: return@withContext false
        if (dc.isNullOrBlank()) return@withContext false

        val previousHash = canvasHash
        val targetUrl = if (!spotifyTrackId.isNullOrBlank()) {
            "https://open.spotify.com/track/$spotifyTrackId"
        } else {
            "https://open.spotify.com/"
        }

        harvestMutex.withLock {
            if (System.currentTimeMillis() - lastCanvasHashRefreshMs < CANVAS_HASH_REFRESH_COOLDOWN_MS) {
                return@withLock canvasHash != previousHash
            }
            lastCanvasHashRefreshMs = System.currentTimeMillis()

            val h = withContext(Dispatchers.Main) {
                harvest(ctx = ctx, dc = dc, targetUrl = targetUrl, waitForCanvas = true)
            }
            if (h != null) {
                accessToken = h.first
                tokenExpiryTime = h.second
                clientId = h.third
                withContext(Dispatchers.Main) {
                    saveSession(ctx, rawCookies ?: "sp_dc=$dc", accessToken, userName, userAvatar, exactExpiryMs = h.second)
                }
            }
            canvasHash != previousHash
        }
    }

    internal suspend fun getClientToken(): String? = withContext(Dispatchers.IO) {
        if (!clientToken.isNullOrBlank() && System.currentTimeMillis() < clientTokenExpiry) {
            return@withContext clientToken
        }
        val cId = clientId.takeIf { !it.isNullOrBlank() } ?: DEFAULT_CLIENT_ID
        try {
            val deviceId = UUID.randomUUID().toString().replace("-", "")
            val jsonBody = JSONObject().apply {
                put("client_data", JSONObject().apply {
                    put("client_version", APP_VERSION)
                    put("client_id", cId)
                    put("js_sdk_data", JSONObject().apply {
                        put("device_id", deviceId)
                        put("device_model", "unknown")
                        put("os", "windows")
                        put("os_version", "NT 10.0")
                    })
                })
            }
            val req = Request.Builder()
                .url("https://clienttoken.spotify.com/v1/clienttoken")
                .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))
                .addHeader("User-Agent", USER_AGENT)
                .addHeader("Accept", "application/json")
                .build()

            sharedClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && body.contains("granted_token")) {
                    val granted = JSONObject(body).optJSONObject("granted_token")
                    val token = granted?.optString("token")
                    val expires = granted?.optLong("expires_after_seconds", 7200L) ?: 7200L
                    if (!token.isNullOrBlank()) {
                        clientToken = token
                        clientTokenExpiry = System.currentTimeMillis() + (expires * 1000L) - 60_000L
                        return@withContext clientToken
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch client token: ${e.message}")
        }
        null
    }

    suspend fun fetchUserProfile(token: String): Pair<String?, String?>? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://api.spotify.com/v1/me")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("User-Agent", USER_AGENT)
                .build()

            sharedClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val json = JSONObject(body)
                        val name = json.optString("display_name").ifBlank { json.optString("id") }
                        val images = json.optJSONArray("images")
                        var avatarUrl = ""
                        if (images != null && images.length() > 0) {
                            for (i in 0 until images.length()) {
                                val u = images.optJSONObject(i)?.optString("url").orEmpty()
                                if (u.isNotBlank()) {
                                    avatarUrl = u
                                    break
                                }
                            }
                        }
                        if (name.isNotBlank()) {
                            return@withContext Pair(name, avatarUrl.ifBlank { null })
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Spotify fetchUserProfile error: ${e.message}")
        }
        null
    }

    suspend fun getValidAccessToken(): String? = withContext(Dispatchers.IO) {
        if (!accessToken.isNullOrBlank() && System.currentTimeMillis() < (tokenExpiryTime - 30_000L)) {
            if (userName.isNullOrBlank() || userAvatar.isNullOrBlank()) {
                val tok = accessToken!!
                fetchUserProfile(tok)?.let { (name, avatar) ->
                    if (name != null) userName = name
                    if (avatar != null) userAvatar = avatar
                    appContext?.let { ctx ->
                        withContext(Dispatchers.Main) {
                            saveSession(ctx, rawCookies ?: "", accessToken, userName, userAvatar)
                        }
                    }
                }
            }
            return@withContext accessToken
        }

        val dc = spDcCookie?.trim()?.removePrefix("sp_dc=")?.substringBefore(";")?.trim()
            ?: extractSpDc(rawCookies)
        if (dc.isNullOrBlank()) return@withContext null

        harvestMutex.withLock {
            if (!accessToken.isNullOrBlank() && System.currentTimeMillis() < (tokenExpiryTime - 30_000L)) {
                return@withLock accessToken
            }

            // Fast path: Mint token directly via HTTP using sp_dc cookie
            mintTokenOverHttp(dc)?.let { (tok, exp, cId) ->
                accessToken = tok
                tokenExpiryTime = exp
                clientId = cId
                val profile = fetchUserProfile(tok)
                appContext?.let { ctx ->
                    withContext(Dispatchers.Main) {
                        saveSession(
                            ctx,
                            rawCookies ?: "sp_dc=$dc",
                            tok,
                            profile?.first ?: userName,
                            profile?.second ?: userAvatar,
                            exactExpiryMs = exp
                        )
                    }
                }
                return@withLock accessToken
            }

            // Fallback path: Headless WebView harvest if Spotify requires JS challenge
            val ctx = appContext ?: return@withLock null
            val harvested = withContext(Dispatchers.Main) { harvest(ctx, dc) }
            if (harvested == null) {
                lastSyncError = "Spotify token harvest failed or timed out."
                Log.w(TAG, lastSyncError!!)
                return@withLock null
            }

            accessToken = harvested.first
            tokenExpiryTime = harvested.second
            clientId = harvested.third
            val profile = fetchUserProfile(harvested.first)
            withContext(Dispatchers.Main) {
                saveSession(
                    ctx,
                    rawCookies ?: "sp_dc=$dc",
                    harvested.first,
                    profile?.first ?: userName,
                    profile?.second ?: userAvatar,
                    exactExpiryMs = harvested.second
                )
            }
            accessToken
        }
    }

    private fun mintTokenOverHttp(dc: String): Triple<String, Long, String?>? {
        return try {
            val req = Request.Builder()
                .url("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
                .addHeader("User-Agent", USER_AGENT)
                .addHeader("Accept", "application/json")
                .addHeader("Cookie", "sp_dc=$dc")
                .build()

            sharedClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string().orEmpty())
                val tok = json.optString("accessToken")
                if (tok.isBlank() || json.optBoolean("isAnonymous", true)) return null
                val exp = json.optLong("accessTokenExpirationTimestampMs", 0L)
                    .takeIf { it > System.currentTimeMillis() }
                    ?: (System.currentTimeMillis() + 3_600_000L)
                Triple(tok, exp, json.optString("clientId").ifBlank { DEFAULT_CLIENT_ID })
            }
        } catch (_: Exception) {
            null
        }
    }

    @Volatile internal var lastCapturedHomeJson: String? = null
        private set

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun harvest(
        ctx: Context,
        dc: String,
        targetUrl: String = "https://open.spotify.com/",
        waitForCanvas: Boolean = false,
        waitForLiked: Boolean = false,
    ): Triple<String, Long, String?>? {
        val tokenDeferred = CompletableDeferred<Triple<String, Long, String?>?>()
        val homeDeferred = CompletableDeferred<Boolean>()
        val canvasDeferred = CompletableDeferred<Boolean>()
        val likedDeferred = CompletableDeferred<Boolean>()

        val cm = CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setCookie("https://open.spotify.com/", "sp_dc=$dc; Domain=.spotify.com; Path=/; Secure")
            setCookie("https://accounts.spotify.com/", "sp_dc=$dc; Domain=.spotify.com; Path=/; Secure")
            flush()
        }

        var wv: WebView? = null
        return try {
            wv = WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = USER_AGENT
                cm.setAcceptThirdPartyCookies(this, true)
                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onTokenPayload(p: String?) {
                        if (p.isNullOrBlank() || tokenDeferred.isCompleted) return
                        runCatching {
                            val o = JSONObject(p)
                            val t = o.optString("accessToken")
                            if (t.isBlank() || o.optBoolean("isAnonymous", false)) return
                            val exp = o.optLong("accessTokenExpirationTimestampMs", 0L)
                                .takeIf { it > System.currentTimeMillis() }
                                ?: (System.currentTimeMillis() + 3_600_000L)
                            tokenDeferred.complete(
                                Triple(t, exp, o.optString("clientId").ifBlank { DEFAULT_CLIENT_ID })
                            )
                        }
                    }

                    @JavascriptInterface
                    fun onHomePayloadCaptured(jsonBody: String?, hash: String?) {
                        if (!hash.isNullOrBlank() && SHA256_HEX_REGEX.matches(hash)) {
                            val clean = hash.lowercase()
                            homeHash = clean
                            appContext?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                                ?.edit()?.putString(KEY_HOME_HASH, clean)?.apply()
                        }
                        if (!jsonBody.isNullOrBlank() && jsonBody.contains("\"home\"")) {
                            lastCapturedHomeJson = jsonBody
                            Log.d(TAG, "Captured live Spotify Home JSON (${jsonBody.length} bytes)!")
                            if (!homeDeferred.isCompleted) homeDeferred.complete(true)
                        }
                    }

                    @JavascriptInterface
                    fun onLikedHashCaptured(hash: String?) {
                        if (!hash.isNullOrBlank() && SHA256_HEX_REGEX.matches(hash)) {
                            val clean = hash.lowercase()
                            likedTracksHash = clean
                            appContext?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                                ?.edit()?.putString(KEY_LIKED_HASH, clean)?.apply()
                            if (!likedDeferred.isCompleted) likedDeferred.complete(true)
                        }
                    }

                    @JavascriptInterface
                    fun onCanvasHashCaptured(hash: String?) {
                        if (!hash.isNullOrBlank() && SHA256_HEX_REGEX.matches(hash)) {
                            val clean = hash.lowercase()
                            if (clean != canvasHash) {
                                Log.i(TAG, "Captured rotated Spotify Canvas sha256Hash: $clean")
                            }
                            canvasHash = clean
                            appContext?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                                ?.edit()?.putString(KEY_CANVAS_HASH, clean)?.apply()
                            if (!canvasDeferred.isCompleted) canvasDeferred.complete(true)
                        }
                    }
                }, "SpotifyBridge")
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(v: WebView, u: String?, f: Bitmap?) {
                        v.evaluateJavascript(HOOK, null)
                    }

                    override fun onPageFinished(v: WebView, u: String?) {
                        v.evaluateJavascript(HOOK, null)
                    }
                }
                loadUrl(targetUrl)
            }

            val tokenResult = withTimeoutOrNull(15_000L) { tokenDeferred.await() }
            if (waitForCanvas && !canvasDeferred.isCompleted) {
                withTimeoutOrNull(8_000L) { canvasDeferred.await() }
            } else if (waitForLiked && !likedDeferred.isCompleted) {
                withTimeoutOrNull(8_000L) { likedDeferred.await() }
            } else if (tokenResult != null && !homeDeferred.isCompleted) {
                withTimeoutOrNull(6_000L) { homeDeferred.await() }
            }
            tokenResult
        } finally {
            runCatching {
                wv?.removeJavascriptInterface("SpotifyBridge")
                wv?.stopLoading()
                wv?.destroy()
            }
        }
    }

    private val HOOK = """
    (function(){
      if (window.__hk) return; window.__hk = true;

      var repTok = function(b){
        try { SpotifyBridge.onTokenPayload(b); } catch(e){}
      };

      var extractOpAndHash = function(u, reqBody){
        var op = "", hash = "";
        try {
          var s = String(u || "");
          var om = s.match(/[?&]operationName=([^&]+)/);
          if (om) op = decodeURIComponent(om[1]);
          var hm = s.match(/sha256Hash(?:%22%3A%22|":")([a-fA-F0-9]{64})/);
          if (hm) hash = hm[1];

          if ((!op || !hash) && typeof reqBody === "string" && reqBody.indexOf("sha256Hash") !== -1) {
            try {
              var j = JSON.parse(reqBody);
              if (!op && j && j.operationName) op = String(j.operationName);
              if (!hash && j && j.extensions && j.extensions.persistedQuery && j.extensions.persistedQuery.sha256Hash) {
                hash = String(j.extensions.persistedQuery.sha256Hash);
              }
            } catch(_) {
              var om2 = reqBody.match(/"operationName"\s*:\s*"([^"]+)"/);
              var hm2 = reqBody.match(/"sha256Hash"\s*:\s*"([a-fA-F0-9]{64})"/);
              if (!op && om2) op = om2[1];
              if (!hash && hm2) hash = hm2[1];
            }
          }
        } catch(e){}
        return { op: op, hash: hash };
      };

      var reportHashes = function(u, reqBody){
        var info = extractOpAndHash(u, reqBody);
        if (!info.hash) return info;
        try {
          if (info.op === "canvas") SpotifyBridge.onCanvasHashCaptured(info.hash);
          else if (info.op === "fetchLibraryTracks") SpotifyBridge.onLikedHashCaptured(info.hash);
        } catch(e){}
        return info;
      };

      var repHome = function(b, u, reqBody){
        try {
          var info = extractOpAndHash(u, reqBody);
          SpotifyBridge.onHomePayloadCaptured(b, info.hash || "");
        } catch(e){}
      };

      var isTok = function(u){
        var s = String(u || "");
        return s.indexOf('/api/token') !== -1 || s.indexOf('get_access_token') !== -1;
      };
      var isPathfinder = function(u){
        return String(u || "").indexOf('/pathfinder/') !== -1;
      };

      var of = window.fetch;
      if (of) window.fetch = function(i, n){
        var u = (i && i.url) ? i.url : i;
        var reqBody = (n && typeof n.body === "string") ? n.body : "";
        var info = isPathfinder(u) ? reportHashes(u, reqBody) : { op: "", hash: "" };
        var r = of.apply(this, arguments);
        if (isTok(u)) {
          r.then(function(x){ x.clone().text().then(repTok).catch(function(){}); }).catch(function(){});
        }
        if (info.op === "home" || String(u || "").indexOf('operationName=home') !== -1) {
          r.then(function(x){ x.clone().text().then(function(b){ repHome(b, u, reqBody); }).catch(function(){}); }).catch(function(){});
        }
        return r;
      };

      var oo = XMLHttpRequest.prototype.open;
      XMLHttpRequest.prototype.open = function(m, u){
        this.__u = u;
        return oo.apply(this, arguments);
      };
      var os = XMLHttpRequest.prototype.send;
      XMLHttpRequest.prototype.send = function(body){
        var x = this;
        var reqBody = (typeof body === "string") ? body : "";
        var info = isPathfinder(x.__u) ? reportHashes(x.__u, reqBody) : { op: "", hash: "" };
        x.addEventListener('load', function(){
          if (isTok(x.__u)) repTok(x.responseText);
          if (info.op === "home" || String(x.__u || "").indexOf('operationName=home') !== -1) {
            repHome(x.responseText, x.__u, reqBody);
          }
        });
        return os.apply(this, arguments);
      };
    })();
    """.trimIndent()

    internal suspend fun queryPathfinder(
        operationName: String,
        sha256Hash: String,
        variablesJson: String,
        token: String
    ): JSONObject? = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() < rateLimitedUntil) {
            val hours = ((rateLimitedUntil - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(1)
            lastSyncError = "Spotify rate limited. Try again in ${hours}h."
            return@withContext null
        }

        val cToken = getClientToken()
        val extensions = """{"persistedQuery":{"version":1,"sha256Hash":"$sha256Hash"}}"""

        val httpUrl = PATHFINDER_URL.toHttpUrl().newBuilder()
            .addQueryParameter("operationName", operationName)
            .addQueryParameter("variables", variablesJson)
            .addQueryParameter("extensions", extensions)
            .build()

        repeat(3) { attempt ->
            val reqBuilder = Request.Builder()
                .url(httpUrl)
                .header("Authorization", "Bearer $token")
                .header("User-Agent", USER_AGENT)
                .header("App-platform", "WebPlayer")
                .header("spotify-app-version", APP_VERSION)
                .header("Accept", "application/json")

            if (!cToken.isNullOrBlank()) {
                reqBuilder.header("client-token", cToken)
            }

            try {
                sharedClient.newCall(reqBuilder.build()).execute().use { r ->
                    val body = r.body?.string().orEmpty()
                    when {
                        r.isSuccessful -> return@withContext JSONObject(body.ifBlank { "{}" })
                        r.code == 429 -> {
                            val wait = r.header("Retry-After")?.toLongOrNull() ?: 5L
                            if (wait > 30) {
                                val hours = (wait / 3600).coerceAtLeast(1)
                                lastSyncError = "Spotify rate limited. Try again in ${hours}h."
                                rateLimitedUntil = System.currentTimeMillis() + (wait * 1000L)
                                appContext?.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                                    ?.edit()
                                    ?.putLong(KEY_RATE_LIMITED_UNTIL, rateLimitedUntil)
                                    ?.apply()
                                return@withContext null
                            }
                            delay(wait * 1000L)
                        }
                        r.code == 401 -> {
                            invalidateAccessToken()
                            return@withContext null
                        }
                        else -> {
                            lastSyncError = "Pathfinder $operationName HTTP ${r.code}: ${body.take(120)}"
                            return@withContext null
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (attempt == 2) {
                    lastSyncError = "Network error: ${e.message}"
                    return@withContext null
                }
            }
        }
        null
    }

    /**
     * Parses track nodes returned by Pathfinder (`fetchPlaylist` and `fetchLibraryTracks`).
     */
    internal fun parsePathfinderTrack(data: JSONObject): Track? {
        val uri = data.optString("uri")
        val id = data.optString("id").ifBlank { uri.substringAfterLast(":") }
        val title = data.optString("name").ifBlank { data.optString("title") }.trim()
        if (id.isBlank() || title.isBlank()) return null

        val artistsArr = data.optJSONObject("artists")?.optJSONArray("items")
            ?: data.optJSONArray("artists")
        val artistNames = mutableListOf<String>()
        if (artistsArr != null) {
            for (j in 0 until artistsArr.length()) {
                val aObj = artistsArr.optJSONObject(j) ?: continue
                val aName = aObj.optJSONObject("profile")?.optString("name")
                    ?.ifBlank { null }
                    ?: aObj.optString("name")
                    ?: aObj.optString("profileName")
                if (!aName.isNullOrBlank()) artistNames.add(aName)
            }
        }

        val coverUrl = data.optJSONObject("albumOfTrack")
            ?.optJSONObject("coverArt")
            ?.optJSONArray("sources")
            ?.let { sources ->
                var best = ""
                for (k in 0 until sources.length()) {
                    val url = sources.optJSONObject(k)?.optString("url").orEmpty()
                    if (url.isNotBlank()) best = url
                }
                best
            }
            ?: data.optJSONObject("album")?.optJSONArray("images")?.optJSONObject(0)?.optString("url")
            ?: ""

        val durationMs = data.optJSONObject("duration")
            ?.optLong("totalMilliseconds", 0L)
            ?: data.optLong("duration_ms", 0L)

        return Track(
            id = "spotify_$id",
            title = title,
            artist = if (artistNames.isNotEmpty()) artistNames.joinToString(", ") else "Spotify Artist",
            thumbnailUrl = coverUrl,
            durationMs = durationMs
        )
    }

    /**
     * Syncs user's Spotify Liked Songs and Playlists via Pathfinder GraphQL.
     */
    suspend fun syncSpotifyUserLibrary(context: Context): Int = withContext(Dispatchers.IO) {
        lastSyncError = null

        val token = getValidAccessToken() ?: run {
            if (lastSyncError == null) lastSyncError = "Spotify session token is unavailable."
            return@withContext 0
        }

        var totalSynced = 0

        // 1. Fetch all Liked Songs via Pathfinder `fetchLibraryTracks`
        val liked = fetchLikedSongs()
        if (liked.isNotEmpty()) {
            totalSynced += liked.size
        }

        if (System.currentTimeMillis() < rateLimitedUntil) {
            return@withContext totalSynced
        }

        // 2. Fetch all User Playlists via Pathfinder `libraryV3`
        val albums = fetchAllPlaylistsPathfinder(token).toMutableList()
        if (liked.isNotEmpty()) {
            val likedCover = liked.firstOrNull()?.thumbnailUrl.orEmpty()
            albums.add(
                0,
                Album(
                    id = "spotify_liked",
                    title = "Liked Songs",
                    artist = userName ?: "Your Favorites",
                    coverUrl = likedCover,
                    year = "Spotify",
                    tracks = liked
                )
            )
        }

        if (albums.isNotEmpty()) {
            val uniqueAlbums = albums.distinctBy { it.id }
            withContext(Dispatchers.Main) {
                PlaylistManager.syncFromYouTube(uniqueAlbums)
            }
            totalSynced += uniqueAlbums.size
        }

        if (totalSynced == 0 && lastSyncError == null) {
            lastSyncError = "No playlists or liked songs found on Spotify account."
        }

        // 3. Pre-warm entire Spotify Home Screen shelves (Playlists, Albums, Artists)
        try {
            val homeSections = SpotifyRepository.getHomeScreenSections(forceRefresh = true)
            totalSynced += homeSections.sumOf { it.playlists.size }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch Spotify home shelves during sync: ${e.message}")
        }

        runCatching {
            SpotifyCanvasVault.syncAllLibraryCanvases(
                context = context,
                playlists = PlaylistManager.playlists.value,
                likedTracks = LikedSongsManager.likedTracks.value,
            )
        }

        totalSynced
    }

    suspend fun fetchLikedSongs(): List<Track> = withContext(Dispatchers.IO) {
        val token = getValidAccessToken() ?: return@withContext emptyList()
        val firstAttempt = fetchAllLikedTracksPathfinder(token, retried = false)
        if (firstAttempt.isNotEmpty()) return@withContext firstAttempt

        // If the hash was stale, force one WebView harvest on /collection/tracks to capture the new hash
        val dc = spDcCookie?.trim()?.removePrefix("sp_dc=")?.substringBefore(";")?.trim()
            ?: extractSpDc(rawCookies)
        val ctx = appContext
        if (!dc.isNullOrBlank() && ctx != null) {
            harvestMutex.withLock {
                withContext(Dispatchers.Main) {
                    harvest(
                        ctx = ctx,
                        dc = dc,
                        targetUrl = "https://open.spotify.com/collection/tracks",
                        waitForLiked = true
                    )
                }
            }
            val freshToken = getValidAccessToken() ?: token
            return@withContext fetchAllLikedTracksPathfinder(freshToken, retried = true)
        }
        emptyList()
    }

    suspend fun refreshUserPlaylists(): List<Album>? = withContext(Dispatchers.IO) {
        lastSyncError = null
        if (System.currentTimeMillis() < rateLimitedUntil) {
            val hours = ((rateLimitedUntil - System.currentTimeMillis()) / 3_600_000L).coerceAtLeast(1)
            lastSyncError = "Spotify rate limited. Try again in ${hours}h."
            return@withContext null
        }

        val token = getValidAccessToken() ?: run {
            if (lastSyncError == null) lastSyncError = "Spotify session token is unavailable."
            return@withContext null
        }
        val albums = fetchAllPlaylistsPathfinder(token)
        if (lastSyncError != null) return@withContext null

        withContext(Dispatchers.Main) {
            PlaylistManager.replaceSpotifyPlaylists(albums)
        }
        albums
    }

    private suspend fun fetchAllLikedTracksPathfinder(token: String, retried: Boolean = false): List<Track> {
        val out = mutableListOf<Track>()
        var offset = 0
        val limit = 50

        while (true) {
            val variables = """{"offset":$offset,"limit":$limit}"""
            val root = queryPathfinder("fetchLibraryTracks", likedTracksHash, variables, token) ?: break

            val errors = root.optJSONArray("errors")
            if (errors != null && errors.toString().contains("PersistedQueryNotFound")) {
                Log.w(TAG, "Liked tracks hash expired (retried=$retried)")
                return emptyList()
            }

            val data = root.optJSONObject("data") ?: break
            val me = data.optJSONObject("me") ?: break
            val tracksRoot = me.optJSONObject("library")?.optJSONObject("tracks")
                ?: me.optJSONObject("libraryTracks")
                ?: me.optJSONObject("tracks")
                ?: data.optJSONObject("library")?.optJSONObject("tracks")
                ?: break

            val items = tracksRoot.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val entry = items.optJSONObject(i) ?: continue
                val trackObj = entry.optJSONObject("track") ?: continue
                val trackData = trackObj.optJSONObject("data")
                    ?: trackObj.optJSONObject("_data")
                    ?: trackObj
                parsePathfinderTrack(trackData)?.let(out::add)
            }

            val total = tracksRoot.optInt("totalCount", 0)
            offset += items.length()
            if (items.length() == 0 || offset >= total) break
        }
        return out.distinctBy { it.id }
    }

    private suspend fun fetchAllPlaylistsPathfinder(token: String): List<Album> {
        val out = mutableListOf<Album>()
        var offset = 0
        val limit = 50

        while (true) {
            val variables = """{"filters":["Playlists"],"order":null,"textFilter":"","features":["LIKED_SONGS","YOUR_EPISODES"],"limit":$limit,"offset":$offset,"flatten":true,"expandedFolders":[],"folderUri":null,"includeFoldersWhenFlattening":false}"""
            val root = queryPathfinder("libraryV3", HASH_LIBRARY_V3, variables, token) ?: break

            val data = root.optJSONObject("data") ?: break
            val me = data.optJSONObject("me") ?: break
            val libRoot = me.optJSONObject("libraryV3")
                ?: me.optJSONObject("library")
                ?: data.optJSONObject("libraryV3")
                ?: break

            val items = libRoot.optJSONArray("items") ?: break
            for (i in 0 until items.length()) {
                val entry = items.optJSONObject(i) ?: continue
                val itemData = entry.optJSONObject("item")?.optJSONObject("data")
                    ?: entry.optJSONObject("data")
                    ?: entry
                val typeName = itemData.optString("__typename")
                if (typeName != "Playlist" && typeName != "Collection" && typeName != "Folder" && typeName != "") continue

                val uri = itemData.optString("uri")
                val id = uri.substringAfterLast(":")
                val name = itemData.optString("name").ifBlank { itemData.optString("title") }.trim()
                if (id.isBlank() || name.isBlank()) continue

                val imagesArray = itemData.optJSONObject("images")?.optJSONArray("items")
                    ?: itemData.optJSONArray("images")

                var coverUrl = ""
                if (imagesArray != null && imagesArray.length() > 0) {
                    val firstImg = imagesArray.optJSONObject(0)
                    val sources = firstImg?.optJSONArray("sources")
                    if (sources != null && sources.length() > 0) {
                        coverUrl = sources.optJSONObject(0)?.optString("url").orEmpty()
                    } else {
                        coverUrl = firstImg?.optString("url").orEmpty()
                    }
                }

                val ownerName = itemData.optJSONObject("ownerV2")
                    ?.optJSONObject("data")
                    ?.optString("name")
                    ?.ifBlank { null }
                    ?: itemData.optJSONObject("owner")?.optString("displayName")
                    ?: "Spotify"

                out.add(
                    Album(
                        id = "spotify_$id",
                        title = name,
                        artist = ownerName,
                        coverUrl = coverUrl,
                        year = "Spotify"
                    )
                )
            }

            val total = libRoot.optInt("totalCount", 0)
            offset += items.length()
            if (items.length() == 0 || offset >= total) break
        }
        return out
    }
}
