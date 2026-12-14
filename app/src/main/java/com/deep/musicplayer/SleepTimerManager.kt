package com.deep.musicplayer

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * SleepTimerManager - BitChord System Clock Deadline Sleep Timer
 * Uses SystemClock.elapsedRealtime() deadline tracking so time changes and UI dismissals
 * never throw off the timer accuracy.
 */
object SleepTimerManager {
    /** Deadline on SystemClock.elapsedRealtime(), or null when no timer is set. */
    val deadline = MutableStateFlow<Long?>(null)

    /** The preset that was chosen (15, 30, 45, 60 min). Null when off. */
    val minutes = MutableStateFlow<Int?>(null)

    /** Pause when the current track ends instead of after a fixed wait. */
    val afterTrack = MutableStateFlow(false)

    /** Durations offered in the picker. */
    val PRESETS = listOf(15, 30, 45, 60)

    var onTimerFinished: (() -> Unit)? = null

    /** Whether any kind of timer is currently armed. */
    val isRunning: Boolean
        get() = deadline.value != null || afterTrack.value

    val isTimerRunning: Boolean
        get() = isRunning

    fun start(mins: Int) {
        afterTrack.value = false
        minutes.value = mins
        deadline.value = SystemClock.elapsedRealtime() + mins * 60_000L
    }

    fun startTimer(mins: Int) = start(mins)

    /** Pause once the track playing right now finishes. */
    fun startAfterTrack() {
        minutes.value = null
        deadline.value = null
        afterTrack.value = true
    }

    fun cancel() {
        minutes.value = null
        deadline.value = null
        afterTrack.value = false
        onTimerFinished?.invoke()
    }

    fun stopTimer() = cancel()

    /** How long is left, or null when no timer is running. */
    fun remainingMs(): Long? =
        deadline.value?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) }
}
