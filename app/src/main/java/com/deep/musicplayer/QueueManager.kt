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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    @Volatile private var isReplenishing = false
    private var queueLoadJob: Job? = null
    private var queueGeneration = 0L

    val currentTrack: Track?
        get() = currentQueue.getOrNull(currentIndex)

    /**
     * Sets queue using a polymorphic Queue strategy.
     */
    fun setQueue(queue: Queue) {
        queueLoadJob?.cancel()
        val gen = ++queueGeneration
        activeQueue = queue
        queueLoadJob = scope.launch(Dispatchers.Main) {
            try {
                val status = queue.getInitialStatus().filterSafe()
                if (queueGeneration != gen) return@launch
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
        queueLoadJob?.cancel()
        ++queueGeneration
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
        if (currentTrack?.id == track.id) return
        val list = currentQueue.toMutableList()
        val existingIdx = list.indexOfFirst { it.id == track.id }
        if (existingIdx != -1) {
            list.removeAt(existingIdx)
            if (existingIdx < currentIndex) currentIndex--
        }
        val insertIndex = (currentIndex + 1).coerceIn(0, list.size)
        list.add(insertIndex, track)
        currentQueue = list
        if (originalQueue.none { it.id == track.id }) {
            originalQueue = originalQueue + track
        }
    }

    fun addTracksNext(tracks: List<Track>) {
        val uniqueNew = tracks.distinctBy { it.id }.filter { it.id != currentTrack?.id }
        if (uniqueNew.isEmpty()) return
        val movingIds = uniqueNew.map { it.id }.toHashSet()
        val list = ArrayList<Track>(currentQueue.size + uniqueNew.size)
        var removedBeforeCurrent = 0
        currentQueue.forEachIndexed { idx, existing ->
            if (existing.id in movingIds) {
                if (idx < currentIndex) removedBeforeCurrent++
            } else {
                list.add(existing)
            }
        }
        currentIndex = (currentIndex - removedBeforeCurrent).coerceIn(-1, (list.size - 1).coerceAtLeast(-1))
        val insertIndex = (currentIndex + 1).coerceIn(0, list.size)
        list.addAll(insertIndex, uniqueNew)
        currentQueue = list
        val existingOriginalIds = originalQueue.map { it.id }.toHashSet()
        val toAppendOriginal = uniqueNew.filter { it.id !in existingOriginalIds }
        if (toAppendOriginal.isNotEmpty()) {
            originalQueue = originalQueue + toAppendOriginal
        }
    }

    fun addTrack(track: Track) {
        appendTracks(listOf(track))
    }

    fun hasNext(): Boolean {
        if (currentQueue.isEmpty()) return false
        if (currentIndex < currentQueue.lastIndex) return true
        return repeatMode != 0 || isAutoplayEnabled
    }

    fun hasPrevious(): Boolean = currentIndex > 0

    fun peekNext(): Track? {
        if (repeatMode == 2) return null
        val next = currentQueue.getOrNull(currentIndex + 1)
        if (SettingsManager.isAutomixEnabled) {
            val active = currentTrack
            val isDynamicQueue = isShuffleEnabled || isAutoplayEnabled || activeQueue !is ListQueue
            val protectedByLyricLink = !isShuffleEnabled && active != null && next != null &&
                LyricLinkStore.owns(active.id, next.id)
            if (active != null && isDynamicQueue && !protectedByLyricLink) {
                val upcoming = currentQueue.drop(currentIndex + 1)
                if (upcoming.isNotEmpty()) {
                    val best = AutomixQueuePlanner.selectBestNextTrack(active, upcoming)
                    if (best != null) return best.track
                }
            }
        }
        next?.let { return it }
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
                        withContext(Dispatchers.Main) {
                            appendTracks(blended)
                        }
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
        val removed = list.removeAt(index)
        val newCurrentIndex = when {
            index < currentIndex -> currentIndex - 1
            index == currentIndex -> if (list.isEmpty()) -1 else currentIndex.coerceAtMost(list.size - 1)
            else -> currentIndex
        }
        currentQueue = list
        currentIndex = newCurrentIndex
        if (list.none { it.id == removed.id }) {
            originalQueue = originalQueue.filterNot { it.id == removed.id }
        }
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
        if (originalQueue.none { it.id == item.track.id }) {
            originalQueue = originalQueue + item.track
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
