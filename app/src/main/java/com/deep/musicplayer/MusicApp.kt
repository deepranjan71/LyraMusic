package com.deep.musicplayer

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.deep.musicplayer.data.innertube.HomeCache
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.deep.musicplayer.data.innertube.YouTubeAccountSync
import com.deep.musicplayer.data.innertube.YouTubeLibrarySyncManager
import com.deep.musicplayer.data.recap.RecapRepository
import com.deep.musicplayer.data.spotify.SpotifyAuthManager
import com.deep.musicplayer.data.spotify.SpotifyCanvasVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Locale
import java.util.concurrent.TimeUnit

class MusicApp : Application(), ImageLoaderFactory {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        instance = this
        TasteProfileManager.init(this)
        GeminiLLMManager.init(this)

        // Configure Global Exception Handler with StringWriter stack trace capture & DebugActivity launcher
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            throwable.printStackTrace(pw)
            val stackTraceString = sw.toString()

            Log.e("MusicApp", "Uncaught exception on thread ${thread.name}:\n$stackTraceString")

            try {
                val intent = Intent(this@MusicApp, DebugActivity::class.java).apply {
                    putExtra(DebugActivity.EXTRA_STACK_TRACE, stackTraceString)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(intent)
                Thread.sleep(150)
            } catch (e: Exception) {
                Log.e("MusicApp", "Failed to launch DebugActivity on crash: ${e.message}")
            }

            defaultHandler?.uncaughtException(thread, throwable)
        }

        // Essential Manager Initializations on IO thread.
        // SettingsManager, InnerTubeCookieManager & HomeCache needed for initial frame.
        applicationScope.launch(Dispatchers.IO) {
            SettingsManager.init(this@MusicApp)
            InnerTubeCookieManager.init(this@MusicApp)
            HomeCache.init(this@MusicApp)
            if (InnerTubeCookieManager.isLoggedIn) {
                YouTubeAccountSync.syncAccountData(this@MusicApp)
                YouTubeLibrarySyncManager.syncIfLoggedIn()
            }
        }

        // Defer everything else — JSON parsing, security checks, NewPipe.
        // Launched immediately (no artificial delay) so it starts in parallel with the UI.
        applicationScope.launch(Dispatchers.IO) {
            LikedSongsManager.init(this@MusicApp)
            LikedAlbumsManager.init(this@MusicApp)
            FollowedArtistsManager.init(this@MusicApp)
            DownloadedSongsManager.init(this@MusicApp)
            PlaylistManager.init(this@MusicApp)
            RecentlyPlayedManager.init(this@MusicApp)
            RecapRepository.init(this@MusicApp)
            SpotifyAuthManager.init(this@MusicApp)
            SpotifyCanvasVault.init(this@MusicApp)
            SecurityManager.runSecurityCheck(this@MusicApp)
            initNewPipeSafely()
        }
    }

    private fun initNewPipeSafely() {
        try {
            val safeLocalization = try {
                val defaultLoc = Locale.getDefault()
                val lang = defaultLoc.language.ifBlank { "en" }
                val country = defaultLoc.country.ifBlank { "US" }
                Localization(lang, country)
            } catch (e: Exception) {
                Localization("en", "US")
            }

            val safeContentCountry = ContentCountry("US")

            NewPipe.init(NewPipeDownloaderImpl.getInstance(), safeLocalization, safeContentCountry)
            Log.d("MusicApp", "NewPipe Extractor initialized globally with safe Localization & ContentCountry")
        } catch (e: Exception) {
            Log.e("MusicApp", "Failed to initialize NewPipe Extractor", e)
        }
    }

    override fun newImageLoader(): ImageLoader {
        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val request = original.newBuilder()
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")
                    .header("Cookie", "SOCS=CAESEwgDEgk2ODEwNTU1NDUaAmVuIAEaBgiA_L20Bg; CONSENT=PENDING+999; PREF=hl=en&gl=US")
                    .build()
                chain.proceed(request)
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(okHttpClient)
            .crossfade(true)
            .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("img"))
                    .maxSizeBytes(250L shl 20)
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }

    companion object {
        lateinit var instance: MusicApp
            private set

        fun forgetAccount(context: Context) {
            try {
                val prefs = context.getSharedPreferences("lyra_settings_prefs", MODE_PRIVATE)
                prefs.edit().clear().apply()
                Log.d("MusicApp", "Account and settings session reset successfully.")
            } catch (e: Exception) {
                Log.e("MusicApp", "Failed to clear account session: ${e.message}")
            }
        }
    }
}
