===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyAuthManager.kt =====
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
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.SpotifyRepository
import com.deep.musicplayer.Track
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

    internal val sharedClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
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

    private var accessToken: String? = null
    private var tokenExpiryTime: Long = 0L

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
        expiresInSeconds: Long = 3600L
    ) {
        appContext = context.applicationContext
        rawCookies = cookies
        val extractedSpDc = extractSpDc(cookies) ?: cookies.trim().removePrefix("sp_dc=").substringBefore(";").trim()
        spDcCookie = extractedSpDc
        if (!token.isNullOrBlank()) {
            accessToken = token
            tokenExpiryTime = System.currentTimeMillis() + (expiresInSeconds * 1000L)
        }
        userName = name
        userAvatar = avatar
        isLoggedIn = true

        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COOKIES, cookies)
            .putString(KEY_SP_DC, extractedSpDc)
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putLong(KEY_EXPIRY_TIME, tokenExpiryTime)
            .putString(KEY_USER_NAME, userName)
            .putString(KEY_USER_AVATAR, userAvatar)
            .apply()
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
        canvasHash = HASH_CANVAS
        lastCanvasHashRefreshMs = 0L
        SpotifyCanvasVault.clearVault()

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
                saveSession(ctx, rawCookies ?: "sp_dc=$dc", accessToken, userName, userAvatar)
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
                saveSession(ctx, rawCookies ?: "sp_dc=$dc", accessToken, userName, userAvatar)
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
                    appContext?.let { saveSession(it, rawCookies ?: "", accessToken, userName, userAvatar) }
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
                fetchUserProfile(tok)?.let { (name, avatar) ->
                    if (name != null) userName = name
                    if (avatar != null) userAvatar = avatar
                }
                appContext?.let { saveSession(it, rawCookies ?: "sp_dc=$dc", accessToken, userName, userAvatar) }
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
            fetchUserProfile(harvested.first)?.let { (name, avatar) ->
                if (name != null) userName = name
                if (avatar != null) userAvatar = avatar
            }
            saveSession(ctx, rawCookies ?: "sp_dc=$dc", accessToken, userName, userAvatar)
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
    ): Triple<String, Long, String?>? {
        val tokenDeferred = CompletableDeferred<Triple<String, Long, String?>?>()
        val homeDeferred = CompletableDeferred<Boolean>()
        val canvasDeferred = CompletableDeferred<Boolean>()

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
                            accessToken = null
                            tokenExpiryTime = 0L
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
            withContext(Dispatchers.Main) { harvest(ctx, dc) }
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

===== END FILE: app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyAuthManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyCanvasProvider.kt =====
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

===== END FILE: app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyCanvasProvider.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyCanvasVault.kt =====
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
    private val songlinkClient = OkHttpClient.Builder()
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
    private val syncMutex = Mutex()
    private var cacheFile: File? = null
    @Volatile private var initialized = false
    @Volatile private var songlinkCooldownUntilMs = 0L

    fun init(context: Context) {
        if (initialized) return
        cacheFile = File(context.applicationContext.filesDir, CACHE_FILE_NAME)
        loadFromDisk()
        initialized = true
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
            cachedCanvasCount = bySpotifyId.size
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
                ytToSpotifyId.entries.removeIf { it.value.isBlank() }
            }

            val token = SpotifyAuthManager.getValidAccessToken()
            if (token.isNullOrBlank()) {
                lastCanvasSyncStatus = "No valid Spotify token"
                return@withLock
            }

            isSyncingCanvases = true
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
                        ?: ytToSpotifyId[t.id]?.takeIf { it.isNotBlank() }

                    if (knownSpId != null) {
                        if (!checkedMissIds.contains(knownSpId)) {
                            directTargets.putIfAbsent(
                                knownSpId,
                                CanvasBatchTarget(knownSpId, t.id, t.title, t.artist)
                            )
                        }
                    } else if (extractYouTubeId(t.id) != null && !ytToSpotifyId.containsKey(t.id)) {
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
                        lastCanvasSyncStatus = "spclient rejected ($status)"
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
                    lastCanvasSyncStatus = "Matching songs (${idx + 1}/${toMatch.size})..."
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
                        ytToSpotifyId[t.id] = ""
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
                cachedCanvasCount = bySpotifyId.size
                val remaining = (unmatchedYtTracks.size - toMatch.size).coerceAtLeast(0)
                lastCanvasSyncStatus = when {
                    lastHttpNote != "OK" -> "$cachedCanvasCount synced • $lastHttpNote"
                    songlinkThrottled -> "$cachedCanvasCount synced ($matchedCount matched, live playback active)"
                    remaining > 0 -> "$cachedCanvasCount synced (+$newlyFound new) • tap again or play any song"
                    else -> "$cachedCanvasCount canvases synced ($totalChecked checked)"
                }
                Log.i(TAG, "Canvas sync done: +$newlyFound new, $cachedCanvasCount total, ytMatched=$matchedCount/$totalChecked")
            } finally {
                isSyncingCanvases = false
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
            ?: ytToSpotifyId[trackId]?.takeIf { it.isNotBlank() }

        if (spId == null && extractYouTubeId(trackId) != null) {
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
                ytToSpotifyId[trackId] = ""
            }
        }

        if (spId.isNullOrBlank()) {
            return@withContext null to "Sp:noMatch"
        }

        val (foundMap, statusNote) = fetchBatchFromSpClient(listOf(spId), token)
        val matchedUrl = foundMap[spId]

        if (!matchedUrl.isNullOrBlank()) {
            recordCanvas(spId, trackId, title, artist, matchedUrl)
            cachedCanvasCount = bySpotifyId.size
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
        for ((idx, chunk) in chunks.withIndex()) {
            if (updateStatus) lastCanvasSyncStatus = "Fetching canvases (${idx + 1}/${chunks.size})..."
            val (foundMap, statusNote) = fetchBatchFromSpClient(
                spotifyIds = chunk.map { it.spotifyId },
                token = token,
            )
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
        runCatching {
            val root = JSONObject()
            fun mapToJson(m: Map<String, String>) = JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }
            root.put("byId", mapToJson(bySpotifyId))
            root.put("byTrackId", mapToJson(byTrackId))
            root.put("byMeta", mapToJson(byMetaKey))
            root.put("ytMap", mapToJson(ytToSpotifyId))

            val tmp = File(target.parentFile, "$CACHE_FILE_NAME.tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(target)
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

===== END FILE: app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyCanvasVault.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyTrackMatcher.kt =====
package com.deep.musicplayer.data.spotify

import android.util.Log
import com.deep.musicplayer.Track
import com.deep.musicplayer.YouTubeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object SpotifyTrackMatcher {
    private const val TAG = "SpotifyTrackMatcher"

    // In-memory cache: "spotify_<id>" -> resolved playable YouTube Track
    private val resolvedCache = ConcurrentHashMap<String, Track>()
    private val ytToSpotifyId = ConcurrentHashMap<String, String>()

    // Keywords that indicate non-original versions unless the Spotify title itself contains them
    private val UNWANTED_TAGS = listOf(
        "slowed", "reverb", "8d audio", "nightcore", "sped up",
        "karaoke", "instrumental", "cover", "live", "remix", "bass boosted", "lyrics"
    )

    /**
     * Resolves a Spotify Track into a playable YouTube Music Track.
     * If the track is already a playable non-Spotify track, returns it unchanged.
     */
    suspend fun resolvePlayableTrack(track: Track): Track? = withContext(Dispatchers.IO) {
        if (!track.id.startsWith("spotify_")) return@withContext track

        resolvedCache[track.id]?.let { return@withContext it }

        val cleanTitle = normalizeTitle(track.title)
        val primaryArtist = track.artist.substringBefore(",").trim()
        val query = "$cleanTitle $primaryArtist".trim()

        val candidates = try {
            YouTubeRepository.search(query)
        } catch (e: Exception) {
            Log.e(TAG, "YouTube search failed for '$query': ${e.message}")
            emptyList()
        }

        if (candidates.isEmpty()) return@withContext null

        val best = candidates
            .map { candidate -> candidate to scoreCandidate(track, candidate) }
            .maxByOrNull { it.second }
            ?.first ?: candidates.first()

        // Preserve Spotify's crisp album cover and clean metadata if YouTube's thumbnail is missing
        val playable = best.copy(
            title = track.title,
            artist = track.artist,
            thumbnailUrl = track.thumbnailUrl.ifBlank { best.thumbnailUrl },
            durationMs = if (best.durationMs > 0L) best.durationMs else track.durationMs
        )

        resolvedCache[track.id] = playable
        ytToSpotifyId[playable.id] = track.id.removePrefix("spotify_").removePrefix("spotify:track:")
        Log.d(TAG, "Matched '${track.title}' -> YT ID '${playable.id}'")
        playable
    }

    /**
     * Scores a YouTube candidate against the target Spotify track (higher = better match).
     */
    private fun scoreCandidate(target: Track, candidate: Track): Int {
        var score = 0
        val targetTitleLower = target.title.lowercase()
        val candTitleLower = candidate.title.lowercase()
        val targetArtistLower = target.artist.substringBefore(",").trim().lowercase()
        val candArtistLower = candidate.artist.lowercase()

        // 1. Title similarity
        val cleanTarget = normalizeTitle(targetTitleLower)
        val cleanCand = normalizeTitle(candTitleLower)
        when {
            cleanCand == cleanTarget -> score += 50
            cleanCand.contains(cleanTarget) || cleanTarget.contains(cleanCand) -> score += 30
        }

        // 2. Artist match
        if (targetArtistLower.isNotBlank() &&
            (candArtistLower.contains(targetArtistLower) || candTitleLower.contains(targetArtistLower))
        ) {
            score += 35
        }

        // 3. Duration accuracy (critical when Spotify durationMs is available)
        if (target.durationMs > 0L && candidate.durationMs > 0L) {
            val diffSec = abs(target.durationMs - candidate.durationMs) / 1000L
            score += when {
                diffSec <= 2 -> 45   // Exact audio match
                diffSec <= 5 -> 30   // Minor intro/outro variance
                diffSec <= 12 -> 10  // Acceptable
                diffSec > 30 -> -60  // Likely music video skit, extended mix, or wrong track
                else -> -20
            }
        }

        // 4. Penalize unofficial edits (slowed/reverb/cover/live) unless requested by Spotify title
        for (tag in UNWANTED_TAGS) {
            if (candTitleLower.contains(tag) && !targetTitleLower.contains(tag)) {
                score -= 35
            }
        }

        return score
    }

    private fun normalizeTitle(raw: String): String {
        return raw
            .replace(Regex("""\((feat\.|ft\.|with).*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\[(feat\.|ft\.|with).*?]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s+(remastered|single version|album version).*""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    fun getResolvedTrack(spotifyId: String): Track? = resolvedCache[spotifyId]

    fun getSpotifyIdForYouTubeId(ytTrackId: String): String? = ytToSpotifyId[ytTrackId]

    fun invalidate(spotifyId: String) {
        resolvedCache.remove(spotifyId)
    }

    fun clearCache() {
        resolvedCache.clear()
        ytToSpotifyId.clear()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\spotify\SpotifyTrackMatcher.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SpotifyRepository.kt =====
package com.deep.musicplayer

import android.util.Base64
import android.util.Log
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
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

    private var cachedHomeSections: List<SpotifyHomeSection> = emptyList()
    private var homeCacheExpiry: Long = 0L

    private var guestAccessToken: String? = null
    private var guestTokenExpiryTime: Long = 0L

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
                                val id = obj.optString("id").ifBlank { "embed_${title.hashCode()}" }
                                val coverUrl = obj.optString("coverUrl")

                                if (title.isNotBlank() && title != "Spotify") {
                                    tracks.add(
                                        Track(
                                            id = "spotify_$id",
                                            title = title.trim(),
                                            artist = subtitle.trim().ifBlank { "Spotify Artist" },
                                            thumbnailUrl = coverUrl,
                                            durationMs = obj.optLong("duration_ms", 0L)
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

            // 1. If we don't have captured Home JSON yet (or forceRefresh is true), harvest open.spotify.com/
            if (forceRefresh || SpotifyAuthManager.lastCapturedHomeJson.isNullOrBlank()) {
                SpotifyAuthManager.refreshHomeHash()
            }

            // 2. Parse directly from the live captured WebView Home response if available
            val captured = SpotifyAuthManager.lastCapturedHomeJson
            val parsedFromCapture = if (!captured.isNullOrBlank()) {
                try {
                    parseHomeRootJson(JSONObject(captured))
                } catch (e: Exception) {
                    Log.w(TAG, "Error parsing captured Home JSON: ${e.message}")
                    emptyList()
                }
            } else {
                emptyList()
            }

            val resolved = parsedFromCapture.ifEmpty {
                fetchHomeSectionsInternal(token).orEmpty()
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
                    if (sectionType == "HomeShortsSectionData") "Jump Back In"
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

===== END FILE: app\src\main\java\com\deep\musicplayer\SpotifyRepository.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SpotifyScreen.kt =====
package com.deep.musicplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import kotlinx.coroutines.launch

private val SpotifyGreen = Color(0xFF1DB954)
private val SpotifyBackground = Color(0xFF121212)
private val SpotifySurface = Color(0xFF242424)

@Composable
fun SpotifyScreen(
    onBack: () -> Unit,
    onAlbumSelected: (Album) -> Unit,
    onShowLogin: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val playlists = PlaylistManager.playlists.value
    val spotifyPlaylists = remember(playlists) {
        playlists
            .filter { it.id.startsWith("spotify_") && it.id != "spotify_liked" }
            .map { it.toAlbum() }
    }
    val likedSongs = remember(playlists) {
        playlists.firstOrNull { it.id == "spotify_liked" }?.toAlbum()
    }

    var search by remember { mutableStateOf("") }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf("Recently added") }
    var isRefreshing by remember { mutableStateOf(false) }
    val isLoggedIn = SpotifyAuthManager.isLoggedIn
    val syncError = SpotifyAuthManager.lastSyncError

    suspend fun refreshPlaylists(showResult: Boolean) {
        if (isRefreshing) return
        isRefreshing = true
        try {
            val result = SpotifyAuthManager.refreshUserPlaylists()
            if (showResult) {
                val message = when {
                    result != null -> "Loaded ${result.size} Spotify playlists"
                    else -> SpotifyAuthManager.lastSyncError ?: "Unable to load Spotify playlists"
                }
                android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
            }
        } finally {
            isRefreshing = false
        }
    }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) refreshPlaylists(showResult = false)
    }

    val visiblePlaylists = remember(spotifyPlaylists, search, sortMode) {
        val matching = spotifyPlaylists.filter {
            it.title.contains(search, ignoreCase = true) ||
                it.artist.contains(search, ignoreCase = true)
        }
        when (sortMode) {
            "A–Z" -> matching.sortedBy { it.title.lowercase() }
            "Creator" -> matching.sortedWith(
                compareBy<Album> { it.artist.lowercase() }.thenBy { it.title.lowercase() }
            )
            else -> matching
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SpotifyBackground),
        contentPadding = PaddingValues(bottom = 160.dp),
    ) {
        item(key = "spotify_library_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF20543A), SpotifyBackground),
                            endY = 500f,
                        )
                    )
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { refreshPlaylists(showResult = true) }
                            },
                            enabled = !isRefreshing && isLoggedIn,
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = SpotifyGreen,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Refresh playlists",
                                    tint = Color.White,
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onShowLogin()
                                },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                        ) {
                            if (!SpotifyAuthManager.userAvatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = SpotifyAuthManager.userAvatar,
                                    contentDescription = "Spotify account",
                                    modifier = Modifier.clip(CircleShape),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = "Connect Spotify",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    text = "Your Library",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = SpotifyAuthManager.userName?.let { "Spotify • $it" } ?: "Your Spotify playlists",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 14.sp,
                )
            }
        }

        item(key = "spotify_search_and_sort") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Find in your library", color = Color.White.copy(alpha = 0.55f)) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = SpotifyGreen,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = SpotifySurface,
                        unfocusedContainerColor = SpotifySurface,
                        cursorColor = SpotifyGreen,
                    ),
                )
                Box {
                    IconButton(onClick = { sortMenuExpanded = true }) {
                        Icon(Icons.Default.Sort, contentDescription = "Sort playlists", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        listOf("Recently added", "A–Z", "Creator").forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    sortMode = option
                                    sortMenuExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        }

        if (likedSongs != null) {
            item(key = "spotify_liked_songs") {
                LikedSongsCard(
                    album = likedSongs,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAlbumSelected(likedSongs)
                    },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }

        item(key = "spotify_playlist_section") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Playlists", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${visiblePlaylists.size} playlists • $sortMode",
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 13.sp,
                    )
                }
                Surface(shape = CircleShape, color = SpotifyGreen.copy(alpha = 0.18f)) {
                    Text(
                        text = "SPOTIFY",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = SpotifyGreen,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    )
                }
            }
        }

        if (!syncError.isNullOrBlank() && visiblePlaylists.isNotEmpty()) {
        item(key = "spotify_sync_error") {
            Text(
                text = syncError,
                color = Color(0xFFFFD180),
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF3B3020))
                    .padding(12.dp),
            )
        }
        }

        if (visiblePlaylists.isEmpty() && search.isNotBlank()) {
        item(key = "spotify_search_empty") {
            Text(
                text = "No playlists match “$search”",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 14.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 32.dp),
            )
        }
        } else if (visiblePlaylists.isEmpty()) {
            item(key = "spotify_empty_state") {
                EmptySpotifyLibrary(
                    isLoggedIn = isLoggedIn,
                    isLoading = isRefreshing,
                    error = syncError,
                    onConnect = onShowLogin,
                    onRefresh = { scope.launch { refreshPlaylists(showResult = true) } },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                )
            }
        } else {
            items(
                items = visiblePlaylists.chunked(2),
                key = { row -> row.joinToString("|") { it.id } },
            ) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { album ->
                        SpotifyPlaylistCard(
                            album = album,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAlbumSelected(album)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LikedSongsCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SpotifySurface)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF5C3DE8), Color(0xFFB7A8F5)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Favorite, contentDescription = null, tint = Color.White, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("Liked Songs", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(
                "${album.tracks.size} liked songs",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun SpotifyPlaylistCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(SpotifySurface),
            contentAlignment = Alignment.Center,
        ) {
            if (album.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = album.coverUrl,
                    contentDescription = album.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(Color(0xFF176B3A), SpotifySurface))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            album.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            album.tracks.takeIf { it.isNotEmpty() }?.let { "Playlist • ${it.size} songs" }
                ?: "Playlist • ${album.artist.ifBlank { "Spotify" }}",
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptySpotifyLibrary(
    isLoggedIn: Boolean,
    isLoading: Boolean,
    error: String?,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SpotifySurface)
            .padding(horizontal = 22.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = SpotifyGreen)
            Spacer(Modifier.height(16.dp))
            Text("Loading your Spotify playlists…", color = Color.White.copy(alpha = 0.75f))
        } else {
            Icon(
                if (isLoggedIn) Icons.Default.MusicNote else Icons.Default.Person,
                contentDescription = null,
                tint = SpotifyGreen,
                modifier = Modifier.size(34.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                if (isLoggedIn) "No playlists found" else "Connect your Spotify account",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                error ?: if (isLoggedIn) "Refresh to fetch playlists from your library." else "Sign in to see your Spotify library here.",
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = if (isLoggedIn) onRefresh else onConnect,
                colors = ButtonDefaults.buttonColors(containerColor = SpotifyGreen, contentColor = Color.Black),
            ) {
                Text(if (isLoggedIn) "Refresh playlists" else "Connect Spotify", fontWeight = FontWeight.Bold)
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SpotifyScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\SpotifyCanvasStatusCard.kt =====
package com.deep.musicplayer.ui.applemusic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.launch

private val SpotifyGreen = Color(0xFF1ED760)
private val StatusWarn = Color(0xFFFF9F0A)

/**
 * Liquid Glass Spotify Canvas Status & Diagnostics Card.
 * Drop into both SettingsScreen (Spotify section) and SpotifyLoginDialog.
 */
@Composable
fun SpotifyCanvasStatusCard(
    modifier: Modifier = Modifier,
    autoVerifyOnAppear: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isLoggedIn = SpotifyAuthManager.isLoggedIn
    val isSyncing = SpotifyCanvasVault.isSyncingCanvases
    val cachedCount = SpotifyCanvasVault.cachedCanvasCount
    val syncStatus = SpotifyCanvasVault.lastCanvasSyncStatus

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        SpotifyCanvasVault.init(context)
    }

    LaunchedEffect(isLoggedIn, autoVerifyOnAppear) {
        if (autoVerifyOnAppear && isLoggedIn && testResult == null) {
            isTesting = true
            testResult = SpotifyCanvasVault.verifyTokenForCanvas()
            isTesting = false
        }
    }

    val isHealthy = testResult?.contains("active", ignoreCase = true) == true
    val isError = testResult != null && !isHealthy
    val glowColor = when {
        isError -> StatusWarn
        isHealthy || cachedCount > 0 -> SpotifyGreen
        else -> Color(0xFF64D2FF)
    }

    val cardShape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .appGlass(shape = cardShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
            .background(
                Brush.linearGradient(
                    listOf(
                        glowColor.copy(alpha = 0.20f),
                        Color.Transparent
                    )
                ),
                shape = cardShape
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Top Row: Icon + Title + Live Count Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(glowColor.copy(alpha = 0.20f))
                        .border(0.75.dp, glowColor.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = glowColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Spotify Video Canvas",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            !isLoggedIn -> "Sign in with sp_dc to sync Canvas loops"
                            isSyncing -> syncStatus.ifBlank { "Syncing library canvases..." }
                            syncStatus.isNotBlank() -> syncStatus
                            cachedCount > 0 -> "$cachedCount Canvas videos synced"
                            else -> "Ready to fetch 9:16 looping canvases"
                        },
                        color = if (cachedCount > 0 && !isSyncing) SpotifyGreen else Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (cachedCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SpotifyGreen.copy(alpha = 0.18f))
                            .border(0.6.dp, SpotifyGreen.copy(alpha = 0.45f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$cachedCount",
                            color = SpotifyGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Live Diagnostic Result Pill (shown after running Test Canvas)
            AnimatedVisibility(
                visible = testResult != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                val badgeColor = if (isHealthy) SpotifyGreen else StatusWarn
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(0.6.dp, badgeColor.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = testResult.orEmpty(),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isLoggedIn) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)

                // Action Pills: Test Canvas | Sync Canvases
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Test Canvas Pill
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.CHROME,
                                sampleBackdrop = false
                            )
                            .bouncyClick {
                                if (isTesting) return@bouncyClick
                                scope.launch {
                                    isTesting = true
                                    testResult = SpotifyCanvasVault.verifyTokenForCanvas()
                                    isTesting = false
                                }
                            }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircleOutline,
                                contentDescription = "Test Canvas",
                                tint = SpotifyGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isTesting) "Testing..." else "Test Canvas",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    // 2. Batch Sync Library Canvases Pill
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .appGlass(
                                shape = CircleShape,
                                tier = GlassTier.ACCENT,
                                accent = SpotifyGreen,
                                sampleBackdrop = false
                            )
                            .bouncyClick {
                                if (isSyncing) return@bouncyClick
                                scope.launch {
                                    SpotifyCanvasVault.syncAllLibraryCanvases(
                                        context = context,
                                        playlists = PlaylistManager.playlists.value,
                                        likedTracks = LikedSongsManager.likedTracks.value,
                                        forceRescan = true,
                                    )
                                }
                            }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = "Sync Canvases",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSyncing) "Syncing..." else "Sync Library",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\applemusic\SpotifyCanvasStatusCard.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\auth\SpotifyLoginDialog.kt =====
package com.deep.musicplayer.ui.auth

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifySync
import com.deep.musicplayer.ui.applemusic.SpotifyCanvasStatusCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val LOGIN_URL =
    "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"

private val SPOTIFY_COOKIE_URLS = listOf(
    "https://open.spotify.com",
    "https://accounts.spotify.com",
    "https://www.spotify.com",
    "https://spotify.com",
)

private val LOGIN_HOST_SUFFIXES = listOf(
    "spotify.com", "scdn.co", "google.com", "gstatic.com", "facebook.com", "apple.com",
)

private const val MOBILE_USER_AGENT = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

private val okHttpClient = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .build()

private fun hostMatches(uri: Uri?, suffixes: List<String>): Boolean {
    if (uri?.scheme != "https") return false
    val host = uri.host?.lowercase() ?: return false
    return suffixes.any { host == it || host.endsWith(".$it") }
}

private fun isLoginHost(uri: Uri?) = hostMatches(uri, LOGIN_HOST_SUFFIXES)

private class QuietWebChromeClient : WebChromeClient()

private fun browserUserAgent(defaultAgent: String): String {
    return defaultAgent.replace("; wv)", ")").replace(Regex("Version/\\d+\\.\\d+\\s+"), "")
}

fun clearSpotifyWebSession() {
    val cookies = CookieManager.getInstance()
    for (url in SPOTIFY_COOKIE_URLS) {
        val names = cookies.getCookie(url)?.split(";")
            ?.map { it.substringBefore("=").trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        for (name in names) {
            val expired = "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/"
            cookies.setCookie(url, expired)
            cookies.setCookie(url, "$expired; Domain=.spotify.com")
        }
    }
    cookies.flush()
    runCatching {
        val storage = WebStorage.getInstance()
        SPOTIFY_COOKIE_URLS.forEach { storage.deleteOrigin(it) }
    }
}

private fun openInSystemBrowser(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage("com.android.chrome")
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallbackIntent)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open browser: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SpotifyLoginDialog(
    onDismiss: () -> Unit,
    onSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var showCookieInput by remember { mutableStateOf(false) }
    var manualSpDcInput by remember { mutableStateOf("") }
    var isSyncingManual by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF121212)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Sign in to Spotify",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1ED760)
                        )
                        if (isCheckingSession || isSyncingManual) {
                            Spacer(modifier = Modifier.width(10.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF1ED760)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { openInSystemBrowser(context, LOGIN_URL) },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = "Open in Chrome",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = { showCookieInput = !showCookieInput },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (showCookieInput) Color(0xFF1ED760) else Color.White.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = "Cookie Entry",
                                tint = if (showCookieInput) Color.Black else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                if (SpotifyAuthManager.isLoggedIn) {
                    SpotifyCanvasStatusCard(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        autoVerifyOnAppear = true,
                    )
                }

                if (showCookieInput) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = manualSpDcInput,
                            onValueChange = { manualSpDcInput = it },
                            label = { Text("sp_dc Cookie Value") },
                            placeholder = { Text("AQB...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF1ED760),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                                focusedLabelColor = Color(0xFF1ED760),
                                cursorColor = Color(0xFF1ED760)
                            )
                        )

                        Button(
                            onClick = {
                                val cleanCookie = manualSpDcInput.trim().removePrefix("sp_dc=")
                                if (cleanCookie.isBlank()) {
                                    Toast.makeText(context, "Please enter a valid sp_dc cookie", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }

                                isSyncingManual = true
                                scope.launch(Dispatchers.IO) {
                                    val cookieHeader = "sp_dc=$cleanCookie"
                                    var token: String? = null
                                    var userName: String? = null
                                    var userAvatar: String? = null

                                    try {
                                        val req = Request.Builder()
                                            .url("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
                                            .addHeader("User-Agent", MOBILE_USER_AGENT)
                                            .addHeader("Cookie", cookieHeader)
                                            .build()

                                        val resp = okHttpClient.newCall(req).execute()
                                        val body = resp.body?.string().orEmpty()
                                        if (body.contains("accessToken")) {
                                            val json = JSONObject(body)
                                            token = json.optString("accessToken")
                                        }
                                    } catch (_: Exception) {}

                                    if (!token.isNullOrBlank()) {
                                        try {
                                            val meReq = Request.Builder()
                                                .url("https://api.spotify.com/v1/me")
                                                .addHeader("Authorization", "Bearer $token")
                                                .build()

                                            val meResp = okHttpClient.newCall(meReq).execute()
                                            val meBody = meResp.body?.string().orEmpty()
                                            if (meBody.contains("display_name")) {
                                                val meJson = JSONObject(meBody)
                                                userName = meJson.optString("display_name").takeIf { it.isNotBlank() }
                                                val images = meJson.optJSONArray("images")
                                                if (images != null && images.length() > 0) {
                                                    userAvatar = images.getJSONObject(0).optString("url")
                                                }
                                            }
                                        } catch (_: Exception) {}
                                    }

                                    withContext(Dispatchers.Main) {
                                        SpotifyAuthManager.saveSession(
                                            context = context,
                                            cookies = cookieHeader,
                                            token = token,
                                            name = userName ?: "Spotify User",
                                            avatar = userAvatar
                                        )
                                        Toast.makeText(context, "Signed in as ${userName ?: "Spotify User"}!", Toast.LENGTH_SHORT).show()
                                    }

                                    SpotifySync.start(context) { count ->
                                        isSyncingManual = false
                                        val syncError = SpotifyAuthManager.lastSyncError
                                        val resultMessage = when {
                                            syncError != null && count > 0 -> "Synced $count items, but Spotify playlists did not sync: $syncError"
                                            syncError != null -> syncError
                                            count > 0 -> "Synced $count items from Spotify!"
                                            else -> "No Spotify library items were returned."
                                        }
                                        Toast.makeText(context, resultMessage, Toast.LENGTH_LONG).show()
                                        onSuccess()
                                        onDismiss()
                                    }
                                }
                            },
                            enabled = !isSyncingManual && manualSpDcInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1ED760), contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Connect Spotify & Sync Library", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Box(modifier = Modifier.weight(1f)) {
                        AndroidView(
                            factory = { webContext ->
                                WebView(webContext).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.userAgentString = browserUserAgent(settings.userAgentString)
                                    setBackgroundColor(0xFF121212.toInt())
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                                    webChromeClient = QuietWebChromeClient()
                                    var sent = false
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView,
                                            request: WebResourceRequest,
                                        ): Boolean = !isLoginHost(request.url)

                                        override fun onPageFinished(view: WebView, url: String?) {
                                            canGoBack = view.canGoBack()
                                            if (sent || url?.startsWith("https://open.spotify.com") != true) return
                                            val raw = CookieManager.getInstance().getCookie("https://open.spotify.com") ?: return
                                            val token = raw.split(";")
                                                .map { it.trim() }
                                                .firstOrNull { it.startsWith("sp_dc=") }
                                                ?.substringAfter("=")
                                                ?.takeIf { it.isNotBlank() }
                                                ?: return
                                            sent = true
                                            view.visibility = View.GONE
                                            isCheckingSession = true

                                            scope.launch(Dispatchers.IO) {
                                                var apiToken: String? = token
                                                var userName: String? = null
                                                var userAvatar: String? = null

                                                try {
                                                    val req = Request.Builder()
                                                        .url("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
                                                        .addHeader("User-Agent", MOBILE_USER_AGENT)
                                                        .addHeader("Cookie", "sp_dc=$token")
                                                        .build()

                                                    val resp = okHttpClient.newCall(req).execute()
                                                    val body = resp.body?.string().orEmpty()
                                                    if (body.contains("accessToken")) {
                                                        val json = JSONObject(body)
                                                        apiToken = json.optString("accessToken")
                                                    }
                                                } catch (_: Exception) {}

                                                try {
                                                    val meReq = Request.Builder()
                                                        .url("https://api.spotify.com/v1/me")
                                                        .addHeader("Authorization", "Bearer $apiToken")
                                                        .build()

                                                    val meResp = okHttpClient.newCall(meReq).execute()
                                                    val meBody = meResp.body?.string().orEmpty()
                                                    if (meBody.contains("display_name")) {
                                                        val meJson = JSONObject(meBody)
                                                        userName = meJson.optString("display_name").takeIf { it.isNotBlank() }
                                                        val images = meJson.optJSONArray("images")
                                                        if (images != null && images.length() > 0) {
                                                            userAvatar = images.getJSONObject(0).optString("url")
                                                        }
                                                    }
                                                } catch (_: Exception) {}

                                                withContext(Dispatchers.Main) {
                                                    SpotifyAuthManager.saveSession(
                                                        context = context,
                                                        cookies = raw,
                                                        token = apiToken,
                                                        name = userName ?: "Spotify User",
                                                        avatar = userAvatar
                                                    )
                                                    Toast.makeText(context, "Signed in as ${userName ?: "Spotify User"}!", Toast.LENGTH_SHORT).show()
                                                }

                                                SpotifySync.start(context) { count ->
                                                    isCheckingSession = false
                                                    val syncError = SpotifyAuthManager.lastSyncError
                                                    val resultMessage = when {
                                                        syncError != null && count > 0 -> "Synced $count items, but Spotify playlists did not sync: $syncError"
                                                        syncError != null -> syncError
                                                        count > 0 -> "Synced $count items from Spotify!"
                                                        else -> "No Spotify library items were returned."
                                                    }
                                                    Toast.makeText(context, resultMessage, Toast.LENGTH_LONG).show()
                                                    onSuccess()
                                                    onDismiss()
                                                }
                                            }
                                        }
                                    }
                                    webView = this
                                    loadUrl(LOGIN_URL)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    BackHandler(enabled = canGoBack) {
        webView?.goBack()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\auth\SpotifyLoginDialog.kt =====


