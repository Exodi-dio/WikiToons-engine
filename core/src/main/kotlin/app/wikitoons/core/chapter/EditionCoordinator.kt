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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

data class EditionResult(
    val selection: ChapterSelection?,
    val providerErrors: Map<String, String>,
    val mappingsFound: Int,
    val coverUrl: String? = null,
)

class EditionCoordinator(
    private val gateways: List<ProviderGateway>,
    private val resolver: SeriesResolver,
    private val chapters: ChapterCoordinator = ChapterCoordinator(),
    private val cache: EditionCache? = null,
) {
    private val locks = ConcurrentHashMap<String, Mutex>()

    suspend fun load(series: Series): EditionResult = locks.getOrPut(series.id) { Mutex() }.withLock {
        cache?.readEdition(series.id, EDITION_CACHE_MS)?.let { return@withLock it }
        val cached = loadOnce(series, forceRefresh = false)
        val result = if (cached.selection != null || cached.mappingsFound == 0) cached
        else loadOnce(series, forceRefresh = true)
        cache?.writeEdition(series.id, result)
        result
    }

    suspend fun artwork(series: Series): String? = locks.getOrPut(series.id) { Mutex() }.withLock {
        val resolution = resolver.resolve(series)
        resolution.mappings.sortedByDescending { ProviderPortfolio.get(it.providerId)?.priority ?: 0 }
            .firstNotNullOfOrNull { it.coverUrl }
    }

    private suspend fun loadOnce(series: Series, forceRefresh: Boolean): EditionResult = coroutineScope {
        val resolution = resolver.resolve(series, forceRefresh)
        val outcomes = resolution.mappings.map { mapping ->
            async {
                val gateway = gateways.firstOrNull { it.providerId == mapping.providerId }
                if (gateway == null) return@async ChapterOutcome()
                try {
                    val chapterList = withTimeoutOrNull(CHAPTER_TIMEOUT_MS) { gateway.chapters(mapping) }
                    if (chapterList == null) {
                        ChapterOutcome(providerId = mapping.providerId, error = "Chapter request timed out")
                    } else {
                        ChapterOutcome(
                            chapters = ProviderChapters(
                                providerId = mapping.providerId,
                                chapters = chapterList,
                                checkedAt = Instant.now(),
                            ),
                        )
                    }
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
        val selection = chapters.select(preferred, outcomes.mapNotNull { it.chapters })
        EditionResult(
            selection = selection,
            providerErrors = errors,
            mappingsFound = resolution.mappings.size,
            coverUrl = resolution.mappings.firstOrNull { it.providerId == selection?.providerId }?.coverUrl,
        )
    }

    private companion object {
        const val EDITION_CACHE_MS = 30 * 60 * 1000L
        const val CHAPTER_TIMEOUT_MS = 8_000L
    }

    private data class ChapterOutcome(
        val chapters: ProviderChapters? = null,
        val providerId: String? = null,
        val error: String? = null,
    )
}
