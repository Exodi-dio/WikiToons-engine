package app.wikitoons.core.metadata

import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind

object MetadataMerger {
    fun merge(primary: Series, enrichment: Series): Series {
        val displayTitle = enrichment.title.ifBlank { primary.title }
        return primary.copy(
            title = displayTitle,
            alternativeTitles = (primary.allTitles + enrichment.allTitles) - displayTitle,
            synopsis = enrichment.synopsis?.takeIf { it.isNotBlank() } ?: primary.synopsis,
            coverUrl = if (primary.contentRating == ContentRating.ADULT) {
                enrichment.coverUrl ?: primary.coverUrl
            } else {
                primary.coverUrl ?: enrichment.coverUrl
            },
            coverFallbackUrl = enrichment.coverFallbackUrl ?: primary.coverUrl ?: enrichment.coverUrl,
            kind = primary.kind.takeIf { it != SeriesKind.UNKNOWN } ?: enrichment.kind,
            contentRating = maxOf(primary.contentRating, enrichment.contentRating),
            genres = primary.genres + enrichment.genres,
            authors = primary.authors.ifEmpty { enrichment.authors },
            artists = primary.artists.ifEmpty { enrichment.artists },
            status = primary.status ?: enrichment.status,
            year = primary.year ?: enrichment.year,
            externalIds = primary.externalIds + enrichment.externalIds,
            score = enrichment.score ?: primary.score,
            popularity = maxOf(primary.popularity ?: 0L, enrichment.popularity ?: 0L).takeIf { it > 0L },
            rank = if (primary.contentRating == ContentRating.ADULT) null else enrichment.rank ?: primary.rank,
        )
    }
}
