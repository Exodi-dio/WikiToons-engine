package app.wikitoons.core.metadata

import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind

object MetadataMerger {
    fun merge(primary: Series, enrichment: Series): Series = primary.copy(
        title = primary.title.ifBlank { enrichment.title },
        alternativeTitles = primary.alternativeTitles + enrichment.allTitles - primary.title,
        synopsis = primary.synopsis?.takeIf { it.isNotBlank() } ?: enrichment.synopsis,
        coverUrl = primary.coverUrl ?: enrichment.coverUrl,
        kind = primary.kind.takeIf { it != SeriesKind.UNKNOWN } ?: enrichment.kind,
        contentRating = maxOf(primary.contentRating, enrichment.contentRating),
        genres = primary.genres + enrichment.genres,
        authors = primary.authors.ifEmpty { enrichment.authors },
        year = primary.year ?: enrichment.year,
        externalIds = primary.externalIds + enrichment.externalIds,
        score = enrichment.score ?: primary.score,
        popularity = maxOf(primary.popularity ?: 0L, enrichment.popularity ?: 0L).takeIf { it > 0L },
    )
}
