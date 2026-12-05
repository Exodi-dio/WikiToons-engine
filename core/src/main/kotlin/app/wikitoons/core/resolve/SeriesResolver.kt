package app.wikitoons.core.resolve

import app.wikitoons.core.match.MatchAssessment
import app.wikitoons.core.match.MatchDecision
import app.wikitoons.core.match.SeriesMatcher
import app.wikitoons.core.match.TitleNormalizer
import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.MappingStatus
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.ProviderGateway
import app.wikitoons.core.provider.ProviderPortfolio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

data class ResolutionResult(
    val mappings: List<ProviderMapping>,
    val review: List<MatchAssessment>,
    val failedProviders: Set<String>,
    val providerErrors: Map<String, String> = emptyMap(),
)

class SeriesResolver(
    gateways: List<ProviderGateway>,
    private val matcher: SeriesMatcher = SeriesMatcher(),
    private val cache: MappingCache? = null,
) {
    private val gateways = gateways.filter { ProviderPortfolio.isAllowed(it.providerId) }
    private val cacheMutex = Mutex()

    suspend fun cachedMappings(series: Series): List<ProviderMapping> =
        cache?.read(series.id, MAPPING_CACHE_MS).orEmpty()

    suspend fun resolve(series: Series, forceRefresh: Boolean = false): ResolutionResult = coroutineScope {
        if (!forceRefresh) {
            cachedMappings(series).takeIf { it.isNotEmpty() }?.let { cached ->
                return@coroutineScope ResolutionResult(cached, emptyList(), emptySet())
            }
        }
        val results = gateways.map { gateway -> async { resolveWith(series, gateway, forceRefresh) } }
            .map { it.await() }
        ResolutionResult(
            mappings = results.flatMap { it.mappings }.distinctBy { it.providerId },
            review = results.flatMap { it.review },
            failedProviders = results.flatMap { it.failedProviders }.toSet(),
            providerErrors = results.flatMap { it.providerErrors.entries }.associate { it.key to it.value },
        )
    }

    suspend fun resolveWith(
        series: Series,
        gateway: ProviderGateway,
        forceRefresh: Boolean = false,
    ): ResolutionResult {
        if (!ProviderPortfolio.isAllowed(gateway.providerId)) return ResolutionResult(emptyList(), emptyList(), emptySet())
        if (!forceRefresh) {
            val cached = cachedMappings(series).filter { it.providerId == gateway.providerId }
            if (cached.isNotEmpty()) return ResolutionResult(cached, emptyList(), emptySet())
        }

        val assessments = mutableListOf<MatchAssessment>()
        val queries = (listOf(series.title) + series.alternativeTitles.filter { it.contains(Regex("[A-Za-z]")) })
            .distinctBy { TitleNormalizer.normalize(it) }
            .take(2)
        try {
            for (query in queries) {
                val matches = withTimeoutOrNull(PROVIDER_SEARCH_TIMEOUT_MS) {
                    gateway.search(query, includeAdult = series.contentRating == ContentRating.ADULT)
                }
                    ?: throw IOException("Provider search timed out")
                assessments += matches.map { matcher.assess(series, it) }
                if (assessments.any { it.decision == MatchDecision.AUTOMATIC }) break
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return ResolutionResult(
                mappings = emptyList(),
                review = assessments.filter { it.decision == MatchDecision.REVIEW },
                failedProviders = setOf(gateway.providerId),
                providerErrors = mapOf(
                    gateway.providerId to (error.message?.lineSequence()?.first()?.take(180) ?: error.javaClass.simpleName),
                ),
            )
        }

        val automatic = automaticMappings(series, assessments)
        if (automatic.isNotEmpty()) {
            cacheMutex.withLock {
                val existing = cachedMappings(series).filterNot { it.providerId == gateway.providerId }
                cache?.write(series.id, existing + automatic)
            }
        }
        return ResolutionResult(
            mappings = automatic,
            review = assessments.filter { it.decision == MatchDecision.REVIEW },
            failedProviders = emptySet(),
        )
    }

    private fun automaticMappings(series: Series, assessments: List<MatchAssessment>): List<ProviderMapping> {
        return assessments.filter { it.decision == MatchDecision.AUTOMATIC }
            .groupBy { it.candidate.providerId }
            .mapNotNull { (providerId, matches) ->
                val best = matches.maxBy { it.confidence }
                if (matches.count { it.confidence == best.confidence } > 1) return@mapNotNull null
                ProviderMapping(
                    seriesId = series.id,
                    providerId = providerId,
                    providerSeriesId = best.candidate.providerSeriesId,
                    providerPath = best.candidate.path,
                    publicUrl = best.candidate.url,
                    coverUrl = best.candidate.coverUrl,
                    confidence = best.confidence,
                    status = MappingStatus.AUTOMATIC,
                )
            }
    }

    private companion object {
        const val MAPPING_CACHE_MS = 7 * 24 * 60 * 60 * 1000L
        const val PROVIDER_SEARCH_TIMEOUT_MS = 12_000L
    }
}
