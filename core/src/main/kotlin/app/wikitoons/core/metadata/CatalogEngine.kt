package app.wikitoons.core.metadata

import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.DiscoveryProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.ConcurrentHashMap

class CatalogEngine(
    private val mangaDex: MetadataProvider,
    private val mangaBaka: MetadataProvider,
    private val mangaUpdates: MetadataProvider,
    private val aniList: MetadataProvider,
    private val cache: CatalogCache? = null,
) {
    private val enrichmentCache = ConcurrentHashMap<String, Series>()
    private val metadataCache = ConcurrentHashMap<String, Series>()

    suspend fun popular(includeAdult: Boolean): List<Series> {
        cache?.popular(includeAdult, POPULAR_CACHE_MS)?.takeIf { it.isNotEmpty() }?.let { cached ->
            return cached
        }
        val results = CatalogDeduplicator.deduplicate((mangaDex as? DiscoveryProvider)?.popular(includeAdult).orEmpty())
            .mapIndexed { index, series -> series.copy(rank = index + 1) }
        cache?.savePopular(includeAdult, results)
        return results
    }

    fun deduplicate(series: List<Series>): List<Series> = CatalogDeduplicator.deduplicate(series)

    suspend fun search(query: String, includeAdult: Boolean, adultOnly: Boolean = false): List<Series> {
        val cacheKey = "$adultOnly:${query.trim().lowercase()}"
        cache?.search(cacheKey, SEARCH_CACHE_MS)?.takeIf { it.isNotEmpty() }?.let { cached ->
            return cached
        }
        val (primary, secondary, adultResults) = if (adultOnly) {
            coroutineScope {
                val dex = async { safeSearch(mangaDex, query, includeAdult = true) }
                val baka = async { safeSearch(mangaBaka, query, includeAdult = true) }
                val updates = async { safeSearch(mangaUpdates, query, includeAdult = true) }
                Triple(dex.await(), baka.await(), updates.await())
            }
        } else {
            val dex = mangaDex.search(query, includeAdult = false)
            val baka = if (dex.isEmpty()) mangaBaka.search(query, includeAdult = false) else emptyList()
            Triple(dex, baka, emptyList())
        }
        val fallback = if (primary.isEmpty() && secondary.isEmpty() && adultResults.isEmpty()) {
            aniList.search(query, includeAdult)
        } else {
            emptyList()
        }
        val results = CatalogDeduplicator.deduplicate(primary + secondary + adultResults + fallback)
            .filter { !adultOnly || it.contentRating == app.wikitoons.core.model.ContentRating.ADULT }
        cache?.saveSearch(cacheKey, results)
        return results
    }

    suspend fun enrich(series: Series): Series {
        enrichmentCache[series.id]?.let { return it }
        cache?.enrichment(enrichmentKey(series), ENRICHMENT_CACHE_MS)?.let {
            enrichmentCache[series.id] = it
            return it
        }
        val anilistId = series.externalId("anilist")
        val malId = series.externalId("myanimelist")
        val namespace = when {
            anilistId != null -> "anilist"
            malId != null -> "myanimelist"
            else -> null
        }
        val externalId = anilistId ?: malId
        val metadataKey = (if (series.contentRating == ContentRating.ADULT) "adult:" else "") +
            (namespace?.let { "$it:$externalId" } ?: "title:${series.title}")
        val enrichment = metadataCache[metadataKey] ?: try {
            val external = if (namespace != null && externalId != null) {
                coroutineScope {
                    val adult = if (series.contentRating == ContentRating.ADULT) {
                        series.externalId("mangaupdates")?.let { id -> async { findAdultExternal(id) } }
                    } else {
                        null
                    }
                    val regular = async { findExternal(namespace, externalId, anilistId) }
                    adult?.await() ?: regular.await()
                }
            } else {
                null
            }
            val result = external ?: findByTitle(series)
            result?.also { metadataCache[metadataKey] = it }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        val result = if (enrichment == null) series else MetadataMerger.merge(series, enrichment)
        enrichmentCache[series.id] = result
        cache?.saveEnrichment(enrichmentKey(series), result)
        return result
    }

    private suspend fun safeSearch(provider: MetadataProvider, query: String, includeAdult: Boolean): List<Series> {
        return try {
            provider.search(query, includeAdult)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun findAdultExternal(externalId: String): Series? {
        return try {
            mangaUpdates.find("mangaupdates", externalId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }

    private fun enrichmentKey(series: Series): String =
        (if (series.contentRating == ContentRating.ADULT) "adult-v3:" else "baka-v1:") + series.id

    private suspend fun findExternal(namespace: String, externalId: String, anilistId: String?): Series? {
        try {
            mangaBaka.find(namespace, externalId)?.let { return it }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
        }
        if (anilistId != null) {
            try {
                return aniList.find("anilist", anilistId)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
            }
        }
        return null
    }

    private suspend fun findByTitle(series: Series): Series? {
        if (series.contentRating == ContentRating.ADULT) {
            val match = coroutineScope {
                val updates = async { safeSearch(mangaUpdates, series.title, includeAdult = true) }
                val baka = async { safeSearch(mangaBaka, series.title, includeAdult = true) }
                val anilist = async { safeSearch(aniList, series.title, includeAdult = true) }
                val candidates = updates.await() + baka.await() + anilist.await()
                candidates.firstOrNull { candidate ->
                    CatalogDeduplicator.deduplicate(listOf(series, candidate)).size == 1
                }
            }
            if (match != null) return match
            return null
        }
        try {
            mangaBaka.search(series.title, includeAdult = true)
                .firstOrNull { candidate -> CatalogDeduplicator.deduplicate(listOf(series, candidate)).size == 1 }
                ?.let { return it }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
        }
        return try {
            aniList.search(series.title, includeAdult = true)
                .firstOrNull { candidate -> CatalogDeduplicator.deduplicate(listOf(series, candidate)).size == 1 }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val POPULAR_CACHE_MS = 6 * 60 * 60 * 1000L
        const val SEARCH_CACHE_MS = 30 * 60 * 1000L
        const val ENRICHMENT_CACHE_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
