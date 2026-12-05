package app.wikitoons.core.chapter

import app.wikitoons.core.model.Chapter
import app.wikitoons.core.model.ProviderChapters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant

class ChapterCoordinatorTest {
    private val coordinator = ChapterCoordinator()

    @Test
    fun `keeps preferred source when coverage is equal`() {
        val preferred = provider("ASURASCANS", 10)
        val alternative = provider("FLAMECOMICS", 10)
        val selected = coordinator.select("ASURASCANS", listOf(preferred, alternative))!!
        assertEquals("ASURASCANS", selected.providerId)
        assertFalse(selected.fellBack)
    }

    @Test
    fun `falls back when preferred source is incomplete`() {
        val preferred = provider("ASURASCANS", 7)
        val alternative = provider("FLAMECOMICS", 10)
        val selected = coordinator.select("ASURASCANS", listOf(preferred, alternative))!!
        assertEquals("FLAMECOMICS", selected.providerId)
        assertTrue(selected.fellBack)
        assertEquals(10, selected.chapters.size)
    }

    @Test
    fun `unhealthy sources do not win on chapter count`() {
        val preferred = provider("ASURASCANS", 8)
        val alternative = provider("FLAMECOMICS", 100).copy(healthy = false)
        assertEquals("ASURASCANS", coordinator.select("ASURASCANS", listOf(preferred, alternative))?.providerId)
    }

    private fun provider(id: String, count: Int) = ProviderChapters(
        providerId = id,
        chapters = (1..count).map { number ->
            Chapter(
                id = "$id-$number",
                title = "Chapter $number",
                number = BigDecimal(number),
                url = "https://example.test/$id/$number",
            )
        },
        checkedAt = Instant.EPOCH,
    )
}
