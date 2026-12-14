package com.deep.musicplayer.data.recap

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.annotation.Keep
import com.deep.musicplayer.Track
import com.google.gson.annotations.SerializedName

@Keep
data class ListeningEvent(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("trackId") val trackId: String,
    @SerializedName("trackTitle") val trackTitle: String,
    @SerializedName("artistName") val artistName: String,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String,
    @SerializedName("durationMs") val durationMs: Long,
    @SerializedName("listenedMs") val listenedMs: Long,
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis()
)

data class TopTrackStat(
    val trackId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val playCount: Int,
    val totalTimeMs: Long
)

data class TopArtistStat(
    val artistName: String,
    val playCount: Int,
    val totalTimeMs: Long
)

class RecapDatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "lyra_listening_recap.db"
        private const val DATABASE_VERSION = 2

        private const val TABLE_EVENTS = "listening_events"
        private const val COLUMN_ID = "id"
        private const val COLUMN_TRACK_ID = "track_id"
        private const val COLUMN_TITLE = "track_title"
        private const val COLUMN_ARTIST = "artist_name"
        private const val COLUMN_THUMBNAIL = "thumbnail_url"
        private const val COLUMN_DURATION_MS = "duration_ms"
        private const val COLUMN_LISTENED_MS = "listened_ms"
        private const val COLUMN_TIMESTAMP = "timestamp"
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createTableSql = """
            CREATE TABLE $TABLE_EVENTS (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_TRACK_ID TEXT NOT NULL,
                $COLUMN_TITLE TEXT NOT NULL,
                $COLUMN_ARTIST TEXT NOT NULL,
                $COLUMN_THUMBNAIL TEXT NOT NULL,
                $COLUMN_DURATION_MS INTEGER NOT NULL,
                $COLUMN_LISTENED_MS INTEGER NOT NULL,
                $COLUMN_TIMESTAMP INTEGER NOT NULL
            )
        """.trimIndent()
        db.execSQL(createTableSql)
        createIndexes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createIndexes(db)
        }
    }

    private fun createIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_events_timestamp ON $TABLE_EVENTS($COLUMN_TIMESTAMP)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_events_track_id ON $TABLE_EVENTS($COLUMN_TRACK_ID)")
    }

    fun insertEvent(event: ListeningEvent) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COLUMN_TRACK_ID, event.trackId)
            put(COLUMN_TITLE, event.trackTitle)
            put(COLUMN_ARTIST, event.artistName)
            put(COLUMN_THUMBNAIL, event.thumbnailUrl)
            put(COLUMN_DURATION_MS, event.durationMs)
            put(COLUMN_LISTENED_MS, event.listenedMs)
            put(COLUMN_TIMESTAMP, event.timestamp)
        }
        db.insert(TABLE_EVENTS, null, values)
    }

    fun getTotalListeningTimeMs(startTime: Long, endTime: Long): Long {
        val db = readableDatabase
        val sql = "SELECT SUM($COLUMN_LISTENED_MS) FROM $TABLE_EVENTS WHERE $COLUMN_TIMESTAMP BETWEEN ? AND ?"
        val cursor = db.rawQuery(sql, arrayOf(startTime.toString(), endTime.toString()))
        var total = 0L
        if (cursor.moveToFirst()) {
            total = cursor.getLong(0)
        }
        cursor.close()
        return total
    }

    fun getSongsListenedMoreThanTwice(startTime: Long, endTime: Long): List<TopTrackStat> {
        val db = readableDatabase
        val sql = """
            SELECT $COLUMN_TRACK_ID, $COLUMN_TITLE, $COLUMN_ARTIST, $COLUMN_THUMBNAIL, COUNT(*), SUM($COLUMN_LISTENED_MS)
            FROM $TABLE_EVENTS
            WHERE $COLUMN_TIMESTAMP BETWEEN ? AND ?
            GROUP BY $COLUMN_TRACK_ID
            HAVING COUNT(*) >= 2
            ORDER BY COUNT(*) DESC, SUM($COLUMN_LISTENED_MS) DESC
        """.trimIndent()

        val cursor = db.rawQuery(sql, arrayOf(startTime.toString(), endTime.toString()))
        val list = mutableListOf<TopTrackStat>()
        while (cursor.moveToNext()) {
            list.add(
                TopTrackStat(
                    trackId = cursor.getString(0),
                    title = cursor.getString(1),
                    artist = cursor.getString(2),
                    thumbnailUrl = cursor.getString(3),
                    playCount = cursor.getInt(4),
                    totalTimeMs = cursor.getLong(5)
                )
            )
        }
        cursor.close()
        return list
    }

    fun getTopArtists(startTime: Long, endTime: Long, limit: Int = 5): List<TopArtistStat> {
        val db = readableDatabase
        val sql = """
            SELECT $COLUMN_ARTIST, COUNT(*), SUM($COLUMN_LISTENED_MS)
            FROM $TABLE_EVENTS
            WHERE $COLUMN_TIMESTAMP BETWEEN ? AND ?
            GROUP BY $COLUMN_ARTIST
            ORDER BY COUNT(*) DESC, SUM($COLUMN_LISTENED_MS) DESC
            LIMIT ?
        """.trimIndent()

        val cursor = db.rawQuery(sql, arrayOf(startTime.toString(), endTime.toString(), limit.toString()))
        val list = mutableListOf<TopArtistStat>()
        while (cursor.moveToNext()) {
            list.add(
                TopArtistStat(
                    artistName = cursor.getString(0),
                    playCount = cursor.getInt(1),
                    totalTimeMs = cursor.getLong(2)
                )
            )
        }
        cursor.close()
        return list
    }

    /**
     * Calculates Speed Dial tracks using Exponential Time Decay Scoring: S = sum(1 * e^(-lambda * t))
     * Includes artist deduplication (max 2 tracks per primary artist for variety).
     */
    fun getExponentialDecaySpeedDialTracks(limit: Int = 26): List<Track> {
        val db = readableDatabase
        val now = System.currentTimeMillis()
        val lambda = 0.05 // Decay constant

        val cutoffTime = now - (60L * 24 * 60 * 60 * 1000L) // Last 60 days
        val sql = """
            SELECT $COLUMN_TRACK_ID, $COLUMN_TITLE, $COLUMN_ARTIST, $COLUMN_THUMBNAIL, $COLUMN_TIMESTAMP
            FROM $TABLE_EVENTS
            WHERE $COLUMN_TIMESTAMP >= ?
        """.trimIndent()

        val cursor = db.rawQuery(sql, arrayOf(cutoffTime.toString()))
        val scoreMap = mutableMapOf<String, Double>()
        val trackMap = mutableMapOf<String, Track>()

        while (cursor.moveToNext()) {
            val id = cursor.getString(0)
            val title = cursor.getString(1)
            val artist = cursor.getString(2)
            val thumb = cursor.getString(3)
            val timestamp = cursor.getLong(4)

            val daysAgo = (now - timestamp) / (1000.0 * 60.0 * 60.0 * 24.0)
            val eventScore = Math.exp(-lambda * daysAgo)

            scoreMap[id] = (scoreMap[id] ?: 0.0) + eventScore
            if (!trackMap.containsKey(id)) {
                trackMap[id] = Track(id = id, title = title, artist = artist, thumbnailUrl = thumb)
            }
        }
        cursor.close()

        val artistCountMap = mutableMapOf<String, Int>()
        val result = mutableListOf<Track>()

        val sortedTrackIds = scoreMap.entries.sortedByDescending { it.value }.map { it.key }
        for (id in sortedTrackIds) {
            val track = trackMap[id] ?: continue
            val primaryArtist = track.artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim()?.lowercase().orEmpty()
            val count = artistCountMap[primaryArtist] ?: 0
            if (count < 2) {
                result.add(track)
                artistCountMap[primaryArtist] = count + 1
            }
            if (result.size >= limit) break
        }
        return result
    }
}
