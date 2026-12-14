package com.deep.musicplayer.automix

import com.deep.musicplayer.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AutomixQueuePlannerTest {

    private fun track(id: String, title: String, artist: String = "Artist"): Track {
        return Track(
            id = id,
            title = title,
            artist = artist,
            thumbnailUrl = "",
            durationMs = 200_000L
        )
    }

    @Test
    fun testSelectBestNextTrackSelectsHarmonicMatch() {
        // Track A: 128 BPM, Key 8B (C major)
        val trackA = track("1", "Song A 128 BPM 8B")
        // Track B: 90 BPM, Key 2B (F# major) - Incompatible
        val trackB = track("2", "Song B 90 BPM 2B")
        // Track C: 128 BPM, Key 8A (A minor) - Perfect Relative Key match!
        val trackC = track("3", "Song C 128 BPM 8A")

        val candidates = listOf(trackB, trackC)
        val selected = AutomixQueuePlanner.selectBestNextTrack(trackA, candidates)

        assertNotNull(selected)
        assertEquals("Song C 128 BPM 8A", selected?.track?.title)
        assertEquals(1, selected?.originalIndex)
    }

    @Test
    fun testSortUpcomingQueueForAutomixBuildsSmoothSequence() {
        val current = track("0", "Current 120 BPM 8B")
        val trackFar = track("1", "Far 90 BPM 2B")
        val trackClose = track("2", "Close 120 BPM 9B") // 1 step boost
        val trackMedium = track("3", "Medium 122 BPM 10B")

        val candidates = listOf(trackFar, trackClose, trackMedium)
        val sorted = AutomixQueuePlanner.sortUpcomingQueueForAutomix(current, candidates)

        assertEquals(3, sorted.size)
        // First sorted track should be the closest match (trackClose)
        assertEquals("Close 120 BPM 9B", sorted[0].title)
    }
}
