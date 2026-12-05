package app.wikitoons.core.resolve

import app.wikitoons.core.match.MatchAssessment
import app.wikitoons.core.match.MatchDecision
import app.wikitoons.core.match.SeriesMatcher
import app.wikitoons.core.model.MappingStatus
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.ProviderGateway
import app.wikitoons.core.provider.ProviderPortfolio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

data class ResolutionResult(
    val mappings: List<ProviderMapping>,
    val review: List<MatchAssessment>,
    val failedProviders: Set<String>,
    val providerErrors: Map<String, String> = emptyMap(),
)

private data class SearchOutcome(
    val assessments: List<MatchAssessment>,
    val providerId: String? = null,
    val error: String? = null,
)

class SeriesResolver(
    gateways: List<ProviderGateway>,
    private val matcher: SeriesMatcher = SeriesMatcher(),
    private val cache: MappingCache? = null,
) {
    private val gateways = gateways.filter { ProviderPortfolio.isAllowed(it.providerId) }

    suspend fun resolve(series: Series, forceRefresh: Boolean = false): ResolutionResult = coroutineScope {
        if (!forceRefresh) {
            cache?.read(series.id, MAPPING_CACHE_MS)?.takeIf { it.isNotEmpty() }?.let { cached ->
                return@coroutineScope ResolutionResult(cached, emptyList(), emptySet())
            }
        }
        val results = gateways.map { gateway ->
            async {
                try {
                    val matches = withTimeoutOrNull(PROVIDER_SEARCH_TIMEOUT_MS) { gateway.search(series.title) }
                        ?: throw IOException("Provider search timed out")
                    SearchOutcome(matches.map { matcher.assess(series, it) })
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    SearchOutcome(
                        assessments = emptyList(),
                        providerId = gateway.providerId,
                        error = error.message?.lineSequence()?.first()?.take(180) ?: error.javaClass.simpleName,
                    )
                }
            }
        }.map { it.await() }

        val assessments = results.flatMap { it.assessments }
        val failures = results.filter { it.providerId != null }
            .associate { it.providerId!! to it.error.orEmpty() }
        val automatic = assessments.filter { it.decision == MatchDecision.AUTOMATIC }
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
        if (automatic.isNotEmpty()) cache?.write(series.id, automatic)
        ResolutionResult(
            mappings = automatic,
            review = assessments.filter { it.decision == MatchDecision.REVIEW },
            failedProviders = failures.keys,
            providerErrors = failures,
        )
    }

    private companion object {
        const val MAPPING_CACHE_MS = 7 * 24 * 60 * 60 * 1000L
        const val PROVIDER_SEARCH_TIMEOUT_MS = 6_000L
    }
}
