package com.deep.musicplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancedLrcParserTest {

    @Test
    fun testParse_standardLrcLine() {
        val lrc = "[01:23.45]I got my peaches out in Georgia"
        val parsed = EnhancedLrcParser.parse(lrc)

        assertEquals(1, parsed.size)
        assertEquals(83450L, parsed[0].lineStartMs)
        assertEquals("I got my peaches out in Georgia", parsed[0].fullText)
    }

    @Test
    fun testParse_syllableWordTimedLrc() {
        val lrc = "[00:10.00]<00:10.00> I <00:10.50> love <00:11.20> music"
        val parsed = EnhancedLrcParser.parse(lrc)

        assertEquals(1, parsed.size)
        val line = parsed[0]
        assertEquals(10000L, line.lineStartMs)
        assertTrue(line.words.isNotEmpty())
    }

    @Test
    fun testParse_emptyOrInvalidLrc() {
        val lrc = "Invalid LRC line without timestamps\n[ar:Artist]\n[ti:Title]"
        val parsed = EnhancedLrcParser.parse(lrc)

        assertTrue(parsed.isEmpty())
    }
}
