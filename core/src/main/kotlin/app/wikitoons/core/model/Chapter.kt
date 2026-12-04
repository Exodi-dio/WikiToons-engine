package app.wikitoons.core.model

import java.math.BigDecimal
import java.time.Instant

data class Chapter(
    val id: String,
    val title: String,
    val number: BigDecimal?,
    val volume: Int? = null,
    val publishedAt: Instant? = null,
    val url: String,
)

data class ProviderChapters(
    val providerId: String,
    val chapters: List<Chapter>,
    val healthy: Boolean = true,
    val checkedAt: Instant,
)

data class ChapterSelection(
    val providerId: String,
    val chapters: List<Chapter>,
    val fellBack: Boolean,
)
