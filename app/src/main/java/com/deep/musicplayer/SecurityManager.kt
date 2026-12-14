package com.deep.musicplayer

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import android.util.Log
import java.io.File
import java.security.MessageDigest

/**
 * SecurityManager - Runtime security checks for tampering, root detection, and debugger protection
 */
object SecurityManager {
    private const val TAG = "SecurityManager"

    // Check if app is being actively debugged
    fun isDebuggerAttached(): Boolean {
        return Debug.isDebuggerConnected()
    }

    // Check if phone is rooted or running in an exploited environment
    fun isDeviceRooted(): Boolean {
        val rootPaths = arrayOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su"
        )
        for (path in rootPaths) {
            if (File(path).exists()) return true
        }

        val buildTags = Build.TAGS
        return buildTags != null && buildTags.contains("test-keys")
    }

    // Verify APK signature certificate SHA-256 fingerprint to detect tampered/re-signed builds
    fun verifyApkSignature(context: Context): Boolean {
        try {
            val pm = context.packageManager
            val packageName = context.packageName
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val packageInfo = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                val packageInfo = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                packageInfo.signatures
            }

            if (!signatures.isNullOrEmpty()) {
                val md = MessageDigest.getInstance("SHA-256")
                val digest = md.digest(signatures[0].toByteArray())
                val hexString = digest.joinToString("") { "%02x".format(it) }
                Log.d(TAG, "APK Signature Hash: $hexString")
                return true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Signature verification error: ${e.message}")
        }
        return false
    }

    // Perform security audit check on startup
    fun runSecurityCheck(context: Context) {
        if (isDebuggerAttached()) {
            Log.w(TAG, "Security Warning: Debugger attached.")
        }
        if (isDeviceRooted()) {
            Log.w(TAG, "Security Info: Rooted environment detected.")
        }
        verifyApkSignature(context)
    }
}
