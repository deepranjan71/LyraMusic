# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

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

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\auth\YtMusicLoginDialog.kt =====
package com.deep.musicplayer.ui.auth

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.deep.musicplayer.data.innertube.YouTubeAccountSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val MUSIC_ORIGIN = "https://music.youtube.com"
private const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private const val YTCFG_PROBE = """
(function () {
  try {
    if (!window.ytcfg || !window.ytcfg.get) return null;
    var get = function (key) {
      var value = window.ytcfg.get(key);
      return (value === undefined || value === null || value === '') ? null : String(value);
    };
    return JSON.stringify({
      loggedIn: String(!!window.ytcfg.get('LOGGED_IN')),
      pageId: get('DELEGATED_SESSION_ID'),
      userName: get('USER_NAME') || get('ACCOUNT_NAME')
    });
  } catch (e) {
    return null;
  }
})()
"""

/**
 * YtMusicLoginDialog - YouTube Music Web Sign-In Dialog with WebView Cookie Interceptor
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtMusicLoginDialog(
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isCheckingSession by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1C1C1E)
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Sign in to YouTube Music",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        if (isCheckingSession) {
                            Spacer(modifier = Modifier.width(10.dp))
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                        }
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

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                // WebView Container
                Box(modifier = Modifier.weight(1f)) {
                    AndroidView(
                        factory = { webContext ->
                            WebView(webContext).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        val currentUrl = url.orEmpty()

                                        if (currentUrl.startsWith(MUSIC_ORIGIN) || currentUrl.contains("music.youtube.com")) {
                                            isCheckingSession = true
                                            val cookies = CookieManager.getInstance().getCookie(MUSIC_ORIGIN).orEmpty()

                                            if (InnerTubeCookieManager.hasApiSid(cookies)) {
                                                CookieManager.getInstance().flush()

                                                view?.evaluateJavascript(YTCFG_PROBE) { rawJson ->
                                                    var userName: String? = null
                                                    if (!rawJson.isNullOrBlank() && rawJson != "null") {
                                                        runCatching {
                                                            val cleanJson = rawJson.removePrefix("\"").removeSuffix("\"").replace("\\\"", "\"")
                                                            val obj = JSONObject(cleanJson)
                                                            userName = obj.optString("userName").takeIf { it.isNotBlank() }
                                                        }
                                                    }

                                                    InnerTubeCookieManager.saveSession(context, cookies, userName)
                                                    val displayName = InnerTubeCookieManager.userName ?: "YouTube Music Account"
                                                    Toast.makeText(context, "Signed in as $displayName! Syncing library...", Toast.LENGTH_SHORT).show()
                                                    scope.launch(Dispatchers.IO) {
                                                        val count = YouTubeAccountSync.syncAccountData(context)
                                                        withContext(Dispatchers.Main) {
                                                            Toast.makeText(context, "Synced $count items from your YouTube Music account!", Toast.LENGTH_LONG).show()
                                                        }
                                                    }
                                                    onSuccess()
                                                    onDismiss()
                                                }
                                            } else {
                                                isCheckingSession = false
                                            }
                                        }
                                    }
                                }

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

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\auth\YtMusicLoginDialog.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\component\AutoResizeText.kt =====
package com.deep.musicplayer.ui.component

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

@Composable
fun AutoResizeText(
    text: String,
    fontSizeRange: FontSizeRange,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current
) {
    var fontSizeValue by remember { mutableFloatStateOf(fontSizeRange.max.value) }
    var readyToDraw by remember { mutableStateOf(false) }

    Text(
        text = text,
        color = color,
        maxLines = maxLines,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        style = style,
        fontSize = fontSizeValue.sp,
        onTextLayout = { layoutResult ->
            if (layoutResult.didOverflowHeight && !readyToDraw) {
                val nextFontSizeValue = fontSizeValue - fontSizeRange.step.value
                if (nextFontSizeValue <= fontSizeRange.min.value) {
                    fontSizeValue = fontSizeRange.min.value
                    readyToDraw = true
                } else {
                    fontSizeValue = nextFontSizeValue
                }
            } else {
                readyToDraw = true
            }
        },
        modifier = modifier.drawWithContent {
            if (readyToDraw) drawContent()
        }
    )
}

data class FontSizeRange(
    val min: TextUnit,
    val max: TextUnit,
    val step: TextUnit = 1.sp
) {
    init {
        require(min < max) { "min ($min) should be less than max ($max)" }
        require(step.value > 0) { "step should be greater than 0" }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\component\AutoResizeText.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\component\PlayingIndicator.kt =====
package com.deep.musicplayer.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
fun PlayingIndicator(
    color: Color = Color.White,
    modifier: Modifier = Modifier,
    bars: Int = 3,
    barWidth: Dp = 3.dp,
    cornerRadius: Dp = 2.dp
) {
    val animatables = remember { List(bars) { Animatable(0.2f) } }

    LaunchedEffect(Unit) {
        delay(100)
        animatables.forEach { animatable ->
            launch {
                while (true) {
                    animatable.animateTo(
                        targetValue = Random.nextFloat() * 0.8f + 0.2f,
                        animationSpec = tween(durationMillis = 200 + Random.nextInt(150))
                    )
                    delay(40)
                }
            }
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = modifier
    ) {
        animatables.forEach { animatable ->
            Canvas(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(barWidth)
            ) {
                val h = size.height * animatable.value
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x = 0f, y = size.height - h),
                    size = size.copy(height = h),
                    cornerRadius = CornerRadius(cornerRadius.toPx())
                )
            }
        }
    }
}

@Composable
fun PlayingIndicatorBox(
    isActive: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.White
) {
    AnimatedVisibility(
        visible = isActive,
        enter = fadeIn(tween(300)),
        exit = fadeOut(tween(300))
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
        ) {
            if (isPlaying) {
                PlayingIndicator(
                    color = color,
                    modifier = Modifier.height(18.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Paused",
                    tint = color
                )
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\component\PlayingIndicator.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\AmbientBackground.kt =====
package com.deep.musicplayer.ui.components

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.ui.theme.Motion
import com.deep.musicplayer.ui.theme.rememberReduceMotion

enum class BackgroundEffect {
    Theme,
    Gradient,
    Glow
}

/**
 * 4-Layer Stack Blueprint for Glossy Material You UI:
 * • Layer 1 (Bottom): 64x64 Low-Cost Bilinear Upscaled Album Artwork
 * • Layer 2: Blur Effect Layer (smooth, deep blur)
 * • Layer 3: Adaptive Tint Overlay / Contrast Guard (Milky barrier for Light, Dark scrim for Dark)
 * • Layer 4 (Top): UI Typography and Controls (Dynamic adaptive text colors)
 */
@Composable
fun AmbientBackground(
    effect: BackgroundEffect,
    artworkUrl: String?,
    modifier: Modifier = Modifier
) {
    val isDark = true
    val cs = MaterialTheme.colorScheme
    val reduceMotion = rememberReduceMotion()

    val context = LocalContext.current
    val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val screenOn by remember(powerManager) { derivedStateOf { powerManager?.isInteractive ?: true } }

    val overlayTint = if (isDark) {
        Color.Black.copy(alpha = 0.30f)
    } else {
        Color.White.copy(alpha = 0.68f)
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (effect) {
            BackgroundEffect.Theme -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(cs.surfaceContainerHigh)
                )
            }
            BackgroundEffect.Gradient -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    cs.primaryContainer,
                                    cs.tertiaryContainer,
                                    cs.surface
                                )
                            )
                        )
                )
            }
            BackgroundEffect.Glow -> {
                if (!reduceMotion || !screenOn) {
                    Crossfade(
                        targetState = artworkUrl,
                        modifier = Modifier.fillMaxSize(),
                        animationSpec = Motion.fade(600),
                        label = "ambientArtwork"
                    ) { url ->
                        if (!url.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(url)
                                    .size(64, 64)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(20.dp) else Modifier)
                                    .alpha(if (isDark) 0.85f else 0.75f)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            listOf(
                                                cs.primary.copy(alpha = 0.5f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }
                    }
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artworkUrl)
                            .size(64, 64)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (isDark) 0.55f else 0.45f)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(overlayTint)
                )
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\AmbientBackground.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicAnimatedArtwork.kt =====
package com.deep.musicplayer.ui.components

import android.net.Uri
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage

@OptIn(UnstableApi::class)
@Composable
fun AppleMusicAnimatedArtwork(
    staticArtworkUrl: String?,
    videoCanvasUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp)
) {
    val context = LocalContext.current
    var isVideoReady by remember(videoCanvasUrl) { mutableStateOf(false) }

    // Crossfade between static cover and animated canvas once the video is actually ready
    val videoAlpha by animateFloatAsState(
        targetValue = if (isVideoReady && !videoCanvasUrl.isNullOrBlank()) 1f else 0f,
        animationSpec = tween(durationMillis = 600),
        label = "canvasCrossfade"
    )

    // Dedicated lightweight, muted video decoder for canvas animations
    val canvasPlayer = remember(videoCanvasUrl) {
        if (videoCanvasUrl.isNullOrBlank()) null
        else {
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(1000, 3000, 500, 1000)
                .build()

            ExoPlayer.Builder(context)
                .setLoadControl(loadControl)
                .build().apply {
                    repeatMode = Player.REPEAT_MODE_ONE // Seamless infinite loop
                    volume = 0f                         // Mute audio completely
                    playWhenReady = isPlaying
                    // Mute and disable audio tracks to avoid consuming audio tracks or battery
                    trackSelectionParameters = trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                        .build()

                    setMediaItem(MediaItem.fromUri(Uri.parse(videoCanvasUrl)))
                    prepare()
                }
        }
    }

    // Sync loop playback state with track playback
    LaunchedEffect(isPlaying, canvasPlayer) {
        canvasPlayer?.playWhenReady = isPlaying
    }

    // Handle first frame ready listener and lifecycle cleanup
    DisposableEffect(canvasPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isVideoReady = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    canvasPlayer?.seekTo(0)
                    canvasPlayer?.play()
                }
            }
        }

        canvasPlayer?.addListener(listener)

        onDispose {
            canvasPlayer?.removeListener(listener)
            canvasPlayer?.release()
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(Color(0xFF1E1E24))
    ) {
        // 1. Static Image Fallback (Shown immediately while the canvas buffers)
        AsyncImage(
            model = staticArtworkUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Looping Video Surface
        if (!videoCanvasUrl.isNullOrBlank() && canvasPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        canvasPlayer.setVideoTextureView(this)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = videoAlpha }
            )
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicAnimatedArtwork.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicFloatingDock.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.ui.theme.appleGlassSurface
import dev.chrisbanes.haze.HazeState

data class AppleNavItem(
    val id: String,
    val title: String,
    val icon: ImageVector
)

@Composable
fun AppleMusicFloatingDock(
    items: List<AppleNavItem>,
    selectedId: String,
    hazeState: HazeState,
    accentColor: Color,
    onItemSelected: (AppleNavItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .fillMaxWidth()
            .height(64.dp)
            .appleGlassSurface(hazeState, shape = CircleShape, blurRadius = 32.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val isSelected = item.id == selectedId
                val scale by animateFloatAsState(
                    targetValue = if (isSelected) 1.05f else 1.0f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                    label = "pillScale"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) accentColor else Color.White.copy(alpha = 0.55f),
                    label = "iconTint"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!isSelected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onItemSelected(item)
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = item.title,
                        color = iconTint,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicFloatingDock.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicFluidBackdrop.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.ui.applemusic.shade

/**
 * Lighter, vibrant, glossy liquid glass backdrop for the Now Playing player screen.
 * Avoids dark black tones by sampling and blending the track's dominant & secondary artwork colors
 * into a luminous, silky 60dp blurred color wash.
 */
@Composable
fun AppleMusicFluidBackdrop(
    dominantColor: Color,
    secondaryColor: Color = dominantColor,
    modifier: Modifier = Modifier
) {
    val animColor1 by animateColorAsState(dominantColor, tween(900), label = "c1")
    val animColor2 by animateColorAsState(secondaryColor, tween(900), label = "c2")

    // Slow ambient drift animation
    val infiniteTransition = rememberInfiniteTransition(label = "meshDrift")
    val driftX by infiniteTransition.animateFloat(
        initialValue = -0.12f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftX"
    )
    val driftY by infiniteTransition.animateFloat(
        initialValue = -0.10f,
        targetValue = 0.10f,
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftY"
    )

    // Base tone: rich, luminous, semi-vibrant color wash (no pitch black!)
    val baseTone = animColor1.shade(0.35f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseTone)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
        ) {
            val w = size.width
            val h = size.height
            val maxRadius = maxOf(w, h) * 1.35f

            // Full-screen Top-Left dominant ambient glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animColor1.copy(alpha = 0.75f),
                        animColor2.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.35f + driftX), h * (0.25f + driftY)),
                    radius = maxRadius
                )
            )

            // Full-screen Bottom-Right secondary ambient glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animColor2.copy(alpha = 0.60f),
                        animColor1.copy(alpha = 0.30f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.75f - driftX), h * (0.65f - driftY)),
                    radius = maxRadius
                )
            )

            // Bottom-Center subtle accent pool
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animColor1.copy(alpha = 0.50f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.50f + driftX), h * (0.92f)),
                    radius = maxRadius * 0.8f
                )
            )
        }

        // Light contrast barrier (preserves text readability over bright artwork without turning black)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.10f),
                        0.45f to Color.Black.copy(alpha = 0.18f),
                        1.00f to Color.Black.copy(alpha = 0.38f)
                    )
                )
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicFluidBackdrop.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicTactileArtwork.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun AppleMusicTactileArtwork(
    artworkUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    var isPressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else if (isPlaying) 1.0f else 0.88f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 300f),
        label = "artScale"
    )

    val elevation by animateFloatAsState(
        targetValue = if (isPlaying) 32f else 10f,
        animationSpec = spring(dampingRatio = 0.7f),
        label = "artShadow"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin.Center
                cameraDistance = 16f * density
            }
            .shadow(
                elevation = elevation.dp,
                shape = RoundedCornerShape(26.dp),
                ambientColor = Color.Black.copy(alpha = 0.45f),
                spotColor = Color.Black.copy(alpha = 0.65f)
            )
            .clip(RoundedCornerShape(26.dp))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        tryAwaitRelease()
                        isPressed = false
                    }
                )
            }
    ) {
        AsyncImage(
            model = artworkUrl,
            contentDescription = "Cover Artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\AppleMusicTactileArtwork.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\FrostedTopBar.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppHazeState
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeChild

/**
 * FrostedTopBar - Progressive Liquid Glass Top Bar
 * Automatically reads LocalAppHazeState from MainActivity unless an explicit [hazeState] is passed.
 */
@Composable
fun FrostedTopBar(
    title: String,
    scrolled: Boolean = false,
    onBack: (() -> Unit)? = null,
    refreshing: Boolean = false,
    subtitle: String? = null,
    hazeState: HazeState? = LocalAppHazeState.current,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val useRealBlur = hazeState != null &&
        scrolled &&
        SettingsManager.isLiquidGlassPlayer &&
        !SettingsManager.isReduceEffectsEnabled

    val baseDark = if (SettingsManager.isPureAmoledMode) Color.Black else Color(0xFF0C0C10)

    val backdropModifier = when {
        useRealBlur && hazeState != null -> Modifier
            .clip(RectangleShape)
            .hazeChild(
                state = hazeState,
                shape = RectangleShape,
                style = HazeStyle(
                    tint = baseDark.copy(alpha = 0.52f),
                    blurRadius = 22.dp,
                    noiseFactor = 0.025f
                )
            )
        scrolled -> Modifier.background(
            Brush.verticalGradient(
                0.00f to baseDark.copy(alpha = 0.92f),
                0.78f to baseDark.copy(alpha = 0.72f),
                1.00f to Color.Transparent,
            )
        )
        else -> Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(backdropModifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = hazeState,
                            sampleBackdrop = hazeState != null,
                        )
                        .bouncyClick(onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            AnimatedVisibility(
                visible = refreshing,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                )
            }

            actions()
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\FrostedTopBar.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\GlassControls.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.ui.applemusic.glass
import com.deep.musicplayer.ui.theme.SpatialFlowColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeChild

/**
 * Material 3-style button with glass texture, bouncy press scale, and haptic feedback.
 * Replaces traditional filled Button/TextButton across the app.
 */
@Composable
fun GlassFilledButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    active: Boolean = false,
    shape: Shape = RoundedCornerShape(16.dp),
    height: Dp = 48.dp,
    contentColor: Color = Color.White,
    content: (@Composable RowScope.() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )
    val isDark = true
    val surface = if (active) MaterialTheme.colorScheme.primary else SpatialFlowColors.GlassSurface.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                if (enabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    tryAwaitRelease()
                                }
                            },
                            onTap = {
                                if (enabled) onClick()
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(surface)
            .then(
                if (enabled) {
                    Modifier.border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(0.4f),
                                Color.White.copy(0.05f),
                                Color.White.copy(0.2f),
                            )
                        ),
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(modifier)
    ) {
        content?.let { block ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                block()
            }
        } ?: run {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                icon?.let { ico ->
                    Icon(
                        imageVector = ico,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    color = contentColor,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Secondary glass button (outlined/translucent) for secondary actions like Cancel, More, or Details.
 */
@Composable
fun GlassOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(16.dp),
    height: Dp = 48.dp,
    contentColor: Color = Color.White
) {
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )

    Box(
        modifier = modifier
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                if (enabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    tryAwaitRelease()
                                }
                            },
                            onTap = {
                                if (enabled) onClick()
                            }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(0.3f),
                        Color.White.copy(0.03f),
                        Color.White.copy(0.15f),
                    )
                ),
                shape = shape
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon?.let { ico ->
                Icon(
                    imageVector = ico,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = contentColor,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Glass control toggle button with active accent fill — for shuffle/repeat/autoplay-style controls.
 */
@Composable
fun RowScope.GlassControlButton(
    icon: ImageVector? = null,
    text: String? = null,
    active: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp,
    weight: Float = 1f,
    shape: Shape = RoundedCornerShape(14.dp),
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = Color.White.copy(alpha = 0.12f)
) {
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )

    Box(
        modifier = modifier
            .weight(weight)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        onClick()
                    }
                )
            }
            .clip(shape)
            .background(if (active) activeColor else inactiveColor)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(0.35f),
                        Color.White.copy(0.08f)
                    )
                ),
                shape = shape
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.height(height).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon?.let { ico ->
                Icon(
                    imageVector = ico,
                    contentDescription = null,
                    tint = if (active) Color.White else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            }
            if (text != null) {
                if (icon != null) Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = text,
                    color = if (active) Color.White else Color.White.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Glass circle button with frosted blur + border + spring scale — replaces plain IconButton + Box.
 */
@Composable
fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    haze: HazeState? = null,
    tint: Color = Color.White,
    activeColor: Color? = null,
    activeTint: Color? = null
) {
    val haptic = LocalHapticFeedback.current
    val pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        onClick()
                    }
                )
            }
            .then(
                if (haze != null) {
                    Modifier.glass(
                        haze = haze,
                        shape = CircleShape,
                        tint = (activeColor ?: Color.White.copy(alpha = 0.1f)).copy(alpha = 0.2f)
                    )
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(activeColor ?: Color.White.copy(alpha = 0.12f))
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(0.35f),
                                    Color.White.copy(0.08f)
                                )
                            ),
                            shape = CircleShape
                        )
                }
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = activeTint ?: tint,
            modifier = Modifier.size(size * 0.55f)
        )
    }
}

/**
 * Glass Card Container — Frosted surface container for settings groups, player cards, and list items.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = SpatialFlowColors.GlassSurface,
    borderColor: Color = SpatialFlowColors.GlassBorder,
    borderWidth: Dp = 1.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.3f),
                spotColor = Color.Black.copy(alpha = 0.3f)
            )
            .clip(shape)
            .background(backgroundColor)
            .border(
                width = borderWidth,
                brush = Brush.linearGradient(
                    colors = listOf(
                        borderColor,
                        borderColor.copy(alpha = 0.1f),
                        borderColor.copy(alpha = 0.3f)
                    )
                ),
                shape = shape
            ),
        content = content
    )
}

/**
 * Clickable Glass Card — Interactive glass card with springy scale & tap feedback.
 */
@Composable
fun ClickableGlassCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    backgroundColor: Color = SpatialFlowColors.GlassSurface,
    borderColor: Color = SpatialFlowColors.GlassBorder,
    content: @Composable BoxScope.() -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        onClick()
                    }
                )
            }
            .shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.3f),
                spotColor = Color.Black.copy(alpha = 0.3f)
            )
            .clip(shape)
            .background(backgroundColor)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        borderColor,
                        borderColor.copy(alpha = 0.1f),
                        borderColor.copy(alpha = 0.3f)
                    )
                ),
                shape = shape
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        content = content
    )
}

/**
 * Glass Segmented Control Button — Liquid glass tab item inside a segmented group.
 */
@Composable
fun GlassSegmentedButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "pressScale"
    )

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tryAwaitRelease()
                        onClick()
                    }
                )
            }
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else Color.Transparent
            )
            .then(
                if (selected) {
                    Modifier.border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(0.4f),
                                Color.White.copy(0.1f)
                            )
                        ),
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .padding(vertical = 8.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            icon?.let { ico ->
                Icon(
                    imageVector = ico,
                    contentDescription = null,
                    tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Glass Switch Row — Material 3 Settings row with title, description, and glass switch toggle.
 */
@Composable
fun GlassSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null
) {
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon?.let { ico ->
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ico,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
            }

            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                description?.let { desc ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Switch(
            checked = checked,
            onCheckedChange = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            }
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\GlassControls.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\LongPressOrigin.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * HeldItem - Holds title, subtitle, and artwork URL of a long-pressed item
 */
@Stable
data class HeldItem(
    val title: String,
    val subtitle: String,
    val artworkUrl: String?
)

/**
 * LongPressOrigin - Singleton recording long-press item info for lifted context menus
 */
object LongPressOrigin {
    private var held: HeldItem? = null
    private var recordedAt = 0L
    private const val FRESH_NANOS = 2_000_000_000L // 2.0s

    fun record(title: String, subtitle: String, artworkUrl: String?) {
        held = HeldItem(title, subtitle, artworkUrl)
        recordedAt = System.nanoTime()
    }

    /** Returns consumed HeldItem if fresh, or null otherwise. */
    fun consume(): HeldItem? {
        val item = held?.takeIf { System.nanoTime() - recordedAt < FRESH_NANOS }
        held = null
        return item
    }
}

/**
 * longPressMenuClickable - 100% Reliable Long-Press Gesture Clickable with Haptic Feedback & Item Record
 */
fun Modifier.longPressMenuClickable(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    enabled: Boolean = true
): Modifier = composed {
    val haptic = LocalHapticFeedback.current
    if (!enabled) return@composed this

    this.pointerInput(title, subtitle, artworkUrl, onLongClick) {
        detectTapGestures(
            onLongPress = {
                if (onLongClick != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    LongPressOrigin.record(title, subtitle, artworkUrl)
                    onLongClick()
                }
            },
            onTap = {
                onClick()
            }
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\LongPressOrigin.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\SongListItem.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.Track
import com.deep.musicplayer.ui.applemusic.bouncyClickable
import com.deep.musicplayer.ui.component.PlayingIndicatorBox

@Composable
fun SongListItem(
    track: Track,
    isActive: Boolean = false,
    isPlaying: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
    trailingContent: @Composable () -> Unit = {}
) {
    val context = LocalContext.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (isActive) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                else Modifier
            )
            .bouncyClickable(onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(track.thumbnailUrl.ifBlank { track.id })
                    .size(144, 144)
                    .crossfade(true)
                    .build(),
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    PlayingIndicatorBox(
                        isActive = true,
                        isPlaying = isPlaying,
                        color = Color.White
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.basicMarquee()
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        trailingContent()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\SongListItem.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\StatsForNerdsOverlay.kt =====
package com.deep.musicplayer.ui.components

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.BestPartCalculator
import com.deep.musicplayer.PlaybackQualityManager
import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.automix.AnalysisCache
import com.deep.musicplayer.automix.AutoMixVisualFeed
import com.deep.musicplayer.automix.AutomixCompatibilityAnalyzer
import com.deep.musicplayer.automix.AutomixEngine
import com.deep.musicplayer.automix.TrackAnalysis
import com.deep.musicplayer.ui.applemusic.NowPlayingUi
import java.util.Locale

@Composable
fun StatsForNerdsOverlay(
    ui: NowPlayingUi,
    accent: Color,
    modifier: Modifier = Modifier
) {
    if (!SettingsManager.isStatsForNerdsEnabled) return

    val context = LocalContext.current
    var isExpanded by remember { mutableStateOf(true) }

    // Live state observables
    val visualState by AutoMixVisualFeed.state.collectAsState()
    val trigger = AnalysisCache.updateTrigger

    val currentTrack = QueueManager.currentTrack
    val nextTrack = QueueManager.peekNext()

    val currentAnalysis = remember(ui.trackId, currentTrack?.id, trigger) {
        currentTrack?.let { AnalysisCache.get(it.id) ?: AutomixEngine.analyzeTrack(it) }
    }
    val nextAnalysis = remember(nextTrack?.id, trigger) {
        nextTrack?.let { AnalysisCache.get(it.id) ?: AutomixEngine.analyzeTrack(it) }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val sampleRateText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val sr = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
        if (sr != null) "${sr.toIntOrNull()?.div(1000f) ?: 48.0f} kHz" else "48.0 kHz"
    } else "48.0 kHz"

    val bitrateText = PlaybackQualityManager.currentBitrateText.ifBlank { "AAC 256kbps" }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0F1117).copy(alpha = 0.92f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // Header bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { isExpanded = !isExpanded }
                ) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = "Stats",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Stats for Nerds",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color.White,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (visualState?.mixActive == true) Color(0xFF00E676) else accent)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { isExpanded = !isExpanded },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Toggle Expand",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { SettingsManager.toggleStatsForNerds(false) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Stats",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .padding(top = 8.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // SECTION 1: SONG & AUDIO QUALITY
                    StatSectionHeader(title = "AUDIO PIPELINE & QUALITY", accent = accent)

                    StatRow("Codec / Bitrate", bitrateText)
                    StatRow("Sample Rate", "$sampleRateText • Stereo • 24-bit Float PCM")
                    StatRow("Stream Engine", "InnerTube Resolver (${SettingsManager.streamClient})")
                    StatRow("Track ID", ui.trackId.ifBlank { "N/A" })
                    StatRow(
                        "Position / Duration",
                        "${formatTime(ui.positionMs)} / ${formatTime(ui.durationMs)}"
                    )
                    val bestPartStr = remember(ui.trackId, currentTrack?.id) {
                        val trk = currentTrack ?: Track(id = ui.trackId, title = ui.title, artist = ui.artist, thumbnailUrl = "", durationMs = ui.durationMs)
                        val ms = BestPartCalculator.calculateBestPartMs(trk)
                        if (ms > 0L) formatTime(ms) else "0:30"
                    }
                    StatRow("Best Part", bestPartStr)
                    StatRow(
                        "Network Mode",
                        if (SettingsManager.isWifiOnlyStreaming) "WiFi Only" else "Cellular + WiFi"
                    )

                    // SECTION 2: AUTOMIX & DJ TRANSITION INFO
                    StatSectionHeader(title = "AUTOMIX & DJ METRICS", accent = accent)

                    StatRow(
                        "Automix Status",
                        if (SettingsManager.isAutomixEnabled) {
                            "ENABLED [Phase: ${visualState?.phase?.name ?: "IDLE"}]"
                        } else {
                            "DISABLED"
                        }
                    )

                    val currentKeyStr = currentAnalysis?.key?.let { key ->
                        val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(key)
                        if (camelot != null) "$key ($camelot)" else key
                    } ?: "N/A"

                    StatRow(
                        "Current Track Tempo",
                        if (currentAnalysis != null && currentAnalysis.status == TrackAnalysis.STATUS_READY) {
                            "${String.format(Locale.US, "%.1f", currentAnalysis.bpm)} BPM | Key: $currentKeyStr"
                        } else {
                            "Analyzing audio..."
                        }
                    )

                    if (currentAnalysis != null && currentAnalysis.status == TrackAnalysis.STATUS_READY) {
                        StatRow(
                            "Confidence & Vocals",
                            "Beat: ${(currentAnalysis.beatConfidence * 100).toInt()}% | Key: ${(currentAnalysis.keyConfidence * 100).toInt()}% | Vocals: ${(currentAnalysis.vocalProbability * 100).toInt()}%"
                        )
                    }

                    if (nextTrack != null) {
                        val nextKeyStr = nextAnalysis?.key?.let { key ->
                            val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(key)
                            if (camelot != null) "$key ($camelot)" else key
                        } ?: "N/A"

                        StatRow("Next Track", nextTrack.title)
                        StatRow(
                            "Next Track Tempo",
                            if (nextAnalysis != null && nextAnalysis.status == TrackAnalysis.STATUS_READY) {
                                "${String.format(Locale.US, "%.1f", nextAnalysis.bpm)} BPM | Key: $nextKeyStr"
                            } else {
                                "Analyzing next track..."
                            }
                        )

                        if (currentAnalysis?.status == TrackAnalysis.STATUS_READY && nextAnalysis?.status == TrackAnalysis.STATUS_READY) {
                            val match = AutomixCompatibilityAnalyzer.scoreTransition(currentAnalysis, nextAnalysis)
                            val percent = (match.totalScore * 100).toInt()
                            val reason = match.reasons.firstOrNull() ?: "Harmonic Mix"
                            StatRow("Harmonic Match Score", "$percent% ($reason)")
                        }
                    } else {
                        StatRow("Next Track", "None in Queue")
                    }

                    StatRow(
                        "Transition Rules",
                        "Fade: ${SettingsManager.crossfadeDurationSec}s | Handoff: ${(SettingsManager.handoffFraction * 100).toInt()}% | Delay: ${SettingsManager.fallbackFadeTimeoutMs}ms"
                    )

                    if (visualState != null) {
                        val v = visualState!!
                        StatRow("Outgoing", v.outgoing.title.ifBlank { "N/A" })
                        StatRow("Incoming", v.incoming.title.ifBlank { "N/A" })
                        StatRow(
                            "Live Crossfade",
                            "Overlap: ${String.format(Locale.US, "%.2fs", v.audioSeconds)} | Art Progress: ${(v.artworkProgress * 100).toInt()}%"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatSectionHeader(title: String, accent: Color) {
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = title,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = accent,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 0.5.sp
    )
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.60f),
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.42f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.95f),
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.58f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\StatsForNerdsOverlay.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\StatusBarDissolve.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lightweight top-gradient scrim overlay for status bar dissolution.
 * Eliminates full-screen offscreen buffer allocation and extra render passes during scrolling.
 */
fun Modifier.statusBarDissolve(
    extraFadeHeight: Dp = 28.dp,
    enabled: Boolean = true,
    scrimColor: Color = Color.Black
): Modifier = composed {
    if (!enabled) return@composed this

    val density = LocalDensity.current
    val statusBarPx = WindowInsets.statusBars.getTop(density).toFloat()
    val totalFadePx = statusBarPx + with(density) { extraFadeHeight.toPx() }

    if (totalFadePx <= 0f) return@composed this

    this.drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    scrimColor,
                    scrimColor.copy(alpha = 0.85f),
                    Color.Transparent
                ),
                startY = 0f,
                endY = totalFadePx
            ),
            size = Size(size.width, totalFadePx)
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\StatusBarDissolve.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\TopFadeBlur.kt =====
package com.deep.musicplayer.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.deep.musicplayer.SettingsManager
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.hazeChild

@Composable
fun topBarHeight(): Dp {
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.getTop(density)
    return with(density) { topInset.toDp() } + 24.dp
}

@Composable
fun TopFadeBlur(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    if (SettingsManager.isReduceEffectsEnabled) return

    val fadeZoneHeight = topBarHeight()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(fadeZoneHeight)
            .hazeChild(
                state = hazeState,
                style = HazeStyle(
                    tint = Color.Black.copy(alpha = 0.25f),
                    blurRadius = 24.dp,
                    noiseFactor = 0f
                )
            )
    )
}

fun Modifier.statusBarEdgeFade(
    fadeHeight: Dp,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    return this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.55f to Color.Black.copy(alpha = 0.35f),
                    1.0f to Color.Black,
                    startY = 0f,
                    endY = fadeHeight.toPx()
                ),
                blendMode = BlendMode.DstIn
            )
        }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\TopFadeBlur.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\components\WavySeekBar.kt =====
package com.deep.musicplayer.ui.components

import com.deep.musicplayer.AppleMusicSlider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@Composable
fun WavySeekBar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFFFA233B),
    inactiveColor: Color = Color.White.copy(alpha = 0.2f)
) {
    AppleMusicSlider(
        currentValue = positionMs.toFloat(),
        totalValue = durationMs.coerceAtLeast(1L).toFloat(),
        onSeek = { onSeek(it.toLong()) },
        isPlaying = isPlaying,
        isWavy = true,
        activeColor = activeColor,
        inactiveColor = inactiveColor,
        modifier = modifier
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\components\WavySeekBar.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\AppleMusicSyllableLine.kt =====
package com.deep.musicplayer.ui.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.lyrics.SyllableLyricLine
import com.deep.musicplayer.ui.theme.Motion
import kotlin.math.abs

@Composable
fun AppleMusicSyllableLine(
    line: SyllableLyricLine,
    currentPositionMs: Long = 0L,
    positionProvider: () -> Long = { currentPositionMs },
    isActiveLine: Boolean,
    onLineClick: () -> Unit,
    modifier: Modifier = Modifier,
    lineScale: Float? = null,
    lineAlpha: Float? = null,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.28f),
    accentGlowColor: Color = Color.White.copy(alpha = 0.85f),
    fontSize: TextUnit = 28.sp,
    lineHeight: TextUnit = 38.sp,
    paddingVertical: Dp = 12.dp,
    paddingHorizontal: Dp = 24.dp
) {
    val density = LocalDensity.current
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    // Line focus animation: physical soft spring
    val defaultScale by animateFloatAsState(
        targetValue = if (isActiveLine) 1.045f else 1.0f,
        animationSpec = Motion.lyricFocus(),
        label = "lineScale"
    )
    val scale = lineScale ?: defaultScale

    val defaultAlpha by animateFloatAsState(
        targetValue = if (isActiveLine) 1f else 0.28f,
        animationSpec = Motion.lyricCascade(),
        label = "lineAlpha"
    )
    val alpha = lineAlpha ?: defaultAlpha

    val tracking by animateFloatAsState(
        targetValue = if (isActiveLine) 0.3f else 0f,
        animationSpec = Motion.lyricFocus(),
        label = "tracking"
    )

    val liftDp by animateFloatAsState(
        targetValue = if (isActiveLine) -3.5f else 0f,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = 380f
        ),
        label = "lift"
    )

    val currentPos = if (isActiveLine) positionProvider() else currentPositionMs

    val rawCharProgress = if (isActiveLine) {
        calculateCharacterProgress(line, currentPos)
    } else if (currentPos >= line.lineEndMs) {
        line.fullText.length.toFloat()
    } else {
        0f
    }

    // Lock playhead smoothly: snap micro updates to remove frame lag, short ease on seeks / line jumps
    val animatedCharProgress = remember { Animatable(0f) }
    LaunchedEffect(rawCharProgress, isActiveLine) {
        if (!isActiveLine) {
            animatedCharProgress.snapTo(rawCharProgress)
            return@LaunchedEffect
        }
        val delta = abs(rawCharProgress - animatedCharProgress.value)
        if (delta < 0.4f) {
            animatedCharProgress.snapTo(rawCharProgress)
        } else {
            animatedCharProgress.animateTo(
                rawCharProgress,
                animationSpec = tween(90, easing = FastOutSlowInEasing)
            )
        }
    }

    val charProgress = (animatedCharProgress.value + if (isActiveLine) 0.35f else 0f).coerceAtMost(line.fullText.length.toFloat())

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                translationY = with(density) { liftDp.dp.toPx() }
                transformOrigin = TransformOrigin(0.06f, 0.5f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onLineClick
            )
            .padding(vertical = paddingVertical, horizontal = paddingHorizontal)
    ) {
        // --- LAYER 1: BASE DIM TEXT (Always readable, never covered by rectangles) ---
        Text(
            text = line.fullText,
            color = if (isActiveLine) inactiveColor else inactiveColor.copy(alpha = 0.40f),
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            lineHeight = lineHeight,
            letterSpacing = tracking.sp,
            onTextLayout = { textLayoutResult = it },
            modifier = Modifier.fillMaxWidth()
        )

        // --- LAYER 2: ILLUMINATED GLOW TEXT (Clipped to sung character boundaries) ---
        if (isActiveLine && charProgress > 0f) {
            Text(
                text = line.fullText,
                color = activeColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                lineHeight = lineHeight,
                letterSpacing = tracking.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    // Isolate into an offscreen graphics layer so blend modes do not affect the background
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        val layout = textLayoutResult ?: return@drawWithContent
                        val textLength = layout.layoutInput.text.length
                        if (textLength == 0) return@drawWithContent

                        val wholeChar = charProgress.toInt().coerceIn(0, textLength - 1)
                        val fraction = (charProgress - wholeChar).coerceIn(0f, 1f)

                        val activeLineIndex = layout.getLineForOffset(wholeChar)
                        val charBox = layout.getBoundingBox(wholeChar)
                        val sweepX = charBox.left + (charBox.width * fraction)

                        // 1. Draw the illuminated white text only up to the current sweep position
                        for (lineIdx in 0..activeLineIndex) {
                            val lineTop = layout.getLineTop(lineIdx)
                            val lineBottom = layout.getLineBottom(lineIdx)
                            val rightEdge = if (lineIdx == activeLineIndex) sweepX else layout.getLineRight(lineIdx)

                            clipRect(
                                left = 0f,
                                top = lineTop,
                                right = rightEdge,
                                bottom = lineBottom
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        }

                        // 2. Apple Music Leading Edge Glow: Soft, wider playhead halo
                        if (sweepX > 4f) {
                            val featherPx = 42.dp.toPx()
                            val glowAlpha = 0.42f
                            val lineTop = layout.getLineTop(activeLineIndex)
                            val lineBottom = layout.getLineBottom(activeLineIndex)

                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Transparent,
                                        0.35f to accentGlowColor.copy(alpha = glowAlpha * 0.4f),
                                        0.70f to Color.White.copy(alpha = glowAlpha),
                                        1.00f to Color.Transparent
                                    ),
                                    startX = (sweepX - featherPx).coerceAtLeast(0f),
                                    endX = sweepX + featherPx * 0.35f
                                ),
                                topLeft = Offset((sweepX - featherPx).coerceAtLeast(0f), lineTop),
                                size = Size(featherPx * 1.35f, lineBottom - lineTop),
                                blendMode = BlendMode.SrcAtop // Strictly confines color to the text shapes
                            )
                        }
                    }
            )
        }
    }
}

private fun calculateCharacterProgress(line: SyllableLyricLine, currentPositionMs: Long): Float {
    if (currentPositionMs < line.lineStartMs) return 0f
    if (currentPositionMs >= line.lineEndMs) return line.fullText.length.toFloat()

    var runningCharCount = 0
    for (word in line.words) {
        val wordLength = word.word.length
        if (currentPositionMs in word.startMs..word.endMs) {
            val duration = (word.endMs - word.startMs).coerceAtLeast(1L).toFloat()
            val progress = (currentPositionMs - word.startMs).toFloat() / duration
            return runningCharCount + (wordLength * progress.coerceIn(0f, 1f))
        } else if (currentPositionMs > word.endMs) {
            runningCharCount += wordLength + 1 // +1 accounts for the space between words
        }
    }
    return runningCharCount.toFloat()
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\AppleMusicSyllableLine.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\AppleMusicSyncedLyricsView.kt =====
package com.deep.musicplayer.ui.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.deep.musicplayer.LyricDisplayMode
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.lyrics.SyllableLyricLine
import com.deep.musicplayer.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun AppleMusicSyncedLyricsView(
    lyrics: List<SyllableLyricLine>,
    currentPositionMs: Long = 0L,
    positionProvider: () -> Long = { currentPositionMs },
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Color.White
) {
    val listState = rememberLazyListState()
    val isGlowMode = SettingsManager.lyricDisplayMode == LyricDisplayMode.GLOW

    val activeIndex by remember(lyrics) {
        derivedStateOf {
            val pos = positionProvider()
            val idx = lyrics.indexOfLast { pos >= it.lineStartMs }
            if (idx == -1) 0 else idx
        }
    }

    // Auto-scroll with dead-zone, intentional short lag and physical spring
    LaunchedEffect(activeIndex) {
        if (lyrics.isEmpty() || activeIndex !in lyrics.indices) return@LaunchedEffect
        delay(55)

        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == activeIndex } ?: run {
            listState.animateScrollToItem(
                index = activeIndex,
                scrollOffset = -info.viewportSize.height / 3
            )
            return@LaunchedEffect
        }

        val center = info.viewportStartOffset + info.viewportSize.height / 2
        val itemCenter = item.offset + item.size / 2
        val delta = itemCenter - center

        // Gently re-center only if line has drifted past 12% of the viewport height
        if (abs(delta) > info.viewportSize.height * 0.12f) {
            listState.animateScrollBy(
                value = delta.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = 220f
                )
            )
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 180.dp, bottom = 240.dp),
        modifier = modifier.fillMaxSize()
    ) {
        itemsIndexed(lyrics, key = { index, item -> "${item.lineStartMs}_$index" }) { index, line ->
            val isActive = index == activeIndex
            val distance = abs(index - activeIndex)
            val focus = when (distance) {
                0 -> 1f
                1 -> 0.55f
                2 -> 0.32f
                else -> 0.18f
            }

            val targetScale = lerp(0.97f, 1.045f, focus)
            val scale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = Motion.lyricFocus(),
                label = "focusScale"
            )

            val targetAlpha = lerp(0.18f, 1f, focus)
            val alpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = Motion.lyricCascade(),
                label = "focusAlpha"
            )

            if (isGlowMode) {
                // 1. Syllable/Word-by-word Glowing Apple Music line
                AppleMusicSyllableLine(
                    line = line,
                    currentPositionMs = positionProvider(),
                    positionProvider = positionProvider,
                    isActiveLine = isActive,
                    lineScale = scale,
                    lineAlpha = alpha,
                    activeColor = Color.White,
                    accentGlowColor = Color.White.copy(alpha = 0.85f),
                    onLineClick = { onSeek(line.lineStartMs) }
                )
            } else {
                // 2. Classic Line-by-Line Highlight
                ClassicLyricLine(
                    text = line.fullText,
                    isActive = isActive,
                    lineScale = scale,
                    lineAlpha = alpha,
                    onLineClick = { onSeek(line.lineStartMs) }
                )
            }
        }
    }
}

/** Standard Apple Music line-by-line highlight (No syllable sweep) */
@Composable
fun ClassicLyricLine(
    text: String,
    isActive: Boolean,
    lineScale: Float? = null,
    lineAlpha: Float? = null,
    onLineClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val defaultScale by animateFloatAsState(
        targetValue = if (isActive) 1.045f else 0.985f,
        animationSpec = Motion.lyricFocus(),
        label = "classicScale"
    )
    val scale = lineScale ?: defaultScale

    val defaultAlpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0.22f,
        animationSpec = Motion.lyricCascade(),
        label = "classicAlpha"
    )
    val alpha = lineAlpha ?: defaultAlpha

    val textColor by animateColorAsState(
        targetValue = if (isActive) Color.White else Color.White.copy(alpha = 0.22f),
        animationSpec = Motion.lyricCascade(),
        label = "classicColor"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = TransformOrigin(0.06f, 0.5f)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onLineClick
            )
            .padding(vertical = 12.dp, horizontal = 24.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 38.sp
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\AppleMusicSyncedLyricsView.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricAdjustBottomSheet.kt =====
package com.deep.musicplayer.ui.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricAdjustBottomSheet(
    currentOffsetMs: Long,
    onOffsetChanged: (Long) -> Unit,
    onSearchLyrics: (title: String, artist: String) -> Unit,
    onDismiss: () -> Unit
) {
    var customTitle by remember { mutableStateOf("") }
    var customArtist by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1C20),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(0.4f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Text(
                text = "Adjust Lyrics Timing",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(16.dp))

            // Sync Stepper Row (±250ms)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(0.08f))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onOffsetChanged(currentOffsetMs - 250L) },
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(0.12f))
                ) {
                    Icon(Icons.Rounded.FastRewind, contentDescription = "Earlier 250ms", tint = Color.White)
                }

                Text(
                    text = "${if (currentOffsetMs >= 0) "+" else ""}${currentOffsetMs} ms",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                IconButton(
                    onClick = { onOffsetChanged(currentOffsetMs + 250L) },
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(0.12f))
                ) {
                    Icon(Icons.Rounded.FastForward, contentDescription = "Later 250ms", tint = Color.White)
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = "Manual Lyrics Search",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = customTitle,
                onValueChange = { customTitle = it },
                label = { Text("Song Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(0.3f)
                )
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = customArtist,
                onValueChange = { customArtist = it },
                label = { Text("Artist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(0.3f)
                )
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    if (customTitle.isNotBlank()) {
                        onSearchLyrics(customTitle, customArtist)
                        onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.Black)
                Spacer(Modifier.width(8.dp))
                Text("Fetch Lyrics", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricAdjustBottomSheet.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricsScreen.kt =====
package com.deep.musicplayer.ui.lyrics

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.deep.musicplayer.GeminiLLMManager
import com.deep.musicplayer.LrcLine
import com.deep.musicplayer.LyricsMode
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.LyricsSkeletonScreen
import com.deep.musicplayer.Track
import com.deep.musicplayer.lyrics.EnhancedLrcParser
import com.deep.musicplayer.lyrics.SyllableLyricLine
import com.deep.musicplayer.lyrics.WordTimestamp
import com.deep.musicplayer.rememberDominantColors
import com.deep.musicplayer.rememberHighResTrackArt
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import com.deep.musicplayer.ui.theme.Motion
import com.deep.musicplayer.ui.theme.rememberReduceMotion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Composable
fun LyricsScreen(
    track: Track,
    currentPositionMs: Long = 0L,
    positionProvider: () -> Long = { currentPositionMs },
    totalDurationMs: Long = track.durationMs,
    isPlaying: Boolean = false,
    onPlayPause: () -> Unit = {},
    onSeekTo: (Long) -> Unit,
    onClose: () -> Unit = {},
    onMoreOptions: () -> Unit = {},
    onDismiss: () -> Unit = onClose,
) {
    val context = LocalContext.current
    val lyricsHaze = remember { HazeState() }

    var lines by remember(track.id) { mutableStateOf<List<LrcLine>>(emptyList()) }
    var syllableLines by remember(track.id) { mutableStateOf<List<SyllableLyricLine>>(emptyList()) }
    var plainLyrics by remember(track.id) { mutableStateOf<String?>(null) }
    var isLoading by remember(track.id) { mutableStateOf(true) }

    var mode by remember(track.id) { mutableStateOf(LyricsMode.ORIGINAL) }
    var sub by remember(track.id) { mutableStateOf<List<String>?>(null) }
    var isLoadingSub by remember(track.id) { mutableStateOf(false) }
    var subError by remember(track.id) { mutableStateOf<String?>(null) }

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = track.thumbnailUrl
    )
    val highResArtState = rememberHighResTrackArt(track)
    val displayArtworkUrl = highResArtState.value ?: track.thumbnailUrl

    val backdropRequest = remember(track.thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(track.thumbnailUrl)
            .size(64)
            .crossfade(300)
            .build()
    }

    LaunchedEffect(track.id) {
        isLoading = true
        lines = emptyList()
        syllableLines = emptyList()
        plainLyrics = null

        val durationSec = (track.durationMs / 1000L).toInt()
        val fetched = withContext(Dispatchers.IO) {
            val rawLrc = runCatching {
                LyricsRepository.getRawLrcContent(track.title, track.artist, durationSec)
            }.getOrNull()
            val parsedSyllables =
                if (!rawLrc.isNullOrBlank()) EnhancedLrcParser.parse(rawLrc) else emptyList()
            val synced = runCatching {
                LyricsRepository.getSyncedLyrics(track.title, track.artist, durationSec)
            }.getOrDefault(emptyList())

            val finalSyllables = if (parsedSyllables.isEmpty() && synced.isNotEmpty()) {
                synced.mapIndexed { idx, line ->
                    val nextTs = synced.getOrNull(idx + 1)?.timestampMs ?: (line.timestampMs + 3500L)
                    val endTs = nextTs.coerceIn(line.timestampMs + 600L, line.timestampMs + 6000L)
                    SyllableLyricLine(
                        lineStartMs = line.timestampMs,
                        lineEndMs = endTs,
                        words = listOf(WordTimestamp(line.text, line.timestampMs, endTs))
                    )
                }
            } else {
                parsedSyllables
            }

            val plain = if (finalSyllables.isEmpty() && synced.isEmpty()) {
                runCatching {
                    LyricsRepository.getPlainLyrics(track.title, track.artist, durationSec)
                }.getOrNull()
            } else null

            Triple(synced, finalSyllables, plain)
        }

        lines = fetched.first
        syllableLines = fetched.second
        plainLyrics = fetched.third
        isLoading = false
    }

    LaunchedEffect(track.id, lines, mode) {
        sub = null
        subError = null
        if (mode == LyricsMode.ORIGINAL || lines.isEmpty()) {
            isLoadingSub = false
            return@LaunchedEffect
        }
        if (GeminiLLMManager.apiKey.isBlank()) {
            isLoadingSub = false
            subError = "Add a Gemini API key in Settings for AI lyrics"
            return@LaunchedEffect
        }
        isLoadingSub = true
        val rewritten = withContext(Dispatchers.IO) {
            runCatching {
                LyricsRepository.getRewritten(track.title, track.artist, lines, mode)
            }.getOrNull()
        }
        isLoadingSub = false
        if (rewritten == null) {
            subError = "Couldn't load AI lyrics right now"
        } else {
            sub = rewritten
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val showModeBar = lines.isNotEmpty() && LyricsMode.entries.size > 1
    val topClearance = statusTop + if (showModeBar) 124.dp else 82.dp
    val bottomClearance = navBottom + 96.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(lyricsHaze)
        ) {
            AsyncImage(
                model = backdropRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(48.dp)
                    .alpha(0.42f)
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.00f to dominantColors.primary.copy(alpha = 0.42f),
                            0.55f to dominantColors.background.copy(alpha = 0.80f),
                            1.00f to Color.Black.copy(alpha = 0.96f)
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.14f to Color.Black,
                                0.86f to Color.Black,
                                1.00f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            ) {
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topClearance, bottom = bottomClearance)
                        ) {
                            LyricsSkeletonScreen()
                        }
                    }

                    mode != LyricsMode.ORIGINAL && !sub.isNullOrEmpty() && lines.isNotEmpty() -> {
                        SyncedLrcLyricsList(
                            lines = lines,
                            subtitles = sub,
                            positionProvider = positionProvider,
                            accentColor = dominantColors.accent,
                            onSeekTo = onSeekTo,
                            contentPadding = PaddingValues(
                                top = topClearance + 12.dp,
                                bottom = bottomClearance + 40.dp
                            ),
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    syllableLines.isNotEmpty() -> {
                        IsolatedSyllableLyricsHost(
                            syllableLines = syllableLines,
                            positionProvider = positionProvider,
                            onSeekTo = onSeekTo,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topClearance, bottom = bottomClearance)
                        )
                    }

                    lines.isNotEmpty() -> {
                        SyncedLrcLyricsList(
                            lines = lines,
                            subtitles = sub,
                            positionProvider = positionProvider,
                            accentColor = dominantColors.accent,
                            onSeekTo = onSeekTo,
                            contentPadding = PaddingValues(
                                top = topClearance + 12.dp,
                                bottom = bottomClearance + 40.dp
                            ),
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    !plainLyrics.isNullOrBlank() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(
                                    top = topClearance + 12.dp,
                                    bottom = bottomClearance + 32.dp
                                )
                        ) {
                            Text(
                                text = plainLyrics.orEmpty(),
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 34.sp
                            )
                        }
                    }

                    else -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            GlassCard(
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 20.dp)
                            ) {
                                Text(
                                    text = "No lyrics available for this track",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .appGlass(
                            shape = RoundedCornerShape(22.dp),
                            tier = GlassTier.CHROME,
                            haze = lyricsHaze,
                            sampleBackdrop = true
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    AsyncImage(
                        model = displayArtworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                0.6.dp,
                                Color.White.copy(alpha = 0.24f),
                                RoundedCornerShape(10.dp)
                            )
                            .background(Color.White.copy(alpha = 0.10f))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = lyricsHaze,
                            sampleBackdrop = true
                        )
                        .bouncyClick(onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close lyrics",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (showModeBar) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LyricsMode.entries, key = { it.name }) { option ->
                        val active = option == mode
                        val label = remember(option) {
                            option.name.lowercase()
                                .replace('_', ' ')
                                .replaceFirstChar { it.uppercase() }
                        }
                        GlassPill(
                            selected = active,
                            haze = lyricsHaze,
                            sampleBackdrop = true,
                            onClick = { mode = option },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            if (option != LyricsMode.ORIGINAL) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = if (active) 1f else 0.72f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = label,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isLoadingSub || subError != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .appGlass(
                            shape = CircleShape,
                            tier = GlassTier.CHROME,
                            haze = lyricsHaze,
                            sampleBackdrop = true
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    if (isLoadingSub) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Text(
                            "Generating AI lyrics...",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp
                        )
                    } else if (subError != null) {
                        Text(
                            subError.orEmpty(),
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = lyricsHaze,
                        sampleBackdrop = true
                    )
                    .bouncyClick(onPlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .appGlass(
                        shape = CircleShape,
                        tier = GlassTier.CHROME,
                        haze = lyricsHaze,
                        sampleBackdrop = true
                    )
                    .bouncyClick(onMoreOptions),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = "More options",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun IsolatedSyllableLyricsHost(
    syllableLines: List<SyllableLyricLine>,
    positionProvider: () -> Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppleMusicSyncedLyricsView(
        lyrics = syllableLines,
        currentPositionMs = positionProvider(),
        positionProvider = positionProvider,
        onSeek = onSeekTo,
        accentColor = Color.White,
        modifier = modifier
    )
}

@Composable
private fun SyncedLrcLyricsList(
    lines: List<LrcLine>,
    subtitles: List<String>?,
    positionProvider: () -> Long,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val reduceMotion = rememberReduceMotion()
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !reduceMotion

    val activeIndex by remember(lines, positionProvider) {
        derivedStateOf {
            if (lines.isEmpty()) -1
            else {
                val pos = positionProvider()
                val idx = lines.indexOfLast { it.timestampMs <= pos + 300L }
                if (idx == -1) 0 else idx
            }
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem(index = (activeIndex - 2).coerceAtLeast(0))
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(22.dp),
        modifier = modifier
    ) {
        itemsIndexed(lines, key = { idx, line -> "${line.timestampMs}_$idx" }) { index, line ->
            val distance = if (activeIndex < 0) 0 else abs(index - activeIndex)
            val isActive = distance == 0
            val scrolling = listState.isScrollInProgress

            val alphaAnim by animateFloatAsState(
                targetValue = when {
                    isActive -> 1f
                    scrolling -> 0.65f
                    distance == 1 -> 0.58f
                    distance == 2 -> 0.42f
                    else -> 0.28f
                },
                animationSpec = Motion.smooth(),
                label = "lyricAlpha"
            )
            val scaleAnim by animateFloatAsState(
                targetValue = if (isActive) 1.04f else 0.97f,
                animationSpec = Motion.smooth(),
                label = "lyricScale"
            )
            val blurAnim by animateFloatAsState(
                targetValue = if (!canBlur || isActive || scrolling || distance > 3) 0f
                else distance * 1.4f,
                animationSpec = Motion.smooth(),
                label = "lyricBlur"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = alphaAnim
                        scaleX = scaleAnim
                        scaleY = scaleAnim
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        renderEffect = if (blurAnim > 0.05f) {
                            val px = blurAnim * density
                            BlurEffect(px, px, TileMode.Decal)
                        } else null
                    }
                    .clickable { onSeekTo(line.timestampMs) }
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    text = line.text,
                    fontSize = if (isActive) 26.sp else 22.sp,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                    lineHeight = if (isActive) 34.sp else 30.sp,
                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.85f)
                )
                subtitles?.getOrNull(index)
                    ?.takeIf { it.isNotBlank() && !it.equals(line.text, ignoreCase = true) }
                    ?.let { subLine ->
                        Text(
                            text = subLine,
                            fontSize = if (isActive) 17.sp else 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isActive) accentColor.copy(alpha = 0.95f)
                            else Color.White.copy(alpha = 0.68f),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricsScreen.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricsShareCard.kt =====
package com.deep.musicplayer.ui.lyrics

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.deep.musicplayer.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * LyricsShareCard - Apple Music & BitChord Style 9:16 Lyrics Image Card Generator
 * Renders stylized 1080x1920 image cards for sharing lyrics to Instagram, WhatsApp, etc.
 */
object LyricsShareCard {
    private const val TAG = "LyricsShareCard"
    private const val CARD_W = 1080
    private const val CARD_H = 1920

    suspend fun generateAndShareCard(
        context: Context,
        track: Track,
        lyricText: String
    ) = withContext(Dispatchers.IO) {
        try {
            val bitmap = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // 1. Fetch Album Artwork Bitmap
            val coverBitmap = fetchBitmap(context, track.thumbnailUrl)

            // 2. Draw Dark Gradient Backdrop
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val gradient = LinearGradient(
                0f, 0f, 0f, CARD_H.toFloat(),
                intArrayOf(
                    AndroidColor.parseColor("#1F1C2C"),
                    AndroidColor.parseColor("#0A0A0C")
                ),
                null,
                Shader.TileMode.CLAMP
            )
            paint.shader = gradient
            canvas.drawRect(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat(), paint)

            // 3. Draw Branding Logo & Mark
            paint.shader = null
            paint.color = AndroidColor.WHITE
            paint.textSize = 48f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText("🎵 LYRA MUSIC", 80f, 150f, paint)

            // 4. Draw Selected Lyric Text (Wrapped)
            paint.textSize = 64f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.LEFT

            val lines = wrapText(lyricText, paint, CARD_W - 160f)
            var y = 600f
            for (line in lines.take(8)) {
                canvas.drawText(line, 80f, y, paint)
                y += 90f
            }

            // 5. Draw Footer Song Details Card
            val footerY = CARD_H - 300f
            paint.color = AndroidColor.parseColor("#1C1C1E")
            val rect = RectF(60f, footerY, CARD_W - 60f, footerY + 180f)
            canvas.drawRoundRect(rect, 28f, 28f, paint)

            // Draw Album Art Thumbnail
            if (coverBitmap != null) {
                val thumbRect = RectF(80f, footerY + 20f, 80f + 140f, footerY + 160f)
                canvas.drawBitmap(coverBitmap, null, thumbRect, null)
            }

            // Draw Title & Artist Text
            paint.color = AndroidColor.WHITE
            paint.textSize = 44f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(ellipsize(track.title, paint, 600f), 250f, footerY + 80f, paint)

            paint.color = AndroidColor.parseColor("#99FFFFFF")
            paint.textSize = 34f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(ellipsize(track.artist, paint, 600f), 250f, footerY + 135f, paint)

            // 6. Save Bitmap to Cache and Share via Intent
            val cacheDir = File(context.cacheDir, "shared_lyrics")
            cacheDir.mkdirs()
            val file = File(cacheDir, "lyrics_card_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TEXT, "🎵 \"$lyricText\" — ${track.title} by ${track.artist}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            context.startActivity(Intent.createChooser(shareIntent, "Share Lyrics Story"))

        } catch (e: Exception) {
            Log.e(TAG, "Error generating lyrics share card: ${e.message}", e)
        }
    }

    private suspend fun fetchBitmap(context: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        return try {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .build()
            val result = loader.execute(request)
            if (result is SuccessResult) {
                (result.drawable as? BitmapDrawable)?.bitmap
            } else null
        } catch (e: Exception) {
            null
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var currentLine = ""

        for (word in words) {
            val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (paint.measureText(testLine) <= maxWidth) {
                currentLine = testLine
            } else {
                if (currentLine.isNotEmpty()) lines.add(currentLine)
                currentLine = word
            }
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)
        return lines
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var truncated = text
        while (truncated.isNotEmpty() && paint.measureText("$truncated…") > maxWidth) {
            truncated = truncated.dropLast(1)
        }
        return "$truncated…"
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ui\lyrics\LyricsShareCard.kt =====

