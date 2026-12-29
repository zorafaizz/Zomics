package eu.kanade.presentation.more.settings.screen.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.ViewModel
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.WarningBanner
import eu.kanade.tachiyomi.data.backup.create.BackupCreateWorker
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.create.BackupOptions
import eu.kanade.tachiyomi.data.backup.telegram.TelegramSecretStore
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.launchOrToast
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.LabeledCheckbox
import tachiyomi.presentation.core.components.LazyColumnWithAction
import tachiyomi.presentation.core.components.SectionCard
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun CreateBackupScreen() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<CreateBackupViewModel>()
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()

    val hasTelegramToken = remember { viewModel.hasTelegramToken() }
    val savedPassphrase = remember { viewModel.savedTelegramPassphrase().orEmpty() }
    var includeTelegramToken by remember { mutableStateOf(hasTelegramToken && savedPassphrase.isNotEmpty()) }
    val passphraseState = rememberTextFieldState(initialText = savedPassphrase)
    var hidePassphrase by remember { mutableStateOf(true) }

    val chooseBackupDir = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/*"),
    ) {
        if (it != null) {
            context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            val effectivePassphrase = if (includeTelegramToken && state.options.appSettings) {
                passphraseState.text.toString().takeIf { p -> p.isNotEmpty() }
            } else {
                null
            }
            viewModel.createBackup(context, it, effectivePassphrase)
            navigator.pop()
        }
    }

    Scaffold(
        topBar = {
            AppBar(
                title = stringResource(MR.strings.pref_create_backup),
                navigateUp = navigator::pop,
                scrollBehavior = it,
            )
        },
    ) { contentPadding ->
        LazyColumnWithAction(
            contentPadding = contentPadding,
            actionLabel = stringResource(MR.strings.action_create),
            actionEnabled = state.options.canCreate() &&
                !(includeTelegramToken && state.options.appSettings && passphraseState.text.isEmpty()),
            onClickAction = {
                scope.launch {
                    if (!BackupCreateWorker.isManualJobRunning(context)) {
                        val timeZone = context.appGraph.timeZoneContext.currentTimeZone()
                        chooseBackupDir.launchOrToast(context, BackupCreator.getFilename(timeZone))
                    } else {
                        context.toast(MR.strings.backup_in_progress)
                    }
                }
            },
        ) {
            if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                item {
                    WarningBanner(MR.strings.restore_miui_warning)
                }
            }

            item {
                SectionCard(MR.strings.label_library) {
                    Options(BackupOptions.libraryOptions, state, viewModel)
                }
            }

            item {
                SectionCard(MR.strings.label_settings) {
                    Options(BackupOptions.settingsOptions, state, viewModel)
                }
            }

            if (hasTelegramToken && state.options.appSettings) {
                item {
                    SectionCard(MR.strings.telegram_backup_group) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = MaterialTheme.padding.medium,
                                    vertical = MaterialTheme.padding.small,
                                ),
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(MR.strings.telegram_create_include_token),
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = includeTelegramToken,
                                    onCheckedChange = { includeTelegramToken = it },
                                )
                            }

                            if (includeTelegramToken) {
                                OutlinedSecureTextField(
                                    modifier = Modifier.fillMaxWidth(),
                                    state = passphraseState,
                                    label = { Text(stringResource(MR.strings.telegram_create_passphrase_label)) },
                                    trailingIcon = {
                                        IconButton(onClick = { hidePassphrase = !hidePassphrase }) {
                                            Icon(
                                                imageVector = if (hidePassphrase) {
                                                    MaterialSymbols.RoundedFilled.Visibility
                                                } else {
                                                    MaterialSymbols.RoundedFilled.VisibilityOff
                                                },
                                                contentDescription = null,
                                            )
                                        }
                                    },
                                    textObfuscationMode = if (hidePassphrase) {
                                        TextObfuscationMode.Hidden
                                    } else {
                                        TextObfuscationMode.Visible
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done,
                                    ),
                                    isError = passphraseState.text.isEmpty(),
                                )
                                if (passphraseState.text.isEmpty()) {
                                    Text(
                                        text = stringResource(MR.strings.telegram_create_passphrase_empty_warn),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }

                            Text(
                                text = stringResource(MR.strings.telegram_create_passphrase_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Options(
    options: List<BackupOptions.Entry>,
    state: CreateBackupViewModel.State,
    model: CreateBackupViewModel,
) {
    options.forEach { option ->
        LabeledCheckbox(
            label = stringResource(option.label),
            checked = option.getter(state.options),
            onCheckedChange = {
                model.toggle(option.setter, it)
            },
            enabled = option.enabled(state.options),
        )
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class CreateBackupViewModel(
    private val telegramSecretStore: TelegramSecretStore,
) : ViewModel() {

    val state: StateFlow<CreateBackupViewModel.State>
        field = MutableStateFlow<CreateBackupViewModel.State>(State())

    fun hasTelegramToken(): Boolean = telegramSecretStore.hasBotToken()

    fun savedTelegramPassphrase(): String? = telegramSecretStore.getPassphrase()

    fun toggle(setter: (BackupOptions, Boolean) -> BackupOptions, enabled: Boolean) {
        state.update {
            it.copy(
                options = setter(it.options, enabled),
            )
        }
    }

    fun createBackup(context: Context, uri: Uri, telegramPassphrase: String?) {
        telegramSecretStore.setPendingCreatePassphrase(telegramPassphrase)
        BackupCreateWorker.startNow(context, uri, state.value.options)
    }

    @Immutable
    data class State(
        val options: BackupOptions = BackupOptions(),
    )
}
