package com.deep.musicplayer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Many phones (Xiaomi, Realme, Oppo, Vivo, OnePlus, Samsung...) stop background music
 * when the screen locks unless the app is excluded from battery optimisation.
 * Shows a one-time explanation and opens the system list so the user can set Lyra
 * to "Unrestricted" / "Don't optimise". No manifest permission is needed for this.
 */
object BatteryOptimizationHelper {
    private const val PREFS = "battery_optimization_prefs"
    private const val KEY_ASKED = "asked_v1"

    fun maybePrompt(activity: Activity) {
        try {
            val pm = activity.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (pm.isIgnoringBatteryOptimizations(activity.packageName)) return
            val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_ASKED, false)) return
            prefs.edit().putBoolean(KEY_ASKED, true).apply()

            AlertDialog.Builder(activity)
                .setTitle("Keep music playing in the background")
                .setMessage(
                    "To stop your phone from pausing music when the screen locks, " +
                        "set this app to \"Unrestricted\" or \"Don't optimise\" in the next screen."
                )
                .setPositiveButton("Open settings") { _, _ -> openSettings(activity) }
                .setNegativeButton("Later", null)
                .show()
        } catch (_: Exception) {
        }
    }

    fun openSettings(activity: Activity) {
        try {
            activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${activity.packageName}"))
                )
            } catch (_: Exception) {
            }
        }
    }
}
