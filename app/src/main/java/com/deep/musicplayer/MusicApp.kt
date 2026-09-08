package com.deep.musicplayer

import android.app.Application
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NPRequest
import org.schabi.newpipe.extractor.downloader.Response as NPResponse
import java.io.IOException
import java.util.concurrent.TimeUnit

class MusicApp : Application() {
    override fun onCreate() {
        super.onCreate()

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        NewPipe.init(object : Downloader() {
            @Throws(IOException::class)
            override fun execute(request: NPRequest): NPResponse {
                val httpMethod = request.httpMethod()
                val url = request.url()
                val headers = request.headers()
                val dataToSend = request.dataToSend()

                val builder = Request.Builder().url(url)

                // 1. YouTube consent & localization cookies to kill the "reload page" interstitial
                builder.header("Cookie", "SOCS=CAESEwgDEgk2ODEwNTU1NDUaAmVuIAEaBgiA_L20Bg; CONSENT=PENDING+999; PREF=hl=en&gl=US")
                builder.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
                builder.header("Accept-Language", "en-US,en;q=0.9")

                // Add original headers
                headers.forEach { (name, values) ->
                    values.forEach { builder.addHeader(name, it) }
                }

                val body = dataToSend?.toRequestBody(null)
                builder.method(httpMethod, body)

                val response = okHttpClient.newCall(builder.build()).execute()
                val responseHeaders = mutableMapOf<String, List<String>>()
                response.headers.names().forEach { name ->
                    responseHeaders[name] = response.headers.values(name)
                }

                return NPResponse(
                    response.code,
                    response.message,
                    responseHeaders,
                    response.body?.string(),
                    response.request.url.toString()
                )
            }
        })
    }
}