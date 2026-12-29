package eu.kanade.presentation.more.settings.screen

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.hippo.unifile.UniFile
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.data.StorageInfo
import eu.kanade.presentation.more.settings.widget.BasePreferenceWidget
import eu.kanade.presentation.more.settings.widget.PrefsHorizontalPadding
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.backup.create.BackupCreateWorker
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreWorker
import eu.kanade.tachiyomi.data.backup.telegram.TelegramBackupClient
import eu.kanade.tachiyomi.data.backup.telegram.TelegramBackupWorker
import eu.kanade.tachiyomi.data.backup.telegram.TelegramSecretStore
import eu.kanade.tachiyomi.data.export.LibraryExporter
import eu.kanade.tachiyomi.data.export.LibraryExporter.ExportOptions
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.launchOrToast
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.core.navigation.CreateBackupRoute
import mihon.core.navigation.HelpRoute
import mihon.core.navigation.HelpSection
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.RestoreBackupRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Help
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.storage.displayablePath
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.backup.service.TelegramBackupFrequency
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.TextButton
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.util.Locale

@Serializable
data object SettingsDataScreen : SearchableSettings {

    val restorePreferenceKeyString = MR.strings.label_backup

    const val HELP_URL = tachiyomi.core.common.Constants.URL_HELP

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.label_data_storage

    @Composable
    override fun RowScope.AppBarAction() {
        val navigator = LocalNavigator.current
        IconButton(onClick = { navigator.push(HelpRoute(HelpSection.BACKUP)) }) {
            Icon(
                imageVector = MaterialSymbols.AutoMirroredRounded.Help,
                contentDescription = stringResource(MR.strings.tracking_guide),
            )
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val backupPreferences = remember { context.appGraph.backupPreferences }
        val storagePreferences = remember { context.appGraph.storagePreferences }

        return listOf(
            getStorageLocationPref(storagePreferences = storagePreferences),
            Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.pref_storage_location_info)),

            getBackupAndRestoreGroup(backupPreferences = backupPreferences),
            getTelegramBackupGroup(backupPreferences = backupPreferences),
            getDataGroup(),
            getExportGroup(),
        )
    }

    @Composable
    fun storageLocationPicker(
        storageDirPref: tachiyomi.core.common.preference.Preference<String>,
    ): ManagedActivityResultLauncher<Uri?, Uri?> {
        val context = LocalContext.current

        return rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            if (uri != null) {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION

                // For some reason InkBook devices do not implement the SAF properly. Persistable URI grants do not
                // work. However, simply retrieving the URI and using it works fine for these devices. Access is not
                // revoked after the app is closed or the device is restarted.
                // This also holds for some Samsung devices. Thus, we simply execute inside of a try-catch block and
                // ignore the exception if it is thrown.
                try {
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                } catch (e: SecurityException) {
                    logcat(LogPriority.ERROR, e)
                    context.toast(MR.strings.file_picker_uri_permission_unsupported)
                }

                UniFile.fromUri(context, uri)?.let {
                    storageDirPref.set(it.uri.toString())
                }
            }
        }
    }

    @Composable
    fun storageLocationText(
        storageDirPref: tachiyomi.core.common.preference.Preference<String>,
    ): String {
        val context = LocalContext.current
        val storageDir by storageDirPref.collectAsState()

        if (storageDir == storageDirPref.defaultValue()) {
            return stringResource(MR.strings.no_location_set)
        }

        return remember(storageDir) {
            val file = UniFile.fromUri(context, storageDir.toUri())
            file?.displayablePath
        } ?: stringResource(MR.strings.invalid_location, storageDir)
    }

    @Composable
    private fun getStorageLocationPref(
        storagePreferences: StoragePreferences,
    ): Preference.PreferenceItem.TextPreference {
        val context = LocalContext.current
        val pickStorageLocation = storageLocationPicker(storagePreferences.baseStorageDirectory)

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(MR.strings.pref_storage_location),
            subtitle = storageLocationText(storagePreferences.baseStorageDirectory),
            onClick = { pickStorageLocation.launchOrToast(context, null) },
        )
    }

    @Composable
    private fun getBackupAndRestoreGroup(backupPreferences: BackupPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current
        val scope = rememberCoroutineScope()

        val lastAutoBackup by backupPreferences.lastAutoBackupTimestamp.collectAsState()

        val chooseBackup = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) {
            if (it == null) {
                context.toast(MR.strings.file_null_uri_error)
                return@rememberLauncherForActivityResult
            }

            try {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (e: SecurityException) {
                logcat(LogPriority.ERROR, e)
            }

            navigator.push(RestoreBackupRoute(it.toString()))
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_backup),
            preferenceItems = listOf(
                // Manual actions
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(restorePreferenceKeyString),
                ) {
                    BasePreferenceWidget(
                        subcomponent = {
                            MultiChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(intrinsicSize = IntrinsicSize.Min)
                                    .padding(horizontal = PrefsHorizontalPadding),
                            ) {
                                SegmentedButton(
                                    modifier = Modifier.fillMaxHeight(),
                                    checked = false,
                                    onCheckedChange = { navigator.push(CreateBackupRoute) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                ) {
                                    Text(stringResource(MR.strings.pref_create_backup))
                                }
                                SegmentedButton(
                                    modifier = Modifier.fillMaxHeight(),
                                    checked = false,
                                    onCheckedChange = {
                                        scope.launch {
                                            if (!BackupRestoreWorker.isRunning(context.workManager)) {
                                                if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                                                    context.toast(MR.strings.restore_miui_warning)
                                                }
                                                chooseBackup.launchOrToast(context, arrayOf("*/*"))
                                            } else {
                                                context.toast(MR.strings.restore_in_progress)
                                            }
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                ) {
                                    Text(stringResource(MR.strings.pref_restore_backup))
                                }
                            }
                        },
                    )
                },

                // Automatic backups
                Preference.PreferenceItem.ListPreference(
                    preference = backupPreferences.backupInterval,
                    entries = mapOf(
                        0 to stringResource(MR.strings.off),
                        6 to stringResource(MR.strings.update_6hour),
                        12 to stringResource(MR.strings.update_12hour),
                        24 to stringResource(MR.strings.update_24hour),
                        48 to stringResource(MR.strings.update_48hour),
                        168 to stringResource(MR.strings.update_weekly),
                    ),
                    title = stringResource(MR.strings.pref_backup_interval),
                    onValueChanged = {
                        BackupCreateWorker.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.InfoPreference(
                    stringResource(MR.strings.backup_info) + "\n\n" +
                        stringResource(MR.strings.last_auto_backup_info, relativeTimeSpanString(lastAutoBackup)),
                ),
            ),
        )
    }

    private sealed interface TelegramDialog {
        data object BotToken : TelegramDialog
        data object Passphrase : TelegramDialog
        data object ScheduleTime : TelegramDialog
    }

    @Composable
    private fun getTelegramBackupGroup(backupPreferences: BackupPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val telegramSecretStore = remember { context.appGraph.telegramSecretStore }
        val telegramBackupClient = remember { context.appGraph.telegramBackupClient }

        val tokenCiphertext by backupPreferences.telegramBotTokenCiphertext.collectAsState()
        val passphraseCiphertext by backupPreferences.telegramBackupPassphraseCiphertext.collectAsState()
        val chatId by backupPreferences.telegramChatId.collectAsState()
        val hour by backupPreferences.telegramBackupHour.collectAsState()
        val minute by backupPreferences.telegramBackupMinute.collectAsState()
        val lastTimestamp by backupPreferences.telegramLastBackupTimestamp.collectAsState()
        val lastStatus by backupPreferences.telegramLastBackupStatus.collectAsState()
        val isManualBackupRunning by remember {
            TelegramBackupWorker.observeManualRunning(context)
        }.collectAsState(initial = false)

        var isTestingSend by remember { mutableStateOf(false) }
        var activeDialog by remember { mutableStateOf<TelegramDialog?>(null) }

        activeDialog?.let { dialog ->
            when (dialog) {
                TelegramDialog.BotToken -> TelegramSecretDialog(
                    title = stringResource(MR.strings.telegram_bot_token),
                    info = stringResource(MR.strings.telegram_bot_token_dialog_info),
                    label = stringResource(MR.strings.telegram_bot_token_hint),
                    hasExisting = tokenCiphertext.isNotBlank(),
                    onSave = { value ->
                        telegramSecretStore.setBotToken(value)
                        context.toast(MR.strings.telegram_saved_toast)
                    },
                    onClear = {
                        telegramSecretStore.clearBotToken()
                        context.toast(MR.strings.telegram_saved_toast)
                    },
                    onDismiss = { activeDialog = null },
                )
                TelegramDialog.Passphrase -> TelegramSecretDialog(
                    title = stringResource(MR.strings.telegram_passphrase),
                    info = stringResource(MR.strings.telegram_passphrase_dialog_info),
                    label = stringResource(MR.strings.telegram_passphrase_hint),
                    hasExisting = passphraseCiphertext.isNotBlank(),
                    onSave = { value ->
                        telegramSecretStore.setPassphrase(value)
                        context.toast(MR.strings.telegram_saved_toast)
                    },
                    onClear = {
                        telegramSecretStore.clearPassphrase()
                        context.toast(MR.strings.telegram_saved_toast)
                    },
                    onDismiss = { activeDialog = null },
                )
                TelegramDialog.ScheduleTime -> TelegramTimePickerDialog(
                    initialHour = hour,
                    initialMinute = minute,
                    onConfirm = { pickedHour, pickedMinute ->
                        backupPreferences.telegramBackupHour.set(pickedHour)
                        backupPreferences.telegramBackupMinute.set(pickedMinute)
                        TelegramBackupWorker.setupTask(context)
                        context.toast(MR.strings.telegram_saved_toast)
                    },
                    onDismiss = { activeDialog = null },
                )
            }
        }

        val lastTimeLabel = if (lastTimestamp > 0L) {
            relativeTimeSpanString(lastTimestamp)
        } else {
            stringResource(MR.strings.telegram_status_never)
        }
        val statusLabel = lastStatus.ifBlank { stringResource(MR.strings.telegram_status_idle) }
        val formattedTime = remember(hour, minute) {
            String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.telegram_backup_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = backupPreferences.telegramBackupEnabled,
                    title = stringResource(MR.strings.telegram_backup_enable),
                    subtitle = stringResource(MR.strings.telegram_backup_enable_summary),
                    onValueChanged = { enabled ->
                        backupPreferences.telegramBackupEnabled.set(enabled)
                        TelegramBackupWorker.setupTask(context)
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.telegram_bot_token),
                    subtitle = if (tokenCiphertext.isNotBlank()) {
                        stringResource(MR.strings.telegram_bot_token_set)
                    } else {
                        stringResource(MR.strings.telegram_bot_token_unset)
                    },
                    onClick = { activeDialog = TelegramDialog.BotToken },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = backupPreferences.telegramChatId,
                    title = stringResource(MR.strings.telegram_chat_id),
                    subtitle = chatId.ifBlank { stringResource(MR.strings.telegram_chat_id_unset) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.telegram_passphrase),
                    subtitle = if (passphraseCiphertext.isNotBlank()) {
                        stringResource(MR.strings.telegram_passphrase_set)
                    } else {
                        stringResource(MR.strings.telegram_passphrase_unset)
                    },
                    onClick = { activeDialog = TelegramDialog.Passphrase },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = backupPreferences.telegramBackupFrequency,
                    entries = mapOf(
                        TelegramBackupFrequency.DAILY to stringResource(MR.strings.telegram_freq_daily),
                        TelegramBackupFrequency.WEEKLY to stringResource(MR.strings.telegram_freq_weekly),
                    ),
                    title = stringResource(MR.strings.telegram_frequency),
                    onValueChanged = { freq ->
                        backupPreferences.telegramBackupFrequency.set(freq)
                        TelegramBackupWorker.setupTask(context)
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.telegram_schedule_time),
                    subtitle = formattedTime,
                    onClick = { activeDialog = TelegramDialog.ScheduleTime },
                ),
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.telegram_backup_now),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PrefsHorizontalPadding, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            enabled = !isTestingSend && !isManualBackupRunning,
                            onClick = {
                                val token = telegramSecretStore.getBotToken().orEmpty()
                                val targetChat = backupPreferences.telegramChatId.get().trim()
                                scope.launch {
                                    isTestingSend = true
                                    when (val res = telegramBackupClient.testConnection(token, targetChat)) {
                                        TelegramBackupClient.SendResult.Success -> {
                                            context.toast(MR.strings.telegram_test_success)
                                        }
                                        is TelegramBackupClient.SendResult.RetryableError -> {
                                            context.toast(
                                                context.stringResource(MR.strings.telegram_test_failed, res.message),
                                            )
                                        }
                                        is TelegramBackupClient.SendResult.PermanentError -> {
                                            context.toast(
                                                context.stringResource(MR.strings.telegram_test_failed, res.message),
                                            )
                                        }
                                    }
                                    isTestingSend = false
                                }
                            },
                        ) {
                            if (isTestingSend) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(stringResource(MR.strings.telegram_test_send))
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = !isManualBackupRunning && !isTestingSend,
                            onClick = {
                                if (!telegramSecretStore.hasBotToken() ||
                                    backupPreferences.telegramChatId.get().isBlank()
                                ) {
                                    context.toast(MR.strings.telegram_status_missing_config)
                                    return@Button
                                }
                                TelegramBackupWorker.runNow(context)
                                context.toast(MR.strings.telegram_backup_enqueued)
                            },
                        ) {
                            if (isManualBackupRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(MR.strings.telegram_backup_running))
                            } else {
                                Text(stringResource(MR.strings.telegram_backup_now))
                            }
                        }
                    }
                },
                Preference.PreferenceItem.InfoPreference(
                    stringResource(MR.strings.telegram_backup_status_line, lastTimeLabel, statusLabel) +
                        "\n\n" +
                        stringResource(MR.strings.telegram_backup_info),
                ),
            ),
        )
    }

    @Composable
    private fun TelegramSecretDialog(
        title: String,
        info: String,
        label: String,
        hasExisting: Boolean,
        onSave: (String) -> Unit,
        onClear: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        val textState = rememberTextFieldState()
        var hidden by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    Text(
                        text = info,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedSecureTextField(
                        modifier = Modifier.fillMaxWidth(),
                        state = textState,
                        label = { Text(label) },
                        trailingIcon = {
                            IconButton(onClick = { hidden = !hidden }) {
                                Icon(
                                    imageVector = if (hidden) {
                                        MaterialSymbols.RoundedFilled.Visibility
                                    } else {
                                        MaterialSymbols.RoundedFilled.VisibilityOff
                                    },
                                    contentDescription = null,
                                )
                            }
                        },
                        textObfuscationMode = if (hidden) {
                            TextObfuscationMode.Hidden
                        } else {
                            TextObfuscationMode.Visible
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hasExisting) {
                        TextButton(
                            onClick = {
                                onClear()
                                onDismiss()
                            },
                        ) {
                            Text(stringResource(MR.strings.telegram_action_clear))
                        }
                    }
                    TextButton(
                        enabled = textState.text.isNotBlank(),
                        onClick = {
                            onSave(textState.text.toString())
                            onDismiss()
                        },
                    ) {
                        Text(stringResource(MR.strings.action_save))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(MR.strings.action_cancel))
                }
            },
        )
    }

    @Composable
    private fun TelegramTimePickerDialog(
        initialHour: Int,
        initialMinute: Int,
        onConfirm: (Int, Int) -> Unit,
        onDismiss: () -> Unit,
    ) {
        val state = rememberTimePickerState(
            initialHour = initialHour.coerceIn(0, 23),
            initialMinute = initialMinute.coerceIn(0, 59),
            is24Hour = true,
        )

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(MR.strings.telegram_schedule_time)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm(state.hour, state.minute)
                        onDismiss()
                    },
                ) {
                    Text(stringResource(MR.strings.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(MR.strings.action_cancel))
                }
            },
        )
    }

    @Composable
    private fun getDataGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val libraryPreferences = remember { context.appGraph.libraryPreferences }

        val chapterCache = remember { context.appGraph.chapterCache }
        var cacheReadableSizeSema by remember { mutableIntStateOf(0) }
        val cacheReadableSize by produceState("", cacheReadableSizeSema) {
            value = chapterCache.readableSize()
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_storage_usage),
            preferenceItems = listOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_storage_usage),
                ) {
                    BasePreferenceWidget(
                        subcomponent = {
                            StorageInfo(
                                modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                            )
                        },
                    )
                },

                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_clear_chapter_cache),
                    subtitle = stringResource(MR.strings.used_cache, cacheReadableSize),
                    onClick = {
                        scope.launch {
                            try {
                                val deletedFiles = chapterCache.clear()
                                context.toast(
                                    context.pluralStringResource(MR.plurals.cache_deleted, deletedFiles, deletedFiles),
                                )
                                cacheReadableSizeSema++
                            } catch (e: Exception) {
                                if (e is CancellationException) throw e
                                logcat(LogPriority.ERROR, e)
                                context.toast(MR.strings.cache_delete_error)
                            }
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.autoClearChapterCache,
                    title = stringResource(MR.strings.pref_auto_clear_chapter_cache),
                ),
            ),
        )
    }

    @Composable
    private fun getExportGroup(): Preference.PreferenceGroup {
        var showDialog by remember { mutableStateOf(false) }
        var exportOptions by remember {
            mutableStateOf(
                ExportOptions(
                    includeTitle = true,
                    includeAuthor = true,
                    includeArtist = true,
                ),
            )
        }

        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val getFavorites = remember { context.appGraph.getFavorites }
        var favorites by remember { mutableStateOf<List<Manga>>(emptyList()) }
        LaunchedEffect(Unit) {
            favorites = getFavorites.await()
        }

        val saveFileLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            uri?.let {
                scope.launch {
                    LibraryExporter.exportToCsv(
                        context = context,
                        uri = it,
                        favorites = favorites,
                        options = exportOptions,
                        onExportComplete = {
                            scope.launch(Dispatchers.Main) {
                                context.toast(MR.strings.library_exported)
                            }
                        },
                    )
                }
            }
        }

        if (showDialog) {
            ColumnSelectionDialog(
                options = exportOptions,
                onConfirm = { options ->
                    exportOptions = options
                    saveFileLauncher.launchOrToast(context, "zomics_library.csv")
                },
                onDismissRequest = { showDialog = false },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.export),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.library_list),
                    onClick = { showDialog = true },
                ),
            ),
        )
    }

    @Composable
    private fun ColumnSelectionDialog(
        options: ExportOptions,
        onConfirm: (ExportOptions) -> Unit,
        onDismissRequest: () -> Unit,
    ) {
        var titleSelected by remember { mutableStateOf(options.includeTitle) }
        var authorSelected by remember { mutableStateOf(options.includeAuthor) }
        var artistSelected by remember { mutableStateOf(options.includeArtist) }

        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = {
                Text(text = stringResource(MR.strings.migration_dialog_what_to_include))
            },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = titleSelected,
                            onCheckedChange = { checked ->
                                titleSelected = checked
                                if (!checked) {
                                    authorSelected = false
                                    artistSelected = false
                                }
                            },
                        )
                        Text(text = stringResource(MR.strings.title))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = authorSelected,
                            onCheckedChange = { authorSelected = it },
                            enabled = titleSelected,
                        )
                        Text(text = stringResource(MR.strings.author))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = artistSelected,
                            onCheckedChange = { artistSelected = it },
                            enabled = titleSelected,
                        )
                        Text(text = stringResource(MR.strings.artist))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirm(
                            ExportOptions(
                                includeTitle = titleSelected,
                                includeAuthor = authorSelected,
                                includeArtist = artistSelected,
                            ),
                        )
                        onDismissRequest()
                    },
                ) {
                    Text(text = stringResource(MR.strings.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(MR.strings.action_cancel))
                }
            },
        )
    }
}
