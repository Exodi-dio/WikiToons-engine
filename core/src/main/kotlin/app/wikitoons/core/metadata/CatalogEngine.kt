package app.wikitoons.core.metadata

import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.DiscoveryProvider
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

class CatalogEngine(
    private val mangaDex: MetadataProvider,
    private val aniList: MetadataProvider,
    private val cache: CatalogCache? = null,
) {
    private val enrichmentCache = ConcurrentHashMap<String, Series>()
    private val aniListCache = ConcurrentHashMap<String, Series>()

    suspend fun popular(includeAdult: Boolean): List<Series> {
        cache?.popular(POPULAR_CACHE_MS)?.takeIf { it.isNotEmpty() }?.let { return it }
        val results = CatalogDeduplicator.deduplicate((mangaDex as? DiscoveryProvider)?.popular(includeAdult).orEmpty())
            .mapIndexed { index, series -> series.copy(rank = index + 1) }
        cache?.savePopular(results)
        return results
    }

    fun deduplicate(series: List<Series>): List<Series> = CatalogDeduplicator.deduplicate(series)

    suspend fun search(query: String, includeAdult: Boolean): List<Series> {
        val cacheKey = query.trim().lowercase()
        cache?.search(cacheKey, SEARCH_CACHE_MS)?.takeIf { it.isNotEmpty() }?.let { return it }
        val primary = mangaDex.search(query, includeAdult)
        val results = if (primary.isNotEmpty()) CatalogDeduplicator.deduplicate(primary)
        else CatalogDeduplicator.deduplicate(aniList.search(query, includeAdult))
        cache?.saveSearch(cacheKey, results)
        return results
    }

    suspend fun enrich(series: Series): Series {
        enrichmentCache[series.id]?.let { return it }
        cache?.enrichment(series.id, ENRICHMENT_CACHE_MS)?.let {
            enrichmentCache[series.id] = it
            return it
        }
        val anilistId = series.externalId("anilist") ?: return series
        val enrichment = aniListCache[anilistId] ?: try {
            aniList.find("anilist", anilistId)?.also { aniListCache[anilistId] = it }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        val result = if (enrichment == null) series else MetadataMerger.merge(series, enrichment)
        enrichmentCache[series.id] = result
        cache?.saveEnrichment(series.id, result)
        return result
    }

    private companion object {
        const val POPULAR_CACHE_MS = 6 * 60 * 60 * 1000L
        const val SEARCH_CACHE_MS = 30 * 60 * 1000L
        const val ENRICHMENT_CACHE_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
