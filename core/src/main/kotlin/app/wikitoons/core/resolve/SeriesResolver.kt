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

data class ResolutionResult(
    val mappings: List<ProviderMapping>,
    val review: List<MatchAssessment>,
    val failedProviders: Set<String>,
)

class SeriesResolver(
    gateways: List<ProviderGateway>,
    private val matcher: SeriesMatcher = SeriesMatcher(),
) {
    private val gateways = gateways.filter { ProviderPortfolio.isAllowed(it.providerId) }

    suspend fun resolve(series: Series): ResolutionResult = coroutineScope {
        val results = gateways.map { gateway ->
            async {
                try {
                    gateway.search(series.title).map { matcher.assess(series, it) } to null
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    emptyList<MatchAssessment>() to gateway.providerId
                }
            }
        }.map { it.await() }

        val assessments = results.flatMap { it.first }
        val failures = results.mapNotNullTo(HashSet()) { it.second }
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
                    confidence = best.confidence,
                    status = MappingStatus.AUTOMATIC,
                )
            }
        ResolutionResult(
            mappings = automatic,
            review = assessments.filter { it.decision == MatchDecision.REVIEW },
            failedProviders = failures,
        )
    }
}
