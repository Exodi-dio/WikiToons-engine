package app.wikitoons.core.metadata

import app.wikitoons.core.match.TitleNormalizer
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind

object CatalogDeduplicator {
    fun deduplicate(input: List<Series>): List<Series> {
        val output = mutableListOf<Series>()
        input.forEach { candidate ->
            val index = output.indexOfFirst { sameWork(it, candidate) }
            if (index < 0) output += candidate else output[index] = merge(output[index], candidate)
        }
        return output
    }

    private fun sameWork(left: Series, right: Series): Boolean {
        val sharedId = left.externalIds.any { a ->
            right.externalIds.any { b ->
                a.namespace.equals(b.namespace, true) && a.value.equals(b.value, true)
            }
        }
        if (sharedId) return true

        val leftTitles = left.allTitles.mapTo(HashSet()) { TitleNormalizer.normalize(it) }
        val sameTitle = right.allTitles.any { TitleNormalizer.normalize(it) in leftTitles }
        val compatibleKind = left.kind == right.kind || left.kind == SeriesKind.UNKNOWN || right.kind == SeriesKind.UNKNOWN
        val compatibleYear = left.year == null || right.year == null || left.year == right.year
        return sameTitle && compatibleKind && compatibleYear
    }

    private fun merge(primary: Series, duplicate: Series): Series = primary.copy(
        alternativeTitles = (primary.allTitles + duplicate.allTitles) - primary.title,
        synopsis = primary.synopsis ?: duplicate.synopsis,
        coverUrl = primary.coverUrl ?: duplicate.coverUrl,
        kind = primary.kind.takeIf { it != SeriesKind.UNKNOWN } ?: duplicate.kind,
        contentRating = maxOf(primary.contentRating, duplicate.contentRating),
        genres = primary.genres + duplicate.genres,
        authors = primary.authors + duplicate.authors,
        year = primary.year ?: duplicate.year,
        externalIds = primary.externalIds + duplicate.externalIds,
        score = primary.score ?: duplicate.score,
        popularity = maxOf(primary.popularity ?: 0, duplicate.popularity ?: 0).takeIf { it > 0 },
        rank = listOfNotNull(primary.rank, duplicate.rank).minOrNull(),
    )
}
