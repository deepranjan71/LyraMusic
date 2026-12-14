package com.deep.musicplayer.service

import com.deep.musicplayer.QueueManager
import com.deep.musicplayer.Track

object QueueController {
    fun getNextTrack(): Track? {
        val currentQueue = QueueManager.currentQueue
        if (currentQueue.isEmpty()) return null
        val nextIdx = QueueManager.currentIndex + 1
        return if (nextIdx < currentQueue.size) currentQueue[nextIdx] else null
    }

    fun getPreviousTrack(): Track? {
        val currentQueue = QueueManager.currentQueue
        if (currentQueue.isEmpty()) return null
        val prevIdx = QueueManager.currentIndex - 1
        return if (prevIdx >= 0) currentQueue[prevIdx] else null
    }

    fun canSkipNext(): Boolean = getNextTrack() != null
    fun canSkipPrevious(): Boolean = getPreviousTrack() != null
}
