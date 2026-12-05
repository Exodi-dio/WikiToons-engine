package app.wikitoons.core.provider

import app.wikitoons.core.model.Chapter
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.ProviderSeries

interface DiscoveryProvider {
    suspend fun popular(includeAdult: Boolean): List<app.wikitoons.core.model.Series>
}

interface ProviderGateway {
    val providerId: String

    suspend fun search(title: String, includeAdult: Boolean = false): List<ProviderSeries>

    suspend fun chapters(mapping: ProviderMapping): List<Chapter>
}
