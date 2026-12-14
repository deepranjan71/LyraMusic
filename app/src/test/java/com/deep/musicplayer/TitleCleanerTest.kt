package com.deep.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleCleanerTest {

    @Test
    fun testCleanYouTubeTitle_stripsOfficialVideoAndTopic() {
        val rawTitle = "Peaches (Official Music Video)"
        val rawArtist = "Justin Bieber - Topic"

        val result = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

        assertEquals("Peaches", result.cleanTitle)
        assertEquals("Justin Bieber", result.cleanArtist)
    }

    @Test
    fun testCleanYouTubeTitle_extractsArtistAndTitleFromDashedFormat() {
        val rawTitle = "The Weeknd - Blinding Lyrics (Official Video)"
        val rawArtist = "YouTube Music"

        val result = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

        assertEquals("Blinding Lyrics", result.cleanTitle)
        assertEquals("The Weeknd", result.cleanArtist)
    }

    @Test
    fun testCleanYouTubeTitle_removesBracketsAndExplicitTags() {
        val rawTitle = "God's Plan [Explicit 4K HD]"
        val rawArtist = "Drake"

        val result = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

        assertEquals("God's Plan", result.cleanTitle)
        assertEquals("Drake", result.cleanArtist)
    }

    @Test
    fun testCleanYouTubeTitle_handlesUnknownArtistFallback() {
        val rawTitle = "Unknown Song (Audio)"
        val rawArtist = ""

        val result = TitleCleaner.cleanYouTubeTitle(rawTitle, rawArtist)

        assertEquals("Unknown Song", result.cleanTitle)
        assertEquals("Unknown Artist", result.cleanArtist)
    }
}
