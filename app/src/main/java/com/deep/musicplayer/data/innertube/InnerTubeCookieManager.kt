package com.deep.musicplayer.data.innertube

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * InnerTubeCookieManager - Manages persistent YouTube Music account cookies & session
 */
object InnerTubeCookieManager {
    private const val TAG = "InnerTubeCookieManager"
    private const val PREF_NAME = "yt_music_auth_prefs"
    private const val KEY_COOKIES = "yt_cookies_string"
    private const val KEY_USER_NAME = "yt_user_name"
    private const val KEY_IS_LOGGED_IN = "yt_is_logged_in"

    private lateinit var prefs: SharedPreferences

    var isLoggedIn by mutableStateOf(false)
        private set

    var userName by mutableStateOf<String?>(null)
        private set

    var cookieString by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val savedCookies = prefs.getString(KEY_COOKIES, null)
        val savedName = prefs.getString(KEY_USER_NAME, null)
        val loggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

        if (!savedCookies.isNullOrBlank() && loggedIn) {
            cookieString = savedCookies
            userName = savedName ?: "YouTube Music Account"
            isLoggedIn = true
            InnerTubeEngine.cookie = savedCookies
            Log.d(TAG, "Restored YouTube Music account session successfully!")
        }
    }

    fun saveSession(context: Context, cookies: String, name: String? = null) {
        if (cookies.isBlank()) return
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        val cleanName = name?.takeIf { it.isNotBlank() && it != "null" && !it.equals("null", ignoreCase = true) }
        cookieString = cookies
        userName = cleanName ?: "YouTube Music Account"
        isLoggedIn = true

        prefs.edit()
            .putString(KEY_COOKIES, cookies)
            .putString(KEY_USER_NAME, userName)
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .apply()

        InnerTubeEngine.cookie = cookies
        Log.d(TAG, "Saved new YouTube Music account cookies & session!")
    }

    fun logout(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()

        cookieString = null
        userName = null
        isLoggedIn = false

        InnerTubeEngine.cookie = null
        Log.d(TAG, "Logged out of YouTube Music account")
    }

    fun hasApiSid(cookies: String): Boolean {
        return cookies.contains("SAPISID=") || cookies.contains("APISID=") || cookies.contains("LOGIN_INFO=")
    }
}
