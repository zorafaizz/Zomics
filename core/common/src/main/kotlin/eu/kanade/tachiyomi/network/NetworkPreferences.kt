package eu.kanade.tachiyomi.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.util.system.WebViewUtil
import mihon.core.metro.IsDebugBuild
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

@Inject
@SingleIn(AppScope::class)
class NetworkPreferences(
    preferenceStore: PreferenceStore,
    @IsDebugBuild isDebugBuild: Boolean,
) {

    val redactSensitiveHeaders: Preference<Boolean> = preferenceStore.getBoolean(
        "redact_sensitive_headers",
        true,
    )

    val verboseLogging: Preference<Boolean> = preferenceStore.getBoolean(
        "verbose_logging",
        isDebugBuild,
    )

    val dohProvider: Preference<Int> = preferenceStore.getInt("doh_provider", -1)

    val defaultUserAgent: Preference<String> = preferenceStore.getString(
        "default_user_agent",
        WebViewUtil.getDefaultUserAgent(),
    )

    val proxyEnabled: Preference<Boolean> = preferenceStore.getBoolean("proxy_enabled", false)

    val proxyType: Preference<String> = preferenceStore.getString("proxy_type", "SOCKS5")

    val proxyHost: Preference<String> = preferenceStore.getString("proxy_host", "127.0.0.1")

    val proxyPort: Preference<Int> = preferenceStore.getInt("proxy_port", 40000)

    val flaresolverrEnabled: Preference<Boolean> = preferenceStore.getBoolean("flaresolverr_enabled", false)

    val flaresolverrUrl: Preference<String> = preferenceStore.getString("flaresolverr_url", "")

    val flaresolverrApiKey: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("flaresolverr_api_key"),
        "",
    )

    val flaresolverrCfClientId: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("flaresolverr_cf_client_id"),
        "",
    )

    val flaresolverrCfClientSecret: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("flaresolverr_cf_client_secret"),
        "",
    )
}
