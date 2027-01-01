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
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import com.deep.musicplayer.data.innertube.YouTubeAccountSync
import com.deep.musicplayer.data.innertube.YouTubeLibrarySyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MUSIC_ORIGIN = "https://music.youtube.com"
private const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private fun extractMergedYouTubeCookies(): String {
    val cm = CookieManager.getInstance()
    cm.flush()

    val merged = linkedMapOf<String, String>()
    listOf("https://www.youtube.com", "https://music.youtube.com").forEach { url ->
        cm.getCookie(url)
            ?.split(";")
            ?.map { it.trim() }
            ?.filter { it.contains("=") }
            ?.forEach { pair ->
                val name = pair.substringBefore("=").trim()
                val value = pair.substringAfter("=").trim()
                if (name.isNotEmpty() && value.isNotEmpty()) {
                    merged[name] = value
                }
            }
    }
    return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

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

                                        val isYouTubeHost = currentUrl.startsWith(MUSIC_ORIGIN) ||
                                            currentUrl.startsWith("https://www.youtube.com") ||
                                            currentUrl.contains("music.youtube.com") ||
                                            currentUrl.contains("youtube.com")
                                        if (!isYouTubeHost) return

                                        val cookies = extractMergedYouTubeCookies()

                                        if (!isCheckingSession && InnerTubeCookieManager.hasApiSid(cookies)) {
                                            isCheckingSession = true
                                            CookieManager.getInstance().flush()
                                            scope.launch {
                                                val userName = withContext(Dispatchers.IO) {
                                                    val previousCookie = InnerTubeEngine.cookie
                                                    InnerTubeEngine.cookie = cookies
                                                    try {
                                                        InnerTubeEngine.fetchAccountName()
                                                    } finally {
                                                        InnerTubeEngine.cookie = previousCookie
                                                    }
                                                }

                                                if (userName.isNullOrBlank()) {
                                                    isCheckingSession = false
                                                    Toast.makeText(
                                                        context,
                                                        "YouTube could not verify this session. Sign in again or use manual cookies.",
                                                        Toast.LENGTH_LONG,
                                                    ).show()
                                                    return@launch
                                                }

                                                InnerTubeCookieManager.saveSession(context, cookies, userName)
                                                Toast.makeText(context, "Signed in as $userName! Syncing library...", Toast.LENGTH_SHORT).show()
                                                scope.launch(Dispatchers.IO) {
                                                    val count = YouTubeAccountSync.syncAccountData(context)
                                                    YouTubeLibrarySyncManager.syncIfLoggedIn(force = true)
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
