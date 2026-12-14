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
