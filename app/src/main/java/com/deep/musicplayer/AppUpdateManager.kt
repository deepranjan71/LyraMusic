package com.deep.musicplayer

import android.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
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
    private const val RELEASES_API =
        "https://api.github.com/repos/deepranjan71/LyraMusic-Releases/releases"
    const val CURRENT_VERSION_NAME = BuildConfig.VERSION_NAME
    val CURRENT_VERSION_CODE: Int = BuildConfig.VERSION_CODE

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private fun normalizeVersion(raw: String): String =
        raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .replace(Regex("(?i)-(debug|beta|alpha|rc).*$"), "")
            .substringBefore("+")
            .trim()

    private fun parseVersionParts(raw: String): List<Int> =
        normalizeVersion(raw)
            .split(".")
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    fun isRemoteNewer(
        remoteTag: String,
        localVersion: String = CURRENT_VERSION_NAME,
        remoteVersionCode: Int? = null,
        localVersionCode: Int = CURRENT_VERSION_CODE
    ): Boolean {
        if (remoteVersionCode != null && remoteVersionCode > 0 && localVersionCode > 0) {
            return remoteVersionCode > localVersionCode
        }
        val remote = parseVersionParts(remoteTag)
        val local = parseVersionParts(localVersion)
        val maxLen = maxOf(remote.size, local.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val l = local.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    suspend fun checkForUpdates(
        currentVersionCode: Int = CURRENT_VERSION_CODE,
        includePrereleases: Boolean = false
    ): AppUpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(RELEASES_API)
                .addHeader("User-Agent", "LyraMusicApp")
                .build()

            val response = client.newCall(request).execute()
            val body = response.body?.string().orEmpty()
            if (body.isNotBlank() && !body.contains("Not Found")) {
                val releases = if (body.trimStart().startsWith("[")) {
                    JSONArray(body)
                } else {
                    JSONArray().put(JSONObject(body))
                }

                val release = pickTargetRelease(releases, includePrereleases) ?: return@withContext null
                val tagName = release.optString("tag_name", "").trim()
                val remoteCode = extractVersionCode(release)
                val notes = release.optString("body", "New features, UI improvements, and stability fixes.")
                val assets = release.optJSONArray("assets") ?: JSONArray()
                val apkAsset = findApkAsset(assets)
                val apkUrl = apkAsset?.optString("browser_download_url").orEmpty()
                    .ifBlank { release.optString("html_url", "https://github.com/deepranjan71/LyraMusic-Releases/releases") }

                val isUpdateAvailable = isRemoteNewer(
                    remoteTag = tagName,
                    localVersion = CURRENT_VERSION_NAME,
                    remoteVersionCode = remoteCode,
                    localVersionCode = currentVersionCode
                )

                Log.d(
                    TAG,
                    String.format(
                        Locale.US,
                        "local=%s (%d) remote=%s (%s) update=%b",
                        CURRENT_VERSION_NAME, currentVersionCode, tagName, remoteCode?.toString() ?: "none", isUpdateAvailable
                    )
                )

                return@withContext AppUpdateInfo(
                    isUpdateAvailable = isUpdateAvailable,
                    latestVersionName = tagName,
                    latestVersionCode = remoteCode ?: currentVersionCode,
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
            latestVersionName = CURRENT_VERSION_NAME,
            latestVersionCode = currentVersionCode,
            releaseNotes = "You are using the latest version of Lyra Music ($CURRENT_VERSION_NAME).",
            downloadUrl = "https://github.com/deepranjan71/LyraMusic-Releases/releases"
        )
    }

    private fun pickTargetRelease(releases: JSONArray, includePrereleases: Boolean): JSONObject? {
        for (i in 0 until releases.length()) {
            val rel = releases.optJSONObject(i) ?: continue
            val isPrerelease = rel.optBoolean("prerelease", false)
            val isDraft = rel.optBoolean("draft", false)
            if (isDraft) continue
            if (!includePrereleases && isPrerelease) continue
            return rel
        }
        return releases.optJSONObject(0)
    }

    private fun findApkAsset(assets: JSONArray): JSONObject? {
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "").lowercase()
            val url = asset.optString("browser_download_url", "")
            if (name.endsWith(".apk") || url.endsWith(".apk")) return asset
        }
        return null
    }

    private fun extractVersionCode(release: JSONObject): Int? {
        val body = release.optString("body", "")
        val match = Regex("""(?i)\bversion[_-]?code\s*[:=]\s*(\d+)""").find(body)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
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
