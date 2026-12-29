package eu.kanade.presentation.more.settings.screen

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.core.security.PrivacyPreferences
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.core.security.ZoraLockManager
import eu.kanade.tachiyomi.core.security.ZoraLockManager.PasscodeSetupError
import eu.kanade.tachiyomi.core.security.ZoraLockPreferences
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.isAuthenticationSupported
import eu.kanade.tachiyomi.util.system.telemetryIncluded
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Serializable
data object SettingsSecurityScreen : SearchableSettings {

    private sealed interface ZoraLockDialog {
        data class Setup(val enableOnSave: Boolean) : ZoraLockDialog
        data object ChangePrimary : ZoraLockDialog
        data object ChangeDecoy : ZoraLockDialog
    }

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_security

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val securityPreferences = remember { context.appGraph.securityPreferences }
        val privacyPreferences = remember { context.appGraph.privacyPreferences }
        val zoraLockPreferences = remember { context.appGraph.zoraLockPreferences }
        val zoraLockManager = remember { context.appGraph.zoraLockManager }

        var activeDialog by remember { mutableStateOf<ZoraLockDialog?>(null) }
        activeDialog?.let { dialog ->
            ZoraLockPasscodeDialog(
                dialog = dialog,
                zoraLockManager = zoraLockManager,
                context = context,
                onDismissRequest = { activeDialog = null },
            )
        }

        return buildList(3) {
            add(
                getZoraLockGroup(
                    zoraLockPreferences = zoraLockPreferences,
                    zoraLockManager = zoraLockManager,
                    onOpenDialog = { activeDialog = it },
                ),
            )
            add(getSecurityGroup(securityPreferences))
            if (!telemetryIncluded) return@buildList
            add(getFirebaseGroup(privacyPreferences))
        }
    }

    @Composable
    private fun getZoraLockGroup(
        zoraLockPreferences: ZoraLockPreferences,
        zoraLockManager: ZoraLockManager,
        onOpenDialog: (ZoraLockDialog) -> Unit,
    ): Preference.PreferenceGroup {
        val isEnabled by zoraLockPreferences.zoraLockEnabled.collectAsState()
        val primaryHash by zoraLockPreferences.zoraLockPasscodeHash.collectAsState()
        val decoyHash by zoraLockPreferences.zoraLockDecoyPasscodeHash.collectAsState()
        val hasConfiguredPasscodes = primaryHash.isNotBlank() && decoyHash.isNotBlank()
        val isUnlocked by zoraLockManager.isAlterUnlocked.collectAsStateWithLifecycle()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.zora_lock_title),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = zoraLockPreferences.zoraLockEnabled,
                    title = stringResource(MR.strings.zora_lock_enable),
                    subtitle = stringResource(MR.strings.zora_lock_enable_summary),
                    onValueChanged = { wantEnable ->
                        if (wantEnable && !zoraLockManager.hasConfiguredPasscodes()) {
                            onOpenDialog(ZoraLockDialog.Setup(enableOnSave = true))
                            false
                        } else {
                            if (!wantEnable) {
                                zoraLockManager.lock()
                            }
                            true
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.zora_lock_setup_title),
                    subtitle = stringResource(MR.strings.zora_lock_passcode_unconfigured),
                    visible = isEnabled && !hasConfiguredPasscodes,
                    onClick = { onOpenDialog(ZoraLockDialog.Setup(enableOnSave = true)) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.zora_lock_change_passcode),
                    subtitle = if (primaryHash.isNotBlank()) {
                        stringResource(MR.strings.zora_lock_passcode_configured)
                    } else {
                        stringResource(MR.strings.zora_lock_passcode_unconfigured)
                    },
                    visible = isEnabled && hasConfiguredPasscodes,
                    onClick = { onOpenDialog(ZoraLockDialog.ChangePrimary) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.zora_lock_change_decoy),
                    subtitle = if (decoyHash.isNotBlank()) {
                        stringResource(MR.strings.zora_lock_passcode_configured)
                    } else {
                        stringResource(MR.strings.zora_lock_passcode_unconfigured)
                    },
                    visible = isEnabled && hasConfiguredPasscodes,
                    onClick = { onOpenDialog(ZoraLockDialog.ChangeDecoy) },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = zoraLockPreferences.zoraLockAutoLockOnPause,
                    title = stringResource(MR.strings.zora_lock_autolock),
                    subtitle = stringResource(MR.strings.zora_lock_autolock_summary),
                    visible = isEnabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = zoraLockPreferences.zoraLockFlipToPanic,
                    title = stringResource(MR.strings.zora_lock_flip_to_panic),
                    subtitle = stringResource(MR.strings.zora_lock_flip_to_panic_summary),
                    visible = isEnabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = zoraLockPreferences.zoraLockBlockTrackerSync,
                    title = stringResource(MR.strings.zora_lock_block_trackers),
                    subtitle = stringResource(MR.strings.zora_lock_block_trackers_summary),
                    visible = isEnabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = zoraLockPreferences.zoraLockScrubThumbnailsOnLock,
                    title = stringResource(MR.strings.zora_lock_scrub_cache),
                    subtitle = stringResource(MR.strings.zora_lock_scrub_cache_summary),
                    visible = isEnabled,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = zoraLockPreferences.zoraLockHideNsfwExtensions,
                    title = stringResource(MR.strings.zora_lock_hide_nsfw_ext),
                    subtitle = stringResource(MR.strings.zora_lock_hide_nsfw_ext_summary),
                    visible = isEnabled,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.zora_lock_status_title),
                    subtitle = if (isUnlocked) {
                        stringResource(MR.strings.zora_lock_status_unlocked)
                    } else {
                        stringResource(MR.strings.zora_lock_status_locked)
                    },
                    visible = isEnabled && hasConfiguredPasscodes,
                    onClick = {
                        if (isUnlocked) {
                            zoraLockManager.lock()
                        }
                    },
                ),
                Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.zora_lock_info)),
            ),
        )
    }

    @Composable
    private fun ZoraLockPasscodeDialog(
        dialog: ZoraLockDialog,
        zoraLockManager: ZoraLockManager,
        context: Context,
        onDismissRequest: () -> Unit,
    ) {
        val primaryState = rememberTextFieldState()
        val decoyState = rememberTextFieldState()
        var error by remember { mutableStateOf<PasscodeSetupError?>(null) }

        val title = when (dialog) {
            is ZoraLockDialog.Setup -> stringResource(MR.strings.zora_lock_setup_title)
            ZoraLockDialog.ChangePrimary -> stringResource(MR.strings.zora_lock_change_passcode)
            ZoraLockDialog.ChangeDecoy -> stringResource(MR.strings.zora_lock_change_decoy)
        }

        val errorText = when (error) {
            PasscodeSetupError.EMPTY_PASSCODE -> stringResource(MR.strings.zora_lock_error_empty_passcode)
            PasscodeSetupError.EMPTY_DECOY -> stringResource(MR.strings.zora_lock_error_empty_decoy)
            PasscodeSetupError.CODES_MUST_DIFFER -> stringResource(MR.strings.zora_lock_error_same_code)
            PasscodeSetupError.MATCHES_DECOY -> stringResource(MR.strings.zora_lock_error_matches_decoy)
            PasscodeSetupError.MATCHES_PRIMARY -> stringResource(MR.strings.zora_lock_error_matches_primary)
            null -> null
        }

        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = { Text(text = title) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                ) {
                    if (dialog is ZoraLockDialog.Setup) {
                        Text(
                            text = stringResource(MR.strings.zora_lock_setup_message),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    if (dialog is ZoraLockDialog.Setup || dialog is ZoraLockDialog.ChangePrimary) {
                        SecretCodeField(
                            state = primaryState,
                            label = stringResource(MR.strings.zora_lock_passcode),
                            imeAction = if (dialog is ZoraLockDialog.Setup) ImeAction.Next else ImeAction.Done,
                            isError = error != null && error != PasscodeSetupError.EMPTY_DECOY,
                        )
                    }

                    if (dialog is ZoraLockDialog.Setup || dialog is ZoraLockDialog.ChangeDecoy) {
                        SecretCodeField(
                            state = decoyState,
                            label = stringResource(MR.strings.zora_lock_decoy_passcode),
                            imeAction = ImeAction.Done,
                            isError = error == PasscodeSetupError.EMPTY_DECOY ||
                                error == PasscodeSetupError.CODES_MUST_DIFFER ||
                                error == PasscodeSetupError.MATCHES_PRIMARY,
                        )
                    }

                    if (errorText != null) {
                        Text(
                            text = errorText,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val result = when (dialog) {
                            is ZoraLockDialog.Setup -> zoraLockManager.configurePasscodes(
                                passcode = primaryState.text.toString(),
                                decoyPasscode = decoyState.text.toString(),
                                enable = dialog.enableOnSave,
                            )
                            ZoraLockDialog.ChangePrimary -> zoraLockManager.updatePrimaryPasscode(
                                newPasscode = primaryState.text.toString(),
                            )
                            ZoraLockDialog.ChangeDecoy -> zoraLockManager.updateDecoyPasscode(
                                newDecoyPasscode = decoyState.text.toString(),
                            )
                        }
                        if (result == null) {
                            context.toast(MR.strings.zora_lock_saved_toast)
                            onDismissRequest()
                        } else {
                            error = result
                        }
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

    @Composable
    private fun SecretCodeField(
        state: androidx.compose.foundation.text.input.TextFieldState,
        label: String,
        imeAction: ImeAction,
        isError: Boolean,
    ) {
        var hidden by remember { mutableStateOf(true) }
        OutlinedSecureTextField(
            modifier = Modifier.fillMaxWidth(),
            state = state,
            label = { Text(text = label) },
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
                imeAction = imeAction,
            ),
            isError = isError,
        )
    }

    @Composable
    private fun getSecurityGroup(
        securityPreferences: SecurityPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val authSupported = remember { context.isAuthenticationSupported() }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_security),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = securityPreferences.useAuthenticator,
                    title = stringResource(MR.strings.lock_with_biometrics),
                    visible = authSupported,
                    onValueChanged = {
                        (context as FragmentActivity).authenticate(
                            title = context.stringResource(MR.strings.lock_with_biometrics),
                        )
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = securityPreferences.lockAppAfter,
                    entries = LockAfterValues
                        .associateWith {
                            when (it) {
                                -1 -> stringResource(MR.strings.lock_never)
                                0 -> stringResource(MR.strings.lock_always)
                                else -> pluralStringResource(MR.plurals.lock_after_mins, count = it, it)
                            }
                        },
                    title = stringResource(MR.strings.lock_when_idle),
                    visible = authSupported && securityPreferences.useAuthenticator.collectAsState().value,
                    onValueChanged = {
                        (context as FragmentActivity).authenticate(
                            title = context.stringResource(MR.strings.lock_when_idle),
                        )
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = securityPreferences.hideNotificationContent,
                    title = stringResource(MR.strings.hide_notification_content),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = securityPreferences.secureScreen,
                    entries = SecurityPreferences.SecureScreenMode.entries
                        .associateWith { stringResource(it.titleRes) },
                    title = stringResource(MR.strings.secure_screen),
                ),
                Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.secure_screen_summary)),
            ),
        )
    }

    @Composable
    private fun getFirebaseGroup(
        privacyPreferences: PrivacyPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_firebase),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = privacyPreferences.crashlytics,
                    title = stringResource(MR.strings.onboarding_permission_crashlytics),
                    subtitle = stringResource(MR.strings.onboarding_permission_crashlytics_description),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = privacyPreferences.analytics,
                    title = stringResource(MR.strings.onboarding_permission_analytics),
                    subtitle = stringResource(MR.strings.onboarding_permission_analytics_description),
                ),
                Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.firebase_summary)),
            ),
        )
    }
}

private val LockAfterValues = listOf(
    0, // Always
    1,
    2,
    5,
    10,
    -1, // Never
)
