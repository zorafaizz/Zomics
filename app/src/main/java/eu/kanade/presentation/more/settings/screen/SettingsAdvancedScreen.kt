package eu.kanade.presentation.more.settings.screen

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.Settings
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import eu.kanade.domain.base.BasePreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.widget.PrefsHorizontalPadding
import eu.kanade.tachiyomi.network.FlareSolverrClient
import eu.kanade.tachiyomi.network.FlareSolverrTestResult
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.network.PREF_DOH_360
import eu.kanade.tachiyomi.network.PREF_DOH_ADGUARD
import eu.kanade.tachiyomi.network.PREF_DOH_ALIDNS
import eu.kanade.tachiyomi.network.PREF_DOH_CLOUDFLARE
import eu.kanade.tachiyomi.network.PREF_DOH_CONTROLD
import eu.kanade.tachiyomi.network.PREF_DOH_DNSPOD
import eu.kanade.tachiyomi.network.PREF_DOH_GOOGLE
import eu.kanade.tachiyomi.network.PREF_DOH_MULLVAD
import eu.kanade.tachiyomi.network.PREF_DOH_NJALLA
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD101
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD9
import eu.kanade.tachiyomi.network.PREF_DOH_SHECAN
import eu.kanade.tachiyomi.util.system.isReleaseBuildType
import eu.kanade.tachiyomi.util.system.isShizukuInstalled
import eu.kanade.tachiyomi.util.system.powerManager
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.startActivityOrToast
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.core.navigation.ClearDatabaseRoute
import mihon.core.navigation.DebugInfoRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.OnboardingRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.Visibility
import mihon.icons.materialsymbols.roundedfilled.VisibilityOff
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.io.File

@Serializable
data object SettingsAdvancedScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_advanced

    @Composable
    override fun getPreferences(): List<Preference> {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val navigator = LocalNavigator.current

        val graph = remember { context.appGraph }
        val basePreferences = remember { graph.basePreferences }
        val networkPreferences = remember { graph.networkPreferences }
        val libraryPreferences = remember { graph.libraryPreferences }
        val crashLogUtil = remember { graph.crashLogUtil }

        return listOf(
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_dump_crash_logs),
                subtitle = stringResource(MR.strings.pref_dump_crash_logs_summary),
                onClick = {
                    scope.launch {
                        crashLogUtil.dumpLogs()
                    }
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = networkPreferences.verboseLogging,
                title = stringResource(MR.strings.pref_verbose_logging),
                subtitle = stringResource(MR.strings.pref_verbose_logging_summary),
                onValueChanged = {
                    context.toast(MR.strings.requires_app_restart)
                    true
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = networkPreferences.redactSensitiveHeaders,
                title = stringResource(MR.strings.pref_redact_sensitive_headers),
                subtitle = stringResource(MR.strings.pref_redact_sensitive_headers_summary),
                onValueChanged = {
                    context.toast(MR.strings.requires_app_restart)
                    true
                },
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_debug_info),
                onClick = { navigator.push(DebugInfoRoute) },
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_onboarding_guide),
                onClick = { navigator.push(OnboardingRoute) },
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_manage_notifications),
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    context.startActivityOrToast(intent)
                },
            ),
            getBackgroundActivityGroup(),
            getDataGroup(),
            getNetworkGroup(networkPreferences = networkPreferences),
            getFlareSolverrGroup(networkPreferences = networkPreferences),
            getLibraryGroup(libraryPreferences = libraryPreferences),
            getReaderGroup(basePreferences = basePreferences),
            getExtensionsGroup(basePreferences = basePreferences),
        )
    }

    @Composable
    private fun getBackgroundActivityGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_background_activity),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_disable_battery_optimization),
                    subtitle = stringResource(MR.strings.pref_disable_battery_optimization_summary),
                    onClick = {
                        val packageName: String = context.packageName
                        if (!context.powerManager.isIgnoringBatteryOptimizations(packageName)) {
                            @SuppressLint("BatteryLife")
                            val intent = Intent().apply {
                                action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                data = "package:$packageName".toUri()
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivityOrToast(
                                intent,
                                MR.strings.battery_optimization_setting_activity_not_found,
                            )
                        } else {
                            context.toast(MR.strings.battery_optimization_disabled)
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = "Don't kill my app!",
                    subtitle = stringResource(MR.strings.about_dont_kill_my_app),
                    onClick = { uriHandler.openUri("https://dontkillmyapp.com/") },
                ),
            ),
        )
    }

    @Composable
    private fun getDataGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_data),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_invalidate_download_cache),
                    subtitle = stringResource(MR.strings.pref_invalidate_download_cache_summary),
                    onClick = {
                        context.appGraph.downloadCache.invalidateCache()
                        context.toast(MR.strings.download_cache_invalidated)
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_clear_database),
                    subtitle = stringResource(MR.strings.pref_clear_database_summary),
                    onClick = { navigator.push(ClearDatabaseRoute) },
                ),
            ),
        )
    }

    @Composable
    private fun getNetworkGroup(
        networkPreferences: NetworkPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val networkHelper = remember { context.appGraph.networkHelper }
        val scope = rememberCoroutineScope()

        val userAgentPref = networkPreferences.defaultUserAgent
        val userAgent by userAgentPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_network),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_clear_cookies),
                    onClick = {
                        networkHelper.cookieJar.removeAll()
                        context.toast(MR.strings.cookies_cleared)
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_clear_webview_data),
                    onClick = {
                        try {
                            WebView(context).run {
                                setDefaultSettings()
                                clearCache(true)
                                clearFormData()
                                clearHistory()
                                clearSslPreferences()
                            }
                            WebStorage.getInstance().deleteAllData()
                            scope.launch(Dispatchers.IO) {
                                context.applicationInfo?.dataDir?.let { File("$it/app_webview/").deleteRecursively() }
                                withContext(Dispatchers.Main) { context.toast(MR.strings.webview_data_deleted) }
                            }
                        } catch (e: Throwable) {
                            logcat(LogPriority.ERROR, e)
                            context.toast(MR.strings.cache_delete_error)
                        }
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = networkPreferences.dohProvider,
                    entries = mapOf(
                        -1 to stringResource(MR.strings.disabled),
                        PREF_DOH_CLOUDFLARE to "Cloudflare",
                        PREF_DOH_GOOGLE to "Google",
                        PREF_DOH_ADGUARD to "AdGuard",
                        PREF_DOH_QUAD9 to "Quad9",
                        PREF_DOH_ALIDNS to "AliDNS",
                        PREF_DOH_DNSPOD to "DNSPod",
                        PREF_DOH_360 to "360",
                        PREF_DOH_QUAD101 to "Quad 101",
                        PREF_DOH_MULLVAD to "Mullvad",
                        PREF_DOH_CONTROLD to "Control D",
                        PREF_DOH_NJALLA to "Njalla",
                        PREF_DOH_SHECAN to "Shecan",
                    ),
                    title = stringResource(MR.strings.pref_dns_over_https),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = userAgentPref,
                    title = stringResource(MR.strings.pref_user_agent_string),
                    onValueChanged = {
                        try {
                            // OkHttp checks for valid values internally
                            Headers.Builder().add("User-Agent", it)
                            context.toast(MR.strings.requires_app_restart)
                        } catch (_: IllegalArgumentException) {
                            context.toast(MR.strings.error_user_agent_string_invalid)
                            return@EditTextPreference false
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_reset_user_agent_string),
                    visible = remember(userAgent) { userAgent != userAgentPref.defaultValue() },
                    onClick = {
                        userAgentPref.delete()
                        context.toast(MR.strings.requires_app_restart)
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = networkPreferences.proxyEnabled,
                    title = stringResource(MR.strings.pref_proxy_title),
                    subtitle = stringResource(MR.strings.pref_proxy_summary),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = networkPreferences.proxyHost,
                    title = stringResource(MR.strings.pref_proxy_host),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
            ),
        )
    }

    private enum class FlareSolverrSecretField {
        ApiKey,
        CfClientId,
        CfClientSecret,
    }

    @Composable
    private fun getFlareSolverrGroup(
        networkPreferences: NetworkPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current
        val scope = rememberCoroutineScope()
        val flareSolverrClient = remember { context.appGraph.networkHelper.flareSolverrClient }

        val url by networkPreferences.flaresolverrUrl.collectAsState()
        val apiKey by networkPreferences.flaresolverrApiKey.collectAsState()
        val cfClientId by networkPreferences.flaresolverrCfClientId.collectAsState()
        val cfClientSecret by networkPreferences.flaresolverrCfClientSecret.collectAsState()

        var isTesting by remember { mutableStateOf(false) }
        var lastTestResult by remember { mutableStateOf<FlareSolverrTestResult?>(null) }
        var activeSecretDialog by remember { mutableStateOf<FlareSolverrSecretField?>(null) }

        activeSecretDialog?.let { field ->
            when (field) {
                FlareSolverrSecretField.ApiKey -> FlareSolverrSecretDialog(
                    title = stringResource(MR.strings.pref_flaresolverr_api_key),
                    info = stringResource(MR.strings.pref_flaresolverr_api_key_info),
                    label = stringResource(MR.strings.pref_flaresolverr_api_key_hint),
                    hasExisting = apiKey.isNotBlank(),
                    onSave = { value ->
                        networkPreferences.flaresolverrApiKey.set(value.trim())
                        context.toast(MR.strings.pref_flaresolverr_secret_saved)
                    },
                    onClear = {
                        networkPreferences.flaresolverrApiKey.delete()
                        context.toast(MR.strings.pref_flaresolverr_secret_saved)
                    },
                    onDismiss = { activeSecretDialog = null },
                )
                FlareSolverrSecretField.CfClientId -> FlareSolverrSecretDialog(
                    title = stringResource(MR.strings.pref_flaresolverr_cf_client_id),
                    info = stringResource(MR.strings.pref_flaresolverr_cf_client_id_info),
                    label = stringResource(MR.strings.pref_flaresolverr_cf_client_id_hint),
                    hasExisting = cfClientId.isNotBlank(),
                    onSave = { value ->
                        networkPreferences.flaresolverrCfClientId.set(value.trim())
                        context.toast(MR.strings.pref_flaresolverr_secret_saved)
                    },
                    onClear = {
                        networkPreferences.flaresolverrCfClientId.delete()
                        context.toast(MR.strings.pref_flaresolverr_secret_saved)
                    },
                    onDismiss = { activeSecretDialog = null },
                )
                FlareSolverrSecretField.CfClientSecret -> FlareSolverrSecretDialog(
                    title = stringResource(MR.strings.pref_flaresolverr_cf_client_secret),
                    info = stringResource(MR.strings.pref_flaresolverr_cf_client_secret_info),
                    label = stringResource(MR.strings.pref_flaresolverr_cf_client_secret_hint),
                    hasExisting = cfClientSecret.isNotBlank(),
                    onSave = { value ->
                        networkPreferences.flaresolverrCfClientSecret.set(value.trim())
                        context.toast(MR.strings.pref_flaresolverr_secret_saved)
                    },
                    onClear = {
                        networkPreferences.flaresolverrCfClientSecret.delete()
                        context.toast(MR.strings.pref_flaresolverr_secret_saved)
                    },
                    onDismiss = { activeSecretDialog = null },
                )
            }
        }

        val normalizedUrl = remember(url) { FlareSolverrClient.normalizeEndpointUrl(url) }
        val docsUrl = remember(normalizedUrl) {
            val parsed = normalizedUrl.toHttpUrlOrNull()
            if (parsed != null && parsed.scheme == "https") {
                parsed.newBuilder().query(null).fragment(null).encodedPath("/docs").build().toString()
            } else {
                "https://bypass.itsfaiz.my.id/docs"
            }
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_flaresolverr_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = networkPreferences.flaresolverrEnabled,
                    title = stringResource(MR.strings.pref_flaresolverr_enable),
                    subtitle = stringResource(MR.strings.pref_flaresolverr_enable_summary),
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = networkPreferences.flaresolverrUrl,
                    title = stringResource(MR.strings.pref_flaresolverr_url),
                    subtitle = normalizedUrl.ifBlank { stringResource(MR.strings.pref_flaresolverr_url_summary) },
                    onValueChanged = { raw ->
                        val trimmed = raw.trim()
                        if (trimmed.isEmpty()) {
                            networkPreferences.flaresolverrUrl.set("")
                            return@EditTextPreference false
                        }
                        val normalized = FlareSolverrClient.normalizeEndpointUrl(trimmed)
                        if (normalized.isBlank()) {
                            context.toast(MR.strings.pref_flaresolverr_url_invalid)
                            return@EditTextPreference false
                        }
                        if (normalized != raw) {
                            networkPreferences.flaresolverrUrl.set(normalized)
                            return@EditTextPreference false
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_flaresolverr_api_key),
                    subtitle = if (apiKey.isNotBlank()) {
                        stringResource(MR.strings.pref_flaresolverr_secret_set)
                    } else {
                        stringResource(MR.strings.pref_flaresolverr_secret_unset)
                    },
                    onClick = { activeSecretDialog = FlareSolverrSecretField.ApiKey },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_flaresolverr_cf_client_id),
                    subtitle = if (cfClientId.isNotBlank()) {
                        stringResource(MR.strings.pref_flaresolverr_secret_set)
                    } else {
                        stringResource(MR.strings.pref_flaresolverr_secret_unset)
                    },
                    onClick = { activeSecretDialog = FlareSolverrSecretField.CfClientId },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_flaresolverr_cf_client_secret),
                    subtitle = if (cfClientSecret.isNotBlank()) {
                        stringResource(MR.strings.pref_flaresolverr_secret_set)
                    } else {
                        stringResource(MR.strings.pref_flaresolverr_secret_unset)
                    },
                    onClick = { activeSecretDialog = FlareSolverrSecretField.CfClientSecret },
                ),
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_flaresolverr_test_btn),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PrefsHorizontalPadding, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                        ) {
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                enabled = !isTesting,
                                onClick = {
                                    scope.launch {
                                        isTesting = true
                                        val result = flareSolverrClient.testConnection()
                                        lastTestResult = result
                                        isTesting = false
                                    }
                                },
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(MR.strings.pref_flaresolverr_testing_btn))
                                } else {
                                    Text(stringResource(MR.strings.pref_flaresolverr_test_btn))
                                }
                            }
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                onClick = { uriHandler.openUri(docsUrl) },
                            ) {
                                Text(stringResource(MR.strings.pref_flaresolverr_docs_btn))
                            }
                        }

                        lastTestResult?.let { res ->
                            val activeSolves = res.activeSolves
                            val maxSolves = res.maxConcurrentSolves
                            val statusText = if (res.success) {
                                val ver = res.engineVersion ?: "?"
                                if (activeSolves != null && maxSolves != null) {
                                    stringResource(
                                        MR.strings.pref_flaresolverr_test_ok_slots,
                                        res.httpCode ?: 200,
                                        res.latencyMs,
                                        ver,
                                        activeSolves,
                                        maxSolves,
                                    )
                                } else {
                                    stringResource(
                                        MR.strings.pref_flaresolverr_test_ok,
                                        res.httpCode ?: 200,
                                        res.latencyMs,
                                        ver,
                                    )
                                }
                            } else {
                                stringResource(
                                    MR.strings.pref_flaresolverr_test_fail,
                                    res.message,
                                    res.latencyMs,
                                )
                            }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (res.success) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.errorContainer
                                },
                            ) {
                                Text(
                                    text = statusText,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (res.success) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    },
                                )
                            }
                        }
                    }
                },
                Preference.PreferenceItem.InfoPreference(
                    stringResource(MR.strings.pref_flaresolverr_info),
                ),
            ),
        )
    }

    @Composable
    private fun FlareSolverrSecretDialog(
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
                            Text(stringResource(MR.strings.pref_flaresolverr_secret_clear))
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
    private fun getLibraryGroup(
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_library),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_reset_viewer_flags),
                    subtitle = stringResource(MR.strings.pref_reset_viewer_flags_summary),
                    onClick = {
                        scope.launch {
                            val success = context.appGraph.resetViewerFlags.await()
                            val message = if (success) {
                                MR.strings.pref_reset_viewer_flags_success
                            } else {
                                MR.strings.pref_reset_viewer_flags_error
                            }
                            context.toast(message)
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.updateMangaTitles,
                    title = stringResource(MR.strings.pref_update_library_manga_titles),
                    subtitle = stringResource(MR.strings.pref_update_library_manga_titles_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.disallowNonAsciiFilenames,
                    title = stringResource(MR.strings.pref_disallow_non_ascii_filenames),
                    subtitle = stringResource(MR.strings.pref_disallow_non_ascii_filenames_details),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.enableChapterNameHash,
                    title = stringResource(MR.strings.pref_enable_chapter_name_hash),
                    subtitle = stringResource(MR.strings.pref_enable_chapter_name_hash_details),
                ),
            ),
        )
    }

    @Composable
    private fun getReaderGroup(
        basePreferences: BasePreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_reader),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = basePreferences.highQualityRenderer,
                    title = stringResource(MR.strings.pref_high_quality_renderer),
                ),
            ),
        )
    }

    @Composable
    private fun getExtensionsGroup(
        basePreferences: BasePreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current
        val extensionInstallerPref = basePreferences.extensionInstaller
        var shizukuMissing by rememberSaveable { mutableStateOf(false) }
        val trustExtension = remember { context.appGraph.trustExtension }

        if (shizukuMissing) {
            val dismiss = { shizukuMissing = false }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(text = stringResource(MR.strings.ext_installer_shizuku)) },
                text = { Text(text = stringResource(MR.strings.ext_installer_shizuku_unavailable_dialog)) },
                dismissButton = {
                    TextButton(onClick = dismiss) {
                        Text(text = stringResource(MR.strings.action_cancel))
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            dismiss()
                            uriHandler.openUri("https://shizuku.rikka.app/download")
                        },
                    ) {
                        Text(text = stringResource(MR.strings.action_ok))
                    }
                },
            )
        }
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_extensions),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    preference = extensionInstallerPref,
                    entries = extensionInstallerPref.entries
                        .filter {
                            // TODO: allow private option in stable versions once URL handling is more fleshed out
                            if (isReleaseBuildType) {
                                it != BasePreferences.ExtensionInstaller.PRIVATE
                            } else {
                                true
                            }
                        }
                        .associateWith { stringResource(it.titleRes) },
                    title = stringResource(MR.strings.ext_installer_pref),
                    onValueChanged = {
                        if (it == BasePreferences.ExtensionInstaller.SHIZUKU &&
                            !context.isShizukuInstalled
                        ) {
                            shizukuMissing = true
                            false
                        } else {
                            true
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.ext_revoke_trust),
                    onClick = { trustExtension.revokeAll() },
                ),
            ),
        )
    }
}
