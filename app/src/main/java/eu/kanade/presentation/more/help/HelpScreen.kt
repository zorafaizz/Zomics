package eu.kanade.presentation.more.help

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import mihon.core.navigation.HelpSection
import mihon.core.navigation.LocalBackButtonVisibility
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.automirroredrounded.Help
import mihon.icons.materialsymbols.rounded.BugReport
import mihon.icons.materialsymbols.rounded.Close
import mihon.icons.materialsymbols.rounded.Download
import mihon.icons.materialsymbols.rounded.KeyboardArrowDown
import mihon.icons.materialsymbols.rounded.KeyboardArrowUp
import mihon.icons.materialsymbols.rounded.RocketLaunch
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.rounded.Storage
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

private data class HelpTopic(
    val section: HelpSection,
    val icon: ImageVector,
    val titleRes: StringResource,
    val summaryRes: StringResource,
    val bodyRes: StringResource,
)

private val helpTopics = listOf(
    HelpTopic(
        section = HelpSection.USAGE,
        icon = MaterialSymbols.Rounded.RocketLaunch,
        titleRes = MR.strings.help_usage_title,
        summaryRes = MR.strings.help_usage_summary,
        bodyRes = MR.strings.help_usage_body,
    ),
    HelpTopic(
        section = HelpSection.FAQ,
        icon = MaterialSymbols.AutoMirroredRounded.Help,
        titleRes = MR.strings.help_faq_title,
        summaryRes = MR.strings.help_faq_summary,
        bodyRes = MR.strings.help_faq_body,
    ),
    HelpTopic(
        section = HelpSection.BACKUP,
        icon = MaterialSymbols.Rounded.Storage,
        titleRes = MR.strings.help_backup_title,
        summaryRes = MR.strings.help_backup_summary,
        bodyRes = MR.strings.help_backup_body,
    ),
    HelpTopic(
        section = HelpSection.DOWNLOADS,
        icon = MaterialSymbols.Rounded.Download,
        titleRes = MR.strings.help_downloads_title,
        summaryRes = MR.strings.help_downloads_summary,
        bodyRes = MR.strings.help_downloads_body,
    ),
    HelpTopic(
        section = HelpSection.TROUBLESHOOTING,
        icon = MaterialSymbols.Rounded.BugReport,
        titleRes = MR.strings.help_troubleshooting_title,
        summaryRes = MR.strings.help_troubleshooting_summary,
        bodyRes = MR.strings.help_troubleshooting_body,
    ),
)

@Composable
fun HelpScreen(
    initialSection: HelpSection? = null,
) {
    val navigator = LocalNavigator.current
    val backVisibility = LocalBackButtonVisibility.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedSection by remember(initialSection) { mutableStateOf(initialSection) }
    val expandedState = remember(initialSection) {
        mutableStateMapOf<HelpSection, Boolean>().apply {
            val defaultExpanded = initialSection ?: HelpSection.USAGE
            this[defaultExpanded] = true
        }
    }

    val resolvedTopics = helpTopics.map { topic ->
        Triple(
            topic,
            stringResource(topic.titleRes),
            stringResource(topic.summaryRes) to stringResource(topic.bodyRes),
        )
    }.filter { (topic, title, summaryAndBody) ->
        val matchesSection = selectedSection == null || topic.section == selectedSection
        val q = searchQuery.trim()
        val matchesQuery = q.isEmpty() ||
            title.contains(q, ignoreCase = true) ||
            summaryAndBody.first.contains(q, ignoreCase = true) ||
            summaryAndBody.second.contains(q, ignoreCase = true)
        matchesSection && matchesQuery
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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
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
                            label = { Text(stringResource(topic.titleRes)) },
                        )
                    }
                }
            }

            if (resolvedTopics.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(MR.strings.help_empty_search),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else {
                items(resolvedTopics, key = { it.first.section.name }) { (topic, title, summaryAndBody) ->
                    val (summary, body) = summaryAndBody
                    val isExpanded = searchQuery.isNotBlank() ||
                        selectedSection == topic.section ||
                        (expandedState[topic.section] == true)

                    ElevatedCard(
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
                                Icon(
                                    imageVector = topic.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium,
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
                                Column {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = body,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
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
