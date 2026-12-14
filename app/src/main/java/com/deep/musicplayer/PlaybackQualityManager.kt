package com.deep.musicplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object PlaybackQualityManager {
    var currentBitrateText by mutableStateOf("AAC")
}
