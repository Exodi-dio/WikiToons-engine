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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class AniListClient(
    private val httpClient: OkHttpClient,
    private val endpoint: String = "https://graphql.anilist.co",
) : MetadataProvider {
    private val json = Json { ignoreUnknownKeys = true }
    private val rateGate = RateGate(2_100)

    override suspend fun search(query: String, includeAdult: Boolean): List<Series> {
        val variables = buildJsonObject {
            put("query", JsonPrimitive(query))
            put("adult", if (includeAdult) JsonNull else JsonPrimitive(false))
        }
        val response: GraphQlResponse<SearchData> = post(SEARCH_QUERY, variables)
        return response.data?.page?.media.orEmpty().map { it.toSeries() }
    }

    override suspend fun find(externalNamespace: String, externalId: String): Series? {
        if (!externalNamespace.equals("anilist", ignoreCase = true)) return null
        val id = externalId.toIntOrNull() ?: return null
        val variables = buildJsonObject { put("id", JsonPrimitive(id)) }
        val response: GraphQlResponse<MediaData> = post(FIND_QUERY, variables)
        return response.data?.media?.toSeries()
    }

    private suspend inline fun <reified T> post(
        query: String,
        variables: kotlinx.serialization.json.JsonObject,
    ): GraphQlResponse<T> {
        rateGate.acquire()
        val payload = json.encodeToString(GraphQlRequest(query, variables))
        val request = Request.Builder().url(endpoint)
            .header("User-Agent", "WikiToons/0.1 Android")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        return withContext(Dispatchers.IO) {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val retryAfter = response.header("Retry-After")
                    throw IOException("AniList returned HTTP ${response.code}; retry after $retryAfter")
                }
                json.decodeFromString(response.body.string())
            }
        }
    }
}

private const val MEDIA_FIELDS = """
    id
    title { romaji english native }
    synonyms
    description(asHtml: false)
    coverImage { extraLarge large }
    countryOfOrigin
    averageScore
    popularity
    genres
    startDate { year }
    status
    isAdult
"""

private const val SEARCH_QUERY = """
    query Search(${'$'}query: String, ${'$'}adult: Boolean) {
      Page(page: 1, perPage: 20) {
        media(search: ${'$'}query, type: MANGA, isAdult: ${'$'}adult) {
          $MEDIA_FIELDS
        }
      }
    }
"""

private const val FIND_QUERY = """
    query Find(${'$'}id: Int) {
      Media(id: ${'$'}id, type: MANGA) {
        $MEDIA_FIELDS
      }
    }
"""

@Serializable
private data class GraphQlRequest(
    val query: String,
    val variables: kotlinx.serialization.json.JsonObject,
)

@Serializable
private data class GraphQlResponse<T>(val data: T? = null)

@Serializable
private data class SearchData(@SerialName("Page") val page: Page)

@Serializable
private data class Page(val media: List<AniListMedia> = emptyList())

@Serializable
private data class MediaData(@SerialName("Media") val media: AniListMedia? = null)

@Serializable
private data class AniListMedia(
    val id: Int,
    val title: Title,
    val synonyms: List<String> = emptyList(),
    val description: String? = null,
    val coverImage: CoverImage = CoverImage(),
    val countryOfOrigin: String? = null,
    val averageScore: Float? = null,
    val popularity: Long? = null,
    val genres: List<String> = emptyList(),
    val startDate: StartDate = StartDate(),
    val status: String? = null,
    val isAdult: Boolean = false,
) {
    fun toSeries(): Series {
        val displayTitle = title.english ?: title.romaji ?: title.native ?: "Untitled"
        return Series(
            id = "anilist:$id",
            title = displayTitle,
            alternativeTitles = (synonyms + listOfNotNull(title.romaji, title.english, title.native)).toSet() - displayTitle,
            synopsis = description?.cleanDescription(),
            coverUrl = coverImage.extraLarge ?: coverImage.large,
            kind = when (countryOfOrigin) {
                "KR" -> SeriesKind.MANHWA
                "CN", "TW" -> SeriesKind.MANHUA
                "JP" -> SeriesKind.MANGA
                null -> SeriesKind.UNKNOWN
                else -> SeriesKind.COMIC
            },
            contentRating = if (isAdult) ContentRating.ADULT else ContentRating.GENERAL,
            genres = genres.toSet(),
            status = status?.replace('_', ' ')?.lowercase()?.replaceFirstChar { it.uppercase() },
            year = startDate.year,
            externalIds = setOf(ExternalId("anilist", id.toString())),
            score = averageScore?.let { Score(MetadataSource.ANILIST, it, 100) },
            popularity = popularity,
        )
    }
}

@Serializable
private data class Title(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null,
)

@Serializable
private data class CoverImage(
    val extraLarge: String? = null,
    val large: String? = null,
)

@Serializable
private data class StartDate(val year: Int? = null)

private fun String.cleanDescription(): String = SynopsisCleaner.clean(this)
