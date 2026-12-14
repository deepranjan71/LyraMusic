package com.deep.musicplayer

import java.util.regex.Pattern

object TitleCleaner {

    private val TOPIC_REGEX = Regex("(?i)\\s*-\\s*topic\\b")
    private val TRAILING_PUNCT_REGEX = Regex("[|\\-–—]+\\s*$")

    private val JUNK_PATTERNS = listOf(
        Pattern.compile("(?i)\\s*\\(\\s*official\\s*(music)?\\s*(video|audio|visualizer|lyric\\s*video|mv)?\\s*\\)"),
        Pattern.compile("(?i)\\s*\\[\\s*official\\s*(music)?\\s*(video|audio|visualizer|lyric\\s*video|mv)?\\s*\\]"),
        Pattern.compile("(?i)\\s*\\(\\s*(lyrics?|audio|official|video|mv)\\s*\\)"),
        Pattern.compile("(?i)\\s*\\[\\s*(lyrics?|audio|official|video|mv)\\s*\\]"),
        Pattern.compile("(?i)\\s*\\[\\s*.*?(4k|hd|1080p|720p|uhd|remastered|explicit).*?\\s*\\]"),
        Pattern.compile("(?i)\\s*\\(\\s*.*?(4k|hd|1080p|720p|uhd|remastered|explicit).*?\\s*\\)"),
        Pattern.compile("(?i)\\s*\\|\\s*.*$"),
        Pattern.compile("(?i)\\s*-\\s*official\\s*(music)?\\s*(video|audio).*$"),
        Pattern.compile("(?i)\\s*\\b(full\\s*song|video\\s*song|audio\\s*song)\\b"),
        Pattern.compile("(?i)\\s*\\b(official\\s*video|official\\s*audio|official\\s*music\\s*video)\\b")
    )

    data class CleanResult(
        val cleanTitle: String,
        val cleanArtist: String
    )

    /**
     * Pass 1: Uses Regex to strip uploader-formatted junk from YouTube titles and artist names.
     */
    fun cleanYouTubeTitle(rawTitle: String, rawArtist: String): CleanResult {
        var title = rawTitle.trim()
        var artist = rawArtist.trim()

        if (artist.equals("YouTube Music", ignoreCase = true) || artist.isBlank()) {
            artist = ""
        }
        artist = TOPIC_REGEX.replace(artist, "").trim()

        // Extract Artist - Title if formatted as "Artist - Title" in the video title
        if (title.contains(" - ")) {
            val parts = title.split(" - ", limit = 2)
            val possibleArtist = parts[0].trim()
            val possibleTitle = parts[1].trim()

            if (possibleArtist.isNotBlank() && possibleTitle.isNotBlank()) {
                if (artist.isBlank() || artist.equals("YouTube Music", ignoreCase = true)) {
                    artist = possibleArtist
                }
                title = possibleTitle
            }
        }

        // Apply Junk Cleaning Regex Patterns
        for (pattern in JUNK_PATTERNS) {
            title = pattern.matcher(title).replaceAll("").trim()
            artist = pattern.matcher(artist).replaceAll("").trim()
        }

        // Remove trailing hyphens or pipes
        title = TRAILING_PUNCT_REGEX.replace(title, "").trim()
        artist = TRAILING_PUNCT_REGEX.replace(artist, "").trim()

        if (artist.equals("YouTube Music", ignoreCase = true) || artist.isBlank()) {
            artist = "Unknown Artist"
        }

        return CleanResult(
            cleanTitle = title.ifBlank { rawTitle },
            cleanArtist = artist
        )
    }
}
