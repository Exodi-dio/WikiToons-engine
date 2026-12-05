package app.wikitoons.core.resolve

import app.wikitoons.core.model.Chapter
import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.ExternalId
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.ProviderSeries
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.ProviderGateway
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesResolverTest {
    @Test
    fun `only allowlisted providers contribute mappings`() = runTest {
        val series = Series(id = "one", title = "Title", externalIds = setOf(ExternalId("anilist", "1")))
        val allowed = FakeGateway("ASURASCANS", candidate("ASURASCANS"))
        val ignored = FakeGateway("UNKNOWN", candidate("UNKNOWN"))
        val result = SeriesResolver(listOf(allowed, ignored)).resolve(series)
        assertEquals(listOf("ASURASCANS"), result.mappings.map { it.providerId })
    }

    @Test
    fun `provider failure is isolated and reported`() = runTest {
        val result = SeriesResolver(listOf(FakeGateway("TOONILY", failure = true))).resolve(Series(id = "one", title = "Title"))
        assertTrue(result.mappings.isEmpty())
        assertEquals(setOf("TOONILY"), result.failedProviders)
    }

    @Test
    fun `adult flag reaches the provider gateway`() = runTest {
        val gateway = FakeGateway("TOONILY", candidate("TOONILY"))
        val series = Series(
            id = "adult-one",
            title = "Title",
            contentRating = ContentRating.ADULT,
            externalIds = setOf(ExternalId("anilist", "1")),
        )
        SeriesResolver(listOf(gateway)).resolve(series)
        org.junit.Assert.assertEquals(true, gateway.includeAdult)
    }

    private fun candidate(provider: String) = ProviderSeries(
        providerId = provider,
        providerSeriesId = "provider-one",
        title = "Site title",
        url = "https://example.test/one",
        externalIds = setOf(ExternalId("anilist", "1")),
    )
}

private class FakeGateway(
    override val providerId: String,
    private val result: ProviderSeries? = null,
    private val failure: Boolean = false,
) : ProviderGateway {
    var includeAdult: Boolean? = null

    override suspend fun search(title: String, includeAdult: Boolean): List<ProviderSeries> {
        this.includeAdult = includeAdult
        if (failure) error("offline")
        return listOfNotNull(result)
    }

    override suspend fun chapters(mapping: ProviderMapping): List<Chapter> = emptyList()
}
