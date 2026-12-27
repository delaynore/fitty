package com.delaynore.fitty.ui.measurements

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricChartPoint
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.BodyMetricPeriodChange
import com.delaynore.fitty.domain.ChartAggregationMode
import com.delaynore.fitty.domain.ChartPeriodType
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.PAIRED_SIDES
import com.delaynore.fitty.domain.SameEntrySideComparison
import com.delaynore.fitty.domain.formatChartDate
import com.delaynore.fitty.domain.formatChartNumber
import com.delaynore.fitty.domain.formatSignedChartDelta
import com.delaynore.fitty.domain.parseLocalDateInput
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.consumeSheetVerticalNestedScroll
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private val ISO_DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE

@Composable
internal fun BodyMetricChartScreen(
    viewModel: BodyMetricChartViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val currentOnShowSaved by rememberUpdatedState(viewModel::showSavedMeasurement)

    UiEventEffect(
        event = state.pendingEvent,
        onConsume = viewModel::consumeEvent,
    ) { event ->
        when (event) {
            is BodyMetricChartEvent.MeasurementSavedOutOfPeriod -> {
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = event.actionLabel,
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        currentOnShowSaved(event.targetTimestampMillis)
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BodyMetricChartContent(
            state = state,
            onBack = onBack,
            onSelectPeriodType = viewModel::selectPeriodType,
            onApplyCustomRange = viewModel::applyCustomRange,
            onDismissCustomRangeDialog = viewModel::dismissCustomRangeDialog,
            onSelectMode = viewModel::selectMode,
            onToggleSideVisibility = viewModel::toggleSideVisibility,
            onToggleMovingAverage = viewModel::toggleMovingAverage,
            onSelectPoint = viewModel::selectPoint,
            onOpenEntry = onOpenEntry,
            onOpenAddEntry = viewModel::openAddEntrySheet,
            onDismissAddEntry = viewModel::dismissAddEntrySheet,
            onEntryDraftChange = viewModel::updateEntryDraft,
            onEntrySideDraftChange = viewModel::updateEntrySideDraft,
            onUseCurrentTimeChange = viewModel::updateUseCurrentTimeOnSave,
            onEntryMinuteChange = viewModel::updateEntryMinute,
            onCurrentTimeMillis = viewModel::currentTimeMillis,
            onSubmitEntry = { viewModel.submitEntry() },
            onConfirmDeviation = viewModel::confirmDeviationWarnings,
            onDismissDeviation = viewModel::dismissDeviationWarnings,
            onConfirmReplace = viewModel::confirmReplaceConflicts,
            onDismissConflicts = viewModel::dismissConflicts,
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        )
    }
}

@Composable
internal fun BodyMetricChartContent(
    state: BodyMetricChartUiState,
    onBack: () -> Unit,
    onSelectPeriodType: (ChartPeriodType) -> Unit,
    onApplyCustomRange: (Long, Long) -> Unit,
    onDismissCustomRangeDialog: () -> Unit,
    onSelectMode: (ChartAggregationMode) -> Unit,
    onToggleSideVisibility: (MeasurementSide) -> Unit,
    onToggleMovingAverage: () -> Unit,
    onSelectPoint: (MeasurementSide, Int) -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenAddEntry: () -> Unit,
    onDismissAddEntry: () -> Unit,
    onEntryDraftChange: (String) -> Unit,
    onEntrySideDraftChange: (MeasurementSide, String) -> Unit,
    onUseCurrentTimeChange: (Boolean) -> Unit = {},
    onEntryMinuteChange: (Long) -> Unit,
    onCurrentTimeMillis: () -> Long = System::currentTimeMillis,
    onSubmitEntry: () -> Unit,
    onConfirmDeviation: () -> Unit,
    onDismissDeviation: () -> Unit,
    onConfirmReplace: () -> Unit,
    onDismissConflicts: () -> Unit,
) {
    val metric = state.metric

    ScreenColumn(scrollState = rememberScrollState()) {
        PageHeader(
            title = metric?.name ?: "График",
            onBack = onBack,
        )

        if (state.notFound || metric == null) {
            Text(
                text = "Показатель не найден",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@ScreenColumn
        }

        // Action row: Add measurement
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (metric.unit.isNotBlank()) "Единица: ${metric.unit}" else "Без единицы",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onOpenAddEntry,
                modifier = Modifier.testTag("chart-add-measurement-button"),
            ) {
                Text("Добавить")
            }
        }

        // Side visibility toggles for paired metrics
        if (metric.supportsSide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PAIRED_SIDES.forEach { side ->
                    FilterChip(
                        selected = side in state.visibleSides,
                        onClick = { onToggleSideVisibility(side) },
                        label = { Text(side.label) },
                        modifier = Modifier.testTag("chart-side-${side.name}"),
                    )
                }
            }
        }

        // Period selector chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChartPeriodType.entries.forEach { type ->
                val selected = state.period.type == type
                val label = if (type == ChartPeriodType.CUSTOM && selected) {
                    state.period.label()
                } else {
                    type.label
                }
                FilterChip(
                    selected = selected,
                    onClick = { onSelectPeriodType(type) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("chart-period-${type.name}"),
                )
            }
        }

        // Aggregation mode chips + optional 7-day moving average toggle (body weight only)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChartAggregationMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.mode == mode,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.label) },
                    modifier = Modifier.testTag("chart-mode-${mode.name}"),
                )
            }
            if (state.isBodyWeight) {
                FilterChip(
                    selected = state.showMovingAverage,
                    onClick = onToggleMovingAverage,
                    label = { Text("Среднее 7 дн.") },
                    modifier = Modifier.testTag("chart-moving-average-toggle"),
                )
            }
        }

        val visibleSeries = if (metric.supportsSide) {
            PAIRED_SIDES
                .filter { it in state.visibleSides }
                .mapNotNull { state.sideSeries[it] }
        } else {
            listOf(state.series)
        }

        // Period change block (neutral styling)
        if (metric.supportsSide) {
            PairedPeriodChangeCard(visibleSeries = visibleSeries)
        } else {
            PeriodChangeCard(periodChange = state.series.periodChange)
        }

        // Chart canvas card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
        ) {
            BodyMetricChartCanvas(
                series = visibleSeries,
                selectedSide = state.selectedPointSide,
                selectedIndex = state.selectedPointIndex,
                onSelectPoint = onSelectPoint,
                movingAveragePoints = if (state.isBodyWeight && state.showMovingAverage) {
                    state.movingAveragePoints
                } else {
                    emptyList()
                },
            )
        }

        // Selected point details (scrubbing)
        state.selectedPoint?.let { point ->
            SelectedPointCard(
                metric = metric,
                point = point,
                sideComparison = state.selectedPointSideComparison,
                onOpenEntry = { onOpenEntry(point.entryId) },
            )
        }
    }

    if (state.showCustomRangeDialog) {
        CustomDateRangeDialog(
            initialStartMillis = state.period.customStartMillis,
            initialEndMillis = state.period.customEndMillis,
            onDismiss = onDismissCustomRangeDialog,
            onConfirm = onApplyCustomRange,
        )
    }

    if (state.showAddEntrySheet && metric != null) {
        FittyModalSheet(onDismissRequest = onDismissAddEntry) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Новый замер: ${metric.name}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .consumeSheetVerticalNestedScroll()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val keyboardType = if (metric.kind == BodyMetricKind.CUSTOM) {
                        KeyboardType.Text
                    } else {
                        KeyboardType.Decimal
                    }
                    if (metric.supportsSide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val unitSuffix = if (metric.unit.isNotBlank()) " (${metric.unit})" else ""
                            DraftTextField(
                                value = state.entryLeftDraftText,
                                onValueChange = { onEntrySideDraftChange(MeasurementSide.LEFT, it) },
                                label = { Text("Слева$unitSuffix") },
                                isError = state.entryLeftError != null,
                                supportingText = state.entryLeftError?.let { { Text(it) } },
                                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chart-add-left-input"),
                            )
                            DraftTextField(
                                value = state.entryRightDraftText,
                                onValueChange = { onEntrySideDraftChange(MeasurementSide.RIGHT, it) },
                                label = { Text("Справа$unitSuffix") },
                                isError = state.entryRightError != null,
                                supportingText = state.entryRightError?.let { { Text(it) } },
                                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chart-add-right-input"),
                            )
                        }
                        if (state.entryError != null) {
                            Text(
                                text = state.entryError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else {
                        DraftTextField(
                            value = state.entryDraftText,
                            onValueChange = onEntryDraftChange,
                            label = {
                                Text(if (metric.unit.isNotBlank()) "Значение (${metric.unit})" else "Значение")
                            },
                            isError = state.entryError != null,
                            supportingText = state.entryError?.let { { Text(it) } },
                            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chart-add-value-input"),
                        )
                    }
                    MeasurementDateTimePicker(
                        minuteMillis = state.entryMinuteMillis,
                        onMinuteChange = onEntryMinuteChange,
                        onNowMillis = onCurrentTimeMillis,
                        testTagPrefix = "chart-add-datetime",
                        useCurrentTimeOnSave = state.useCurrentTimeOnSave,
                        onUseCurrentTimeOnSaveChange = onUseCurrentTimeChange,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismissAddEntry) {
                        Text("Отмена")
                    }
                    Button(
                        onClick = onSubmitEntry,
                        modifier = Modifier.testTag("chart-add-save-button"),
                    ) {
                        Text("Сохранить")
                    }
                }
            }
        }
    }

    state.pendingAffectedWorkouts?.let { count ->
        AlertDialog(
            onDismissRequest = onDismissDeviation,
            title = { Text("Сохранить замер массы тела?") },
            text = { Text("Затронуто завершённых тренировок: $count") },
            confirmButton = { Button(onClick = onConfirmDeviation) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = onDismissDeviation) { Text("Отмена") } },
        )
    }

    if (state.pendingDeviations.isNotEmpty()) {
        val warning = state.pendingDeviations.first()
        AlertDialog(
            onDismissRequest = onDismissDeviation,
            title = { Text("Большое изменение") },
            text = {
                Text(
                    "Значение отличается от предыдущего более чем на 20%: " +
                        "${formatChartNumber(warning.previousValue)} → ${formatChartNumber(warning.newValue)} ${warning.unit}.",
                )
            },
            confirmButton = {
                Button(onClick = onConfirmDeviation) {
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

    if (state.pendingConflicts.isNotEmpty()) {
        val conflict = state.pendingConflicts.first()
        AlertDialog(
            onDismissRequest = onDismissConflicts,
            title = { Text("Замер уже существует") },
            text = {
                Text(
                    "На эту минуту уже есть запись для «${conflict.metricName}»: " +
                        "${formatChartNumber(conflict.existingValue)}. Заменить на ${formatChartNumber(conflict.newValue)}?",
                )
            },
            confirmButton = {
                Button(onClick = onConfirmReplace) {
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
}

@Composable
private fun PeriodChangeCard(periodChange: BodyMetricPeriodChange) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart-period-change-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Изменение за период",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (periodChange) {
                BodyMetricPeriodChange.Empty -> {
                    Text(
                        text = "Нет замеров за этот период",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("chart-period-change-value"),
                    )
                }
                is BodyMetricPeriodChange.SinglePoint -> {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("chart-period-change-value"),
                    )
                    Text(
                        text = formatChartDate(periodChange.dateMillis),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is BodyMetricPeriodChange.Comparison -> {
                    Text(
                        text = periodChange.formattedText,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("chart-period-change-value"),
                    )
                    Text(
                        text = "${formatChartDate(periodChange.firstDateMillis)} — ${formatChartDate(periodChange.lastDateMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun PairedPeriodChangeCard(
    visibleSeries: List<com.delaynore.fitty.domain.BodyMetricChartSeries>,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart-period-change-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Изменение за период",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (visibleSeries.isEmpty()) {
                Text(
                    text = "Выберите хотя бы одну сторону",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                visibleSeries.forEach { series ->
                    val change = series.periodChange
                    val summary = when (change) {
                        BodyMetricPeriodChange.Empty -> "нет замеров"
                        is BodyMetricPeriodChange.SinglePoint -> "—"
                        is BodyMetricPeriodChange.Comparison -> change.formattedText
                    }
                    val dateRangeText = when (change) {
                        BodyMetricPeriodChange.Empty -> null
                        is BodyMetricPeriodChange.SinglePoint -> formatChartDate(change.dateMillis)
                        is BodyMetricPeriodChange.Comparison ->
                            "${formatChartDate(change.firstDateMillis)} — ${formatChartDate(change.lastDateMillis)}"
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = series.side.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = sideSeriesColor(series.side),
                            )
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("chart-period-change-${series.side.name}"),
                            )
                        }
                        if (dateRangeText != null) {
                            Text(
                                text = dateRangeText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("chart-period-change-dates-${series.side.name}"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedPointCard(
    metric: BodyMetric,
    point: BodyMetricChartPoint,
    sideComparison: SameEntrySideComparison?,
    onOpenEntry: () -> Unit,
) {
    val zoneId = ZoneId.systemDefault()
    val dateLabel = formatChartDate(point.recordedAtMinuteMillis, zoneId)
    val timeLabel = Instant.ofEpochMilli(point.recordedAtMinuteMillis)
        .atZone(zoneId)
        .toLocalTime()
        .format(TIME_FORMAT)
    val unitSuffix = if (metric.unit.isNotBlank()) " ${metric.unit}" else ""
    val deltaUnit = if (metric.kind == BodyMetricKind.BODY_FAT_PERCENT) "п. п." else metric.unit

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart-selected-point-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "$dateLabel, $timeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FittyMetricText(
                        value = formatChartNumber(point.value),
                        unit = metric.unit.takeIf { it.isNotBlank() },
                        valueStyle = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                point.deltaFromPrevious?.let { delta ->
                    Text(
                        text = formatSignedChartDelta(delta, deltaUnit),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            sideComparison?.let { comparison ->
                Text(
                    text = comparison.formattedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("chart-selected-side-comparison"),
                )
            }
            OutlinedButton(
                onClick = onOpenEntry,
                modifier = Modifier.testTag("chart-open-entry-button"),
            ) {
                Text("Открыть запись")
            }
        }
    }
}

@Composable
private fun CustomDateRangeDialog(
    initialStartMillis: Long?,
    initialEndMillis: Long?,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit,
) {
    val zoneId = ZoneId.systemDefault()
    val startDefault = initialStartMillis?.let {
        Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().format(ISO_DATE_FORMAT)
    } ?: ""
    val endDefault = initialEndMillis?.let {
        Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate().format(ISO_DATE_FORMAT)
    } ?: ""

    var startText by remember { mutableStateOf(startDefault) }
    var endText by remember { mutableStateOf(endDefault) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Произвольный диапазон") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DraftTextField(
                    value = startText,
                    onValueChange = { startText = it; error = null },
                    label = { Text("Начало (ГГГГ-ММ-ДД)") },
                    singleLine = true,
                )
                DraftTextField(
                    value = endText,
                    onValueChange = { endText = it; error = null },
                    label = { Text("Конец (ГГГГ-ММ-ДД)") },
                    singleLine = true,
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val start = parseLocalDateInput(startText, zoneId)
                    val end = parseLocalDateInput(endText, zoneId)
                    if (start == null || end == null) {
                        error = "Укажите даты в формате ГГГГ-ММ-ДД"
                    } else {
                        onConfirm(start, end)
                    }
                },
            ) {
                Text("Применить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        },
    )
}
