package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.MILLIS_PER_MINUTE
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val MEASUREMENT_DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("ru"))

private fun formatMeasurementValue(value: Double, kind: BodyMetricKind = BodyMetricKind.BODY_WEIGHT): String =
    if (kind == BodyMetricKind.CUSTOM) {
        String.format(Locale.forLanguageTag("ru"), "%.2f", value)
            .trimEnd('0')
            .trimEnd(',')
    } else {
        String.format(Locale.forLanguageTag("ru"), "%.1f", value)
    }

private fun formatMeasurementDelta(delta: Double, unit: String, kind: BodyMetricKind = BodyMetricKind.BODY_WEIGHT): String {
    val sign = if (delta > 0) "+" else if (delta < 0) "−" else ""
    val suffix = if (unit.isNotBlank()) " $unit" else ""
    return "$sign${formatMeasurementValue(abs(delta), kind)}$suffix"
}

private fun formatMinuteMillis(minuteMillis: Long): String =
    Instant.ofEpochMilli(minuteMillis)
        .atZone(ZoneId.systemDefault())
        .format(MEASUREMENT_DATE_FORMAT)

@Composable
internal fun BodyMeasurementsScreen(
    viewModel: BodyMeasurementsViewModel,
    onBack: () -> Unit,
    onOpenArchive: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BodyMeasurementsContent(
        state = state,
        onBack = onBack,
        onOpenEntry = viewModel::openEntrySheet,
        onDismissEntry = viewModel::dismissEntrySheet,
        onDraftChange = viewModel::updateDraft,
        onMinuteChange = viewModel::updateEntryMinute,
        onSubmitEntry = { viewModel.submitEntry() },
        onConfirmReplace = viewModel::confirmReplaceConflicts,
        onDismissConflicts = viewModel::dismissConflicts,
        onConfirmDeviation = viewModel::confirmDeviationWarnings,
        onDismissDeviation = viewModel::dismissDeviationWarnings,
        onOpenCreateCustomMetric = viewModel::openCreateCustomMetric,
        onEditCustomMetric = viewModel::openEditCustomMetric,
        onOpenArchive = onOpenArchive,
        onDismissCustomMetricEditor = viewModel::dismissCustomMetricEditor,
        onCustomMetricNameChange = viewModel::updateCustomMetricName,
        onCustomMetricUnitChange = viewModel::updateCustomMetricUnit,
        onCustomMetricSupportsSideChange = viewModel::updateCustomMetricSupportsSide,
        onSaveCustomMetric = viewModel::saveCustomMetric,
        onArchiveCustomMetric = viewModel::archiveEditingCustomMetric,
        onRequestDeleteCustomMetric = viewModel::requestDeleteEditingCustomMetric,
        onDismissDeleteCustomMetric = viewModel::dismissDeleteEditingCustomMetric,
        onConfirmDeleteCustomMetric = viewModel::confirmDeleteEditingCustomMetric,
    )
}

@Composable
internal fun BodyMeasurementsContent(
    state: BodyMeasurementsUiState,
    onBack: () -> Unit,
    onOpenEntry: () -> Unit,
    onDismissEntry: () -> Unit,
    onDraftChange: (String, String) -> Unit,
    onMinuteChange: (Long) -> Unit,
    onSubmitEntry: () -> Unit,
    onConfirmReplace: () -> Unit,
    onDismissConflicts: () -> Unit,
    onConfirmDeviation: () -> Unit,
    onDismissDeviation: () -> Unit,
    onOpenCreateCustomMetric: () -> Unit = {},
    onEditCustomMetric: (BodyMetric) -> Unit = {},
    onOpenArchive: () -> Unit = {},
    onDismissCustomMetricEditor: () -> Unit = {},
    onCustomMetricNameChange: (String) -> Unit = {},
    onCustomMetricUnitChange: (String) -> Unit = {},
    onCustomMetricSupportsSideChange: (Boolean) -> Unit = {},
    onSaveCustomMetric: () -> Unit = {},
    onArchiveCustomMetric: () -> Unit = {},
    onRequestDeleteCustomMetric: () -> Unit = {},
    onDismissDeleteCustomMetric: () -> Unit = {},
    onConfirmDeleteCustomMetric: () -> Unit = {},
) {
    ScreenColumn(scrollState = rememberScrollState()) {
        PageHeader(title = "Замеры тела", onBack = onBack)

        Button(
            onClick = onOpenEntry,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("body-measurements-add-button"),
        ) {
            Text("Добавить замеры")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onOpenCreateCustomMetric,
                modifier = Modifier
                    .weight(1f)
                    .testTag("body-measurements-create-custom-button"),
            ) {
                Text("Свой показатель")
            }
            OutlinedButton(
                onClick = onOpenArchive,
                modifier = Modifier
                    .weight(1f)
                    .testTag("body-measurements-archive-button"),
            ) {
                Text("Архив")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.summaries.forEach { summary ->
                BodyMetricSummaryCard(
                    summary = summary,
                    onClick = if (!summary.metric.isBuiltIn) {
                        { onEditCustomMetric(summary.metric) }
                    } else {
                        null
                    },
                )
            }
        }
    }

    state.customMetricEditor?.let { editorState ->
        CustomMetricEditorSheet(
            state = editorState,
            onDismiss = onDismissCustomMetricEditor,
            onNameChange = onCustomMetricNameChange,
            onUnitChange = onCustomMetricUnitChange,
            onSupportsSideChange = onCustomMetricSupportsSideChange,
            onSave = onSaveCustomMetric,
            onArchive = onArchiveCustomMetric,
            onRequestDelete = onRequestDeleteCustomMetric,
            onDismissDelete = onDismissDeleteCustomMetric,
            onConfirmDelete = onConfirmDeleteCustomMetric,
        )
    }

    if (state.isEntrySheetOpen) {
        BodyMeasurementEntrySheet(
            state = state,
            onDismiss = onDismissEntry,
            onDraftChange = onDraftChange,
            onMinuteChange = onMinuteChange,
            onSubmit = onSubmitEntry,
        )
    }

    if (state.pendingConflicts.isNotEmpty()) {
        val names = state.pendingConflicts.joinToString(", ") { it.metricName }
        AlertDialog(
            onDismissRequest = onDismissConflicts,
            title = { Text("Замер за эту минуту уже есть") },
            text = {
                Text("Для «$names» уже записано значение в это время. Заменить его или изменить время?")
            },
            confirmButton = {
                TextButton(onClick = onConfirmReplace) {
                    Text("Заменить значение")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissConflicts) {
                    Text("Изменить время")
                }
            },
        )
    }

    if (state.pendingDeviationWarnings.isNotEmpty()) {
        val details = state.pendingDeviationWarnings.joinToString("\n") { warning ->
            "${warning.metricName}: ${formatMeasurementValue(warning.previousValue)} → ${formatMeasurementValue(warning.newValue)} ${warning.unit}"
        }
        AlertDialog(
            onDismissRequest = onDismissDeviation,
            title = { Text("Резкое изменение") },
            text = {
                Text("Значение отличается более чем на 20% от предыдущего:\n$details\n\nСохранить?")
            },
            confirmButton = {
                TextButton(onClick = onConfirmDeviation) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeviation) {
                    Text("Отмена")
                }
            },
        )
    }
}

@Composable
private fun BodyMetricSummaryCard(
    summary: BodyMetricSummary,
    onClick: (() -> Unit)? = null,
) {
    val cardModifier = Modifier
        .fillMaxWidth()
        .testTag("metric-card-${summary.metric.id}")
        .let { base ->
            if (onClick != null) {
                base
                    .clip(MaterialTheme.shapes.large)
                    .clickable(onClick = onClick)
            } else {
                base
            }
        }
    Surface(
        modifier = cardModifier,
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = summary.metric.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (summary.metric.isPinned) {
                        Text(
                            text = "Закреплён",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    text = summary.latestRecordedAtMinuteMillis?.let(::formatMinuteMillis) ?: "Нет замеров",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val latestText = summary.latest?.let {
                    val suffix = if (summary.metric.unit.isNotBlank()) " ${summary.metric.unit}" else ""
                    "${formatMeasurementValue(it.value, summary.metric.kind)}$suffix"
                } ?: "—"
                Text(
                    text = latestText,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val deltaText = summary.delta?.let {
                    formatMeasurementDelta(it, summary.metric.unit, summary.metric.kind)
                } ?: "—"
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BodyMeasurementEntrySheet(
    state: BodyMeasurementsUiState,
    onDismiss: () -> Unit,
    onDraftChange: (String, String) -> Unit,
    onMinuteChange: (Long) -> Unit,
    onSubmit: () -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Добавить замеры",
                style = MaterialTheme.typography.headlineSmall,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Дата и время: ${formatMinuteMillis(state.entryMinuteMillis)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (state.timeError != null) {
                    Text(
                        text = state.timeError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onMinuteChange(state.entryMinuteMillis - 60L * MILLIS_PER_MINUTE) }) {
                        Text("−1 ч")
                    }
                    OutlinedButton(onClick = { onMinuteChange(state.entryMinuteMillis + 60L * MILLIS_PER_MINUTE) }) {
                        Text("+1 ч")
                    }
                    OutlinedButton(onClick = { onMinuteChange(System.currentTimeMillis()) }) {
                        Text("Сейчас")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.summaries.forEach { summary ->
                    val metric = summary.metric
                    val value = state.draftValues[metric.id].orEmpty()
                    val error = state.fieldErrors[metric.id]
                    val hint = summary.latest?.let { formatMeasurementValue(it.value, metric.kind) }
                    val labelText = if (metric.unit.isNotBlank()) "${metric.name} (${metric.unit})" else metric.name
                    OutlinedTextField(
                        value = value,
                        onValueChange = { onDraftChange(metric.id, it) },
                        label = { Text(labelText) },
                        placeholder = hint?.let { { Text(it) } },
                        isError = error != null,
                        supportingText = error?.let { { Text(it) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("measurement-input-${metric.id}"),
                    )
                }
            }

            Button(
                onClick = onSubmit,
                enabled = !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("body-measurements-save-button"),
            ) {
                Text("Сохранить")
            }
        }
    }
}
