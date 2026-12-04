package app.wikitoons.core.match

import app.wikitoons.core.model.ExternalId
import app.wikitoons.core.model.ProviderSeries
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind

enum class MatchDecision {
    AUTOMATIC,
    REVIEW,
    REJECT,
}

data class MatchAssessment(
    val candidate: ProviderSeries,
    val confidence: Float,
    val decision: MatchDecision,
)

class SeriesMatcher {
    fun assess(series: Series, candidate: ProviderSeries): MatchAssessment {
        if (hasSharedId(series.externalIds, candidate.externalIds)) {
            return MatchAssessment(candidate, 1f, MatchDecision.AUTOMATIC)
        }

        val exactTitle = series.allTitles.any { canonical ->
            candidate.allTitles.any { TitleNormalizer.normalize(canonical) == TitleNormalizer.normalize(it) }
        }
        val titleSimilarity = series.allTitles.maxOf { canonical ->
            candidate.allTitles.maxOf { TitleNormalizer.similarity(canonical, it) }
        }

        var confidence = when {
            exactTitle -> 0.86f
            titleSimilarity >= 0.94f -> 0.68f
            else -> titleSimilarity * 0.55f
        }
        if (series.year != null && series.year == candidate.year) confidence += 0.08f
        if (sharedAuthor(series.authors, candidate.authors)) confidence += 0.08f
        if (series.kind != SeriesKind.UNKNOWN && series.kind == candidate.kind) confidence += 0.04f

        confidence = confidence.coerceAtMost(0.99f)
        val decision = when {
            confidence >= 0.94f -> MatchDecision.AUTOMATIC
            confidence >= 0.72f -> MatchDecision.REVIEW
            else -> MatchDecision.REJECT
        }
        return MatchAssessment(candidate, confidence, decision)
    }

    private fun hasSharedId(left: Set<ExternalId>, right: Set<ExternalId>): Boolean = left.any { a ->
        right.any { b ->
            a.namespace.equals(b.namespace, ignoreCase = true) && a.value.equals(b.value, ignoreCase = true)
        }
    }

    private fun sharedAuthor(left: Set<String>, right: Set<String>): Boolean {
        val normalized = left.mapTo(HashSet()) { TitleNormalizer.normalize(it) }
        return right.any { TitleNormalizer.normalize(it) in normalized }
    }
}
