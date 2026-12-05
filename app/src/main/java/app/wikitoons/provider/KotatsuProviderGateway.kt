package app.wikitoons.provider

import app.wikitoons.core.model.Chapter
import app.wikitoons.core.model.ProviderMapping
import app.wikitoons.core.model.ProviderSeries
import app.wikitoons.core.model.SeriesKind
import app.wikitoons.core.provider.ProviderGateway
import org.koitharu.kotatsu.parsers.MangaParser
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.RATING_UNKNOWN
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.math.BigDecimal
import java.time.Instant

class KotatsuProviderGateway(
    override val providerId: String,
    private val parserProvider: (String) -> MangaParser,
) : ProviderGateway {
    private val parser: MangaParser
        get() = parserProvider(providerId)

    override suspend fun search(title: String, includeAdult: Boolean): List<ProviderSeries> {
        val activeParser = parser
        val contentRatings = if (includeAdult && providerId == "TOONILY") {
            setOf(org.koitharu.kotatsu.parsers.model.ContentRating.ADULT)
        } else {
            emptySet()
        }
        return activeParser.getList(
            offset = 0,
            order = SortOrder.RELEVANCE,
            filter = MangaListFilter(query = title, contentRating = contentRatings),
        ).map { manga ->
            ProviderSeries(
                providerId = providerId,
                providerSeriesId = manga.id.toString(),
                title = manga.title,
                alternativeTitles = manga.altTitles,
                authors = manga.authors,
                kind = activeParser.source.contentType.toSeriesKind(),
                coverUrl = manga.largeCoverUrl ?: manga.coverUrl,
                url = manga.publicUrl,
                path = manga.url,
            )
        }
    }

    override suspend fun chapters(mapping: ProviderMapping): List<Chapter> {
        val activeParser = parser
        require(mapping.providerId == providerId)
        val stub = Manga(
            id = mapping.providerSeriesId.toLong(),
            title = "",
            altTitles = emptySet(),
            url = mapping.providerPath,
            publicUrl = mapping.publicUrl,
            rating = RATING_UNKNOWN,
            contentRating = null,
            coverUrl = null,
            tags = emptySet(),
            state = null,
            authors = emptySet(),
            source = activeParser.source,
        )
        return activeParser.getDetails(stub).chapters.orEmpty().map { chapter ->
            Chapter(
                id = chapter.id.toString(),
                title = chapter.title ?: chapter.numberString()?.let { "Chapter $it" } ?: "Unnamed",
                number = chapter.number.takeIf { it > 0f }?.let { BigDecimal.valueOf(it.toDouble()) },
                volume = chapter.volume.takeIf { it > 0 },
                publishedAt = chapter.uploadDate.takeIf { it > 0L }?.let(Instant::ofEpochMilli),
                url = chapter.url,
            )
        }
    }
}

private fun ContentType.toSeriesKind(): SeriesKind = when (this) {
    ContentType.MANHWA -> SeriesKind.MANHWA
    ContentType.MANHUA -> SeriesKind.MANHUA
    ContentType.MANGA, ContentType.HENTAI, ContentType.DOUJINSHI, ContentType.ONE_SHOT -> SeriesKind.MANGA
    ContentType.COMICS -> SeriesKind.COMIC
    else -> SeriesKind.UNKNOWN
}
