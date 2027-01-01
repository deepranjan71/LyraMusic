package com.deep.musicplayer

import androidx.annotation.Keep
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

@Keep
object SearchStateHolder {
    var searchQuery by mutableStateOf("")
    var richResult by mutableStateOf(RichSearchResult())
    var isLoading by mutableStateOf(false)
}
