package app.wikitoons.core.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleNormalizerTest {
    @Test
    fun `normalizes punctuation accents and spacing`() {
        assertEquals("the great mage returns after 4000 years", TitleNormalizer.normalize("  The Great Mage Returns After 4000 Years! "))
        assertEquals("cafe moka", TitleNormalizer.normalize("Café   Moka"))
        assertEquals("love and rockets", TitleNormalizer.normalize("Love & Rockets"))
    }

    @Test
    fun `similarity rewards small title differences`() {
        assertTrue(TitleNormalizer.similarity("Solo Leveling", "Solo-Leveling!") == 1f)
        assertTrue(TitleNormalizer.similarity("Omniscient Reader", "Omniscient Readers Viewpoint") > 0.6f)
    }
}
