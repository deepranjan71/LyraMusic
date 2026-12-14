package com.deep.musicplayer

/**
 * ArtistCredit - Represents an individual artist credited on a track
 */
data class ArtistCredit(
    val name: String,
    val browseId: String? = null
)

object ArtistCreditParser {
    private val SEPARATORS_REGEX = Regex("(?i)\\s*(?:,|&|\\band\\b|\\bft\\.?\\b|\\bfeat\\.?\\b|\\bfeaturing\\b)\\s*")

    /**
     * Splits an artist byline string into individual credited artist objects.
     * e.g. "Drake, Future & Metro Boomin" -> [ArtistCredit("Drake"), ArtistCredit("Future"), ArtistCredit("Metro Boomin")]
     */
    fun parseCredits(artistByline: String): List<ArtistCredit> {
        val trimmed = artistByline.trim()
        if (trimmed.isBlank()) return emptyList()

        val names = trimmed.split(SEPARATORS_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (names.isEmpty()) {
            return listOf(ArtistCredit(name = trimmed))
        }

        return names.map { name ->
            ArtistCredit(name = name)
        }
    }
}
