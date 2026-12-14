package com.deep.musicplayer

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object QueuePersistenceHelper {
    private const val PREF_NAME = "music_player_state_prefs"
    private const val KEY_QUEUE = "saved_queue_tracks"
    private const val KEY_INDEX = "saved_queue_index"
    private const val KEY_POSITION = "saved_playback_position"

    fun saveQueueState(context: Context, queue: List<Track>, currentIndex: Int, positionMs: Long) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val gson = Gson()
        prefs.edit().apply {
            putString(KEY_QUEUE, gson.toJson(queue))
            putInt(KEY_INDEX, currentIndex)
            putLong(KEY_POSITION, positionMs)
            apply()
        }
    }

    data class SavedState(val queue: List<Track>, val currentIndex: Int, val positionMs: Long)

    fun loadQueueState(context: Context): SavedState? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_QUEUE, null) ?: return null
        val index = prefs.getInt(KEY_INDEX, 0)
        val position = prefs.getLong(KEY_POSITION, 0L)

        return try {
            val type = object : TypeToken<List<Track>>() {}.type
            val queue: List<Track> = Gson().fromJson(json, type)
            SavedState(queue, index, position)
        } catch (e: Exception) {
            null
        }
    }
}
