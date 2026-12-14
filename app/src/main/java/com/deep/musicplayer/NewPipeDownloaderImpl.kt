package com.deep.musicplayer

import android.util.Log
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import java.util.concurrent.TimeUnit

class NewPipeDownloaderImpl private constructor(
    private val client: OkHttpClient
) : Downloader() {

    companion object {
        private const val TAG = "NewPipeDownloaderImpl"

        @Volatile
        private var instance: NewPipeDownloaderImpl? = null

        fun getInstance(): NewPipeDownloaderImpl {
            return instance ?: synchronized(this) {
                instance ?: NewPipeDownloaderImpl(
                    OkHttpClient.Builder()
                        .connectTimeout(5, TimeUnit.SECONDS)
                        .readTimeout(7, TimeUnit.SECONDS)
                        .callTimeout(8, TimeUnit.SECONDS)
                        .build()
                ).also { instance = it }
            }
        }
    }

    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        Log.d(TAG, "Executing HTTP $httpMethod -> $url")

        val builder = okhttp3.Request.Builder().url(url)
        builder.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
        builder.header("Accept-Language", "en-US,en;q=0.9")

        val userCookie = InnerTubeCookieManager.cookieString
        val cookieHeader = if (!userCookie.isNullOrBlank()) {
            userCookie
        } else {
            "PREF=hl=en&gl=US; SOCS=CAESEwgDEgk2ODEwNTU1NDUaAmVuIAEaBgiA_L20Bg; CONSENT=PENDING+999"
        }
        builder.header("Cookie", cookieHeader)

        headers.forEach { (key, values) ->
            if (!key.equals("User-Agent", ignoreCase = true) && !key.equals("Cookie", ignoreCase = true)) {
                values.forEach { valStr -> builder.addHeader(key, valStr) }
            }
        }

        val mediaType = "application/json; charset=utf-8".toMediaTypeOrNull()
        val body = dataToSend?.toRequestBody(mediaType)
        builder.method(httpMethod, body)

        val resp = client.newCall(builder.build()).execute()
        val bodyString = resp.body?.string().orEmpty()
        val headerMap = mutableMapOf<String, List<String>>()
        resp.headers.names().forEach { name ->
            headerMap[name] = resp.headers.values(name)
        }
        return Response(resp.code, resp.message, headerMap, bodyString, request.url())
    }
}
