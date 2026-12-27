package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.consumeSheetVerticalNestedScroll


@Composable
internal fun BodyMeasurementsScreen(
    viewModel: BodyMeasurementsViewModel,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit = {},
    onOpenArchive: () -> Unit = {},
    onOpenChart: (String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    UiEventEffect(
        event = state.pendingEvent,
        onConsume = viewModel::consumeEvent,
    ) { event ->
        when (event) {
            is BodyMeasurementsEvent.ShowMessage -> scope.launch {
                snackbarHostState.showSnackbar(event.text)
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        BodyMeasurementsContent(
            state = state,
            onBack = onBack,
            onOpenHistory = onOpenHistory,
            onOpenEntry = viewModel::openEntrySheet,
            onDismissEntry = viewModel::dismissEntrySheet,
            onOpenPresets = viewModel::openPresetsSheet,
            onDismissPresets = viewModel::dismissPresetsSheet,
            onSelectEntryPreset = viewModel::selectEntryPreset,
            onAddEntryMetric = viewModel::addEntryMetric,
            onCurrentTimeMillis = viewModel::currentTimeMillis,
            onTogglePin = viewModel::togglePin,
            onReorderPinned = viewModel::reorderPinnedMetric,
            onSavePreset = viewModel::savePreset,
            onDeletePreset = viewModel::deletePreset,
            onDraftChange = viewModel::updateDraft,
            onUseCurrentTimeChange = viewModel::updateUseCurrentTimeOnSave,
            onMinuteChange = viewModel::updateEntryMinute,
            onSubmitEntry = { viewModel.submitEntry() },
            onConfirmReplace = viewModel::confirmReplaceConflicts,
            onDismissConflicts = viewModel::dismissConflicts,
            onConfirmDeviation = viewModel::confirmDeviationWarnings,
            onDismissDeviation = viewModel::dismissDeviationWarnings,
            onConfirmAffectedWorkouts = viewModel::confirmAffectedWorkoutsWarning,
            onDismissAffectedWorkouts = viewModel::dismissAffectedWorkoutsWarning,
            onOpenCreateCustomMetric = viewModel::openCreateCustomMetric,
            onEditCustomMetric = viewModel::openEditCustomMetric,
            onOpenArchive = onOpenArchive,
            onOpenChart = onOpenChart,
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
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

@Composable
internal fun BodyMeasurementsContent(
    state: BodyMeasurementsUiState,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit = {},
    onOpenEntry: () -> Unit,
    onDismissEntry: () -> Unit,
    onOpenPresets: () -> Unit = {},
    onDismissPresets: () -> Unit = {},
    onSelectEntryPreset: (String?) -> Unit = {},
    onAddEntryMetric: (String) -> Unit = {},
    onCurrentTimeMillis: () -> Long = System::currentTimeMillis,
    onTogglePin: (String, Boolean) -> Unit = { _, _ -> },
    onReorderPinned: (String, Int) -> Unit = { _, _ -> },
    onSavePreset: (String?, String, List<String>) -> Unit = { _, _, _ -> },
    onDeletePreset: (String) -> Unit = {},
    onDraftChange: (String, MeasurementSide, String) -> Unit,
    onUseCurrentTimeChange: (Boolean) -> Unit = {},
    onMinuteChange: (Long) -> Unit,
    onSubmitEntry: () -> Unit,
    onConfirmReplace: () -> Unit,
    onDismissConflicts: () -> Unit,
    onConfirmDeviation: () -> Unit,
    onDismissDeviation: () -> Unit,
    onConfirmAffectedWorkouts: () -> Unit = {},
    onDismissAffectedWorkouts: () -> Unit = {},
    onOpenCreateCustomMetric: () -> Unit = {},
    onEditCustomMetric: (BodyMetric) -> Unit = {},
    onOpenArchive: () -> Unit = {},
    onOpenChart: (String) -> Unit = {},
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
    val summariesByMetric = state.summaries.groupBy { it.metric.id }

    ScreenColumn(scrollState = rememberScrollState()) {
        PageHeader(title = "Замеры тела", onBack = onBack)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onOpenEntry,
                modifier = Modifier
                    .weight(1f)
                    .testTag("body-measurements-add-button"),
            ) {
                Text("Добавить замеры")
            }
            OutlinedButton(
                onClick = onOpenPresets,
                modifier = Modifier.testTag("body-measurements-presets-button"),
            ) {
                Text("Наборы")
            }
        }

        OutlinedButton(
            onClick = onOpenHistory,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("body-measurements-history-button"),
        ) {
            Text("История записей")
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
            summariesByMetric.values.forEach { metricSummaries ->
                val metric = metricSummaries.first().metric
                if (metric.supportsSide) {
                    PairedBodyMetricSummaryCard(
                        metric = metric,
                        summaries = metricSummaries,
                        onClick = { onOpenChart(metric.id) },
                        onEdit = if (!metric.isBuiltIn) {
                            { onEditCustomMetric(metric) }
                        } else {
                            null
                        },
                    )
                } else {
                    BodyMetricSummaryCard(
                        summary = metricSummaries.first(),
                        onClick = { onOpenChart(metric.id) },
                        onEdit = if (!metric.isBuiltIn) {
                            { onEditCustomMetric(metric) }
                        } else {
                            null
                        },
                    )
                }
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

    if (state.isPresetsSheetOpen) {
        BodyMetricPresetsSheet(
            metrics = state.summaries.map { it.metric }.distinctBy { it.id },
            presets = state.presets,
            onDismiss = onDismissPresets,
            onTogglePin = onTogglePin,
            onReorderPinned = onReorderPinned,
            onSavePreset = onSavePreset,
            onDeletePreset = onDeletePreset,
        )
    }

    if (state.isEntrySheetOpen) {
        BodyMeasurementEntrySheet(
            state = state,
            onDismiss = onDismissEntry,
            onSelectPreset = onSelectEntryPreset,
            onAddMetric = onAddEntryMetric,
            onCurrentTimeMillis = onCurrentTimeMillis,
            onDraftChange = onDraftChange,
            onUseCurrentTimeChange = onUseCurrentTimeChange,
            onMinuteChange = onMinuteChange,
            onSubmit = onSubmitEntry,
        )
    }

    if (state.pendingConflicts.isNotEmpty()) {
        val names = state.pendingConflicts.joinToString(", ") {
            formatMetricWithSide(it.metricName, it.side)
        }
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
            val label = formatMetricWithSide(warning.metricName, warning.side)
            "$label: ${formatMeasurementValue(warning.previousValue)} → ${formatMeasurementValue(warning.newValue)} ${warning.unit}"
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

    state.pendingAffectedWorkoutsCount?.let { affectedCount ->
        AlertDialog(
            onDismissRequest = onDismissAffectedWorkouts,
            title = { Text("Пересчёт тренировок") },
            text = {
                Text("Затронуто завершённых тренировок: $affectedCount. Расчётный тоннаж будет пересчитан. Сохранить?")
            },
            confirmButton = {
                TextButton(onClick = onConfirmAffectedWorkouts) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAffectedWorkouts) {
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
    onEdit: (() -> Unit)? = null,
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
            if (onEdit != null) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit-metric-${summary.metric.id}"),
                ) {
                    Text("Изм.")
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val latest = summary.latest
                if (latest != null) {
                    FittyMetricText(
                        value = formatMeasurementValue(latest.value, summary.metric.kind),
                        unit = summary.metric.unit.takeIf { it.isNotBlank() },
                        valueStyle = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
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
    onSelectPreset: (String?) -> Unit,
    onAddMetric: (String) -> Unit,
    onCurrentTimeMillis: () -> Long,
    onDraftChange: (String, MeasurementSide, String) -> Unit,
    onUseCurrentTimeChange: (Boolean) -> Unit,
    onMinuteChange: (Long) -> Unit,
    onSubmit: () -> Unit,
) {
    var showAddMetricPicker by remember { mutableStateOf(false) }
    val shownMetricIds = state.entrySummaries.map { it.metric.id }.toSet()
    val availableMetrics = state.summaries
        .map { it.metric }
        .distinctBy { it.id }
        .filterNot { it.id in shownMetricIds }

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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.selectedEntryPresetId == null,
                    onClick = { onSelectPreset(null) },
                    label = { Text("Закреплённые") },
                    modifier = Modifier.testTag("entry-preset-chip-pinned"),
                )
                state.presets.forEach { preset ->
                    FilterChip(
                        selected = state.selectedEntryPresetId == preset.id,
                        onClick = { onSelectPreset(preset.id) },
                        label = { Text(preset.name) },
                        modifier = Modifier.testTag("entry-preset-chip-${preset.id}"),
                    )
                }
            }

            MeasurementDateTimePicker(
                minuteMillis = state.entryMinuteMillis,
                onMinuteChange = onMinuteChange,
                onNowMillis = onCurrentTimeMillis,
                error = state.timeError,
                testTagPrefix = "entry-datetime",
                useCurrentTimeOnSave = state.useCurrentTimeOnSave,
                onUseCurrentTimeOnSaveChange = onUseCurrentTimeChange,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .consumeSheetVerticalNestedScroll()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.entrySummaries.groupBy { it.metric.id }.values.forEach { metricSummaries ->
                    val metric = metricSummaries.first().metric
                    if (metric.supportsSide) {
                        PairedMetricEntryFields(
                            metric = metric,
                            summariesBySide = metricSummaries.associateBy { it.side },
                            draftValues = state.draftValues,
                            fieldErrors = state.fieldErrors,
                            onDraftChange = onDraftChange,
                        )
                    } else {
                        val key = MeasurementFieldKey(metric.id, MeasurementSide.UNSPECIFIED)
                        val value = state.draftValues[key].orEmpty()
                        val error = state.fieldErrors[key]
                        val hint = metricSummaries.firstOrNull()?.latest?.let {
                            formatMeasurementValue(it.value, metric.kind)
                        }
                        val labelText = if (metric.unit.isNotBlank()) "${metric.name} (${metric.unit})" else metric.name
                        val keyboardType = if (metric.kind == BodyMetricKind.CUSTOM) {
                            KeyboardType.Text
                        } else {
                            KeyboardType.Decimal
                        }
                        DraftTextField(
                            value = value,
                            onValueChange = { onDraftChange(metric.id, MeasurementSide.UNSPECIFIED, it) },
                            label = { Text(labelText) },
                            placeholder = hint?.let { { Text(it) } },
                            isError = error != null,
                            supportingText = error?.let { { Text(it) } },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(key.testTag()),
                        )
                    }
                }

                if (availableMetrics.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showAddMetricPicker = !showAddMetricPicker },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("entry-add-metric-button"),
                    ) {
                        Text("Добавить показатель")
                    }
                    if (showAddMetricPicker) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                availableMetrics.forEach { metric ->
                                    val label = if (metric.unit.isNotBlank()) {
                                        "${metric.name} (${metric.unit})"
                                    } else {
                                        metric.name
                                    }
                                    TextButton(
                                        onClick = {
                                            onAddMetric(metric.id)
                                            showAddMetricPicker = false
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("entry-add-metric-option-${metric.id}"),
                                    ) {
                                        Text(
                                            text = label,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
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
