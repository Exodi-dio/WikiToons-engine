package app.wikitoons.core.metadata

import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.ExternalId
import app.wikitoons.core.model.MetadataSource
import app.wikitoons.core.model.Score
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataMergerTest {
    @Test
    fun `keeps primary identity and enriches fields without averaging ratings`() {
        val mangaDex = Series(
            id = "mangadex:abc",
            title = "Canonical title",
            coverUrl = "cover.jpg",
            kind = SeriesKind.MANHWA,
            externalIds = setOf(ExternalId("mangadex", "abc"), ExternalId("anilist", "42")),
        )
        val aniList = Series(
            id = "anilist:42",
            title = "Canonical title",
            alternativeTitles = setOf("Native title"),
            synopsis = "Synopsis",
            contentRating = ContentRating.ADULT,
            externalIds = setOf(ExternalId("anilist", "42")),
            score = Score(MetadataSource.ANILIST, 84f, 100),
        )
        val merged = MetadataMerger.merge(mangaDex, aniList)
        assertEquals("mangadex:abc", merged.id)
        assertEquals("cover.jpg", merged.coverUrl)
        assertEquals("Synopsis", merged.synopsis)
        assertEquals(ContentRating.ADULT, merged.contentRating)
        assertEquals(84f, merged.score?.value)
        assertTrue("Native title" in merged.alternativeTitles)
        assertEquals(2, merged.externalIds.size)
    }
}
