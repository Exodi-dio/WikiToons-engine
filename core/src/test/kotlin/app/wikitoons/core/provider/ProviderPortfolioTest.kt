package app.wikitoons.core.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProviderPortfolioTest {
    @Test
    fun `catalog is deliberately small and ids match parser constants`() {
        assertEquals(5, ProviderPortfolio.all.size)
        assertEquals(
            setOf("ASURASCANS", "FLAMECOMICS", "TOPMANHUA", "TOONILY", "MANHWA18COM"),
            ProviderPortfolio.all.mapTo(HashSet()) { it.id },
        )
        assertFalse(ProviderPortfolio.isAllowed("RANDOM_SOURCE"))
    }
}
