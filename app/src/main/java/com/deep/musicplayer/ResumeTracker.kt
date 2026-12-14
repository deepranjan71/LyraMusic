package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences

object ResumeTracker {
    private const val KEY = "last_playback_resume"
    private const val MAX_POS_MS = 30 * 60_000L  // sanitize suspiciously large positions

    data class Snapshot(val trackId: String?, val positionMs: Long, val isPlaying: Boolean, val timestampMs: Long)

    fun save(ctx: Context, trackId: String?, posMs: Long, isPlaying: Boolean) {
        val snap = Snapshot(trackId, posMs.coerceAtMost(MAX_POS_MS), isPlaying, System.currentTimeMillis())
        prefsOf(ctx).edit().apply {
            putString(KEY, buildString {
                append(snap.trackId)
                append("\u0001POSITION\u0001")
                append(snap.positionMs)
                append("\u0001PLAYING\u0001")
                append(snap.isPlaying)
                append("\u0001TS\u0001")
                append(snap.timestampMs)
            }).toString()
        }.apply()
    }

    fun load(ctx: Context): Snapshot? {
        val raw = prefsOf(ctx).getString(KEY, null) ?: return null
        if (raw.isEmpty()) return null
        val parts = raw.split("\u0001")
        if (parts.size != 5) return null
        val id = parts[0].trim()
        val pos = parts[1].trim().toLongOrNull() ?: return null
        val playing = parts[2].trim() == "true"
        val ts = parts[4].trim().toLongOrNull() ?: return null
        return Snapshot(id, pos, playing, ts)
    }

    fun clear(ctx: Context) {
        prefsOf(ctx).edit().remove(KEY).apply()
    }

    private fun prefsOf(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("lyra_settings_prefs", Context.MODE_PRIVATE)
}
