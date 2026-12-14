package com.deep.musicplayer.ui.lyrics

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.deep.musicplayer.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * LyricsShareCard - Apple Music & BitChord Style 9:16 Lyrics Image Card Generator
 * Renders stylized 1080x1920 image cards for sharing lyrics to Instagram, WhatsApp, etc.
 */
object LyricsShareCard {
    private const val TAG = "LyricsShareCard"
    private const val CARD_W = 1080
    private const val CARD_H = 1920

    suspend fun generateAndShareCard(
        context: Context,
        track: Track,
        lyricText: String
    ) = withContext(Dispatchers.IO) {
        try {
            val bitmap = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // 1. Fetch Album Artwork Bitmap
            val coverBitmap = fetchBitmap(context, track.thumbnailUrl)

            // 2. Draw Dark Gradient Backdrop
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val gradient = LinearGradient(
                0f, 0f, 0f, CARD_H.toFloat(),
                intArrayOf(
                    AndroidColor.parseColor("#1F1C2C"),
                    AndroidColor.parseColor("#0A0A0C")
                ),
                null,
                Shader.TileMode.CLAMP
            )
            paint.shader = gradient
            canvas.drawRect(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat(), paint)

            // 3. Draw Branding Logo & Mark
            paint.shader = null
            paint.color = AndroidColor.WHITE
            paint.textSize = 48f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText("🎵 LYRA MUSIC", 80f, 150f, paint)

            // 4. Draw Selected Lyric Text (Wrapped)
            paint.textSize = 64f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.LEFT

            val lines = wrapText(lyricText, paint, CARD_W - 160f)
            var y = 600f
            for (line in lines.take(8)) {
                canvas.drawText(line, 80f, y, paint)
                y += 90f
            }

            // 5. Draw Footer Song Details Card
            val footerY = CARD_H - 300f
            paint.color = AndroidColor.parseColor("#1C1C1E")
            val rect = RectF(60f, footerY, CARD_W - 60f, footerY + 180f)
            canvas.drawRoundRect(rect, 28f, 28f, paint)

            // Draw Album Art Thumbnail
            if (coverBitmap != null) {
                val thumbRect = RectF(80f, footerY + 20f, 80f + 140f, footerY + 160f)
                canvas.drawBitmap(coverBitmap, null, thumbRect, null)
            }

            // Draw Title & Artist Text
            paint.color = AndroidColor.WHITE
            paint.textSize = 44f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(ellipsize(track.title, paint, 600f), 250f, footerY + 80f, paint)

            paint.color = AndroidColor.parseColor("#99FFFFFF")
            paint.textSize = 34f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(ellipsize(track.artist, paint, 600f), 250f, footerY + 135f, paint)

            // 6. Save Bitmap to Cache and Share via Intent
            val cacheDir = File(context.cacheDir, "shared_lyrics")
            cacheDir.mkdirs()
            val file = File(cacheDir, "lyrics_card_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }

            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TEXT, "🎵 \"$lyricText\" — ${track.title} by ${track.artist}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            context.startActivity(Intent.createChooser(shareIntent, "Share Lyrics Story"))

        } catch (e: Exception) {
            Log.e(TAG, "Error generating lyrics share card: ${e.message}", e)
        }
    }

    private suspend fun fetchBitmap(context: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        return try {
            val loader = ImageLoader(context)
            val request = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .build()
            val result = loader.execute(request)
            if (result is SuccessResult) {
                (result.drawable as? BitmapDrawable)?.bitmap
            } else null
        } catch (e: Exception) {
            null
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var currentLine = ""

        for (word in words) {
            val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (paint.measureText(testLine) <= maxWidth) {
                currentLine = testLine
            } else {
                if (currentLine.isNotEmpty()) lines.add(currentLine)
                currentLine = word
            }
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)
        return lines
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var truncated = text
        while (truncated.isNotEmpty() && paint.measureText("$truncated…") > maxWidth) {
            truncated = truncated.dropLast(1)
        }
        return "$truncated…"
    }
}
