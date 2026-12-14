package com.deep.musicplayer.ui.recap

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.deep.musicplayer.data.recap.RecapSummary
import java.io.File
import java.io.FileOutputStream

object RecapShareUtil {
    private const val TAG = "RecapShareUtil"

    fun shareRecapSummary(context: Context, summary: RecapSummary) {
        try {
            // Render Recap Image
            val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Background Gradient
            val bgPaint = Paint().apply {
                color = AndroidColor.parseColor("#0F0C20")
            }
            canvas.drawRect(0f, 0f, 1080f, 1920f, bgPaint)

            // Card Container
            val cardPaint = Paint().apply {
                color = AndroidColor.parseColor("#1E172E")
                isAntiAlias = true
            }
            canvas.drawRoundRect(80f, 200f, 1000f, 1720f, 40f, 40f, cardPaint)

            // Header Text
            val headerPaint = Paint().apply {
                color = AndroidColor.parseColor("#FA2D48")
                textSize = 64f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("LYRA MUSIC RECAP", 540f, 380f, headerPaint)

            val subHeaderPaint = Paint().apply {
                color = AndroidColor.WHITE
                textSize = 42f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(summary.periodName, 540f, 460f, subHeaderPaint)

            // Stats Numbers
            val numberPaint = Paint().apply {
                color = AndroidColor.parseColor("#FA2D48")
                textSize = 120f
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${summary.totalMinutesListened}", 360f, 720f, numberPaint)
            canvas.drawText("${summary.totalSongsListened}", 720f, 720f, numberPaint)

            val labelPaint = Paint().apply {
                color = AndroidColor.GRAY
                textSize = 36f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("MINUTES", 360f, 780f, labelPaint)
            canvas.drawText("SONGS", 720f, 780f, labelPaint)

            // Top Artist & Song
            val topArtist = summary.topArtists.firstOrNull()?.artistName ?: "Various Artists"
            val topSong = summary.topSongs.firstOrNull()?.title ?: "Various Songs"

            val bodyPaint = Paint().apply {
                color = AndroidColor.WHITE
                textSize = 44f
                isFakeBoldText = true
                textAlign = Paint.Align.LEFT
            }
            canvas.drawText("🏆 Top Artist: $topArtist", 140f, 1050f, bodyPaint)
            canvas.drawText("🎵 Top Song: $topSong", 140f, 1150f, bodyPaint)

            val footerPaint = Paint().apply {
                color = AndroidColor.GRAY
                textSize = 32f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Created with Lyra Music App", 540f, 1600f, footerPaint)

            // Save Bitmap to Cache Directory
            val imagesDir = File(context.cacheDir, "shared_images")
            imagesDir.mkdirs()
            val imageFile = File(imagesDir, "lyra_recap_share.png")
            val outputStream = FileOutputStream(imageFile)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
            outputStream.flush()
            outputStream.close()

            // Share Image URI
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.FileProvider",
                imageFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_TEXT, "Check out my ${summary.periodName} on Lyra Music! 🎵 #LyraRecap")
            }

            val chooser = Intent.createChooser(shareIntent, "Share My Recap")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)

            Log.d(TAG, "Successfully generated and shared Recap bitmap image!")
        } catch (e: Exception) {
            Log.e(TAG, "Error sharing recap image: ${e.message}", e)
        }
    }
}
