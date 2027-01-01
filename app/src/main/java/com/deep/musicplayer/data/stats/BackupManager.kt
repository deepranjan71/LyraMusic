package com.deep.musicplayer.data.stats

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.Keep
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.Playlist
import com.deep.musicplayer.PlaylistManager
import com.deep.musicplayer.Track
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.io.OutputStreamWriter

@Keep
data class LyraBackupData(
    @SerializedName("version") val version: Int = 1,
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    @SerializedName("likedTracks") val likedTracks: List<Track> = emptyList(),
    @SerializedName("playlists") val playlists: List<Playlist> = emptyList()
)

/**
 * BackupManager - 1-Tap JSON Backup & Restore Engine
 * Exports and imports all user Liked Songs, Custom Playlists, and Library Data.
 */
object BackupManager {
    private const val TAG = "BackupManager"
    private val gson = Gson()

    fun suggestedBackupName(): String {
        return "Lyra_Music_Backup_${System.currentTimeMillis() / 1000}.json"
    }

    suspend fun exportToUri(context: Context, targetUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val backup = LyraBackupData(
                likedTracks = LikedSongsManager.likedTracks.value,
                playlists = PlaylistManager.playlists.value
            )
            val jsonStr = gson.toJson(backup)
            val outputStream = context.contentResolver.openOutputStream(targetUri) ?: return@withContext false
            outputStream.use { out ->
                OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                    writer.write(jsonStr)
                }
            }
            Log.d(TAG, "Exported backup with ${backup.likedTracks.size} liked songs and ${backup.playlists.size} playlists")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to export backup: ${e.message}", e)
            false
        }
    }

    suspend fun importFromUri(context: Context, sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonStr = context.contentResolver.openInputStream(sourceUri)?.use { inp ->
                InputStreamReader(inp, Charsets.UTF_8).use { reader ->
                    reader.readText()
                }
            } ?: return@withContext false

            val backup = gson.fromJson(jsonStr, LyraBackupData::class.java) ?: return@withContext false

            withContext(Dispatchers.Main) {
                // Restore Liked Songs
                for (trk in backup.likedTracks) {
                    if (!LikedSongsManager.isLiked(trk)) {
                        LikedSongsManager.toggleLike(trk)
                    }
                }

                // Restore Custom Playlists (skip exact title duplicates)
                val existingTitles = PlaylistManager.playlists.value
                    .map { it.title.trim().lowercase() }
                    .toHashSet()
                for (pl in backup.playlists) {
                    val key = pl.title.trim().lowercase()
                    if (pl.title.isNotBlank() && pl.tracks.isNotEmpty() && existingTitles.add(key)) {
                        PlaylistManager.createPlaylistWithTracks(pl.title, pl.tracks)
                    }
                }
            }

            Log.d(TAG, "Restored backup with ${backup.likedTracks.size} liked tracks and ${backup.playlists.size} playlists")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import backup: ${e.message}", e)
            false
        }
    }
}
