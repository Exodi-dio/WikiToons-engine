package app.wikitoons.core.model

enum class SeriesKind {
    MANGA,
    MANHWA,
    MANHUA,
    COMIC,
    UNKNOWN,
}

enum class ContentRating {
    GENERAL,
    MATURE,
    ADULT,
}

enum class MetadataSource {
    MANGADEX,
    ANILIST,
    MANGABAKA,
    MANGAUPDATES,
    PROVIDER,
}

data class ExternalId(
    val namespace: String,
    val value: String,
) {
    override fun toString(): String = "$namespace:$value"
}

data class Score(
    val source: MetadataSource,
    val value: Float,
    val maximum: Int,
) {
    val tenPoint: Float
        get() = (value * 10f / maximum).coerceIn(0f, 10f)
}

data class Series(
    val id: String,
    val title: String,
    val alternativeTitles: Set<String> = emptySet(),
    val synopsis: String? = null,
    val coverUrl: String? = null,
    val coverFallbackUrl: String? = null,
    val coverLocked: Boolean = false,
    val kind: SeriesKind = SeriesKind.UNKNOWN,
    val contentRating: ContentRating = ContentRating.GENERAL,
    val genres: Set<String> = emptySet(),
    val authors: Set<String> = emptySet(),
    val artists: Set<String> = emptySet(),
    val status: String? = null,
    val year: Int? = null,
    val externalIds: Set<ExternalId> = emptySet(),
    val score: Score? = null,
    val popularity: Long? = null,
    val rank: Int? = null,
) {
    val allTitles: Set<String>
        get() = alternativeTitles + title

    fun externalId(namespace: String): String? = externalIds
        .firstOrNull { it.namespace.equals(namespace, ignoreCase = true) }
        ?.value
}

data class ProviderSeries(
    val providerId: String,
    val providerSeriesId: String,
    val title: String,
    val alternativeTitles: Set<String> = emptySet(),
    val authors: Set<String> = emptySet(),
    val year: Int? = null,
    val kind: SeriesKind = SeriesKind.UNKNOWN,
    val externalIds: Set<ExternalId> = emptySet(),
    val coverUrl: String? = null,
    val url: String,
    val path: String = url,
) {
    val allTitles: Set<String>
        get() = alternativeTitles + title
}
