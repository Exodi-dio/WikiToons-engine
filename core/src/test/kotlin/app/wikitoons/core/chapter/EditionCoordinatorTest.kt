package app.wikitoons.core.chapter

import app.wikitoons.core.model.Chapter
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.ProviderSeries
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.ProviderGateway
import app.wikitoons.core.resolve.SeriesResolver
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class EditionCoordinatorTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `chapter lists load concurrently and preferred source stays stable`() = runTest {
        val first = FakeGateway("ASURASCANS", 12)
        val second = FakeGateway("FLAMECOMICS", 12)
        val resolver = SeriesResolver(listOf(first, second))
        val coordinator = EditionCoordinator(listOf(first, second), resolver)

        val result = coordinator.load(Series(id = "one", title = "Exact Title"))

        assertEquals("ASURASCANS", result.selection?.providerId)
        assertEquals(12, result.selection?.chapters?.size)
        assertTrue(currentTime < 1_000)
    }
}

private class FakeGateway(
    override val providerId: String,
    private val count: Int,
) : ProviderGateway {
    override suspend fun search(title: String, includeAdult: Boolean): List<ProviderSeries> = listOf(
        ProviderSeries(
            providerId = providerId,
            providerSeriesId = "$providerId-one",
            title = "Exact Title",
            url = "https://example.test/$providerId/one",
        ),
    )

    override suspend fun chapters(mapping: ProviderMapping): List<Chapter> {
        delay(500)
        return (1..count).map {
            Chapter(
                id = "$providerId-$it",
                title = "Chapter $it",
                number = BigDecimal(it),
                url = "https://example.test/$providerId/$it",
            )
        }
    }
}
