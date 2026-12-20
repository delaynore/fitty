package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.MILLIS_PER_MINUTE
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.formatBodyMetricUnitSuffix
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.UiEventEffect
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val EDITOR_DATE_TIME_FORMAT =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("ru"))

private fun formatEditorDateTime(minuteMillis: Long): String =
    Instant.ofEpochMilli(minuteMillis)
        .atZone(ZoneId.systemDefault())
        .format(EDITOR_DATE_TIME_FORMAT)

@Composable
internal fun MeasurementEntryEditorScreen(
    viewModel: MeasurementEntryEditorViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)

    UiEventEffect(
        event = state.pendingEvent,
        onConsume = viewModel::consumeEvent,
    ) { event ->
        when (event) {
            MeasurementEntryEditorEvent.NavigateBack -> currentOnBack()
        }
    }

    MeasurementEntryEditorContent(
        state = state,
        onBack = onBack,
        onMinuteChange = viewModel::updateEntryMinute,
        onDraftChange = viewModel::updateDraft,
        onRemoveRow = viewModel::requestRemoveRow,
        onOpenAddMetric = viewModel::openAddMetricSheet,
        onDismissAddMetric = viewModel::dismissAddMetricSheet,
        onAddMetric = viewModel::addMetricRow,
        onSave = { viewModel.submit() },
        onRequestDeleteEntry = viewModel::requestDeleteEntry,
        onConfirmDeleteEntry = viewModel::confirmDeleteEntry,
        onDismissDeleteEntry = viewModel::dismissDeleteEntry,
        onConfirmDeleteLast = viewModel::confirmDeleteLastMeasurement,
        onDismissDeleteLast = viewModel::dismissDeleteLastMeasurement,
        onConfirmReplaceConflicts = viewModel::confirmReplaceConflicts,
        onDismissConflicts = viewModel::dismissConflicts,
        onConfirmDeviations = viewModel::confirmDeviations,
        onDismissDeviations = viewModel::dismissDeviations,
        onConfirmAffectedWorkouts = viewModel::confirmAffectedWorkouts,
        onDismissAffectedWorkouts = viewModel::dismissAffectedWorkouts,
    )
}

@Composable
internal fun MeasurementEntryEditorContent(
    state: MeasurementEntryEditorUiState,
    onBack: () -> Unit,
    onMinuteChange: (Long) -> Unit,
    onDraftChange: (String, String) -> Unit,
    onRemoveRow: (String) -> Unit,
    onOpenAddMetric: () -> Unit,
    onDismissAddMetric: () -> Unit,
    onAddMetric: (BodyMetric, MeasurementSide) -> Unit,
    onSave: () -> Unit,
    onRequestDeleteEntry: () -> Unit,
    onConfirmDeleteEntry: () -> Unit,
    onDismissDeleteEntry: () -> Unit,
    onConfirmDeleteLast: () -> Unit,
    onDismissDeleteLast: () -> Unit,
    onConfirmReplaceConflicts: () -> Unit,
    onDismissConflicts: () -> Unit,
    onConfirmDeviations: () -> Unit,
    onDismissDeviations: () -> Unit,
    onConfirmAffectedWorkouts: () -> Unit,
    onDismissAffectedWorkouts: () -> Unit,
) {
    ScreenColumn(scrollState = rememberScrollState()) {
        PageHeader(title = "Редактировать запись", onBack = onBack)

        if (state.isNotFound) {
            Text(
                text = "Запись не найдена",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("entry-editor-not-found"),
            )
            return@ScreenColumn
        }

        if (state.isLoading) {
            return@ScreenColumn
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = formatEditorDateTime(state.recordedAtMinuteMillis),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("entry-editor-time"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onMinuteChange(state.recordedAtMinuteMillis - 60 * MILLIS_PER_MINUTE) },
                        modifier = Modifier.testTag("entry-editor-minus-hour"),
                    ) {
                        Text("−1 ч")
                    }
                    OutlinedButton(
                        onClick = { onMinuteChange(state.recordedAtMinuteMillis - MILLIS_PER_MINUTE) },
                        modifier = Modifier.testTag("entry-editor-minus-min"),
                    ) {
                        Text("−1 м")
                    }
                    OutlinedButton(
                        onClick = { onMinuteChange(state.recordedAtMinuteMillis + MILLIS_PER_MINUTE) },
                        modifier = Modifier.testTag("entry-editor-plus-min"),
                    ) {
                        Text("+1 м")
                    }
                    OutlinedButton(
                        onClick = { onMinuteChange(state.recordedAtMinuteMillis + 60 * MILLIS_PER_MINUTE) },
                        modifier = Modifier.testTag("entry-editor-plus-hour"),
                    ) {
                        Text("+1 ч")
                    }
                }
                state.timeError?.let { error ->
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("entry-editor-time-error"),
                    )
                }
            }
        }

        HorizontalDivider()

        state.rows.forEach { row ->
            val sideSuffix = if (row.side != MeasurementSide.UNSPECIFIED) {
                " (${row.side.label.lowercase(Locale.forLanguageTag("ru"))})"
            } else {
                ""
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val unitLabel = formatBodyMetricUnitSuffix(row.metric)
                    val keyboardType = if (row.metric.kind == BodyMetricKind.CUSTOM) {
                        KeyboardType.Text
                    } else {
                        KeyboardType.Decimal
                    }
                    DraftTextField(
                        value = row.draftText,
                        onValueChange = { onDraftChange(row.key, it) },
                        label = { Text("${row.metric.name}$sideSuffix$unitLabel") },
                        isError = row.error != null,
                        supportingText = row.error?.let { { Text(it) } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("entry-editor-field-${row.metric.id}"),
                    )
                    TextButton(
                        onClick = { onRemoveRow(row.key) },
                        modifier = Modifier.testTag("entry-editor-remove-${row.metric.id}"),
                    ) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onOpenAddMetric,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("entry-editor-add-metric"),
        ) {
            Text("Добавить показатель")
        }

        Button(
            onClick = onSave,
            enabled = !state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("entry-editor-save"),
        ) {
            Text("Сохранить")
        }

        TextButton(
            onClick = onRequestDeleteEntry,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("entry-editor-delete-entry"),
        ) {
            Text("Удалить запись", color = MaterialTheme.colorScheme.error)
        }
    }

    if (state.showAddMetricSheet) {
        FittyModalSheet(onDismissRequest = onDismissAddMetric) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Добавить показатель",
                    style = MaterialTheme.typography.titleMedium,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    state.availableMetrics.forEach { metric ->
                        val unitLabel = formatBodyMetricUnitSuffix(metric)
                        if (metric.supportsSide) {
                            Text(
                                text = "${metric.name}$unitLabel",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    MeasurementSide.UNSPECIFIED to "Без стороны",
                                    MeasurementSide.LEFT to "Лево",
                                    MeasurementSide.RIGHT to "Право",
                                ).forEach { (side, label) ->
                                    OutlinedButton(
                                        onClick = { onAddMetric(metric, side) },
                                        modifier = Modifier.testTag("entry-editor-add-${metric.id}-${side.name}"),
                                    ) {
                                        Text(label)
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "${metric.name}$unitLabel",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onAddMetric(metric, MeasurementSide.UNSPECIFIED) }
                                    .padding(vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.pendingDeleteLastMeasurementKey != null) {
        AlertDialog(
            onDismissRequest = onDismissDeleteLast,
            title = { Text("Удалить запись?") },
            text = { Text("Это последнее значение в записи. Удаление значения удалит всю запись целиком.") },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDeleteLast,
                    modifier = Modifier.testTag("entry-editor-confirm-delete-last"),
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteLast) {
                    Text("Отмена")
                }
            },
        )
    }

    if (state.pendingDeleteEntryConfirm) {
        AlertDialog(
            onDismissRequest = onDismissDeleteEntry,
            title = { Text("Удалить запись?") },
            text = { Text("Запись и все её замеры будут удалены без возможности восстановления.") },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDeleteEntry,
                    modifier = Modifier.testTag("entry-editor-confirm-delete-entry"),
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteEntry) {
                    Text("Отмена")
                }
            },
        )
    }

    if (state.pendingConflicts.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = onDismissConflicts,
            title = { Text("Запись на это время уже есть") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Заменить существующие значения?")
                    state.pendingConflicts.forEach { conflict ->
                        Text(
                            text = "${conflict.metricName}: ${conflict.existingValue} → ${conflict.newValue}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmReplaceConflicts,
                    modifier = Modifier.testTag("entry-editor-confirm-replace"),
                ) {
                    Text("Заменить")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissConflicts) {
                    Text("Изменить время")
                }
            },
        )
    }

    if (state.pendingDeviations.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = onDismissDeviations,
            title = { Text("Резкое изменение значения") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.pendingDeviations.forEach { warning ->
                        Text(
                            text = "${warning.metricName}: ${warning.previousValue} → ${warning.newValue} ${warning.unit}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmDeviations,
                    modifier = Modifier.testTag("entry-editor-confirm-deviation"),
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeviations) {
                    Text("Отмена")
                }
            },
        )
    }

    state.pendingAffectedWorkoutsCount?.let { count ->
        AlertDialog(
            onDismissRequest = onDismissAffectedWorkouts,
            title = { Text("Изменение массы тела") },
            text = {
                Text("Это изменение повлияет на завершённые тренировки с собственным весом: $count.")
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmAffectedWorkouts,
                    modifier = Modifier.testTag("entry-editor-confirm-affected-workouts"),
                ) {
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
