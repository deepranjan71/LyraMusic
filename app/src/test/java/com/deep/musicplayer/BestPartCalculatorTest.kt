package com.deep.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.json.JSONObject

class BestPartCalculatorTest {

    @Test
    fun testParseHeatmap_emptyJsonReturnsNull() {
        val json = JSONObject("{}")
        val heatmap = BestPartCalculator.parseHeatmap(json)

        assertNull(heatmap)
    }

    @Test
    fun testSnap_returnsTargetTimeWhenNoLines() {
        val targetMs = 45_000L
        val snapped = BestPartCalculator.snap(targetMs, emptyList())

        assertEquals(44_000L, snapped)
    }

    @Test
    fun fallbackResultDoesNotPreventUsingLaterHeatmap() {
        val track = Track(id = "best-part-cache-test", durationMs = 180_000L)
        val fallback = BestPartCalculator.calculateBestPartStart(track)
        val heatmap = Heatmap(
            segmentMs = 1_000L,
            intensity = List(100) { if (it in 40..59) 0.8f else 0.1f },
        )

        val resolved = BestPartCalculator.calculateBestPartStart(track, heatmap = heatmap)

        assertEquals(BestPartStart.Source.FALLBACK, fallback.source)
        assertEquals(BestPartStart.Source.HEATMAP, resolved.source)
    }
}
