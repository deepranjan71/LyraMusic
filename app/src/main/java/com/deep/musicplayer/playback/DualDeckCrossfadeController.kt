package com.deep.musicplayer.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class DualDeckCrossfadeController(
    private val scope: CoroutineScope,
    private val deckA: ExoPlayer,
    private val deckB: ExoPlayer,
    private val onActiveDeckChanged: (newActive: ExoPlayer) -> Unit,
) {
    var activeDeck: ExoPlayer = deckA
        private set
    private val standbyDeck: ExoPlayer
        get() = if (activeDeck === deckA) deckB else deckA

    private var fadeJob: Job? = null
    val isCrossfading: Boolean
        get() = fadeJob?.isActive == true

    fun crossfadeTo(
        nextItem: MediaItem,
        startPositionMs: Long = 0L,
        durationMs: Long,
        onFinished: () -> Unit = {},
    ) {
        if (durationMs < 500L) {
            activeDeck.setMediaItem(nextItem, startPositionMs)
            activeDeck.volume = 1f
            activeDeck.prepare()
            activeDeck.play()
            onFinished()
            return
        }

        val outgoing = activeDeck
        val incoming = standbyDeck

        fadeJob?.cancel()
        fadeJob = scope.launch {
            incoming.volume = 0f
            incoming.setMediaItem(nextItem, startPositionMs)
            incoming.prepare()

            var waited = 0L
            while (incoming.playbackState != Player.STATE_READY && waited < 4_000L) {
                delay(40L)
                waited += 40L
            }

            incoming.play()
            activeDeck = incoming
            onActiveDeckChanged(incoming)

            val steps = (durationMs / 40L).coerceAtLeast(10L).toInt()
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                val outVol = cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                val inVol = sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                outgoing.volume = outVol
                incoming.volume = inVol
                delay(40L)
            }

            incoming.volume = 1f
            outgoing.pause()
            outgoing.volume = 1f
            outgoing.clearMediaItems()
            onFinished()
        }
    }

    fun cancelFade() {
        fadeJob?.cancel()
        fadeJob = null
        activeDeck.volume = 1f
    }
}
