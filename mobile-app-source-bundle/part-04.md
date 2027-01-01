# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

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

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\stats\BackupManager.kt =====
package com.deep.musicplayer.data.stats

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.Keep
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.Playlist
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.Track
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.io.OutputStreamWriter

@Keep
data class LyraBackupData(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    @SerializedName("likedTracks") val likedTracks: List<Track> = emptyList(),
    @SerializedName("playlists") val playlists: List<Playlist> = emptyList()
)

/**
 * BackupManager - 1-Tap JSON Backup & Restore Engine
 * Exports and imports all user Liked Songs, Custom Playlists, and Library Data.
 */
object BackupManager {
    private const val TAG = "BackupManager"
    private val gson = Gson()

    fun suggestedBackupName(): String {
        return "Lyra_Music_Backup_${System.currentTimeMillis() / 1000}.json"
    }

    suspend fun exportToUri(context: Context, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val backup = LyraBackupData(
                likedTracks = LikedSongsManager.likedTracks.value,
                playlists = PlaylistManager.playlists.value
            )
            val jsonStr = gson.toJson(backup)
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                    writer.write(jsonStr)
                }
            }
            Log.d(TAG, "Exported backup with ${backup.likedTracks.size} liked songs and ${backup.playlists.size} playlists")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export backup: ${e.message}", e)
            false
        }
    }

    suspend fun importFromUri(context: Context, sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonStr = context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                InputStreamReader(inp, Charsets.UTF_8).use { reader ->
                    reader.readText()
                }
            } ?: return@withContext false

            val backup = gson.fromJson(jsonStr, LyraBackupData::class.java) ?: return@withContext false

            // Restore Liked Songs
            for (trk in backup.likedTracks) {
                if (!LikedSongsManager.isLiked(trk)) {
                    LikedSongsManager.toggleLike(trk)
                }
            }

            // Restore Custom Playlists
            for (pl in backup.playlists) {
                if (pl.title.isNotBlank() && pl.tracks.isNotEmpty()) {
                    PlaylistManager.createPlaylistWithTracks(pl.title, pl.tracks)
                }
            }

            Log.d(TAG, "Restored backup with ${backup.likedTracks.size} liked tracks and ${backup.playlists.size} playlists")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import backup: ${e.message}", e)
            false
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\stats\BackupManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\UiState.kt =====
package com.deep.musicplayer.data

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.HomeSkeletonScreen

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Composable
fun <T> StateHost(
    state: UiState<T>,
    onRetry: () -> Unit,
    content: @Composable (T) -> Unit
) {
    when (state) {
        is UiState.Loading -> HomeSkeletonScreen()
        is UiState.Error -> ErrorCard(message = state.message, onRetry = onRetry)
        is UiState.Success -> content(state.data)
    }
}

@Composable
fun ErrorCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize().padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\UiState.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\DebugActivity.kt =====
package com.deep.musicplayer

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.ui.theme.LyraMusicTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DebugActivity : ComponentActivity() {
    companion object {
        const val EXTRA_STACK_TRACE = "extra_stack_trace"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val stack = intent.getStringExtra(EXTRA_STACK_TRACE) ?: "No stack trace available"
        val previewText = stack.lineSequence().firstOrNull()?.take(120) ?: "Unknown application error"
        val timestampText = runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        }.getOrDefault("")

        val reportText = buildCrashReport(this, timestampText, stack)
        val deviceInfo = buildDeviceInfo(this)

        setContent {
            LyraMusicTheme(pureBlack = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    CrashReportScreen(
                        previewText = previewText,
                        timestampText = timestampText,
                        deviceInfo = deviceInfo,
                        stack = stack,
                        reportText = reportText,
                        onRestart = {
                            runCatching {
                                val targetClass = runCatching {
                                    Class.forName("com.deep.musicplayer.tv.TvMainActivity")
                                }.getOrNull() ?: MainActivity::class.java

                                val intent = Intent(this, targetClass).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                }
                                startActivity(intent)
                            }
                            finish()
                        },
                        onClose = { finish() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CrashReportScreen(
    previewText: String,
    timestampText: String,
    deviceInfo: List<Pair<String, String>>,
    stack: String,
    reportText: String,
    onRestart: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Crash Report",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                actions = {
                    IconButton(onClick = { clipboard.setText(AnnotatedString(reportText)) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Log")
                    }
                    IconButton(onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, reportText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Crash Log"))
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share Log")
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Error Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Application Crashed",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.92f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (timestampText.isNotBlank()) {
                        Text(
                            text = timestampText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            // Device Info Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Device Details",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    deviceInfo.forEachIndexed { index, (k, v) ->
                        if (index != 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = k,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.4f)
                            )
                            Text(
                                text = v,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                    }
                }
            }

            // Stack Trace Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Stack Trace",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    SelectionContainer {
                        Text(
                            text = stack,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp)
                        )
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onRestart,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Restart App")
                }
                Button(
                    onClick = onClose,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Close")
                }
            }
        }
    }
}

private fun buildCrashReport(context: Context, timestampText: String, stack: String): String {
    val deviceInfo = buildDeviceInfo(context)
    val packageName = context.packageName
    val versionName = runCatching {
        context.packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    }.getOrDefault("")

    return buildString {
        appendLine("Lyra Music Crash Report")
        if (timestampText.isNotBlank()) appendLine("Time: $timestampText")
        if (versionName.isNotBlank()) appendLine("App Version: $versionName")
        appendLine("Package: $packageName")
        appendLine("\n--- Device ---")
        deviceInfo.forEach { (k, v) -> appendLine("$k: $v") }
        appendLine("\n--- Stack Trace ---")
        appendLine(stack)
    }
}

private fun buildDeviceInfo(context: Context): List<Pair<String, String>> {
    val deviceName = runCatching {
        Settings.Global.getString(context.contentResolver, "device_name")
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: Build.DEVICE

    return listOf(
        "OS Version" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        "Device Name" to deviceName,
        "Model" to (Build.MODEL ?: "-"),
        "Manufacturer" to (Build.MANUFACTURER ?: "-"),
        "Brand" to (Build.BRAND ?: "-"),
        "Hardware" to (Build.HARDWARE ?: "-")
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\DebugActivity.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\DownloadedSongsManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.os.Environment
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

object DownloadedSongsManager {
    private const val TAG = "DownloadedSongsManager"
    private const val PREF_NAME = "downloaded_songs_prefs"
    private const val KEY_DOWNLOADED = "downloaded_tracks_list"

    var downloadedTracks = mutableStateOf<List<Track>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadDownloadedSongs()
    }

    private fun loadDownloadedSongs() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_DOWNLOADED, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Track>::class.java)
                    val cleanList = array?.filterNotNull()?.filter { it.id.isNotBlank() && it.title.isNotBlank() } ?: emptyList()
                    downloadedTracks.value = cleanList
                    Log.d(TAG, "Successfully loaded ${downloadedTracks.value.size} downloaded tracks from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading downloaded tracks: ${e.message}", e)
                    downloadedTracks.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(downloadedTracks.value)
                prefs.edit().putString(KEY_DOWNLOADED, json).commit()
                Log.d(TAG, "Successfully committed ${downloadedTracks.value.size} downloaded tracks to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting downloaded tracks: ${e.message}", e)
            }
        }
    }

    fun isDownloaded(track: Track): Boolean {
        if (downloadedTracks.value.any { it.id == track.id }) return true
        val ctx = appContext ?: return false
        val file = getLocalTrackFile(ctx, track)
        return file != null && file.exists() && file.length() > 0
    }

    fun addDownloadedTrack(track: Track) {
        val current = downloadedTracks.value.toMutableList()
        if (current.none { it.id == track.id }) {
            current.add(0, track)
            downloadedTracks.value = current
            persist()
        }
    }

    fun getLocalTrackFile(context: Context, track: Track): File? {
        val sanitizedTitle = track.title.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
        val sanitizedArtist = track.artist.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
        val possibleNames = listOf(
            "$sanitizedTitle - $sanitizedArtist.mp3",
            "$sanitizedTitle.mp3",
            "${track.title} - ${track.artist}.mp3".replace(Regex("[\\\\/:*?\"<>|]"), "").trim(),
            "${track.id.removePrefix("yt_")}.mp3",
            "${track.id.removePrefix("yt_")}.m4a"
        )

        val appLyraDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Lyra")
        for (name in possibleNames) {
            val f = File(appLyraDir, name)
            if (f.exists() && f.length() > 0) return f
        }

        val publicLyraDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Lyra")
        for (name in possibleNames) {
            val f = File(publicLyraDir, name)
            if (f.exists() && f.length() > 0) return f
        }

        val internalDir = File(context.filesDir, "downloads")
        for (name in possibleNames) {
            val f = File(internalDir, name)
            if (f.exists() && f.length() > 0) return f
        }

        return null
    }

    fun removeDownloadedTrack(context: Context, track: Track) {
        val current = downloadedTracks.value.toMutableList()
        current.removeAll { it.id == track.id }
        downloadedTracks.value = current
        persist()

        try {
            val localFile = getLocalTrackFile(context, track)
            if (localFile != null && localFile.exists()) {
                localFile.delete()
                Log.d(TAG, "Deleted local file ${localFile.absolutePath}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error deleting local file: ${e.message}")
        }
    }
}

enum class DownloadStatus {
    Idle, Downloading, Completed, Failed
}

fun downloadTrackToDevice(context: Context, track: Track) {
    val existingFile = DownloadedSongsManager.getLocalTrackFile(context, track)
    if (DownloadedSongsManager.isDownloaded(track) && existingFile != null && existingFile.exists() && existingFile.length() > 0) {
        Toast.makeText(context, "Already downloaded: ${track.title}", Toast.LENGTH_SHORT).show()
        return
    }

    // Immediately add track to state list so it instantly appears in the Downloads tab
    DownloadedSongsManager.addDownloadedTrack(track)
    Toast.makeText(context, "Downloading: ${track.title}...", Toast.LENGTH_SHORT).show()

    CoroutineScope(Dispatchers.IO).launch {
        try {
            var resolvedStream = YouTubeRepository.resolveStreamDetails(track.id)
            if (resolvedStream == null || resolvedStream.url.isBlank()) {
                YouTubeRepository.invalidateStream(track.id)
                resolvedStream = YouTubeRepository.resolveStreamDetails(track.id)
            }

            val streamUrl = resolvedStream?.url
            if (streamUrl.isNullOrBlank()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Failed to resolve stream for ${track.title}", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Lyra").apply { mkdirs() }
            val sanitizedTitle = track.title.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
            val sanitizedArtist = track.artist.replace(Regex("[\\\\/:*?\"<>|]"), "").trim()
            val fileName = if (sanitizedArtist.isNotBlank()) "$sanitizedTitle - $sanitizedArtist.mp3" else "$sanitizedTitle.mp3"
            val targetFile = File(dir, fileName)
            val tempFile = File(dir, "$fileName.tmp")

            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()

            val reqBuilder = Request.Builder().url(streamUrl)
            resolvedStream.headers.forEach { (k, v) ->
                reqBuilder.header(k, v)
            }
            if (!resolvedStream.headers.containsKey("User-Agent")) {
                reqBuilder.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Download HTTP ${response.code} error for ${track.title}", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val body = response.body ?: throw Exception("Empty response body")
                tempFile.outputStream().use { output ->
                    body.byteStream().copyTo(output)
                }

                if (tempFile.exists() && tempFile.length() > 0) {
                    if (targetFile.exists()) targetFile.delete()
                    tempFile.renameTo(targetFile)

                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Downloaded offline: ${track.title}", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    tempFile.delete()
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Download failed for ${track.title}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("DownloadedSongsManager", "Error downloading ${track.title}: ${e.message}", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\DownloadedSongsManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\DynamicColorExtractor.kt =====
package com.deep.musicplayer

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.deep.musicplayer.ui.theme.PlayerBackgroundColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DominantColors(
    val primary: Color = Color(0xFFFA2D48),
    val secondary: Color = Color(0xFF23252E),
    val accent: Color = Color(0xFFFF2D55),
    val artistTextColor: Color = Color(0xFFFFB4A9),
    val background: Color = Color(0xFF0F0D1B)
)

@Composable
fun rememberDominantColors(
    context: Context,
    artworkUri: String,
    defaultColors: DominantColors = DominantColors()
): DominantColors {
    val isSystemDark = true
    var rawColors by remember { mutableStateOf(defaultColors) }

    LaunchedEffect(artworkUri, isSystemDark) {
        if (artworkUri.isBlank()) {
            rawColors = defaultColors
            return@LaunchedEffect
        }

        withContext(Dispatchers.IO) {
            try {
                val resolvedUri = when {
                    artworkUri.startsWith("ytid://") -> {
                        val videoId = artworkUri.removePrefix("ytid://")
                        "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                    }
                    else -> artworkUri
                }

                val imageLoader = context.imageLoader
                val request = ImageRequest.Builder(context)
                    .data(resolvedUri)
                    .size(128, 128)
                    .allowHardware(false)
                    .build()

                val result = (imageLoader.execute(request) as? SuccessResult)?.drawable
                val bitmap: Bitmap? = result?.toBitmap(config = Bitmap.Config.ARGB_8888)

                if (bitmap != null) {
                    val palette = Palette.from(bitmap)
                        .maximumColorCount(32)
                        .generate()

                    val majoritySwatch = palette.swatches.maxByOrNull { it.population }
                    val vibrantSwatch = palette.vibrantSwatch
                    val lightVibrantSwatch = palette.lightVibrantSwatch
                    val darkVibrantSwatch = palette.darkVibrantSwatch
                    val dominantSwatch = palette.dominantSwatch
                    val mutedSwatch = palette.mutedSwatch
                    val darkMutedSwatch = palette.darkMutedSwatch

                    // 1. Primary: Majority color (highest pixel count) from artwork
                    val primaryRgb = majoritySwatch?.rgb
                        ?: dominantSwatch?.rgb
                        ?: vibrantSwatch?.rgb
                        ?: 0xFFFA2D48.toInt()
                    val primaryColor = Color(primaryRgb)

                    // 2. Secondary: Dark Vibrant or Dark Muted color
                    val secondaryRgb = darkVibrantSwatch?.rgb
                        ?: darkMutedSwatch?.rgb
                        ?: mutedSwatch?.rgb
                        ?: PlayerBackgroundColorUtils.darkenColor(primaryColor, 0.5f).toArgb()
                    val secondaryColor = Color(secondaryRgb)

                    // 3. Accent: Vibrant / Light Vibrant color for controls & buttons
                    val accentRgb = lightVibrantSwatch?.rgb
                        ?: vibrantSwatch?.rgb
                        ?: dominantSwatch?.rgb
                        ?: primaryRgb
                    val accentColor = Color(accentRgb)

                    // 4. Artist Text Color: Bright, vivid color preserving the artwork's exact hue
                    val textRgb = lightVibrantSwatch?.rgb
                        ?: vibrantSwatch?.rgb
                        ?: dominantSwatch?.rgb
                        ?: primaryRgb

                    fun Color.toBrightVibrantText(): Color {
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV(this.toArgb(), hsv)
                        hsv[1] = hsv[1].coerceAtLeast(0.35f) // Preserve original hue & saturation
                        hsv[2] = hsv[2].coerceAtLeast(0.85f) // High brightness for crisp readability
                        return Color(android.graphics.Color.HSVToColor(hsv))
                    }

                    val artistTextColor = Color(textRgb).toBrightVibrantText()

                    // 5. Deep Background color
                    val bgRgb = darkMutedSwatch?.rgb
                        ?: darkVibrantSwatch?.rgb
                        ?: PlayerBackgroundColorUtils.darkenColor(secondaryColor, 0.35f).toArgb()
                    val backgroundColor = PlayerBackgroundColorUtils.darkenColor(Color(bgRgb), 0.5f)

                    rawColors = DominantColors(
                        primary = primaryColor,
                        secondary = secondaryColor,
                        accent = accentColor,
                        artistTextColor = artistTextColor,
                        background = backgroundColor
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    val animatedPrimary by animateColorAsState(
        targetValue = rawColors.primary,
        animationSpec = tween(durationMillis = 600),
        label = "primaryGradient"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = rawColors.secondary,
        animationSpec = tween(durationMillis = 600),
        label = "secondaryGradient"
    )
    val animatedAccent by animateColorAsState(
        targetValue = rawColors.accent,
        animationSpec = tween(durationMillis = 600),
        label = "accentColor"
    )
    val animatedArtistText by animateColorAsState(
        targetValue = rawColors.artistTextColor,
        animationSpec = tween(durationMillis = 600),
        label = "artistTextColor"
    )

    return DominantColors(
        primary = animatedPrimary,
        secondary = animatedSecondary,
        accent = animatedAccent,
        artistTextColor = animatedArtistText,
        background = rawColors.background
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\DynamicColorExtractor.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\EmptyQueue.kt =====
package com.deep.musicplayer

object EmptyQueue : Queue {
    override val title: String? = null
    override val preloadTrack: Track? = null

    override suspend fun getInitialStatus(): Queue.Status {
        return Queue.Status(title = null, tracks = emptyList(), startIndex = -1)
    }

    override fun hasNextPage(): Boolean = false

    override suspend fun nextPage(): List<Track> = emptyList()
}

===== END FILE: app\src\main\java\com\deep\musicplayer\EmptyQueue.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\EqBottomSheet.kt =====
package com.deep.musicplayer

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassDialogSurface
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import kotlin.math.abs
import kotlin.math.roundToInt

/* ───────────── Theme ───────────── */

private const val MAX_DB = 15f // matches EqualizerManager (-15..+15)
private val Muted = Color.White.copy(alpha = 0.58f)
private val TrackInactive = Color.White.copy(alpha = 0.14f)
private val WarnAmber = Color(0xFFFF9F0A)
private val SafeGreen = Color(0xFF30D158)
private val Surface1 = Color.White.copy(alpha = 0.06f)
private val Surface2 = Color.White.copy(alpha = 0.12f)
private val Cyan = Color(0xFF64D2FF)
private val Violet = Color(0xFFBF5AF2)
private val Hot = Color(0xFF64D2FF)
private val AccentBrush = Brush.horizontalGradient(listOf(Cyan, Violet, Hot))
private enum class EqControlMode(val label: String) {
    CURVE("Curve"), TONE("Tone"), BANDS("Bands")
}

/* ───────────── Preset categories (derived, no changes to AutoEqProfile) ───────────── */

private enum class EqCategory(val label: String) {
    ALL("All"), CUSTOM("Custom"), GENRE("Genre"), HEADPHONES("Headphones"), SCENE("Scene")
}

private val sceneNames = setOf(
    "Workout Pump", "Gaming Focus", "Movie Theater",
    "ASMR Whisper", "Sleep Sounds", "Focus & Study",
    "Night Mode", "Car Ride", "Phone Speaker Boost", "Warm & Smooth",
    "Cinematic Surround", "Wide Stage", "Studio Clarity", "Room Correction Lite", "Concert Hall"
)
private val deviceBrands = setOf(
    "Sony", "Apple", "Sennheiser", "Bose", "Audio-Technica", "AKG",
    "Samsung", "boAt", "Beats", "JBL"
)

private fun categoryOf(p: AutoEqProfile): EqCategory = when {
    p.brand in deviceBrands || p.name.startsWith("Harman") -> EqCategory.HEADPHONES
    p.name in sceneNames -> EqCategory.SCENE
    else -> EqCategory.GENRE
}

/* ───────────── Sheet ───────────── */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqBottomSheet(
    onDismiss: () -> Unit,
    currentAudioSessionId: Int = 0,
    recentTracks: List<Track> = emptyList()
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = LocalAppGlassAccent.current

    LaunchedEffect(Unit) { EqStudioDsp.init(context) }
    LaunchedEffect(currentAudioSessionId) {
        if (currentAudioSessionId != 0) {
            EqualizerManager.attachToAudioSession(currentAudioSessionId)
            EqStudioDsp.attachToSession(currentAudioSessionId)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        dragHandle = null,
        modifier = Modifier.fillMaxSize()
    ) {
        val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.93f)
                .appGlass(shape = sheetShape, tier = GlassTier.SHEET, sampleBackdrop = false)
                .background(
                    Brush.verticalGradient(
                        0f to accent.copy(alpha = 0.16f),
                        0.28f to Color(0xFF0A0A0E).copy(alpha = 0.92f),
                        1f to Color.Black
                    ),
                    shape = sheetShape
                )
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.30f))
                )
                EqualizerContent(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    hasSession = currentAudioSessionId != 0,
                    recentTracks = recentTracks,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

/**
 * Shared by EqBottomSheet and SettingsScreen's EqualizerSubPage.
 */
@Composable
fun EqualizerContent(
    modifier: Modifier = Modifier,
    hasSession: Boolean = true,
    recentTracks: List<Track> = emptyList(),
    onDismiss: (() -> Unit)? = null,
    showHeader: Boolean = true,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val accent = LocalAppGlassAccent.current

    LaunchedEffect(Unit) { EqStudioDsp.init(context) }

    var category by remember { mutableStateOf(EqCategory.ALL) }
    var presetQuery by remember { mutableStateOf("") }
    var activeCustomName by remember { mutableStateOf<String?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var controlMode by remember {
        mutableStateOf(
            when (EqualizerManager.controlMode) {
                "TONE" -> EqControlMode.TONE
                "BANDS" -> EqControlMode.BANDS
                else -> EqControlMode.CURVE
            }
        )
    }
    var toneX by remember { mutableFloatStateOf(EqualizerManager.toneX) }
    var toneY by remember { mutableFloatStateOf(EqualizerManager.toneY) }
    var focusedTone by remember { mutableStateOf(EqualizerManager.isToneFocused) }

    val profiles = remember { EqualizerManager.autoEqProfiles.distinctBy { it.name } }
    val suggestion = remember(recentTracks) {
        if (recentTracks.isEmpty()) null else EqualizerManager.suggestPreset(recentTracks)
    }
    val selectedPreset = EqualizerManager.selectedPreset
    val eqEnabled = EqualizerManager.isEnabled
    val isComparing = EqStudioDsp.isBypassedForCompare
    val peakBandDb = EqualizerManager.bandLevels.maxOrNull() ?: 0
    val effectivePeakDb = peakBandDb + EqStudioDsp.preampDb
    val hasClipRisk = eqEnabled && effectivePeakDb > 10
    val curveBrush = remember(accent) {
        Brush.horizontalGradient(listOf(accent, Color(0xFF64D2FF), Color(0xFFBF5AF2)))
    }

    Column(
        modifier
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onDismiss != null) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .appGlass(shape = CircleShape, tier = GlassTier.CHROME, sampleBackdrop = false)
                            .bouncyClick(onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Studio EQ", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = when {
                            isComparing -> "Bypassed — listening to raw audio"
                            !eqEnabled -> "Equalizer turned off"
                            !hasSession -> "Play a track to audition changes"
                            activeCustomName != null -> "Custom • $activeCustomName"
                            else -> selectedPreset
                        },
                        color = if (isComparing) WarnAmber else Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HoldToComparePill(
                    enabled = eqEnabled,
                    isBypassed = isComparing,
                    onBypassChange = { bypass ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        EqStudioDsp.setCompareBypass(bypass)
                    }
                )
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = eqEnabled,
                    onCheckedChange = { EqualizerManager.toggleEnable(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accent,
                        uncheckedTrackColor = TrackInactive,
                        uncheckedThumbColor = Muted,
                        uncheckedBorderColor = Color.Transparent
                    )
                )
            }
        }

        // Auto-suggest
        AnimatedVisibility(
                visible = suggestion != null && suggestion != selectedPreset,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
                if (suggestion != null) {
                    SuggestionCard(suggestion, accent) {
                        activeCustomName = null
                        EqualizerManager.applyPreset(suggestion)
                    }
                }
            }

            AnimatedVisibility(
                visible = hasClipRisk,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appGlass(
                            shape = RoundedCornerShape(18.dp),
                            tier = GlassTier.ACCENT,
                            accent = WarnAmber,
                            sampleBackdrop = false
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = WarnAmber, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("High Peak Gain (+$effectivePeakDb dB)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Normalize to keep your curve clean without clipping", color = Color.White.copy(alpha = 0.72f), fontSize = 11.sp)
                    }
                    GlassPill(
                        selected = false,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            EqStudioDsp.normalizeHeadroom()
                            Toast.makeText(context, "Curve headroom normalized", Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Normalize", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EqControlMode.entries.forEach { mode ->
                    val selectedMode = mode == controlMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (selectedMode) Modifier.appGlass(
                                    shape = CircleShape,
                                    tier = GlassTier.ACCENT,
                                    accent = accent,
                                    sampleBackdrop = false
                                ) else Modifier.clip(CircleShape)
                            )
                            .bouncyClick {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controlMode = mode
                                when (mode) {
                                    EqControlMode.TONE -> EqualizerManager.setTone(toneX, toneY, focusedTone)
                                    EqControlMode.BANDS -> EqualizerManager.controlMode = "BANDS"
                                    EqControlMode.CURVE -> EqualizerManager.controlMode = "CURVE"
                                }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            mode.label,
                            color = if (selectedMode) Color.White else Muted,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            when (controlMode) {
                EqControlMode.CURVE -> InteractiveCurveCard(
                    levels = EqualizerManager.bandLevels,
                    frequencies = EqualizerManager.bandFrequencies,
                    enabled = eqEnabled,
                    accent = accent,
                    curveBrush = curveBrush,
                    onBandChange = { index, level ->
                        activeCustomName = null
                        EqualizerManager.setBand(index, level)
                    }
                )

                EqControlMode.TONE -> GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Box(Modifier.fillMaxWidth()) {
                        TonePad(
                            x = toneX,
                            y = toneY,
                            enabled = eqEnabled,
                            accent = accent,
                            onChange = { x, y ->
                                activeCustomName = null
                                toneX = x
                                toneY = y
                                EqualizerManager.setTone(x, y, focusedTone)
                            }
                        )
                        Text(
                            "WARM",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterStart).padding(start = 10.dp)
                        )
                        Text(
                            "BRIGHT",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)
                        )
                        Text(
                            "PUNCHY",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                        )
                        Text(
                            "SMOOTH",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassPill(
                                selected = !focusedTone,
                                onClick = {
                                    activeCustomName = null
                                    focusedTone = false
                                    EqualizerManager.setTone(toneX, toneY, false)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text("Broad", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            GlassPill(
                                selected = focusedTone,
                                onClick = {
                                    activeCustomName = null
                                    focusedTone = true
                                    EqualizerManager.setTone(toneX, toneY, true)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text("Focused", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Text(
                            text = "Tilt ${toneX.roundToInt()} • Shape ${toneY.roundToInt()}",
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                }

                EqControlMode.BANDS -> GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Graphic Bands (dB)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (hasClipRisk) "Peak +$effectivePeakDb dB" else "Headroom OK",
                            color = if (hasClipRisk) WarnAmber else SafeGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EqualizerManager.bandLevels.forEachIndexed { index, level ->
                            VerticalBandSlider(
                                level = level,
                                frequency = EqualizerManager.bandFrequencies.getOrElse(index) { "" },
                                enabled = eqEnabled,
                                accent = accent,
                                onLevelChange = {
                                    activeCustomName = null
                                    EqualizerManager.setBand(index, it)
                                }
                            )
                        }
                    }
                }
            }

            GlassCard(shape = RoundedCornerShape(24.dp), contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Sound Enhancer", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassPill(
                            selected = false,
                            onClick = { showSavePresetDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, null, tint = accent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        GlassPill(
                            selected = false,
                            onClick = {
                                activeCustomName = null
                                EqualizerManager.reset()
                                EqStudioDsp.resetExtras()
                                Toast.makeText(context, "Equalizer flattened", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text("Flat", color = Color.White.copy(alpha = 0.80f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                EnhancerSlider(
                    label = "Preamp / Loudness",
                    valueLabel = "+${EqStudioDsp.preampDb} dB",
                    value = EqStudioDsp.preampDb.toFloat(),
                    valueRange = 0f..10f,
                    enabled = eqEnabled,
                    accent = accent,
                    onChange = {
                        activeCustomName = null
                        EqStudioDsp.setPreamp(it.roundToInt())
                    }
                )
                EnhancerSlider(
                    label = "Bass Boost",
                    valueLabel = "${EqualizerManager.bassBoostStrength / 10}%",
                    value = EqualizerManager.bassBoostStrength.toFloat(),
                    valueRange = 0f..1000f,
                    enabled = eqEnabled,
                    accent = accent,
                    onChange = {
                        activeCustomName = null
                        EqualizerManager.setBass(it.roundToInt())
                    }
                )
                EnhancerSlider(
                    label = "3D Stage Virtualizer",
                    valueLabel = "${EqualizerManager.virtualizerStrength / 10}%",
                    value = EqualizerManager.virtualizerStrength.toFloat(),
                    valueRange = 0f..1000f,
                    enabled = eqEnabled,
                    accent = accent,
                    onChange = {
                        activeCustomName = null
                        EqualizerManager.setVirtual(it.roundToInt())
                    }
                )
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                Spacer(Modifier.height(12.dp))
                Text("Room Acoustics (Reverb)", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RoomReverbPreset.entries, key = { it.name }) { room ->
                        val active = EqStudioDsp.reverb == room
                        GlassPill(
                            selected = active,
                            onClick = {
                                if (eqEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeCustomName = null
                                    EqStudioDsp.setReverbPreset(room)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = room.label,
                                color = if (active) Color.White else Muted,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Presets & AutoEQ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (presetQuery.isEmpty()) {
                            Text(
                                "Search headphones, genres, scenes...",
                                color = Color.White.copy(alpha = 0.42f),
                                fontSize = 13.sp
                            )
                        }
                        BasicTextField(
                            value = presetQuery,
                            onValueChange = { presetQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (presetQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = Muted,
                            modifier = Modifier.size(18.dp).clickable { presetQuery = "" }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EqCategory.entries, key = { it.name }) { item ->
                        val active = item == category
                        GlassPill(
                            selected = active,
                            onClick = { category = item },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            val categoryTitle = if (item == EqCategory.CUSTOM && EqStudioDsp.customPresets.isNotEmpty()) {
                                "${item.label} (${EqStudioDsp.customPresets.size})"
                            } else item.label
                            Text(
                                categoryTitle,
                                color = if (active) Color.White else Muted,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                val query = presetQuery.trim()
                val matchingCustom = EqStudioDsp.customPresets.filter {
                    (category == EqCategory.ALL || category == EqCategory.CUSTOM) &&
                        (query.isEmpty() || it.name.contains(query, ignoreCase = true))
                }
                val matchingProfiles = remember(category, query, profiles) {
                    if (category == EqCategory.CUSTOM) emptyList()
                    else profiles.filter { profile ->
                        val categoryMatches = category == EqCategory.ALL || categoryOf(profile) == category
                        val queryMatches = query.isEmpty() ||
                            profile.name.contains(query, ignoreCase = true) ||
                            profile.brand.contains(query, ignoreCase = true)
                        categoryMatches && queryMatches
                    }
                }

                if (matchingCustom.isEmpty() && matchingProfiles.isEmpty()) {
                    GlassCard(shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(16.dp)) {
                        Text(
                            text = if (category == EqCategory.CUSTOM) {
                                "No saved presets yet — tap Save above to store your current sound."
                            } else {
                                "No presets match \"$presetQuery\""
                            },
                            color = Muted,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(matchingCustom, key = { "custom_${it.name}" }) { preset ->
                            PresetGlassCard(
                                name = preset.name,
                                subtitle = "Custom • +${preset.preampDb} dB",
                                levels = preset.bandLevels,
                                selected = activeCustomName == preset.name,
                                accent = accent,
                                curveBrush = curveBrush,
                                onDelete = {
                                    EqStudioDsp.deleteCustomPreset(preset.name)
                                    if (activeCustomName == preset.name) activeCustomName = null
                                },
                                onClick = {
                                    activeCustomName = preset.name
                                    EqStudioDsp.applyCustomPreset(preset)
                                }
                            )
                        }
                        items(matchingProfiles, key = { it.name }) { profile ->
                            PresetGlassCard(
                                name = profile.name,
                                subtitle = profile.brand,
                                levels = profile.bandLevels,
                                selected = activeCustomName == null && profile.name == selectedPreset,
                                accent = accent,
                                curveBrush = curveBrush,
                                onClick = {
                                    activeCustomName = null
                                    EqualizerManager.applyPreset(profile.name)
                                }
                            )
                        }
                    }
                }
            }

            if (showSavePresetDialog) {
                SaveCustomPresetDialog(
                    accent = accent,
                    onDismiss = { showSavePresetDialog = false },
                    onSave = { name ->
                        if (EqStudioDsp.saveCustomPreset(name)) {
                            activeCustomName = name.trim()
                            Toast.makeText(context, "Saved preset \"${name.trim()}\"", Toast.LENGTH_SHORT).show()
                        }
                        showSavePresetDialog = false
                    }
                )
            }
        }
    }

/* ───────────── Pieces ───────────── */

@Composable
private fun HoldToComparePill(
    enabled: Boolean,
    isBypassed: Boolean,
    onBypassChange: (Boolean) -> Unit,
) {
    val latestCallback by rememberUpdatedState(onBypassChange)
    val latestEnabled by rememberUpdatedState(enabled)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .appGlass(
                shape = CircleShape,
                tier = if (isBypassed) GlassTier.ACCENT else GlassTier.SUBTLE,
                accent = WarnAmber,
                sampleBackdrop = false
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false).consume()
                    if (!latestEnabled) return@awaitEachGesture
                    latestCallback(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        latestCallback(false)
                    }
                }
            }
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Icon(Icons.AutoMirrored.Rounded.CompareArrows, "Hold to compare raw audio", tint = Color.White, modifier = Modifier.size(15.dp))
        Text(if (isBypassed) "RAW" else "A/B", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun InteractiveCurveCard(
    levels: List<Int>,
    frequencies: List<String>,
    enabled: Boolean,
    accent: Color,
    curveBrush: Brush,
    onBandChange: (Int, Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val onChange by rememberUpdatedState(onBandChange)
    val currentLevels by rememberUpdatedState(levels)
    var activeIndex by remember { mutableIntStateOf(-1) }

    GlassCard(shape = RoundedCornerShape(24.dp), contentPadding = PaddingValues(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val activeLevel = levels.getOrNull(activeIndex)
            Text(
                text = if (activeLevel != null && activeIndex in frequencies.indices) {
                    "${frequencies[activeIndex]} • ${if (activeLevel > 0) "+" else ""}$activeLevel dB"
                } else "Touch & drag across curve to sculpt",
                color = if (activeLevel != null) accent else Muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text("±15 dB", color = Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black.copy(alpha = 0.42f))
                .border(0.6.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(enabled, levels.size) {
                        if (!enabled || levels.isEmpty()) return@pointerInput
                        var previousIndex = -1
                        var previousDb = 0
                        fun update(point: Offset) {
                            val inset = 18.dp.toPx()
                            val usableWidth = (size.width - inset * 2).coerceAtLeast(1f)
                            val usableHeight = (size.height - inset * 2).coerceAtLeast(1f)
                            val x = ((point.x - inset) / usableWidth).coerceIn(0f, 1f)
                            val index = (x * (levels.size - 1)).roundToInt().coerceIn(0, levels.lastIndex)
                            val y = ((point.y - inset) / usableHeight).coerceIn(0f, 1f)
                            val db = ((1f - 2f * y) * MAX_DB).roundToInt().coerceIn(-15, 15)
                            activeIndex = index
                            var changed = false
                            val distance = abs(index - previousIndex)
                            if (previousIndex >= 0 && distance > 1) {
                                for (step in 1 until distance) {
                                    val fraction = step.toFloat() / distance
                                    val interpolatedIndex = previousIndex + (index - previousIndex) * step / distance
                                    val interpolatedDb = (previousDb + (db - previousDb) * fraction).roundToInt()
                                    if (currentLevels.getOrNull(interpolatedIndex) != interpolatedDb) {
                                        onChange(interpolatedIndex, interpolatedDb)
                                        changed = true
                                    }
                                }
                            }
                            if (currentLevels.getOrNull(index) != db) {
                                onChange(index, db)
                                changed = true
                            }
                            if (changed) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            previousIndex = index
                            previousDb = db
                        }
                        detectDragGestures(
                            onDragStart = ::update,
                            onDragEnd = {
                                activeIndex = -1
                                previousIndex = -1
                            },
                            onDragCancel = {
                                activeIndex = -1
                                previousIndex = -1
                            }
                        ) { change, _ ->
                            change.consume()
                            update(change.position)
                        }
                    }
                    .pointerInput(enabled, levels.size) {
                        if (!enabled || levels.isEmpty()) return@pointerInput
                        detectTapGestures { point ->
                            val inset = 18.dp.toPx()
                            val usableWidth = (size.width - inset * 2).coerceAtLeast(1f)
                            val usableHeight = (size.height - inset * 2).coerceAtLeast(1f)
                            val x = ((point.x - inset) / usableWidth).coerceIn(0f, 1f)
                            val index = (x * (levels.size - 1)).roundToInt().coerceIn(0, levels.lastIndex)
                            val y = ((point.y - inset) / usableHeight).coerceIn(0f, 1f)
                            onChange(index, ((1f - 2f * y) * MAX_DB).roundToInt().coerceIn(-15, 15))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
            ) {
                if (levels.size < 2) return@Canvas
                val inset = 18.dp.toPx()
                val width = size.width - inset * 2
                val height = size.height - inset * 2
                val zeroY = inset + height / 2f
                for (step in 0..4) {
                    val y = inset + height * (step / 4f)
                    drawLine(
                        Color.White.copy(alpha = if (step == 2) 0.22f else 0.07f),
                        Offset(inset, y),
                        Offset(size.width - inset, y),
                        if (step == 2) 1.2.dp.toPx() else 0.75.dp.toPx()
                    )
                }
                val points = levels.mapIndexed { index, db ->
                    Offset(
                        inset + width * index / (levels.size - 1),
                        zeroY - db / MAX_DB * height / 2f
                    )
                }
                points.forEach { point ->
                    drawLine(
                        Color.White.copy(alpha = 0.06f),
                        Offset(point.x, inset),
                        Offset(point.x, size.height - inset),
                        0.8.dp.toPx()
                    )
                }
                val spline = eqSmoothPath(points)
                val fill = Path().apply {
                    addPath(spline)
                    lineTo(points.last().x, zeroY)
                    lineTo(points.first().x, zeroY)
                    close()
                }
                drawPath(
                    fill,
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = if (enabled) 0.34f else 0.08f),
                            Color(0xFF64D2FF).copy(alpha = if (enabled) 0.10f else 0.02f),
                            Color.Transparent
                        ),
                        startY = inset,
                        endY = size.height - inset
                    )
                )
                drawPath(
                    spline,
                    if (enabled) curveBrush else Brush.horizontalGradient(listOf(Muted, Muted)),
                    style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                points.forEachIndexed { index, point ->
                    val focused = index == activeIndex
                    if (focused && enabled) drawCircle(accent.copy(alpha = 0.3f), 15.dp.toPx(), point)
                    drawCircle(
                        if (focused) accent else Color.White.copy(alpha = if (enabled) 0.95f else 0.35f),
                        if (focused) 6.5.dp.toPx() else 4.2.dp.toPx(),
                        point
                    )
                    drawCircle(Color.Black.copy(alpha = 0.55f), 2.dp.toPx(), point)
                }
            }
            Column(
                Modifier.align(Alignment.CenterStart).fillMaxHeight().padding(vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("+15", "+7.5", "0", "−7.5", "−15").forEach {
                    Text(it, color = Color.White.copy(alpha = 0.48f), fontSize = 8.sp)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val stride = if (frequencies.size > 6) 2 else 1
            frequencies.forEachIndexed { index, label ->
                if (index % stride == 0 || index == frequencies.lastIndex) {
                    Text(label, color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun EnhancerSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accent: Color,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            color = Color.White.copy(alpha = if (enabled) 0.92f else 0.45f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(valueLabel, color = if (enabled) accent else Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = valueRange,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = accent,
            inactiveTrackColor = TrackInactive
        )
    )
}

@Composable
private fun PresetGlassCard(
    name: String,
    subtitle: String,
    levels: List<Int>,
    selected: Boolean,
    accent: Color,
    curveBrush: Brush,
    onDelete: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(136.dp)
            .appGlass(
                shape = RoundedCornerShape(20.dp),
                tier = if (selected) GlassTier.ACCENT else GlassTier.SUBTLE,
                accent = accent,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.fillMaxWidth()) {
            MiniCurve(levels, Modifier.fillMaxWidth().height(36.dp), selected, curveBrush)
            if (onDelete != null) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Delete preset",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.TopEnd).size(20.dp).clickable(onClick = onDelete)
                )
            }
        }
        Text(
            name,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.88f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(subtitle, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SaveCustomPresetDialog(
    accent: Color,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text("Save Custom Preset", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Saves bands, bass, stage, preamp and room reverb.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .appGlass(shape = CircleShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (name.isEmpty()) Text("Preset name", color = Color.White.copy(alpha = 0.42f), fontSize = 14.sp)
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = Muted) }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = name.isNotBlank(),
                    onClick = { onSave(name) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) {
                    Text("Save Preset", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun toneCurve(x: Float, y: Float, focused: Boolean): List<Int> {
    val last = EqualizerManager.bandFrequencies.lastIndex.coerceAtLeast(1)
    return EqualizerManager.bandFrequencies.indices.map { index ->
        val position = index / last.toFloat() * 2f - 1f
        val tilt = x * position
        val contourWeight = if (focused) {
            kotlin.math.exp(-(position * position) / 0.18f)
        } else {
            1f - kotlin.math.abs(position)
        }
        (tilt + y * contourWeight).roundToInt().coerceIn(-MAX_DB.toInt(), MAX_DB.toInt())
    }
}

@Composable
private fun TonePad(
    x: Float,
    y: Float,
    enabled: Boolean,
    accent: Color,
    onChange: (Float, Float) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val latestOnChange by rememberUpdatedState(onChange)
    val animatedX by animateFloatAsState(
        targetValue = x,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "tonePadX",
    )
    val animatedY by animateFloatAsState(
        targetValue = y,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "tonePadY",
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Surface1)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { point ->
                        val nextX = ((point.x / size.width) * 30f - 15f).coerceIn(-15f, 15f)
                        val nextY = (15f - (point.y / size.height) * 30f).coerceIn(-15f, 15f)
                        latestOnChange(nextX, nextY)
                    },
                ) { change, _ ->
                    change.consume()
                    val nextX = ((change.position.x / size.width) * 30f - 15f).coerceIn(-15f, 15f)
                    val nextY = (15f - (change.position.y / size.height) * 30f).coerceIn(-15f, 15f)
                    latestOnChange(nextX, nextY)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val spacingX = size.width / 10f
        val spacingY = size.height / 10f
        for (column in 0..10) {
            for (row in 0..10) {
                drawCircle(
                    color = Muted.copy(alpha = if (column == 5 || row == 5) 0.6f else 0.25f),
                    radius = 2.dp.toPx(),
                    center = Offset(column * spacingX, row * spacingY),
                )
            }
        }

        drawLine(Surface2, Offset(center.x, 0f), Offset(center.x, size.height), 1.dp.toPx())
        drawLine(Surface2, Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx())
        val puck = Offset(
            ((animatedX + 15f) / 30f * size.width).coerceIn(0f, size.width),
            ((15f - animatedY) / 30f * size.height).coerceIn(0f, size.height),
        )
        drawCircle(accent.copy(alpha = if (enabled) 0.32f else 0.12f), 24.dp.toPx(), puck)
        drawCircle(Color.White.copy(alpha = if (enabled) 1f else 0.45f), 10.dp.toPx(), puck)
    }
}

@Composable
private fun VerticalBandSlider(
    level: Int,
    frequency: String,
    enabled: Boolean,
    accent: Color,
    onLevelChange: (Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val latestOnChange by rememberUpdatedState(onLevelChange)
    val latestLevel by rememberUpdatedState(level)
    val animatedLevel by animateFloatAsState(
        targetValue = level.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "eqBand$frequency",
    )
    Column(
        Modifier.width(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (level > 0) "+$level" else "$level",
            color = if (enabled && level != 0) accent else Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(142.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    fun levelAt(y: Float): Int {
                        val inset = 8.dp.toPx()
                        val fraction = ((y - inset) / (size.height - inset * 2f)).coerceIn(0f, 1f)
                        return ((1f - 2f * fraction) * MAX_DB)
                            .roundToInt()
                            .coerceIn(-MAX_DB.toInt(), MAX_DB.toInt())
                    }

                    detectDragGestures(
                        onDragStart = { latestOnChange(levelAt(it.y)) },
                    ) { change, _ ->
                        change.consume()
                        val newLevel = levelAt(change.position.y)
                        if (newLevel != latestLevel) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnChange(newLevel)
                        }
                    }
                },
        ) {
            val trackWidth = 5.dp.toPx()
            val centerX = size.width / 2f
            val top = 8.dp.toPx()
            val bottom = size.height - top
            val centerY = size.height / 2f
            val knobY = centerY - animatedLevel / MAX_DB * (size.height / 2f - top)
            drawRoundRect(
                color = Surface2,
                topLeft = Offset(centerX - trackWidth / 2f, top),
                size = Size(trackWidth, bottom - top),
                cornerRadius = CornerRadius(trackWidth / 2f),
            )
            drawLine(
                color = Muted.copy(alpha = 0.6f),
                start = Offset(centerX - 7.dp.toPx(), centerY),
                end = Offset(centerX + 7.dp.toPx(), centerY),
                strokeWidth = 1.dp.toPx(),
            )
            if (abs(animatedLevel) > 0.05f) {
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(centerX - trackWidth / 2f, minOf(centerY, knobY)),
                    size = Size(trackWidth, abs(centerY - knobY)),
                    cornerRadius = CornerRadius(trackWidth / 2f),
                )
            }
            drawCircle(Color.Black.copy(alpha = 0.24f), 7.dp.toPx(), Offset(centerX, knobY + 1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = if (enabled) 1f else 0.45f), 6.dp.toPx(), Offset(centerX, knobY))
        }
        Text(
            text = frequency,
            color = Muted,
            fontSize = 9.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun SuggestionCard(name: String, accent: Color, onApply: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .appGlass(
                shape = RoundedCornerShape(20.dp),
                tier = GlassTier.ACCENT,
                accent = accent,
                sampleBackdrop = false
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = accent, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Suggested from your recent tracks", color = Muted, fontSize = 12.sp)
            Text(name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Button(
            onClick = onApply,
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            shape = CircleShape
        ) { Text("Apply") }
    }
}

@Composable
private fun StrengthSlider(label: String, value: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    Row {
        Text(label, color = Color.White, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text("${value / 10}%", color = Cyan, fontWeight = FontWeight.SemiBold)
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.roundToInt()) },
        valueRange = 0f..1000f,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Violet,
            inactiveTrackColor = Surface2
        )
    )
}

@Composable
private fun CategoryTabs(selected: EqCategory, onSelect: (EqCategory) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Surface1).padding(4.dp)) {
        EqCategory.values().forEach { c ->
            val active = c == selected
            val bg by animateColorAsState(if (active) Surface2 else Color.Transparent, label = "tab")
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(bg)
                    .clickable { onSelect(c) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(c.label, color = if (active) Color.White else Muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun PresetCard(profile: AutoEqProfile, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) BorderStroke(1.5.dp, AccentBrush) else BorderStroke(1.dp, Surface2)
    Column(
        Modifier
            .width(128.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) Surface2 else Surface1)
            .border(border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MiniCurve(profile.bandLevels, Modifier.fillMaxWidth().height(36.dp), selected)
        Column {
            Text(
                profile.name,
                color = if (selected) Color.White else Color.White.copy(.85f),
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, minLines = 2
            )
            Text(profile.brand, color = Muted, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MiniCurve(
    levels: List<Int>,
    modifier: Modifier,
    highlighted: Boolean,
    curveBrush: Brush = AccentBrush,
) {
    Canvas(modifier) {
        if (levels.size < 2) return@Canvas
        val stepX = size.width / (levels.size - 1)
        val mid = size.height / 2
        val amp = size.height / 2 - 4.dp.toPx()
        val pts = levels.mapIndexed { i, g -> Offset(i * stepX, mid - g / MAX_DB * amp) }
        drawLine(Surface2, Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx())
        drawPath(
            eqSmoothPath(pts),
            brush = if (highlighted) curveBrush else Brush.horizontalGradient(listOf(Muted, Muted)),
            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** Smooth curve through points using horizontal-tangent cubic segments (never overshoots). */
private fun eqSmoothPath(pts: List<Offset>): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        val a = pts[i - 1]
        val b = pts[i]
        val mx = (a.x + b.x) / 2f
        cubicTo(mx, a.y, mx, b.y, b.x, b.y)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\EqBottomSheet.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\Eqextras.kt =====
package com.deep.musicplayer

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings

/**
 * Bands: 20, 50, 100, 250, 500, 1K, 2K, 5K, 10K, 20K   (dB, -15..+15)
 * Args : name, brand, bandLevels, bassBoost (0..1000), virtualizer (0..1000)
 *
 * Headphone curves are approximate "flavour" tunings, not measured AutoEq data.
 */
val extraAutoEqProfiles: List<AutoEqProfile> = listOf(

    // ── Spatial / cinematic (Dolby- & Dirac-style feel, no licensed tech) ──
    AutoEqProfile("Cinematic Surround", "Spatial", listOf(5, 4, 2, 0, -1, 1, 2, 4, 5, 4), 500, 850),
    AutoEqProfile("Wide Stage", "Spatial", listOf(2, 1, 0, -1, 0, 1, 2, 3, 4, 4), 200, 950),
    AutoEqProfile("Studio Clarity", "Spatial", listOf(0, 0, -1, -1, 0, 1, 3, 4, 3, 2), 0, 350),
    AutoEqProfile("Room Correction Lite", "Spatial", listOf(3, 2, 0, -2, -1, 0, 1, 1, 0, -1), 100, 300),
    AutoEqProfile("Concert Hall", "Spatial", listOf(1, 2, 2, 1, 0, 0, 1, 2, 3, 3), 150, 700),

    // ── More genres ──
    AutoEqProfile("Bollywood / Indian Pop", "Genre", listOf(3, 4, 3, 1, 1, 3, 4, 3, 3, 2), 450, 250),
    AutoEqProfile("Trap / Drill", "Genre", listOf(8, 7, 4, 0, -1, 0, 2, 3, 3, 2), 950, 250),
    AutoEqProfile("Techno / House", "Genre", listOf(6, 5, 3, 0, -1, 1, 3, 4, 4, 4), 750, 350),
    AutoEqProfile("R&B / Soul", "Genre", listOf(4, 5, 4, 2, 0, 0, 1, 2, 3, 2), 550, 200),
    AutoEqProfile("Indie / Alternative", "Genre", listOf(2, 2, 1, 0, 1, 2, 3, 3, 2, 1), 250, 200),
    AutoEqProfile("Acoustic Guitar", "Genre", listOf(2, 2, 1, 2, 3, 2, 2, 3, 3, 2), 150, 100),
    AutoEqProfile("Orchestral Wide", "Genre", listOf(1, 2, 2, 1, 0, 0, 1, 2, 3, 3), 100, 500),

    // ── Situations ──
    AutoEqProfile("Night Mode", "Quiet", listOf(-4, -3, -2, 0, 2, 3, 2, 0, -2, -3), 0, 0),
    AutoEqProfile("Car Ride", "Drive", listOf(6, 5, 3, 1, 0, 1, 3, 5, 4, 3), 650, 300),
    AutoEqProfile("Phone Speaker Boost", "Speaker", listOf(-6, -4, -2, 2, 3, 4, 4, 3, 2, 1), 0, 0),
    AutoEqProfile("Warm & Smooth", "Relax", listOf(3, 3, 2, 1, 0, -1, -2, -3, -4, -5), 300, 150),

    // ── More headphones / earbuds ──
    AutoEqProfile("Galaxy Buds2 Pro", "Samsung", listOf(3, 3, 2, 0, 0, 2, 3, 3, 2, 1), 400, 250),
    AutoEqProfile("boAt Rockerz", "boAt", listOf(5, 4, 3, 1, 0, 1, 3, 4, 3, 2), 600, 200),
    AutoEqProfile("Beats Studio Pro", "Beats", listOf(4, 4, 3, 1, 0, 1, 2, 3, 3, 2), 550, 250),
    AutoEqProfile("JBL Tune 770NC", "JBL", listOf(4, 3, 2, 0, 0, 1, 3, 4, 3, 2), 500, 200),
)

/**
 * Hooks into the device's own spatial audio (which is Dolby Atmos on some phones).
 * An app can't turn it on itself; it can only detect it and open system settings.
 */
object SpatialAudioHelper {

    /** True when the device supports spatial audio AND the user has it switched on. */
    fun isSystemSpatialActive(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) return false // Android 12L+
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val s = am.spatializer
            s.isAvailable && s.isEnabled
        } catch (e: Exception) {
            false
        }
    }

    /** Opens the system Sound settings (where Dolby Atmos / spatial audio lives). */
    fun openSystemSoundSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            // no-op if the OEM doesn't handle it
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\Eqextras.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\EqStudioDsp.kt =====
package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class CustomEqPreset(
    val name: String,
    val bandLevels: List<Int>,
    val bassBoost: Int,
    val virtualizer: Int,
    val preampDb: Int,
    val reverbPreset: Int,
)

enum class RoomReverbPreset(val label: String, val presetValue: Short) {
    OFF("Off", PresetReverb.PRESET_NONE),
    SMALL_ROOM("Room", PresetReverb.PRESET_SMALLROOM),
    STUDIO("Studio", PresetReverb.PRESET_MEDIUMROOM),
    HALL("Hall", PresetReverb.PRESET_LARGEHALL),
    PLATE("Plate", PresetReverb.PRESET_PLATE),
}

object EqStudioDsp {
    private const val TAG = "EqStudioDsp"
    private const val PREF_NAME = "lyra_eq_studio_prefs"
    private const val KEY_PREAMP_DB = "preamp_db"
    private const val KEY_REVERB_ORDINAL = "reverb_ordinal"
    private const val KEY_CUSTOM_PRESETS = "custom_presets_json"

    private var prefs: SharedPreferences? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var presetReverb: PresetReverb? = null
    private var attachedSessionId = 0

    var preampDb by mutableIntStateOf(0)
        private set

    var reverb by mutableStateOf(RoomReverbPreset.OFF)
        private set

    var isBypassedForCompare by mutableStateOf(false)
        private set

    val customPresets = mutableStateListOf<CustomEqPreset>()

    fun init(context: Context) {
        if (prefs != null) return
        val preferences = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs = preferences
        preampDb = preferences.getInt(KEY_PREAMP_DB, 0).coerceIn(0, 10)
        reverb = RoomReverbPreset.entries.getOrElse(preferences.getInt(KEY_REVERB_ORDINAL, 0)) {
            RoomReverbPreset.OFF
        }
        loadCustomPresets(preferences)
    }

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        }.onFailure { Log.w(TAG, "LoudnessEnhancer unavailable: ${it.message}") }

        runCatching {
            presetReverb = PresetReverb(0, audioSessionId)
        }.onFailure { Log.w(TAG, "PresetReverb unavailable: ${it.message}") }

        applyHardwareEffects()
    }

    fun setPreamp(db: Int) {
        preampDb = db.coerceIn(0, 10)
        prefs?.edit()?.putInt(KEY_PREAMP_DB, preampDb)?.apply()
        applyHardwareEffects()
    }

    fun setReverbPreset(preset: RoomReverbPreset) {
        reverb = preset
        prefs?.edit()?.putInt(KEY_REVERB_ORDINAL, preset.ordinal)?.apply()
        applyHardwareEffects()
    }

    fun setCompareBypass(bypass: Boolean) {
        isBypassedForCompare = bypass
        EqualizerManager.setCompareBypass(bypass)
        applyHardwareEffects()
    }

    fun syncWithMasterEnable() {
        applyHardwareEffects()
    }

    fun resetExtras() {
        setPreamp(0)
        setReverbPreset(RoomReverbPreset.OFF)
    }

    fun normalizeHeadroom(maxSafePeakDb: Int = 6) {
        val bands = EqualizerManager.bandLevels.toList()
        val peak = bands.maxOrNull() ?: return
        if (peak <= maxSafePeakDb) return

        val shift = peak - maxSafePeakDb
        EqualizerManager.setBands(bands.map { (it - shift).coerceIn(-15, 15) })
        if (preampDb > 4) setPreamp(4)
    }

    fun saveCustomPreset(rawName: String): Boolean {
        val name = rawName.trim()
        if (name.isBlank()) return false
        val preset = CustomEqPreset(
            name = name,
            bandLevels = EqualizerManager.bandLevels.toList(),
            bassBoost = EqualizerManager.bassBoostStrength,
            virtualizer = EqualizerManager.virtualizerStrength,
            preampDb = preampDb,
            reverbPreset = reverb.ordinal,
        )
        customPresets.removeAll { it.name.equals(name, ignoreCase = true) }
        customPresets.add(0, preset)
        persistCustomPresets()
        return true
    }

    fun applyCustomPreset(preset: CustomEqPreset) {
        if (!EqualizerManager.isEnabled) EqualizerManager.toggleEnable(true)
        EqualizerManager.setBands(
            EqualizerManager.bandLevels.indices.map { index ->
                preset.bandLevels.getOrElse(index) { 0 }.coerceIn(-15, 15)
            }
        )
        EqualizerManager.setBass(preset.bassBoost)
        EqualizerManager.setVirtual(preset.virtualizer)
        setPreamp(preset.preampDb)
        setReverbPreset(RoomReverbPreset.entries.getOrElse(preset.reverbPreset) {
            RoomReverbPreset.OFF
        })
    }

    fun deleteCustomPreset(name: String) {
        customPresets.removeAll { it.name == name }
        persistCustomPresets()
    }

    private fun applyHardwareEffects() {
        val active = EqualizerManager.isEnabled && !isBypassedForCompare
        runCatching {
            loudnessEnhancer?.let { enhancer ->
                enhancer.setTargetGain(if (active) preampDb * 100 else 0)
                enhancer.enabled = active && preampDb > 0
            }
        }.onFailure { Log.w(TAG, "Unable to apply preamp: ${it.message}") }
        runCatching {
            presetReverb?.let { effect ->
                effect.preset = if (active) reverb.presetValue else PresetReverb.PRESET_NONE
                effect.enabled = active && reverb != RoomReverbPreset.OFF
            }
        }.onFailure { Log.w(TAG, "Unable to apply reverb: ${it.message}") }
    }

    private fun loadCustomPresets(preferences: SharedPreferences) {
        val raw = preferences.getString(KEY_CUSTOM_PRESETS, null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val restored = buildList {
                for (index in 0 until array.length()) {
                    val json = array.optJSONObject(index) ?: continue
                    val bandsJson = json.optJSONArray("bands") ?: continue
                    val name = json.optString("name").trim()
                    if (name.isBlank()) continue
                    add(
                        CustomEqPreset(
                            name = name,
                            bandLevels = List(bandsJson.length()) { bandIndex ->
                                bandsJson.optInt(bandIndex, 0).coerceIn(-15, 15)
                            },
                            bassBoost = json.optInt("bass", 0).coerceIn(0, 1000),
                            virtualizer = json.optInt("virtual", 0).coerceIn(0, 1000),
                            preampDb = json.optInt("preamp", 0).coerceIn(0, 10),
                            reverbPreset = json.optInt("reverb", 0),
                        )
                    )
                }
            }
            customPresets.clear()
            customPresets.addAll(restored)
        }.onFailure { Log.w(TAG, "Unable to load custom presets: ${it.message}") }
    }

    private fun persistCustomPresets() {
        val preferences = prefs ?: return
        val array = JSONArray()
        customPresets.forEach { preset ->
            array.put(
                JSONObject()
                    .put("name", preset.name)
                    .put("bands", JSONArray(preset.bandLevels))
                    .put("bass", preset.bassBoost)
                    .put("virtual", preset.virtualizer)
                    .put("preamp", preset.preampDb)
                    .put("reverb", preset.reverbPreset)
            )
        }
        preferences.edit().putString(KEY_CUSTOM_PRESETS, array.toString()).apply()
    }

    fun releaseEffects() {
        if (isBypassedForCompare) setCompareBypass(false)
        runCatching { loudnessEnhancer?.release() }
            .onFailure { Log.w(TAG, "Unable to release preamp effect: ${it.message}") }
        runCatching { presetReverb?.release() }
            .onFailure { Log.w(TAG, "Unable to release reverb effect: ${it.message}") }
        loudnessEnhancer = null
        presetReverb = null
        attachedSessionId = 0
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\EqStudioDsp.kt =====

