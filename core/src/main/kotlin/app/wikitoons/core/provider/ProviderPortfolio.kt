package app.wikitoons.core.provider

import app.wikitoons.core.model.ContentRating

enum class Coverage {
    ACTION,
    ROMANCE,
    GENERAL_MANHWA,
    GENERAL_MANHUA,
    ADULT,
}

data class ProviderDefinition(
    val id: String,
    val displayName: String,
    val coverage: Set<Coverage>,
    val defaultContentRating: ContentRating,
    val priority: Int,
)

object ProviderPortfolio {
    val all = listOf(
        ProviderDefinition(
            id = "ASURASCANS",
            displayName = "AsuraComic",
            coverage = setOf(Coverage.ACTION),
            defaultContentRating = ContentRating.MATURE,
            priority = 100,
        ),
        ProviderDefinition(
            id = "FLAMECOMICS",
            displayName = "FlameComics",
            coverage = setOf(Coverage.ACTION),
            defaultContentRating = ContentRating.MATURE,
            priority = 95,
        ),
        ProviderDefinition(
            id = "VORTEXSCANS",
            displayName = "VortexScans",
            coverage = setOf(Coverage.GENERAL_MANHWA, Coverage.ACTION),
            defaultContentRating = ContentRating.MATURE,
            priority = 92,
        ),
        ProviderDefinition(
            id = "VIOLETSCANS",
            displayName = "VioletScans",
            coverage = setOf(Coverage.ROMANCE),
            defaultContentRating = ContentRating.GENERAL,
            priority = 88,
        ),
        ProviderDefinition(
            id = "TOPMANHUA",
            displayName = "ManhuaTop",
            coverage = setOf(Coverage.GENERAL_MANHUA),
            defaultContentRating = ContentRating.GENERAL,
            priority = 90,
        ),
        ProviderDefinition(
            id = "TOONILY",
            displayName = "Toonily",
            coverage = setOf(Coverage.ROMANCE, Coverage.ADULT),
            defaultContentRating = ContentRating.ADULT,
            priority = 85,
        ),
        ProviderDefinition(
            id = "HENTAI20",
            displayName = "Hentai20",
            coverage = setOf(Coverage.ADULT),
            defaultContentRating = ContentRating.ADULT,
            priority = 84,
        ),
        ProviderDefinition(
            id = "MANHWA18CC",
            displayName = "Manhwa18.cc",
            coverage = setOf(Coverage.ADULT),
            defaultContentRating = ContentRating.ADULT,
            priority = 83,
        ),
        ProviderDefinition(
            id = "HENTAIWEBTOON",
            displayName = "HentaiWebtoon",
            coverage = setOf(Coverage.ADULT),
            defaultContentRating = ContentRating.ADULT,
            priority = 82,
        ),
        ProviderDefinition(
            id = "MANHWA18COM",
            displayName = "Manhwa18.com",
            coverage = setOf(Coverage.ADULT),
            defaultContentRating = ContentRating.ADULT,
            priority = 80,
        ),
    )

    private val byId = all.associateBy { it.id }

    fun get(id: String): ProviderDefinition? = byId[id]

    fun isAllowed(id: String): Boolean = byId.containsKey(id)
}
