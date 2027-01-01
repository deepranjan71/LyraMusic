package com.deep.musicplayer.ui.player

import java.util.Locale

data class CleanCanvasMeta(
    val title: String,
    val primaryArtist: String,
    val rawTitle: String,
)

object CanvasMetadataSanitizer {

    private val LABEL_OR_CHANNEL_REGEX = Regex(
        """(?i)\b(t-series|zee music|sony music|saregama|tips official|yrf|yash raj|speed records|desi melodies|white hill|vevo|official|records|music company|entertainment|various artists|unknown artist|youtube music)\b"""
    )

    private val BRACKETS_REGEX = Regex("""\([^)]*\)|\[[^\]]*\]|\{[^}]*\}""")
    private val NOISE_TAIL_REGEX = Regex(
        """(?i)\b(official\s*(music\s*)?(video|audio|lyric|visualizer|mv)|full\s*(song|video|audio)|lyric\s*video|lyrical|4k|hd|remastered|audio\s*only|slowed|reverb|sped\s*up|feat\.?|ft\.?|prod\.?\s*by)\b.*"""
    )
    private val ARTIST_SPLIT_REGEX = Regex("""(?i)\s*(,|&|•|·|\||/|feat\.?|ft\.?|with|\bx\b|×)\s*""")

    fun sanitize(rawTitle: String, rawArtist: String): CleanCanvasMeta {
        var title = rawTitle.trim()
        var artist = rawArtist
            .replace(Regex("""(?i)\s*-\s*topic$"""), "")
            .replace(Regex("""(?i)vevo$"""), "")
            .trim()

        // Drop pipe-separated channel/movie suffixes like "Song | Movie | Label"
        if (title.contains("|")) {
            title = title.substringBefore("|").trim()
        }
        if (title.contains("//")) {
            title = title.substringBefore("//").trim()
        }

        // If artist is blank or a record label/channel, check if title is formatted as "Artist - Song"
        val artistIsUnusable = artist.isBlank() || LABEL_OR_CHANNEL_REGEX.containsMatchIn(artist)
        if (artistIsUnusable) {
            val dashParts = title.split(Regex("""\s+[-–—]\s+"""), limit = 2)
            if (dashParts.size == 2 && dashParts[0].length in 2..36 && dashParts[1].isNotBlank()) {
                artist = dashParts[0].trim()
                title = dashParts[1].trim()
            } else {
                artist = "" // Better to search by clean title alone than pollute with "T-Series"
            }
        }

        // Strip brackets ("(Official Video)", "(From 'Movie')") and trailing noise
        val cleanedTitle = title
            .replace(BRACKETS_REGEX, " ")
            .replace(NOISE_TAIL_REGEX, " ")
            .replace(Regex("""["'“”‘’]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { rawTitle.trim() }

        val primaryArtist = artist
            .replace(BRACKETS_REGEX, " ")
            .split(ARTIST_SPLIT_REGEX)
            .firstOrNull { it.isNotBlank() && !LABEL_OR_CHANNEL_REGEX.containsMatchIn(it) }
            ?.trim()
            .orEmpty()

        return CleanCanvasMeta(
            title = cleanedTitle,
            primaryArtist = primaryArtist,
            rawTitle = rawTitle.trim(),
        )
    }

    fun isSameTitle(a: String, b: String): Boolean {
        val na = normalizeForCompare(a)
        val nb = normalizeForCompare(b)
        return na.isNotEmpty() && (na == nb || na.contains(nb) || nb.contains(na))
    }

    private fun normalizeForCompare(s: String): String =
        s.lowercase(Locale.ROOT)
            .replace(BRACKETS_REGEX, "")
            .replace(Regex("""[^a-z0-9]"""), "")
}
