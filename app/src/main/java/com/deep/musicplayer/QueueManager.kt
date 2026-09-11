package com.deep.musicplayer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object QueueManager {
    var currentQueue by mutableStateOf<List<Track>>(emptyList())
        private set
    var currentIndex by mutableIntStateOf(-1)
        private set

    val currentTrack: Track?
        get() = currentQueue.getOrNull(currentIndex)

    fun setQueue(tracks: List<Track>, startIndex: Int) {
        currentQueue = tracks
        currentIndex = startIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
    }

    fun jumpToIndex(index: Int) {
        if (index in currentQueue.indices) {
            currentIndex = index
        }
    }

    fun appendTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val newTracks = tracks.filter { trk -> currentQueue.none { it.id == trk.id } }
        if (newTracks.isNotEmpty()) {
            currentQueue = currentQueue + newTracks
        }
    }

    fun hasNext(): Boolean = currentIndex < currentQueue.size - 1

    fun hasPrevious(): Boolean = currentIndex > 0

    fun moveToNext(): Track? {
        return if (hasNext()) {
            currentIndex++
            currentTrack
        } else null
    }

    fun moveToPrevious(): Track? {
        return if (hasPrevious()) {
            currentIndex--
            currentTrack
        } else null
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
}