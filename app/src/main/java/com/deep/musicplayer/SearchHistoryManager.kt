package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences

object SearchHistoryManager {
    private const val PREF_NAME = "lyra_search_history"
    private const val KEY_HISTORY = "history_list"
    private const val MAX_HISTORY_SIZE = 10

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun getHistory(context: Context): List<String> {
        val raw = getPrefs(context).getString(KEY_HISTORY, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("|||").filter { it.isNotBlank() }
    }

    fun addQuery(context: Context, query: String) {
        val qTrim = query.trim()
        if (qTrim.isBlank()) return
        val current = getHistory(context).toMutableList()
        current.remove(qTrim)
        current.add(0, qTrim)
        val trimmed = current.take(MAX_HISTORY_SIZE)
        getPrefs(context).edit().putString(KEY_HISTORY, trimmed.joinToString("|||")).apply()
    }

    fun removeQuery(context: Context, query: String) {
        val current = getHistory(context).toMutableList()
        current.remove(query.trim())
        getPrefs(context).edit().putString(KEY_HISTORY, current.joinToString("|||")).apply()
    }

    fun clearHistory(context: Context) {
        getPrefs(context).edit().remove(KEY_HISTORY).apply()
    }
}
