package app.wikitoons.core.model

enum class MappingStatus {
    AUTOMATIC,
    VERIFIED,
    NEEDS_REVIEW,
}

data class ProviderMapping(
    val seriesId: String,
    val providerId: String,
    val providerSeriesId: String,
    val providerPath: String = "",
    val publicUrl: String = "",
    val coverUrl: String? = null,
    val confidence: Float,
    val status: MappingStatus,
)
