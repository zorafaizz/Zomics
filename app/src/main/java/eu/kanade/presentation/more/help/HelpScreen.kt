package eu.kanade.presentation.more.help

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.screen.SettingsAdvancedScreen
import eu.kanade.presentation.more.settings.screen.SettingsBrowseScreen
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.settings.screen.SettingsDownloadScreen
import eu.kanade.presentation.more.settings.screen.SettingsReaderScreen
import mihon.core.navigation.HelpSection
import mihon.core.navigation.LocalBackButtonVisibility
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Help
import mihon.icons.materialsymbols.rounded.BugReport
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.KeyboardArrowRight
import mihon.icons.materialsymbols.rounded.KeyboardArrowUp
import mihon.icons.materialsymbols.rounded.RocketLaunch
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.rounded.Storage
import mihon.icons.materialsymbols.rounded.VerifiedUser
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

private data class HelpTopic(
    val section: HelpSection,
    val icon: ImageVector,
    val titleRes: StringResource,
    val summaryRes: StringResource,
    val bodyRes: StringResource,
    val settingsActionRes: StringResource,
    val settingsRoute: NavKey,
)

private val helpTopics = listOf(
    HelpTopic(
        section = HelpSection.USAGE,
        icon = MaterialSymbols.Rounded.RocketLaunch,
        titleRes = MR.strings.help_usage_title,
        summaryRes = MR.strings.help_usage_summary,
        bodyRes = MR.strings.help_usage_body,
        settingsActionRes = MR.strings.help_open_reader_settings,
        settingsRoute = SettingsReaderScreen,
    ),
    HelpTopic(
        section = HelpSection.FAQ,
        icon = MaterialSymbols.AutoMirroredRounded.Help,
        titleRes = MR.strings.help_faq_title,
        summaryRes = MR.strings.help_faq_summary,
        bodyRes = MR.strings.help_faq_body,
        settingsActionRes = MR.strings.help_open_browse_settings,
        settingsRoute = SettingsBrowseScreen,
    ),
    HelpTopic(
        section = HelpSection.BACKUP,
        icon = MaterialSymbols.Rounded.Storage,
        titleRes = MR.strings.help_backup_title,
        summaryRes = MR.strings.help_backup_summary,
        bodyRes = MR.strings.help_backup_body,
        settingsActionRes = MR.strings.help_open_data_settings,
        settingsRoute = SettingsDataScreen,
    ),
    HelpTopic(
        section = HelpSection.DOWNLOADS,
        icon = MaterialSymbols.Rounded.Download,
        titleRes = MR.strings.help_downloads_title,
        summaryRes = MR.strings.help_downloads_summary,
        bodyRes = MR.strings.help_downloads_body,
        settingsActionRes = MR.strings.help_open_download_settings,
        settingsRoute = SettingsDownloadScreen,
    ),
    HelpTopic(
        section = HelpSection.TROUBLESHOOTING,
        icon = MaterialSymbols.Rounded.BugReport,
        titleRes = MR.strings.help_troubleshooting_title,
        summaryRes = MR.strings.help_troubleshooting_summary,
        bodyRes = MR.strings.help_troubleshooting_body,
        settingsActionRes = MR.strings.help_open_advanced_settings,
        settingsRoute = SettingsAdvancedScreen,
    ),
)

@Composable
fun HelpScreen(
    initialSection: HelpSection? = null,
) {
    val backVisibility = LocalBackButtonVisibility.current
    val navigator = LocalNavigator.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }
    val expandedState = remember(initialSection) {
        mutableStateMapOf<HelpSection, Boolean>().apply {
            if (initialSection != null) {
                this[initialSection] = true
            } else {
                this[HelpSection.USAGE] = true
            }
        }
    }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(MR.strings.label_help),
                navigateUp = {
                    navigator.pop()
                    Unit
                }.takeIf { backVisibility },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { contentPadding ->
        val query = searchQuery.trim()
        val resolvedTopics = helpTopics.map { topic ->
            Triple(
                topic,
                stringResource(topic.titleRes),
                Pair(
                    stringResource(topic.summaryRes),
                    stringResource(topic.bodyRes),
                ),
            )
        }.filter { (topic, title, summaryAndBody) ->
            val sectionMatches = selectedSection == null || topic.section == selectedSection
            val queryMatches = query.isEmpty() ||
                title.contains(query, ignoreCase = true) ||
                summaryAndBody.first.contains(query, ignoreCase = true) ||
                summaryAndBody.second.contains(query, ignoreCase = true)
            sectionMatches && queryMatches
        }

        val allExpanded = resolvedTopics.isNotEmpty() &&
            resolvedTopics.all { (topic, _, _) -> expandedState[topic.section] == true }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "offline_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(MR.strings.help_offline_badge),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = stringResource(MR.strings.help_offline_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }

            item(key = "search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    placeholder = { Text(stringResource(MR.strings.help_search_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = MaterialSymbols.Rounded.Close,
                                    contentDescription = null,
                                )
                            }
                        }
                    },
                )
            }

            item(key = "chips") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedSection == null,
                            onClick = { selectedSection = null },
                            label = { Text(stringResource(MR.strings.help_all_topics)) },
                        )
                        helpTopics.forEach { topic ->
                            val isSelected = selectedSection == topic.section
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedSection = if (isSelected) null else topic.section
                                    expandedState[topic.section] = true
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = topic.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = { Text(stringResource(topic.titleRes)) },
                            )
                        }
                    }

                    if (resolvedTopics.size > 1 && searchQuery.isBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = {
                                    val target = !allExpanded
                                    resolvedTopics.forEach { (topic, _, _) ->
                                        expandedState[topic.section] = target
                                    }
                                },
                            ) {
                                Text(
                                    text = stringResource(
                                        if (allExpanded) {
                                            MR.strings.help_collapse_all
                                        } else {
                                            MR.strings.help_expand_all
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (resolvedTopics.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = MaterialSymbols.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = stringResource(MR.strings.help_empty_search),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = {
                                    searchQuery = ""
                                    selectedSection = null
                                },
                            ) {
                                Text(stringResource(MR.strings.help_reset_search))
                            }
                        }
                    }
                }
            } else {
                items(resolvedTopics, key = { it.first.section.name }) { (topic, title, summaryAndBody) ->
                    val (summary, body) = summaryAndBody
                    val isExpanded = searchQuery.isNotBlank() ||
                        selectedSection == topic.section ||
                        (expandedState[topic.section] == true)

                    ElevatedCard(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedState[topic.section] = !isExpanded
                                }
                                .padding(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = topic.icon,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = if (isExpanded) {
                                        MaterialSymbols.Rounded.KeyboardArrowUp
                                    } else {
                                        MaterialSymbols.Rounded.KeyboardArrowDown
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            AnimatedVisibility(visible = isExpanded) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    )
                                    body.lines()
                                        .filter { it.isNotBlank() }
                                        .forEach { line ->
                                            HelpBulletLine(line = line)
                                        }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        FilledTonalButton(
                                            onClick = { navigator.push(topic.settingsRoute) },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        ) {
                                            Text(text = stringResource(topic.settingsActionRes))
                                            Icon(
                                                imageVector = MaterialSymbols.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .padding(start = 4.dp)
                                                    .size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpBulletLine(line: String) {
    val cleanLine = line.trim().removePrefix("•").trim()
    val colonIndex = cleanLine.indexOf(':')
    val styledText = if (colonIndex in 1..42) {
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                append(cleanLine.substring(0, colonIndex + 1))
            }
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                append(cleanLine.substring(colonIndex + 1))
            }
        }
    } else {
        buildAnnotatedString {
            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                append(cleanLine)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = styledText,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
