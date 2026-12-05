package app.wikitoons

import android.app.Application
import app.wikitoons.core.chapter.EditionCoordinator
import app.wikitoons.core.metadata.AniListClient
import app.wikitoons.core.metadata.CatalogEngine
import app.wikitoons.core.metadata.MangaBakaClient
import app.wikitoons.core.metadata.MangaDexClient
import app.wikitoons.core.metadata.MangaUpdatesClient
import app.wikitoons.core.provider.ProviderGateway
import app.wikitoons.core.resolve.SeriesResolver
import app.wikitoons.data.AvailabilityStore
import app.wikitoons.data.JsonCatalogCache
import app.wikitoons.provider.AppCookieJar
import app.wikitoons.provider.KotatsuProviders
import app.wikitoons.provider.ParserHeadersInterceptor
import app.wikitoons.provider.WikiToonsLoaderContext
import app.wikitoons.provider.bundle.ParsersUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

class WikiToonsApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var catalog: CatalogEngine
        private set
    lateinit var resolver: SeriesResolver
        private set
    lateinit var editions: EditionCoordinator
        private set
    lateinit var gateways: List<ProviderGateway>
        private set
    lateinit var availability: AvailabilityStore
        private set

    override fun onCreate() {
        super.onCreate()
        val cookieJar = AppCookieJar()
        val headersInterceptor = ParserHeadersInterceptor()
        val httpClient = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(headersInterceptor)
            .build()
        val loaderContext = WikiToonsLoaderContext(this, httpClient, cookieJar)
        headersInterceptor.context = loaderContext
        gateways = KotatsuProviders(loaderContext).gateways()
        val cache = JsonCatalogCache(this)
        availability = AvailabilityStore(this)
        resolver = SeriesResolver(gateways, cache = cache)
        editions = EditionCoordinator(gateways, resolver, cache = cache)
        catalog = CatalogEngine(
            MangaDexClient(httpClient),
            MangaBakaClient(httpClient),
            MangaUpdatesClient(httpClient),
            AniListClient(httpClient),
            cache,
        )
        ParsersUpdater(this, httpClient, applicationScope).start()
    }
}
