package com.deep.musicplayer.ui.components

import com.deep.musicplayer.AppleMusicSlider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

@Composable
fun WavySeekBar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFFFA233B),
    inactiveColor: Color = Color.White.copy(alpha = 0.2f)
) {
    AppleMusicSlider(
        currentValue = positionMs.toFloat(),
        totalValue = durationMs.coerceAtLeast(1L).toFloat(),
        onSeek = { onSeek(it.toLong()) },
        isPlaying = isPlaying,
        isWavy = true,
        activeColor = activeColor,
        inactiveColor = inactiveColor,
        modifier = modifier
    )
}
