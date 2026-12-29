package eu.kanade.tachiyomi.data.backup.telegram

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.net.toUri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreWorker
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.cancelNotification
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import logcat.LogPriority
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.core.metro.metroGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.i18n.MR
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class TelegramBackupWorker(
    private val context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject
    private lateinit var backupCreatorFactory: BackupCreator.Factory

    @Inject
    private lateinit var telegramBackupClient: TelegramBackupClient

    @Inject
    private lateinit var telegramSecretStore: TelegramSecretStore

    @Inject
    private lateinit var backupPreferences: BackupPreferences

    @Inject
    private lateinit var timeZoneContext: TimeZoneContext

    @Inject
    private lateinit var notifier: BackupNotifier

    override suspend fun doWork(): Result {
        graph.inject(this)

        val isManual = inputData.getBoolean(KEY_IS_MANUAL, false)
        if (!isManual && !backupPreferences.telegramBackupEnabled.get()) {
            return Result.success()
        }

        if (BackupRestoreWorker.isRunning(context.workManager)) {
            return Result.retry()
        }

        val botToken = telegramSecretStore.getBotToken()
        val chatId = backupPreferences.telegramChatId.get().trim()
        if (botToken.isNullOrBlank() || chatId.isEmpty()) {
            val message = context.stringResource(MR.strings.telegram_status_missing_config)
            backupPreferences.telegramLastBackupStatus.set(message)
            if (isManual) notifier.showTelegramBackupError(message)
            return Result.failure()
        }

        setForegroundSafely()

        val stagingDir = File(context.cacheDir, "telegram_backup").apply { mkdirs() }
        val fileName = BackupCreator.getFilename(timeZoneContext.currentTimeZone())
        val stagingFile = File(stagingDir, fileName)

        return try {
            withContext(Dispatchers.IO) {
                backupCreatorFactory.create(isAutoBackup = true)
                    .backup(stagingFile.toUri(), BackupOptions(), isTelegramBackup = true)
            }

            val caption = buildString {
                append("ZoMics v${BuildConfig.VERSION_NAME} • $fileName")
                append('\n')
                append(context.stringResource(MR.strings.telegram_caption_note))
            }

            when (
                val result = telegramBackupClient.sendBackupDocument(
                    botToken,
                    chatId,
                    stagingFile,
                    fileName,
                    caption,
                )
            ) {
                TelegramBackupClient.SendResult.Success -> {
                    backupPreferences.telegramLastBackupTimestamp.set(Clock.System.now().toEpochMilliseconds())
                    backupPreferences.telegramLastBackupStatus.set(
                        context.stringResource(MR.strings.telegram_status_success),
                    )
                    if (isManual) notifier.showTelegramBackupComplete(fileName)
                    Result.success()
                }
                is TelegramBackupClient.SendResult.RetryableError -> {
                    val status = context.stringResource(MR.strings.telegram_status_retry, result.message)
                    backupPreferences.telegramLastBackupStatus.set(status)
                    Result.retry()
                }
                is TelegramBackupClient.SendResult.PermanentError -> {
                    val status = context.stringResource(MR.strings.telegram_status_failed, result.message)
                    backupPreferences.telegramLastBackupStatus.set(status)
                    if (isManual) notifier.showTelegramBackupError(result.message)
                    Result.failure()
                }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR) { "Telegram backup failed (${e::class.simpleName})" }
            val errorMsg = e.message?.take(200) ?: e::class.simpleName.orEmpty()
            backupPreferences.telegramLastBackupStatus.set(
                context.stringResource(MR.strings.telegram_status_failed, errorMsg),
            )
            if (isManual) notifier.showTelegramBackupError(errorMsg)
            Result.failure()
        } finally {
            stagingFile.delete()
            context.cancelNotification(Notifications.ID_TELEGRAM_BACKUP_PROGRESS)
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_TELEGRAM_BACKUP_PROGRESS,
            notifier.showTelegramBackupProgress().build(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    companion object {
        private const val TAG_PERIODIC = "TelegramAutoBackup"
        private const val TAG_MANUAL = "TelegramManualBackup"
        private const val KEY_IS_MANUAL = "is_manual"

        fun setupTask(context: Context) {
            val prefs = context.appGraph.backupPreferences
            if (!prefs.telegramBackupEnabled.get()) {
                context.workManager.cancelUniqueWork(TAG_PERIODIC)
                return
            }

            val frequency = prefs.telegramBackupFrequency.get()
            val hour = prefs.telegramBackupHour.get().coerceIn(0, 23)
            val minute = prefs.telegramBackupMinute.get().coerceIn(0, 59)
            val timeZone = context.appGraph.timeZoneContext.currentTimeZone()
            val initialDelayMs = calculateInitialDelayMillis(
                nowEpochMillis = Clock.System.now().toEpochMilliseconds(),
                targetHour = hour,
                targetMinute = minute,
                timeZone = timeZone,
            )

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<TelegramBackupWorker>(
                frequency.repeatIntervalDays,
                TimeUnit.DAYS,
                15,
                TimeUnit.MINUTES,
            )
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .addTag(TAG_PERIODIC)
                .setInputData(workDataOf(KEY_IS_MANUAL to false))
                .build()

            context.workManager.enqueueUniquePeriodicWork(
                TAG_PERIODIC,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun runNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<TelegramBackupWorker>()
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .addTag(TAG_MANUAL)
                .setInputData(workDataOf(KEY_IS_MANUAL to true))
                .build()

            context.workManager.enqueueUniqueWork(
                TAG_MANUAL,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun observeManualRunning(context: Context): Flow<Boolean> {
            return context.workManager.getWorkInfosForUniqueWorkFlow(TAG_MANUAL).map { infos ->
                infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
            }
        }

        internal fun calculateInitialDelayMillis(
            nowEpochMillis: Long,
            targetHour: Int,
            targetMinute: Int,
            timeZone: TimeZone,
        ): Long {
            val nowInstant = Instant.fromEpochMilliseconds(nowEpochMillis)
            val nowLocal = nowInstant.toLocalDateTime(timeZone)
            val todayTarget = LocalDateTime(
                year = nowLocal.year,
                month = nowLocal.month,
                day = nowLocal.day,
                hour = targetHour.coerceIn(0, 23),
                minute = targetMinute.coerceIn(0, 59),
                second = 0,
                nanosecond = 0,
            ).toInstant(timeZone)

            val scheduledInstant = if (todayTarget > nowInstant) {
                todayTarget
            } else {
                val tomorrowLocal = (nowInstant + 1.days).toLocalDateTime(timeZone)
                LocalDateTime(
                    year = tomorrowLocal.year,
                    month = tomorrowLocal.month,
                    day = tomorrowLocal.day,
                    hour = targetHour.coerceIn(0, 23),
                    minute = targetMinute.coerceIn(0, 59),
                    second = 0,
                    nanosecond = 0,
                ).toInstant(timeZone)
            }
            return (scheduledInstant - nowInstant).inWholeMilliseconds.coerceAtLeast(0L)
        }
    }
}
