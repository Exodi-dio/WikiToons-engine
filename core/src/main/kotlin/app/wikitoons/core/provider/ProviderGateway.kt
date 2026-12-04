package app.wikitoons.core.provider

import app.wikitoons.core.model.Chapter
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.ProviderSeries

interface ProviderGateway {
    val providerId: String

    suspend fun search(title: String): List<ProviderSeries>

    suspend fun chapters(mapping: ProviderMapping): List<Chapter>
}
