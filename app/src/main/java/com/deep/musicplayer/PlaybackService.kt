package com.deep.musicplayer

import com.deep.musicplayer.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.snapshotFlow
import com.deep.musicplayer.automix.BestPartAutomixManager
import com.deep.musicplayer.automix.FilterTransitionVariant
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaStyleNotificationHelper
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.deep.musicplayer.automix.*
import com.deep.musicplayer.lyrics.EnhancedLrcParser
import com.deep.musicplayer.data.innertube.PlaybackTracker
import com.deep.musicplayer.data.recap.RecapRepository
import com.deep.musicplayer.widget.MusicAppWidgetProvider
import com.deep.musicplayer.data.innertube.InnerTubeCookieManager
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.SettableFuture
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Network
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import android.media.AudioManager
import android.media.AudioFocusRequest
import android.media.AudioAttributes as AndroidAudioAttributes

private const val ACTION_SHUFFLE_QUEUE = "com.deep.musicplayer.ACTION_SHUFFLE_QUEUE"
private const val ACTION_TOGGLE_LIKE = "com.deep.musicplayer.ACTION_TOGGLE_LIKE"
private const val ACTION_CYCLE_REPEAT = "com.deep.musicplayer.ACTION_CYCLE_REPEAT"
private const val ACTION_TOGGLE_EQ = "com.deep.musicplayer.ACTION_TOGGLE_EQ"

@UnstableApi
class PlaybackService : MediaLibraryService() {
    private var mediaSession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private var idleDeck: ExoPlayer? = null
    private var crossfadeController: CrossfadeController? = null

    @Volatile private var resumeWhenOnline = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Log.d("PlaybackService", "Network onAvailable: resuming playback if pending (resumeWhenOnline=$resumeWhenOnline)")
            handler.post {
                if (!resumeWhenOnline) return@post
                resumeWhenOnline = false
                val track = QueueManager.currentTrack ?: return@post
                val player = exoPlayer ?: return@post
                if (!player.playWhenReady) return@post
                val pos = player.currentPosition
                YouTubeRepository.invalidateStream(track.id)
                try {
                    player.setMediaItem(buildMediaItem(track), pos)
                    player.prepare()
                    player.play()
                } catch (e: Exception) {
                    Log.w("PlaybackService", "Network recovery resume error: ${e.message}")
                }
            }
        }

        override fun onLost(network: Network) {
            super.onLost(network)
            val wasPlaying = exoPlayer?.playWhenReady == true
            Log.i("PlaybackService", "Network lost: marking resumeWhenOnline = $wasPlaying")
            resumeWhenOnline = wasPlaying
        }
    }

    private fun applySkipSilence() {
        val on = SettingsManager.skipSilence && !SettingsManager.isAutomixEnabled
        exoPlayer?.skipSilenceEnabled = on
        idleDeck?.skipSilenceEnabled = on
    }

    private val handler = Handler(Looper.getMainLooper())
    private var transitionMsg: PlayerMessage? = null
    private var scheduledFor: String? = null
    private var lastAutomixTrackId: String? = null
    private val incomingTransitionRetries = mutableMapOf<String, Int>()

    private var userSpeed = 1.0f
    private var userPitch = 1.0f

    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main)
    private var playTrackJob: Job? = null

    private val vocalProcessors = mutableListOf<VocalAttenuatorAudioProcessor>()
    private val analysisProcessors = mutableMapOf<ExoPlayer, TrackAnalysisAudioProcessor>()
    private lateinit var media3AudioAttributes: Media3AudioAttributes
    private lateinit var mediaSourceFactory: DefaultMediaSourceFactory

    private val sessionCallback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_SHUFFLE_QUEUE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(ACTION_TOGGLE_EQ, Bundle.EMPTY))
                .build()

            val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(Player.COMMAND_PLAY_PAUSE)
                .add(Player.COMMAND_SET_SHUFFLE_MODE)
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .setCustomLayout(buildCustomLayout())
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_SHUFFLE_QUEUE -> {
                    // Toggle: keeps the current song playing and reorders only what comes next.
                    QueueManager.toggleShuffle()
                    prefetchUpcomingTracks()
                }
                ACTION_TOGGLE_LIKE -> QueueManager.currentTrack?.let { LikedSongsManager.toggleLike(it) }
                ACTION_CYCLE_REPEAT -> QueueManager.cycleRepeatMode()
                ACTION_TOGGLE_EQ -> {
                    if (!EqualizerManager.isEnabled) {
                        EqualizerManager.isEnabled = true
                        EqualizerManager.applyPreset(EqualizerManager.selectedPreset)
                    } else {
                        val presets = listOf("Flat / Reference", "Bass Boost", "Electronic / EDM", "Hip-Hop / Rap", "Rock / Metal", "Pop / Commercial")
                        val currentIndex = presets.indexOf(EqualizerManager.selectedPreset)
                        if (currentIndex == -1 || currentIndex == presets.lastIndex) {
                            EqualizerManager.isEnabled = false
                        } else {
                            EqualizerManager.applyPreset(presets[currentIndex + 1])
                        }
                    }
                }
                else -> return super.onCustomCommand(session, controller, customCommand, args)
            }
            updateCustomLayout()
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        @Suppress("DEPRECATION")
        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int
        ): Int {
            return super.onPlayerCommandRequest(session, controller, playerCommand)
        }

        // ---------------------------------------------------------------------------------
        // Android Auto / MediaBrowser library. The browse tree lives in AndroidAutoLibrary.
        // ---------------------------------------------------------------------------------

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = if (params?.isRecent == true) {
                AndroidAutoLibrary.recentRootItem()
            } else {
                AndroidAutoLibrary.rootItem()
            }
            return Futures.immediateFuture(LibraryResult.ofItem(root, AndroidAutoLibrary.rootParams()))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryFuture {
            ensureLibraryDataLoaded()
            val children = AndroidAutoLibrary.children(parentId)
                ?: return@libraryFuture LibraryResult.ofError<ImmutableList<MediaItem>>(
                    LibraryResult.RESULT_ERROR_BAD_VALUE
                )
            LibraryResult.ofItemList(
                ImmutableList.copyOf(AndroidAutoLibrary.paginate(children, page, pageSize)),
                params
            )
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = libraryFuture {
            ensureLibraryDataLoaded()
            val item = AndroidAutoLibrary.item(mediaId)
                ?: return@libraryFuture LibraryResult.ofError<MediaItem>(LibraryResult.RESULT_ERROR_BAD_VALUE)
            LibraryResult.ofItem(item, null)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> = libraryFuture {
            ensureLibraryDataLoaded()
            val results = AndroidAutoLibrary.search(query)
            session.notifySearchResultChanged(browser, query, results.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryFuture {
            ensureLibraryDataLoaded()
            AndroidAutoLibrary.search(query)
            LibraryResult.ofItemList(
                ImmutableList.copyOf(
                    AndroidAutoLibrary.paginate(AndroidAutoLibrary.searchResultItems(), page, pageSize)
                ),
                params
            )
        }

        /**
         * Called when a car / Assistant / Bluetooth client asks to play something. Browse items
         * carry no stream URI (it is resolved lazily by the ResolvingDataSource), so the queue
         * is rebuilt here from the item's context and the real MediaItem is handed back.
         * Anything that is not an Android Auto request (e.g. the in-app controller) is left to
         * the default behaviour.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val first = mediaItems.firstOrNull()
            if (first == null || !AndroidAutoLibrary.isLibraryRequest(first)) {
                return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            }
            return futureOf {
                ensureLibraryDataLoaded()
                val request = AndroidAutoLibrary.resolvePlay(first)
                    ?: throw UnsupportedOperationException("Nothing to play for '${first.mediaId}'")
                QueueManager.setQueue(request.queue, request.startIndex, request.title)
                val track = QueueManager.currentTrack
                    ?: throw IllegalStateException("Queue is empty after resolving '${first.mediaId}'")
                RecentlyPlayedManager.addTrack(track)
                MediaSession.MediaItemsWithStartPosition(listOf(buildMediaItem(track)), 0, 0L)
            }
        }
    }

    // ---- Android Auto plumbing ------------------------------------------------------------

    /** Like / shuffle / repeat buttons on the car's now-playing screen, reflecting live state. */
    private fun buildCustomLayout(): List<CommandButton> {
        val track = QueueManager.currentTrack
        val liked = track != null && LikedSongsManager.isLiked(track)
        val like = CommandButton.Builder()
            .setDisplayName(if (liked) "Unlike" else "Like")
            .setIconResId(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
            .build()
        val shuffle = CommandButton.Builder()
            .setDisplayName(if (QueueManager.isShuffleEnabled) "Shuffle on" else "Shuffle off")
            .setIconResId(R.drawable.ic_shuffle)
            .setSessionCommand(SessionCommand(ACTION_SHUFFLE_QUEUE, Bundle.EMPTY))
            .build()
        val repeatName = when (QueueManager.repeatMode) {
            1 -> "Repeat all"
            2 -> "Repeat one"
            else -> "Repeat off"
        }
        val repeat = CommandButton.Builder()
            .setDisplayName(repeatName)
            .setIconResId(R.drawable.ic_shuffle)
            .setSessionCommand(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
            .build()
        val eqStatusName = if (EqualizerManager.isEnabled) "EQ: ${EqualizerManager.selectedPreset}" else "EQ: Off"
        val eqButton = CommandButton.Builder()
            .setDisplayName(eqStatusName)
            .setIconResId(R.drawable.ic_waveform_equalizer)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_EQ, Bundle.EMPTY))
            .build()
        return listOf(like, shuffle, repeat, eqButton)
    }

    private fun updateCustomLayout() {
        mediaSession?.setCustomLayout(buildCustomLayout())
    }

    @Volatile private var libraryDataLoaded = false

    /**
     * A car can cold-start this process by binding to the service, before the app's own
     * (asynchronous) manager initialisation in MusicApp has finished. These calls only reload
     * data that is persisted synchronously, so running them again is harmless.
     */
    private suspend fun ensureLibraryDataLoaded() {
        if (libraryDataLoaded) return
        withContext(Dispatchers.IO) {
            val app = applicationContext
            InnerTubeCookieManager.init(app)
            LikedSongsManager.init(app)
            DownloadedSongsManager.init(app)
            PlaylistManager.init(app)
            RecentlyPlayedManager.init(app)
        }
        libraryDataLoaded = true
    }

    /** Runs [block] on the main-thread scope and exposes the result as a ListenableFuture. */
    private fun <T> futureOf(block: suspend () -> T): ListenableFuture<T> {
        val future = SettableFuture.create<T>()
        val job = serviceScope.launch {
            try {
                future.set(block())
            } catch (e: CancellationException) {
                future.cancel(false)
                throw e
            } catch (e: Exception) {
                Log.w("PlaybackService", "Library request failed: ${e.message}")
                future.setException(e)
            }
        }
        future.addListener({ if (future.isCancelled) job.cancel() }, MoreExecutors.directExecutor())
        return future
    }

    /** Like [futureOf] but turns any failure into a LibraryResult error instead of an exception. */
    private fun <T> libraryFuture(block: suspend () -> LibraryResult<T>): ListenableFuture<LibraryResult<T>> =
        futureOf {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PlaybackService", "Library call failed: ${e.message}")
                @Suppress("UNCHECKED_CAST")
                (LibraryResult.ofError<Nothing>(LibraryResult.RESULT_ERROR_UNKNOWN) as LibraryResult<T>)
            }
        }

    /**
     * Sits in front of the crossfade player. The session (Android Auto, Assistant, in-app
     * fallback) calls setMediaItem(s) + prepare() + play(); we send that through
     * [playTrackFromService] so the right deck, crossfade state, recap logging and prefetch
     * all behave exactly as when the app itself starts a track.
     *
     * The queue is always set up before the session reaches the player, so the item being
     * set is simply QueueManager.currentTrack. Anything else is passed through unchanged.
     */
    private inner class QueueAwarePlayer(player: Player) : ForwardingPlayer(player) {
        private fun startQueueTrack(items: List<MediaItem>): Boolean {
            val item = items.firstOrNull() ?: return false
            val track = QueueManager.currentTrack ?: return false
            if (track.id != item.mediaId) return false
            playTrackFromService(track, item, forceImmediate = !SettingsManager.isAutomixEnabled)
            return true
        }

        override fun setMediaItem(mediaItem: MediaItem) {
            if (!startQueueTrack(listOf(mediaItem))) super.setMediaItem(mediaItem)
        }

        override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
            if (!startQueueTrack(listOf(mediaItem))) super.setMediaItem(mediaItem, startPositionMs)
        }

        override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
            if (!startQueueTrack(listOf(mediaItem))) super.setMediaItem(mediaItem, resetPosition)
        }

        override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
            if (!startQueueTrack(mediaItems)) super.setMediaItems(mediaItems)
        }

        override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
            if (!startQueueTrack(mediaItems)) super.setMediaItems(mediaItems, resetPosition)
        }

        override fun setMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) {
            if (!startQueueTrack(mediaItems)) super.setMediaItems(mediaItems, startIndex, startPositionMs)
        }

        override fun prepare() {
            // The session calls prepare() right after setMediaItem(s). A start request is
            // still queued on the main thread at that moment, and preparing the deck while it
            // is empty would put it straight into STATE_ENDED, which the deck listener treats
            // as "song finished" and skips to the next track.
            if (playTrackJob?.isActive == true) return
            super.prepare()
        }

        private fun hasQueueNext(): Boolean =
            QueueManager.repeatMode != 0 || QueueManager.currentIndex < QueueManager.currentQueue.lastIndex

        private fun hasQueuePrevious(): Boolean =
            QueueManager.repeatMode != 0 || QueueManager.currentIndex > 0 || currentPosition > 3_000L

        override fun hasNextMediaItem(): Boolean = hasQueueNext() || super.hasNextMediaItem()

        override fun hasPreviousMediaItem(): Boolean = hasQueuePrevious() || super.hasPreviousMediaItem()

        override fun isCommandAvailable(command: Int): Boolean = when (command) {
            COMMAND_SEEK_TO_NEXT,
            COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> hasQueueNext()
            COMMAND_SEEK_TO_PREVIOUS,
            COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> hasQueuePrevious()
            else -> super.isCommandAvailable(command)
        }

        override fun getAvailableCommands(): Player.Commands {
            val base = super.getAvailableCommands().buildUpon()
            if (hasQueueNext()) {
                base.add(COMMAND_SEEK_TO_NEXT).add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            }
            if (hasQueuePrevious()) {
                base.add(COMMAND_SEEK_TO_PREVIOUS).add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            }
            return base.build()
        }

        override fun seekTo(positionMs: Long) {
            if (crossfadeController?.isTransitioning == true) {
                cancelCrossfade()
                idleDeck?.stop()
            }
            super.seekTo(positionMs)
        }

        override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
            if (crossfadeController?.isTransitioning == true) {
                cancelCrossfade()
                idleDeck?.stop()
            }
            super.seekTo(mediaItemIndex, positionMs)
        }

        override fun seekToNext() {
            cancelCrossfade()
            idleDeck?.stop()
            QueueManager.moveToNext()?.let { playTrackFromService(it, forceImmediate = !SettingsManager.isAutomixEnabled) }
        }

        override fun seekToPrevious() {
            cancelCrossfade()
            idleDeck?.stop()
            QueueManager.moveToPrevious()?.let { playTrackFromService(it, forceImmediate = !SettingsManager.isAutomixEnabled) }
        }
    }

    private fun newLoadControl(): DefaultLoadControl {
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 10_000,
                /* maxBufferMs = */ 30_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .setBackBuffer(30_000, true)
            .build()
    }

    private fun buildDeck(handleAudioFocus: Boolean): ExoPlayer {
        val vocalProcessor = VocalAttenuatorAudioProcessor()
        vocalProcessors.add(vocalProcessor)
        val analysisProcessor = TrackAnalysisAudioProcessor {
            handler.post { maybeScheduleAutomix() }
        }

        val filterProcessor = TransitionFilterProcessor()
        val customAudioSink = DefaultAudioSink.Builder(this)
            .setAudioProcessors(arrayOf(vocalProcessor, analysisProcessor, filterProcessor))
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return customAudioSink
            }
        }

        val deck = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(newLoadControl())
            .setAudioAttributes(media3AudioAttributes, handleAudioFocus)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        analysisProcessors[deck] = analysisProcessor
        TransitionFilters.register(deck, filterProcessor)
        deck.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        deck.addListener(deckListener(deck))
        return deck
    }

    private fun deckListener(deck: ExoPlayer) = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (deck !== exoPlayer) return
            if (crossfadeController?.isTransitioning == true) {
                crossfadeController?.cancelTransition()
            }
            cancelPendingTransition()
            val trackId = mediaItem?.mediaId ?: return
            val track = QueueManager.currentQueue.firstOrNull { it.id == trackId }
                ?: QueueManager.currentTrack?.takeIf { it.id == trackId }
            analysisProcessors[deck]?.setTrack(
                trackId,
                track?.durationMs?.takeIf { it > 0L } ?: deck.duration.coerceAtLeast(0L),
                deck.currentPosition
            )
            prefetchUpcomingTracks()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (deck !== exoPlayer) return
            val activeTrack = QueueManager.currentTrack
            if (activeTrack != null) {
                QueuePersistenceHelper.saveQueueState(
                    this@PlaybackService,
                    QueueManager.currentQueue,
                    QueueManager.currentIndex,
                    deck.currentPosition
                )
            }

            if (playbackState == Player.STATE_READY) {
                maybeScheduleAutomix()
            } else if (playbackState == Player.STATE_ENDED) {
                if (crossfadeController?.isTransitioning == true) return
                val activeTrackEnded = QueueManager.currentTrack
                if (activeTrackEnded != null) {
                    serviceScope.launch {
                        RecapRepository.logTrackListening(activeTrackEnded, activeTrackEnded.durationMs.coerceAtLeast(30000L))
                    }
                }
                val nextTrack = QueueManager.moveToNext()
                if (nextTrack != null) {
                    if (SettingsManager.isAutomixEnabled) {
                        val mediaItem = buildMediaItem(nextTrack)
                        crossfadeController?.startTransition(
                            nextTrack = nextTrack,
                            nextMediaItem = mediaItem,
                            plan = TransitionPlan(
                                transitionStyle = TransitionStyle.DJ_BLEND,
                                fadeSeconds = SettingsManager.crossfadeDurationSec.toDouble().coerceIn(3.0, 8.0)
                            ),
                            trackDurationMs = nextTrack.durationMs
                        )
                    } else if (crossfadeController?.activatePreparedTrack(nextTrack) != true) {
                        playTrackFromService(nextTrack)
                    }
                }
            }
        }

        private var trackErrorRetryCount = 0
        private var lastFailedTrackId: String? = null

        override fun onPlayerError(error: PlaybackException) {
            if (deck !== exoPlayer) {
                deck.currentMediaItem?.mediaId
                    ?.let(YouTubeRepository::invalidateStream)
                return
            }
            Log.w("PlaybackService", "ExoPlayer error (${error.errorCodeName}): ${error.message}")
            val currentTrack = QueueManager.currentTrack
            if (currentTrack != null) {
                resumeWhenOnline = deck.playWhenReady
                if (lastFailedTrackId == currentTrack.id) {
                    trackErrorRetryCount++
                } else {
                    lastFailedTrackId = currentTrack.id
                    trackErrorRetryCount = 1
                }

                val retryable = error.errorCode in 2000..2999 ||
                        error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED

                if (trackErrorRetryCount <= 5 && retryable) {
                    val currentPos = deck.currentPosition
                    val delayMs = (1000L * trackErrorRetryCount).coerceAtMost(8000L)
                    serviceScope.launch {
                        delay(delayMs)
                        if (QueueManager.currentTrack?.id != currentTrack.id) return@launch
                        YouTubeRepository.invalidateStream(currentTrack.id)
                        try {
                            exoPlayer?.setMediaItem(buildMediaItem(currentTrack), currentPos)
                            exoPlayer?.prepare()
                            exoPlayer?.play()
                        } catch (e: Exception) {
                            Log.w("PlaybackService", "Retry failed to start: ${e.message}")
                        }
                    }
                } else {
                    trackErrorRetryCount = 0
                    val online = isDeviceOnline()
                    Log.w("PlaybackService", "Giving up on '${currentTrack.title}' (online=$online)")
                    if (consecutiveErrorSkips < 5) {
                        consecutiveErrorSkips++
                        val next = QueueManager.moveToNext()
                        if (next != null) {
                            playTrackFromService(next, forceImmediate = true)
                            return
                        }
                    }
                }
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                EqualizerManager.attachToAudioSession(audioSessionId)
                EqStudioDsp.attachToSession(audioSessionId)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (deck !== exoPlayer) return
            if (isPlaying) consecutiveErrorSkips = 0
            MusicAppWidgetProvider.isPlaying = isPlaying
            MusicAppWidgetProvider.currentPositionMs = deck.currentPosition
            MusicAppWidgetProvider.totalDurationMs = deck.duration.coerceAtLeast(0L)
            MusicAppWidgetProvider.updateAllWidgets(this@PlaybackService)
            updateCustomLayout()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (deck !== exoPlayer) return
            Log.i(
                "PlaybackService",
                "playWhenReady=$playWhenReady reason=$reason state=${deck.playbackState} suppression=${deck.playbackSuppressionReason}"
            )
            if (playWhenReady) {
                val sessionId = deck.audioSessionId
                EqualizerManager.attachToAudioSession(if (sessionId != C.AUDIO_SESSION_ID_UNSET) sessionId else 0)
                EqStudioDsp.attachToSession(sessionId)
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (deck === exoPlayer) {
                Log.i(
                    "PlaybackService",
                    "playbackSuppressionReason=$playbackSuppressionReason playWhenReady=${deck.playWhenReady}"
                )
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (deck !== exoPlayer) return
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                if (newPosition.positionMs == 0L && oldPosition.positionMs > 2_000L) {
                    // Guard against spurious reset-to-zero callbacks during range refreshes
                    return
                }
                QueueManager.currentTrack?.let { track ->
                    analysisProcessors[deck]?.setTrack(
                        track.id,
                        track.durationMs,
                        newPosition.positionMs
                    )
                }
                cancelPendingTransition()
                maybeScheduleAutomix()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeServiceInstance = this
        // A car can start this process by binding to the service; make sure the settings read
        // below (automix, crossfade handoff, skip silence) are loaded before first use.
        SettingsManager.init(applicationContext)
        EqualizerManager.init(this)
        EqStudioDsp.init(this)
        AnalysisCache.init(this)

        media3AudioAttributes = Media3AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val powerManager = getSystemService(POWER_SERVICE) as? PowerManager
        try {
            wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Lyra:AudioPlaybackWakeLock")
        } catch (e: Exception) {
            Log.w("PlaybackService", "WakeLock creation error: ${e.message}")
        }

        // Restore the last playback session from disk (if any).
        val resume = ResumeTracker.load(this) ?: run {
            Log.d("PlaybackService", "No resume snapshot; starting fresh")
        }

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; Quest 3)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(8_000)

        val upstreamDataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)

        val streamHeadersMap = ConcurrentHashMap<String, Map<String, String>>()

        val resolvingDataSourceFactory = ResolvingDataSource.Factory(
            upstreamDataSourceFactory,
            object : ResolvingDataSource.Resolver {
                override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                    val uriStr = dataSpec.uri.toString()
                    val videoId = when {
                        uriStr.startsWith("ytid://") -> uriStr.removePrefix("ytid://")
                        uriStr.startsWith("yt_") -> uriStr.removePrefix("yt_")
                        uriStr.startsWith("spotify_") -> uriStr
                        !uriStr.startsWith("http://") && !uriStr.startsWith("https://") && !uriStr.startsWith("content://") && !uriStr.startsWith("file://") && uriStr.isNotBlank() -> uriStr
                        else -> null
                    }
                    if (videoId != null) {
                        var resolvedStream = runBlocking {
                            withTimeoutOrNull(15_000L) {
                                YouTubeRepository.resolveStreamDetails(videoId)
                            }
                        }
                        if (resolvedStream == null || resolvedStream.url.isBlank()) {
                            YouTubeRepository.invalidateStream(videoId)
                            resolvedStream = runBlocking {
                                withTimeoutOrNull(15_000L) {
                                    YouTubeRepository.resolveStreamDetails(videoId)
                                }
                            }
                        }
                        if (resolvedStream != null && resolvedStream.url.isNotBlank()) {
                            streamHeadersMap[resolvedStream.url] = resolvedStream.headers
                            return dataSpec.buildUpon()
                                .setUri(Uri.parse(resolvedStream.url))
                                .setHttpRequestHeaders(dataSpec.httpRequestHeaders + resolvedStream.headers)
                                .build()
                        } else {
                            val currTrack = QueueManager.currentTrack
                            if (currTrack != null) {
                                val localFile = DownloadedSongsManager.getLocalTrackFile(this@PlaybackService, currTrack)
                                if (localFile != null && localFile.exists() && localFile.length() > 0) {
                                    return dataSpec.buildUpon()
                                        .setUri(Uri.fromFile(localFile))
                                        .build()
                                }
                            }
                            throw IOException("Unable to resolve stream URL for video $videoId (offline or stream unavailable)")
                        }
                    }
                    val cachedHeaders = streamHeadersMap[uriStr]
                    if (!cachedHeaders.isNullOrEmpty()) {
                        return dataSpec.buildUpon()
                            .setHttpRequestHeaders(dataSpec.httpRequestHeaders + cachedHeaders)
                            .build()
                    }
                    return dataSpec
                }
            }
        )

        mediaSourceFactory = DefaultMediaSourceFactory(resolvingDataSourceFactory)

        val deckA = buildDeck(true)
        val deckB = buildDeck(false)

        val controller = CrossfadeController(
            playerA = deckA,
            playerB = deckB,
            onTrackSwapped = { newTrack ->
                incomingTransitionRetries.remove(newTrack.id)
                QueueManager.jumpToTrack(newTrack)
                exoPlayer = crossfadeController?.activePlayer
                idleDeck = crossfadeController?.idlePlayer
                idleDeck?.setAudioAttributes(media3AudioAttributes, false)
                exoPlayer?.setAudioAttributes(media3AudioAttributes, true)
                EqualizerManager.attachToAudioSession(exoPlayer?.audioSessionId ?: 0)
                EqStudioDsp.attachToSession(exoPlayer?.audioSessionId ?: 0)
                onTrackBecameActive(newTrack)
                prefetchUpcomingTracks()
            },
            onTransitionFinished = { handler.post { maybeScheduleAutomix() } },
            onIncomingFailure = { track, error ->
                val retryable = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                if (retryable) {
                    YouTubeRepository.invalidateStream(track.id)
                }

                val attempts = incomingTransitionRetries[track.id] ?: 0
                if (retryable && attempts < MAX_INCOMING_TRANSITION_RETRIES) {
                    incomingTransitionRetries[track.id] = attempts + 1
                    cancelPendingTransition()
                    handler.postDelayed({
                        if (QueueManager.peekNext()?.id == track.id) {
                            maybeScheduleAutomix()
                        }
                    }, INCOMING_TRANSITION_RETRY_DELAY_MS)
                } else {
                    cancelPendingTransition()
                    Log.w(
                        "PlaybackService",
                        "Not retrying incoming transition for '${track.title}' " +
                                "(retryable=$retryable attempts=$attempts)"
                    )
                }
            },
            onSeekToNext = {
                cancelCrossfade()
                idleDeck?.stop()
                val nextTrack = QueueManager.moveToNext()
                if (nextTrack != null) {
                    playTrackFromService(nextTrack, forceImmediate = !SettingsManager.isAutomixEnabled)
                }
            },
            onSeekToPrevious = {
                cancelCrossfade()
                idleDeck?.stop()
                val prevTrack = QueueManager.moveToPrevious()
                if (prevTrack != null) {
                    playTrackFromService(prevTrack, forceImmediate = !SettingsManager.isAutomixEnabled)
                }
            },
            handoffFraction = SettingsManager.handoffFraction,
            fallbackFadeTimeoutMs = SettingsManager.fallbackFadeTimeoutMs.toLong(),
            targetSpeedProvider = { userSpeed },
            targetPitchProvider = { userPitch }
        )
        crossfadeController = controller
        exoPlayer = deckA
        idleDeck = deckB

        try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Log.w("PlaybackService", "Could not register NetworkCallback: ${e.message}")
        }
        applySkipSilence()

        serviceScope.launch {
            while (serviceScope.coroutineContext[Job]?.isActive == true) {
                delay(1000L)
                val targetDeadline = SleepTimerManager.deadline.value
                if (targetDeadline != null && SystemClock.elapsedRealtime() >= targetDeadline) {
                    SleepTimerManager.cancel()
                    exoPlayer?.playWhenReady = false
                }
                val p = exoPlayer
                val trk = QueueManager.currentTrack
                if (p != null && trk != null && p.isPlaying) {
                    val posSec = p.currentPosition / 1000L
                    PlaybackTracker.onProgress(trk.id, posSec)
                }
            }
        }

        serviceScope.launch {
            snapshotFlow { QueueManager.currentTrack?.id to QueueManager.peekNext()?.id }
                .distinctUntilChanged()
                .collect {
                    maybeScheduleAutomix()
                }
        }

        // Keep the car's like / shuffle / repeat buttons in sync with the app (any source).
        serviceScope.launch {
            snapshotFlow {
                val track = QueueManager.currentTrack
                listOf(
                    track?.id,
                    track?.let { LikedSongsManager.isLiked(it) },
                    QueueManager.isShuffleEnabled,
                    QueueManager.repeatMode
                )
            }
                .distinctUntilChanged()
                .collect { updateCustomLayout() }
        }

        val targetActivityClass = runCatching {
            Class.forName("com.deep.musicplayer.tv.TvMainActivity")
        }.getOrNull() ?: MainActivity::class.java

        val intent = Intent(this, targetActivityClass).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = "media_playback_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                channelId,
                "Media Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lyra Music Player background playback notification"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(channelId)
            .setChannelName(R.string.app_name)
            .build()

        setMediaNotificationProvider(notificationProvider)

        mediaSession = MediaLibrarySession.Builder(this, QueueAwarePlayer(controller.forwardingPlayer), sessionCallback)
            .setSessionActivity(pendingIntent)
            .build()

        // Make the media session active so the media notification is posted
        // and the session remains visible to system media controls while the
        // app is in the background. Without an active session the service
        // may not be promoted to foreground and playback can be stopped by
        // the system when the app is backgrounded.
        // Note: MediaSession activation APIs vary between implementations. The
        // DefaultMediaNotificationProvider will attempt to post the media
        // notification when playback starts; if notifications still don't
        // appear reliably across devices we should call startForeground() with
        // an explicit notification when playback begins.
    }

    private fun resolveTrackUri(track: Track): String {
        val localFile = DownloadedSongsManager.getLocalTrackFile(this, track)
        if (localFile != null && localFile.exists() && localFile.length() > 0) {
            return Uri.fromFile(localFile).toString()
        }

        val localAudioUri = track.audioUri?.takeIf { it.isNotBlank() }
        if (localAudioUri != null) {
            return localAudioUri
        }

        val id = track.id
        return when {
            id.startsWith("http://") || id.startsWith("https://") || id.startsWith("content://") || id.startsWith("file://") -> id
            id.startsWith("ytid://") -> id
            id.startsWith("yt_") -> "ytid://${id.removePrefix("yt_")}"
            else -> "ytid://$id"
        }
    }

    private fun buildMediaItem(track: Track): MediaItem {
        val uriStr = resolveTrackUri(track)
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(uriStr))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setArtworkUri(Uri.parse(track.thumbnailUrl))
                    .build()
            ).build()
    }

    private fun cancelPendingTransition() {
        transitionMsg?.cancel()
        transitionMsg = null
        scheduledFor = null
        lastAutomixTrackId = null
    }

    private var consecutiveErrorSkips = 0

    private fun isDeviceOnline(): Boolean = try {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        caps == null || caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Exception) {
        true // can't tell (e.g. missing ACCESS_NETWORK_STATE) - assume online
    }

    /** Real duration of the audible deck, falling back to the track metadata. */
    private fun activeDurationMs(active: ExoPlayer, track: Track): Long {
        val playerDuration = active.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
        return maxOf(playerDuration, track.durationMs)
    }

    private fun maybeScheduleAutomix() {
        if (crossfadeController?.isTransitioning == true) return
        if (!SettingsManager.isAutomixEnabled) {
            cancelPendingTransition()
            return
        }
        val activeTrack = QueueManager.currentTrack
        if (activeTrack == null) {
            cancelPendingTransition()
            return
        }

        if (lastAutomixTrackId != activeTrack.id) {
            QueueManager.selectBestNextTrackForAutomix()
            lastAutomixTrackId = activeTrack.id
        }

        val nextTrack = QueueManager.peekNext()
        if (nextTrack == null) {
            cancelPendingTransition()
            return
        }

        val active = exoPlayer ?: return
        val durationMs = activeDurationMs(active, activeTrack)

        if (BestPartAutomixManager.isBestPartAutomixActive) {
            val key = "bestpart:${activeTrack.id}->${nextTrack.id}"
            if (scheduledFor == key) return
            cancelPendingTransition()

            serviceScope.launch {
                val activeAnalysis = AutomixEngine.analyzeTrack(activeTrack)
                val nextAnalysis = AutomixEngine.analyzeTrack(nextTrack)
                val bpmMatch = AutomixCompatibilityAnalyzer.bpmMatch(activeAnalysis.bpm, nextAnalysis.bpm)

                scheduledFor = key
                val (currentCueMs, snippetDurationMs) = BestPartAutomixManager.getBestPartCueAndDuration(activeTrack)
                val (nextCueMs, _) = BestPartAutomixManager.getBestPartCueAndDuration(nextTrack)
                if (scheduledFor != key || QueueManager.currentTrack?.id != activeTrack.id) return@launch

                val triggerMs = (currentCueMs + snippetDurationMs - BestPartAutomixManager.CROSSFADE_FADE_MS)
                    .coerceAtLeast(active.currentPosition + 1000L)
                    .coerceAtMost((durationMs - 2000L).coerceAtLeast(1000L))

                val plan = TransitionPlan(
                    transitionStyle = TransitionStyle.DJ_FILTER,
                    filterVariant = FilterTransitionVariant.SWEEP,
                    incomingPlaybackRate = bpmMatch.rate,
                    fadeSeconds = BestPartAutomixManager.CROSSFADE_FADE_MS / 1000.0,
                    incomingCueTime = nextCueMs / 1000.0
                )

                val nextMediaItem = buildMediaItem(nextTrack)
                crossfadeController?.prepareIncoming(nextMediaItem, plan, plan.fadeCurve, nextCueMs)

                armTransition(
                    active = active,
                    durationMs = durationMs,
                    triggerMs = triggerMs,
                    plan = plan,
                    startCueMs = nextCueMs,
                    nextTrack = nextTrack,
                    nextMediaItem = nextMediaItem
                )

                Log.i("PlaybackService", "🔥 Best Part Automix scheduled: BPMs=${activeAnalysis.bpm.toInt()}➔${nextAnalysis.bpm.toInt()} (rate=${bpmMatch.rate}), trigger=${triggerMs}ms")
            }
            return
        }

        val analysis = AutomixEngine.analyzeTrack(activeTrack)
        val nextAnalysis = AutomixEngine.analyzeTrack(nextTrack)

        if (durationMs <= 15000L) {
            prefetchUpcomingTracks()
            return
        }

        val remainingMs = (durationMs - active.currentPosition).coerceAtLeast(0L)

        if ((analysis.status == TrackAnalysis.STATUS_PENDING || nextAnalysis.status == TrackAnalysis.STATUS_PENDING)
            && remainingMs > SettingsManager.automixPendingThresholdMs
        ) {
            prefetchUpcomingTracks()
            return
        }

        val pairKey = "${activeTrack.id}->${nextTrack.id}"
        val hasLink = DjLyricLinkStore.links.containsKey(pairKey)
        val key = "$pairKey:${if (hasLink) "L" else "N"}"
        if (scheduledFor == key) return

        cancelPendingTransition()

        val lyricLink = DjLyricLinkStore.links[pairKey]

        val baseSchedule = AutomixEngine.buildSchedule(
            analysis = analysis,
            nextAnalysis = nextAnalysis,
            currentTrackInfo = TransitionTrackInfo(activeTrack.id, durationMs),
            nextTrackInfo = TransitionTrackInfo(nextTrack.id, nextTrack.durationMs),
            durationMs = durationMs
        )

        val schedule = when {
            lyricLink == null -> {
                Log.i("LyricLink", "no DJ link for $pairKey (store=${DjLyricLinkStore.links.size})")
                baseSchedule
            }
            lyricLink.triggerMs <= active.currentPosition + 500L ||
                lyricLink.triggerMs + lyricLink.fadeMs >= durationMs -> {
                Log.i("LyricLink", "link unusable: trigger=${lyricLink.triggerMs} pos=${active.currentPosition} dur=$durationMs")
                baseSchedule
            }
            else -> {
                Log.i("LyricLink", "USING DJ link: trigger=${lyricLink.triggerMs} cue=${lyricLink.incomingCueMs} fade=${lyricLink.fadeMs}")
                AutomixSchedule(
                    plan = baseSchedule.plan.copy(
                        transitionStyle = TransitionStyle.EQUAL_POWER,
                        incomingPlaybackRate = 1.0,
                        outgoingPlaybackRate = 1.0,
                        echoSeconds = 0.0,
                        phaseLock = false,
                        fadeSeconds = lyricLink.fadeMs / 1000.0,
                        incomingCueTime = lyricLink.incomingCueMs / 1000.0
                    ),
                    fadeMs = lyricLink.fadeMs,
                    triggerMs = lyricLink.triggerMs,
                    startCueMs = lyricLink.incomingCueMs
                )
            }
        }

        scheduledFor = key
        val nextMediaItem = buildMediaItem(nextTrack)
        crossfadeController?.prepareIncoming(nextMediaItem, schedule.plan, schedule.plan.fadeCurve, schedule.startCueMs)

        armTransition(
            active = active,
            durationMs = durationMs,
            triggerMs = schedule.triggerMs,
            plan = schedule.plan,
            startCueMs = schedule.startCueMs,
            nextTrack = nextTrack,
            nextMediaItem = nextMediaItem
        )

        Log.i("PlaybackService", "⚡ Automix scheduled for key=$key at ${schedule.triggerMs}ms (fade=${schedule.fadeMs}ms, cue=${schedule.startCueMs}ms)")
    }

    /**
     * Fires the crossfade at [triggerMs]. FIX: if that point is already behind us
     * (user seeked near the end, or analysis arrived late) a PlayerMessage at a
     * past position is never delivered and the mix silently turned into a hard cut.
     * In that case start right away with a shortened fade.
     */
    private fun armTransition(
        active: ExoPlayer,
        durationMs: Long,
        triggerMs: Long,
        plan: TransitionPlan,
        startCueMs: Long,
        nextTrack: Track,
        nextMediaItem: MediaItem
    ) {
        val positionMs = active.currentPosition
        val remainingMs = durationMs - positionMs

        if (positionMs >= triggerMs) {
            val maxFadeMs = (plan.fadeSeconds * 1000.0).toLong()
            // Safeguard: if remaining time is still long (song is in its starting or middle phase),
            // triggerMs was miscalculated or invoked prematurely. DO NOT fire an immediate crossfade!
            if (remainingMs > maxFadeMs + 10000L) {
                Log.w("PlaybackService", "⚡ Skipping premature Automix transition: position=${positionMs}ms, remaining=${remainingMs}ms, trigger=${triggerMs}ms, duration=${durationMs}ms")
                return
            }
            if (remainingMs < 2000L) return
            val fadeMs = maxFadeMs
                .coerceAtMost(remainingMs - 500L)
                .coerceAtLeast(1000L)
            startCrossfade(plan.copy(fadeSeconds = fadeMs / 1000.0), startCueMs, nextTrack, nextMediaItem)
            return
        }

        transitionMsg = active.createMessage { _, _ ->
            val upcoming = QueueManager.currentQueue.drop(QueueManager.currentIndex + 1)
            val isNextInUpcoming = upcoming.any { it.id == nextTrack.id }
            val targetTrack = if (isNextInUpcoming) {
                nextTrack
            } else {
                QueueManager.selectBestNextTrackForAutomix() ?: QueueManager.peekNext()
            }

            if (targetTrack != null) {
                val mediaItem = if (targetTrack.id == nextTrack.id) nextMediaItem else buildMediaItem(targetTrack)
                startCrossfade(plan, startCueMs, targetTrack, mediaItem)
            }
        }
            .setLooper(Looper.getMainLooper())
            .setPosition(triggerMs)
            .setDeleteAfterDelivery(true)
            .send()
    }

    private fun startCrossfade(
        plan: TransitionPlan,
        startCueMs: Long,
        nextTrack: Track,
        preparedMediaItem: MediaItem
    ) {
        val ctrl = crossfadeController ?: return
        val activeTrack = QueueManager.currentTrack ?: return
        val active = exoPlayer ?: return

        analysisProcessors[ctrl.idlePlayer]?.setTrack(
            nextTrack.id,
            nextTrack.durationMs,
            startCueMs
        )
        // FIX: was activeTrack.durationMs, which is 0 for tracks with unknown
        // metadata duration and clamped every fade to 1 second.
        ctrl.startTransition(
            nextTrack,
            preparedMediaItem,
            plan,
            activeDurationMs(active, activeTrack),
            plan.fadeCurve,
            startCueMs
        )
    }

    private fun cancelCrossfade() {
        crossfadeController?.cancelTransition()
        cancelPendingTransition()
    }

    private fun onTrackBecameActive(track: Track) {
        PlaybackTracker.onPlaying(track.id)
        MusicAppWidgetProvider.isPlaying = exoPlayer?.isPlaying == true
        MusicAppWidgetProvider.currentPositionMs = exoPlayer?.currentPosition ?: 0L
        MusicAppWidgetProvider.totalDurationMs = exoPlayer?.duration?.coerceAtLeast(0L) ?: 0L
        MusicAppWidgetProvider.updateAllWidgets(this@PlaybackService)

        QueuePersistenceHelper.saveQueueState(
            this@PlaybackService,
            QueueManager.currentQueue,
            QueueManager.currentIndex,
            exoPlayer?.currentPosition ?: 0L
        )
    }

    private fun prefetchUpcomingTracks() {
        val currentIndex = QueueManager.currentIndex
        val currentQueue = QueueManager.currentQueue
        val nextTracks = listOfNotNull(
            currentQueue.getOrNull(currentIndex + 1),
            currentQueue.getOrNull(currentIndex + 2)
        )
        if (nextTracks.isEmpty()) return
        serviceScope.launch(Dispatchers.IO) {
            nextTracks.forEach { track ->
                YouTubeRepository.prefetchStream(track.id)
                try {
                    LyricsRepository.getSyncedLyrics(track.title, track.artist, (track.durationMs / 1000).toInt())
                } catch (_: Exception) {}
            }
            QueueManager.currentTrack?.let { active ->
                try {
                    LyricsRepository.getSyncedLyrics(active.title, active.artist, (active.durationMs / 1000).toInt())
                } catch (_: Exception) {}
            }
        }

        val nextTrack = nextTracks.first()
        val idle = crossfadeController?.idlePlayer ?: return
        analysisProcessors[idle]?.setTrack(nextTrack.id, nextTrack.durationMs)
        crossfadeController?.prepareIncoming(
            nextMediaItem = buildMediaItem(nextTrack),
            plan = TransitionPlan(
                transitionStyle = TransitionStyle.DJ_BLEND,
                fadeSeconds = 0.75,
                incomingCueTime = 0.0,
            ),
        )
    }

    private fun playTrackFromService(
        track: Track,
        suppliedMediaItem: MediaItem? = null,
        forceImmediate: Boolean = true
    ) {
        cancelCrossfade()
        scheduledFor = null
        playTrackJob?.cancel()
        idleDeck?.stop()

        if (QueueManager.currentQueue.any { it.id == track.id } && QueueManager.currentTrack?.id != track.id) {
            QueueManager.jumpToTrack(track)
        }

        playTrackJob = serviceScope.launch {
            val activeP = exoPlayer ?: return@launch
            val mediaItem = suppliedMediaItem ?: buildMediaItem(track)

            if (!forceImmediate &&
                activeP.isPlaying &&
                activeP.mediaItemCount > 0 &&
                activeP.currentMediaItem?.mediaId != track.id &&
                crossfadeController != null &&
                QueueManager.repeatMode != 2
            ) {
                val idle = crossfadeController?.idlePlayer ?: return@launch
                analysisProcessors[idle]?.setTrack(track.id, track.durationMs)
                val quickFadeSec = if (SettingsManager.isAutomixEnabled) {
                    // manual skips blend for at most 4 s so the app still feels responsive
                    SettingsManager.crossfadeDurationSec.toDouble().coerceIn(1.0, 4.0)
                } else 0.75
                val quickTransition = TransitionPlan(
                    transitionStyle = TransitionStyle.DJ_FILTER,
                    fadeSeconds = quickFadeSec,
                    incomingCueTime = 0.0
                )
                crossfadeController?.startTransition(
                    nextTrack = track,
                    nextMediaItem = mediaItem,
                    plan = quickTransition,
                    trackDurationMs = activeP.duration.coerceAtLeast(track.durationMs)
                )
                prefetchUpcomingTracks()
                return@launch
            }

            idleDeck?.stop()
            try {
                activeP.run {
                    setMediaItem(mediaItem, 0L)
                    seekTo(0L)
                    prepare()
                    play()
                }
                onTrackBecameActive(track)

                if (BestPartAutomixManager.isBestPartAutomixActive) {
                    serviceScope.launch {
                        val (startCueMs, _) = BestPartAutomixManager.getBestPartCueAndDuration(track)
                        if (startCueMs > 0L &&
                            QueueManager.currentTrack?.id == track.id &&
                            activeP === exoPlayer
                        ) {
                            activeP.seekTo(startCueMs)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("PlaybackService", "Failed to start playback: ${e.message}")
            }

            // Background Pre-fetching of Next Tracks in Queue
            prefetchUpcomingTracks()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.action?.let { action ->
            when (action) {
                MusicAppWidgetProvider.ACTION_SERVICE_PLAY_PAUSE -> {
                    val isPlayingNow = (exoPlayer?.isPlaying == true) || (idleDeck?.isPlaying == true)
                    if (isPlayingNow) {
                        cancelCrossfade()
                        idleDeck?.stop()
                        exoPlayer?.pause()
                    } else {
                        exoPlayer?.play()
                    }
                    MusicAppWidgetProvider.isPlaying = exoPlayer?.isPlaying == true
                    MusicAppWidgetProvider.currentPositionMs = exoPlayer?.currentPosition ?: 0L
                    MusicAppWidgetProvider.totalDurationMs = exoPlayer?.duration ?: 0L
                    MusicAppWidgetProvider.updateAllWidgets(this)
                }
                MusicAppWidgetProvider.ACTION_SERVICE_PLAY_TRACK,
                MusicAppWidgetProvider.ACTION_WIDGET_NEXT -> {
                    cancelCrossfade()
                    idleDeck?.stop()
                    val nextTrack = QueueManager.moveToNext()
                    if (nextTrack != null) {
                        playTrackFromService(nextTrack, forceImmediate = !SettingsManager.isAutomixEnabled)
                    }
                }
                MusicAppWidgetProvider.ACTION_WIDGET_PREVIOUS -> {
                    cancelCrossfade()
                    idleDeck?.stop()
                    val prevTrack = QueueManager.moveToPrevious()
                    if (prevTrack != null) {
                        playTrackFromService(prevTrack, forceImmediate = !SettingsManager.isAutomixEnabled)
                    }
                }
            }
        }
        return try {
            super.onStartCommand(intent, flags, startId)
        } catch (e: Exception) {
            Log.w("PlaybackService", "ForegroundServiceStartNotAllowedException / onStartCommand caught: ${e.message}")
            START_STICKY
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaSession
    }

    @Deprecated("Deprecated in favor of onTaskRemoved(Intent)")
    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep playback alive when the app task is removed but the service
        // is in the foreground - don't call stopSelf() here since that would
        // kill background playback when the user swipes the app away.
        // The foreground service will be stopped properly via stopForeground()
        // or onDestroy() when playback is actually finished.
        Log.d("PlaybackService", "onTaskRemoved called - keeping foreground service alive")
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {}
        cancelCrossfade()
        handler.removeCallbacksAndMessages(null)
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
        activeServiceInstance = null
        EqStudioDsp.releaseEffects()
        exoPlayer?.release()
        idleDeck?.release()
        exoPlayer = null
        idleDeck = null
        mediaSession?.run {
            release()
            mediaSession = null
        }
        // Persist current playback position so the app resumes where it left off.
        try {
            val currentTrack = QueueManager.currentTrack
            val player = exoPlayer
            if (currentTrack != null && player != null) {
                ResumeTracker.save(this, currentTrack.id, player.currentPosition, player.isPlaying)
            } else {
                ResumeTracker.clear(this)
            }
        } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        private const val MAX_INCOMING_TRANSITION_RETRIES = 1
        private const val INCOMING_TRANSITION_RETRY_DELAY_MS = 750L

        @Volatile
        private var activeServiceInstance: PlaybackService? = null

        fun refreshSkipSilence() {
            activeServiceInstance?.applySkipSilence()
        }

        fun updateCustomLayoutFromService() {
            activeServiceInstance?.updateCustomLayout()
        }

        fun requestTrackPlayback(track: Track, mediaItem: MediaItem): Boolean {
            val service = activeServiceInstance ?: return false
            service.playTrackFromService(
                track,
                mediaItem,
                forceImmediate = !SettingsManager.isAutomixEnabled
            )
            return true
        }

        fun applyPlaybackParameters(speed: Float, pitch: Float) {
            activeServiceInstance?.userSpeed = speed
            activeServiceInstance?.userPitch = pitch
            val params = PlaybackParameters(speed, pitch)
            activeServiceInstance?.exoPlayer?.playbackParameters = params
            activeServiceInstance?.idleDeck?.playbackParameters = params
        }

        fun applyLiveAudioDsp() {
            applyPlaybackParameters(SettingsManager.playbackSpeed, SettingsManager.playbackPitch)
            refreshSkipSilence()
        }

        fun updateVocalAttenuator(enabled: Boolean, level: Float) {
            activeServiceInstance?.vocalProcessors?.forEach { p ->
                p.vocalLevel = level
                p.isEnabled = enabled
            }
        }
    }
}
