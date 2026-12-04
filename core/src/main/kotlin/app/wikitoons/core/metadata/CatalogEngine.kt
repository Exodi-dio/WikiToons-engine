package app.wikitoons.core.metadata

import app.wikitoons.core.model.Series
import kotlinx.coroutines.CancellationException

class CatalogEngine(
    private val mangaDex: MetadataProvider,
    private val aniList: MetadataProvider,
) {
    suspend fun search(query: String, includeAdult: Boolean): List<Series> {
        val primary = mangaDex.search(query, includeAdult)
        if (primary.isNotEmpty()) return primary.distinctBy { it.id }
        return aniList.search(query, includeAdult).distinctBy { it.id }
    }

    suspend fun enrich(series: Series): Series {
        val anilistId = series.externalId("anilist") ?: return series
        val enrichment = try {
            aniList.find("anilist", anilistId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        return if (enrichment == null) series else MetadataMerger.merge(series, enrichment)
    }
}
