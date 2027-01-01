# Lyra Music Android App - Complete Source Bundle

Generated from current mobile app sources. Each part ends only at a complete file boundary; use all parts in numerical order for the full bundle. API-key-shaped strings are redacted. Binary assets, generated dumps, TV module, and local signing configuration are excluded.

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\PlaybackService.kt =====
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
        deck.setSeekParameters(SeekParameters.EXACT)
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
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36")

        val upstreamDataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)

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
            fallbackFadeTimeoutMs = SettingsManager.fallbackFadeTimeoutMs.toLong()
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

                val (currentCueMs, snippetDurationMs) = BestPartAutomixManager.getBestPartCueAndDuration(activeTrack)
                val (nextCueMs, _) = BestPartAutomixManager.getBestPartCueAndDuration(nextTrack)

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

                scheduledFor = key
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
        serviceScope.launch {
            RecapRepository.logTrackListening(track, track.durationMs.coerceAtLeast(30000L))
        }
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
                        if (startCueMs > 0L) {
                            activeP.seekTo(startCueMs)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("PlaybackService", "Failed to start playback: ${e.message}")
            }

            try {
                if (wakeLock?.isHeld == false) {
                    wakeLock?.acquire(3 * 60 * 60 * 1000L)
                }
            } catch (e: Exception) {
                Log.w("PlaybackService", "WakeLock acquire error: ${e.message}")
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

===== END FILE: app\src\main\java\com\deep\musicplayer\PlaybackService.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\PlayerBottomSheet.kt =====
package com.deep.musicplayer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullScreenPlayer(
    visible: Boolean,
    currentTrack: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    onPlayPauseToggle: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onOpenQueue: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(enabled = visible) {
        onDismiss()
    }

    AnimatedVisibility(
        visible = visible && currentTrack != null,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
    ) {
        if (currentTrack == null) return@AnimatedVisibility

        val coroutineScope = rememberCoroutineScope()
        val offsetYAnim = remember { Animatable(0f) }
        val density = LocalDensity.current
        val dismissThresholdPx = with(density) { 150.dp.toPx() }

        var isFavorite by remember { mutableStateOf(false) }
        var volumeProgress by remember { mutableFloatStateOf(0.35f) }

        var isDraggingTrack by remember { mutableStateOf(false) }
        var dragFraction by remember { mutableFloatStateOf(0f) }

        val activeFraction = if (isDraggingTrack) {
            dragFraction
        } else if (durationMs > 0) {
            (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val draggableState = rememberDraggableState { delta ->
            coroutineScope.launch {
                offsetYAnim.snapTo((offsetYAnim.value + delta).coerceAtLeast(0f))
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = offsetYAnim.value
                }
                .background(Color(0xFF0D0A0C))
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity ->
                        coroutineScope.launch {
                            if (offsetYAnim.value > dismissThresholdPx || velocity > 1200f) {
                                onDismiss()
                                offsetYAnim.snapTo(0f)
                            } else {
                                offsetYAnim.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessLow
                                    )
                                )
                            }
                        }
                    }
                )
        ) {
            // Ambient artwork blur
            AsyncImage(
                model = currentTrack.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(110.dp)
            )

            // Deep rich gradient overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color(0xFF191215).copy(alpha = 0.82f),
                                Color(0xFF0A0709).copy(alpha = 0.98f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 30.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Drag pill handle
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 5.dp)
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(Color.White.copy(alpha = 0.4f))
                        .pointerInput(Unit) {
                            detectTapGestures { onDismiss() }
                        }
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Hero Artwork
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .shadow(
                            elevation = 28.dp,
                            shape = RoundedCornerShape(16.dp),
                            spotColor = Color.Black.copy(alpha = 0.85f)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.DarkGray)
                ) {
                    AsyncImage(
                        model = currentTrack.thumbnailUrl,
                        contentDescription = currentTrack.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Track Info & Star + Options
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentTrack.title,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.basicMarquee()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = currentTrack.artist,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                            color = Color.White.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            IconButton(onClick = { isFavorite = !isFavorite }) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFavorite) Color(0xFFFFCC00) else Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            IconButton(onClick = { /* Extra Actions */ }) {
                                Icon(
                                    imageVector = Icons.Default.MoreHoriz,
                                    contentDescription = "More",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                // Apple-style Scrubber & Timestamps
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    AppleCapsuleProgressBar(
                        progress = activeFraction,
                        onSeekStart = {
                            isDraggingTrack = true
                            dragFraction = it
                        },
                        onSeekChange = {
                            dragFraction = it
                        },
                        onSeekEnd = {
                            val targetMs = (dragFraction * durationMs).toLong()
                            onSeekTo(targetMs)
                            isDraggingTrack = false
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val displayedPosition = if (isDraggingTrack) {
                            (dragFraction * durationMs).toLong()
                        } else {
                            currentPositionMs
                        }

                        Text(
                            text = formatTime(displayedPosition),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.45f)
                        )

                        Text(
                            text = "Dolby Atmos",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White.copy(alpha = 0.50f)
                        )

                        val remainingMs = (durationMs - displayedPosition).coerceAtLeast(0L)
                        Text(
                            text = "-${formatTime(remainingMs)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = Color.White.copy(alpha = 0.45f)
                        )
                    }
                }

                // Playback Transport Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onSkipPrevious,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastRewind,
                            contentDescription = "Previous",
                            tint = Color.White,
                            modifier = Modifier.size(46.dp)
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(68.dp)
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(34.dp),
                                strokeWidth = 3.dp,
                                color = Color.White
                            )
                        } else {
                            IconButton(
                                onClick = onPlayPauseToggle,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(54.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FastForward,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(46.dp)
                        )
                    }
                }

                // Volume Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeDown,
                        contentDescription = "Volume Down",
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(17.dp)
                    )

                    Spacer(modifier = Modifier.width(14.dp))

                    Box(modifier = Modifier.weight(1f)) {
                        AppleCapsuleProgressBar(
                            progress = volumeProgress,
                            onSeekStart = { volumeProgress = it },
                            onSeekChange = { volumeProgress = it },
                            onSeekEnd = {}
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Volume Up",
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(17.dp)
                    )
                }

                // Bottom Utility Row (Lyrics on Left, Queue on Right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp, start = 20.dp, end = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { /* Toggle Lyrics Screen */ }) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Lyrics",
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(onClick = onOpenQueue) {
                        Icon(
                            imageVector = Icons.Default.FormatListBulleted,
                            contentDescription = "Queue",
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleCapsuleProgressBar(
    progress: Float,
    onSeekStart: (Float) -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeProgress = progress.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekStart(fraction)
                        tryAwaitRelease()
                        onSeekEnd()
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekStart(fraction)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekChange(fraction)
                    },
                    onDragEnd = { onSeekEnd() },
                    onDragCancel = { onSeekEnd() }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.5.dp)
                .clip(RoundedCornerShape(3.5.dp))
                .background(Color.White.copy(alpha = 0.18f))
        )

        if (safeProgress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(safeProgress)
                    .height(6.5.dp)
                    .clip(RoundedCornerShape(3.5.dp))
                    .background(Color.White.copy(alpha = 0.70f))
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000).toInt()
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
}
===== END FILE: app\src\main\java\com\deep\musicplayer\PlayerBottomSheet.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\PlayerBottomUtilities.kt =====
package com.deep.musicplayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PlayerBottomUtilities(
    onOpenQueue: () -> Unit = {},
    onToggleLyrics: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat() }
    var currentVolume by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat())
    }

    // Sync slider state if user presses phone hardware volume buttons
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                }
            }
        }
        context.registerReceiver(receiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"))
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ── 1. Apple Music Volume Slider with Speaker Icons ──────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeDown,
                contentDescription = "Volume Down",
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )

            Slider(
                value = currentVolume,
                onValueChange = { newVol ->
                    currentVolume = newVol
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol.toInt(), 0)
                },
                valueRange = 0f..maxVolume,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White.copy(alpha = 0.85f),
                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .height(24.dp)
            )

            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "Volume Up",
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // ── 2. Output Switcher & Utility Actions Dock ────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Lyrics Button
            IconButton(
                onClick = onToggleLyrics,
                modifier = Modifier.size(40.dp)
            ) {
                Text(
                    text = "❝",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            // Central Audio Output Switcher (Launches native Android Media Output dialog)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable {
                        openAudioOutputSwitcher(context)
                    }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "Audio Output",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Audio Output",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            // Equalizer Button
            IconButton(
                onClick = onOpenEqualizer,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = "Equalizer",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(22.dp)
                )
            }

            // Queue Button
            IconButton(
                onClick = onOpenQueue,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Playing Queue",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * Triggers Android's native Media Output Dialog (Android 10/11+)
 * Falls back safely to System Sound Settings on older versions or custom ROMs.
 */
fun openAudioOutputSwitcher(context: Context) {
    try {
        val intent = Intent("com.android.settings.panel.action.MEDIA_OUTPUT").apply {
            putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val fallbackIntent = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(fallbackIntent)
        } catch (_: Exception) {
            // Ignored if device blocks settings intent
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\PlayerBottomUtilities.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\PlaylistImporter.kt =====
package com.deep.musicplayer

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * PlaylistImporter - Imports Spotify, YouTube, or Custom Playlist Links into Lyra
 */
object PlaylistImporter {
    private const val TAG = "PlaylistImporter"

    data class ImportResult(
        val success: Boolean,
        val playlistTitle: String,
        val trackCount: Int,
        val errorMessage: String? = null
    )

    suspend fun importFromUrl(urlOrQuery: String): ImportResult = withContext(Dispatchers.IO) {
        val input = urlOrQuery.trim()
        if (input.isBlank()) {
            return@withContext ImportResult(false, "", 0, "URL or Query cannot be empty")
        }

        try {
            // 1. YouTube Playlist Link (e.g. https://www.youtube.com/playlist?list=PLxxxx...)
            if (input.contains("list=")) {
                val listId = input.substringAfter("list=").substringBefore("&")
                if (listId.isNotBlank()) {
                    val details = YouTubeRepository.getPlaylistDetails(listId)
                    if (details != null && details.tracks.isNotEmpty()) {
                        val created = PlaylistManager.createPlaylist(details.title.ifBlank { "Imported Playlist" })
                        if (created != null) {
                            for (trk in details.tracks) {
                                PlaylistManager.addTrackToPlaylist(created.id, trk)
                            }
                            return@withContext ImportResult(true, details.title, details.tracks.size)
                        }
                    }
                }
            }

            // 2. Spotify or Query Import via YouTube Search
            val cleanQuery = input
                .replace("https://open.spotify.com/playlist/", "Spotify Playlist ")
                .replace("https://music.youtube.com/playlist?list=", "")
                .substringBefore("?")
                .replace("_", " ")

            val searchResults = YouTubeRepository.searchPlaylists(cleanQuery)
            val firstPlaylist = searchResults.firstOrNull()

            if (firstPlaylist != null) {
                val details = YouTubeRepository.getPlaylistDetails(firstPlaylist.id)
                if (details != null && details.tracks.isNotEmpty()) {
                    val created = PlaylistManager.createPlaylist(details.title)
                    if (created != null) {
                        for (trk in details.tracks) {
                            PlaylistManager.addTrackToPlaylist(created.id, trk)
                        }
                        return@withContext ImportResult(true, details.title, details.tracks.size)
                    }
                }
            }

            // 3. Fallback: Search as Track List
            val tracks = YouTubeRepository.search(cleanQuery)
            if (tracks.isNotEmpty()) {
                val title = cleanQuery.take(30).capitalize() + " Playlist"
                val created = PlaylistManager.createPlaylist(title)
                if (created != null) {
                    for (trk in tracks.take(20)) {
                        PlaylistManager.addTrackToPlaylist(created.id, trk)
                    }
                    return@withContext ImportResult(true, title, tracks.take(20).size)
                }
            }

            ImportResult(false, "", 0, "No tracks found for link or query")
        } catch (e: Exception) {
            Log.e(TAG, "Import error: ${e.message}", e)
            ImportResult(false, "", 0, e.message ?: "Failed to import playlist")
        }
    }

    suspend fun importPlaylistFromUrl(urlOrQuery: String): Album? = withContext(Dispatchers.IO) {
        val res = importFromUrl(urlOrQuery)
        if (res.success) {
            PlaylistManager.playlists.value.firstOrNull { it.title == res.playlistTitle }?.toAlbum()
        } else null
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\PlaylistImporter.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\PlaylistManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.compose.runtime.mutableStateOf
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

@Keep
data class Playlist(
    @SerializedName("id") val id: String = "",
    @SerializedName("title") val title: String = "",
    @SerializedName("artist") val artist: String = "Playlist",
    @SerializedName("coverUrl") val coverUrl: String = "",
    @SerializedName("tracks") val tracks: List<Track> = emptyList(),
    @SerializedName("createdAt") val createdAt: Long = System.currentTimeMillis()
)

object PlaylistManager {
    private const val TAG = "PlaylistManager"
    private const val PREF_NAME = "user_playlists_prefs"
    private const val KEY_PLAYLISTS = "playlists_list"

    var playlists = mutableStateOf<List<Playlist>>(emptyList())
        private set

    private var appContext: Context? = null
    private val gson = Gson()

    fun init(context: Context) {
        appContext = context.applicationContext
        loadPlaylists()
    }

    private fun loadPlaylists() {
        appContext?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val json = prefs.getString(KEY_PLAYLISTS, null)
            if (!json.isNullOrBlank()) {
                try {
                    val array = gson.fromJson(json, Array<Playlist>::class.java)
                    val sanitized = array?.map { p ->
                        val safeId = (p.id as String?).orEmpty()
                        val safeTitle = (p.title as String?).orEmpty()
                        val safeArtist = (p.artist as String?).orEmpty().ifBlank { "Playlist" }
                        val safeCover = (p.coverUrl as String?).orEmpty()
                        val safeTracks = (p.tracks as List<Track>?) ?: emptyList()
                        p.copy(
                            id = safeId,
                            title = safeTitle,
                            artist = safeArtist,
                            coverUrl = safeCover,
                            tracks = safeTracks
                        )
                    } ?: emptyList()
                    playlists.value = sanitized
                    Log.d(TAG, "Successfully loaded ${playlists.value.size} user playlists from disk")
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading user playlists: ${e.message}", e)
                    playlists.value = emptyList()
                }
            }
        }
    }

    private fun persist() {
        appContext?.let { ctx ->
            try {
                val prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                val json = gson.toJson(playlists.value)
                prefs.edit().putString(KEY_PLAYLISTS, json).commit()
                Log.d(TAG, "Successfully committed ${playlists.value.size} user playlists to disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error persisting user playlists: ${e.message}", e)
            }
        }
    }

    fun createPlaylist(title: String): Playlist? {
        if (title.isBlank()) return null
        val newPlaylist = Playlist(
            id = "user_playlist_${System.currentTimeMillis()}",
            title = title.trim()
        )
        val current = playlists.value.toMutableList()
        current.add(0, newPlaylist)
        playlists.value = current
        persist()
        return newPlaylist
    }

    fun createPlaylistWithTracks(title: String, tracks: List<Track>): Playlist? {
        if (title.isBlank()) return null
        val newPlaylist = Playlist(
            id = "user_playlist_${System.currentTimeMillis()}",
            title = title.trim(),
            tracks = tracks
        )
        val current = playlists.value.toMutableList()
        current.add(0, newPlaylist)
        playlists.value = current
        persist()
        return newPlaylist
    }

    fun deletePlaylist(playlistId: String) {
        val current = playlists.value.toMutableList()
        current.removeAll { it.id == playlistId }
        playlists.value = current
        persist()
    }

    fun addTrackToPlaylist(playlistId: String, track: Track): Boolean {
        val current = playlists.value.toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            val p = current[index]
            val safeTracks = (p.tracks as List<Track>?) ?: emptyList()
            if (safeTracks.none { it.id == track.id }) {
                val updatedTracks = safeTracks.toMutableList().apply { add(track) }
                current[index] = p.copy(tracks = updatedTracks)
                playlists.value = current
                persist()
                return true
            }
        }
        return false
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        val current = playlists.value.toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            val p = current[index]
            val safeTracks = (p.tracks as List<Track>?) ?: emptyList()
            val updatedTracks = safeTracks.filter { it.id != trackId }
            current[index] = p.copy(tracks = updatedTracks)
            playlists.value = current
            persist()
        }
    }

    fun syncFromYouTube(albums: List<Album>) {
        if (albums.isEmpty()) return
        val current = playlists.value.toMutableList()

        albums.forEach { alb ->
            val idx = current.indexOfFirst {
                val safeTitle = (it.title as String?).orEmpty()
                it.id == alb.id || safeTitle.equals(alb.title, ignoreCase = true)
            }
            if (idx != -1) {
                val existingCover = (current[idx].coverUrl as String?).orEmpty()
                val existingTracks = (current[idx].tracks as List<Track>?) ?: emptyList()
                current[idx] = current[idx].copy(
                    title = alb.title,
                    artist = alb.artist,
                    coverUrl = alb.coverUrl.ifBlank { existingCover },
                    tracks = if (alb.tracks.isNotEmpty()) alb.tracks else existingTracks
                )
            } else {
                current.add(
                    Playlist(
                        id = alb.id,
                        title = alb.title,
                        artist = alb.artist,
                        coverUrl = alb.coverUrl,
                        tracks = alb.tracks,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }
        playlists.value = current
        persist()
    }

    fun replaceSpotifyPlaylists(albums: List<Album>) {
        val current = playlists.value
        val existingById = current.associateBy { it.id }
        val refreshed = albums
            .filter { it.id.startsWith("spotify_") && it.id != "spotify_liked" }
            .distinctBy { it.id }
            .map { album ->
                val existing = existingById[album.id]
                Playlist(
                    id = album.id,
                    title = album.title,
                    artist = album.artist.ifBlank { existing?.artist ?: "Spotify" },
                    coverUrl = album.coverUrl.ifBlank { existing?.coverUrl.orEmpty() },
                    tracks = album.tracks.ifEmpty { existing?.tracks.orEmpty() },
                    createdAt = existing?.createdAt ?: System.currentTimeMillis()
                )
            }
        val retained = current.filter {
            !it.id.startsWith("spotify_") || it.id == "spotify_liked"
        }
        playlists.value = (refreshed + retained).distinctBy { it.id }
        persist()
    }
}

fun Playlist.toAlbum(): Album {
    val safeTracks = (tracks as List<Track>?) ?: emptyList()
    val safeArtist = (artist as String?).orEmpty().ifBlank { "Playlist" }
    val safeCover = (coverUrl as String?).orEmpty().ifBlank { safeTracks.firstOrNull()?.thumbnailUrl.orEmpty() }
    return Album(
        id = (id as String?).orEmpty(),
        title = (title as String?).orEmpty(),
        artist = safeArtist,
        coverUrl = safeCover,
        year = if (safeTracks.isNotEmpty()) "${safeTracks.size} songs" else "Playlist",
        tracks = safeTracks
    )
}

===== END FILE: app\src\main\java\com\deep\musicplayer\PlaylistManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\Queue.kt =====
package com.deep.musicplayer

interface Queue {
    val title: String?
    val preloadTrack: Track?
        get() = null

    suspend fun getInitialStatus(): Status

    fun hasNextPage(): Boolean

    suspend fun nextPage(): List<Track>

    data class Status(
        val title: String?,
        val tracks: List<Track>,
        val startIndex: Int = 0,
        val positionMs: Long = 0L
    ) {
        fun filterSafe(): Status {
            return copy(tracks = ContentSanitizer.filterSafeTracks(tracks))
        }
    }
}

fun List<Track>.filterSafeTracks(): List<Track> {
    return ContentSanitizer.filterSafeTracks(this)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\Queue.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\QueueBottomSheet.kt =====
package com.deep.musicplayer

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.ui.applemusic.GlassDialogSurface
import com.deep.musicplayer.ui.applemusic.GlassPill
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import com.deep.musicplayer.ui.applemusic.bouncyClick
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.deep.musicplayer.automix.AutomixCompatibilityAnalyzer
import com.deep.musicplayer.automix.AutomixEngine
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.ui.graphics.vector.ImageVector
import com.deep.musicplayer.automix.LyricLinkStore
import com.deep.musicplayer.ui.applemusic.QueueUndoToast
import com.deep.musicplayer.ui.applemusic.SongMenuActions
import com.deep.musicplayer.ui.applemusic.SongMenuContext
import com.deep.musicplayer.ui.applemusic.SongMenuHost
import com.deep.musicplayer.ui.applemusic.SwipeableGlassQueueRow
import com.deep.musicplayer.ui.applemusic.rememberSongMenuState
import com.deep.musicplayer.ui.applemusic.shareTrack
import com.deep.musicplayer.ui.component.PlayingIndicatorBox
import com.deep.musicplayer.ui.theme.SpatialFlowColors
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * FluidQueueOverlay - Apple Music Style Ultra-Fluid Queue Sheet Overlay
 * Provides 100% smooth, non-jittery opening/closing entrance animations,
 * interactive real-time swipe-down finger tracking, and spring physics snapback.
 */
@Composable
fun FluidQueueOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "fluidQueueDragOffset"
    )

    val fadeOutFactor = (1f - (animatedOffset / 800f)).coerceIn(0f, 1f)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(
                durationMillis = 480,
                easing = CubicBezierEasing(0.18f, 0.90f, 0.20f, 1.0f)
            )
        ) + fadeIn(
            animationSpec = tween(380)
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(
                durationMillis = 420,
                easing = CubicBezierEasing(0.40f, 0.0f, 0.20f, 1.0f)
            )
        ) + fadeOut(
            animationSpec = tween(300)
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f * fadeOutFactor))
                .offset { IntOffset(0, animatedOffset.roundToInt()) }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            if (dragAmount > 0f || dragOffset > 0f) {
                                dragOffset = (dragOffset + dragAmount).coerceAtLeast(0f)
                            }
                        },
                        onDragEnd = {
                            val thresholdPx = with(density) { 140.dp.toPx() }
                            if (dragOffset > thresholdPx) {
                                onDismiss()
                            }
                            dragOffset = 0f
                        },
                        onDragCancel = {
                            dragOffset = 0f
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    onTrackSelected: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    FluidQueueOverlay(
        visible = true,
        onDismiss = onDismiss
    ) {
        QueueSheetContent(
            onTrackSelected = onTrackSelected,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun QueueSheetContent(
    onTrackSelected: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val songMenuState = rememberSongMenuState()
    val queue = QueueManager.currentQueue
    val currentIndex = QueueManager.currentIndex
    val currentPlayingId = remember(currentIndex, queue) { queue.getOrNull(currentIndex)?.id }
    val currentTrack = QueueManager.currentTrack

    var isQueueLocked by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var sleepTimerValue by remember { mutableFloatStateOf(30f) }

    val mutableQueue = remember { mutableStateListOf<Track>() }
    LaunchedEffect(queue) {
        mutableQueue.clear()
        mutableQueue.addAll(queue)
    }

    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val lazyListState = rememberLazyListState()

    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        dragInfo = (dragInfo?.first ?: from.index) to to.index
        mutableQueue.add(to.index, mutableQueue.removeAt(from.index))
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                val safeFrom = from.coerceIn(0, queue.lastIndex)
                val safeTo = to.coerceIn(0, queue.lastIndex)
                if (safeFrom != safeTo) {
                    QueueManager.moveItem(safeFrom, safeTo)
                }
                dragInfo = null
            }
        }
    }

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = currentTrack?.thumbnailUrl.orEmpty()
    )

    val totalQueueDurationMs = remember(queue) {
        mutableQueue.sumOf { it.durationMs }
    }

    fun removeTrackById(id: String) {
        val idx = QueueManager.currentQueue.indexOfFirst { it.id == id }
        if (idx >= 0) QueueManager.removeAt(idx)
    }

    val isLiked = currentTrack?.let { LikedSongsManager.isLiked(it) } ?: false

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(
                Brush.verticalGradient(
                    listOf(
                        dominantColors.primary.copy(alpha = 0.55f),
                        dominantColors.secondary.copy(alpha = 0.75f),
                        Color.Black.copy(alpha = 0.92f)
                    )
                )
            )
    ) {
        // Top Current Song Header
        InlineQueueHeader(
            songCount = mutableQueue.size,
            totalDurationMs = totalQueueDurationMs,
            isLocked = isQueueLocked,
            isShuffleOn = QueueManager.isShuffleEnabled,
            repeatMode = QueueManager.repeatMode,
            isAutoplayOn = QueueManager.isAutoplayEnabled,
            hasUpcoming = QueueManager.currentIndex < mutableQueue.size - 1,
            onToggleLock = {
                isQueueLocked = !isQueueLocked
                Toast.makeText(context, if (isQueueLocked) "Queue locked" else "Queue unlocked", Toast.LENGTH_SHORT).show()
            },
            onOpenSleepTimer = { showSleepTimerDialog = true },
            onToggleShuffle = { QueueManager.toggleShuffle() },
            onToggleRepeat = { QueueManager.cycleRepeatMode() },
            onToggleAutoplay = { QueueManager.isAutoplayEnabled = !QueueManager.isAutoplayEnabled },
            onClearUpcoming = {
                QueueManager.clearUpcoming()
                Toast.makeText(context, "Upcoming songs cleared", Toast.LENGTH_SHORT).show()
            },
            onSaveAsPlaylist = {
                val name = "Queue " + SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date())
                val created = PlaylistManager.createPlaylistWithTracks(name, QueueManager.currentQueue)
                Toast.makeText(
                    context,
                    if (created != null) "Saved as \"$name\"" else "Couldn't save playlist",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSortDjMix = {
                if (QueueManager.optimizeUpcomingQueueForAutomix()) {
                    Toast.makeText(context, "⚡ Queue sorted by DJ BPM & Key compatibility!", Toast.LENGTH_SHORT).show()
                }
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Queue Track List
        if (mutableQueue.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "No songs in queue", color = Color.White.copy(alpha = 0.7f))
            }
        } else {
            LazyColumn(
                state = lazyListState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(
                    items = mutableQueue,
                    key = { _, track -> track.id }
                ) { index, track ->
                    ReorderableItem(
                        state = reorderableState,
                        key = track.id,
                        modifier = Modifier.animateItem()
                    ) { isDragging ->
                        val isActive = track.id == currentPlayingId
                        val dismissBoxState = rememberSwipeToDismissBoxState(
                            positionalThreshold = { totalDistance -> totalDistance * 0.35f }
                        )
                        var processedDismiss by remember { mutableStateOf(false) }

                        LaunchedEffect(dismissBoxState.currentValue) {
                            val dv = dismissBoxState.currentValue
                            if (!processedDismiss && (dv == SwipeToDismissBoxValue.StartToEnd || dv == SwipeToDismissBoxValue.EndToStart)) {
                                if (!isQueueLocked) {
                                    processedDismiss = true
                                    removeTrackById(track.id)
                                }
                            }
                        }

                        val trackRow: @Composable () -> Unit = {
                            LyraQueueTrackCard(
                                track = track,
                                isPlayingNow = isActive,
                                isDragging = isDragging,
                                isLocked = isQueueLocked,
                                onClick = { onTrackSelected(track) },
                                dragHandleModifier = Modifier.draggableHandle(),
                                onRemove = {
                                    if (!isQueueLocked) {
                                        removeTrackById(track.id)
                                    } else {
                                        Toast.makeText(context, "Queue is locked", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onMore = { songMenuState.show(track) },
                                activeAccentColor = dominantColors.accent
                            )
                        }

                        if (isActive || isQueueLocked) {
                            trackRow()
                        } else {
                            SwipeToDismissBox(
                                state = dismissBoxState,
                                backgroundContent = {
                                    val bgAnimColor by animateColorAsState(
                                        targetValue = when (dismissBoxState.targetValue) {
                                            SwipeToDismissBoxValue.Settled -> Color.Transparent
                                            else -> SpatialFlowColors.AccentNeutral.copy(alpha = 0.85f)
                                        },
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessLow
                                        ),
                                        label = "swipeBgColor"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(vertical = 2.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(bgAnimColor),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        val iconAlpha by animateFloatAsState(
                                            targetValue = if (dismissBoxState.targetValue != SwipeToDismissBoxValue.Settled) 1f else 0f,
                                            label = "iconAlpha"
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Remove",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .padding(end = 20.dp)
                                                .alpha(iconAlpha)
                                        )
                                    }
                                },
                                content = { trackRow() }
                            )
                        }
                    }
                }
            }
        }
    }

    SongMenuHost(
        state = songMenuState,
        actions = SongMenuActions(
            onPlayNext = { trk ->
                QueueManager.addNext(trk)
                Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
            },
            onPlayLast = { trk ->
                QueueManager.addTrack(trk)
                Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
            },
            onAddToLibrary = { trk -> LikedSongsManager.toggleLike(trk) },
            onToggleFavorite = { trk -> LikedSongsManager.toggleLike(trk) },
            onToggleDownload = { trk -> downloadTrackToDevice(context, trk) },
            onShare = { trk -> shareTrack(context, trk) }
        ),
        contextFor = { trk ->
            SongMenuContext(
                inLibrary = LikedSongsManager.isLiked(trk),
                isFavorite = LikedSongsManager.isLiked(trk),
                isDownloaded = DownloadedSongsManager.isDownloaded(trk)
            )
        }
    )

    if (showSleepTimerDialog) {
        GlassSleepTimerDialog(
            initialMinutes = sleepTimerValue,
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}

private fun formatQueueDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return if (min >= 60) {
        val hrs = min / 60
        val remMin = min % 60
        "${hrs}h ${remMin}m"
    } else {
        String.format(Locale.getDefault(), "%d:%02d", min, sec)
    }
}

private val QueueHeaderTitleStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 18.sp,
    lineHeight = 22.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.3).sp,
)

private val QueueHeaderSubStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Medium,
    letterSpacing = (-0.1).sp,
)

private val QueuePillTextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 12.5.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = (-0.15).sp,
)

private val QueueTrackTitleStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 14.5.sp,
    lineHeight = 18.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = (-0.25).sp,
)

private val QueueTrackSubStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = 12.5.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Normal,
    letterSpacing = (-0.15).sp,
)

/**
 * Refined Liquid Glass Header for InlineQueueContent.
 * Keeps Transparent root so LiquidGlassQueueOverlay's live Haze blur shines behind every card.
 */
@Composable
fun GlassQueueHeaderSection(
    trackCount: Int,
    remainingDurationText: String,
    accent: Color,
    isLocked: Boolean,
    hasSleepTimer: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: Int, // 0 = off, 1 = all, 2 = one
    isAutoplayEnabled: Boolean,
    onToggleLock: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onClearClick: () -> Unit,
    onSavePlaylistClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Row 1: "Playing Next" + Lock / Sleep Timer glass circles
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Playing Next",
                    color = Color.White,
                    style = QueueHeaderTitleStyle,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = "$trackCount tracks • $remainingDurationText",
                    color = Color.White.copy(alpha = 0.62f),
                    style = QueueHeaderSubStyle,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassQueueIconButton(
                    icon = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    description = "Lock queue",
                    active = isLocked,
                    accent = accent,
                    onClick = onToggleLock,
                )
                GlassQueueIconButton(
                    icon = Icons.Rounded.Bedtime,
                    description = "Sleep timer",
                    active = hasSleepTimer,
                    accent = accent,
                    onClick = onSleepTimerClick,
                )
            }
        }

        // Row 2: Shuffle | Repeat | Autoplay glass pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassQueueTogglePill(
                icon = Icons.Rounded.Shuffle,
                label = "Shuffle",
                active = isShuffleEnabled,
                accent = accent,
                onClick = onToggleShuffle,
                modifier = Modifier.weight(1f),
            )
            GlassQueueTogglePill(
                icon = if (repeatMode == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                label = if (repeatMode == 2) "Repeat 1" else "Repeat",
                active = repeatMode != 0,
                accent = accent,
                onClick = onCycleRepeat,
                modifier = Modifier.weight(1f),
            )
            GlassQueueTogglePill(
                icon = Icons.Rounded.AllInclusive,
                label = "Autoplay",
                active = isAutoplayEnabled,
                accent = accent,
                onClick = onToggleAutoplay,
                modifier = Modifier.weight(1.08f),
            )
        }

        // Row 3: Compact Clear & Save Playlist glass chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassQueueMiniChip(
                icon = Icons.Rounded.ClearAll,
                label = "Clear",
                onClick = onClearClick,
            )
            GlassQueueMiniChip(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = "Save Playlist",
                onClick = onSavePlaylistClick,
            )
        }
    }
}

/**
 * Separate Liquid Glass bordered card for EVERY queue track.
 * - Distinct rounded glass capsule with directional specular rim on all tracks
 * - Active track glows with soft accent glass fill + brighter top border
 * - Clean layout: 46dp cover + tight SansSerif text + single ≡ drag handle
 */
@Composable
fun GlassQueueTrackCard(
    track: Track,
    isCurrent: Boolean,
    isDragging: Boolean,
    accent: Color,
    dragHandleModifier: Modifier,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val durationText = remember(track.durationMs) {
        if (track.durationMs > 0L) formatQueueDuration(track.durationMs) else ""
    }
    val subtitle = remember(track.artist, durationText) {
        val cleanArtist = track.artist.replace(", ", " & ")
        if (durationText.isNotEmpty()) "$cleanArtist • $durationText" else cleanArtist
    }

    val cardFill = remember(isCurrent, isDragging, accent) {
        when {
            isDragging -> Brush.linearGradient(
                listOf(
                    accent.copy(alpha = 0.28f),
                    Color(0xFF26242C).copy(alpha = 0.92f),
                )
            )
            isCurrent -> Brush.horizontalGradient(
                listOf(
                    accent.copy(alpha = 0.34f),
                    accent.copy(alpha = 0.16f),
                )
            )
            else -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.085f),
                    Color.White.copy(alpha = 0.045f),
                )
            )
        }
    }

    val borderBrush = remember(isCurrent, isDragging, accent) {
        when {
            isDragging -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.55f),
                    accent.copy(alpha = 0.45f),
                )
            )
            isCurrent -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.46f),
                    accent.copy(alpha = 0.34f),
                    Color.White.copy(alpha = 0.16f),
                )
            )
            else -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.22f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.12f),
                )
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Color(0xFF0E0E14).copy(alpha = if (isCurrent || isDragging) 0.52f else 0.42f))
            .background(cardFill)
            .border(
                width = if (isCurrent || isDragging) 1.dp else 0.75.dp,
                brush = borderBrush,
                shape = cardShape,
            )
            .clickable(enabled = !isDragging, onClick = onClick)
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 46dp Rounded Cover with subtle inner glass border
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.6.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Now playing",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        // Crisp, Narrow-Tracked SansSerif Title & Artist
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = Color.White,
                style = QueueTrackTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = if (isCurrent) Color.White.copy(alpha = 0.82f) else Color.White.copy(alpha = 0.60f),
                style = QueueTrackSubStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(4.dp))

        // Single Clean Drag Handle wired to your working reorder modifier
        Box(
            modifier = Modifier
                .size(42.dp)
                .then(dragHandleModifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "Drag to reorder",
                tint = if (isDragging) Color.White else Color.White.copy(alpha = 0.56f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun GlassQueueIconButton(
    icon: ImageVector,
    description: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (active) accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.10f))
            .border(
                width = 0.75.dp,
                color = if (active) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.20f),
                shape = CircleShape,
            )
            .bouncyClick(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun GlassQueueTogglePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(if (active) accent.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f))
            .border(
                width = 0.8.dp,
                color = if (active) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.18f),
                shape = CircleShape,
            )
            .bouncyClick(onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = Color.White,
            style = QueuePillTextStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GlassQueueMiniChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.7.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .bouncyClick(onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.90f),
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.1).sp,
            maxLines = 1,
        )
    }
}

/**
 * InlineQueueContent - the queue as it appears INSIDE the Now Playing screen
 * (Apple Music style). No separate page / sheet: the player shrinks the artwork into the
 * header row and drops this list into the space the artwork used to take.
 *
 * Put it inside a container that has a nestedScroll connection (NowPlayingScreen does) and
 * scrolling it will fold the seek bar / transport away so the list expands smoothly.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun InlineQueueContent(
    onTrackSelected: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val songMenuState = rememberSongMenuState()
    val queue = QueueManager.currentQueue
    val currentIndex = QueueManager.currentIndex
    val currentPlayingId = remember(currentIndex, queue) { queue.getOrNull(currentIndex)?.id }
    val currentTrack = QueueManager.currentTrack

    var isQueueLocked by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var sleepTimerValue by remember { mutableFloatStateOf(30f) }

    val mutableQueue = remember { mutableStateListOf<Track>().apply { addAll(queue) } }
    LaunchedEffect(queue) {
        mutableQueue.clear()
        mutableQueue.addAll(queue)
    }

    fun removeTrackById(id: String) {
        val idx = QueueManager.currentQueue.indexOfFirst { it.id == id }
        if (idx >= 0) QueueManager.removeAt(idx)
    }

    // The header is the first LazyColumn item, so reorder indices are shifted by this
    val headerCount = 1
    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val lazyListState = rememberLazyListState()

    val reorderableState = rememberReorderableLazyListState(lazyListState) { from, to ->
        val f = from.index - headerCount
        val t = to.index - headerCount
        if (f in mutableQueue.indices && t in mutableQueue.indices) {
            dragInfo = (dragInfo?.first ?: f) to t
            mutableQueue.add(t, mutableQueue.removeAt(f))
        }
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                val safeFrom = from.coerceIn(0, queue.lastIndex)
                val safeTo = to.coerceIn(0, queue.lastIndex)
                if (safeFrom != safeTo) {
                    QueueManager.moveItem(safeFrom, safeTo)
                }
                dragInfo = null
            }
        }
    }

    // Start with the playing song at the top; scroll up to reveal history + options
    LaunchedEffect(Unit) {
        if (currentIndex in 1 until mutableQueue.size) {
            lazyListState.scrollToItem(headerCount + currentIndex)
        }
    }

    val dominantColors = rememberDominantColors(
        context = context,
        artworkUri = currentTrack?.thumbnailUrl.orEmpty()
    )
    val totalQueueDurationMs = remember(queue) { mutableQueue.sumOf { it.durationMs } }

    var pendingUndo by remember { mutableStateOf<RemovedQueueItem?>(null) }
    var restoreRevision by remember { mutableIntStateOf(0) }
    val listScope = rememberCoroutineScope()

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (pendingUndo != null) 88.dp else 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "queue_header") {
                GlassQueueHeaderSection(
                    trackCount = mutableQueue.size,
                    remainingDurationText = formatQueueDuration(totalQueueDurationMs),
                    accent = dominantColors.accent,
                    isLocked = isQueueLocked,
                    hasSleepTimer = SleepTimerManager.isTimerRunning,
                    isShuffleEnabled = QueueManager.isShuffleEnabled,
                    repeatMode = QueueManager.repeatMode,
                    isAutoplayEnabled = QueueManager.isAutoplayEnabled,
                    onToggleLock = {
                        isQueueLocked = !isQueueLocked
                        Toast.makeText(context, if (isQueueLocked) "Queue locked" else "Queue unlocked", Toast.LENGTH_SHORT).show()
                    },
                    onSleepTimerClick = { showSleepTimerDialog = true },
                    onToggleShuffle = { QueueManager.toggleShuffle() },
                    onCycleRepeat = { QueueManager.cycleRepeatMode() },
                    onToggleAutoplay = { QueueManager.isAutoplayEnabled = !QueueManager.isAutoplayEnabled },
                    onClearClick = {
                        QueueManager.clearUpcoming()
                        Toast.makeText(context, "Upcoming songs cleared", Toast.LENGTH_SHORT).show()
                    },
                    onSavePlaylistClick = {
                        val name = "Queue " + SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date())
                        val created = PlaylistManager.createPlaylistWithTracks(name, QueueManager.currentQueue)
                        Toast.makeText(
                            context,
                            if (created != null) "Saved as \"$name\"" else "Couldn't save playlist",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                )
            }

            if (mutableQueue.isEmpty()) {
                item(key = "queue_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No songs in queue", color = Color.White.copy(alpha = 0.7f))
                    }
                }
            }

            itemsIndexed(
                items = mutableQueue,
                key = { _, track -> track.id },
                contentType = { _, _ -> "queue_track_card" },
            ) { index, track ->
                ReorderableItem(state = reorderableState, key = track.id) { isDragging ->
                    val isActive = track.id == currentPlayingId

                    SwipeableGlassQueueRow(
                        itemKey = track.id,
                        track = track,
                        isCurrent = isActive,
                        isDragging = isDragging,
                        isAnyDragging = reorderableState.isAnyItemDragging,
                        canSwipeRemove = !isQueueLocked && (index != currentIndex || mutableQueue.size > 1),
                        restoreRevision = restoreRevision,
                        accent = dominantColors.accent,
                        dragHandleModifier = if (isQueueLocked) Modifier else Modifier.draggableHandle(),
                        onClick = { onTrackSelected(track) },
                        onSwipedToRemove = {
                            val snapshot = QueueManager.removeTrackAtWithSnapshot(index)
                            if (snapshot != null) {
                                pendingUndo = snapshot
                                if (snapshot.wasCurrent) {
                                    val next = QueueManager.currentTrack
                                    if (next != null) onTrackSelected(next)
                                }
                            }
                        },
                    )
                }
            }
        }

        QueueUndoToast(
            pending = pendingUndo,
            accent = dominantColors.accent,
            onUndo = { item ->
                pendingUndo = null
                val restoredAt = QueueManager.restoreTrack(item)
                restoreRevision++
                listScope.launch {
                    val visible = lazyListState.layoutInfo.visibleItemsInfo.any { it.index == (headerCount + restoredAt) }
                    if (!visible) lazyListState.animateScrollToItem(headerCount + restoredAt)
                }
            },
            onTimeout = { expiredToken ->
                if (pendingUndo?.token == expiredToken) {
                    pendingUndo = null
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        )
    }

    SongMenuHost(
        state = songMenuState,
        actions = SongMenuActions(
            onPlayNext = { trk ->
                QueueManager.addNext(trk)
                Toast.makeText(context, "Playing next: ${trk.title}", Toast.LENGTH_SHORT).show()
            },
            onPlayLast = { trk ->
                QueueManager.addTrack(trk)
                Toast.makeText(context, "Added to end of queue", Toast.LENGTH_SHORT).show()
            },
            onAddToLibrary = { trk -> LikedSongsManager.toggleLike(trk) },
            onToggleFavorite = { trk -> LikedSongsManager.toggleLike(trk) },
            onToggleDownload = { trk -> downloadTrackToDevice(context, trk) },
            onShare = { trk -> shareTrack(context, trk) }
        ),
        contextFor = { trk ->
            SongMenuContext(
                inLibrary = LikedSongsManager.isLiked(trk),
                isFavorite = LikedSongsManager.isLiked(trk),
                isDownloaded = DownloadedSongsManager.isDownloaded(trk)
            )
        }
    )

    if (showSleepTimerDialog) {
        GlassSleepTimerDialog(
            initialMinutes = sleepTimerValue,
            onDismiss = { showSleepTimerDialog = false }
        )
    }
}

@Composable
private fun RowScope.QueueToggleChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .weight(1f)
            .height(36.dp)
            .appGlass(
                shape = RoundedCornerShape(16.dp),
                tier = if (active) GlassTier.ACCENT else GlassTier.SUBTLE,
                sampleBackdrop = false
            )
            .bouncyClick(onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = QueuePillTextStyle,
            color = Color.White
        )
    }
}

@Composable
private fun LyraQueueTrackCard(
    track: Track,
    isPlayingNow: Boolean,
    isDragging: Boolean,
    isLocked: Boolean,
    onClick: () -> Unit,
    dragHandleModifier: Modifier,
    onRemove: () -> Unit,
    onMore: () -> Unit = {},
    activeAccentColor: Color
) {
    val rowShape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isPlayingNow || isDragging) 12.dp else 4.dp,
                vertical = 1.5.dp,
            )
            .clip(rowShape)
            .background(
                when {
                    isDragging -> Color(0xFF28252B).copy(alpha = 0.96f)
                    isPlayingNow -> activeAccentColor.copy(alpha = 0.22f)
                    else -> Color.Transparent
                }
            )
            .then(
                if (isDragging) Modifier.border(0.8.dp, Color.White.copy(alpha = 0.22f), rowShape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(
                start = if (isPlayingNow || isDragging) 10.dp else 16.dp,
                end = if (isPlayingNow || isDragging) 6.dp else 12.dp,
                top = 7.dp,
                bottom = 7.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (isPlayingNow) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Now playing",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isPlayingNow) activeAccentColor else Color.White,
                style = QueueTrackTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val automixTag = remember(track.id, SettingsManager.isAutomixEnabled) {
                if (SettingsManager.isAutomixEnabled) {
                    val analysis = AutomixEngine.getOrEstimateAnalysis(track)
                    val camelot = AutomixCompatibilityAnalyzer.toCamelotCode(analysis.key) ?: analysis.key
                    "${analysis.bpm.toInt()} BPM • $camelot"
                } else null
            }
            val subtitleText = remember(track.artist, track.durationMs, automixTag) {
                val cleanArtist = track.artist.replace(", ", " & ")
                when {
                    automixTag != null -> "$cleanArtist • $automixTag"
                    track.durationMs > 0L -> "$cleanArtist • ${formatQueueDuration(track.durationMs)}"
                    else -> cleanArtist
                }
            }
            Text(
                text = subtitleText,
                color = if (isPlayingNow) activeAccentColor.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.56f),
                style = QueueTrackSubStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(6.dp))

        if (!isLocked) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(dragHandleModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "Reorder",
                    tint = Color.White.copy(alpha = if (isDragging) 1f else 0.48f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun InlineQueueHeader(
    songCount: Int,
    totalDurationMs: Long,
    isLocked: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    isAutoplayOn: Boolean,
    hasUpcoming: Boolean,
    onToggleLock: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleAutoplay: () -> Unit,
    onClearUpcoming: () -> Unit,
    onSaveAsPlaylist: () -> Unit,
    onSortDjMix: () -> Unit
) {
    val accent = LocalAppGlassAccent.current

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Playing Next",
                    color = Color.White,
                    style = QueueHeaderTitleStyle,
                )
                Text(
                    text = "$songCount tracks • ${formatQueueDuration(totalDurationMs)}",
                    color = Color.White.copy(alpha = 0.56f),
                    style = QueueHeaderSubStyle,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = if (isLocked) GlassTier.ACCENT else GlassTier.SUBTLE,
                            sampleBackdrop = false
                        )
                        .bouncyClick(onToggleLock),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = "Lock Queue",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .appGlass(
                            shape = CircleShape,
                            tier = if (SleepTimerManager.isTimerRunning) GlassTier.ACCENT else GlassTier.SUBTLE,
                            sampleBackdrop = false
                        )
                        .bouncyClick(onOpenSleepTimer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = "Sleep Timer",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueToggleChip(Icons.Default.Shuffle, "Shuffle", isShuffleOn, onToggleShuffle)
            QueueToggleChip(
                if (repeatMode == 2) Icons.Default.RepeatOne else Icons.Default.Repeat,
                when (repeatMode) { 2 -> "One"; 1 -> "All"; else -> "Repeat" },
                repeatMode > 0,
                onToggleRepeat
            )
            QueueToggleChip(Icons.Default.AllInclusive, "Autoplay", isAutoplayOn, onToggleAutoplay)
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasUpcoming && !isLocked) {
                GlassPill(
                    selected = false,
                    onClick = onClearUpcoming,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Clear", color = Color.White.copy(alpha = 0.85f), style = QueuePillTextStyle)
                }
            }
            GlassPill(
                selected = false,
                onClick = onSaveAsPlaylist,
                modifier = Modifier.height(30.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text("Save Playlist", color = Color.White.copy(alpha = 0.88f), style = QueuePillTextStyle)
            }
            if (SettingsManager.isAutomixEnabled && hasUpcoming && !LyricLinkStore.isActive) {
                GlassPill(
                    selected = true,
                    onClick = onSortDjMix,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("Sort DJ Mix", color = Color.White, style = QueuePillTextStyle)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** Shared Liquid Glass Sleep Timer Dialog (replaces both opaque AlertDialogs in QueueBottomSheet.kt). */
@Composable
private fun GlassSleepTimerDialog(
    initialMinutes: Float,
    onDismiss: () -> Unit,
) {
    var minutes by remember { mutableFloatStateOf(initialMinutes) }
    val accent = LocalAppGlassAccent.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassDialogSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text("Sleep Timer", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "${minutes.roundToInt()} Minutes",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(8.dp))
            Slider(
                value = minutes,
                onValueChange = { minutes = it },
                valueRange = 5f..120f,
                steps = (120 - 5) / 5 - 1,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = accent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    if (SleepTimerManager.isTimerRunning) SleepTimerManager.stopTimer()
                    onDismiss()
                }) {
                    Text(if (SleepTimerManager.isTimerRunning) "Stop Timer" else "Cancel", color = Color.White.copy(alpha = 0.70f))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        SleepTimerManager.startTimer(minutes.roundToInt())
                        onDismiss()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)
                ) {
                    Text("Start Timer", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\QueueBottomSheet.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\QueueManager.kt =====
package com.deep.musicplayer

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.deep.musicplayer.automix.AutomixQueuePlanner
import com.deep.musicplayer.automix.LyricLinkStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * QueueManager - Master Queue State Manager
 * Features Polymorphic Queue Strategies (List, ArtistRadio, PersonalizedMix, Album),
 * Infinite Smart Auto-Replenishment, Shuffle, Repeat Modes, and Autoplay Toggle.
 */
object QueueManager {
    private const val TAG = "QueueManager"
    private val scope = CoroutineScope(Dispatchers.IO)

    var activeQueue by mutableStateOf<Queue>(EmptyQueue)
        private set

    var currentQueue by mutableStateOf<List<Track>>(emptyList())
        private set

    var originalQueue by mutableStateOf<List<Track>>(emptyList())
        private set

    var currentIndex by mutableIntStateOf(-1)
        private set

    var isAutoplayEnabled by mutableStateOf(true)

    var isShuffleEnabled by mutableStateOf(false)
        private set

    var repeatMode by mutableIntStateOf(0) // 0: Off, 1: Repeat All, 2: Repeat One

    var onRepeatModeChanged: ((Int) -> Unit)? = null

    private var isReplenishing = false

    val currentTrack: Track?
        get() = currentQueue.getOrNull(currentIndex)

    /**
     * Sets queue using a polymorphic Queue strategy.
     */
    fun setQueue(queue: Queue) {
        activeQueue = queue
        scope.launch(Dispatchers.Main) {
            try {
                val status = queue.getInitialStatus().filterSafe()
                originalQueue = status.tracks
                val safeIndex = status.startIndex.coerceIn(0, (status.tracks.size - 1).coerceAtLeast(0))

                if (isShuffleEnabled && status.tracks.size > 1) {
                    val activeTrack = status.tracks.getOrNull(safeIndex)
                    val restShuffled = (status.tracks.filterIndexed { idx, _ -> idx != safeIndex }).shuffled()
                    currentQueue = if (activeTrack != null) listOf(activeTrack) + restShuffled else status.tracks.shuffled()
                    currentIndex = 0
                } else {
                    currentQueue = status.tracks
                    currentIndex = safeIndex
                }
                checkAndTriggerAutoReplenish()
            } catch (e: Exception) {
                Log.w(TAG, "Error initializing queue from strategy: ${e.message}")
            }
        }
    }

    /**
     * Sets queue using a list of tracks (wraps into ListQueue).
     */
    fun setQueue(tracks: List<Track>, startIndex: Int = 0, title: String? = null) {
        val queue = ListQueue(title = title, tracks = tracks, startIndex = startIndex)
        activeQueue = queue
        originalQueue = tracks
        val safeIndex = startIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))

        if (isShuffleEnabled && tracks.size > 1) {
            val activeTrack = tracks.getOrNull(safeIndex)
            val restShuffled = (tracks.filterIndexed { idx, _ -> idx != safeIndex }).shuffled()
            currentQueue = if (activeTrack != null) listOf(activeTrack) + restShuffled else tracks.shuffled()
            currentIndex = 0
        } else {
            currentQueue = tracks
            currentIndex = safeIndex
        }
        checkAndTriggerAutoReplenish()
    }

    fun jumpToIndex(index: Int) {
        if (index in currentQueue.indices) {
            currentIndex = index
            checkAndTriggerAutoReplenish()
        }
    }

    fun jumpToTrack(track: Track) {
        val index = currentQueue.indexOfFirst { it.id == track.id }
        if (index != -1) {
            currentIndex = index
            checkAndTriggerAutoReplenish()
        }
    }

    private fun avoidIdentityShuffle(original: List<Track>, shuffled: List<Track>): List<Track> {
        if (original.size <= 1 || shuffled != original) return shuffled
        return shuffled.drop(1) + shuffled.first()
    }

    fun toggleShuffle() {
        isShuffleEnabled = !isShuffleEnabled
        val activeTrack = currentTrack
        if (isShuffleEnabled) {
            if (currentQueue.size > 1) {
                val rest = currentQueue.filter { it.id != activeTrack?.id }
                val shuffledRest = avoidIdentityShuffle(rest, rest.shuffled())
                currentQueue = if (activeTrack != null) listOf(activeTrack) + shuffledRest else avoidIdentityShuffle(currentQueue, currentQueue.shuffled())
                currentIndex = 0
            }
        } else {
            if (originalQueue.isNotEmpty()) {
                currentQueue = originalQueue
                currentIndex = activeTrack?.let { trk -> originalQueue.indexOfFirst { it.id == trk.id } }?.coerceAtLeast(0) ?: 0
            }
        }
    }

    fun cycleRepeatMode(): Int {
        repeatMode = (repeatMode + 1) % 3
        onRepeatModeChanged?.invoke(repeatMode)
        return repeatMode
    }

    fun appendTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val newTracks = tracks.filter { trk -> currentQueue.none { it.id == trk.id } }
        if (newTracks.isNotEmpty()) {
            currentQueue = currentQueue + newTracks
            originalQueue = originalQueue + newTracks
        }
    }

    /** Removes everything after the playing song (keeps history and the current track). */
    fun clearUpcoming() {
        if (currentIndex !in currentQueue.indices) return
        val keep = currentQueue.take(currentIndex + 1)
        val keepIds = keep.map { it.id }.toHashSet()
        currentQueue = keep
        originalQueue = originalQueue.filter { it.id in keepIds }
    }

    /**
     * Restores a saved session exactly as it was (order, shuffle, repeat, autoplay)
     * without reshuffling or triggering auto-replenish.
     */
    fun restoreState(
        tracks: List<Track>,
        index: Int,
        originalOrderIds: List<String>,
        shuffle: Boolean,
        repeat: Int,
        autoplay: Boolean
    ) {
        if (tracks.isEmpty()) return
        val safeIndex = index.coerceIn(0, tracks.lastIndex)
        activeQueue = ListQueue(title = null, tracks = tracks, startIndex = safeIndex)
        currentQueue = tracks
        currentIndex = safeIndex
        isShuffleEnabled = shuffle
        repeatMode = repeat.coerceIn(0, 2)
        isAutoplayEnabled = autoplay

        originalQueue = if (shuffle && originalOrderIds.isNotEmpty()) {
            val byId = tracks.associateBy { it.id }
            val ordered = originalOrderIds.mapNotNull { byId[it] }
            val orderedIds = ordered.map { it.id }.toHashSet()
            ordered + tracks.filter { it.id !in orderedIds }
        } else {
            tracks
        }
        onRepeatModeChanged?.invoke(repeatMode)
    }

    fun addNext(track: Track) {
        val list = currentQueue.toMutableList()
        val insertIndex = (currentIndex + 1).coerceIn(0, list.size)
        list.add(insertIndex, track)
        currentQueue = list
        originalQueue = originalQueue + track
    }

    fun addTracksNext(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val list = currentQueue.toMutableList()
        val insertIndex = (currentIndex + 1).coerceIn(0, list.size)
        list.addAll(insertIndex, tracks)
        currentQueue = list
        originalQueue = originalQueue + tracks
    }

    fun addTrack(track: Track) {
        appendTracks(listOf(track))
    }

    fun hasNext(): Boolean {
        checkAndTriggerAutoReplenish()
        return currentQueue.isNotEmpty()
    }

    fun hasPrevious(): Boolean = currentIndex > 0

    fun peekNext(): Track? {
        if (repeatMode == 2) return null
        if (SettingsManager.isAutomixEnabled) {
            val active = currentTrack
            if (active != null) {
                val upcoming = currentQueue.drop(currentIndex + 1)
                if (upcoming.isNotEmpty()) {
                    val best = AutomixQueuePlanner.selectBestNextTrack(active, upcoming)
                    if (best != null) return best.track
                }
            }
        }
        currentQueue.getOrNull(currentIndex + 1)?.let { return it }
        return if (repeatMode == 1 && currentQueue.size > 1) currentQueue.first() else null
    }

    /**
     * Automix Engine: Evaluates upcoming tracks in queue and selects the best matching song
     * based on BPM & Harmonic Key compatibility to be played next at [currentIndex + 1].
     */
    fun selectBestNextTrackForAutomix(): Track? {
        if (!SettingsManager.isAutomixEnabled) return currentQueue.getOrNull(currentIndex + 1)
        val active = currentTrack ?: return currentQueue.getOrNull(currentIndex + 1)
        val upcoming = currentQueue.drop(currentIndex + 1)
        if (upcoming.isEmpty()) return currentQueue.getOrNull(currentIndex + 1)

        val next = currentQueue.getOrNull(currentIndex + 1)
        if (!isShuffleEnabled && next != null && LyricLinkStore.owns(active.id, next.id)) return next

        // Restrict candidate promotion to Shuffle, Autoplay, or Radio queues so strict playlist order is preserved
        val isDynamicQueue = isShuffleEnabled || isAutoplayEnabled || activeQueue !is ListQueue
        if (isDynamicQueue) {
            val best = AutomixQueuePlanner.selectBestNextTrack(active, upcoming)
            if (best != null && best.originalIndex > 0) {
                val fromIndex = currentIndex + 1 + best.originalIndex
                val toIndex = currentIndex + 1
                moveItem(fromIndex, toIndex)
                Log.i(TAG, "⚡ Automix selected best matching track '${best.track.title}' (BPM: ${best.score.bpmScore}, Key: ${best.score.keyScore}, Total: ${best.score.totalScore}) for next playback.")
            }
        }
        return currentQueue.getOrNull(currentIndex + 1)
    }

    /**
     * Automix Engine: Reorders all upcoming tracks in the queue into an optimal DJ mix sequence
     * based on BPM and Harmonic Key transitions starting from the current playing track.
     */
    fun optimizeUpcomingQueueForAutomix(): Boolean {
        if (LyricLinkStore.isActive && !isShuffleEnabled) return false
        val active = currentTrack ?: return false
        val remainingCount = currentQueue.size - 1 - currentIndex
        if (remainingCount < 2) return false

        val upcoming = currentQueue.drop(currentIndex + 1)
        val sortedUpcoming = AutomixQueuePlanner.sortUpcomingQueueForAutomix(active, upcoming)
        currentQueue = currentQueue.take(currentIndex + 1) + sortedUpcoming
        Log.i(TAG, "⚡ Automix reordered ${sortedUpcoming.size} upcoming tracks for optimal DJ mix transitions.")
        return true
    }

    fun moveToNext(): Track? {
        if (repeatMode == 2 && currentTrack != null) {
            // Repeat One Mode
            return currentTrack
        }

        if (SettingsManager.isAutomixEnabled) {
            selectBestNextTrackForAutomix()
        }

        val nextIndex = currentIndex + 1
        return if (nextIndex in currentQueue.indices) {
            currentIndex = nextIndex
            checkAndTriggerAutoReplenish()
            currentTrack
        } else if (repeatMode == 1 && currentQueue.isNotEmpty()) {
            // Repeat All Queue Mode
            currentIndex = 0
            currentTrack
        } else {
            // FIX: this used to return the CURRENT track here, so when the last song
            // ended (autoplay off, or replenishment failed) it replayed forever and
            // "skip on error" kept retrying the same broken song. Nothing left = null.
            checkAndTriggerAutoReplenish()
            null
        }
    }

    fun moveToPrevious(): Track? {
        return if (hasPrevious()) {
            currentIndex--
            currentTrack
        } else null
    }

    /**
     * Infinite Auto-Replenish Engine:
     * Leverages active Queue strategy nextPage() if available,
     * or falls back to RecommendationEngine blending.
     */
    private fun checkAndTriggerAutoReplenish() {
        if (!isAutoplayEnabled) return

        val active = currentTrack ?: return
        val remaining = currentQueue.size - 1 - currentIndex

        if (remaining <= 3 && !isReplenishing) {
            isReplenishing = true
            Log.d(TAG, "Queue running low ($remaining tracks remaining). Triggering Smart Auto-Replenish...")

            scope.launch {
                try {
                    val nextTracks: List<Track> = if (activeQueue.hasNextPage()) {
                        activeQueue.nextPage()
                    } else {
                        val radioTracks = RecommendationEngine.generateArtistRadio(active.artist)
                        val personalized = RecommendationEngine.getPersonalizedSuggestions()
                        (radioTracks + personalized)
                    }

                    val blended = nextTracks
                        .filter { trk -> currentQueue.none { it.id == trk.id } }
                        .distinctBy { it.id }
                        .shuffled()
                        .take(15)

                    if (blended.isNotEmpty()) {
                        appendTracks(blended)
                        Log.d(TAG, "Successfully auto-appended ${blended.size} smart tracks to queue!")
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Auto-replenish error: ${e.message}")
                } finally {
                    isReplenishing = false
                }
            }
        }
    }

    fun moveItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices) return
        val list = currentQueue.toMutableList()
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        val newCurrentIndex = when {
            currentIndex == fromIndex -> toIndex
            fromIndex < toIndex && currentIndex in (fromIndex + 1)..toIndex -> currentIndex - 1
            fromIndex > toIndex && currentIndex in toIndex..<fromIndex -> currentIndex + 1
            else -> currentIndex
        }
        currentQueue = list
        currentIndex = newCurrentIndex
    }

    fun moveTrack(fromIndex: Int, toIndex: Int) {
        moveItem(fromIndex, toIndex)
    }

    fun removeAt(index: Int) {
        if (index !in currentQueue.indices) return
        val list = currentQueue.toMutableList()
        list.removeAt(index)
        val newCurrentIndex = when {
            index < currentIndex -> currentIndex - 1
            index == currentIndex -> if (list.isEmpty()) -1 else currentIndex.coerceAtMost(list.size - 1)
            else -> currentIndex
        }
        currentQueue = list
        currentIndex = newCurrentIndex
    }

    fun removeTrackAt(index: Int) {
        removeAt(index)
    }

    /**
     * Removes a track and returns a snapshot so Undo can restore it to the exact slot.
     * Returns null if index is out of bounds or if it's the sole remaining track.
     */
    fun removeTrackAtWithSnapshot(index: Int): RemovedQueueItem? {
        if (index !in currentQueue.indices) return null
        if (index == currentIndex && currentQueue.size <= 1) return null

        val wasCurrent = index == currentIndex
        val removedTrack = currentQueue[index]
        removeAt(index)

        return RemovedQueueItem(
            track = removedTrack,
            originalIndex = index,
            wasCurrent = wasCurrent,
        )
    }

    /**
     * Restores a removed track to its original index while keeping currentIndex aligned
     * with whichever track PlaybackService is currently playing.
     */
    fun restoreTrack(item: RemovedQueueItem): Int {
        val insertIdx = item.originalIndex.coerceIn(0, currentQueue.size)
        val hadItemsBeforeInsert = currentQueue.isNotEmpty()
        val list = currentQueue.toMutableList()
        list.add(insertIdx, item.track)
        currentQueue = list

        if (hadItemsBeforeInsert && insertIdx <= currentIndex) {
            currentIndex = (currentIndex + 1).coerceAtMost(currentQueue.lastIndex)
        }
        return insertIdx
    }
}

data class RemovedQueueItem(
    val track: Track,
    val originalIndex: Int,
    val wasCurrent: Boolean,
    val token: Long = System.nanoTime(),
)

===== END FILE: app\src\main\java\com\deep\musicplayer\QueueManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\QueuePersistenceHelper.kt =====
package com.deep.musicplayer

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object QueuePersistenceHelper {
    private const val PREF_NAME = "music_player_state_prefs"
    private const val KEY_QUEUE = "saved_queue_tracks"
    private const val KEY_INDEX = "saved_queue_index"
    private const val KEY_POSITION = "saved_playback_position"

    fun saveQueueState(context: Context, queue: List<Track>, currentIndex: Int, positionMs: Long) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val gson = Gson()
        prefs.edit().apply {
            putString(KEY_QUEUE, gson.toJson(queue))
            putInt(KEY_INDEX, currentIndex)
            putLong(KEY_POSITION, positionMs)
            apply()
        }
    }

    data class SavedState(val queue: List<Track>, val currentIndex: Int, val positionMs: Long)

    fun loadQueueState(context: Context): SavedState? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_QUEUE, null) ?: return null
        val index = prefs.getInt(KEY_INDEX, 0)
        val position = prefs.getLong(KEY_POSITION, 0L)

        return try {
            val type = object : TypeToken<List<Track>>() {}.type
            val queue: List<Track> = Gson().fromJson(json, type)
            SavedState(queue, index, position)
        } catch (e: Exception) {
            null
        }
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\QueuePersistenceHelper.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\RecentlyPlayedManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import com.google.gson.Gson

object RecentlyPlayedManager {
    private const val TAG = "RecentlyPlayedManager"
    private const val PREFS_NAME = "lyra_recently_played_prefs"
    private const val KEY_RECENT_TRACKS = "recently_played_tracks"
    private const val MAX_RECENT_TRACKS = 30

    private lateinit var prefs: SharedPreferences
    private val gson = Gson()

    val recentlyPlayedTracks = mutableStateListOf<Track>()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        loadFromPrefs()
    }

    private fun loadFromPrefs() {
        if (!::prefs.isInitialized) return
        val json = prefs.getString(KEY_RECENT_TRACKS, null)
        if (!json.isNullOrBlank()) {
            try {
                val array = gson.fromJson(json, Array<Track>::class.java)
                val loaded = array?.toList() ?: emptyList()
                recentlyPlayedTracks.clear()
                recentlyPlayedTracks.addAll(loaded)
                Log.d(TAG, "Successfully loaded ${recentlyPlayedTracks.size} recently played tracks from disk")
            } catch (e: Exception) {
                Log.e(TAG, "Error loading recently played tracks: ${e.message}", e)
            }
        }
    }

    private fun saveToPrefs() {
        if (!::prefs.isInitialized) return
        try {
            val json = gson.toJson(recentlyPlayedTracks.toList())
            prefs.edit().putString(KEY_RECENT_TRACKS, json).commit()
            Log.d(TAG, "Successfully committed ${recentlyPlayedTracks.size} recently played tracks to disk")
        } catch (e: Exception) {
            Log.e(TAG, "Error saving recently played tracks: ${e.message}", e)
        }
    }

    fun addTrack(track: Track) {
        recentlyPlayedTracks.removeAll { it.id == track.id }
        recentlyPlayedTracks.add(0, track)

        if (recentlyPlayedTracks.size > MAX_RECENT_TRACKS) {
            recentlyPlayedTracks.removeAt(recentlyPlayedTracks.size - 1)
        }
        saveToPrefs()
    }

    fun clearHistory() {
        recentlyPlayedTracks.clear()
        saveToPrefs()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\RecentlyPlayedManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\RecommendationEngine.kt =====
package com.deep.musicplayer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.random.Random

object RecommendationEngine {

    suspend fun getPersonalizedSuggestions(): List<Track> = coroutineScope {
        val recentTracks: List<Track> = RecentlyPlayedManager.recentlyPlayedTracks.toList()
        val likedTracksList: List<Track> = LikedSongsManager.likedTracks.value

        val taste = TasteProfileManager.snapshot()
        val recentIds = recentTracks.map { it.id }.toSet()
        val likedIds = likedTracksList.map { it.id }.toSet()
        val hiddenArtists = taste.hiddenArtists
        val artistScores = mutableMapOf<String, Double>()
        taste.tracks.forEach { entry ->
            val artist = entry.track.artist.trim()
            if (artist.isNotBlank() && artist != "Unknown Artist" && artist != "Various Artists" &&
                artist.lowercase() !in hiddenArtists && entry.track.id !in taste.dislikedTrackIds
            ) {
                val score = (entry.listenedMs / 30_000.0).coerceAtMost(20.0) +
                    entry.searchSelections * 3.0 +
                    entry.completedCount * 5.0 -
                    entry.skippedCount * 5.0 +
                    (if (entry.track.id in recentIds) 1.0 else 0.0) +
                    (if (entry.track.id in likedIds) 6.0 else 0.0)
                artistScores[artist] = (artistScores[artist] ?: 0.0) + score.coerceAtLeast(0.0)
            }
        }
        (recentTracks + likedTracksList).forEach { track ->
            if (track.artist.isNotBlank() && track.artist != "Unknown Artist" &&
                track.artist != "Various Artists" && track.artist.lowercase() !in hiddenArtists
            ) {
                artistScores[track.artist] = (artistScores[track.artist] ?: 0.0) + 1.0
            }
        }
        val userArtists = artistScores.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(3)
        val searchSeeds = taste.searches
            .sortedWith(compareByDescending<TasteSearch> { it.count }.thenByDescending { it.lastSearchedAt })
            .map { it.query }
            .take(2)

        if (userArtists.isEmpty() && searchSeeds.isEmpty()) {
            return@coroutineScope ContentSanitizer.filterSafeTracks(MusicRepository.getTrendingTracks())
                .filter { it.id !in taste.dislikedTrackIds && it.artist.trim().lowercase() !in hiddenArtists }
                .take(20)
        }

        val suggestedTracks = mutableListOf<Track>()

        val deferreds = userArtists.map { artist ->
            async(Dispatchers.IO) {
                MusicRepository.search("$artist Hits")
            }
        } + searchSeeds.map { query ->
            async(Dispatchers.IO) { MusicRepository.search(query) }
        }

        val results = deferreds.awaitAll()
        results.forEach { trackList ->
            suggestedTracks.addAll(trackList)
        }

        val trackProfiles = taste.tracks.associateBy { it.track.id }
        val tieBreakers = suggestedTracks.associate { it.id to Random.nextDouble(0.0, 0.1) }
        val ranked = ContentSanitizer.filterSafeTracks(suggestedTracks)
            .filter { it.id !in taste.dislikedTrackIds && it.artist.trim().lowercase() !in hiddenArtists }
            .distinctBy { it.id }
            .sortedByDescending { track ->
                val profile = trackProfiles[track.id]
                (artistScores[track.artist] ?: 0.0) -
                    (profile?.skippedCount ?: 0) * 8.0 +
                    (profile?.completedCount ?: 0) * 8.0 +
                    (if (track.id in likedIds) 10.0 else 0.0) +
                    (tieBreakers[track.id] ?: 0.0)
            }
        val result = mutableListOf<Track>()
        val resultArtistCounts = mutableMapOf<String, Int>()
        ranked.forEach { track ->
            val count = resultArtistCounts[track.artist] ?: 0
            if (count < 4) {
                result += track
                resultArtistCounts[track.artist] = count + 1
            }
        }
        result.take(20)
    }

    suspend fun generateArtistRadio(artistName: String): List<Track> = coroutineScope {
        val reqCatalog = async(Dispatchers.IO) { MusicRepository.getArtistCatalog(artistName) }
        val catalog = reqCatalog.await()

        val radioTracks = mutableListOf<Track>()
        radioTracks.addAll(catalog.topSongs)

        if (catalog.similarArtists.isNotEmpty()) {
            val similarDeferreds = catalog.similarArtists.take(4).map { simArtist ->
                async(Dispatchers.IO) {
                    MusicRepository.search("${simArtist.name} Hits")
                }
            }
            val simResults = similarDeferreds.awaitAll()
            simResults.forEach { list ->
                radioTracks.addAll(list.take(5))
            }
        }

        ContentSanitizer.filterSafeTracks(radioTracks.distinctBy { it.id }).shuffled()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\RecommendationEngine.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\ResumeTracker.kt =====
package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences

object ResumeTracker {
    private const val KEY = "last_playback_resume"
    private const val MAX_POS_MS = 30 * 60_000L  // sanitize suspiciously large positions

    data class Snapshot(val trackId: String?, val positionMs: Long, val isPlaying: Boolean, val timestampMs: Long)

    fun save(ctx: Context, trackId: String?, posMs: Long, isPlaying: Boolean) {
        val snap = Snapshot(trackId, posMs.coerceAtMost(MAX_POS_MS), isPlaying, System.currentTimeMillis())
        prefsOf(ctx).edit().apply {
            putString(KEY, buildString {
                append(snap.trackId)
                append("\u0001POSITION\u0001")
                append(snap.positionMs)
                append("\u0001PLAYING\u0001")
                append(snap.isPlaying)
                append("\u0001TS\u0001")
                append(snap.timestampMs)
            }).toString()
        }.apply()
    }

    fun load(ctx: Context): Snapshot? {
        val raw = prefsOf(ctx).getString(KEY, null) ?: return null
        if (raw.isEmpty()) return null
        val parts = raw.split("\u0001")
        if (parts.size != 5) return null
        val id = parts[0].trim()
        val pos = parts[1].trim().toLongOrNull() ?: return null
        val playing = parts[2].trim() == "true"
        val ts = parts[4].trim().toLongOrNull() ?: return null
        return Snapshot(id, pos, playing, ts)
    }

    fun clear(ctx: Context) {
        prefsOf(ctx).edit().remove(KEY).apply()
    }

    private fun prefsOf(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("lyra_settings_prefs", Context.MODE_PRIVATE)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\ResumeTracker.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SearchHistoryManager.kt =====
package com.deep.musicplayer

import android.content.Context
import android.content.SharedPreferences

object SearchHistoryManager {
    private const val PREF_NAME = "lyra_search_history"
    private const val KEY_HISTORY = "history_list"
    private const val MAX_HISTORY_SIZE = 10

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun getHistory(context: Context): List<String> {
        val raw = getPrefs(context).getString(KEY_HISTORY, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("|||").filter { it.isNotBlank() }
    }

    fun addQuery(context: Context, query: String) {
        val qTrim = query.trim()
        if (qTrim.isBlank()) return
        val current = getHistory(context).toMutableList()
        current.remove(qTrim)
        current.add(0, qTrim)
        val trimmed = current.take(MAX_HISTORY_SIZE)
        getPrefs(context).edit().putString(KEY_HISTORY, trimmed.joinToString("|||")).apply()
    }

    fun removeQuery(context: Context, query: String) {
        val current = getHistory(context).toMutableList()
        current.remove(query.trim())
        getPrefs(context).edit().putString(KEY_HISTORY, current.joinToString("|||")).apply()
    }

    fun clearHistory(context: Context) {
        getPrefs(context).edit().remove(KEY_HISTORY).apply()
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SearchHistoryManager.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SearchStateHolder.kt =====
package com.deep.musicplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object SearchStateHolder {
    var searchQuery by mutableStateOf("")
    var richResult by mutableStateOf(RichSearchResult())
    var isLoading by mutableStateOf(false)
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SearchStateHolder.kt =====

===== BEGIN FILE: app\src\main\java\com\deep\musicplayer\SearchSuggestionsRepository.kt =====
package com.deep.musicplayer

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object SearchSuggestionsRepository {
    private const val TAG = "SearchSuggestionsRepo"

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    /**
     * Fetches real-time search-as-you-type auto-complete suggestions.
     */
    suspend fun getSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$encoded"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val suggestions = mutableListOf<String>()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@withContext emptyList()
                val jsonArray = JSONArray(body)
                if (jsonArray.length() > 1) {
                    val items = jsonArray.getJSONArray(1)
                    for (i in 0 until items.length()) {
                        val suggestion = items.getString(i)
                        if (suggestion.isNotBlank()) {
                            suggestions.add(suggestion)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching search suggestions for query=$query", e)
        }
        suggestions
    }
}

===== END FILE: app\src\main\java\com\deep\musicplayer\SearchSuggestionsRepository.kt =====

