package app.wikitoons.core.metadata

import app.wikitoons.core.model.Series

interface MetadataProvider {
    suspend fun search(query: String, includeAdult: Boolean): List<Series>

    suspend fun find(externalNamespace: String, externalId: String): Series?
}
