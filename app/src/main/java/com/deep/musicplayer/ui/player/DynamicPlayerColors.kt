package com.deep.musicplayer.ui.player

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DynamicPlayerColors(
    val backdrop: Color = Color(0xFF1A1E24),
    val playButton: Color = Color(0xFF0E4A66),
    val onPlayButton: Color = Color.White,
    val content: Color = Color.White,
    val secondaryContent: Color = Color.White.copy(alpha = 0.72f),
    val chipContainer: Color = Color.Black.copy(alpha = 0.14f),
    val transportContainer: Color = Color.Black.copy(alpha = 0.12f),
    val topButton: Color = Color(0xFF1DA1C2).copy(alpha = 0.65f)
)

@Composable
fun rememberDynamicPlayerColors(
    context: Context,
    artworkUrl: String?
): DynamicPlayerColors {
    var colors by remember { mutableStateOf(DynamicPlayerColors()) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) return@LaunchedEffect
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val loader = ImageLoader(context)
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(160)
                    .allowHardware(false)
                    .build()
                val bitmap = ((loader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching null

                val palette = Palette.from(bitmap).maximumColorCount(16).generate()

                val baseInt = palette.mutedSwatch?.rgb
                    ?: palette.dominantSwatch?.rgb
                    ?: palette.darkMutedSwatch?.rgb
                    ?: 0xFF2B4250.toInt()

                val playInt = palette.darkVibrantSwatch?.rgb
                    ?: palette.darkMutedSwatch?.rgb
                    ?: ColorUtils.blendARGB(baseInt, android.graphics.Color.BLACK, 0.35f)

                val topBtnInt = palette.vibrantSwatch?.rgb
                    ?: palette.lightVibrantSwatch?.rgb
                    ?: baseInt

                val isLightBackdrop = ColorUtils.calculateLuminance(baseInt) > 0.28
                val contentColor = if (isLightBackdrop) Color(0xFF101418) else Color.White
                val chipBg = if (isLightBackdrop) Color.Black.copy(alpha = 0.11f) else Color.White.copy(alpha = 0.14f)
                val onPlay = if (ColorUtils.calculateLuminance(playInt) > 0.40) Color(0xFF101418) else Color.White

                DynamicPlayerColors(
                    backdrop = Color(baseInt),
                    playButton = Color(playInt),
                    onPlayButton = onPlay,
                    content = contentColor,
                    secondaryContent = contentColor.copy(alpha = 0.72f),
                    chipContainer = chipBg,
                    transportContainer = chipBg,
                    topButton = Color(topBtnInt).copy(alpha = 0.72f)
                )
            }.getOrNull()
        }
        if (extracted != null) colors = extracted
    }
    return colors
}
