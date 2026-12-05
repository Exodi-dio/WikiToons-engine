package app.wikitoons.core.metadata

import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.ExternalId
import app.wikitoons.core.model.MetadataSource
import app.wikitoons.core.model.Score
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind
import app.wikitoons.core.network.RateGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class MangaUpdatesClient(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = "https://api.mangaupdates.com/v1",
) : MetadataProvider {
    private val json = Json { ignoreUnknownKeys = true }
    private val rateGate = RateGate(500)

    override suspend fun search(query: String, includeAdult: Boolean): List<Series> {
        val payload = json.encodeToString(SearchRequest(search = query, perpage = 12))
        val request = Request.Builder().url("$baseUrl/series/search")
            .header("User-Agent", "WikiToons/0.1 Android")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        val response: SeriesSearchResponse = execute(request)
        return response.results.mapNotNull { it.record.toSeries() }
            .filter { includeAdult || it.contentRating != ContentRating.ADULT }
    }

    override suspend fun find(externalNamespace: String, externalId: String): Series? {
        if (!externalNamespace.equals("mangaupdates", ignoreCase = true)) return null
        val request = Request.Builder().url("$baseUrl/series/$externalId")
            .header("User-Agent", "WikiToons/0.1 Android")
            .build()
        val response: SeriesResponse = execute(request)
        return response.toSeries()
    }

    private suspend inline fun <reified T> execute(request: Request): T {
        rateGate.acquire()
        return withContext(Dispatchers.IO) {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("MangaUpdates returned HTTP ${response.code}")
                json.decodeFromString<T>(response.body.string())
            }
        }
    }
}

@Serializable
private data class SearchRequest(val search: String, val perpage: Int)

@Serializable
private data class SeriesSearchResponse(val results: List<SearchResult> = emptyList())

@Serializable
private data class SearchResult(val record: MangaUpdatesSeries)

@Serializable
private data class SeriesResponse(
    val series_id: Long,
    val title: String,
    val description: String? = null,
    val year: String? = null,
    val status: String? = null,
    val type: String? = null,
    val bayesian_rating: Float? = null,
    val rating_votes: Long? = null,
    val image: MangaUpdatesImage? = null,
    val genres: List<MangaUpdatesGenre>? = null,
    val associated: List<MangaUpdatesAssociated>? = null,
    val authors: List<MangaUpdatesAuthor>? = null,
) {
    fun toSeries(): Series = MangaUpdatesSeries(
        series_id, title, description, year, status, type, bayesian_rating,
        rating_votes, image, genres, associated, authors,
    ).toSeries()
}

@Serializable
private data class MangaUpdatesSeries(
    val series_id: Long,
    val title: String,
    val description: String? = null,
    val year: String? = null,
    val status: String? = null,
    val type: String? = null,
    val bayesian_rating: Float? = null,
    val rating_votes: Long? = null,
    val image: MangaUpdatesImage? = null,
    val genres: List<MangaUpdatesGenre>? = null,
    val associated: List<MangaUpdatesAssociated>? = null,
    val authors: List<MangaUpdatesAuthor>? = null,
) {
    fun toSeries(): Series {
        val genreNames = genres.orEmpty().mapNotNullTo(HashSet()) { it.genre }
        val adult = genreNames.any { it.equals("Adult", true) || it.equals("Hentai", true) || it.equals("Smut", true) }
        return Series(
            id = "mangaupdates:$series_id",
            title = title,
            alternativeTitles = associated.orEmpty().mapNotNullTo(HashSet()) { it.title },
            synopsis = description?.let(SynopsisCleaner::clean)?.takeIf { it.isNotBlank() },
            coverUrl = image?.url?.original,
            coverFallbackUrl = image?.url?.thumb,
            kind = when (type?.lowercase()) {
                "manhwa" -> SeriesKind.MANHWA
                "manhua" -> SeriesKind.MANHUA
                "manga" -> SeriesKind.MANGA
                else -> SeriesKind.UNKNOWN
            },
            contentRating = if (adult) ContentRating.ADULT else ContentRating.GENERAL,
            genres = genreNames,
            authors = authors.orEmpty().mapNotNullTo(HashSet()) { it.name },
            status = status,
            year = year?.toIntOrNull(),
            externalIds = setOf(ExternalId("mangaupdates", series_id.toString())),
            score = bayesian_rating?.takeIf { it > 0 }?.let { Score(MetadataSource.MANGAUPDATES, it, 10) },
            popularity = rating_votes,
        )
    }
}

@Serializable
private data class MangaUpdatesImage(val url: MangaUpdatesImageUrl)

@Serializable
private data class MangaUpdatesImageUrl(
    val original: String? = null,
    val thumb: String? = null,
)

@Serializable
private data class MangaUpdatesGenre(val genre: String? = null)

@Serializable
private data class MangaUpdatesAssociated(val title: String? = null)

@Serializable
private data class MangaUpdatesAuthor(val name: String? = null)
