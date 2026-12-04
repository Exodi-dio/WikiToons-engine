package app.wikitoons.provider

import app.wikitoons.core.provider.ProviderGateway
import app.wikitoons.core.provider.ProviderPortfolio
import org.koitharu.kotatsu.parsers.MangaLoaderContext

class KotatsuProviders(
    private val context: MangaLoaderContext,
) {
    fun gateways(): List<ProviderGateway> = ProviderPortfolio.all.map { provider ->
        KotatsuProviderGateway(provider.id) { sourceName ->
            val source = requireNotNull(context.parsers.findSource(sourceName)) {
                "Provider $sourceName is not in the active parser bundle"
            }
            context.newParserInstance(source)
        }
    }
}
