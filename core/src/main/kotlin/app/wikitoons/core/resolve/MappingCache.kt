package app.wikitoons.core.resolve

import app.wikitoons.core.model.ProviderMapping

interface MappingCache {
    suspend fun read(seriesId: String, maxAgeMs: Long): List<ProviderMapping>?
    suspend fun write(seriesId: String, mappings: List<ProviderMapping>)
}
