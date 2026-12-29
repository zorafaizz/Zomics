package eu.kanade.presentation.more.settings.screen.debug

import android.os.Build
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.profileinstaller.ProfileVerifier
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceScaffold
import eu.kanade.presentation.more.settings.screen.about.getFormattedBuildTime
import eu.kanade.presentation.more.settings.screen.about.getVersionName
import eu.kanade.presentation.util.rememberIs24HourSystem
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.WebViewUtil
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.common.FeatureFlags
import mihon.core.navigation.BackupSchemaRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.WorkerInfoRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Autorenew
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import tachiyomi.core.common.i18n.stringResource as contextStringResource

@Composable
fun DebugInfoScreen() {
    val navigator = LocalNavigator.current
    PreferenceScaffold(
        titleRes = MR.strings.pref_debug_info,
        onBackPressed = navigator::pop,
        itemsProvider = {
            listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.debug_worker_info),
                    onClick = { navigator.push(WorkerInfoRoute) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.debug_backup_schema),
                    onClick = { navigator.push(BackupSchemaRoute) },
                ),
                getAppInfoGroup(),
                getDeviceInfoGroup(),
            )
        },
    )
}

@Composable
private fun getAppInfoGroup(): Preference.PreferenceGroup {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val is24HourSystem = rememberIs24HourSystem()

    val installationIdPref = remember { context.appGraph.basePreferences.installationId }
    val installationId by installationIdPref.collectAsState()

    return Preference.PreferenceGroup(
        title = stringResource(MR.strings.debug_app_info),
        preferenceItems = listOf(
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.version),
                subtitle = getVersionName(buildTime = null),
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.debug_build_time),
                // Keyed on the system 12/24h setting, which can change while the app is backgrounded.
                // Date/time prefs only change in Appearance, which recreates this screen on return.
                subtitle = remember(is24HourSystem) { getFormattedBuildTime(context) },
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.debug_installation_id),
                subtitle = installationId,
                widget = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                installationIdPref.set(FeatureFlags.newInstallationId())
                            }
                        },
                    ) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Autorenew,
                            tint = MaterialTheme.colorScheme.primary,
                            contentDescription = null,
                        )
                    }
                },
                onClick = {
                    context.copyToClipboard(installationId, installationId)
                },
            ),
            getProfileVerifierPreference(),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.debug_webview_version),
                subtitle = getWebViewVersion(),
            ),
        ),
    )
}

@Composable
@ReadOnlyComposable
private fun getWebViewVersion(): String {
    return WebViewUtil.getVersion(LocalContext.current)
}

@Composable
private fun getProfileVerifierPreference(): Preference.PreferenceItem.TextPreference {
    val context = LocalContext.current
    val status by produceState(initialValue = "-") {
        val result = ProfileVerifier.getCompilationStatusAsync().await().profileInstallResultCode
        value = when (result) {
            ProfileVerifier.CompilationStatus.RESULT_CODE_NO_PROFILE_INSTALLED ->
                context.contextStringResource(MR.strings.debug_profile_none)
            ProfileVerifier.CompilationStatus.RESULT_CODE_COMPILED_WITH_PROFILE ->
                context.contextStringResource(MR.strings.debug_profile_compiled)
            ProfileVerifier.CompilationStatus.RESULT_CODE_COMPILED_WITH_PROFILE_NON_MATCHING ->
                context.contextStringResource(MR.strings.debug_profile_non_matching)
            ProfileVerifier.CompilationStatus.RESULT_CODE_ERROR_CACHE_FILE_EXISTS_BUT_CANNOT_BE_READ,
            ProfileVerifier.CompilationStatus.RESULT_CODE_ERROR_CANT_WRITE_PROFILE_VERIFICATION_RESULT_CACHE_FILE,
            ProfileVerifier.CompilationStatus.RESULT_CODE_ERROR_PACKAGE_NAME_DOES_NOT_EXIST,
            -> context.contextStringResource(MR.strings.debug_profile_error, result)
            ProfileVerifier.CompilationStatus.RESULT_CODE_ERROR_UNSUPPORTED_API_VERSION ->
                context.contextStringResource(MR.strings.debug_profile_unsupported)
            ProfileVerifier.CompilationStatus.RESULT_CODE_PROFILE_ENQUEUED_FOR_COMPILATION ->
                context.contextStringResource(MR.strings.debug_profile_pending)
            ProfileVerifier.CompilationStatus.RESULT_CODE_ERROR_NO_PROFILE_EMBEDDED ->
                context.contextStringResource(MR.strings.debug_profile_no_embedded)
            else -> context.contextStringResource(MR.strings.debug_profile_unknown, result)
        }
    }
    return Preference.PreferenceItem.TextPreference(
        title = stringResource(MR.strings.debug_profile_status),
        subtitle = status,
    )
}

@Composable
private fun getDeviceInfoGroup(): Preference.PreferenceGroup {
    val items = buildList {
        add(
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.debug_device_model),
                subtitle = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
            ),
        )

        if (DeviceUtil.oneUiVersion != null) {
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.debug_oneui_version),
                    subtitle = "${DeviceUtil.oneUiVersion}",
                ),
            )
        } else if (DeviceUtil.miuiMajorVersion != null) {
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.debug_miui_version),
                    subtitle = "${DeviceUtil.miuiMajorVersion}",
                ),
            )
        }

        val androidVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Build.VERSION.RELEASE_OR_PREVIEW_DISPLAY
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Build.VERSION.RELEASE_OR_CODENAME
        } else {
            Build.VERSION.RELEASE
        }
        add(
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.debug_android_version),
                subtitle = "$androidVersion (${Build.DISPLAY})",
            ),
        )
    }

    return Preference.PreferenceGroup(
        title = stringResource(MR.strings.debug_device_info),
        preferenceItems = items,
    )
}
