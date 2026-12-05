package app.wikitoons.core.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProviderPortfolioTest {
    @Test
    fun `catalog is deliberately small and ids match parser constants`() {
        assertEquals(10, ProviderPortfolio.all.size)
        assertEquals(
            setOf("ASURASCANS", "FLAMECOMICS", "VORTEXSCANS", "VIOLETSCANS", "TOPMANHUA", "TOONILY", "HENTAI20", "MANHWA18CC", "HENTAIWEBTOON", "MANHWA18COM"),
            ProviderPortfolio.all.mapTo(HashSet()) { it.id },
        )
        assertFalse(ProviderPortfolio.isAllowed("RANDOM_SOURCE"))
    }
}
