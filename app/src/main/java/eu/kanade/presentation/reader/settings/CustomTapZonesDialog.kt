package eu.kanade.presentation.reader.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.CustomNavigation
import eu.kanade.tachiyomi.ui.reader.viewer.navigation.CustomNavigation.CustomTapAction
import tachiyomi.core.common.preference.Preference
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomTapZonesDialog(
    preference: Preference<String>,
    defaultActions: List<CustomTapAction>,
    onDismissRequest: () -> Unit,
) {
    var actions by remember(preference) {
        mutableStateOf(CustomNavigation.deserialize(preference.get(), defaultActions))
    }
    var selectedCell by remember { mutableIntStateOf(4) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(text = stringResource(MR.strings.custom_tap_zones_title))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(MR.strings.custom_tap_zones_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Kotatsu-style 3x3 visual tap grid
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .aspectRatio(0.68f)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (row in 0 until CustomNavigation.GRID_ROWS) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                for (col in 0 until CustomNavigation.GRID_COLUMNS) {
                                    val index = row * CustomNavigation.GRID_COLUMNS + col
                                    val action = actions[index]
                                    val isSelected = index == selectedCell
                                    TapGridCell(
                                        action = action,
                                        isSelected = isSelected,
                                        onClick = {
                                            if (isSelected) {
                                                // Tapping the already-selected cell cycles its action quickly
                                                val entries = CustomTapAction.entries
                                                val next = entries[(action.ordinal + 1) % entries.size]
                                                actions = actions.toMutableList().apply { set(index, next) }
                                            } else {
                                                selectedCell = index
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                            }
                        }
                    }
                }

                // Action selector for the active cell
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val currentAction = actions[selectedCell]
                    CustomTapAction.entries.forEach { action ->
                        FilterChip(
                            selected = currentAction == action,
                            onClick = {
                                actions = actions.toMutableList().apply { set(selectedCell, action) }
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(action.region.color),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(action.titleRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }

                // Quick presets
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(MR.strings.custom_tap_zones_presets),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        PresetChip(
                            label = stringResource(MR.strings.custom_tap_preset_kotatsu),
                            onClick = { actions = CustomNavigation.DEFAULT_PAGER },
                        )
                        PresetChip(
                            label = stringResource(MR.strings.custom_tap_preset_vertical),
                            onClick = { actions = CustomNavigation.DEFAULT_WEBTOON },
                        )
                        PresetChip(
                            label = stringResource(MR.strings.custom_tap_preset_center_menu),
                            onClick = { actions = CustomNavigation.PRESET_MENU_ONLY },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    preference.set(CustomNavigation.serialize(actions))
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

@Composable
private fun TapGridCell(
    action: CustomTapAction,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val border = if (isSelected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
    val cellColor = action.region.color.copy(alpha = if (isSelected) 0.92f else 0.72f)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(cellColor)
            .border(border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(action.titleRes),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PresetChip(
    label: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}
