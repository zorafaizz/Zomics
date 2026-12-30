package eu.kanade.tachiyomi.core.security

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

@Inject
@SingleIn(AppScope::class)
class ZoraLockPreferences(
    internal val preferenceStore: PreferenceStore,
) {
    val zoraLockEnabled: Preference<Boolean> = preferenceStore.getBoolean("zomics_lock_enabled", false)

    // Stored under appStateKey so salted hashes are excluded from all backups.
    val zoraLockPasscodeHash: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("zomics_lock_passcode_hash"),
        "",
    )

    val zoraLockDecoyPasscodeHash: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("zomics_lock_decoy_passcode_hash"),
        "",
    )

    internal val zoraLockV2Migrated: Preference<Boolean> = preferenceStore.getBoolean(
        Preference.appStateKey("zomics_lock_v2_migrated"),
        false,
    )

    val zoraLockAutoLockOnPause: Preference<Boolean> = preferenceStore.getBoolean("zomics_lock_autolock", true)

    val zoraLockHideNsfwExtensions: Preference<Boolean> = preferenceStore.getBoolean(
        "zomics_lock_hide_nsfw_extensions",
        true,
    )

    val zoraLockCategories: Preference<Set<String>> = preferenceStore.getStringSet("zomics_lock_categories", emptySet())

    val zoraLockMangaIds: Preference<Set<String>> = preferenceStore.getStringSet("zomics_lock_manga_ids", emptySet())

    val zoraLockFlipToPanic: Preference<Boolean> = preferenceStore.getBoolean("zomics_lock_flip_to_panic", true)

    val zoraLockBlockTrackerSync: Preference<Boolean> = preferenceStore.getBoolean("zomics_lock_block_trackers", true)

    val zoraLockScrubThumbnailsOnLock: Preference<Boolean> = preferenceStore.getBoolean(
        "zomics_lock_scrub_thumbnails",
        true,
    )

    internal val legacyEnabled: Preference<Boolean> = preferenceStore.getBoolean("zora_lock_enabled", false)
    internal val legacyMangaIds: Preference<Set<String>> = preferenceStore.getStringSet(
        "zora_lock_manga_ids",
        emptySet(),
    )
    internal val legacyCategories: Preference<Set<String>> = preferenceStore.getStringSet(
        "zora_lock_categories",
        emptySet(),
    )
    internal val legacyPasscodeHash: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("zora_lock_passcode_hash"),
        "",
    )
    internal val legacyDecoyPasscodeHash: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("zora_lock_decoy_passcode_hash"),
        "",
    )
    internal val legacyPasscode: Preference<String> = preferenceStore.getString("zora_lock_passcode", "")
    internal val legacyDecoyPasscode: Preference<String> = preferenceStore.getString("zora_lock_decoy_passcode", "")
}
