package app.wikitoons.core.metadata

import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.ExternalId
import app.wikitoons.core.model.MetadataSource
import app.wikitoons.core.model.Score
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind
import app.wikitoons.core.network.RateGate
import app.wikitoons.core.provider.DiscoveryProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class MangaDexClient(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = "https://api.mangadex.org",
) : MetadataProvider, DiscoveryProvider {
    private val json = Json { ignoreUnknownKeys = true }
    private val rateGate = RateGate(220)

    override suspend fun search(query: String, includeAdult: Boolean): List<Series> {
        val url = "$baseUrl/manga".toHttpUrl().newBuilder()
            .addQueryParameter("title", query)
            .addQueryParameter("limit", "20")
            .addQueryParameter("includes[]", "cover_art")
            .addQueryParameter("includes[]", "author")
            .addQueryParameter("includes[]", "artist")
            .addQueryParameter("order[relevance]", "desc")
            .apply {
                listOf("ko", "zh", "zh-hk").forEach { addQueryParameter("originalLanguage[]", it) }
            }
            .apply {
                val ratings = if (includeAdult) {
                    listOf("safe", "suggestive", "erotica", "pornographic")
                } else {
                    listOf("safe", "suggestive", "erotica")
                }
                ratings.forEach { addQueryParameter("contentRating[]", it) }
            }
            .build()
        val response: MangaDexListResponse = get(url.toString())
        return withStatistics(response.data.mapNotNull { it.toSeries() })
    }

    override suspend fun popular(includeAdult: Boolean): List<Series> {
        val url = "$baseUrl/manga".toHttpUrl().newBuilder()
            .addQueryParameter("limit", "24")
            .addQueryParameter("includes[]", "cover_art")
            .addQueryParameter("includes[]", "author")
            .addQueryParameter("includes[]", "artist")
            .addQueryParameter("order[followedCount]", "desc")
            .apply {
                listOf("ko", "zh", "zh-hk").forEach { addQueryParameter("originalLanguage[]", it) }
                val ratings = if (includeAdult) listOf("pornographic") else listOf("safe", "suggestive", "erotica")
                ratings.forEach { addQueryParameter("contentRating[]", it) }
            }
            .build()
        val response: MangaDexListResponse = get(url.toString())
        return withStatistics(response.data.mapNotNull { it.toSeries() })
    }

    override suspend fun find(externalNamespace: String, externalId: String): Series? {
        if (!externalNamespace.equals("mangadex", ignoreCase = true)) return null
        val url = "$baseUrl/manga/$externalId".toHttpUrl().newBuilder()
            .addQueryParameter("includes[]", "cover_art")
            .addQueryParameter("includes[]", "author")
            .addQueryParameter("includes[]", "artist")
            .build()
        val response: MangaDexSingleResponse = get(url.toString())
        return response.data.toSeries()
    }

    private suspend fun withStatistics(series: List<Series>): List<Series> {
        if (series.isEmpty()) return series
        val url = "$baseUrl/statistics/manga".toHttpUrl().newBuilder().apply {
            series.forEach { addQueryParameter("manga[]", it.externalId("mangadex")) }
        }.build()
        return try {
            val response: MangaDexStatisticsResponse = get(url.toString())
            series.map { item ->
                val id = item.externalId("mangadex")
                val statistics = response.statistics[id]
                item.copy(
                    score = statistics?.rating?.average?.let { Score(MetadataSource.MANGADEX, it, 10) },
                    popularity = statistics?.follows,
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            series
        }
    }

    private suspend inline fun <reified T> get(url: String): T {
        rateGate.acquire()
        val request = Request.Builder().url(url)
            .header("User-Agent", "WikiToons/0.1 Android")
            .build()
        return withContext(Dispatchers.IO) {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("MangaDex returned HTTP ${response.code}")
                json.decodeFromString<T>(response.body.string())
            }
        }
    }
}

@Serializable
private data class MangaDexListResponse(val data: List<MangaDexManga>)

@Serializable
private data class MangaDexSingleResponse(val data: MangaDexManga)

@Serializable
private data class MangaDexStatisticsResponse(val statistics: Map<String, MangaStatistics>)

@Serializable
private data class MangaStatistics(
    val rating: StatisticsRating? = null,
    val follows: Long? = null,
)

@Serializable
private data class StatisticsRating(val average: Float? = null)

@Serializable
private data class MangaDexManga(
    val id: String,
    val attributes: Attributes,
    val relationships: List<Relationship> = emptyList(),
) {
    fun toSeries(): Series? {
        val title = attributes.title["en"]
            ?: attributes.altTitles.firstNotNullOfOrNull { it["en"] }
            ?: attributes.title.values.firstOrNull()
            ?: return null
        val ids = buildSet {
            add(ExternalId("mangadex", id))
            attributes.links["al"]?.let { add(ExternalId("anilist", it)) }
            attributes.links["mal"]?.let { add(ExternalId("myanimelist", it)) }
        }
        val cover = relationships.firstOrNull { it.type == "cover_art" }?.attributes?.fileName?.let {
            "https://uploads.mangadex.org/covers/$id/$it.512.jpg"
        }
        return Series(
            id = "mangadex:$id",
            title = title,
            alternativeTitles = attributes.altTitles.flatMap { it.values }.toSet() - title,
            synopsis = attributes.description["en"]?.let(SynopsisCleaner::clean)?.takeIf { it.isNotBlank() },
            coverUrl = cover,
            kind = when (attributes.originalLanguage?.lowercase()) {
                "ko" -> SeriesKind.MANHWA
                "zh", "zh-hk" -> SeriesKind.MANHUA
                "ja" -> SeriesKind.MANGA
                null -> SeriesKind.UNKNOWN
                else -> SeriesKind.COMIC
            },
            contentRating = when (attributes.contentRating) {
                "pornographic" -> ContentRating.ADULT
                "erotica", "suggestive" -> ContentRating.MATURE
                else -> ContentRating.GENERAL
            },
            genres = attributes.tags.mapNotNullTo(HashSet()) { it.attributes.name["en"] },
            authors = relationships.filter { it.type == "author" }.mapNotNullTo(HashSet()) { it.attributes?.name },
            artists = relationships.filter { it.type == "artist" }.mapNotNullTo(HashSet()) { it.attributes?.name },
            status = attributes.status?.replace('_', ' ')?.replaceFirstChar { it.uppercase() },
            year = attributes.year,
            externalIds = ids,
        )
    }

    @Serializable
    data class Attributes(
        val title: Map<String, String>,
        val altTitles: List<Map<String, String>> = emptyList(),
        val description: Map<String, String> = emptyMap(),
        val originalLanguage: String? = null,
        val contentRating: String? = null,
        val status: String? = null,
        val year: Int? = null,
        val tags: List<Tag> = emptyList(),
        val links: Map<String, String> = emptyMap(),
    )

    @Serializable
    data class Relationship(
        val type: String,
        val attributes: CoverAttributes? = null,
    )

    @Serializable
    data class CoverAttributes(
        val fileName: String? = null,
        val name: String? = null,
    )
}

@Serializable
private data class Tag(val attributes: TagAttributes)

@Serializable
private data class TagAttributes(
    @SerialName("name") val name: Map<String, String>,
)
