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
import okhttp3.Request
import org.json.JSONObject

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

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webView?.stopLoading()
                webView?.destroy()
                webView = null
            }
        }
    }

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
                                val cleanCookie = SpotifyAuthManager.extractSpDc(manualSpDcInput)
                                    ?: manualSpDcInput.trim().removePrefix("sp_dc=").substringBefore(";").trim()
                                if (cleanCookie.isBlank()) {
                                    Toast.makeText(context, "Please enter a valid sp_dc cookie", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }

                                isSyncingManual = true
                                scope.launch(Dispatchers.IO) {
                                    val cookieHeader = "sp_dc=$cleanCookie"
                                    var token: String? = null
                                    var tokenExpiryMs: Long? = null
                                    var userName: String? = null
                                    var userAvatar: String? = null

                                    try {
                                        val req = Request.Builder()
                                            .url("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
                                            .addHeader("User-Agent", MOBILE_USER_AGENT)
                                            .addHeader("Cookie", cookieHeader)
                                            .build()

                                        SpotifyAuthManager.sharedClient.newCall(req).execute().use { resp ->
                                            val body = resp.body?.string().orEmpty()
                                            if (resp.isSuccessful && body.contains("accessToken")) {
                                                val json = JSONObject(body)
                                                if (!json.optBoolean("isAnonymous", true)) {
                                                    token = json.optString("accessToken").takeIf { it.isNotBlank() }
                                                    tokenExpiryMs = json.optLong("accessTokenExpirationTimestampMs", 0L)
                                                        .takeIf { it > System.currentTimeMillis() }
                                                }
                                            }
                                        }
                                    } catch (_: Exception) {}

                                    if (!token.isNullOrBlank()) {
                                        try {
                                            val meReq = Request.Builder()
                                                .url("https://api.spotify.com/v1/me")
                                                .addHeader("Authorization", "Bearer $token")
                                                .build()

                                            SpotifyAuthManager.sharedClient.newCall(meReq).execute().use { meResp ->
                                                val meBody = meResp.body?.string().orEmpty()
                                                if (meResp.isSuccessful && meBody.contains("display_name")) {
                                                    val meJson = JSONObject(meBody)
                                                    userName = meJson.optString("display_name").takeIf { it.isNotBlank() }
                                                    val images = meJson.optJSONArray("images")
                                                    if (images != null && images.length() > 0) {
                                                        userAvatar = images.optJSONObject(0)?.optString("url")
                                                    }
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
                                            avatar = userAvatar,
                                            exactExpiryMs = tokenExpiryMs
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
                                                var apiToken: String? = null
                                                var apiExpiryMs: Long? = null
                                                var userName: String? = null
                                                var userAvatar: String? = null

                                                try {
                                                    val req = Request.Builder()
                                                        .url("https://open.spotify.com/get_access_token?reason=transport&productType=web_player")
                                                        .addHeader("User-Agent", MOBILE_USER_AGENT)
                                                        .addHeader("Cookie", "sp_dc=$token")
                                                        .build()

                                                    SpotifyAuthManager.sharedClient.newCall(req).execute().use { resp ->
                                                        val body = resp.body?.string().orEmpty()
                                                        if (resp.isSuccessful && body.contains("accessToken")) {
                                                            val json = JSONObject(body)
                                                            if (!json.optBoolean("isAnonymous", true)) {
                                                                apiToken = json.optString("accessToken").takeIf { it.isNotBlank() }
                                                                apiExpiryMs = json.optLong("accessTokenExpirationTimestampMs", 0L)
                                                                    .takeIf { it > System.currentTimeMillis() }
                                                            }
                                                        }
                                                    }
                                                } catch (_: Exception) {}

                                                if (!apiToken.isNullOrBlank()) {
                                                    try {
                                                        val meReq = Request.Builder()
                                                            .url("https://api.spotify.com/v1/me")
                                                            .addHeader("Authorization", "Bearer $apiToken")
                                                            .build()

                                                        SpotifyAuthManager.sharedClient.newCall(meReq).execute().use { meResp ->
                                                            val meBody = meResp.body?.string().orEmpty()
                                                            if (meResp.isSuccessful && meBody.contains("display_name")) {
                                                                val meJson = JSONObject(meBody)
                                                                userName = meJson.optString("display_name").takeIf { it.isNotBlank() }
                                                                val images = meJson.optJSONArray("images")
                                                                if (images != null && images.length() > 0) {
                                                                    userAvatar = images.optJSONObject(0)?.optString("url")
                                                                }
                                                            }
                                                        }
                                                    } catch (_: Exception) {}
                                                }

                                                withContext(Dispatchers.Main) {
                                                    SpotifyAuthManager.saveSession(
                                                        context = context,
                                                        cookies = raw,
                                                        token = apiToken,
                                                        name = userName ?: "Spotify User",
                                                        avatar = userAvatar,
                                                        exactExpiryMs = apiExpiryMs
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
