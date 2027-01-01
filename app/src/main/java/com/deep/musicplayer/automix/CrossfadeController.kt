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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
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
    private val handoffFraction: Float = SettingsManager.handoffFraction,
    private val fallbackFadeTimeoutMs: Long = SettingsManager.fallbackFadeTimeoutMs.toLong(),
    private val targetSpeedProvider: () -> Float = { 1f },
    private val targetPitchProvider: () -> Float = { 1f }
) {
    private companion object {
        private const val TAG = "CrossfadeController"
        private const val FADE_TICK_MS = 25L
        private const val MAX_INCOMING_WAIT_MS = 10_000L
    }

    @Volatile
    var activePlayer: ExoPlayer = playerA
        private set
    var idlePlayer: ExoPlayer = playerB
        private set

    @Volatile
    var isTransitioning = false
        private set

    private var transitionGeneration = 0L
    private var transitionListener: Player.Listener? = null
    private var outgoingTransitionListener: Player.Listener? = null
    private var transitionIncoming: ExoPlayer? = null
    private var transitionOutgoing: ExoPlayer? = null
    private var fallbackFadeStartRunnable: Runnable? = null
    private var hasHandedOff = false
    private var retuneRunnable: Runnable? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    private val forwardingListeners = CopyOnWriteArraySet<Player.Listener>()

    private fun bridgeListener(deck: ExoPlayer): Player.Listener = object : Player.Listener {
        private fun active(block: Player.Listener.() -> Unit) {
            if (deck === activePlayer) {
                forwardingListeners.forEach(block)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) = active { onIsPlayingChanged(isPlaying) }
        override fun onPlaybackStateChanged(state: Int) = active { onPlaybackStateChanged(state) }
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
            active { onPlayWhenReadyChanged(playWhenReady, reason) }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) =
            active { onMediaItemTransition(mediaItem, reason) }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) = active { onPositionDiscontinuity(oldPosition, newPosition, reason) }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) =
            active { onTimelineChanged(timeline, reason) }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) =
            active { onMediaMetadataChanged(mediaMetadata) }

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

    val forwardingPlayer: Player = object : ForwardingPlayer(activePlayer) {
        override fun addListener(listener: Player.Listener) {
            forwardingListeners.add(listener)
        }

        override fun removeListener(listener: Player.Listener) {
            forwardingListeners.remove(listener)
        }

        override fun play() {
            activePlayer.play()
        }

        override fun pause() {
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

        override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
            cancelTransitionNow()
            activePlayer.seekTo(mediaItemIndex, positionMs)
        }

        override fun seekTo(positionMs: Long) {
            cancelTransitionNow()
            activePlayer.seekTo(positionMs)
        }

        override fun seekToNext() {
            cancelTransitionNow()
            onSeekToNext()
        }

        override fun seekToPrevious() {
            cancelTransitionNow()
            onSeekToPrevious()
        }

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

        override fun setMediaItems(
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ) {
            cancelTransitionNow()
            idlePlayer.stop()
            activePlayer.setMediaItems(mediaItems, startIndex, startPositionMs)
        }

        override fun addMediaItem(mediaItem: MediaItem) {
            activePlayer.addMediaItem(mediaItem)
        }

        override fun addMediaItem(index: Int, mediaItem: MediaItem) {
            activePlayer.addMediaItem(index, mediaItem)
        }

        override fun addMediaItems(mediaItems: MutableList<MediaItem>) {
            activePlayer.addMediaItems(mediaItems)
        }

        override fun addMediaItems(index: Int, mediaItems: MutableList<MediaItem>) {
            activePlayer.addMediaItems(index, mediaItems)
        }

        override fun removeMediaItem(index: Int) {
            activePlayer.removeMediaItem(index)
        }

        override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
            activePlayer.removeMediaItems(fromIndex, toIndex)
        }

        override fun moveMediaItem(currentIndex: Int, newIndex: Int) {
            activePlayer.moveMediaItem(currentIndex, newIndex)
        }

        override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
            activePlayer.moveMediaItems(fromIndex, toIndex, newIndex)
        }

        override fun clearMediaItems() {
            cancelTransitionNow()
            idlePlayer.stop()
            activePlayer.clearMediaItems()
        }

        override fun seekToDefaultPosition() {
            cancelTransitionNow()
            activePlayer.seekToDefaultPosition()
        }

        override fun seekToDefaultPosition(mediaItemIndex: Int) {
            cancelTransitionNow()
            activePlayer.seekToDefaultPosition(mediaItemIndex)
        }

        override fun setPlayWhenReady(playWhenReady: Boolean) {
            activePlayer.playWhenReady = playWhenReady
        }

        override fun getPlayWhenReady(): Boolean = activePlayer.playWhenReady

        override fun getPlaybackState(): Int = activePlayer.playbackState

        override fun isPlaying(): Boolean = activePlayer.isPlaying

        override fun setRepeatMode(repeatMode: Int) {
            activePlayer.repeatMode = repeatMode
        }

        override fun getRepeatMode(): Int = activePlayer.repeatMode

        override fun getPlaybackParameters(): PlaybackParameters = activePlayer.playbackParameters

        override fun getPlayerError(): PlaybackException? = activePlayer.playerError

        override fun getCurrentTimeline(): Timeline = activePlayer.currentTimeline

        override fun getCurrentMediaItem(): MediaItem? = activePlayer.currentMediaItem

        override fun isCommandAvailable(command: Int): Boolean =
            activePlayer.isCommandAvailable(command)

        override fun getAvailableCommands(): Player.Commands = activePlayer.availableCommands

        override fun getMediaItemCount(): Int = activePlayer.mediaItemCount

        override fun getCurrentMediaItemIndex(): Int = activePlayer.currentMediaItemIndex

        override fun getPlaybackSuppressionReason(): Int = activePlayer.playbackSuppressionReason

        override fun getCurrentPosition(): Long = activePlayer.currentPosition

        override fun getDuration(): Long = activePlayer.duration

        override fun getBufferedPosition(): Long = activePlayer.bufferedPosition

        override fun getTotalBufferedDuration(): Long = activePlayer.totalBufferedDuration

        override fun getContentPosition(): Long = activePlayer.contentPosition

        override fun getCurrentPeriodIndex(): Int = activePlayer.currentPeriodIndex

        override fun hasNextMediaItem(): Boolean = activePlayer.hasNextMediaItem()

        override fun hasPreviousMediaItem(): Boolean = activePlayer.hasPreviousMediaItem()

        override fun isLoading(): Boolean = activePlayer.isLoading

        override fun getShuffleModeEnabled(): Boolean = activePlayer.shuffleModeEnabled

        override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
            activePlayer.shuffleModeEnabled = shuffleModeEnabled
        }
    }

    private var fadeTicker: Runnable? = null

    private fun cancelFadeTicker() {
        fadeTicker?.let { mainHandler.removeCallbacks(it) }
        fadeTicker = null
        TransitionFilters.setCutoff(playerA, 0f)
        TransitionFilters.setCutoff(playerB, 0f)
    }

    private fun smoothStep(edge0: Double, edge1: Double, x: Double): Double {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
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
                    incoming.playbackParameters = PlaybackParameters(
                        targetSpeedProvider().coerceIn(0.5f, 2.0f),
                        targetPitchProvider().coerceIn(0.5f, 2.0f)
                    )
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
        val result = AtomicBoolean(false)
        val timedOut = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        mainHandler.post {
            if (!timedOut.get()) {
                result.set(activate())
            }
            latch.countDown()
        }
        val completed = runCatching { latch.await(250L, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        if (!completed) {
            timedOut.set(true)
            return false
        }
        return result.get()
    }

    fun cancelTransition() {
        runOnMain(::cancelTransitionNow)
    }

    fun prepareIncoming(
        nextMediaItem: MediaItem,
        plan: TransitionPlan,
        fadeCurve: FadeCurve = FadeCurve.EASE_IN_OUT,
        startCueMs: Long = 0L,
    ) {
        runOnMain {
            val incPlayer = idlePlayer
            if (incPlayer.currentMediaItem?.mediaId == nextMediaItem.mediaId &&
                incPlayer.playbackState == Player.STATE_READY
            ) {
                return@runOnMain
            }
            incPlayer.volume = 0f
            incPlayer.playbackParameters = PlaybackParameters(
                plan.incomingPlaybackRate.toFloat().coerceIn(0.92f, 1.08f),
                1.0f
            )
            incPlayer.setMediaItem(nextMediaItem, startCueMs)
            incPlayer.seekTo(startCueMs)
            incPlayer.prepare()
        }
    }

    fun startTransition(
        nextTrack: Track,
        nextMediaItem: MediaItem,
        plan: TransitionPlan,
        trackDurationMs: Long,
        fadeCurve: FadeCurve = FadeCurve.EASE_IN_OUT,
        startCueMs: Long = 0L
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
                    incPlayer.setMediaItem(nextMediaItem, startCueMs)
                    incPlayer.prepare()
                } else {
                    incPlayer.seekTo(startCueMs)
                }
                incPlayer.play()
                beginFadeWhenReady()

                val fallback = object : Runnable {
                    private var waitedMs = 0L
                    override fun run() {
                        if (generation != transitionGeneration) return
                        if (fadeTicker != null) return
                        if (!isTransitioning) return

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

                val swap = smoothStep(0.40, 0.60, t).toFloat()
                TransitionFilters.setCutoff(outPlayer, 20f + 300f * swap)
                TransitionFilters.setCutoff(incPlayer, 320f - 300f * swap)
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

        val targetSpeed = targetSpeedProvider().coerceIn(0.5f, 2.0f)
        val targetPitch = targetPitchProvider().coerceIn(0.5f, 2.0f)
        smoothRetuneTo(incomingPlayer, planRate, target = targetSpeed, targetPitch = targetPitch)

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
        forwardingListeners.forEach {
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

    private fun cancelTransitionNow() {
        transitionGeneration++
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
            val restoreParams = PlaybackParameters(
                targetSpeedProvider().coerceIn(0.5f, 2.0f),
                targetPitchProvider().coerceIn(0.5f, 2.0f)
            )
            if (hasHandedOff) {
                outgoing?.stop()
                incoming?.volume = 1f
                incoming?.playbackParameters = restoreParams
            } else {
                incoming?.stop()
                incoming?.playbackParameters = restoreParams
                incoming?.volume = 1f
                outgoing?.playbackParameters = restoreParams
            }
            outgoing?.volume = 1f
            isTransitioning = false
        }
        transitionOutgoing = null
        transitionIncoming = null
        hasHandedOff = false
    }

    private fun smoothRetuneTo(
        player: ExoPlayer,
        fromRate: Float,
        target: Float,
        targetPitch: Float = 1f,
        durationMs: Long = 300L
    ) {
        retuneRunnable?.let { mainHandler.removeCallbacks(it) }
        retuneRunnable = null

        if (abs(fromRate - target) < 1e-4) {
            player.playbackParameters = PlaybackParameters(target, targetPitch)
            return
        }
        val expectedGeneration = transitionGeneration
        val start = SystemClock.elapsedRealtime()
        val runnable = object : Runnable {
            override fun run() {
                if (expectedGeneration != transitionGeneration || retuneRunnable !== this) return
                val elapsed = SystemClock.elapsedRealtime() - start
                val t = (elapsed.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0)
                val rate = fromRate + (target - fromRate) * easeInOut(t)
                player.playbackParameters = PlaybackParameters(rate.toFloat(), targetPitch)
                if (t < 1.0) {
                    mainHandler.postDelayed(this, 16L)
                } else {
                    retuneRunnable = null
                    player.playbackParameters = PlaybackParameters(target, targetPitch)
                }
            }
        }
        retuneRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun easeInOut(t: Double): Double =
        if (t < 0.5) 2.0 * t * t else -1.0 + (4.0 - 2.0 * t) * t

    private fun notifyDeckSwapped() {
        val oldItem = idlePlayer.currentMediaItem
        val newItem = activePlayer.currentMediaItem

        val reason = Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
        forwardingListeners.forEach { listener ->
            listener.onMediaItemTransition(newItem, reason)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}