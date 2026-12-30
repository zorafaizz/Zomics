package eu.kanade.presentation.more.diagnostics

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.data.diagnostics.DeviceSnapshot
import eu.kanade.tachiyomi.data.diagnostics.ProfileRecommendation
import eu.kanade.tachiyomi.data.diagnostics.RecommendationReason
import eu.kanade.tachiyomi.data.diagnostics.SpeedTestSample
import eu.kanade.tachiyomi.ui.diagnostics.DiagnosticsUiState
import eu.kanade.tachiyomi.ui.diagnostics.DiagnosticsViewModel
import eu.kanade.tachiyomi.util.system.toast
import mihon.core.navigation.LocalNavigator
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Autorenew
import mihon.icons.materialsymbols.rounded.MobileGear
import mihon.icons.materialsymbols.rounded.QueryStats
import mihon.icons.materialsymbols.rounded.Refresh
import mihon.icons.materialsymbols.rounded.RocketLaunch
import mihon.icons.materialsymbols.rounded.Save
import mihon.icons.materialsymbols.rounded.Storage
import mihon.icons.materialsymbols.rounded.SwapCalls
import mihon.icons.materialsymbols.rounded.VerifiedUser
import mihon.icons.materialsymbols.roundedfilled.CheckCircle
import mihon.icons.materialsymbols.roundedfilled.PlayArrow
import tachiyomi.domain.download.model.DownloadProfile
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import java.util.Locale
import kotlin.math.max
import tachiyomi.core.common.i18n.stringResource as contextStringResource

@Composable
fun DiagnosticsScreen() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<DiagnosticsViewModel>()
    val state by viewModel.state.collectAsState()

    LaunchedEffect(state.applyConfirmedCount) {
        if (state.applyConfirmedCount > 0) {
            val profileName = context.getProfileDisplayName(state.activeProfile)
            context.toast(
                context.contextStringResource(
                    MR.strings.diagnostics_applied_toast,
                    profileName,
                ),
            )
        }
    }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = stringResource(MR.strings.diagnostics_title),
                navigateUp = navigator::pop,
                actions = {
                    IconButton(onClick = viewModel::refresh) {
                        Icon(
                            imageVector = MaterialSymbols.Rounded.Refresh,
                            contentDescription = stringResource(MR.strings.action_webview_refresh),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { contentPadding ->
        DiagnosticsContent(
            state = state,
            contentPadding = contentPadding,
            onRunBenchmark = viewModel::runBenchmark,
            onSelectProfile = viewModel::selectProfile,
            onApplyProfile = viewModel::applySelectedProfile,
        )
    }
}

@Composable
private fun DiagnosticsContent(
    state: DiagnosticsUiState,
    contentPadding: PaddingValues,
    onRunBenchmark: () -> Unit,
    onSelectProfile: (DownloadProfile) -> Unit,
    onApplyProfile: () -> Unit,
) {
    val context = LocalContext.current
    val snapshot = state.snapshot

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "telemetry") {
            TelemetrySection(snapshot = snapshot, state = state, context = context)
        }

        item(key = "speed_test") {
            SpeedBenchmarkCard(
                state = state,
                onRunBenchmark = onRunBenchmark,
            )
        }

        item(key = "recommendation") {
            state.recommendation?.let { recommendation ->
                RecommendationCard(recommendation = recommendation)
            }
        }

        item(key = "profiles") {
            ProfileSelectionSection(
                selectedProfile = state.selectedProfile,
                activeProfile = state.activeProfile,
                recommendedProfile = state.recommendation?.profile,
                onSelectProfile = onSelectProfile,
                onApplyProfile = onApplyProfile,
            )
        }
    }
}

@Composable
private fun TelemetrySection(
    snapshot: DeviceSnapshot?,
    state: DiagnosticsUiState,
    context: android.content.Context,
) {
    val ramUsed = remember(snapshot) {
        snapshot?.let { (it.totalRamBytes - it.availableRamBytes).coerceAtLeast(0L) } ?: 0L
    }
    val ramFraction = if (snapshot != null && snapshot.totalRamBytes > 0L) {
        (ramUsed.toFloat() / snapshot.totalRamBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val storageUsed = remember(snapshot) {
        snapshot?.let { (it.totalStorageBytes - it.freeStorageBytes).coerceAtLeast(0L) } ?: 0L
    }
    val storageFraction = if (snapshot != null && snapshot.totalStorageBytes > 0L) {
        (storageUsed.toFloat() / snapshot.totalStorageBytes.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val speedLabel = state.speedTestResult?.let {
        String.format(Locale.getDefault(), "%.1f Mbps", it.avgThroughputMbps)
    } ?: if (snapshot?.isOnline == true) {
        stringResource(MR.strings.diagnostics_not_tested_short)
    } else {
        stringResource(MR.strings.diagnostics_offline)
    }

    val networkType = when {
        snapshot == null -> "-"
        !snapshot.isOnline -> stringResource(MR.strings.diagnostics_offline)
        snapshot.isWifi -> "Wi-Fi • ${state.speedTestResult?.avgLatencyMs?.takeIf {
            it > 0
        }?.let { "$it ms" } ?: stringResource(MR.strings.diagnostics_ready)}"
        else -> "${stringResource(MR.strings.diagnostics_cellular)} • ${state.speedTestResult?.avgLatencyMs?.takeIf {
            it > 0
        }?.let { "$it ms" } ?: stringResource(MR.strings.diagnostics_ready)}"
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MetricCard(
                modifier = Modifier.weight(1f),
                icon = MaterialSymbols.Rounded.MobileGear,
                title = stringResource(MR.strings.diagnostics_ram_title),
                value = snapshot?.let { Formatter.formatShortFileSize(context, it.availableRamBytes) } ?: "-",
                subtitle = snapshot?.let {
                    "${stringResource(
                        MR.strings.diagnostics_free_of,
                    )} ${Formatter.formatShortFileSize(context, it.totalRamBytes)}"
                } ?: "",
                progress = ramFraction,
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                icon = MaterialSymbols.Rounded.QueryStats,
                title = stringResource(MR.strings.diagnostics_cpu_title),
                value = snapshot?.let { "${it.cpuCores} Core" } ?: "-",
                subtitle = snapshot?.let {
                    val freq = it.cpuMaxFreqMhz?.let { mhz -> " • $mhz MHz" } ?: ""
                    "${it.cpuAbi.ifEmpty { "ARM" }}$freq"
                } ?: "",
                progress = null,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MetricCard(
                modifier = Modifier.weight(1f),
                icon = MaterialSymbols.Rounded.Storage,
                title = stringResource(MR.strings.diagnostics_storage_title),
                value = snapshot?.let { Formatter.formatShortFileSize(context, it.freeStorageBytes) } ?: "-",
                subtitle = snapshot?.let {
                    "${stringResource(
                        MR.strings.diagnostics_free_of,
                    )} ${Formatter.formatShortFileSize(context, it.totalStorageBytes)}"
                } ?: "",
                progress = storageFraction,
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                icon = MaterialSymbols.Rounded.SwapCalls,
                title = stringResource(MR.strings.diagnostics_network_title),
                value = speedLabel,
                subtitle = networkType,
                progress = null,
            )
        }
    }
}

@Composable
private fun MetricCard(
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                )
            }
        }
    }
}

@Composable
private fun SpeedBenchmarkCard(
    state: DiagnosticsUiState,
    onRunBenchmark: () -> Unit,
) {
    val result = state.speedTestResult
    val samples = state.liveSamples

    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(MR.strings.diagnostics_chart_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(MR.strings.diagnostics_chart_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = onRunBenchmark,
                    enabled = !state.isRunningBenchmark,
                ) {
                    if (state.isRunningBenchmark) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(stringResource(MR.strings.diagnostics_testing_btn))
                    } else {
                        Icon(
                            imageVector = MaterialSymbols.RoundedFilled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(18.dp),
                        )
                        Text(stringResource(MR.strings.diagnostics_run_test_btn))
                    }
                }
            }

            if (samples.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = state.benchmarkError ?: stringResource(MR.strings.diagnostics_chart_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.benchmarkError != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            } else {
                DiagnosticsThroughputChart(
                    samples = samples,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp),
                )
            }

            if (result != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SummaryChip(
                        label = stringResource(MR.strings.diagnostics_avg_speed),
                        value = String.format(Locale.getDefault(), "%.1f Mbps", result.avgThroughputMbps),
                        modifier = Modifier.weight(1f),
                    )
                    SummaryChip(
                        label = stringResource(MR.strings.diagnostics_peak_speed),
                        value = String.format(Locale.getDefault(), "%.1f Mbps", result.peakThroughputMbps),
                        modifier = Modifier.weight(1f),
                    )
                    SummaryChip(
                        label = stringResource(MR.strings.diagnostics_latency),
                        value = if (result.avgLatencyMs > 0) "${result.avgLatencyMs} ms" else "-",
                        modifier = Modifier.weight(1f),
                    )
                }
            } else if (state.benchmarkError != null && samples.isNotEmpty()) {
                Text(
                    text = state.benchmarkError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SummaryChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun DiagnosticsThroughputChart(
    samples: List<SpeedTestSample>,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val latencyColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val maxMbps = max(1f, (samples.maxOfOrNull { it.throughputMbps } ?: 1f) * 1.15f)
    val maxLatency = max(1f, (samples.maxOfOrNull { it.latencyMs } ?: 100).toFloat() * 1.25f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Horizontal grid lines
                for (step in 1..3) {
                    val y = h * (step / 4f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                val count = samples.size
                val stepX = if (count > 1) w / (count - 1).toFloat() else w / 2f
                val barWidth = max(6.dp.toPx(), (w / max(count, 4)) * 0.28f)

                val linePath = Path()
                val fillPath = Path()

                samples.forEachIndexed { idx, sample ->
                    val x = if (count == 1) w / 2f else idx * stepX
                    val y = h - (sample.throughputMbps / maxMbps).coerceIn(0f, 1f) * (h * 0.86f) - (h * 0.04f)

                    if (sample.latencyMs > 0) {
                        val latH = (sample.latencyMs / maxLatency).coerceIn(0.05f, 0.5f) * h
                        drawRoundRect(
                            color = latencyColor,
                            topLeft = Offset(x - barWidth / 2f, h - latH),
                            size = Size(barWidth, latH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }

                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    if (idx == count - 1) {
                        fillPath.lineTo(x, h)
                        fillPath.close()
                    }
                }

                if (count > 1) {
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)),
                        ),
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                }

                samples.forEachIndexed { idx, sample ->
                    val x = if (count == 1) w / 2f else idx * stepX
                    val y = h - (sample.throughputMbps / maxMbps).coerceIn(0f, 1f) * (h * 0.86f) - (h * 0.04f)
                    drawCircle(
                        color = lineColor,
                        radius = 4.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecommendationCard(recommendation: ProfileRecommendation) {
    val reasonText = when (recommendation.reason) {
        RecommendationReason.LOW_STORAGE_OR_RAM -> stringResource(MR.strings.diagnostics_reason_low_spec)
        RecommendationReason.SLOW_OR_METERED_NETWORK -> stringResource(MR.strings.diagnostics_reason_slow_network)
        RecommendationReason.HIGH_PERFORMANCE -> stringResource(MR.strings.diagnostics_reason_high_perf)
        RecommendationReason.BALANCED_DEFAULT -> stringResource(MR.strings.diagnostics_reason_balanced)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MaterialSymbols.Rounded.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(26.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${stringResource(MR.strings.diagnostics_recommendation_title)}: ${
                        profileTitle(recommendation.profile)
                    }",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = reasonText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                )
            }
        }
    }
}

@Composable
private fun ProfileSelectionSection(
    selectedProfile: DownloadProfile,
    activeProfile: DownloadProfile,
    recommendedProfile: DownloadProfile?,
    onSelectProfile: (DownloadProfile) -> Unit,
    onApplyProfile: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(MR.strings.diagnostics_profiles_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        DownloadProfile.entries.forEach { profile ->
            val isSelected = selectedProfile == profile
            val isActive = activeProfile == profile
            val isRecommended = recommendedProfile == profile
            val icon = when (profile) {
                DownloadProfile.SAVER -> MaterialSymbols.Rounded.Save
                DownloadProfile.BALANCED -> MaterialSymbols.Rounded.Autorenew
                DownloadProfile.TURBO -> MaterialSymbols.Rounded.RocketLaunch
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = if (isSelected) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectProfile(profile) },
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = profileTitle(profile),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (isRecommended) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(MR.strings.diagnostics_badge_recommended),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (isActive) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                ) {
                                    Text(
                                        text = stringResource(MR.strings.diagnostics_badge_active),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        Text(
                            text = profileSummary(profile),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (isSelected) {
                        Icon(
                            imageVector = MaterialSymbols.RoundedFilled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Button(
            onClick = onApplyProfile,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(
                text = stringResource(MR.strings.diagnostics_apply_btn),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun profileTitle(profile: DownloadProfile): String {
    return when (profile) {
        DownloadProfile.SAVER -> stringResource(MR.strings.diagnostics_profile_saver)
        DownloadProfile.BALANCED -> stringResource(MR.strings.diagnostics_profile_balanced)
        DownloadProfile.TURBO -> stringResource(MR.strings.diagnostics_profile_turbo)
    }
}

@Composable
private fun profileSummary(profile: DownloadProfile): String {
    val compressionLabel = if (profile.compressDownloadedImages) {
        stringResource(MR.strings.diagnostics_compression_on, profile.compressionQuality)
    } else {
        stringResource(MR.strings.diagnostics_compression_off)
    }
    return stringResource(
        MR.strings.diagnostics_profile_specs,
        profile.parallelSourceLimit,
        profile.parallelPageLimit,
        compressionLabel,
    )
}

private fun android.content.Context.getProfileDisplayName(profile: DownloadProfile): String {
    val res = when (profile) {
        DownloadProfile.SAVER -> MR.strings.diagnostics_profile_saver
        DownloadProfile.BALANCED -> MR.strings.diagnostics_profile_balanced
        DownloadProfile.TURBO -> MR.strings.diagnostics_profile_turbo
    }
    return contextStringResource(res)
}
