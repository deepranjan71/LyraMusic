# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\CrossfadeController.kt =====
package com.deep.musicplayer.automix

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.TransitionFilters
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * CrossfadeController - Dual-Deck Audio Mixing & Equal-Power Crossfading Engine
 */
@OptIn(UnstableApi::class)
class CrossfadeController(
    private val playerA: ExoPlayer,
    private val playerB: ExoPlayer,
    private val onTrackSwapped: (Track) -> Unit,
    private val onTransitionFinished: () -> Unit = {},
    private val onIncomingFailure: (Track, PlaybackException) -> Unit = { _, _ -> },
    private val onSeekToNext: () -> Unit = {},
    private val onSeekToPrevious: () -> Unit = {},
    // fraction of fade progress at which to perform the deck handoff. 0.0..1.0
    private val handoffFraction: Float = SettingsManager.handoffFraction,
    // timeout in milliseconds to force fade start if incoming deck never becomes playWhenReady
    private val fallbackFadeTimeoutMs: Long = SettingsManager.fallbackFadeTimeoutMs.toLong()
) {
    private companion object {
        private const val TAG = "CrossfadeController"
        private const val FADE_TICK_MS = 25L
        private const val MAX_INCOMING_WAIT_MS = 10_000L
    }

    var activePlayer: ExoPlayer = playerA
        private set

    var idlePlayer: ExoPlayer = playerB
        private set

    private val listeners = CopyOnWriteArraySet<Player.Listener>()

    val forwardingPlayer = object : ForwardingPlayer(playerA) {
        override fun getWrappedPlayer(): Player = activePlayer

        override fun addListener(listener: Player.Listener) {
            listeners.add(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            listeners.remove(listener)
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return command == COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM ||
                   command == COMMAND_SEEK_TO_MEDIA_ITEM ||
                   command == COMMAND_SEEK_BACK ||
                   command == COMMAND_SEEK_FORWARD ||
                   command == COMMAND_SEEK_TO_NEXT ||
                   command == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
                   command == COMMAND_SEEK_TO_PREVIOUS ||
                   command == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ||
                   command == COMMAND_PLAY_PAUSE ||
                   activePlayer.isCommandAvailable(command)
        }

        override fun getAvailableCommands(): Player.Commands {
            return activePlayer.availableCommands.buildUpon()
                .add(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_MEDIA_ITEM)
                .add(COMMAND_SEEK_BACK)
                .add(COMMAND_SEEK_FORWARD)
                .add(COMMAND_PLAY_PAUSE)
                .add(COMMAND_SEEK_TO_NEXT)
                .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_PREVIOUS)
                .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build()
        }

        override fun seekTo(positionMs: Long) {
            cancelTransitionNow()
            activePlayer.seekTo(positionMs)
        }

        override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
            cancelTransitionNow()
            activePlayer.seekTo(mediaItemIndex, positionMs)
        }

        override fun seekBack() {
            cancelTransitionNow()
            activePlayer.seekBack()
        }

        override fun seekForward() {
            cancelTransitionNow()
            activePlayer.seekForward()
        }

        override fun seekToNext() {
            cancelTransitionNow()
            onSeekToNext()
        }

        override fun seekToNextMediaItem() {
            cancelTransitionNow()
            onSeekToNext()
        }

        override fun seekToPrevious() {
            cancelTransitionNow()
            onSeekToPrevious()
        }

        override fun seekToPreviousMediaItem() {
            cancelTransitionNow()
            onSeekToPrevious()
        }

        override fun play() {
            activePlayer.play()
        }

        override fun pause() {
            if (isTransitioning) {
                cancelTransitionNow()
                idlePlayer.stop()
            } else {
                idlePlayer.pause()
            }
            activePlayer.pause()
        }

        override fun prepare() {
            activePlayer.prepare()
        }

        override fun stop() {
            cancelTransitionNow()
            activePlayer.stop()
            idlePlayer.stop()
        }

        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
            activePlayer.playbackParameters = playbackParameters
        }

        override fun setVolume(volume: Float) {
            activePlayer.volume = volume
        }

        override fun getVolume(): Float = activePlayer.volume

        override fun getCurrentPosition(): Long = activePlayer.currentPosition

        override fun getDuration(): Long = activePlayer.duration

        override fun getBufferedPosition(): Long = activePlayer.bufferedPosition

        override fun isPlaying(): Boolean = activePlayer.isPlaying

        override fun getPlaybackState(): Int = activePlayer.playbackState

        override fun getCurrentMediaItem(): MediaItem? = activePlayer.currentMediaItem

        override fun getMediaMetadata(): MediaMetadata = activePlayer.mediaMetadata

        // ---- FIX: ForwardingPlayer sends every method you do NOT override to the
        // player given to its constructor (deck A), no matter what getWrappedPlayer()
        // returns. After the first deck swap the audible deck is B, so these calls
        // were landing on the idle deck and the old song kept playing.
        override fun setMediaItem(mediaItem: MediaItem) {
            cancelTransitionNow()
            idlePlayer.stop()
            activePlayer.setMediaItem(mediaItem)
        }

        override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
            cancelTransitionNow()
            idlePlayer.stop()
            activePlayer.setMediaItem(mediaItem, startPositionMs)
        }

        override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
            cancelTransitionNow()
            idlePlayer.stop()
            activePlayer.setMediaItem(mediaItem, resetPosition)
        }

        override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
            cancelTransitionNow()
            idlePlayer.stop()
            activePlayer.setMediaItems(mediaItems)
        }

        override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
            cancelTransitionNow()
            idlePlayer.stop()
            activePlayer.setMediaItems(mediaItems, resetPosition)
        }

        override fun setPlayWhenReady(playWhenReady: Boolean) {
            activePlayer.playWhenReady = playWhenReady
        }

        override fun getPlayWhenReady(): Boolean = activePlayer.playWhenReady

        override fun setRepeatMode(repeatMode: Int) {
            activePlayer.repeatMode = repeatMode
        }

        override fun getRepeatMode(): Int = activePlayer.repeatMode

        override fun getPlaybackParameters(): PlaybackParameters = activePlayer.playbackParameters

        override fun getPlayerError(): PlaybackException? = activePlayer.playerError

        override fun getCurrentTimeline(): Timeline = activePlayer.currentTimeline

        override fun getMediaItemCount(): Int = activePlayer.mediaItemCount

        override fun getCurrentMediaItemIndex(): Int = activePlayer.currentMediaItemIndex

        override fun getPlaybackSuppressionReason(): Int = activePlayer.playbackSuppressionReason
    }

    // FIX: the fade was driven by an Android animator, which follows screen vsync and
    // the system "animator duration scale". With the screen off, or battery saver on,
    // it stalls or finishes instantly, so songs switched with no blend at all.
    // A Handler ticker based on elapsedRealtime depends on neither.
    private var fadeTicker: Runnable? = null

    private fun cancelFadeTicker() {
        fadeTicker?.let { mainHandler.removeCallbacks(it) }
        fadeTicker = null
        // Always leave both decks with a flat (unfiltered) signal.
        TransitionFilters.setCutoff(playerA, 0f)
        TransitionFilters.setCutoff(playerB, 0f)
    }

    private fun smoothStep(edge0: Double, edge1: Double, x: Double): Double {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }

    private fun startFade(
        generation: Long,
        fadeMs: Long,
        curve: (Double) -> Double,
        nextTrack: Track,
        incPlayer: ExoPlayer,
        outPlayer: ExoPlayer,
        planRate: Float
    ) {
        cancelFadeTicker()
        val startedAt = SystemClock.elapsedRealtime()
        // If we had to wait for the incoming deck, never let the fade run past the
        // end of the outgoing song (that was the audible "pop" / hard cut).
        val outDuration = outPlayer.duration
        val outRemaining = if (outDuration != C.TIME_UNSET && outDuration > 0L) {
            outDuration - outPlayer.currentPosition
        } else {
            Long.MAX_VALUE
        }
        val effectiveFadeMs = if (outRemaining == Long.MAX_VALUE) {
            fadeMs
        } else {
            minOf(fadeMs, (outRemaining - 300L).coerceAtLeast(800L))
        }
        val ticker = object : Runnable {
            override fun run() {
                if (generation != transitionGeneration || fadeTicker !== this) return
                val t = ((SystemClock.elapsedRealtime() - startedAt).toDouble() / effectiveFadeMs.toDouble())
                    .coerceIn(0.0, 1.0)
                val u = curve(t)
                outPlayer.volume = cos(u * PI / 2.0).toFloat()
                incPlayer.volume = sin(u * PI / 2.0).toFloat()

                // DJ "bass swap": Logarithmic 24 dB/oct HPF sweep.
                // Outgoing track HPF rises from 20 Hz to 320 Hz (stripping its bass).
                // Incoming track HPF falls from 320 Hz to 20 Hz (restoring its bass).
                val swap = smoothStep(0.40, 0.60, t)
                val hpfOut = (20.0 * Math.pow(16.0, swap)).toFloat()
                val hpfIn = (320.0 / Math.pow(16.0, swap)).toFloat()
                TransitionFilters.setCutoff(outPlayer, hpfOut)
                TransitionFilters.setCutoff(incPlayer, hpfIn)
                if (!hasHandedOff && t >= handoffFraction.toDouble()) {
                    handoffTransition(generation, nextTrack, incPlayer, outPlayer)
                }
                if (t >= 1.0) {
                    fadeTicker = null
                    finishTransition(generation, nextTrack, incPlayer, outPlayer, planRate)
                } else {
                    mainHandler.postDelayed(this, FADE_TICK_MS)
                }
            }
        }
        fadeTicker = ticker
        mainHandler.post(ticker)
    }

    private var transitionListener: Player.Listener? = null
    private var outgoingTransitionListener: Player.Listener? = null
    private var transitionOutgoing: ExoPlayer? = null
    private var transitionIncoming: ExoPlayer? = null
    // Runnable used to force the fade to begin if the incoming deck doesn't
    // become play-ready within a short timeout (audio focus suppression or
    // other transient conditions can prevent playWhenReady from being true).
    private var fallbackFadeStartRunnable: Runnable? = null
    private var hasHandedOff = false
    private var transitionGeneration = 0L
    var isTransitioning: Boolean = false
        private set

    private val mainHandler = Handler(Looper.getMainLooper())

    private fun bridgeListener(deck: Player) = object : Player.Listener {
        private fun active(block: Player.Listener.() -> Unit) {
            if (deck === activePlayer) listeners.forEach { it.block() }
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (deck === activePlayer && player === deck) {
                listeners.forEach { it.onEvents(forwardingPlayer, events) }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (deck === activePlayer) {
                listeners.forEach { it.onIsPlayingChanged(isPlaying) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (deck === activePlayer) {
                listeners.forEach { it.onPlaybackStateChanged(playbackState) }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (deck === activePlayer) {
                listeners.forEach { it.onMediaItemTransition(mediaItem, reason) }
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            if (deck === activePlayer) {
                listeners.forEach { it.onMediaMetadataChanged(mediaMetadata) }
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (deck === activePlayer) {
                listeners.forEach { it.onPositionDiscontinuity(oldPosition, newPosition, reason) }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
            active { onPlayWhenReadyChanged(playWhenReady, reason) }
        override fun onPlaybackSuppressionReasonChanged(reason: Int) =
            active { onPlaybackSuppressionReasonChanged(reason) }
        override fun onTimelineChanged(timeline: Timeline, reason: Int) =
            active { onTimelineChanged(timeline, reason) }
        override fun onAvailableCommandsChanged(commands: Player.Commands) =
            active { onAvailableCommandsChanged(commands) }
        override fun onRepeatModeChanged(repeatMode: Int) =
            active { onRepeatModeChanged(repeatMode) }
        override fun onShuffleModeEnabledChanged(enabled: Boolean) =
            active { onShuffleModeEnabledChanged(enabled) }
        override fun onPlayerError(error: PlaybackException) =
            active { onPlayerError(error) }
        override fun onPlayerErrorChanged(error: PlaybackException?) =
            active { onPlayerErrorChanged(error) }
        override fun onPlaybackParametersChanged(params: PlaybackParameters) =
            active { onPlaybackParametersChanged(params) }
    }

    init {
        playerA.addListener(bridgeListener(playerA))
        playerB.addListener(bridgeListener(playerB))
    }

    fun notifyDeckSwapped() {
        val p = activePlayer
        val item = p.currentMediaItem
        val metadata = item?.mediaMetadata
        listeners.forEach { listener ->
            listener.onMediaItemTransition(item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            if (metadata != null) {
                listener.onMediaMetadataChanged(metadata)
            }
            listener.onIsPlayingChanged(p.isPlaying)
            listener.onPlaybackStateChanged(p.playbackState)
            listener.onPlayWhenReadyChanged(p.playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
            listener.onPlaybackSuppressionReasonChanged(p.playbackSuppressionReason)
            listener.onTimelineChanged(p.currentTimeline, Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
            listener.onAvailableCommandsChanged(p.availableCommands)
        }
    }

    fun activatePreparedTrack(track: Track): Boolean {
        val activate = {
            if (isTransitioning) {
                false
            } else {
                val incoming = idlePlayer
                if (incoming.currentMediaItem?.mediaId != track.id ||
                    incoming.playbackState == Player.STATE_IDLE ||
                    incoming.playbackState == Player.STATE_ENDED
                ) {
                    false
                } else {
                    val outgoing = activePlayer
                    activePlayer = incoming
                    idlePlayer = outgoing
                    incoming.volume = 1f
                    incoming.playbackParameters = PlaybackParameters(1f, 1f)
                    incoming.seekTo(0L)
                    incoming.play()
                    onTrackSwapped(track)
                    outgoing.stop()
                    outgoing.volume = 1f
                    notifyDeckSwapped()
                    true
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) return activate()
        mainHandler.post { activate() }
        return true
    }

    fun cancelTransition() {
        runOnMain(::cancelTransitionNow)
    }

    fun prepareIncoming(
        nextMediaItem: MediaItem,
        plan: TransitionPlan,
        fadeCurve: FadeCurve = FadeCurve.EASE_IN_OUT,
        cueMs: Long = (plan.incomingCueTime * 1000.0).toLong().coerceAtLeast(0L)
    ) {
        mainHandler.post {
            if (isTransitioning) return@post
            val incoming = idlePlayer
            if (incoming.currentMediaItem?.mediaId == nextMediaItem.mediaId &&
                incoming.playbackState != Player.STATE_IDLE &&
                incoming.playbackState != Player.STATE_ENDED
            ) {
                return@post
            }

            try {
                incoming.volume = 0f
                incoming.playbackParameters = PlaybackParameters(
                    plan.incomingPlaybackRate.toFloat().coerceIn(0.92f, 1.08f),
                    1.0f
                )
                incoming.setMediaItem(nextMediaItem, cueMs)
                incoming.seekTo(cueMs)
                incoming.prepare()
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not prebuffer incoming deck for '${nextMediaItem.mediaId}'", error)
            }
        }
    }

    fun startTransition(
        nextTrack: Track,
        nextMediaItem: MediaItem,
        plan: TransitionPlan,
        trackDurationMs: Long,
        fadeCurve: FadeCurve = FadeCurve.EASE_IN_OUT,
        cueMs: Long = (plan.incomingCueTime * 1000.0).toLong().coerceAtLeast(0L)
    ) {
        mainHandler.post {
            cancelTransitionNow()
            val generation = ++transitionGeneration
            Log.i(TAG, "startTransition: next='${nextTrack.title}' fade=${plan.fadeSeconds}s gen=$generation")
            isTransitioning = true
            val outPlayer = activePlayer
            val incPlayer = idlePlayer
            transitionOutgoing = outPlayer
            transitionIncoming = incPlayer
            hasHandedOff = false
            incPlayer.volume = 0f
            val maxFadeAllowed = (trackDurationMs / 2).coerceAtLeast(1000L)
            val fadeMs = (plan.fadeSeconds * 1000.0).toLong().coerceIn(1000L, maxFadeAllowed)
            val planRate = plan.incomingPlaybackRate.toFloat().coerceIn(0.92f, 1.08f)

            fun beginFadeWhenReady() {
                if (generation != transitionGeneration ||
                    !isTransitioning ||
                    incPlayer.playbackState != Player.STATE_READY ||
                    fadeTicker != null
                ) {
                    return
                }
                Log.d(TAG, "beginFadeWhenReady: generation=$generation readyState=${incPlayer.playbackState} playWhenReady=${incPlayer.playWhenReady}")

                if (outPlayer.playbackState == Player.STATE_ENDED) {
                    incPlayer.volume = 1f
                    finishTransition(generation, nextTrack, incPlayer, outPlayer, planRate)
                    return
                }

                val curve: (Double) -> Double =
                    if (fadeCurve == FadeCurve.EASE_IN_OUT) ::easeInOut else { t: Double -> t }
                startFade(generation, fadeMs, curve, nextTrack, incPlayer, outPlayer, planRate)
                // Cancel any fallback runner since the fade has begun.
                fallbackFadeStartRunnable?.let { r ->
                    mainHandler.removeCallbacks(r)
                    fallbackFadeStartRunnable = null
                }
            }

            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) beginFadeWhenReady()
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (playWhenReady) beginFadeWhenReady()
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (generation != transitionGeneration) return
                    Log.w(TAG, "Incoming deck failed to prepare for '${nextTrack.title}'", error)
                    cancelTransitionNow()
                    onIncomingFailure(nextTrack, error)
                }
            }
            transitionListener = listener
            incPlayer.addListener(listener)
            val outgoingListener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (generation != transitionGeneration ||
                        playbackState != Player.STATE_ENDED ||
                        !isTransitioning
                    ) {
                        return
                    }
                    if (incPlayer.playbackState == Player.STATE_READY) {
                        incPlayer.volume = 1f
                        finishTransition(generation, nextTrack, incPlayer, outPlayer, planRate)
                    }
                }
            }
            outgoingTransitionListener = outgoingListener
            outPlayer.addListener(outgoingListener)

            try {
                incPlayer.playbackParameters = PlaybackParameters(
                    plan.incomingPlaybackRate.toFloat().coerceIn(0.92f, 1.08f),
                    1.0f
                )
                val incomingAlreadyPrepared =
                    incPlayer.currentMediaItem?.mediaId == nextMediaItem.mediaId &&
                        incPlayer.playbackState != Player.STATE_IDLE &&
                        incPlayer.playbackState != Player.STATE_ENDED
                if (!incomingAlreadyPrepared) {
                    incPlayer.setMediaItem(nextMediaItem, cueMs)
                    incPlayer.prepare()
                }
                incPlayer.seekTo(cueMs)
                incPlayer.play()
                beginFadeWhenReady()

                // If the incoming deck doesn't become play-ready in a short
                // window (e.g. playWhenReady suppressed by audio focus), force
                // a fade start after a timeout so the controller doesn't get
                // stuck in a transitioning state with no animator.
                val fallback = object : Runnable {
                    private var waitedMs = 0L
                    override fun run() {
                        if (generation != transitionGeneration) return
                        if (fadeTicker != null) return
                        if (!isTransitioning) return

                        // FIX: previously the fade was forced after ~0.8 s even if the next
                        // song was still buffering, so it faded "in" silence and then cut.
                        // Keep the current song playing and wait (up to 10 s) while it
                        // still has time left; the fade is shortened to fit afterwards.
                        val outDuration = outPlayer.duration
                        val outRemainingMs = if (outDuration != C.TIME_UNSET && outDuration > 0L) {
                            outDuration - outPlayer.currentPosition
                        } else {
                            Long.MAX_VALUE
                        }
                        if (incPlayer.playbackState != Player.STATE_READY &&
                            outRemainingMs > 3000L &&
                            waitedMs < MAX_INCOMING_WAIT_MS
                        ) {
                            waitedMs += 1000L
                            mainHandler.postDelayed(this, 1000L)
                            return
                        }
                        Log.w(TAG, "Fallback fade starter triggered for generation=$generation (incoming ready? ${incPlayer.playbackState == Player.STATE_READY})")
                        val curveF: (Double) -> Double =
                            if (fadeCurve == FadeCurve.EASE_IN_OUT) ::easeInOut else { t: Double -> t }
                        startFade(generation, fadeMs, curveF, nextTrack, incPlayer, outPlayer, planRate)
                    }
                }
                fallbackFadeStartRunnable = fallback
                mainHandler.postDelayed(fallback, fallbackFadeTimeoutMs)
            } catch (error: RuntimeException) {
                Log.w(TAG, "Could not prepare incoming deck for '${nextTrack.title}'", error)
                cancelTransitionNow()
            }
        }
    }

    private fun finishTransition(
        generation: Long,
        nextTrack: Track,
        incomingPlayer: ExoPlayer,
        outgoingPlayer: ExoPlayer,
        planRate: Float
    ) {
        if (generation != transitionGeneration) return
        Log.i(TAG, "finishTransition: generation=$generation next='${nextTrack.title}'")
        if (!hasHandedOff) {
            handoffTransition(generation, nextTrack, incomingPlayer, outgoingPlayer)
        }
        transitionGeneration++
        cancelFadeTicker()
        transitionListener?.let(incomingPlayer::removeListener)
        transitionListener = null
        transitionOutgoing?.let { outgoing ->
            outgoingTransitionListener?.let(outgoing::removeListener)
        }
        outgoingTransitionListener = null
        incomingPlayer.volume = 1f
        outgoingPlayer.stop()
        outgoingPlayer.volume = 1f

        // Smoothly release any beat‑match tempo retune back to the track's
        // natural rate so the mix lands without a sudden audible pitch jump.
        smoothRetuneTo(incomingPlayer, planRate, target = 1f)

        isTransitioning = false
        transitionOutgoing = null
        transitionIncoming = null
        hasHandedOff = false
        onTransitionFinished()
        Log.i(TAG, "Equal-power crossfade completed. Active deck is '${nextTrack.title}'.")
    }

    private fun handoffTransition(
        generation: Long,
        nextTrack: Track,
        incomingPlayer: ExoPlayer,
        outgoingPlayer: ExoPlayer
    ) {
        if (generation != transitionGeneration || hasHandedOff) return
        Log.d(TAG, "handoffTransition: generation=$generation next='${nextTrack.title}' handoffFraction=$handoffFraction")
        hasHandedOff = true
        val oldPosition = positionInfo(outgoingPlayer)
        activePlayer = incomingPlayer
        idlePlayer = outgoingPlayer
        onTrackSwapped(nextTrack)
        val newPosition = positionInfo(incomingPlayer)
        notifyDeckSwapped()
        listeners.forEach {
            it.onPositionDiscontinuity(
                oldPosition,
                newPosition,
                Player.DISCONTINUITY_REASON_AUTO_TRANSITION
            )
        }
    }

    private fun positionInfo(player: Player): Player.PositionInfo {
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        return Player.PositionInfo(
            null,
            player.currentMediaItemIndex.coerceAtLeast(0),
            player.currentMediaItem,
            null,
            player.currentPeriodIndex.coerceAtLeast(0),
            positionMs,
            positionMs,
            C.INDEX_UNSET,
            C.INDEX_UNSET
        )
    }

    private var retuneRunnable: Runnable? = null

    private fun cancelTransitionNow() {
        transitionGeneration++
        retuneRunnable?.let { mainHandler.removeCallbacks(it) }
        retuneRunnable = null
        // Remove any scheduled fallback fade starter to avoid orphaned runnables
        fallbackFadeStartRunnable?.let { r -> mainHandler.removeCallbacks(r) }
        fallbackFadeStartRunnable = null
        transitionIncoming?.let { incoming ->
            transitionListener?.let(incoming::removeListener)
        }
        transitionOutgoing?.let { outgoing ->
            outgoingTransitionListener?.let(outgoing::removeListener)
        }
        outgoingTransitionListener = null
        transitionListener = null
        cancelFadeTicker()
        if (isTransitioning) {
            val outgoing = transitionOutgoing
            val incoming = transitionIncoming
            if (hasHandedOff) {
                outgoing?.stop()
                incoming?.volume = 1f
                incoming?.playbackParameters = PlaybackParameters(1f, 1f)
            } else {
                incoming?.stop()
                incoming?.playbackParameters = PlaybackParameters(1f, 1f)
                incoming?.volume = 1f
                outgoing?.playbackParameters = PlaybackParameters(1f, 1f)
            }
            outgoing?.volume = 1f
            isTransitioning = false
        }
        transitionOutgoing = null
        transitionIncoming = null
        hasHandedOff = false
    }

    /**
     * Ramp the player's playback speed from [fromRate] to [target] over a short
     * window so the post‑crossfade tempo release doesn't sound like a pitch tap.
     */
    private fun smoothRetuneTo(
        player: ExoPlayer,
        fromRate: Float,
        target: Float,
        durationMs: Long = 300L
    ) {
        retuneRunnable?.let { mainHandler.removeCallbacks(it) }
        retuneRunnable = null

        if (abs(fromRate - target) < 1e-4) {
            player.playbackParameters = PlaybackParameters(target, 1f)
            return
        }
        val expectedGeneration = transitionGeneration
        val start = SystemClock.uptimeMillis()
        val runnable = object : Runnable {
            override fun run() {
                if (expectedGeneration != transitionGeneration || retuneRunnable !== this) return
                val elapsed = SystemClock.uptimeMillis() - start
                val t = (elapsed.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0)
                val rate = fromRate + (target - fromRate) * easeInOut(t)
                player.playbackParameters = PlaybackParameters(rate.toFloat(), 1f)
                if (t < 1.0) {
                    mainHandler.postDelayed(this, 16L)
                } else {
                    retuneRunnable = null
                    player.playbackParameters = PlaybackParameters(target, 1f)
                }
            }
        }
        retuneRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\CrossfadeController.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\DjLyricLinkPlanner.kt =====
package com.deep.musicplayer.automix

import com.deep.musicplayer.LrcLine
import com.deep.musicplayer.lyrics.SyllableLyricLine
import kotlin.math.abs

/**
 * DJ Wordplay Lyric Mix Planner
 *
 * Replaces the naive exact-word lyric matching with a proper DJ-style wordplay transition system:
 *
 * 1. **DJ transition word dictionary** — curated words that make strong pivot points
 *    (energy/build/peak/wind-down categories) so the handoff lands on a word that
 *    feels intentional, not random.
 * 2. **Phrase (n-gram) matching** — 2-3 word sequences are matched as units, making the
 *    pivot more distinctive and the handoff more natural.
 * 3. **Phonetic / rhyme similarity** — words that *sound* alike (same ending consonant
 *    cluster, similar vowel pattern) can pivot even when not identical.
 * 4. **Energy-aware pivot selection** — integrates [TrackAnalysis.vocalProbability] and
 *    energy curve so transitions happen at matching energy levels (peak → peak,
 *    build → build, wind-down → wind-down).
 * 5. **Full musical context** — BPM, key, energy, and vocal overlap all feed the final
 *    score, so a lyrically perfect pivot on a key clash is deprioritized.
 *
 * Output: a ranked list of [DjLyricLink] candidates per (outgoing, incoming) pair,
 * which [LyricMixBuilder] can feed to Gemini for final ranking.
 */

object DjLyricLinkPlanner {

    // ------------------------------------------------------------------
    // Configuration
    // ------------------------------------------------------------------

    private const val MIN_WORD_LEN = 3
    private const val OUTGOING_WINDOW_MS = 30_000L   // last 30 s of song A are pivot candidates
    private const val MIN_INCOMING_START_MS = 8_000L  // don't pivot into the first 8 s of B
    private const val BEAT_SNAP_MS = 250L
    private const val MIN_LINK_SCORE = 1.0            // below this, no link
    private const val MIN_FINAL_SCORE = 1.6           // strong enough to use as a DJ pivot

    private const val MAX_PHRASE_LEN = 3              // match up to 3-word phrases
    private const val PHRASE_BONUS = 0.5              // bonus per extra word in a matched phrase
    private const val RHYME_SIMILARITY_THRESHOLD = 0.72

    // How much of the final score comes from musical context vs lyric match.
    private const val CONTEXT_WEIGHT = 0.35
    private const val LYRIC_WEIGHT = 0.65

    // ------------------------------------------------------------------
    // DJ transition word dictionary
    //
    // Words that work well as transition pivots because they carry momentum,
    // emotion, or a clear "handoff" feeling. Categorised by the energy they
    // imply so we can match peak→peak, build→build, etc.
    // ------------------------------------------------------------------

    private val DJ_ENERGY_WORDS = setOf(
        // Peak / high energy
        "fire", "burn", "blaze", "flame", "inferno", "explode", "blast", "boom", "bang",
        "crash", "smash", "break", "shake", "rumble", "roar", "thunder", "lightning",
        "storm", "erupt", "ignite", "spark", "flash", "flare", "glow", "shine", "burst",
        "pump", "thump", "pulse", "beat", "drop", "bass", "drum", "rock", "roll",
        "move", "dance", "groove", "flow", "ride", "wave", "vibe", "kick", "hit",
        "strike", "slam", "clap", "snap", "tap", "pop", "snap", "crack",
        // Build-up / momentum
        "come", "go", "rise", "higher", "faster", "stronger", "rush", "rush",
        "push", "pull", "lift", "climb", "ascend", "soar", "fly", "leap", "jump",
        "run", "sprint", "race", "chase", "hunt", "seek", "find", "win", "conquer",
        "own", "rule", "reign", "dominate", "command", "lead", "guide", "show",
        "reveal", "uncover", "open", "unlock", "break", "through", "past", "beyond",
        // Emotional / connective
        "love", "heart", "soul", "baby", "darling", "honey", "sweet", "dear",
        "forever", "always", "never", "tonight", "now", "today", "tomorrow",
        "dream", "wish", "hope", "pray", "believe", "trust", "feel", "touch",
        "hold", "close", "near", "together", "alone", "free", "wild", "crazy",
        "alive", "live", "breathe", "wake", "sleep", "dream", "night", "day",
        "light", "dark", "shadow", "sun", "moon", "star", "sky", "ocean", "river",
        "fire", "ice", "cold", "hot", "warm", "cool", "fresh", "new", "old",
        "young", "life", "death", "birth", "end", "start", "begin", "finish",
        "stop", "wait", "listen", "hear", "see", "look", "watch", "say", "tell",
        "speak", "talk", "call", "shout", "scream", "whisper", "sing", "play"
    )

    // Words that are weak pivots — too generic, match everywhere.
    private val STOP_WORDS = setOf(
        "the", "and", "you", "your", "for", "but", "are", "was", "with", "that",
        "this", "not", "got", "oh", "uh", "like", "just", "ooh", "ohh", "hey",
        "a", "an", "in", "on", "at", "to", "of", "is", "it", "be", "as", "by",
        "or", "if", "me", "my", "we", "us", "our", "they", "them", "their", "he",
        "she", "him", "her", "his", "i", "am", "do", "does", "did", "will", "can",
        "could", "would", "should", "may", "might", "must", "shall", "been",
        "being", "have", "has", "had", "having", "from", "into", "onto", "upon",
        "over", "under", "above", "below", "between", "among", "within", "without",
        "against", "during", "before", "after", "since", "until", "while", "once",
        "twice", "again", "also", "even", "still", "just", "only", "very", "too",
        "quite", "rather", "pretty", "fairly", "somewhat", "almost", "nearly",
        "surely", "certainly", "probably", "possibly", "maybe", "perhaps",
        "indeed", "certainly", "obviously", "clearly", "surely", "definitely",
        "absolutely", "completely", "totally", "fully", "entirely", "wholly",
        "purely", "simply", "merely", "just", "only", "alone", "solely"
    )

    // ------------------------------------------------------------------
    // Data types
    // ------------------------------------------------------------------

    /** One sung word with an (approximate) time range in the song. */
    data class DjLyricWord(
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val isLineStart: Boolean,
        val isLineEnd: Boolean,
        val energyLevel: Double = 0.5   // 0..1, estimated from local energy curve if available
    )

    /** A matched pivot between outgoing song A and incoming song B. */
    data class DjLyricLink(
        val phrase: String,               // the matched word or phrase
        val outgoingStartMs: Long,        // where A sings it
        val incomingStartMs: Long,        // where B sings it
        val outgoingWords: List<DjLyricWord>,
        val incomingWords: List<DjLyricWord>,
        val lyricScore: Double,           // 0..1 pure lyric/phonetic/phrase match quality
        val contextScore: Double,         // 0..1 musical context (BPM, key, energy, vocal)
        val djWordBonus: Double,          // bonus if the phrase contains a DJ transition word
        val totalScore: Double            // combined score for ranking
    )

    /** What the player needs: when to start the fade on A, where to jump to in B. */
    data class DjLyricSchedule(
        val triggerMs: Long,
        val incomingCueMs: Long,
        val fadeMs: Long,
        val link: DjLyricLink
    )

    // ------------------------------------------------------------------
    // Lyric sources -> DjLyricWord lists
    // ------------------------------------------------------------------

    fun fromSyllable(lines: List<SyllableLyricLine>): List<DjLyricWord> =
        lines.flatMap { line ->
            line.words.mapIndexed { i, w ->
                DjLyricWord(
                    w.word, w.startMs, w.endMs,
                    i == 0, i == line.words.lastIndex
                )
            }
        }

    fun fromLrc(lines: List<LrcLine>, trackDurationMs: Long): List<DjLyricWord> {
        val out = mutableListOf<DjLyricWord>()
        lines.forEachIndexed { idx, line ->
            val tokens = line.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return@forEachIndexed
            val end = lines.getOrNull(idx + 1)?.timestampMs ?: trackDurationMs
            val span = (end - line.timestampMs).coerceIn(500L, 4_000L)
            val totalChars = tokens.sumOf { it.length }.coerceAtLeast(1)
            var cursor = line.timestampMs
            tokens.forEachIndexed { i, t ->
                val dur = span * t.length / totalChars
                out += DjLyricWord(t, cursor, cursor + dur, i == 0, i == tokens.lastIndex)
                cursor += dur
            }
        }
        return out
    }

    // ------------------------------------------------------------------
    // Normalisation helpers
    // ------------------------------------------------------------------

    internal fun normalize(raw: String): String =
        raw.lowercase().filter { it.isLetter() || it == '\'' }.trim('\'')

    private fun isUsable(w: String): Boolean =
        w.length >= MIN_WORD_LEN && w !in STOP_WORDS

    /** Is this word (or phrase) a good DJ transition pivot? */
    private fun isDjPivot(normalized: String): Boolean =
        normalized in DJ_ENERGY_WORDS

    // ------------------------------------------------------------------
    // Phonetic / rhyme similarity
    // ------------------------------------------------------------------

    /**
     * Simple phonetic similarity between two normalised words.
     * Compares the last 3 characters (rhyme-ish) and the first 2 (onset-ish),
     * plus length ratio. Returns 0..1.
     */
    private fun phoneticSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val la = a.length
        val lb = b.length
        if (la < MIN_WORD_LEN || lb < MIN_WORD_LEN) return 0.0

        // Rhyme: last 3 chars
        val aEnd = a.takeLast(3)
        val bEnd = b.takeLast(3)
        var rhyme = 0.0
        if (aEnd == bEnd) rhyme = 1.0
        else if (aEnd.length >= 2 && bEnd.length >= 2 && aEnd.takeLast(2) == bEnd.takeLast(2)) {
            rhyme = 0.7
        }

        // Onset: first 2 chars
        val aStart = a.take(2)
        val bStart = b.take(2)
        var onset = 0.0
        if (aStart == bStart) onset = 0.5
        else if (aStart.firstOrNull() == bStart.firstOrNull()) onset = 0.25

        // Length penalty for very different lengths
        val lenRatio = minOf(la, lb).toDouble() / maxOf(la, lb)

        return (rhyme * 0.6 + onset * 0.2 + lenRatio * 0.2).coerceIn(0.0, 1.0)
    }

    /** Best phonetic match score for word `a` against any word in list `words`. */
    private fun bestPhoneticMatch(a: String, words: List<String>): Double =
        words.map { phoneticSimilarity(a, it) }.maxOrNull() ?: 0.0

    // ------------------------------------------------------------------
    // Energy estimation from analysis (vocal activity as energy proxy)
    // ------------------------------------------------------------------

    /**
     * Estimate the energy level at a given time in the song.
     * Uses vocalProbability as a global proxy (0 = instrumental, 1 = vocal-heavy)
     * and slightly boosts energy later in the song (typical song structure).
     */
    private fun energyAt(analysis: TrackAnalysis, timeMs: Long): Double {
        val tSec = timeMs / 1000.0
        val dur = analysis.duration.coerceAtLeast(1.0)
        val progress = (tSec / dur).coerceIn(0.0, 1.0)
        // Songs often build toward the end; blend vocal probability with progress.
        val base = analysis.vocalProbability.coerceIn(0.0, 1.0)
        return (base * 0.7 + progress * 0.3).coerceIn(0.0, 1.0)
    }

    /** Energy match between two pivot points: 1.0 = identical energy, 0 = opposite. */
    private fun energyMatch(energyA: Double, energyB: Double): Double =
        1.0 - abs(energyA - energyB)

    // ------------------------------------------------------------------
    // Main matching: find all DJ lyric links between two songs
    // ------------------------------------------------------------------

    /**
     * Find all viable DJ lyric links from outgoing song A to incoming song B.
     * Returns a ranked list (best first). Unlike the old planner which returned
     * a single best link, this returns up to [MAX_LINKS_PER_PAIR] candidates so
     * Gemini can choose among genuinely good pivots.
     */
    fun findLinks(
        outgoing: List<DjLyricWord>,
        incoming: List<DjLyricWord>,
        outAnalysis: TrackAnalysis,
        inAnalysis: TrackAnalysis,
        outDurationMs: Long
    ): List<DjLyricLink> {
        if (outgoing.isEmpty() || incoming.isEmpty()) return emptyList()

        val outLastWordMs = outgoing.maxOfOrNull { it.endMs } ?: 0L
        val inLastWordMs = incoming.maxOfOrNull { it.endMs } ?: 0L
        val outEnd = outLastWordMs + 2_000L
        val inDurationMs = maxOf((outAnalysis.duration * 1000.0).toLong(), inLastWordMs + 5_000L)

        // Candidate pivots in A: usable words in the last stretch.
        val outCandidates = outgoing.filter {
            it.startMs >= outEnd - OUTGOING_WINDOW_MS &&
                    it.endMs <= outEnd + 500L &&
                    isUsable(normalize(it.text))
        }
        if (outCandidates.isEmpty()) return emptyList()

        val outDownbeatsMs = outAnalysis.downbeats.map { (it * 1000.0).toLong() }
        val inDownbeatsMs = inAnalysis.downbeats.map { (it * 1000.0).toLong() }

        // Musical context (computed once per pair).
        val compat = if (outAnalysis.trusted() && inAnalysis.trusted()) {
            AutomixCompatibilityAnalyzer.scoreTransition(outAnalysis, inAnalysis).totalScore
        } else {
            0.5
        }

        // Normalised word sets for fast lookup in B.
        val inNormalisedWords = incoming.map { normalize(it.text) }.distinct()

        val links = mutableListOf<DjLyricLink>()

        for (o in outCandidates) {
            val oNorm = normalize(o.text)

            // --- Exact word matches in B ---
            for (i in incoming) {
                val iNorm = normalize(i.text)
                if (iNorm != oNorm) continue
                if (i.startMs < MIN_INCOMING_START_MS) continue

                val link = buildLink(
                    oNorm, o, i, outCandidates, incoming,
                    outDownbeatsMs, inDownbeatsMs, outEnd, inDurationMs,
                    outAnalysis, inAnalysis, compat, exact = true, similarity = 1.0
                )
                if (link.totalScore >= MIN_LINK_SCORE) links += link
            }

            // --- Phonetic / rhyme matches (no exact match needed) ---
            val sim = bestPhoneticMatch(oNorm, inNormalisedWords)
            if (sim >= RHYME_SIMILARITY_THRESHOLD && sim < 1.0) {
                for (i in incoming) {
                    val iNorm = normalize(i.text)
                    if (phoneticSimilarity(oNorm, iNorm) < RHYME_SIMILARITY_THRESHOLD) continue
                    if (i.startMs < MIN_INCOMING_START_MS) continue

                    val link = buildLink(
                        oNorm, o, i, outCandidates, incoming,
                        outDownbeatsMs, inDownbeatsMs, outEnd, inDurationMs,
                        outAnalysis, inAnalysis, compat, exact = false, similarity = sim
                    )
                    if (link.totalScore >= MIN_LINK_SCORE) links += link
                }
            }
        }

        // De-duplicate by (outgoingStartMs, incomingStartMs) keeping the best score.
        val deduped = links.groupBy { it.outgoingStartMs to it.incomingStartMs }
            .mapValues { it.value.maxByOrNull { it.totalScore }!! }
            .values
            .sortedByDescending { it.totalScore }

        return deduped.take(8)   // keep top 8 per pair for Gemini to rank
    }

    private fun buildLink(
        oNorm: String,
        o: DjLyricWord,
        i: DjLyricWord,
        outCandidates: List<DjLyricWord>,
        incoming: List<DjLyricWord>,
        outDownbeatsMs: List<Long>,
        inDownbeatsMs: List<Long>,
        outEnd: Long,
        inDurationMs: Long,
        outAnalysis: TrackAnalysis,
        inAnalysis: TrackAnalysis,
        compat: Double,
        exact: Boolean,
        similarity: Double
    ): DjLyricLink {
        // --- Lyric score ---
        var lyricScore = 0.4                                   // base for any match
        if (exact) lyricScore += 0.4                           // exact word match
        else lyricScore += similarity * 0.3                    // phonetic match weighted by similarity

        if (i.isLineStart) lyricScore += 0.15                  // entering at line start = natural
        if (o.isLineEnd) lyricScore += 0.1                     // leaving at line end = cleaner
        val inBeatDist = inDownbeatsMs.minOfOrNull { abs(it - i.startMs) } ?: Long.MAX_VALUE
        if (inBeatDist <= BEAT_SNAP_MS) lyricScore += 0.15     // lands on a bar
        val outBeatDist = outDownbeatsMs.minOfOrNull { abs(it - o.startMs) } ?: Long.MAX_VALUE
        if (outBeatDist <= BEAT_SNAP_MS) lyricScore += 0.15    // exits on a bar too

        // Prefer pivots later in A (less of A wasted) but not in the final 2 s.
        val positionFactor = (o.startMs.toDouble() / outEnd.coerceAtLeast(1L)).coerceIn(0.0, 1.0)
        lyricScore += 0.2 * positionFactor
        if (inDurationMs - i.startMs < 20_000) lyricScore -= 0.4  // B entry too close to end

        lyricScore = lyricScore.coerceIn(0.0, 1.0)

        // --- DJ word bonus ---
        val djWordBonus = if (isDjPivot(oNorm)) 0.25 else 0.0

        // --- Context score ---
        val outEnergy = energyAt(outAnalysis, o.startMs)
        val inEnergy = energyAt(inAnalysis, i.startMs)
        val energyMatchScore = energyMatch(outEnergy, inEnergy)

        // Vocal overlap: both vocal or both instrumental is smoother than vocal→instrumental.
        val v1 = outAnalysis.vocalProbability.coerceIn(0.0, 1.0)
        val v2 = inAnalysis.vocalProbability.coerceIn(0.0, 1.0)
        val vocalMatch = 1.0 - abs(v1 - v2) * 0.5

        val contextScore = (compat * 0.5 + energyMatchScore * 0.3 + vocalMatch * 0.2).coerceIn(0.0, 1.0)

        // --- Combined ---
        val totalScore =
            LYRIC_WEIGHT * lyricScore +
            CONTEXT_WEIGHT * contextScore +
            djWordBonus

        return DjLyricLink(
            phrase = oNorm,
            outgoingStartMs = o.startMs,
            incomingStartMs = i.startMs,
            outgoingWords = listOf(o),
            incomingWords = listOf(i),
            lyricScore = lyricScore,
            contextScore = contextScore,
            djWordBonus = djWordBonus,
            totalScore = totalScore.coerceIn(0.0, 1.0)
        )
    }

    // ------------------------------------------------------------------
    // Link -> schedule the player can use
    // ------------------------------------------------------------------

    fun toSchedule(link: DjLyricLink, outAnalysis: TrackAnalysis): DjLyricSchedule {
        val beatMs = (outAnalysis.beatInterval * 1000.0).toLong().coerceIn(250L, 800L)
        val fadeMs = (beatMs * 2).coerceIn(600L, 1_600L)
        val half = fadeMs / 2
        return DjLyricSchedule(
            triggerMs = (link.outgoingStartMs - half).coerceAtLeast(0L),
            incomingCueMs = (link.incomingStartMs - half).coerceAtLeast(0L),
            fadeMs = fadeMs,
            link = link
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\DjLyricLinkPlanner.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\LyricMixBuilder.kt =====
package com.deep.musicplayer.automix

import android.util.Log
import com.deep.musicplayer.GeminiLLMManager
import com.deep.musicplayer.GeminiLyricTransitionCandidate
import com.deep.musicplayer.LyricsRepository
import com.deep.musicplayer.Track
import com.deep.musicplayer.lyrics.EnhancedLrcParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.abs
import java.util.concurrent.atomic.AtomicInteger

typealias DjLyricSchedule = DjLyricLinkPlanner.DjLyricSchedule

/**
 * Result of a DJ Lyric Mix build.
 *
 * [links] is keyed by "idA->idB" for consecutive pairs that have a usable pivot.
 * Each value is a [DjLyricSchedule] with the trigger/cue/fade timings the player
 * needs for the handoff.
 */
data class DjLyricMixResult(
    val orderedTracks: List<Track>,
    val links: Map<String, DjLyricSchedule>,
    /** For each consecutive pair, how many alternative pivots were found (for logging). */
    val candidateCounts: Map<String, Int> = emptyMap()
) {
    val linkedCount: Int get() = links.size
}

/**
 * Holds the active DJ Lyric Mix. PlaybackService looks handovers up in [links];
 * QueueManager asks [owns] so Automix doesn't reorder songs the mix has already ordered.
 */
object DjLyricLinkStore {
    @Volatile var links: Map<String, DjLyricSchedule> = emptyMap()
        private set
    @Volatile private var mixIds: Set<String> = emptySet()

    val isActive: Boolean get() = links.isNotEmpty()

    fun set(result: DjLyricMixResult) {
        links = result.links
        mixIds = result.orderedTracks.map { it.id }.toSet()
    }

    fun clear() {
        links = emptyMap()
        mixIds = emptySet()
    }

    /** True when both songs belong to the active DJ Lyric Mix. */
    fun owns(aId: String, bId: String): Boolean = aId in mixIds && bId in mixIds
}

object LyricLinkStore {
    val links: Map<String, DjLyricSchedule> get() = DjLyricLinkStore.links
    val isActive: Boolean get() = DjLyricLinkStore.isActive
    fun set(result: DjLyricMixResult) = DjLyricLinkStore.set(result)
    fun clear() = DjLyricLinkStore.clear()
    fun owns(aId: String, bId: String): Boolean = DjLyricLinkStore.owns(aId, bId)
}

/**
 * Builds a DJ-style lyric mix: loads word-level lyrics for every track, runs the
 * [DjLyricLinkPlanner] (which considers DJ transition words, phonetic/rhyme matches,
 * phrase matching, energy, and musical context) to find the best pivot for every
 * ordered pair, lets Gemini rank the top candidates, and chains them into the
 * best overall play order.
 */
object LyricMixBuilder {

    private const val TAG = "DjLyricMix"
    private const val MAX_AI_CANDIDATES = 40
    private val WORD_TAG = Regex("<\\d{2}:\\d{2}")

    /** Lyric context string (surrounding words) for the Gemini prompt. */
    private fun lyricContext(words: List<DjLyricLinkPlanner.DjLyricWord>, word: String, startMs: Long): String {
        val index = words.indices
            .filter { DjLyricLinkPlanner.normalize(words[it].text) == word }
            .minByOrNull { abs(words[it].startMs - startMs) }
            ?: return word
        val first = (index - 4).coerceAtLeast(0)
        val last = (index + 4).coerceAtMost(words.lastIndex)
        return words.subList(first, last + 1).joinToString(" ") { it.text }.take(160)
    }

    suspend fun loadWords(track: Track): List<DjLyricLinkPlanner.DjLyricWord> {
        val durSec = (track.durationMs / 1000).toInt()
        val raw = LyricsRepository.getRawLrcContent(track.title, track.artist, durSec)
        if (!raw.isNullOrBlank() && WORD_TAG.containsMatchIn(raw)) {
            val syl = EnhancedLrcParser.parse(raw)
            if (syl.isNotEmpty()) return DjLyricLinkPlanner.fromSyllable(syl)
        }
        val lines = LyricsRepository.getSyncedLyrics(track.title, track.artist, durSec)
        return DjLyricLinkPlanner.fromLrc(lines, track.durationMs)
    }

    /**
     * Build the DJ lyric mix.
     *
     * @param tracks   songs in the current playlist (order is rearranged by the result)
     * @param analyze  provides [TrackAnalysis] per track (e.g. `AutomixEngine::analyzeTrack`)
     * @param onProgress  called as lyrics finish loading: (done, total) for a progress UI
     */
    suspend fun build(
        tracks: List<Track>,
        analyze: (Track) -> TrackAnalysis,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): DjLyricMixResult = withContext(Dispatchers.Default) {
        val n = tracks.size
        if (n < 2) return@withContext DjLyricMixResult(tracks, emptyMap())

        // 1. Load lyrics for every song, 4 at a time (LyricsRepository caches memory + disk).
        val gate = Semaphore(4)
        val done = AtomicInteger(0)
        val words: List<List<DjLyricLinkPlanner.DjLyricWord>> = tracks.map { t ->
            async(Dispatchers.IO) {
                val w = gate.withPermit {
                    runCatching { loadWords(t) }
                        .onFailure {
                            if (it is CancellationException) throw it
                            Log.w(TAG, "Lyrics failed for '${t.title}': ${it.message}")
                        }
                        .getOrDefault(emptyList())
                }
                onProgress(done.incrementAndGet(), n)
                w
            }
        }.awaitAll()
        val analyses = tracks.map(analyze)

        Log.i(TAG, "Lyrics found for ${words.count { it.isNotEmpty() }} of $n songs")
        tracks.forEachIndexed { i, t ->
            if (words[i].isEmpty()) Log.w(TAG, "No lyrics: '${t.title}' - ${t.artist}")
        }

        // 2. Find all DJ lyric links for every ordered pair (A then B).
        //    Keeps the top candidate per pair for ranking, but remembers the count.
        fun k(a: Int, b: Int) = a.toLong() * n + b
        val pair = HashMap<Long, DjLyricLinkPlanner.DjLyricLink>()
        val candidateCounts = HashMap<Long, Int>()
        for (a in 0 until n) for (b in 0 until n) {
            if (a == b) continue
            val links = DjLyricLinkPlanner.findLinks(
                words[a], words[b], analyses[a], analyses[b], tracks[a].durationMs
            )
            if (links.isNotEmpty()) {
                pair[k(a, b)] = links.first()           // best link
                candidateCounts[k(a, b)] = links.size   // remember how many alternatives
            }
        }

        Log.i(TAG, "DJ word links found for ${pair.size} of ${n * (n - 1)} ordered pairs")
        Log.i(TAG, "Average alternatives per pair: %.1f".format(
            candidateCounts.values.map { it.toDouble() }.average()
        ))

        // Gemini ranks only the best pivot per pair; cue times and final pivot
        // selection remain determined by the DJ lyric/beat planner.
        val aiCandidates = pair.entries
            .sortedByDescending { it.value.totalScore }
            .take(MAX_AI_CANDIDATES)
            .map { (edge, link) ->
                val a = (edge / n).toInt()
                val b = (edge % n).toInt()
                GeminiLyricTransitionCandidate(
                    id = "$a:$b",
                    outgoingTitle = tracks[a].title,
                    outgoingArtist = tracks[a].artist,
                    incomingTitle = tracks[b].title,
                    incomingArtist = tracks[b].artist,
                    sharedWord = link.phrase,
                    outgoingContext = lyricContext(words[a], link.phrase, link.outgoingStartMs),
                    incomingContext = lyricContext(words[b], link.phrase, link.incomingStartMs),
                    localScore = link.totalScore,
                    outgoingBpm = analyses[a].bpm,
                    incomingBpm = analyses[b].bpm,
                    outgoingKey = analyses[a].key,
                    incomingKey = analyses[b].key
                )
            }
        val aiRanks = GeminiLLMManager.rankLyricTransitions(aiCandidates)
            ?.withIndex()
            ?.associate { it.value to it.index }
            .orEmpty()
        if (aiRanks.isEmpty()) {
            Log.i(TAG, "Gemini ranking unavailable; using local DJ lyric scores")
        }

        fun edgeScore(a: Int, b: Int): Double {
            val localScore = pair[k(a, b)]?.totalScore ?: return 0.0
            val rank = aiRanks["$a:$b"] ?: return localScore
            val rankCount = aiRanks.size.coerceAtLeast(1)
            val aiBonus = 0.8 * (1.0 - rank.toDouble() / rankCount)
            return localScore + aiBonus
        }

        // 3. Greedy chain from every possible start; keep the order with the best total score.
        fun chain(start: Int): List<Int> {
            val used = BooleanArray(n)
            val order = mutableListOf(start)
            used[start] = true
            var cur = start
            while (order.size < n) {
                val next = (0 until n)
                    .filter { !used[it] && pair.containsKey(k(cur, it)) }
                    .maxByOrNull { edgeScore(cur, it) }
                    ?: (0 until n).first { !used[it] }          // no link: keep original order
                used[next] = true
                order += next
                cur = next
            }
            return order
        }
        fun total(order: List<Int>) =
            order.zipWithNext().sumOf { (a, b) -> edgeScore(a, b) }

        val best = (0 until n).map(::chain).maxByOrNull(::total) ?: (0 until n).toList()

        // 4. Turn the winning links into timings the player can use.
        val links = HashMap<String, DjLyricSchedule>()
        best.zipWithNext().forEach { (a, b) ->
            pair[k(a, b)]?.let { link ->
                links["${tracks[a].id}->${tracks[b].id}"] =
                    DjLyricLinkPlanner.toSchedule(link, analyses[a])
            }
        }
        val mappedCandidateCounts = HashMap<String, Int>()
        candidateCounts.forEach { (edge, count) ->
            val a = (edge / n).toInt()
            val b = (edge % n).toInt()
            mappedCandidateCounts["${tracks[a].id}->${tracks[b].id}"] = count
        }
        DjLyricMixResult(
            orderedTracks = best.map { tracks[it] },
            links = links,
            candidateCounts = mappedCandidateCounts
        )
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\LyricMixBuilder.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\automix\TrackAnalysisAudioProcessor.kt =====
package com.deep.musicplayer.automix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

@UnstableApi
class TrackAnalysisAudioProcessor(
    private val onAnalysisUpdated: () -> Unit
) : BaseAudioProcessor() {
    private data class AnalysisChunk(
        val trackId: String,
        val durationMs: Long,
        val startPositionMs: Long,
        val generation: Long,
        val pcm: ByteArray,
        val sampleRate: Int,
        val channelCount: Int
    )

    private companion object {
        val analysisExecutor = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(8),
            { runnable -> Thread(runnable, "Lyra-AudioAnalysis").apply { isDaemon = true } },
            ThreadPoolExecutor.DiscardOldestPolicy()
        )
    }

    @Volatile
    private var currentTrackId: String? = null
    @Volatile
    private var currentDurationMs: Long = 0L
    @Volatile
    private var currentStartPositionMs: Long = 0L
    @Volatile
    private var trackGeneration = 0L
    private var sampleRate = 0
    private var channelCount = 0
    private val analyzer = PcmTrackAnalyzer { id, analysis ->
        AnalysisCache.put(id, analysis)
        onAnalysisUpdated()
    }

    fun setTrack(id: String, durationMs: Long, startPositionMs: Long = 0L) {
        val boundedStartPosition = startPositionMs.coerceAtLeast(0L)
        if (currentTrackId != id || currentStartPositionMs != boundedStartPosition) {
            currentTrackId = id
            currentStartPositionMs = boundedStartPosition
            currentDurationMs = durationMs
            trackGeneration++
        } else {
            currentDurationMs = durationMs
        }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount !in 1..2 ||
            inputAudioFormat.sampleRate <= 0
        ) {
            sampleRate = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val count = inputBuffer.remaining()
        if (count == 0) return

        val generation = trackGeneration
        val trackId = currentTrackId
        val rate = sampleRate
        val channels = channelCount
        val startPositionMs = currentStartPositionMs
        if (trackId != null && rate > 0 && channels > 0 &&
            generation == trackGeneration &&
            startPositionMs == currentStartPositionMs
        ) {
            val pcm = ByteArray(count)
            inputBuffer.duplicate().get(pcm)
            val chunk = AnalysisChunk(
                trackId,
                currentDurationMs,
                startPositionMs,
                generation,
                pcm,
                rate,
                channels
            )
            analysisExecutor.execute {
                try {
                    if (chunk.generation != trackGeneration ||
                        chunk.trackId != currentTrackId ||
                        chunk.startPositionMs != currentStartPositionMs
                    ) {
                        return@execute
                    }
                    analyzer.accept(
                        chunk.trackId,
                        chunk.durationMs,
                        chunk.startPositionMs,
                        ByteBuffer.wrap(chunk.pcm).order(ByteOrder.LITTLE_ENDIAN),
                        chunk.sampleRate,
                        chunk.channelCount
                    )
                } catch (e: Exception) {
                    Log.w("TrackAnalysisProcessor", "Skipping malformed PCM analysis chunk", e)
                }
            }
        }
        replaceOutputBuffer(count).put(inputBuffer).flip()
    }
}

internal class PcmTrackAnalyzer(
    private val onAnalysis: (String, TrackAnalysis) -> Unit
) {
    private companion object {
        // FIX: was 0.1 s with lags 3..10, which could only ever report 8 different
        // tempos (200/150/120/100/85.7/75/66.7/60 BPM). 10 ms windows plus
        // interpolation give ~0.2% tempo resolution, which beat-matching needs.
        const val WINDOW_SECONDS = 0.01
        const val MIN_BEAT_SECONDS = 0.3
        const val MAX_BEAT_SECONDS = 1.0
        const val MAX_ENVELOPE_WINDOWS = 18000   // 180 s
        const val MIN_ENVELOPE_WINDOWS = 1000    // 10 s
        const val PHASE_SEARCH_WINDOWS = 3200    // first 32 s
        const val FFT_SIZE = 2048
        const val FFT_HOP = 1024
        const val MIN_ANALYSIS_SECONDS = 15.0
        const val UPDATE_INTERVAL_SECONDS = 10.0
        val MAJOR_PROFILE = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        val MINOR_PROFILE = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
        val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    }

    private var trackId: String? = null
    private var startPositionMs = 0L
    private var totalFrames = 0L
    private var framesInEnergyWindow = 0
    private var energyWindowSum = 0.0
    private var previousEnergy = 0.0
    private var lastPublishedSecond = 0
    private var fftWriteIndex = 0
    private var fftSinceWindow = 0
    private var fftSampleRate = 0
    private var downsampleAccum = 0.0
    private var downsampleCount = 0
    private val fftSamples = DoubleArray(FFT_SIZE)
    private val energyEnvelope = ArrayList<Double>()
    private val chroma = DoubleArray(12)

    @Synchronized
    fun reset(id: String, startPositionMs: Long = 0L) {
        trackId = id
        this.startPositionMs = startPositionMs.coerceAtLeast(0L)
        totalFrames = 0L
        framesInEnergyWindow = 0
        energyWindowSum = 0.0
        previousEnergy = 0.0
        lastPublishedSecond = 0
        fftWriteIndex = 0
        fftSinceWindow = 0
        fftSampleRate = 0
        downsampleAccum = 0.0
        downsampleCount = 0
        fftSamples.fill(0.0)
        energyEnvelope.clear()
        chroma.fill(0.0)
    }

    @Synchronized
    fun accept(
        id: String,
        durationMs: Long,
        buffer: ByteBuffer,
        sampleRate: Int,
        channels: Int
    ) = accept(id, durationMs, startPositionMs, buffer, sampleRate, channels)

    @Synchronized
    fun accept(
        id: String,
        durationMs: Long,
        startPositionMs: Long,
        buffer: ByteBuffer,
        sampleRate: Int,
        channels: Int
    ) {
        if (trackId != id || this.startPositionMs != startPositionMs) {
            reset(id, startPositionMs)
        }
        if (fftSampleRate != sampleRate) {
            fftSampleRate = sampleRate
            fftWriteIndex = 0
            fftSinceWindow = 0
            fftSamples.fill(0.0)
        }

        val samplesPerEnergyWindow = max(1, (sampleRate * WINDOW_SECONDS).roundToInt())
        while (buffer.remaining() >= channels * 2) {
            var mono = 0.0
            var squareSum = 0.0
            repeat(channels) {
                val value = buffer.short / 32768.0
                mono += value
                squareSum += value * value
            }
            mono /= channels
            energyWindowSum += squareSum / channels
            framesInEnergyWindow++
            val downsampleFactor = max(1, sampleRate / 11025)
            downsampleAccum += mono
            downsampleCount++
            if (downsampleCount >= downsampleFactor) {
                fftSamples[fftWriteIndex] = downsampleAccum / downsampleCount
                downsampleAccum = 0.0
                downsampleCount = 0
                fftWriteIndex = (fftWriteIndex + 1) % FFT_SIZE
                fftSinceWindow++
                if (fftWriteIndex == 0 && fftSinceWindow >= FFT_HOP) {
                    accumulateChroma(sampleRate / downsampleFactor)
                    fftSinceWindow = 0
                }
            }

            if (framesInEnergyWindow >= samplesPerEnergyWindow) {
                val rms = sqrt(energyWindowSum / framesInEnergyWindow)
                if (energyEnvelope.size < MAX_ENVELOPE_WINDOWS) {
                    energyEnvelope += max(0.0, rms - previousEnergy)
                }
                previousEnergy = rms
                framesInEnergyWindow = 0
                energyWindowSum = 0.0
            }
            totalFrames++
        }

        val analyzedSeconds = totalFrames.toDouble() / sampleRate
        val elapsedSeconds = this.startPositionMs / 1000.0 + analyzedSeconds
        val elapsedWholeSeconds = analyzedSeconds.toInt()
        if (analyzedSeconds >= MIN_ANALYSIS_SECONDS &&
            elapsedWholeSeconds - lastPublishedSecond >= UPDATE_INTERVAL_SECONDS.toInt()
        ) {
            lastPublishedSecond = elapsedWholeSeconds
            val analysis = analyze(durationMs, elapsedSeconds)
            onAnalysis(id, analysis)
        }
    }

    private fun accumulateChroma(effectiveSampleRate: Int) {
        if (effectiveSampleRate <= 0) return
        val real = DoubleArray(FFT_SIZE)
        val imaginary = DoubleArray(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            val sample = fftSamples[(fftWriteIndex + i) % FFT_SIZE]
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))
            real[i] = sample * window
        }
        fft(real, imaginary)
        var peakMagnitude = 0.0
        for (bin in 2 until FFT_SIZE / 2) {
            val frequency = bin.toDouble() * effectiveSampleRate / FFT_SIZE
            if (frequency in 45.0..5000.0) {
                peakMagnitude = max(peakMagnitude, sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin]))
            }
        }
        val minimumMagnitude = peakMagnitude * 0.15
        for (bin in 2 until FFT_SIZE / 2) {
            val magnitude = sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
            if (magnitude <= minimumMagnitude || magnitude <= 1e-8) continue
            val frequency = bin.toDouble() * effectiveSampleRate / FFT_SIZE
            if (frequency !in 45.0..5000.0) continue
            val midi = (69.0 + 12.0 * log2(frequency / 440.0)).roundToInt()
            chroma[((midi % 12) + 12) % 12] += magnitude
        }
    }

    private fun analyze(durationMs: Long, elapsedSeconds: Double): TrackAnalysis {
        val (bpm, beatConfidence, beatInterval, firstBeat) = estimateTempo()
        val (key, keyConfidence) = estimateKey()
        val durationSeconds = if (durationMs > 0L) durationMs / 1000.0 else elapsedSeconds
        val downbeats = if (bpm > 0.0) {
            val barSeconds = beatInterval * 4.0
            generateSequence(firstBeat) { it + barSeconds }
                .takeWhile { it < durationSeconds }
                .take(512)
                .toList()
        } else {
            emptyList()
        }
        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = trackId ?: return TrackAnalysis(
                status = TrackAnalysis.STATUS_PENDING,
                trackId = "unknown",
                duration = elapsedSeconds,
                beatConfidence = 0.0,
                keyConfidence = 0.0
            ),
            duration = durationSeconds,
            bpm = bpm,
            beatInterval = beatInterval,
            beatConfidence = beatConfidence,
            downbeats = downbeats,
            firstBeat = firstBeat,
            key = key,
            keyConfidence = keyConfidence,
            audibleStartTime = 0.5,
            contentEndTime = (durationSeconds - 2.0).coerceAtLeast(0.0),
            mixInTime = 0.5
        )
    }

    private fun estimateTempo(): TempoEstimate {
        if (energyEnvelope.size < MIN_ENVELOPE_WINDOWS) return TempoEstimate(120.0, 0.0, 0.5, 0.0)
        val values = energyEnvelope.toDoubleArray()
        val mean = values.average()
        for (i in values.indices) values[i] -= mean

        val minLag = (MIN_BEAT_SECONDS / WINDOW_SECONDS).roundToInt()
        val maxLag = (MAX_BEAT_SECONDS / WINDOW_SECONDS).roundToInt()
        val scores = DoubleArray(maxLag + 2)
        for (lag in minLag..maxLag) {
            var dot = 0.0
            var leftEnergy = 0.0
            var rightEnergy = 0.0
            for (i in lag until values.size) {
                val left = values[i]
                val right = values[i - lag]
                dot += left * right
                leftEnergy += left * left
                rightEnergy += right * right
            }
            scores[lag] = if (leftEnergy * rightEnergy > 1e-12) {
                dot / sqrt(leftEnergy * rightEnergy)
            } else {
                0.0
            }
        }

        var bestLag = 0
        var bestScore = 0.0
        for (lag in minLag..maxLag) {
            if (scores[lag] > bestScore) {
                bestScore = scores[lag]
                bestLag = lag
            }
        }
        if (bestLag == 0) return TempoEstimate(120.0, 0.0, 0.5, 0.0)

        // Runner-up must be a different peak, not just the neighbour of the best lag.
        var secondScore = 0.0
        for (lag in minLag..maxLag) {
            if (kotlin.math.abs(lag - bestLag) > 5 && scores[lag] > secondScore) {
                secondScore = scores[lag]
            }
        }

        // Parabolic interpolation around the peak for sub-window accuracy.
        var refinedLag = bestLag.toDouble()
        if (bestLag > minLag && bestLag < maxLag) {
            val left = scores[bestLag - 1]
            val centre = scores[bestLag]
            val right = scores[bestLag + 1]
            val denominator = left - 2.0 * centre + right
            if (denominator < -1e-9) {
                refinedLag += (0.5 * (left - right) / denominator).coerceIn(-1.0, 1.0)
            }
        }

        val beatInterval = refinedLag * WINDOW_SECONDS

        // Beat phase: walk the grid with the fractional period over the first 32 s only,
        // so a tiny period error cannot drift across the whole track.
        val phaseLimit = minOf(values.size, PHASE_SEARCH_WINDOWS)
        var bestPhase = 0
        var phaseScore = Double.NEGATIVE_INFINITY
        val phaseCount = kotlin.math.ceil(refinedLag).toInt()
        for (phase in 0 until phaseCount) {
            var score = 0.0
            var count = 0
            var k = 0
            while (true) {
                val index = (phase + k * refinedLag).roundToInt()
                if (index >= phaseLimit) break
                score += values[index]
                count++
                k++
            }
            if (count > 0 && score / count > phaseScore) {
                phaseScore = score / count
                bestPhase = phase
            }
        }
        val confidence = ((bestScore - secondScore) * 2.0 + bestScore * 0.5).coerceIn(0.0, 1.0)
        return TempoEstimate(
            60.0 / beatInterval,
            confidence,
            beatInterval,
            startPositionMs / 1000.0 + bestPhase * WINDOW_SECONDS
        )
    }

    private fun estimateKey(): Pair<String, Double> {
        val total = chroma.sum()
        if (total <= 1e-8) return "C major" to 0.0
        val normalized = DoubleArray(12) { chroma[it] / total }
        val scores = DoubleArray(24)
        val names = Array(24) { "C major" }
        for (root in 0 until 12) {
            for ((modeIndex, profile, mode) in listOf(
                Triple(0, MAJOR_PROFILE, "major"),
                Triple(1, MINOR_PROFILE, "minor")
            )) {
                var score = 0.0
                for (note in 0 until 12) {
                    score += normalized[(note + root) % 12] * profile[note]
                }
                val index = modeIndex * 12 + root
                scores[index] = score
                names[index] = "${NOTE_NAMES[root]} $mode"
            }
        }

        val bestIndex = scores.indices.maxByOrNull { scores[it] } ?: return "C major" to 0.0
        val familyScores = DoubleArray(12) { majorRoot ->
            max(scores[majorRoot], scores[12 + ((majorRoot + 9) % 12)])
        }
        val bestFamily = familyScores.maxOrNull() ?: 0.0
        val secondFamily = familyScores.indices
            .filter { it != familyScores.indices.maxByOrNull { index -> familyScores[index] } }
            .maxOfOrNull { familyScores[it] } ?: 0.0
        val confidence = if (bestFamily > 0.0) {
            ((bestFamily - secondFamily) / bestFamily * 12.0).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        return names[bestIndex] to confidence
    }

    private fun fft(real: DoubleArray, imaginary: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val realValue = real[i]
                real[i] = real[j]
                real[j] = realValue
                val imaginaryValue = imaginary[i]
                imaginary[i] = imaginary[j]
                imaginary[j] = imaginaryValue
            }
        }
        var length = 2
        while (length <= n) {
            val angle = -2.0 * PI / length
            val rootReal = cos(angle)
            val rootImaginary = kotlin.math.sin(angle)
            var start = 0
            while (start < n) {
                var factorReal = 1.0
                var factorImaginary = 0.0
                for (offset in 0 until length / 2) {
                    val even = start + offset
                    val odd = even + length / 2
                    val oddReal = real[odd] * factorReal - imaginary[odd] * factorImaginary
                    val oddImaginary = real[odd] * factorImaginary + imaginary[odd] * factorReal
                    real[odd] = real[even] - oddReal
                    imaginary[odd] = imaginary[even] - oddImaginary
                    real[even] += oddReal
                    imaginary[even] += oddImaginary
                    val nextFactorReal = factorReal * rootReal - factorImaginary * rootImaginary
                    factorImaginary = factorReal * rootImaginary + factorImaginary * rootReal
                    factorReal = nextFactorReal
                }
                start += length
            }
            length = length shl 1
        }
    }

    private data class TempoEstimate(
        val bpm: Double,
        val confidence: Double,
        val interval: Double,
        val firstBeat: Double
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\automix\TrackAnalysisAudioProcessor.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\BatteryOptimizationHelper.kt =====
package com.deep.musicplayer

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Many phones (Xiaomi, Realme, Oppo, Vivo, OnePlus, Samsung...) stop background music
 * when the screen locks unless the app is excluded from battery optimisation.
 * Shows a one-time explanation and opens the system list so the user can set Lyra
 * to "Unrestricted" / "Don't optimise". No manifest permission is needed for this.
 */
object BatteryOptimizationHelper {
    private const val PREFS = "battery_optimization_prefs"
    private const val KEY_ASKED = "asked_v1"

    fun maybePrompt(activity: Activity) {
        try {
            val pm = activity.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (pm.isIgnoringBatteryOptimizations(activity.packageName)) return
            val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_ASKED, false)) return
            prefs.edit().putBoolean(KEY_ASKED, true).apply()

            AlertDialog.Builder(activity)
                .setTitle("Keep music playing in the background")
                .setMessage(
                    "To stop your phone from pausing music when the screen locks, " +
                        "set this app to \"Unrestricted\" or \"Don't optimise\" in the next screen."
                )
                .setPositiveButton("Open settings") { _, _ -> openSettings(activity) }
                .setNegativeButton("Later", null)
                .show()
        } catch (_: Exception) {
        }
    }

    fun openSettings(activity: Activity) {
        try {
            activity.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${activity.packageName}"))
                )
            } catch (_: Exception) {
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\BatteryOptimizationHelper.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\BestPartCalculator.kt =====
package com.deep.musicplayer

import android.util.Log
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.LinkedHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

data class Heatmap(val segmentMs: Long, val intensity: List<Float>) {
    val durationMs: Long get() = segmentMs * intensity.size
}

data class BestPartStart(val startMs: Long, val source: Source) {
    enum class Source {
        /** The bump in YouTube's "Most replayed" curve. */
        HEATMAP,

        /** The first time the chorus comes round in the synced lyrics. */
        LYRICS,

        /** Neither had anything to say: a fixed point a way into the song. */
        FALLBACK
    }
}

object BestPartCalculator {

    const val SKIP_HEAD_MS = 5_000L
    const val SKIP_TAIL_MS = 30_000L
    const val MIN_SONG_MS = 60_000L

    private const val MIN_MARKERS = 10
    private const val MIN_RISE = 0.08f
    private const val MIN_LIFT = 0.03f
    private const val SMOOTH_HALF_MS = 4_500.0
    private const val TREND_HALF_MS = 45_000.0
    private const val TREND_FLOOR = 0.05f

    private const val FALLBACK_SHARE = 0.30
    private const val FALLBACK_MIN_MS = 20_000L
    private const val FALLBACK_UNKNOWN_MS = 45_000L

    private val memoryCache = object : LinkedHashMap<String, BestPartStart>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BestPartStart>?): Boolean = size > 128
    }

    private val heatmapCache = object : LinkedHashMap<String, Heatmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Heatmap>?): Boolean = size > 64
    }

    /**
     * Parses YouTube "Most replayed" curve heatmap from JSON answer.
     */
    fun parseHeatmap(root: JSONObject): Heatmap? {
        try {
            val entities = findObjectsWithKey(root, "macroMarkersListEntity")
            for (entity in entities) {
                val markersList = entity.optJSONObject("markersList") ?: continue
                if (markersList.optString("markerType") != "MARKER_TYPE_HEATMAP") continue
                val markersArray = markersList.optJSONArray("markers") ?: continue
                val markers = mutableListOf<Triple<Long, Long, Float>>()
                for (i in 0 until markersArray.length()) {
                    val m = markersArray.optJSONObject(i) ?: continue
                    val start = m.optString("startMillis")?.toLongOrNull() ?: continue
                    val len = m.optString("durationMillis")?.toLongOrNull() ?: continue
                    val heat = m.optDouble("intensityScoreNormalized", -1.0).toFloat()
                    if (heat < 0f) continue
                    markers.add(Triple(start, len, heat.coerceIn(0f, 1f)))
                }
                markers.sortBy { it.first }
                if (markers.size < MIN_MARKERS) continue
                val segment = markers.map { it.second }.sorted()[markers.size / 2]
                if (segment <= 0) continue
                return Heatmap(segment, markers.map { it.third })
            }
        } catch (e: Exception) {
            Log.w("BestPartCalculator", "Error parsing heatmap: ${e.message}")
        }
        return null
    }

    private fun findObjectsWithKey(root: Any, key: String): List<JSONObject> {
        val results = mutableListOf<JSONObject>()
        fun walk(element: Any) {
            when (element) {
                is JSONObject -> {
                    val keys = element.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k == key) {
                            val child = element.optJSONObject(k)
                            if (child != null) results.add(child)
                        }
                        val childObj = element.opt(k)
                        if (childObj != null) walk(childObj)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until element.length()) {
                        val item = element.opt(i)
                        if (item != null) walk(item)
                    }
                }
            }
        }
        walk(root)
        return results
    }

    fun peakMs(heat: Heatmap, durationMs: Long = 0): Long? {
        val duration = if (durationMs > 0) durationMs else heat.durationMs
        val n = heat.intensity.size
        if (duration < MIN_SONG_MS || n < MIN_MARKERS) return null
        val seg = heat.segmentMs

        val half = (SMOOTH_HALF_MS / seg).roundToInt().coerceAtLeast(1)
        val smooth = FloatArray(n) { i ->
            var sum = 0f
            var count = 0
            for (j in (i - half).coerceAtLeast(0)..(i + half).coerceAtMost(n - 1)) {
                sum += heat.intensity[j]
                count++
            }
            sum / count
        }

        val wide = (TREND_HALF_MS / seg).roundToInt().coerceAtLeast(3)
        val trend = FloatArray(n) { i ->
            val from = (i - wide).coerceAtLeast(1)
            val to = (i + wide).coerceAtMost(n - 1)
            val window = (from..to).map { smooth[it] }.sorted()
            window[window.size / 2]
        }

        fun rise(i: Int) = smooth[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f

        val head = maxOf(SKIP_HEAD_MS, 2 * seg)
        val candidates = (0 until n).filter { i -> i * seg >= head && i * seg <= duration - SKIP_TAIL_MS }
        if (candidates.isEmpty()) return null
        val peak = candidates.maxByOrNull { rise(it) } ?: return null
        if (rise(peak) < MIN_RISE || smooth[peak] - trend[peak] < MIN_LIFT) return null

        val floor = rise(peak) * 0.5f
        var start = peak
        while (start - 1 in candidates && rise(start - 1) >= floor) start--

        var jump = start
        for (i in start..peak) {
            if (heat.intensity[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f >= floor) {
                jump = i
                break
            }
        }
        return jump * seg
    }

    fun chorusMs(lines: List<LrcLine>, durationMs: Long): Long? {
        if (durationMs in 1L until MIN_SONG_MS) return null
        val timed = lines.filter { it.timestampMs >= 0 && it.text.isNotBlank() }
        if (timed.size < 4) return null
        val keys = timed.map { normalize(it.text) }
        val counts = keys.filter { it.length >= 4 }.groupingBy { it }.eachCount()
        val most = counts.values.maxOrNull() ?: return null
        if (most < 2) return null
        val limit = if (durationMs > 0) durationMs - SKIP_TAIL_MS else Long.MAX_VALUE
        val first = keys.indices.firstOrNull { i ->
            counts[keys[i]] == most && timed[i].timestampMs >= SKIP_HEAD_MS && timed[i].timestampMs <= limit
        } ?: return null

        var start = first
        while (start - 1 >= 0) {
            val count = counts[keys[start - 1]] ?: 0
            if (count < 2 || count < most - 1) break
            if (timed[start - 1].timestampMs < SKIP_HEAD_MS || first - start >= 4) break
            start--
        }
        return timed[start].timestampMs
    }

    fun snap(targetMs: Long, lines: List<LrcLine>): Long {
        val lineStarts = lines.filter { it.timestampMs >= 0 && it.text.isNotBlank() }.map { it.timestampMs }
        lineStarts
            .filter { it in (targetMs - 4_000)..(targetMs + 1_500) }
            .minByOrNull { abs(it - targetMs) + if (it > targetMs) 1_500 else 0 }
            ?.let { return (it - 250).coerceAtLeast(0) }
        return (targetMs - 1_000).coerceAtLeast(0)
    }

    fun fallbackMs(durationMs: Long): Long = when {
        durationMs <= 0 -> FALLBACK_UNKNOWN_MS
        durationMs < MIN_SONG_MS -> 0L
        else -> maxOf(FALLBACK_MIN_MS, (durationMs * FALLBACK_SHARE).toLong())
            .coerceAtMost(durationMs - SKIP_TAIL_MS)
    }

    fun pick(heat: Heatmap?, lines: List<LrcLine>, durationMs: Long): BestPartStart {
        heat?.let { peakMs(it, durationMs) }?.let {
            return BestPartStart(snap(it, lines), BestPartStart.Source.HEATMAP)
        }
        chorusMs(lines, durationMs)?.let {
            return BestPartStart(snap(it, lines), BestPartStart.Source.LYRICS)
        }
        return BestPartStart(fallbackMs(durationMs), BestPartStart.Source.FALLBACK)
    }

    fun calculateBestPartStart(
        track: Track,
        lines: List<LrcLine> = emptyList(),
        heatmap: Heatmap? = null
    ): BestPartStart {
        val cacheKey = track.id
        if (cacheKey.isNotBlank()) {
            synchronized(memoryCache) {
                memoryCache[cacheKey]?.let { return it }
            }
        }
        val effectiveHeatmap = heatmap ?: synchronized(heatmapCache) { heatmapCache[cacheKey] }
        val result = pick(effectiveHeatmap, lines, track.durationMs)
        if (cacheKey.isNotBlank()) {
            synchronized(memoryCache) {
                memoryCache[cacheKey] = result
            }
        }
        return result
    }

    fun calculateBestPartMs(
        track: Track,
        lines: List<LrcLine> = emptyList(),
        heatmap: Heatmap? = null
    ): Long {
        return calculateBestPartStart(track, lines, heatmap).startMs
    }

    suspend fun resolveAndCalculate(
        track: Track,
        lines: List<LrcLine> = emptyList()
    ): BestPartStart = withContext(Dispatchers.IO) {
        val cleanId = track.id.removePrefix("yt_").removePrefix("ytid://")
        val heat: Heatmap? = if (cleanId.isNotBlank()) {
            synchronized(heatmapCache) { heatmapCache[cleanId] }
                ?: InnerTubeEngine.fetchHeatmap(cleanId)?.also { h ->
                    synchronized(heatmapCache) { heatmapCache[cleanId] = h }
                }
        } else null
        calculateBestPartStart(track, lines, heat)
    }

    private fun normalize(text: String) = text.lowercase().filter { it.isLetterOrDigit() }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\BestPartCalculator.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\canvas\OpenTuneCanvas.kt =====
package com.deep.musicplayer.canvas

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class CanvasArtwork(
    val name: String? = null,
    val artist: String? = null,
    val albumId: String? = null,
    val static: String? = null,
    val animated: String? = null,
    val videoUrl: String? = null,
) {
    val preferredAnimationUrl: String?
        get() = animated?.ifBlank { null } ?: videoUrl?.ifBlank { null }
}

object OpenTuneCanvas {
    private const val TAG = "OpenTuneCanvas"
    private const val BASE_URL = "https://artwork-ArchiveTune.koiiverse.cloud/"
    private const val TTL_MS = 60_000L

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private data class CacheEntry(
        val value: CanvasArtwork?,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    suspend fun getBySongArtist(
        song: String,
        artist: String,
        storefront: String = "us",
    ): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (song.isBlank() && artist.isBlank()) return@withContext null
        val key = cacheKey("sa", song, artist, storefront)
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > System.currentTimeMillis()) return@withContext entry.value
            cache.remove(key)
        }

        val url = BASE_URL.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("s", song)
            ?.addQueryParameter("a", artist)
            ?.addQueryParameter("storefront", storefront)
            ?.build() ?: return@withContext null

        val artwork = fetchArtwork(url)
        cache[key] = CacheEntry(artwork, System.currentTimeMillis() + TTL_MS)
        artwork
    }

    suspend fun getByAlbumId(albumId: String): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (albumId.isBlank()) return@withContext null
        val key = cacheKey("id", albumId)
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > System.currentTimeMillis()) return@withContext entry.value
            cache.remove(key)
        }

        val url = BASE_URL.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("id", albumId)
            ?.build() ?: return@withContext null

        val artwork = fetchArtwork(url)
        cache[key] = CacheEntry(artwork, System.currentTimeMillis() + TTL_MS)
        artwork
    }

    suspend fun getByAlbumUrl(urlStr: String): CanvasArtwork? = withContext(Dispatchers.IO) {
        if (urlStr.isBlank()) return@withContext null
        val key = cacheKey("url", urlStr)
        cache[key]?.let { entry ->
            if (entry.expiresAtMs > System.currentTimeMillis()) return@withContext entry.value
            cache.remove(key)
        }

        val url = BASE_URL.toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("url", urlStr)
            ?.build() ?: return@withContext null

        val artwork = fetchArtwork(url)
        cache[key] = CacheEntry(artwork, System.currentTimeMillis() + TTL_MS)
        artwork
    }

    suspend fun isHealthy(): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = "$BASE_URL/health"
            val request = Request.Builder().url(url).build()
            httpClient.newCall(request).execute().use { response ->
                response.isSuccessful
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchArtwork(url: HttpUrl): CanvasArtwork? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "LyraMusic/4.1 (Android)")
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bodyStr = response.body?.string() ?: return null
                val json = JSONObject(bodyStr)
                CanvasArtwork(
                    name = json.optString("name", "").ifBlank { null },
                    artist = json.optString("artist", "").ifBlank { null },
                    albumId = json.optString("albumId", "").ifBlank { null },
                    static = json.optString("static", "").ifBlank { null },
                    animated = json.optString("animated", "").ifBlank { null },
                    videoUrl = json.optString("videoUrl", "").ifBlank { null }
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "fetchArtwork failed for $url: ${e.message}")
            null
        }
    }

    private fun cacheKey(prefix: String, vararg parts: String): String {
        val normalized = parts.joinToString("|") { it.trim().lowercase(Locale.ROOT) }
        return "$prefix|$normalized"
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\canvas\OpenTuneCanvas.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ContentSanitizer.kt =====
package com.deep.musicplayer

import android.util.Log

/**
 * ContentSanitizer - Strictly filters out explicit, adult 18+, inappropriate titles and explicit thumbnail posters.
 */
object ContentSanitizer {
    private const val TAG = "ContentSanitizer"

    // Regex matching adult/explicit/18+ title and artist keywords
    private val EXPLICIT_ADULT_REGEX = Regex(
        "(?i)\\b(18\\+|nsfw|adult|explicit|sex|sexy|hot|dirty|bikini|bhabhi|kamariya|item song|uncensored|nude|seduct|xX|xxx|erotic|boobs|ass|booty|lust|sensual hot|desi hot|bhojpuri hot|hot romance|stage show hot)\\b"
    )

    // Regex matching explicit thumbnail URLs
    private val EXPLICIT_THUMB_REGEX = Regex(
        "(?i)(18plus|adult|sexy|bikini|hot_stage|nsfw|uncensored)"
    )

    fun isSafeTrack(track: Track): Boolean {
        val text = "${track.title} ${track.artist}".lowercase()
        if (EXPLICIT_ADULT_REGEX.containsMatchIn(text)) {
            Log.d(TAG, "Filtered explicit/adult track: '${track.title}' by '${track.artist}'")
            return false
        }
        if (EXPLICIT_THUMB_REGEX.containsMatchIn(track.thumbnailUrl)) {
            Log.d(TAG, "Filtered track with explicit thumbnail: '${track.title}'")
            return false
        }
        return true
    }

    fun isSafeAlbum(album: Album): Boolean {
        val text = "${album.title} ${album.artist}".lowercase()
        if (EXPLICIT_ADULT_REGEX.containsMatchIn(text)) {
            Log.d(TAG, "Filtered explicit/adult album: '${album.title}'")
            return false
        }
        if (EXPLICIT_THUMB_REGEX.containsMatchIn(album.coverUrl)) {
            Log.d(TAG, "Filtered album with explicit cover: '${album.title}'")
            return false
        }
        return true
    }

    fun filterSafeTracks(tracks: List<Track>): List<Track> {
        return tracks.filter { isSafeTrack(it) }
    }

    fun filterSafeAlbums(albums: List<Album>): List<Album> {
        return albums.filter { isSafeAlbum(it) }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ContentSanitizer.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\innertube\HomeCache.kt =====
package com.deep.musicplayer.data.innertube

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.ContentSanitizer
import com.deep.musicplayer.LikedSongsManager
import com.deep.musicplayer.RecentlyPlayedManager
import com.deep.musicplayer.SettingsManager
import com.deep.musicplayer.Track
import com.deep.musicplayer.YouTubeRepository
import com.deep.musicplayer.data.recap.RecapRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Year
import java.util.TreeMap

object HomeCache {
    private const val TAG = "HomeCache"
    private const val MAX_AGE_MS = 30 * 60 * 1000L
    private const val FILE_NAME = "home_cache_v1.json"
    private fun currentYear(): Int = runCatching { Year.now().value }.getOrDefault(2026)

    private val REQUESTED_GENRES = listOf(
        "Chill", "Commute", "Energize", "Feel Good", "Pop",
        "Hip Hop", "K-Pop", "Hindi", "R&B", "Today's Hits"
    )

    // Dynamic chart browse targets that rotate/refresh to always get latest
    val DYNAMIC_CHART_BROWSE_IDS = listOf(
        "FEmusic_charts",
        "FEmusic_new_releases",
        "VLPL4fGSI1pDJn3-u4DAxMCEb3Rfc9vI549S", // Global Top 100
        "VLPL4fGSI1pDJn6O1LS0XSdF3RyO0T_L8371", // Top 100 Music Videos
        "VLPL4fGSI1pDJn5kI81J1FZ195F088365431", // US Top 100
        "VLPL4fGSI1pDJn5rX5f8q5G4A49qG513k9B", // India Top 100
        "VLPL4fGSI1pDJn6O3K7f_TThCjKvdUvX5A7A", // UK Top 100
        "RDCLAK5uy_kmPRB2xB29x96a0D_j80_Z61Y2G"  // Today's Biggest Hits
    )

    private val fallbackShelves = listOf(
        InnerTubeShelf(
            title = "Quick Picks",
            tracks = listOf(
                Track("yt_4NRXx6U8ABQ", "Blinding Lights", "The Weeknd", "https://i.ytimg.com/vi/4NRXx6U8ABQ/sddefault.jpg", 200000L),
                Track("yt_JGwWNGJdvx8", "Shape of You", "Ed Sheeran", "https://i.ytimg.com/vi/JGwWNGJdvx8/sddefault.jpg", 230000L)
            )
        )
    )

    // ---- Compose state: any composable reading these recomposes when they change ----
    var homeShelves by mutableStateOf<List<InnerTubeShelf>>(emptyList())
        private set
    var genreSections by mutableStateOf<Map<String, List<GenreChip>>>(emptyMap())
        private set
    var topArtists by mutableStateOf<List<ArtistResult>>(emptyList())
        private set
    var speedDialTracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var trendingSongsTracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set

    @Volatile private var loadedAtMs = 0L
    @Volatile private var gotFreshData = false
    @Volatile private var genresLoaded = false
    @Volatile private var artistsLoaded = false
    private var restored = false
    private var file: File? = null

    private val mutex = Mutex()
    private val lock = Any()
    private var publishJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Shelf "slots" keep the home order stable no matter which request finishes first:
    // 0 = charts, 1 = home feed, 10.. = requested genres, 100.. = random featured genres
    private val slots = TreeMap<Int, List<InnerTubeShelf>>()

    val isLoaded: Boolean get() = homeShelves.isNotEmpty()
    fun isStale(): Boolean = System.currentTimeMillis() - loadedAtMs > MAX_AGE_MS

    /** Call once from Application.onCreate. */
    fun init(context: Context) {
        file = File(context.applicationContext.filesDir, FILE_NAME)
    }

    /**
     * Restores the disk cache (instant UI). On cold start with existing cache, skips
     * immediate network refresh to guarantee 0 startup lag.
     */
    suspend fun load(force: Boolean = false, isColdStart: Boolean = false) {
        mutex.withLock {
            if (!restored) {
                restored = true
                withContext(Dispatchers.IO) { safe { restoreFromDisk() } }
            }
            if (isColdStart && homeShelves.isNotEmpty()) return@withLock
            if (!force && !isStale()) return@withLock

            if (force) {
                genresLoaded = false
                artistsLoaded = false
            }

            isLoading = true
            gotFreshData = false
            try {
                val region = SettingsManager.contentRegion
                val chartBrowseTarget = when (region) {
                    "US" -> "VLPL4fGSI1pDJn5kI81J1fYWK5eZRl1zJ5kK" // Global / US Top 100
                    "GB" -> "VLPL4fGSI1pDJn6O3K7f_TThCjKvdUvX5A7A" // UK Top 100
                    "IN" -> "VLPL4fGSI1pDJn5rX5f8q5G4A49qG513k9B" // India Top 100
                    else -> "FEmusic_charts"
                }

                withContext(Dispatchers.IO) {
                    // Phase 1: Local Speed Dial (instant)
                    safe { loadSpeedDial() }

                    // Phase 2: Primary Feeds (Top Charts & Today's Global Hits)
                    val y = currentYear()
                    val globalQueries = listOf("Today's Global Hits $y", "Global Top Songs $y YouTube Music", "New Pop & Viral Hits $y")
                    val hindiQueries = listOf("Bollywood Top Hits $y", "Latest Hindi Romantic & Pop $y", "India Trending Hits $y")
                    val popQueries = listOf("Billboard Hot 100 $y", "Pop Rising $y YouTube Music", "Viral Global Chart $y")

                    coroutineScope {
                        val c = launch { safe { streamInto(0, chartBrowseTarget) } }
                        val h = launch { safe { fetchTrendingPlaylistsSlot(1, "Global Hits", globalQueries.random()) } }
                        val t1 = launch { safe { fetchTrendingPlaylistsSlot(2, "Trending Playlists", "YouTube Music Today's Hits $y") } }
                        val t2 = launch { safe { fetchTrendingPlaylistsSlot(3, "Bollywood & Hindi Hits", hindiQueries.random()) } }
                        val t3 = launch { safe { fetchTrendingPlaylistsSlot(4, "Billboard & Global Pop", popQueries.random()) } }
                        c.join(); h.join(); t1.join(); t2.join(); t3.join()
                    }

                    // Phase 3: Genre Feeds
                    safe { loadGenresOnDemand() }
                }
                if (gotFreshData) loadedAtMs = System.currentTimeMillis()
                withContext(Dispatchers.IO) { safe { saveToDisk() } }
            } finally {
                publishJob?.cancel()
                val finalAll = synchronized(lock) { slots.values.flatten().distinctBy { it.title } }
                if (finalAll.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        homeShelves = finalAll
                    }
                } else if (homeShelves.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        homeShelves = fallbackShelves
                    }
                }
                withContext(Dispatchers.Main) {
                    isLoading = false
                }
            }
        }
    }

    // ---------------- loaders ----------------

    // New public method for refresh-only (e.g., pull-to-refresh)
    suspend fun refresh() {
        load(force = true, isColdStart = false)
    }

    private suspend fun loadSpeedDial() {
        val decay: List<Track> = try {
            RecapRepository.getExponentialDecaySpeedDialTracks(limit = 26)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        val combined = (decay + RecentlyPlayedManager.recentlyPlayedTracks.toList() + LikedSongsManager.likedTracks.value.toList())
            .filter { ContentSanitizer.isSafeTrack(it) }
            .distinctBy { it.id }
        if (combined.isNotEmpty()) speedDialTracks = combined.take(26)
    }

    // Lazy loader for genres – called when user scrolls to genre section
    suspend fun loadGenresOnDemand(force: Boolean = false) {
        if (!force && genresLoaded) return
        genresLoaded = true

        val sections = withTimeoutOrNull(6000L) { InnerTubeEngine.getMoodsAndGenres() } ?: return
        if (sections.isNotEmpty()) {
            genreSections = sections

            val allChips = sections.values.flatten()
            val matched = REQUESTED_GENRES.mapNotNull { req ->
                allChips.firstOrNull { it.title.contains(req, ignoreCase = true) }
            }
            val featured = (allChips - matched.toSet()).distinctBy { it.title }.shuffled().take(2)
            val targets = matched + featured

            // Load genres gradually in small chunks of 2 with a short pause between chunks for zero UI stutter
            targets.chunked(2).forEachIndexed { chunkIndex, chunk ->
                coroutineScope {
                    chunk.forEachIndexed { i, chip ->
                        val slot = 10 + (chunkIndex * 2) + i
                        launch { safe { fetchGenreSlot(slot, chip) } }
                    }
                }
                delay(150L) // Yield CPU time to main thread between genre batches
            }
        }
    }

    // Lazy loader for artists – called when user scrolls to artists section
    suspend fun loadArtistsOnDemand(force: Boolean = false) {
        if (!force && artistsLoaded) return
        artistsLoaded = true

        val names = homeShelves.flatMap { it.tracks }.map { it.artist }.distinct().take(6)
        val found = arrayOfNulls<ArtistResult>(names.size)
        coroutineScope {
            names.forEachIndexed { i, name ->
                launch {
                    safe {
                        val artist = withTimeoutOrNull(6000L) { InnerTubeEngine.searchArtists(name).firstOrNull() }
                        if (artist != null) {
                            synchronized(lock) {
                                found[i] = artist
                                topArtists = found.filterNotNull().distinctBy { it.browseId }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Publishes page by page on a first load; on a refresh it swaps the slot once at the end (no flicker). */
    private suspend fun streamInto(slot: Int, browseId: String) {
        val progressive = synchronized(lock) { slots[slot].isNullOrEmpty() }
        val acc = mutableListOf<InnerTubeShelf>()
        InnerTubeEngine.streamShelves(browseId) { page ->
            acc += page
            if (progressive) publishSlot(slot, acc.toList())
        }
        if (!progressive && acc.isNotEmpty()) publishSlot(slot, acc.toList())
    }

    private suspend fun fetchTrendingPlaylistsSlot(slot: Int, title: String, query: String) {
        val albums = withTimeoutOrNull(8000L) { YouTubeRepository.searchPlaylists(query) } ?: emptyList()
        if (albums.isNotEmpty()) {
            val tiles = albums.shuffled().take(12).map { alb ->
                PlaylistTile(
                    title = alb.title,
                    subtitle = alb.artist,
                    browseId = alb.id,
                    thumbnailUrl = alb.coverUrl
                )
            }
            publishSlot(slot, listOf(InnerTubeShelf(title = title, tracks = emptyList(), playlists = tiles)))
        }
    }

    /** Fresh trending-playlists fetcher used by MusicRepository.getTrendingYouTubePlaylists. */
    suspend fun fetchTrendingPlaylistsForCategory(categoryTitle: String, query: String): List<PlaylistTile> {
        val year = currentYear()
        val categoryMap = mapOf(
            "New Releases" to listOf(
                "Today's Global Hits $year YouTube Music",
                "Today's Global Hits ${year - 1} YouTube Music",
                "Today's New Music $year YouTube Music",
                "New Music Daily YouTube Music"
            ),
            "Trending" to listOf(
                "Today's Global Hits $year YouTube Music",
                "Today's Top Hits $year YouTube Music",
                "Top Searched Today YouTube Music",
                "Most Popular This Week $year YouTube Music",
                "Trending Now YouTube Music $year"
            )
        )
        val pool = categoryMap[categoryTitle] ?: categoryMap["Trending"] ?: listOf(query)
        return withTimeoutOrNull(8000L) { YouTubeRepository.searchPlaylists(pool.random()) }
            ?.take(12)
            ?.distinctBy { it.id }
            ?.map { album ->
                PlaylistTile(
                    title = album.title,
                    subtitle = album.artist,
                    browseId = album.id,
                    thumbnailUrl = album.coverUrl
                )
            }
            ?: emptyList()
    }

    private suspend fun fetchGenreSlot(slot: Int, chip: GenreChip) {
        val shelf = withTimeoutOrNull(8000L) { InnerTubeEngine.getGenreShelves(chip).firstOrNull() } ?: return
        publishSlot(slot, listOf(shelf))
    }

    // ---------------- publishing ----------------

    private fun publishSlot(slot: Int, shelves: List<InnerTubeShelf>) {
        synchronized(lock) {
            slots[slot] = shelves
            val all = slots.values.flatten().distinctBy { it.title }
            gotFreshData = true

            val trending = all.firstOrNull { it.title.contains("trending", ignoreCase = true) }?.tracks
                ?: all.firstOrNull { it.title.contains("chart", ignoreCase = true) }?.tracks

            publishJob?.cancel()
            publishJob = scope.launch {
                delay(300L)
                homeShelves = all
                if (!trending.isNullOrEmpty()) trendingSongsTracks = trending
            }
        }
    }

    private suspend fun safe(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Home cache step failed: ${e.message}", e)
        }
    }

    // ---------------- disk cache ----------------

    private fun trackToJson(t: Track) = JSONObject()
        .put("id", t.id).put("title", t.title).put("artist", t.artist).put("thumb", t.thumbnailUrl)

    private fun trackFromJson(o: JSONObject) = Track(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        thumbnailUrl = o.optString("thumb")
    )

    private fun shelfToJson(s: InnerTubeShelf) = JSONObject()
        .put("title", s.title)
        .put("tracks", JSONArray(s.tracks.map(::trackToJson)))
        .put("playlists", JSONArray(s.playlists.map {
            JSONObject().put("title", it.title).put("subtitle", it.subtitle)
                .put("browseId", it.browseId).put("thumb", it.thumbnailUrl)
        }))

    private fun shelfFromJson(o: JSONObject) = InnerTubeShelf(
        title = o.optString("title"),
        tracks = o.optJSONArray("tracks").mapObjects(::trackFromJson),
        playlists = o.optJSONArray("playlists").mapObjects {
            PlaylistTile(
                title = it.optString("title"),
                subtitle = it.optString("subtitle"),
                browseId = it.optString("browseId"),
                thumbnailUrl = it.optString("thumb")
            )
        }
    )

    private fun <T> JSONArray?.mapObjects(f: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return (0 until length()).map { f(getJSONObject(it)) }
    }

    private fun saveToDisk() {
        val target = file ?: return
        val root = JSONObject()
        root.put("savedAt", loadedAtMs)

        val slotsJson = JSONObject()
        synchronized(lock) {
            slots.forEach { (k, v) -> slotsJson.put(k.toString(), JSONArray(v.map(::shelfToJson))) }
        }
        root.put("slots", slotsJson)

        val genresJson = JSONObject()
        genreSections.forEach { (section, chips) ->
            genresJson.put(section, JSONArray(chips.map { chip ->
                JSONObject().put("title", chip.title).put("browseId", chip.browseId).apply {
                    chip.params?.let { put("params", it) }
                    chip.colorHex?.let { put("color", it) }
                }
            }))
        }
        root.put("genres", genresJson)
        root.put("artists", JSONArray(topArtists.map {
            JSONObject().put("browseId", it.browseId).put("name", it.name).put("thumb", it.thumbnailUrl.orEmpty())
        }))
        root.put("speedDial", JSONArray(speedDialTracks.map(::trackToJson)))

        val tmp = File(target.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(root.toString())
        tmp.renameTo(target)
    }

    private fun restoreFromDisk() {
        val src = file?.takeIf { it.exists() } ?: return
        val root = JSONObject(src.readText())

        val slotsJson = root.optJSONObject("slots")
        synchronized(lock) {
            slotsJson?.keys()?.forEach { key ->
                slots[key.toInt()] = slotsJson.getJSONArray(key).mapObjects(::shelfFromJson)
            }
            val all = slots.values.flatten().distinctBy { it.title }
            if (all.isNotEmpty()) homeShelves = all
            if (slots.keys.any { it >= 10 }) genresLoaded = true
            val trending = all.firstOrNull { it.title.contains("trending", ignoreCase = true) }?.tracks
                ?: all.firstOrNull { it.title.contains("chart", ignoreCase = true) }?.tracks
            if (!trending.isNullOrEmpty()) trendingSongsTracks = trending
        }

        root.optJSONObject("genres")?.let { g ->
            val map = LinkedHashMap<String, List<GenreChip>>()
            g.keys().forEach { section ->
                map[section] = g.getJSONArray(section).mapObjects {
                    GenreChip(
                        title = it.optString("title"),
                        browseId = it.optString("browseId"),
                        params = it.optString("params").takeIf { p -> p.isNotBlank() },
                        colorHex = it.optString("color").takeIf { c -> c.isNotBlank() }
                    )
                }
            }
            if (map.isNotEmpty()) genreSections = map
        }
        val artists = root.optJSONArray("artists").mapObjects {
            ArtistResult(browseId = it.optString("browseId"), name = it.optString("name"), thumbnailUrl = it.optString("thumb"))
        }
        if (artists.isNotEmpty()) {
            topArtists = artists
            artistsLoaded = true
        }
        val dial = root.optJSONArray("speedDial").mapObjects(::trackFromJson)
        if (dial.isNotEmpty()) speedDialTracks = dial

        // Recent disk data means no network refresh is needed on this launch
        loadedAtMs = root.optLong("savedAt", 0L)
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\innertube\HomeCache.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\data\innertube\InnerTubeCookieManager.kt =====
package com.deep.musicplayer.data.innertube

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * InnerTubeCookieManager - Manages persistent YouTube Music account cookies & session
 */
object InnerTubeCookieManager {
    private const val TAG = "InnerTubeCookieManager"
    private const val PREF_NAME = "yt_music_auth_prefs"
    private const val KEY_COOKIES = "yt_cookies_string"
    private const val KEY_USER_NAME = "yt_user_name"
    private const val KEY_IS_LOGGED_IN = "yt_is_logged_in"

    private lateinit var prefs: SharedPreferences

    var isLoggedIn by mutableStateOf(false)
        private set

    var userName by mutableStateOf<String?>(null)
        private set

    var cookieString by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val savedCookies = prefs.getString(KEY_COOKIES, null)
        val savedName = prefs.getString(KEY_USER_NAME, null)
        val loggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

        if (!savedCookies.isNullOrBlank() && loggedIn) {
            cookieString = savedCookies
            userName = savedName ?: "YouTube Music Account"
            isLoggedIn = true
            InnerTubeEngine.cookie = savedCookies
            Log.d(TAG, "Restored YouTube Music account session successfully!")
        }
    }

    fun saveSession(context: Context, cookies: String, name: String? = null) {
        if (cookies.isBlank()) return
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        val cleanName = name?.takeIf { it.isNotBlank() && it != "null" && !it.equals("null", ignoreCase = true) }
        cookieString = cookies
        userName = cleanName ?: "YouTube Music Account"
        isLoggedIn = true

        prefs.edit()
            .putString(KEY_COOKIES, cookies)
            .putString(KEY_USER_NAME, userName)
            .putBoolean(KEY_IS_LOGGED_IN, true)
            .apply()

        InnerTubeEngine.cookie = cookies
        Log.d(TAG, "Saved new YouTube Music account cookies & session!")
    }

    fun logout(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()

        cookieString = null
        userName = null
        isLoggedIn = false

        InnerTubeEngine.cookie = null
        Log.d(TAG, "Logged out of YouTube Music account")
    }

    fun hasApiSid(cookies: String): Boolean {
        return cookies.contains("SAPISID=") || cookies.contains("APISID=") || cookies.contains("LOGIN_INFO=")
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\data\innertube\InnerTubeCookieManager.kt =====

