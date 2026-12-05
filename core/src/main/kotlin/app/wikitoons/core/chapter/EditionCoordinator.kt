package app.wikitoons.core.chapter

import app.wikitoons.core.model.ChapterSelection
import app.wikitoons.core.model.ProviderChapters
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.ProviderGateway
import app.wikitoons.core.provider.ProviderPortfolio
import app.wikitoons.core.resolve.ResolutionResult
import app.wikitoons.core.resolve.SeriesResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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

        val cachedMappings = resolver.cachedMappings(series)
        if (cachedMappings.isNotEmpty()) {
            val cached = loadFromMappings(series, cachedMappings)
            if (cached.selection != null) {
                cache?.writeEdition(series.id, cached)
                return@withLock cached
            }
        }

        val result = loadStreaming(series, forceRefresh = cachedMappings.isNotEmpty())
        if (result.selection != null || (result.mappingsFound == 0 && result.providerErrors.isEmpty())) {
            cache?.writeEdition(series.id, result)
        }
        result
    }

    suspend fun artwork(series: Series): String? = locks.getOrPut(series.id) { Mutex() }.withLock {
        val resolution = resolver.resolve(series)
        resolution.mappings.sortedByDescending { ProviderPortfolio.get(it.providerId)?.priority ?: 0 }
            .firstNotNullOfOrNull { it.coverUrl }
    }

    private suspend fun loadStreaming(series: Series, forceRefresh: Boolean): EditionResult = coroutineScope {
        val channel = Channel<StreamOutcome>(Channel.UNLIMITED)
        val jobs = gateways.map { gateway ->
            launch {
                val resolution = resolver.resolveWith(series, gateway, forceRefresh)
                val chapters = resolution.mappings.map { mapping -> async { loadChapters(gateway, mapping) } }
                    .map { it.await() }
                channel.send(StreamOutcome(resolution, chapters))
            }
        }
        val outcomes = mutableListOf<StreamOutcome>()
        var foundReadableEdition = false
        try {
            while (outcomes.size < jobs.size) {
                val next = if (foundReadableEdition) {
                    withTimeoutOrNull(FIRST_SUCCESS_GRACE_MS) { channel.receive() }
                } else {
                    channel.receive()
                } ?: break
                outcomes += next
                if (buildResult(outcomes).selection != null) foundReadableEdition = true
            }
        } finally {
            jobs.forEach { it.cancel() }
        }
        buildResult(outcomes)
    }

    private suspend fun loadFromMappings(series: Series, mappings: List<ProviderMapping>): EditionResult = coroutineScope {
        val outcomes = mappings.map { mapping ->
            async {
                val gateway = gateways.firstOrNull { it.providerId == mapping.providerId }
                    ?: return@async ChapterOutcome(providerId = mapping.providerId, error = "Provider is unavailable")
                loadChapters(gateway, mapping)
            }
        }.map { it.await() }
        buildResult(
            listOf(
                StreamOutcome(
                    resolution = ResolutionResult(mappings, emptyList(), emptySet()),
                    chapters = outcomes,
                ),
            ),
        )
    }

    private suspend fun loadChapters(gateway: ProviderGateway, mapping: ProviderMapping): ChapterOutcome {
        return try {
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

    private fun buildResult(outcomes: List<StreamOutcome>): EditionResult {
        val mappings = outcomes.flatMap { it.resolution.mappings }
        val chapterOutcomes = outcomes.flatMap { it.chapters }
        val errors = outcomes.flatMap { it.resolution.providerErrors.entries }.associate { it.key to it.value } +
            chapterOutcomes.mapNotNull { outcome -> outcome.providerId?.let { it to outcome.error.orEmpty() } }.toMap()
        val preferred = mappings.maxByOrNull { ProviderPortfolio.get(it.providerId)?.priority ?: 0 }?.providerId
        val selection = chapters.select(preferred, chapterOutcomes.mapNotNull { it.chapters })
        return EditionResult(
            selection = selection,
            providerErrors = errors,
            mappingsFound = mappings.size,
            coverUrl = mappings.firstOrNull { it.providerId == selection?.providerId }?.coverUrl,
        )
    }

    private data class StreamOutcome(
        val resolution: ResolutionResult,
        val chapters: List<ChapterOutcome>,
    )

    private data class ChapterOutcome(
        val chapters: ProviderChapters? = null,
        val providerId: String? = null,
        val error: String? = null,
    )

    private companion object {
        const val EDITION_CACHE_MS = 30 * 60 * 1000L
        const val CHAPTER_TIMEOUT_MS = 20_000L
        const val FIRST_SUCCESS_GRACE_MS = 300L
    }
}
