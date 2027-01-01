package com.deep.musicplayer.ui.applemusic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale

@Composable
fun SizedHomeArtImage(
    url: Any?,
    contentDescription: String?,
    widthDp: Dp,
    heightDp: Dp = widthDp,
    allowRgb565: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val widthPx = remember(widthDp, density) { with(density) { widthDp.roundToPx().coerceAtLeast(1) } }
    val heightPx = remember(heightDp, density) { with(density) { heightDp.roundToPx().coerceAtLeast(1) } }

    val request = remember(context, url, widthPx, heightPx, allowRgb565) {
        ImageRequest.Builder(context)
            .data(url)
            .size(widthPx, heightPx)
            .scale(Scale.FILL)
            .precision(Precision.INEXACT)
            .allowRgb565(allowRgb565)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}
