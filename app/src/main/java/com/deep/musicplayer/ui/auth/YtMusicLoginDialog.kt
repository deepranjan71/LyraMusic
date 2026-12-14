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
