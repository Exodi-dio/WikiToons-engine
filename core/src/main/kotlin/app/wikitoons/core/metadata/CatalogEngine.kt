package app.wikitoons.core.metadata

import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.DiscoveryProvider
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

class CatalogEngine(
    private val mangaDex: MetadataProvider,
    private val mangaBaka: MetadataProvider,
    private val aniList: MetadataProvider,
    private val cache: CatalogCache? = null,
) {
    private val enrichmentCache = ConcurrentHashMap<String, Series>()
    private val metadataCache = ConcurrentHashMap<String, Series>()

    suspend fun popular(includeAdult: Boolean): List<Series> {
        cache?.popular(includeAdult, POPULAR_CACHE_MS)?.takeIf { it.isNotEmpty() }?.let { cached ->
            return withLockedCovers(cached)
        }
        val results = CatalogDeduplicator.deduplicate((mangaDex as? DiscoveryProvider)?.popular(includeAdult).orEmpty())
            .mapIndexed { index, series -> series.copy(rank = index + 1) }
        cache?.savePopular(includeAdult, results)
        return withLockedCovers(results)
    }

    fun deduplicate(series: List<Series>): List<Series> = CatalogDeduplicator.deduplicate(series)

    suspend fun search(query: String, includeAdult: Boolean, adultOnly: Boolean = false): List<Series> {
        val cacheKey = "$adultOnly:${query.trim().lowercase()}"
        cache?.search(cacheKey, SEARCH_CACHE_MS)?.takeIf { it.isNotEmpty() }?.let { cached ->
            return withLockedCovers(cached)
        }
        val primary = mangaDex.search(query, includeAdult)
        val secondary = if (primary.isEmpty()) mangaBaka.search(query, includeAdult) else emptyList()
        val fallback = if (primary.isEmpty() && secondary.isEmpty()) aniList.search(query, includeAdult) else emptyList()
        val results = CatalogDeduplicator.deduplicate(primary + secondary + fallback)
            .filter { !adultOnly || it.contentRating == app.wikitoons.core.model.ContentRating.ADULT }
        cache?.saveSearch(cacheKey, results)
        return withLockedCovers(results)
    }

    suspend fun lockCover(series: Series, coverUrl: String): Series {
        if (series.coverLocked) return series
        cache?.saveCover(series.id, coverUrl)
        return series.copy(coverUrl = coverUrl, coverLocked = true).also { enrichmentCache[series.id] = it }
    }

    private suspend fun withLockedCovers(series: List<Series>): List<Series> {
        return series
    }

    suspend fun enrich(series: Series): Series {
        enrichmentCache[series.id]?.let { return it }
        cache?.enrichment("baka-v1:${series.id}", ENRICHMENT_CACHE_MS)?.let {
            val locked = withLockedCovers(listOf(it)).first()
            enrichmentCache[series.id] = locked
            return locked
        }
        val anilistId = series.externalId("anilist")
        val malId = series.externalId("myanimelist")
        val namespace = when {
            anilistId != null -> "anilist"
            malId != null -> "myanimelist"
            else -> return withLockedCovers(listOf(series)).first()
        }
        val externalId = anilistId ?: malId!!
        val metadataKey = "$namespace:$externalId"
        val enrichment = metadataCache[metadataKey] ?: try {
            val baka = mangaBaka.find(namespace, externalId)
            val result = baka ?: if (anilistId != null) aniList.find("anilist", anilistId) else null
            result?.also { metadataCache[metadataKey] = it }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        val result = if (enrichment == null) series else MetadataMerger.merge(series, enrichment)
        val locked = withLockedCovers(listOf(result)).first()
        enrichmentCache[series.id] = locked
        cache?.saveEnrichment("baka-v1:${series.id}", locked)
        return locked
    }

    private companion object {
        const val POPULAR_CACHE_MS = 6 * 60 * 60 * 1000L
        const val SEARCH_CACHE_MS = 30 * 60 * 1000L
        const val ENRICHMENT_CACHE_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
