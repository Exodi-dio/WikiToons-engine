package app.wikitoons.data

import android.content.Context
import app.wikitoons.core.chapter.EditionCache
import app.wikitoons.core.chapter.EditionResult
import app.wikitoons.core.metadata.CatalogCache
import app.wikitoons.core.model.Chapter
import app.wikitoons.core.model.ChapterSelection
import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.ExternalId
import app.wikitoons.core.model.MappingStatus
import app.wikitoons.core.model.MetadataSource
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.Score
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind
import app.wikitoons.core.resolve.MappingCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.Instant

class JsonCatalogCache(context: Context) : CatalogCache, MappingCache, EditionCache {
    private val root = File(context.filesDir, "catalog_cache")

    override suspend fun popular(adult: Boolean, maxAgeMs: Long): List<Series>? =
        readSeriesList(File(root, if (adult) "popular_adult.json" else "popular.json"), maxAgeMs)

    override suspend fun savePopular(adult: Boolean, series: List<Series>) =
        writeSeriesList(File(root, if (adult) "popular_adult.json" else "popular.json"), series)

    override suspend fun cover(seriesId: String): String? = withContext(Dispatchers.IO) {
        val file = File(root, "covers/${seriesId.hash()}.json")
        if (!file.isFile) return@withContext null
        runCatching { JSONObject(file.readText()).getString("url") }.getOrNull()
    }

    override suspend fun saveCover(seriesId: String, coverUrl: String) = withContext(Dispatchers.IO) {
        File(root, "covers/${seriesId.hash()}.json").writeJson(JSONObject().put("url", coverUrl))
    }

    override suspend fun search(query: String, maxAgeMs: Long): List<Series>? =
        readSeriesList(File(root, "search/${query.hash()}.json"), maxAgeMs)

    override suspend fun saveSearch(query: String, series: List<Series>) =
        writeSeriesList(File(root, "search/${query.hash()}.json"), series)

    override suspend fun enrichment(seriesId: String, maxAgeMs: Long): Series? = withContext(Dispatchers.IO) {
        val file = File(root, "enrichment/${seriesId.hash()}.json")
        val json = file.readFresh(maxAgeMs) ?: return@withContext null
        runCatching { json.getJSONObject("item").toSeries() }.getOrNull()
    }

    override suspend fun saveEnrichment(seriesId: String, series: Series) = withContext(Dispatchers.IO) {
        File(root, "enrichment/${seriesId.hash()}.json").writeJson(JSONObject().put("item", series.toJson()))
    }

    override suspend fun read(seriesId: String, maxAgeMs: Long): List<ProviderMapping>? = withContext(Dispatchers.IO) {
        val file = File(root, "mappings/${seriesId.hash()}.json")
        val json = file.readFresh(maxAgeMs) ?: return@withContext null
        runCatching {
            json.getJSONArray("items").toList { item ->
                ProviderMapping(
                    seriesId = item.getString("seriesId"),
                    providerId = item.getString("providerId"),
                    providerSeriesId = item.getString("providerSeriesId"),
                    providerPath = item.optString("providerPath"),
                    publicUrl = item.optString("publicUrl"),
                    coverUrl = item.stringOrNull("coverUrl"),
                    confidence = item.getDouble("confidence").toFloat(),
                    status = MappingStatus.valueOf(item.getString("status")),
                )
            }
        }.getOrNull()
    }

    override suspend fun write(seriesId: String, mappings: List<ProviderMapping>) = withContext(Dispatchers.IO) {
        val items = JSONArray()
        mappings.forEach { mapping ->
            items.put(JSONObject()
                .put("seriesId", mapping.seriesId)
                .put("providerId", mapping.providerId)
                .put("providerSeriesId", mapping.providerSeriesId)
                .put("providerPath", mapping.providerPath)
                .put("publicUrl", mapping.publicUrl)
                .put("coverUrl", mapping.coverUrl)
                .put("confidence", mapping.confidence.toDouble())
                .put("status", mapping.status.name))
        }
        File(root, "mappings/${seriesId.hash()}.json").writeJson(JSONObject().put("items", items))
    }

    override suspend fun readEdition(seriesId: String, maxAgeMs: Long): EditionResult? = withContext(Dispatchers.IO) {
        val file = File(root, "editions/${seriesId.hash()}.json")
        val json = file.readFresh(maxAgeMs) ?: return@withContext null
        runCatching {
            val selection = json.optJSONObject("selection")?.let { selected ->
                ChapterSelection(
                    providerId = selected.getString("providerId"),
                    chapters = selected.getJSONArray("chapters").toList { it.toChapter() },
                    fellBack = selected.optBoolean("fellBack"),
                )
            }
            EditionResult(
                selection = selection,
                providerErrors = json.optJSONObject("errors")?.toStringMap().orEmpty(),
                mappingsFound = json.optInt("mappingsFound"),
                coverUrl = json.stringOrNull("coverUrl"),
            )
        }.getOrNull()
    }

    override suspend fun writeEdition(seriesId: String, edition: EditionResult) = withContext(Dispatchers.IO) {
        val selection = edition.selection?.let { selected ->
            JSONObject()
                .put("providerId", selected.providerId)
                .put("fellBack", selected.fellBack)
                .put("chapters", JSONArray().also { chapters ->
                    selected.chapters.forEach { chapters.put(it.toJson()) }
                })
        }
        File(root, "editions/${seriesId.hash()}.json").writeJson(
            JSONObject()
                .put("selection", selection)
                .put("mappingsFound", edition.mappingsFound)
                .put("coverUrl", edition.coverUrl)
                .put("errors", JSONObject().also { errors ->
                    edition.providerErrors.forEach { (provider, error) -> errors.put(provider, error) }
                }),
        )
    }

    private suspend fun readSeriesList(file: File, maxAgeMs: Long): List<Series>? = withContext(Dispatchers.IO) {
        val json = file.readFresh(maxAgeMs) ?: return@withContext null
        runCatching { json.getJSONArray("items").toList { it.toSeries() } }.getOrNull()
    }

    private suspend fun writeSeriesList(file: File, series: List<Series>) = withContext(Dispatchers.IO) {
        val items = JSONArray()
        series.forEach { items.put(it.toJson()) }
        file.writeJson(JSONObject().put("items", items))
    }

    private fun File.readFresh(maxAgeMs: Long): JSONObject? {
        if (!isFile || System.currentTimeMillis() - lastModified() > maxAgeMs) return null
        return runCatching { JSONObject(readText()) }.getOrNull()
    }

    private fun File.writeJson(json: JSONObject) {
        json.put("version", 1)
        parentFile?.mkdirs()
        val temporary = File(parentFile, "$name.tmp")
        temporary.writeText(json.toString())
        if (!temporary.renameTo(this)) {
            delete()
            check(temporary.renameTo(this)) { "Cannot save cache file $name" }
        }
    }
}

private fun Series.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("title", title)
    .put("alternativeTitles", alternativeTitles.toJsonArray())
    .put("synopsis", synopsis)
    .put("coverUrl", coverUrl)
    .put("coverLocked", coverLocked)
    .put("kind", kind.name)
    .put("contentRating", contentRating.name)
    .put("genres", genres.toJsonArray())
    .put("authors", authors.toJsonArray())
    .put("artists", artists.toJsonArray())
    .put("status", status)
    .put("year", year)
    .put("externalIds", JSONArray().also { ids ->
        externalIds.forEach { ids.put(JSONObject().put("namespace", it.namespace).put("value", it.value)) }
    })
    .put("score", score?.let { JSONObject().put("source", it.source.name).put("value", it.value.toDouble()).put("maximum", it.maximum) })
    .put("popularity", popularity)
    .put("rank", rank)

private fun JSONObject.toSeries(): Series = Series(
    id = getString("id"),
    title = getString("title"),
    alternativeTitles = optJSONArray("alternativeTitles").toStringSet(),
    synopsis = stringOrNull("synopsis"),
    coverUrl = stringOrNull("coverUrl"),
    coverLocked = optBoolean("coverLocked"),
    kind = optString("kind", SeriesKind.UNKNOWN.name).toEnum(SeriesKind.UNKNOWN),
    contentRating = optString("contentRating", ContentRating.GENERAL.name).toEnum(ContentRating.GENERAL),
    genres = optJSONArray("genres").toStringSet(),
    authors = optJSONArray("authors").toStringSet(),
    artists = optJSONArray("artists").toStringSet(),
    status = stringOrNull("status"),
    year = if (has("year")) optInt("year") else null,
    externalIds = (optJSONArray("externalIds") ?: JSONArray()).toList {
        ExternalId(it.getString("namespace"), it.getString("value"))
    }.toSet(),
    score = optJSONObject("score")?.let {
        Score(MetadataSource.valueOf(it.getString("source")), it.getDouble("value").toFloat(), it.getInt("maximum"))
    },
    popularity = if (has("popularity")) optLong("popularity") else null,
    rank = if (has("rank")) optInt("rank") else null,
)

private fun Chapter.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("title", title)
    .put("number", number?.toPlainString())
    .put("volume", volume)
    .put("publishedAt", publishedAt?.toEpochMilli())
    .put("url", url)

private fun JSONObject.toChapter(): Chapter = Chapter(
    id = getString("id"),
    title = getString("title"),
    number = stringOrNull("number")?.toBigDecimalOrNull(),
    volume = if (has("volume")) optInt("volume") else null,
    publishedAt = if (has("publishedAt")) Instant.ofEpochMilli(getLong("publishedAt")) else null,
    url = getString("url"),
)

private fun JSONObject.toStringMap(): Map<String, String> = buildMap {
    keys().forEach { key -> put(key, getString(key)) }
}

private fun JSONObject.stringOrNull(name: String): String? = if (has(name) && !isNull(name)) getString(name) else null

private inline fun <reified T : Enum<T>> String.toEnum(default: T): T = enumValues<T>().firstOrNull { it.name == this } ?: default

private fun Set<String>.toJsonArray(): JSONArray = JSONArray().also { array -> forEach { array.put(it) } }

private fun JSONArray?.toStringSet(): Set<String> {
    if (this == null) return emptySet()
    return buildSet { for (index in 0 until length()) add(getString(index)) }
}

private inline fun <T> JSONArray.toList(convert: (JSONObject) -> T): List<T> = buildList {
    for (index in 0 until length()) add(convert(getJSONObject(index)))
}

private fun String.hash(): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(toByteArray())
    return digest.joinToString("") { "%02x".format(it) }
}
