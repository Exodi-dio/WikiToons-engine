package app.wikitoons.core.metadata

import app.wikitoons.core.match.TitleNormalizer
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind

object CatalogDeduplicator {
    fun deduplicate(input: List<Series>): List<Series> {
        val output = mutableListOf<Entry>()
        input.forEach { candidate ->
            val titles = candidate.allTitles.mapTo(HashSet(), TitleNormalizer::normalize)
            val index = output.indexOfFirst { sameWork(it, candidate, titles) }
            if (index < 0) {
                output += Entry(candidate, titles)
            } else {
                val existing = output[index]
                output[index] = Entry(merge(existing.series, candidate), existing.titles + titles)
            }
        }
        return output.map { it.series }
    }

    private fun sameWork(existing: Entry, candidate: Series, candidateTitles: Set<String>): Boolean {
        val sharedId = existing.series.externalIds.any { a ->
            candidate.externalIds.any { b ->
                a.namespace.equals(b.namespace, true) && a.value.equals(b.value, true)
            }
        }
        if (sharedId) return true

        val sameTitle = existing.titles.any { it in candidateTitles }
        val left = existing.series
        val compatibleKind = left.kind == candidate.kind || left.kind == SeriesKind.UNKNOWN || candidate.kind == SeriesKind.UNKNOWN
        val compatibleYear = left.year == null || candidate.year == null || left.year == candidate.year
        return sameTitle && compatibleKind && compatibleYear
    }

    private fun merge(primary: Series, duplicate: Series): Series = primary.copy(
        alternativeTitles = (primary.allTitles + duplicate.allTitles) - primary.title,
        synopsis = primary.synopsis ?: duplicate.synopsis,
        coverUrl = primary.coverUrl ?: duplicate.coverUrl,
        coverFallbackUrl = primary.coverFallbackUrl ?: duplicate.coverFallbackUrl,
        coverLocked = primary.coverLocked || duplicate.coverLocked,
        kind = primary.kind.takeIf { it != SeriesKind.UNKNOWN } ?: duplicate.kind,
        contentRating = maxOf(primary.contentRating, duplicate.contentRating),
        genres = primary.genres + duplicate.genres,
        authors = primary.authors + duplicate.authors,
        artists = primary.artists + duplicate.artists,
        status = primary.status ?: duplicate.status,
        year = primary.year ?: duplicate.year,
        externalIds = primary.externalIds + duplicate.externalIds,
        score = primary.score ?: duplicate.score,
        popularity = maxOf(primary.popularity ?: 0, duplicate.popularity ?: 0).takeIf { it > 0 },
        rank = listOfNotNull(primary.rank, duplicate.rank).minOrNull(),
    )

    private data class Entry(val series: Series, val titles: Set<String>)
}
