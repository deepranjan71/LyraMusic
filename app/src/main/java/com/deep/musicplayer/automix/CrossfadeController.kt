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
