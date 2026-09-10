package com.deep.musicplayer

import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object YouTubeIFrameManager {
    var isYouTubePlaying by mutableStateOf(false)
    var currentVideoId by mutableStateOf("")
    private var webView: WebView? = null

    private fun getIFrameHtml(videoId: String): String {
        return """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
                <style>
                    body { margin: 0; padding: 0; background-color: #000000; overflow: hidden; }
                    #player { position: absolute; top:0; left:0; width: 100%; height: 100%; }
                </style>
            </head>
            <body>
                <div id="player"></div>
                <script>
                    var tag = document.createElement('script');
                    tag.src = "https://www.youtube.com/iframe_api";
                    var firstScriptTag = document.getElementsByTagName('script')[0];
                    firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);

                    var player;
                    function onYouTubeIframeAPIReady() {
                        player = new YT.Player('player', {
                            height: '100%',
                            width: '100%',
                            videoId: '$videoId',
                            playerVars: {
                                'autoplay': 1,
                                'controls': 0,
                                'showinfo': 0,
                                'rel': 0,
                                'modestbranding': 1,
                                'playsinline': 1,
                                'origin': 'https://www.youtube.com'
                            },
                            events: {
                                'onReady': function(e) { e.target.playVideo(); },
                                'onStateChange': function(e) {
                                    if (window.AndroidBridge) {
                                        window.AndroidBridge.onStateChange(e.data);
                                    }
                                }
                            }
                        });
                    }
                    function playVideo() { if(player && player.playVideo) player.playVideo(); }
                    function pauseVideo() { if(player && player.pauseVideo) player.pauseVideo(); }
                    function loadVideo(id) { if(player && player.loadVideoById) player.loadVideoById(id); }
                    function seekToSec(sec) { if(player && player.seekTo) player.seekTo(sec, true); }
                </script>
            </body>
            </html>
        """.trimIndent()
    }

    fun initWebView(context: Context): WebView {
        if (webView != null) return webView!!

        val wv = WebView(context.applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT

            addJavascriptInterface(object {
                @JavascriptInterface
                fun onStateChange(state: Int) {
                    isYouTubePlaying = (state == 1)
                }
            }, "AndroidBridge")

            webViewClient = WebViewClient()
        }

        webView = wv
        return wv
    }

    fun loadAndPlay(context: Context, videoId: String) {
        val cleanId = videoId.removePrefix("yt_")
        currentVideoId = cleanId
        val wv = initWebView(context)
        val html = getIFrameHtml(cleanId)
        wv.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
    }

    fun play() {
        webView?.evaluateJavascript("playVideo()", null)
    }

    fun pause() {
        webView?.evaluateJavascript("pauseVideo()", null)
    }

    fun seekTo(seconds: Float) {
        webView?.evaluateJavascript("seekToSec($seconds)", null)
    }
}