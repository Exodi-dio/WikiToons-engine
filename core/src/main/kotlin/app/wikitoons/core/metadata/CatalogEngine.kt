package app.wikitoons.core.metadata

import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.DiscoveryProvider
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

class CatalogEngine(
    private val mangaDex: MetadataProvider,
    private val aniList: MetadataProvider,
) {
    private val enrichmentCache = ConcurrentHashMap<String, Series>()

    suspend fun popular(includeAdult: Boolean): List<Series> {
        return (mangaDex as? DiscoveryProvider)?.popular(includeAdult).orEmpty()
    }

    suspend fun search(query: String, includeAdult: Boolean): List<Series> {
        val primary = mangaDex.search(query, includeAdult)
        if (primary.isNotEmpty()) return primary.distinctBy { it.id }
        return aniList.search(query, includeAdult).distinctBy { it.id }
    }

    suspend fun enrich(series: Series): Series {
        enrichmentCache[series.id]?.let { return it }
        val anilistId = series.externalId("anilist") ?: return series
        val enrichment = try {
            aniList.find("anilist", anilistId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        val result = if (enrichment == null) series else MetadataMerger.merge(series, enrichment)
        enrichmentCache[series.id] = result
        return result
    }
}
