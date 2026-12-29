package tachiyomi.domain.backup.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum

@Inject
@SingleIn(AppScope::class)
class BackupPreferences(
    preferenceStore: PreferenceStore,
) {

    val backupInterval: Preference<Int> = preferenceStore.getInt("backup_interval", 12)

    val lastAutoBackupTimestamp: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("last_auto_backup_timestamp"),
        0L,
    )

    val telegramBackupEnabled: Preference<Boolean> = preferenceStore.getBoolean(
        "telegram_backup_enabled",
        false,
    )

    val telegramChatId: Preference<String> = preferenceStore.getString(
        "telegram_chat_id",
        "",
    )

    val telegramBackupFrequency: Preference<TelegramBackupFrequency> = preferenceStore.getEnum(
        "telegram_backup_frequency",
        TelegramBackupFrequency.DAILY,
    )

    val telegramBackupHour: Preference<Int> = preferenceStore.getInt("telegram_backup_hour", 2)

    val telegramBackupMinute: Preference<Int> = preferenceStore.getInt("telegram_backup_minute", 0)

    // Keystore-encrypted ciphertexts and status flags are strictly local and never exported to backups.
    val telegramBotTokenCiphertext: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("telegram_bot_token_enc"),
        "",
    )

    val telegramBackupPassphraseCiphertext: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("telegram_backup_passphrase_enc"),
        "",
    )

    val telegramLastBackupTimestamp: Preference<Long> = preferenceStore.getLong(
        Preference.appStateKey("telegram_last_backup_timestamp"),
        0L,
    )

    val telegramLastBackupStatus: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("telegram_last_backup_status"),
        "",
    )
}

enum class TelegramBackupFrequency(val repeatIntervalDays: Long) {
    DAILY(1L),
    WEEKLY(7L),
}
