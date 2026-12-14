package com.deep.musicplayer.lyrics

data class WordTimestamp(
    val word: String,
    val startMs: Long,
    val endMs: Long
)

data class SyllableLyricLine(
    val lineStartMs: Long,
    val lineEndMs: Long,
    val words: List<WordTimestamp>,
    val fullText: String = words.joinToString(" ") { it.word }
)

object EnhancedLrcParser {
    private val LINE_TIME_REGEX = Regex("""\[(\d{2}):(\d{2})(?:\.(\d{2,3}))?\]""")
    private val WORD_TIME_REGEX = Regex("""<(\d{2}):(\d{2})(?:\.(\d{2,3}))?>\s*([^<]*)""")

    fun parse(lrcContent: String): List<SyllableLyricLine> {
        val lines = mutableListOf<SyllableLyricLine>()

        lrcContent.lineSequence().forEach { rawLine ->
            val lineMatch = LINE_TIME_REGEX.find(rawLine) ?: return@forEach
            val lineStartMs = parseTime(lineMatch.groupValues[1], lineMatch.groupValues[2], lineMatch.groupValues[3])

            val remainingText = rawLine.substring(lineMatch.range.last + 1)
            val wordMatches = WORD_TIME_REGEX.findAll(remainingText).toList()

            if (wordMatches.isNotEmpty()) {
                val words = mutableListOf<WordTimestamp>()
                for (i in wordMatches.indices) {
                    val match = wordMatches[i]
                    val startMs = parseTime(match.groupValues[1], match.groupValues[2], match.groupValues[3])
                    val wordText = match.groupValues[4].trim()

                    // Compute duration up to next word or default 500ms
                    val endMs = if (i < wordMatches.lastIndex) {
                        val nextMatch = wordMatches[i + 1]
                        parseTime(nextMatch.groupValues[1], nextMatch.groupValues[2], nextMatch.groupValues[3])
                    } else {
                        startMs + 500L
                    }

                    if (wordText.isNotEmpty()) {
                        words.add(WordTimestamp(wordText, startMs, endMs))
                    }
                }

                if (words.isNotEmpty()) {
                    lines.add(
                        SyllableLyricLine(
                            lineStartMs = lineStartMs,
                            lineEndMs = words.last().endMs,
                            words = words
                        )
                    )
                }
            } else {
                // Fallback for lines without word tags
                val text = remainingText.trim()
                if (text.isNotEmpty()) {
                    lines.add(
                        SyllableLyricLine(
                            lineStartMs = lineStartMs,
                            lineEndMs = lineStartMs + 3000L,
                            words = listOf(WordTimestamp(text, lineStartMs, lineStartMs + 3000L))
                        )
                    )
                }
            }
        }
        return lines.sortedBy { it.lineStartMs }
    }

    private fun parseTime(min: String, sec: String, millis: String?): Long {
        val m = min.toLongOrNull() ?: 0L
        val s = sec.toLongOrNull() ?: 0L
        val ms = when (millis?.length) {
            2 -> (millis.toLongOrNull() ?: 0L) * 10
            3 -> millis.toLongOrNull() ?: 0L
            else -> 0L
        }
        return (m * 60 + s) * 1000 + ms
    }
}
