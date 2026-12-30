package tachiyomi.domain.download.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.domain.download.model.DownloadCompressionFormat
import tachiyomi.domain.download.model.DownloadProfile

@Inject
@SingleIn(AppScope::class)
class DownloadPreferences(
    preferenceStore: PreferenceStore,
) {

    val downloadOnlyOverWifi: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_download_only_over_wifi_key",
        true,
    )

    val saveChaptersAsCBZ: Preference<Boolean> = preferenceStore.getBoolean("save_chapter_as_cbz", true)

    val compressDownloadedImages: Preference<Boolean> = preferenceStore.getBoolean(
        "compress_downloaded_images",
        false,
    )

    val downloadCompressionQuality: Preference<Int> = preferenceStore.getInt(
        "download_compression_quality",
        75,
    )

    val downloadCompressionFormat: Preference<DownloadCompressionFormat> = preferenceStore.getEnum(
        "download_compression_format",
        DownloadCompressionFormat.WEBP,
    )

    val smartRateLimitPrevention: Preference<Boolean> = preferenceStore.getBoolean(
        "smart_rate_limit_prevention",
        true,
    )

    val activeDownloadProfile: Preference<String> = preferenceStore.getString(
        "active_download_profile",
        DownloadProfile.BALANCED.name,
    )

    val lastDiagnosticsTimestampMs: Preference<Long> = preferenceStore.getLong(
        "last_diagnostics_timestamp_ms",
        0L,
    )

    val lastDiagnosticsSpeedMbps: Preference<Float> = preferenceStore.getFloat(
        "last_diagnostics_speed_mbps",
        0f,
    )

    val lastDiagnosticsLatencyMs: Preference<Int> = preferenceStore.getInt(
        "last_diagnostics_latency_ms",
        0,
    )

    val lastDiagnosticsSamples: Preference<String> = preferenceStore.getString(
        "last_diagnostics_samples",
        "",
    )

    fun applyProfile(profile: DownloadProfile) {
        parallelSourceLimit.set(profile.parallelSourceLimit)
        parallelPageLimit.set(profile.parallelPageLimit)
        saveChaptersAsCBZ.set(profile.saveChaptersAsCBZ)
        compressDownloadedImages.set(profile.compressDownloadedImages)
        downloadCompressionQuality.set(profile.compressionQuality)
        smartRateLimitPrevention.set(profile.smartRateLimitPrevention)
        activeDownloadProfile.set(profile.name)
    }

    val autoDownloadWhileReading: Preference<Int> = preferenceStore.getInt("auto_download_while_reading", 0)

    val removeAfterReadSlots: Preference<Int> = preferenceStore.getInt("remove_after_read_slots", -1)

    val removeAfterMarkedAsRead: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_remove_after_marked_as_read_key",
        false,
    )

    val removeBookmarkedChapters: Preference<Boolean> = preferenceStore.getBoolean("pref_remove_bookmarked", false)

    val removeExcludeCategories: Preference<Set<String>> = preferenceStore.getStringSet(
        REMOVE_EXCLUDE_CATEGORIES_PREF_KEY,
        emptySet(),
    )

    val downloadNewChapters: Preference<Boolean> = preferenceStore.getBoolean("download_new", false)

    val downloadNewChapterCategories: Preference<Set<String>> = preferenceStore.getStringSet(
        DOWNLOAD_NEW_CATEGORIES_PREF_KEY,
        emptySet(),
    )

    val downloadNewChapterCategoriesExclude: Preference<Set<String>> = preferenceStore.getStringSet(
        DOWNLOAD_NEW_CATEGORIES_EXCLUDE_PREF_KEY,
        emptySet(),
    )

    val downloadNewUnreadChaptersOnly: Preference<Boolean> = preferenceStore.getBoolean(
        "download_new_unread_chapters_only",
        false,
    )

    val parallelSourceLimit: Preference<Int> = preferenceStore.getInt("download_parallel_source_limit", 5)

    val parallelPageLimit: Preference<Int> = preferenceStore.getInt("download_parallel_page_limit", 5)

    companion object {
        private const val REMOVE_EXCLUDE_CATEGORIES_PREF_KEY = "remove_exclude_categories"
        private const val DOWNLOAD_NEW_CATEGORIES_PREF_KEY = "download_new_categories"
        private const val DOWNLOAD_NEW_CATEGORIES_EXCLUDE_PREF_KEY = "download_new_categories_exclude"
        val categoryPreferenceKeys = setOf(
            REMOVE_EXCLUDE_CATEGORIES_PREF_KEY,
            DOWNLOAD_NEW_CATEGORIES_PREF_KEY,
            DOWNLOAD_NEW_CATEGORIES_EXCLUDE_PREF_KEY,
        )
    }
}
