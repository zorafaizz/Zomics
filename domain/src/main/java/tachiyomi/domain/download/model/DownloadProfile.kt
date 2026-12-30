package tachiyomi.domain.download.model

enum class DownloadCompressionFormat {
    WEBP,
    JPEG,
}

enum class DownloadProfile(
    val parallelSourceLimit: Int,
    val parallelPageLimit: Int,
    val saveChaptersAsCBZ: Boolean,
    val compressDownloadedImages: Boolean,
    val compressionQuality: Int,
    val smartRateLimitPrevention: Boolean,
) {
    SAVER(
        parallelSourceLimit = 2,
        parallelPageLimit = 2,
        saveChaptersAsCBZ = true,
        compressDownloadedImages = true,
        compressionQuality = 70,
        smartRateLimitPrevention = true,
    ),
    BALANCED(
        parallelSourceLimit = 4,
        parallelPageLimit = 4,
        saveChaptersAsCBZ = true,
        compressDownloadedImages = false,
        compressionQuality = 80,
        smartRateLimitPrevention = true,
    ),
    TURBO(
        parallelSourceLimit = 6,
        parallelPageLimit = 8,
        saveChaptersAsCBZ = true,
        compressDownloadedImages = false,
        compressionQuality = 85,
        smartRateLimitPrevention = true,
    ),
    ;

    companion object {
        fun fromPreference(value: String): DownloadProfile {
            return entries.firstOrNull { it.name == value } ?: BALANCED
        }
    }
}
