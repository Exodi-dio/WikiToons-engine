package app.wikitoons.core.chapter

interface EditionCache {
    suspend fun readEdition(seriesId: String, maxAgeMs: Long): EditionResult?
    suspend fun writeEdition(seriesId: String, edition: EditionResult)
}
