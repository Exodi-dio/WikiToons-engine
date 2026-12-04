package app.wikitoons.core.metadata

import app.wikitoons.core.model.ExternalId
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogDeduplicatorTest {
    @Test
    fun `merges duplicate entries when enrichment reveals a shared external id`() {
        val first = Series(id = "mangadex:one", title = "Solo Leveling: Ragnarok", kind = SeriesKind.MANHWA, year = 2024)
        val second = Series(
            id = "mangadex:two",
            title = "Solo Leveling: Ragnarok",
            kind = SeriesKind.MANHWA,
            year = 2024,
            externalIds = setOf(ExternalId("anilist", "100")),
        )
        assertEquals(1, CatalogDeduplicator.deduplicate(listOf(first, second)).size)
    }

    @Test
    fun `does not merge same named works from different years`() {
        val first = Series(id = "one", title = "The Return", year = 2018)
        val second = Series(id = "two", title = "The Return", year = 2025)
        assertEquals(2, CatalogDeduplicator.deduplicate(listOf(first, second)).size)
    }
}
