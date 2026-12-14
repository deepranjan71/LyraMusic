package com.deep.musicplayer

import android.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val isUpdateAvailable: Boolean,
    val latestVersionName: String,
    val latestVersionCode: Int,
    val releaseNotes: String,
    val downloadUrl: String
)

object AppUpdateManager {
    private const val TAG = "AppUpdateManager"
    private const val GITHUB_RELEASE_URL = "https://api.github.com/repos/deepranjan71/LyraMusic-Releases/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdates(currentVersionCode: Int = 410): AppUpdateInfo = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(GITHUB_RELEASE_URL)
                .addHeader("User-Agent", "LyraMusicApp")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string().orEmpty()
            if (body.isNotBlank() && !body.contains("Not Found")) {
                val json = JSONObject(body)
                val tagName = json.optString("tag_name", "v4.1.0-beta")
                val rawNum = tagName.filter { it.isDigit() }.toIntOrNull() ?: 410
                val latestCode = if (rawNum in 1..99) rawNum * 10 else rawNum
                val notes = json.optString("body", "New features, UI improvements, and 120 FPS gesture optimizations.")
                val assets = json.optJSONArray("assets")
                var apkUrl = json.optString("html_url", "https://github.com/deepranjan71/LyraMusic-Releases/releases")
                if (assets != null && assets.length() > 0) {
                    for (i in 0 until assets.length()) {
                        val assetUrl = assets.getJSONObject(i).optString("browser_download_url")
                        if (assetUrl.contains(".apk")) {
                            apkUrl = assetUrl
                            break
                        }
                    }
                }

                val isAvailable = latestCode > currentVersionCode
                Log.d(TAG, "GitHub release check: latestCode=$latestCode, currentCode=$currentVersionCode, isAvailable=$isAvailable")
                return@withContext AppUpdateInfo(
                    isUpdateAvailable = isAvailable,
                    latestVersionName = tagName,
                    latestVersionCode = latestCode,
                    releaseNotes = notes,
                    downloadUrl = apkUrl
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "GitHub release check error: ${e.message}")
        }

        // Default: Up to date (isUpdateAvailable = false)
        AppUpdateInfo(
            isUpdateAvailable = false,
            latestVersionName = "v4.5.0-beta",
            latestVersionCode = currentVersionCode,
            releaseNotes = "You are using the latest version of Lyra Music (v4.5.0-beta).",
            downloadUrl = "https://github.com/deepranjan71/LyraMusic-Releases/releases"
        )
    }

    fun showUpdateNotification(context: Context, info: AppUpdateInfo) {
        if (!info.isUpdateAvailable) return

        val channelId = "lyra_software_updates_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Software Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications for new Lyra Music app updates"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val downloadIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            101,
            downloadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_dialog_info)
            .setContentTitle("🎉 New Update ${info.latestVersionName} Available!")
            .setContentText("Tap to download and install the latest Lyra Music build.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${info.releaseNotes}\n\nTap to download APK."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        try {
            notificationManager.notify(1001, notification)
            Log.d(TAG, "Successfully posted Update Available notification for ${info.latestVersionName}")
        } catch (e: Exception) {
            Log.w(TAG, "Error posting update notification: ${e.message}")
        }
    }

    fun openDownloadUrl(context: Context, downloadUrl: String) {
        if (downloadUrl.isNotBlank()) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun getDownloadedApkFile(context: Context, versionName: String): File {
        return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "LyraMusic-$versionName.apk")
    }

    fun verifySha256(file: File, expectedSha256: String?): Boolean {
        if (!file.exists() || file.length() < 100_000L) return false
        if (expectedSha256.isNullOrBlank()) return true
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    digest.update(buffer, 0, bytesRead)
                }
            }
            val computed = digest.digest().joinToString("") { "%02x".format(it) }
            computed.equals(expectedSha256.trim(), ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    fun isApkDownloaded(context: Context, versionName: String): Boolean {
        val f = getDownloadedApkFile(context, versionName)
        return verifySha256(f, null)
    }

    fun installDownloadedApk(context: Context, versionName: String, expectedSha256: String? = null): Boolean {
        return try {
            val file = getDownloadedApkFile(context, versionName)
            if (!verifySha256(file, expectedSha256)) return false
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        url: String,
        versionName: String,
        onProgress: (Float) -> Unit,
        onComplete: (Boolean) -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                withContext(Dispatchers.Main) { onComplete(false) }
                return@withContext
            }

            val body = response.body ?: run {
                withContext(Dispatchers.Main) { onComplete(false) }
                return@withContext
            }

            val contentLength = body.contentLength()
            val file = getDownloadedApkFile(context, versionName)

            body.byteStream().use { input ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead: Int
                    var totalBytesRead: Long = 0
                    var lastProgress = 0f

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalBytesRead += bytesRead

                        if (contentLength > 0) {
                            val progress = totalBytesRead.toFloat() / contentLength.toFloat()
                            if (progress - lastProgress >= 0.01f || progress == 1f) {
                                lastProgress = progress
                                withContext(Dispatchers.Main) {
                                    onProgress(progress)
                                }
                            }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {
                onComplete(true)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            withContext(Dispatchers.Main) { onComplete(false) }
        }
    }
}
