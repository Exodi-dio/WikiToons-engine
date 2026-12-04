package app.wikitoons.core.chapter

import app.wikitoons.core.model.ChapterSelection
import app.wikitoons.core.model.ProviderChapters
import app.wikitoons.core.provider.ProviderPortfolio

class ChapterCoordinator {
    fun select(preferredProviderId: String?, providers: List<ProviderChapters>): ChapterSelection? {
        val usable = providers.filter { it.healthy && it.chapters.isNotEmpty() }
            .map { it.copy(chapters = ChapterNormalizer.normalize(it.chapters)) }
        if (usable.isEmpty()) return null

        val largest = usable.maxOf { it.chapters.size }
        val preferred = usable.firstOrNull { it.providerId == preferredProviderId }
        val selected = if (preferred != null && preferred.chapters.size >= largest * 0.9) {
            preferred
        } else {
            usable.maxWithOrNull(
                compareBy<ProviderChapters> { it.chapters.size }
                    .thenBy { provider ->
                        provider.chapters.maxOfOrNull { chapter ->
                            chapter.publishedAt?.toEpochMilli() ?: Long.MIN_VALUE
                        } ?: Long.MIN_VALUE
                    }
                    .thenBy { ProviderPortfolio.get(it.providerId)?.priority ?: 0 },
            )!!
        }
        return ChapterSelection(
            providerId = selected.providerId,
            chapters = selected.chapters,
            fellBack = preferredProviderId != null && selected.providerId != preferredProviderId,
        )
    }
}
