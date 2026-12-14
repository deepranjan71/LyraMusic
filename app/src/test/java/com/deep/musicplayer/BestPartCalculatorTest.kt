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
}
