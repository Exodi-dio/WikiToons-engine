package app.wikitoons.core.chapter

import app.wikitoons.core.match.TitleNormalizer
import app.wikitoons.core.model.Chapter
import java.math.BigDecimal

object ChapterNormalizer {
    private val labelledNumber = Regex("(?i)(?:chapter|chap|ch\\.?|episode|ep\\.?)\\s*#?\\s*(\\d+(?:\\.\\d+)?)")
    private val leadingNumber = Regex("^\\s*#?\\s*(\\d+(?:\\.\\d+)?)(?:\\s|\\-|:|$)")

    fun normalize(chapters: List<Chapter>): List<Chapter> {
        val normalized = chapters.map { chapter ->
            if (chapter.number != null) chapter else chapter.copy(number = parseNumber(chapter.title))
        }
        return normalized
            .distinctBy { chapter ->
                chapter.number?.let {
                    "${chapter.volume}:${it.stripTrailingZeros().toPlainString()}:${TitleNormalizer.normalize(chapter.title)}"
                } ?: "unnumbered:${chapter.id}"
            }
            .sortedWith(
                compareBy<Chapter, BigDecimal?>(nullsLast()) { it.number }
                    .thenBy { it.title }
                    .thenBy { it.id },
            )
    }

    fun parseNumber(title: String): BigDecimal? {
        val value = labelledNumber.find(title)?.groupValues?.get(1)
            ?: leadingNumber.find(title)?.groupValues?.get(1)
        return value?.toBigDecimalOrNull()
    }
}
