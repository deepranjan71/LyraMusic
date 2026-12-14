package com.deep.musicplayer.data.recap

import android.content.Context
import android.util.Log
import com.deep.musicplayer.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

data class RecapSummary(
    val periodName: String,
    val totalMinutesListened: Int,
    val totalSongsListened: Int,
    val topSongs: List<TopTrackStat>,
    val topArtists: List<TopArtistStat>,
    val repeatedSongs: List<TopTrackStat> = emptyList()
)

object RecapRepository {
    private const val TAG = "RecapRepository"
    private var dbHelper: RecapDatabaseHelper? = null

    fun init(context: Context) {
        if (dbHelper == null) {
            dbHelper = RecapDatabaseHelper(context.applicationContext)
        }
    }

    suspend fun getExponentialDecaySpeedDialTracks(limit: Int = 26): List<Track> = withContext(Dispatchers.IO) {
        val helper = dbHelper ?: return@withContext emptyList()
        try {
            helper.getExponentialDecaySpeedDialTracks(limit)
        } catch (e: Exception) {
            Log.w(TAG, "Error getting exponential decay speed dial tracks: ${e.message}")
            emptyList()
        }
    }

    suspend fun logTrackListening(
        track: Track,
        listenedMs: Long
    ) = withContext(Dispatchers.IO) {
        if (listenedMs < 5000L) return@withContext // Ignore skipped tracks under 5 seconds
        val helper = dbHelper ?: return@withContext

        try {
            val event = ListeningEvent(
                trackId = track.id,
                trackTitle = track.title,
                artistName = track.artist,
                thumbnailUrl = track.thumbnailUrl,
                durationMs = track.durationMs,
                listenedMs = listenedMs,
                timestamp = System.currentTimeMillis()
            )
            helper.insertEvent(event)
            Log.d(TAG, "Logged listening event for '${track.title}' ($listenedMs ms)")
        } catch (e: Exception) {
            Log.e(TAG, "Error logging listening event: ${e.message}")
        }
    }

    suspend fun getWeeklyRecap(): RecapSummary = withContext(Dispatchers.IO) {
        val helper = dbHelper ?: return@withContext emptySummary("Weekly Recap")

        val cal = Calendar.getInstance()
        val endTime = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -7)
        val startTime = cal.timeInMillis

        val totalMs = helper.getTotalListeningTimeMs(startTime, endTime)
        val repeated = helper.getSongsListenedMoreThanTwice(startTime, endTime)
        val topArtists = helper.getTopArtists(startTime, endTime, limit = 5)

        RecapSummary(
            periodName = "Weekly Recap",
            totalMinutesListened = (totalMs / 60000L).toInt(),
            totalSongsListened = repeated.sumOf { it.playCount },
            topSongs = repeated,
            topArtists = topArtists,
            repeatedSongs = repeated
        )
    }

    suspend fun getMonthlyRecap(): RecapSummary = withContext(Dispatchers.IO) {
        val helper = dbHelper ?: return@withContext emptySummary("Monthly Recap")

        val cal = Calendar.getInstance()
        val endTime = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -30)
        val startTime = cal.timeInMillis

        val totalMs = helper.getTotalListeningTimeMs(startTime, endTime)
        val repeated = helper.getSongsListenedMoreThanTwice(startTime, endTime)
        val topArtists = helper.getTopArtists(startTime, endTime, limit = 5)

        RecapSummary(
            periodName = "Monthly Recap",
            totalMinutesListened = (totalMs / 60000L).toInt(),
            totalSongsListened = repeated.sumOf { it.playCount },
            topSongs = repeated,
            topArtists = topArtists,
            repeatedSongs = repeated
        )
    }

    private fun emptySummary(title: String) = RecapSummary(
        periodName = title,
        totalMinutesListened = 0,
        totalSongsListened = 0,
        topSongs = emptyList(),
        topArtists = emptyList(),
        repeatedSongs = emptyList()
    )
}
