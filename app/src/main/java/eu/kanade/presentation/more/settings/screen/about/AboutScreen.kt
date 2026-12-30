package eu.kanade.presentation.more.settings.screen.about

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.rememberIs24HourSystem
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.lang.toDateTimestampString
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.isFossBuildType
import eu.kanade.tachiyomi.util.system.isNightlyBuildType
import kotlinx.datetime.toLocalDateTime
import mihon.app.di.appGraph
import mihon.core.navigation.LocalBackButtonVisibility
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.OpenSourceLicensesRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.OpenInNew
import mihon.icons.materialsymbols.rounded.Code
import mihon.icons.materialsymbols.rounded.ContentCopy
import mihon.icons.materialsymbols.rounded.Info
import mihon.icons.materialsymbols.rounded.KeyboardArrowRight
import mihon.icons.materialsymbols.rounded.Public
import mihon.icons.simpleicons.Github
import mihon.icons.simpleicons.SimpleIcons
import mihon.icons.simpleicons.Telegram
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import java.util.Locale
import kotlin.time.Instant
import tachiyomi.core.common.i18n.stringResource as contextStringResource

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val backVisibility = LocalBackButtonVisibility.current
    val navigator = LocalNavigator.current
    val crashLogUtil = remember { context.appGraph.crashLogUtil }
    val is24HourSystem = rememberIs24HourSystem()
    val versionSummary = remember(is24HourSystem) {
        getVersionName(buildTime = getFormattedBuildTime(context))
    }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(MR.strings.pref_category_about),
                navigateUp = {
                    navigator.pop()
                    Unit
                }.takeIf { backVisibility },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { contentPadding ->
        ScrollbarLazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "hero") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_zomics_emblem),
                            contentDescription = stringResource(MR.strings.app_name),
                            modifier = Modifier.size(88.dp),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(MR.strings.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(MR.strings.about_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            item(key = "app_section") {
                AboutGroupCard(title = stringResource(MR.strings.about_section_app)) {
                    AboutItemRow(
                        icon = MaterialSymbols.Rounded.Info,
                        title = stringResource(MR.strings.version),
                        subtitle = "$versionSummary • ${stringResource(MR.strings.about_copy_hint)}",
                        trailingIcon = MaterialSymbols.Rounded.ContentCopy,
                        onClick = {
                            val deviceInfo = crashLogUtil.getDebugInfo()
                            context.copyToClipboard(
                                context.contextStringResource(MR.strings.about_debug_info_label),
                                deviceInfo,
                            )
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    AboutItemRow(
                        icon = MaterialSymbols.Rounded.Code,
                        title = stringResource(MR.strings.licenses),
                        subtitle = "Apache-2.0 • Open Source Components",
                        trailingIcon = MaterialSymbols.Rounded.KeyboardArrowRight,
                        onClick = { navigator.push(OpenSourceLicensesRoute) },
                    )
                }
            }

            item(key = "developer_section") {
                AboutGroupCard(title = stringResource(MR.strings.about_section_developer)) {
                    AboutItemRow(
                        icon = SimpleIcons.Github,
                        title = stringResource(MR.strings.about_github),
                        subtitle = "https://github.com/zorafaizz",
                        trailingIcon = MaterialSymbols.AutoMirroredRounded.OpenInNew,
                        onClick = { uriHandler.openUri("https://github.com/zorafaizz") },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    AboutItemRow(
                        icon = MaterialSymbols.Rounded.Public,
                        title = stringResource(MR.strings.website),
                        subtitle = "https://itsfaiz.my.id",
                        trailingIcon = MaterialSymbols.AutoMirroredRounded.OpenInNew,
                        onClick = { uriHandler.openUri("https://itsfaiz.my.id") },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    AboutItemRow(
                        icon = SimpleIcons.Telegram,
                        title = stringResource(MR.strings.about_telegram),
                        subtitle = "https://t.me/zorafaiz",
                        trailingIcon = MaterialSymbols.AutoMirroredRounded.OpenInNew,
                        onClick = { uriHandler.openUri("https://t.me/zorafaiz") },
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun AboutItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingIcon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

fun getVersionName(buildTime: String?): String {
    return when {
        BuildConfig.DEBUG -> {
            "Debug ${BuildConfig.COMMIT_SHA}".let {
                if (buildTime != null) {
                    "$it ($buildTime)"
                } else {
                    it
                }
            }
        }
        isNightlyBuildType -> {
            "Nightly r${BuildConfig.COMMIT_COUNT}".let {
                if (buildTime != null) {
                    "$it (${BuildConfig.COMMIT_SHA}, $buildTime)"
                } else {
                    "$it (${BuildConfig.COMMIT_SHA})"
                }
            }
        }
        else -> {
            val channel = if (isFossBuildType) "FOSS" else "Stable"
            "$channel v${BuildConfig.VERSION_NAME}".let {
                if (buildTime != null) {
                    "$it ($buildTime)"
                } else {
                    it
                }
            }
        }
    }
}

internal fun getFormattedBuildTime(context: Context): String {
    return try {
        val uiPreferences = context.appGraph.uiPreferences
        Instant.parse(BuildConfig.BUILD_TIME)
            .toLocalDateTime(context.appGraph.timeZoneContext.currentTimeZone())
            .toDateTimestampString(
                UiPreferences.dateTimeFormat(
                    uiPreferences.dateFormat.get(),
                    uiPreferences.timeFormat.get(),
                    Locale.getDefault(),
                    DateFormat.is24HourFormat(context),
                ),
            )
    } catch (_: Exception) {
        BuildConfig.BUILD_TIME
    }
}
