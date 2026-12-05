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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class MangaBakaClient(
    private val httpClient: OkHttpClient,
    private val baseUrl: String = "https://api.mangabaka.org",
) : MetadataProvider {
    private val json = Json { ignoreUnknownKeys = true }
    private val searchGate = RateGate(2_100)
    private val detailGate = RateGate(350)

    override suspend fun search(query: String, includeAdult: Boolean): List<Series> {
        val url = "$baseUrl/v2/series/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("limit", "20")
            .build()
        val response: BakaSearchResponse = get(url.toString(), searchGate)
        return response.data.mapNotNull { it.toSeries() }
            .filter { includeAdult || it.contentRating != ContentRating.ADULT }
    }

    override suspend fun find(externalNamespace: String, externalId: String): Series? {
        when (externalNamespace.lowercase()) {
            "mangabaka" -> {
                val response: BakaSingleResponse = get("$baseUrl/v2/series/$externalId?schema=full", detailGate)
                return response.data.toSeries()
            }
            "anilist", "myanimelist" -> {
                val provider = if (externalNamespace.equals("anilist", true)) "anilist" else "my-anime-list"
                val response: BakaSourceResponse = get("$baseUrl/v1/source/$provider/$externalId", detailGate)
                return response.data.series.firstOrNull { it.state == "active" }?.toSeries()
            }
            else -> return null
        }
    }

    private suspend inline fun <reified T> get(url: String, gate: RateGate): T {
        gate.acquire()
        val request = Request.Builder().url(url).header("User-Agent", "WikiToons/0.1 Android").build()
        return withContext(Dispatchers.IO) {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("MangaBaka returned HTTP ${response.code}")
                json.decodeFromString<T>(response.body.string())
            }
        }
    }
}

@Serializable
private data class BakaSearchResponse(val data: List<BakaSeries>)

@Serializable
private data class BakaSingleResponse(val data: BakaSeries)

@Serializable
private data class BakaSourceResponse(val data: BakaSourceData)

@Serializable
private data class BakaSourceData(val series: List<BakaSeries>)

@Serializable
private data class BakaSeries(
    val id: Int,
    val state: String = "active",
    val title: String? = null,
    val native_title: String? = null,
    val romanized_title: String? = null,
    val titles: List<BakaTitle> = emptyList(),
    val cover: BakaCover? = null,
    val authors: List<String>? = null,
    val artists: List<String>? = null,
    val description: String? = null,
    val status: String? = null,
    val year: Int? = null,
    val published: BakaPublished? = null,
    val content_rating: String? = null,
    val type: String? = null,
    val original_language: String? = null,
    val rating: Float? = null,
    val rating_count: Long? = null,
    val popularity: BakaPopularity? = null,
    val genres: List<String>? = null,
    val source: Map<String, BakaSourceEntry> = emptyMap(),
) {
    fun toSeries(): Series? {
        val displayTitle = titles.firstOrNull { it.language == "en" && it.is_primary && "official" in it.traits }?.title
            ?: titles.firstOrNull { it.language == "en" && it.is_primary }?.title
            ?: titles.firstOrNull { it.language == "en" }?.title
            ?: title ?: native_title ?: romanized_title ?: return null
        val ids = buildSet {
            add(ExternalId("mangabaka", id.toString()))
            source["anilist"]?.id?.stringValue()?.let { add(ExternalId("anilist", it)) }
            source["my_anime_list"]?.id?.stringValue()?.let { add(ExternalId("myanimelist", it)) }
            source["manga_updates"]?.id?.stringValue()?.let { add(ExternalId("mangaupdates", it)) }
        }
        return Series(
            id = "mangabaka:$id",
            title = displayTitle,
            alternativeTitles = (titles.map { it.title } + listOfNotNull(title, native_title, romanized_title)).toSet() - displayTitle,
            synopsis = description?.let(SynopsisCleaner::clean)?.takeIf { it.isNotBlank() },
            coverUrl = cover?.imageUrl(),
            coverFallbackUrl = cover?.fallbackImageUrl(),
            kind = when (type?.lowercase()) {
                "manhwa" -> SeriesKind.MANHWA
                "manhua" -> SeriesKind.MANHUA
                "manga" -> SeriesKind.MANGA
                else -> SeriesKind.UNKNOWN
            },
            contentRating = when (content_rating) {
                "pornographic" -> ContentRating.ADULT
                "erotica", "suggestive" -> ContentRating.MATURE
                else -> ContentRating.GENERAL
            },
            genres = genres.orEmpty().mapTo(HashSet()) { it.replaceFirstChar { char -> char.uppercase() } },
            authors = authors.orEmpty().toSet(),
            artists = artists.orEmpty().toSet(),
            status = status?.replace('_', ' ')?.replaceFirstChar { it.uppercase() },
            year = year ?: published?.start_date?.take(4)?.toIntOrNull(),
            externalIds = ids,
            score = rating?.let { Score(MetadataSource.MANGABAKA, it, 100) },
            popularity = rating_count,
            rank = popularity?.global?.current?.let { if (it > 0) it else null },
        )
    }
}

@Serializable
private data class BakaTitle(
    val language: String,
    val title: String,
    val traits: List<String> = emptyList(),
    val is_primary: Boolean = false,
)

@Serializable
private data class BakaCover(
    val raw: JsonElement? = null,
    val x350: JsonElement? = null,
)

@Serializable
private data class BakaPublished(val start_date: String? = null)

@Serializable
private data class BakaPopularity(val global: BakaRank? = null)

@Serializable
private data class BakaRank(val current: Int? = null)

@Serializable
private data class BakaSourceEntry(val id: JsonElement? = null)

private fun BakaCover.imageUrl(): String? = listOfNotNull(x350, raw).firstNotNullOfOrNull { element ->
    when (element) {
        is JsonPrimitive -> element.contentOrNull
        is JsonObject -> element["x1"]?.stringValue() ?: element["url"]?.stringValue()
        else -> null
    }
}

private fun BakaCover.fallbackImageUrl(): String? = raw?.let { element ->
    when (element) {
        is JsonPrimitive -> element.contentOrNull
        is JsonObject -> element["url"]?.stringValue()
        else -> null
    }
}

private fun JsonElement.stringValue(): String? = (this as? JsonPrimitive)?.contentOrNull
