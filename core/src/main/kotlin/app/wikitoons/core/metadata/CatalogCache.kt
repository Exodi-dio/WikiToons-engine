package app.wikitoons.core.metadata

import app.wikitoons.core.model.Series

interface CatalogCache {
    suspend fun popular(adult: Boolean, maxAgeMs: Long): List<Series>?
    suspend fun savePopular(adult: Boolean, series: List<Series>)

    suspend fun search(query: String, maxAgeMs: Long): List<Series>?
    suspend fun saveSearch(query: String, series: List<Series>)

    suspend fun enrichment(seriesId: String, maxAgeMs: Long): Series?
    suspend fun saveEnrichment(seriesId: String, series: Series)
}
