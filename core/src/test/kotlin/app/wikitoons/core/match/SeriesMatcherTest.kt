package app.wikitoons.core.match

import app.wikitoons.core.model.ExternalId
import app.wikitoons.core.model.ProviderSeries
import app.wikitoons.core.model.Series
import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesMatcherTest {
    private val matcher = SeriesMatcher()
    private val series = Series(
        id = "mangadex:one",
        title = "A Returning Mage",
        year = 2022,
        authors = setOf("Author Name"),
        externalIds = setOf(ExternalId("anilist", "123")),
    )

    @Test
    fun `external id is enough for an automatic match`() {
        val candidate = candidate(title = "Completely different site title")
            .copy(externalIds = setOf(ExternalId("ANILIST", "123")))
        assertEquals(MatchDecision.AUTOMATIC, matcher.assess(series, candidate).decision)
    }

    @Test
    fun `exact title and year can match automatically`() {
        val candidate = candidate(year = 2022)
        assertEquals(MatchDecision.AUTOMATIC, matcher.assess(series, candidate).decision)
    }

    @Test
    fun `exact title can match automatically`() {
        assertEquals(MatchDecision.AUTOMATIC, matcher.assess(series, candidate()).decision)
    }

    @Test
    fun `exact title with a conflicting year waits for review`() {
        assertEquals(MatchDecision.REVIEW, matcher.assess(series, candidate(year = 1998)).decision)
    }

    @Test
    fun `similar subtitles do not become silent matches`() {
        val candidate = candidate(title = "A Returning Mage Side Stories")
        assertEquals(MatchDecision.REJECT, matcher.assess(series, candidate).decision)
    }

    private fun candidate(
        title: String = "A Returning Mage",
        year: Int? = null,
    ) = ProviderSeries(
        providerId = "ASURASCANS",
        providerSeriesId = "series-1",
        title = title,
        year = year,
        url = "https://example.test/series-1",
    )
}
