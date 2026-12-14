package com.deep.musicplayer.ui.player

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.deep.musicplayer.PlaybackService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi

data class PlayerState(
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val artworkUri: String = "",
    val duration: Long = 0L,
)

@OptIn(UnstableApi::class)
class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private var controller: MediaController? = null
    private var ticker: Job? = null

    init {
        try {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            val future = MediaController.Builder(app, token).buildAsync()
            future.addListener({
                try {
                    controller = future.get().also { c ->
                        c.addListener(object : Player.Listener {
                            override fun onIsPlayingChanged(isPlaying: Boolean) {
                                _state.update { it.copy(isPlaying = isPlaying) }
                                if (isPlaying) startTicker() else ticker?.cancel()
                            }
                            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                                syncMetadata(c)
                            }
                        })
                        syncMetadata(c)
                        if (c.isPlaying) startTicker()
                    }
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(app))
        } catch (_: Exception) {
        }
    }

    private fun syncMetadata(c: MediaController) {
        val m = c.mediaMetadata
        _state.update {
            it.copy(
                title = m.title?.toString().orEmpty(),
                artist = m.artist?.toString().orEmpty(),
                artworkUri = m.artworkUri?.toString().orEmpty(),
                duration = c.duration.coerceAtLeast(0L),
            )
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                _position.value = controller?.currentPosition ?: 0L
                delay(250)
            }
        }
    }

    fun togglePlay() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
    }

    override fun onCleared() {
        super.onCleared()
        ticker?.cancel()
        controller?.release()
    }
}
