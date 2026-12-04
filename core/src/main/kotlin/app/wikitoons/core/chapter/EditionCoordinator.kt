package app.wikitoons.core.chapter

import app.wikitoons.core.model.ChapterSelection
import app.wikitoons.core.model.ProviderChapters
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.ProviderGateway
import app.wikitoons.core.provider.ProviderPortfolio
import app.wikitoons.core.resolve.SeriesResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.Instant

data class EditionResult(
    val selection: ChapterSelection?,
    val providerErrors: Map<String, String>,
    val mappingsFound: Int,
)

class EditionCoordinator(
    private val gateways: List<ProviderGateway>,
    private val resolver: SeriesResolver,
    private val chapters: ChapterCoordinator = ChapterCoordinator(),
) {
    suspend fun load(series: Series): EditionResult {
        val cached = loadOnce(series, forceRefresh = false)
        if (cached.selection != null || cached.mappingsFound == 0) return cached
        return loadOnce(series, forceRefresh = true)
    }

    private suspend fun loadOnce(series: Series, forceRefresh: Boolean): EditionResult = coroutineScope {
        val resolution = resolver.resolve(series, forceRefresh)
        val outcomes = resolution.mappings.map { mapping ->
            async {
                val gateway = gateways.firstOrNull { it.providerId == mapping.providerId }
                if (gateway == null) return@async ChapterOutcome()
                try {
                    ChapterOutcome(
                        chapters = ProviderChapters(
                            providerId = mapping.providerId,
                            chapters = gateway.chapters(mapping),
                            checkedAt = Instant.now(),
                        ),
                    )
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    ChapterOutcome(
                        providerId = mapping.providerId,
                        error = error.message?.lineSequence()?.first()?.take(180) ?: "Chapter request failed",
                    )
                }
            }
        }.map { it.await() }

        val errors = resolution.providerErrors + outcomes.mapNotNull { outcome ->
            outcome.providerId?.let { it to outcome.error.orEmpty() }
        }.toMap()
        val preferred = resolution.mappings.maxByOrNull {
            ProviderPortfolio.get(it.providerId)?.priority ?: 0
        }?.providerId
        EditionResult(
            selection = chapters.select(preferred, outcomes.mapNotNull { it.chapters }),
            providerErrors = errors,
            mappingsFound = resolution.mappings.size,
        )
    }

    private data class ChapterOutcome(
        val chapters: ProviderChapters? = null,
        val providerId: String? = null,
        val error: String? = null,
    )
}
