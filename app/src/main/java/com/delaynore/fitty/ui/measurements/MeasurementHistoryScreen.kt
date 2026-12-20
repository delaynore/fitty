package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.BodyMeasurementEntry
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.MeasurementHistoryPeriod
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HISTORY_ENTRY_DATE_TIME_FORMAT =
    DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))

private fun formatHistoryEntryDateTime(minuteMillis: Long): String =
    Instant.ofEpochMilli(minuteMillis)
        .atZone(ZoneId.systemDefault())
        .format(HISTORY_ENTRY_DATE_TIME_FORMAT)

@Composable
internal fun MeasurementHistoryScreen(
    viewModel: MeasurementHistoryViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MeasurementHistoryContent(
        state = state,
        onBack = onBack,
        onSelectPeriod = viewModel::selectPeriod,
        onSelectMetric = viewModel::selectMetric,
        onResetFilters = viewModel::resetFilters,
        onOpenEntry = onOpenEntry,
    )
}

@Composable
internal fun MeasurementHistoryContent(
    state: MeasurementHistoryUiState,
    onBack: () -> Unit,
    onSelectPeriod: (MeasurementHistoryPeriod) -> Unit,
    onSelectMetric: (String?) -> Unit,
    onResetFilters: () -> Unit,
    onOpenEntry: (Long) -> Unit,
) {
    val metricsById = state.metrics.associateBy { it.id }

    ScreenColumn(scrollState = rememberScrollState()) {
        PageHeader(title = "История замеров", onBack = onBack)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MeasurementHistoryPeriod.entries.forEach { period ->
                FilterChip(
                    selected = state.selectedPeriod == period,
                    onClick = { onSelectPeriod(period) },
                    label = { Text(period.label) },
                    modifier = Modifier.testTag("history-period-${period.name}"),
                )
            }
        }

        if (state.metrics.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.selectedMetricId == null,
                    onClick = { onSelectMetric(null) },
                    label = { Text("Все показатели") },
                    modifier = Modifier.testTag("history-metric-all"),
                )
                state.metrics.forEach { metric ->
                    FilterChip(
                        selected = state.selectedMetricId == metric.id,
                        onClick = { onSelectMetric(metric.id) },
                        label = { Text(metric.name) },
                        modifier = Modifier.testTag("history-metric-${metric.id}"),
                    )
                }
            }
        }

        if (state.hasActiveFilters) {
            TextButton(
                onClick = onResetFilters,
                modifier = Modifier.testTag("history-reset-filters"),
            ) {
                Text("Сбросить фильтры")
            }
        }

        if (state.monthGroups.isEmpty() && !state.isLoading) {
            Text(
                text = if (state.hasActiveFilters) {
                    "Нет записей по выбранным фильтрам"
                } else {
                    "Записей пока нет"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(vertical = 16.dp)
                    .testTag("history-empty-state"),
            )
        } else {
            state.monthGroups.forEach { group ->
                Text(
                    text = group.label,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 4.dp)
                        .testTag("history-month-${group.yearMonth}"),
                )
                group.entries.forEach { entry ->
                    MeasurementHistoryEntryRow(
                        entry = entry,
                        metricsById = metricsById,
                        onClick = { onOpenEntry(entry.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MeasurementHistoryEntryRow(
    entry: BodyMeasurementEntry,
    metricsById: Map<String, BodyMetric>,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("history-entry-${entry.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatHistoryEntryDateTime(entry.recordedAtMinuteMillis),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${entry.measurements.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
            entry.measurements.forEach { measurement ->
                val metric = metricsById[measurement.metricId]
                val name = metric?.name ?: measurement.metricId
                val unit = metric?.unit.orEmpty()
                val sideSuffix = if (measurement.side != MeasurementSide.UNSPECIFIED) {
                    " (${measurement.side.label.lowercase(Locale.forLanguageTag("ru"))})"
                } else {
                    ""
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "$name$sideSuffix",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    val kind = metric?.kind ?: BodyMetricKind.BODY_WEIGHT
                    Text(
                        text = "${formatMeasurementValue(measurement.value, kind)} $unit".trim(),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
