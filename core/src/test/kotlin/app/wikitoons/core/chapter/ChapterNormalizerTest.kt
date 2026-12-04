package app.wikitoons.core.chapter

import app.wikitoons.core.model.Chapter
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterNormalizerTest {
    @Test
    fun `parses numbers sorts releases and removes provider duplicates`() {
        val chapters = listOf(
            chapter("b", "Chapter 10"),
            chapter("a1", "Chapter 2.5"),
            chapter("a2", "Chapter 2.5"),
            chapter("c", "Prologue"),
            chapter("d", "Ch. 1"),
        )
        val result = ChapterNormalizer.normalize(chapters)
        assertEquals(listOf("d", "a1", "b", "c"), result.map { it.id })
        assertEquals("2.5", result[1].number?.toPlainString())
    }

    @Test
    fun `keeps same numbered specials with different titles`() {
        val chapters = listOf(
            chapter("main", "Chapter 12"),
            chapter("special", "Chapter 12 - Special"),
            chapter("side", "Chapter 12 - Side Story"),
        )
        val result = ChapterNormalizer.normalize(chapters)
        org.junit.Assert.assertEquals(3, result.size)
    }

    @Test
    fun `display count includes every retained release`() {
        val chapters = (1..364).map { chapter("chapter-$it", "Chapter $it") }
        val result = ChapterNormalizer.normalize(chapters)
        org.junit.Assert.assertEquals(364, result.size)
        org.junit.Assert.assertEquals(364, result.last().number?.toInt())
    }

    private fun chapter(id: String, title: String) = Chapter(
        id = id,
        title = title,
        number = null,
        url = "https://example.test/$id",
    )
}
