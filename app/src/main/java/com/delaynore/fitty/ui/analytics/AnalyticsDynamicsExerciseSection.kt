package com.delaynore.fitty.ui.analytics

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.ComparisonTrend
import com.delaynore.fitty.domain.DYNAMICS_FIRST_WEEK_LABEL
import com.delaynore.fitty.domain.DynamicsChartType
import com.delaynore.fitty.domain.DynamicsComparisonBaseline
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.ui.BodyWeightLoadIncreaseText
import com.delaynore.fitty.domain.DynamicsExerciseMetric
import com.delaynore.fitty.domain.DynamicsExerciseMode
import com.delaynore.fitty.domain.DynamicsExerciseOption
import com.delaynore.fitty.domain.DynamicsExercisePeakDetail
import com.delaynore.fitty.domain.DynamicsExerciseProgressEvaluation
import com.delaynore.fitty.domain.DynamicsExerciseProgressStatus
import com.delaynore.fitty.domain.DynamicsExerciseSnapshotSeries
import com.delaynore.fitty.domain.DynamicsExerciseWeekPoint
import com.delaynore.fitty.domain.DynamicsExerciseWorkoutBaseline
import com.delaynore.fitty.domain.DynamicsExerciseWorkoutPoint
import com.delaynore.fitty.domain.ExerciseDynamicsSeries
import com.delaynore.fitty.domain.formatExerciseDynamicsMetricParts
import com.delaynore.fitty.domain.formatExerciseDynamicsMetricValue
import com.delaynore.fitty.domain.formatFourWeekAverageLabel
import com.delaynore.fitty.domain.formatHistoryShortMonth
import com.delaynore.fitty.domain.formatSameDaysRangeLabel
import com.delaynore.fitty.domain.formatWeekVariantLabel
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.consumeSheetVerticalNestedScroll
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate

@Composable
internal fun DynamicsExerciseSelectorRow(
    exerciseName: String,
    mode: DynamicsExerciseMode,
    onOpenExercisePicker: () -> Unit,
    onSelectMode: (DynamicsExerciseMode) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dynamics-exercise-picker-button")
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onOpenExercisePicker),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = exerciseName.ifBlank { "Выбрать упражнение" },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FittyGlyph(FittyIcon.ChevronDown, size = 18.dp)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DynamicsExerciseMode.entries.forEach { item ->
                val isSelected = item == mode
                val tag = when (item) {
                    DynamicsExerciseMode.BY_WORKOUT -> "dynamics-exercise-mode-by-workout"
                    DynamicsExerciseMode.BY_WEEK -> "dynamics-exercise-mode-by-week"
                }
                val containerColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    label = "exercise-mode-chip-bg",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "exercise-mode-chip-fg",
                )
                Surface(
                    modifier = Modifier
                        .testTag(tag)
                        .clip(CircleShape)
                        .clickable(role = Role.Tab) { onSelectMode(item) }
                        .semantics {
                            selected = isSelected
                            role = Role.Tab
                        },
                    shape = CircleShape,
                    color = containerColor,
                ) {
                    Text(
                        text = item.label,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AnalyticsDynamicsExerciseBody(
    series: ExerciseDynamicsSeries,
    tonnageMode: TonnageDisplayMode,
    onSelectTonnageMode: (TonnageDisplayMode) -> Unit,
    selectedSessionId: Long?,
    selectedWeekStart: LocalDate,
    showAverageLine: Boolean,
    onSelectWorkout: (Long) -> Unit,
    onSelectSnapshotSeries: (String) -> Unit = {},
    onSelectWeek: (LocalDate) -> Unit,
    onShiftWindow: (Long) -> Unit,
    onSelectWorkoutBaseline: (DynamicsExerciseWorkoutBaseline) -> Unit,
    onOpenManualWorkoutPicker: () -> Unit,
    onSelectWeekBaseline: (DynamicsComparisonBaseline) -> Unit,
    onOpenManualWeekPicker: () -> Unit,
    onSelectMetric: (DynamicsExerciseMetric) -> Unit,
    onOpenWeekWorkouts: () -> Unit,
    onOpenWorkoutDetails: (Long) -> Unit,
) {
    if (series.hasMultipleSnapshotSeries) {
        DynamicsExerciseSnapshotSeriesSwitcher(
            seriesOptions = series.snapshotSeries,
            selectedKey = series.selectedSnapshotSeriesKey,
            onSelectSeries = onSelectSnapshotSeries,
        )
    }
    Crossfade(
        targetState = series.mode,
        label = "dynamics-exercise-mode",
    ) { mode ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (mode) {
                DynamicsExerciseMode.BY_WORKOUT -> {
                    val selectedPoint = series.workoutPoints.firstOrNull { it.sessionId == selectedSessionId }
                        ?: series.workoutPoints.lastOrNull()
                    DynamicsExerciseChartCard(
                        metric = series.selectedMetric,
                        tonnagePoints = series.workoutPoints.map { it.tonnage },
                        tonnageMode = tonnageMode,
                        onSelectTonnageMode = onSelectTonnageMode,
                        chartValues = series.workoutPoints.map { it.value },
                        axisStartLabel = series.workoutPoints.firstOrNull()?.let { "${it.localDate.dayOfMonth} ${formatHistoryShortMonth(it.localDate.month)}" },
                        axisEndLabel = series.workoutPoints.lastOrNull()?.let { "${it.localDate.dayOfMonth} ${formatHistoryShortMonth(it.localDate.month)}" },
                        selectedIndex = series.workoutPoints.indexOfFirst {
                            it.sessionId == selectedPoint?.sessionId
                        }.coerceAtLeast(0),
                        averageValue = series.visiblePeriodAverage,
                        showAverageLine = showAverageLine,
                        emptyLabel = "Нет тренировок за выбранный период",
                        onSelectIndex = { idx ->
                            series.workoutPoints.getOrNull(idx)?.let { onSelectWorkout(it.sessionId) }
                        },
                        onShiftWindow = onShiftWindow,
                    )
                    DynamicsExerciseWorkoutBaselineSelector(
                        baseline = series.workoutBaseline,
                        onSelectPrevious = {
                            onSelectWorkoutBaseline(DynamicsExerciseWorkoutBaseline.PreviousWorkout)
                        },
                        onOpenManualPicker = onOpenManualWorkoutPicker,
                    )
                    if (selectedPoint != null) {
                        DynamicsExerciseWorkoutDetailCard(
                            series = series,
                            point = selectedPoint,
                            tonnageMode = tonnageMode,
                            onOpenWorkoutDetails = onOpenWorkoutDetails,
                        )
                        DynamicsOtherExerciseMetricsSection(
                            availableMetrics = series.availableMetrics,
                            selectedMetric = series.selectedMetric,
                            valueOf = { selectedPoint.metricValue(it) },
                            formattedDeltaOf = { selectedPoint.comparisonByMetric[it]?.formattedDelta.orEmpty() },
                            onSelectMetric = onSelectMetric,
                        )
                    }
                }
                DynamicsExerciseMode.BY_WEEK -> {
                    val selectedPoint = series.weekPoints.firstOrNull { it.weekStart == selectedWeekStart }
                        ?: series.weekPoints.lastOrNull()
                    DynamicsExerciseChartCard(
                        metric = series.selectedMetric,
                        tonnagePoints = series.weekPoints.map { it.tonnage },
                        tonnageMode = tonnageMode,
                        onSelectTonnageMode = onSelectTonnageMode,
                        chartValues = series.weekPoints.map { it.value },
                        axisStartLabel = series.weekPoints.firstOrNull()?.let { "${it.weekStart.dayOfMonth} ${formatHistoryShortMonth(it.weekStart.month)}" },
                        axisEndLabel = series.weekPoints.lastOrNull()?.let { "${it.weekStart.dayOfMonth} ${formatHistoryShortMonth(it.weekStart.month)}" },
                        selectedIndex = series.weekPoints.indexOfFirst {
                            it.weekStart == selectedPoint?.weekStart
                        }.coerceAtLeast(0),
                        averageValue = series.visiblePeriodAverage,
                        showAverageLine = showAverageLine,
                        emptyLabel = "Нет данных за выбранный период",
                        weekMarkers = series.weekPoints,
                        onSelectIndex = { idx ->
                            series.weekPoints.getOrNull(idx)?.let { onSelectWeek(it.weekStart) }
                        },
                        onShiftWindow = onShiftWindow,
                    )
                    DynamicsComparisonSelector(
                        baseline = series.weekBaseline,
                        onSelectPreviousWeek = { onSelectWeekBaseline(DynamicsComparisonBaseline.PreviousWeek) },
                        onSelectFourWeekAverage = { onSelectWeekBaseline(DynamicsComparisonBaseline.FourWeekAverage) },
                        onOpenManualWeekPicker = onOpenManualWeekPicker,
                    )
                    if (selectedPoint != null) {
                        DynamicsExerciseWeekDetailCard(
                            series = series,
                            point = selectedPoint,
                            tonnageMode = tonnageMode,
                            onOpenWeekWorkouts = onOpenWeekWorkouts,
                            onOpenWorkoutDetails = onOpenWorkoutDetails,
                        )
                        DynamicsOtherExerciseMetricsSection(
                            availableMetrics = series.availableMetrics,
                            selectedMetric = series.selectedMetric,
                            valueOf = { selectedPoint.metricValue(it) },
                            formattedDeltaOf = { selectedPoint.comparisonByMetric[it]?.formattedDelta.orEmpty() },
                            onSelectMetric = onSelectMetric,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicsExerciseChartCard(
    metric: DynamicsExerciseMetric,
    chartValues: List<Double?>,
    tonnagePoints: List<TonnageComparison?>,
    tonnageMode: TonnageDisplayMode,
    onSelectTonnageMode: (TonnageDisplayMode) -> Unit,
    axisStartLabel: String?,
    axisEndLabel: String?,
    selectedIndex: Int,
    averageValue: Double?,
    showAverageLine: Boolean,
    emptyLabel: String,
    weekMarkers: List<DynamicsExerciseWeekPoint>? = null,
    onSelectIndex: (Int) -> Unit,
    onShiftWindow: (Long) -> Unit,
) {
    if (metric == DynamicsExerciseMetric.EXTERNAL_TONNAGE) {
        DynamicsTonnageChart(
            points = tonnagePoints,
            selectedIndex = selectedIndex,
            mode = tonnageMode,
            onSelectMode = onSelectTonnageMode,
            onSelectIndex = onSelectIndex,
            onShiftWindow = onShiftWindow,
            axisStart = axisStartLabel,
            axisEnd = axisEndLabel,
            canvasTag = "dynamics-exercise-chart-canvas",
            averageExternal = averageValue.takeIf { showAverageLine },
        )
        return
    }
    val latestOnSelect by rememberUpdatedState(onSelectIndex)
    val latestOnShift by rememberUpdatedState(onShiftWindow)
    val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.surfaceVariant
    val gridColor = FittyTheme.colors.surfaceHairline
    val avgColor = FittyTheme.colors.amber
    val secondaryMarkerColor = MaterialTheme.colorScheme.secondary

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamics-exercise-chart-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = metric.label,
                    modifier = Modifier.testTag("dynamics-exercise-chart-metric-label"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (showAverageLine && averageValue != null) {
                    Text(
                        text = "Ср. ${formatExerciseDynamicsMetricValue(metric, averageValue)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = avgColor,
                    )
                }
            }
            if (chartValues.isEmpty() || chartValues.all { it == null }) {
                Text(
                    text = emptyLabel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FittyTheme.colors.textDim,
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .testTag("dynamics-exercise-chart-canvas")
                        .pointerInput(chartValues.size) {
                            detectTapGestures { offset ->
                                if (chartValues.isEmpty()) return@detectTapGestures
                                val slotWidth = size.width.toFloat() / chartValues.size
                                val tapped = (offset.x / slotWidth).toInt()
                                    .coerceIn(0, chartValues.lastIndex)
                                latestOnSelect(tapped)
                            }
                        }
                        .pointerInput(Unit) {
                            var dragTotal = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dragTotal = 0f },
                                onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                                onDragEnd = {
                                    if (dragTotal > swipeThresholdPx) {
                                        latestOnShift(-1L)
                                    } else if (dragTotal < -swipeThresholdPx) {
                                        latestOnShift(1L)
                                    }
                                },
                            )
                        },
                ) {
                    val count = chartValues.size
                    val topPad = 14.dp.toPx()
                    val bottomPad = 14.dp.toPx()
                    val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val nonNull = chartValues.filterNotNull()
                    val maxVal = (nonNull.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                    val slotWidth = size.width / count.coerceAtLeast(1)

                    // Horizontal baseline
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, topPad + chartHeight),
                        end = Offset(size.width, topPad + chartHeight),
                        strokeWidth = 1.dp.toPx(),
                    )

                    if (showAverageLine && averageValue != null) {
                        val ratio = (averageValue / maxVal).toFloat().coerceIn(0f, 1f)
                        val y = topPad + chartHeight * (1f - ratio)
                        drawLine(
                            color = avgColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                        )
                    }

                    when (metric.chartType) {
                        DynamicsChartType.BAR, DynamicsChartType.PAIRED_BAR -> {
                            val barWidth = (slotWidth * 0.58f).coerceIn(4.dp.toPx(), 28.dp.toPx())
                            chartValues.forEachIndexed { index, value ->
                                if (value == null) return@forEachIndexed
                                val ratio = (value / maxVal).toFloat().coerceIn(0f, 1f)
                                val barHeight = (chartHeight * ratio).coerceAtLeast(2.dp.toPx())
                                val left = index * slotWidth + (slotWidth - barWidth) / 2f
                                val top = topPad + chartHeight - barHeight
                                drawRoundRect(
                                    color = if (index == selectedIndex) accent else muted,
                                    topLeft = Offset(left, top),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                )
                                val marker = weekMarkers?.getOrNull(index)
                                if (marker?.isIncompleteCurrentWeek == true) {
                                    drawRoundRect(
                                        color = avgColor,
                                        topLeft = Offset(left, top),
                                        size = Size(barWidth, barHeight),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                        style = Stroke(
                                            width = 1.5.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)),
                                        ),
                                    )
                                }
                            }
                        }
                        DynamicsChartType.LINE -> {
                            var segmentPath: Path? = null
                            chartValues.forEachIndexed { index, value ->
                                if (value == null) {
                                    segmentPath?.let { path ->
                                        drawPath(
                                            path = path,
                                            color = accent,
                                            style = Stroke(
                                                width = 2.5.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round,
                                            ),
                                        )
                                    }
                                    segmentPath = null
                                } else {
                                    val x = index * slotWidth + slotWidth / 2f
                                    val ratio = (value / maxVal).toFloat().coerceIn(0f, 1f)
                                    val y = topPad + chartHeight * (1f - ratio)
                                    val currentPath = segmentPath
                                    if (currentPath == null) {
                                        segmentPath = Path().apply { moveTo(x, y) }
                                    } else {
                                        currentPath.lineTo(x, y)
                                    }
                                }
                            }
                            segmentPath?.let { path ->
                                drawPath(
                                    path = path,
                                    color = accent,
                                    style = Stroke(
                                        width = 2.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                    ),
                                )
                            }
                            chartValues.forEachIndexed { index, value ->
                                if (value == null) return@forEachIndexed
                                val x = index * slotWidth + slotWidth / 2f
                                val ratio = (value / maxVal).toFloat().coerceIn(0f, 1f)
                                val y = topPad + chartHeight * (1f - ratio)
                                drawCircle(
                                    color = if (index == selectedIndex) accent else muted,
                                    radius = if (index == selectedIndex) 5.dp.toPx() else 3.5.dp.toPx(),
                                    center = Offset(x, y),
                                )
                            }
                        }
                    }

                    weekMarkers?.forEachIndexed { index, weekPoint ->
                        val centerX = index * slotWidth + slotWidth / 2f
                        if (weekPoint.hasProgramSwitch) {
                            drawLine(
                                color = avgColor.copy(alpha = 0.7f),
                                start = Offset(index * slotWidth, topPad),
                                end = Offset(index * slotWidth, topPad + chartHeight),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
                            )
                        }
                        if (weekPoint.isFirstHistoryWeek) {
                            drawCircle(
                                color = avgColor,
                                radius = 3.dp.toPx(),
                                center = Offset(centerX, size.height - 4.dp.toPx()),
                            )
                        }
                        if (weekPoint.hasMixedWeekVariants) {
                            drawCircle(
                                color = secondaryMarkerColor,
                                radius = 2.5.dp.toPx(),
                                center = Offset(centerX, 6.dp.toPx()),
                            )
                        }
                    }
                }
                if (axisStartLabel != null && axisEndLabel != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = axisStartLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                        )
                        Text(
                            text = axisEndLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicsExerciseWorkoutBaselineSelector(
    baseline: DynamicsExerciseWorkoutBaseline,
    onSelectPrevious: () -> Unit,
    onOpenManualPicker: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val prevSelected = baseline is DynamicsExerciseWorkoutBaseline.PreviousWorkout
        val manualSelected = baseline is DynamicsExerciseWorkoutBaseline.ManualWorkout
        val prevBg by animateColorAsState(
            targetValue = if (prevSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            label = "workout-baseline-prev-bg",
        )
        val manualBg by animateColorAsState(
            targetValue = if (manualSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            },
            label = "workout-baseline-manual-bg",
        )
        Surface(
            modifier = Modifier
                .testTag("dynamics-exercise-baseline-previous")
                .clip(CircleShape)
                .clickable(role = Role.Tab, onClick = onSelectPrevious)
                .semantics {
                    selected = prevSelected
                    role = Role.Tab
                },
            shape = CircleShape,
            color = prevBg,
        ) {
            Text(
                text = "Пред. тренировка",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (prevSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Surface(
            modifier = Modifier
                .testTag("dynamics-exercise-baseline-manual")
                .clip(CircleShape)
                .clickable(role = Role.Tab, onClick = onOpenManualPicker)
                .semantics {
                    selected = manualSelected
                    role = Role.Tab
                },
            shape = CircleShape,
            color = manualBg,
        ) {
            Text(
                text = "Выбрать тренировку",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (manualSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DynamicsExerciseWorkoutDetailCard(
    series: ExerciseDynamicsSeries,
    point: DynamicsExerciseWorkoutPoint,
    tonnageMode: TonnageDisplayMode,
    onOpenWorkoutDetails: (Long) -> Unit,
) {
    val comparison = point.comparisonByMetric[series.selectedMetric]
    val peak = point.peakByMetric[series.selectedMetric]
    val (metricNumber, metricUnit) = formatExerciseDynamicsMetricParts(series.selectedMetric, point.value)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("dynamics-exercise-detail-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${point.localDate.dayOfMonth} ${formatHistoryShortMonth(point.localDate.month)} · ${point.dayName}",
                style = MaterialTheme.typography.labelLarge,
                color = FittyTheme.colors.textDim,
            )
            if (series.selectedMetric == DynamicsExerciseMetric.EXTERNAL_TONNAGE) {
                point.tonnage?.takeIf { it.current.estimated.totalApplicableSets > 0 }?.let {
                    DynamicsTonnageDetails(it, tonnageMode)
                } ?: Text("Нет данных по тоннажу", style = MaterialTheme.typography.bodyMedium)
            } else {
                FittyMetricText(
                    value = metricNumber,
                    unit = metricUnit,
                    modifier = Modifier.testTag("dynamics-exercise-selected-value"),
                    valueStyle = FittyTheme.typography.metric,
                    unitStyle = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (comparison != null) {
                    Text(
                        text = comparison.formattedDelta,
                        modifier = Modifier.testTag("dynamics-exercise-detail-delta"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val contextBadges = buildList {
                if (point.programName.isNotBlank()) add(point.programName)
                add(formatWeekVariantLabel(point.weekVariant))
                if (point.isLightened) add("Облегчённая")
            }
            if (contextBadges.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.testTag("dynamics-exercise-workout-context"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    contextBadges.forEach { badge ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = badge,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            DynamicsExerciseProgressBlock(evaluation = point.progressEvaluation)
            val increase = point.bodyWeightLoadIncrease
            if (increase != null) {
                BodyWeightLoadIncreaseText(increase)
            } else if (series.selectedMetric == DynamicsExerciseMetric.EXTERNAL_TONNAGE &&
                tonnageMode != TonnageDisplayMode.EXTERNAL
            ) {
                EstimatedLoadReadout(point.peakEstimatedLoadKg)
            }
            if (peak != null) {
                DynamicsExercisePeakBlock(
                    peak = peak,
                    onOpenWorkoutDetails = onOpenWorkoutDetails,
                )
            }
        }
    }
}

@Composable
private fun DynamicsExerciseSnapshotSeriesSwitcher(
    seriesOptions: List<DynamicsExerciseSnapshotSeries>,
    selectedKey: String?,
    onSelectSeries: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamics-exercise-series-switcher"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Серии несовместимых записей",
            style = MaterialTheme.typography.labelMedium,
            color = FittyTheme.colors.textDim,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            seriesOptions.forEach { option ->
                val isSelected = option.key == selectedKey
                Surface(
                    modifier = Modifier
                        .testTag("dynamics-exercise-series-${option.key}")
                        .clip(CircleShape)
                        .clickable(role = Role.Tab) { onSelectSeries(option.key) }
                        .semantics {
                            selected = isSelected
                            role = Role.Tab
                        },
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                ) {
                    Text(
                        text = "${option.label} (${option.workoutCount})",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicsExerciseProgressBlock(
    evaluation: DynamicsExerciseProgressEvaluation,
) {
    val label = when (evaluation.status) {
        DynamicsExerciseProgressStatus.COMPARED -> when (evaluation.peakTrend) {
            ComparisonTrend.UP -> "Оценка прогресса: Прогресс"
            ComparisonTrend.SAME -> "Оценка прогресса: Без изменений"
            ComparisonTrend.DOWN -> "Оценка прогресса: Снижение"
            ComparisonTrend.NEUTRAL, null -> "Оценка прогресса: Смешанный сдвиг"
        }
        DynamicsExerciseProgressStatus.LIGHTENED ->
            "Облегчённая тренировка — прогресс не оценивается"
        DynamicsExerciseProgressStatus.LIGHTENED_BASELINE ->
            "Облегчённая тренировка не используется как база прогресса"
        DynamicsExerciseProgressStatus.WEEK_VARIANT_MISMATCH ->
            "Разные типы недель — прогресс не оценивается"
        DynamicsExerciseProgressStatus.NO_COMPATIBLE_BASELINE ->
            "Нет сопоставимой базы для оценки прогресса"
    }
    val labelColor = when {
        evaluation.status != DynamicsExerciseProgressStatus.COMPARED -> FittyTheme.colors.textDim
        evaluation.peakTrend == ComparisonTrend.UP -> MaterialTheme.colorScheme.primary
        evaluation.peakTrend == ComparisonTrend.DOWN -> FittyTheme.colors.amber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamics-exercise-progress-card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                modifier = Modifier.testTag("dynamics-exercise-progress-label"),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = labelColor,
            )
            if (evaluation.status == DynamicsExerciseProgressStatus.COMPARED &&
                evaluation.baselineDate != null &&
                evaluation.baselineDayName != null
            ) {
                val sameDayNote = if (evaluation.isSameTrainingDay) " · тот же день" else ""
                Text(
                    text = "База: ${evaluation.baselineDate.dayOfMonth} ${formatHistoryShortMonth(evaluation.baselineDate.month)} · ${evaluation.baselineDayName}$sameDayNote",
                    modifier = Modifier.testTag("dynamics-exercise-progress-baseline"),
                    style = MaterialTheme.typography.labelMedium,
                    color = FittyTheme.colors.textDim,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DynamicsExerciseWeekDetailCard(
    series: ExerciseDynamicsSeries,
    point: DynamicsExerciseWeekPoint,
    tonnageMode: TonnageDisplayMode,
    onOpenWeekWorkouts: () -> Unit,
    onOpenWorkoutDetails: (Long) -> Unit,
) {
    val comparison = point.comparisonByMetric[series.selectedMetric]
    val peak = point.peakByMetric[series.selectedMetric]
    val (metricNumber, metricUnit) = formatExerciseDynamicsMetricParts(series.selectedMetric, point.value)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("dynamics-exercise-detail-card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatWeeklyRangeLabel(point.weekStart),
                    style = MaterialTheme.typography.labelLarge,
                    color = FittyTheme.colors.textDim,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (point.isIncompleteCurrentWeek) {
                        Text(
                            text = "Незавершённая",
                            modifier = Modifier.testTag("dynamics-exercise-incomplete-badge"),
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.amber,
                        )
                    }
                    if (point.isFirstHistoryWeek) {
                        Text(
                            text = DYNAMICS_FIRST_WEEK_LABEL,
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.amber,
                        )
                    }
                }
            }
            if (series.selectedMetric == DynamicsExerciseMetric.EXTERNAL_TONNAGE) {
                point.tonnage?.takeIf { it.current.estimated.totalApplicableSets > 0 }?.let {
                    DynamicsTonnageDetails(it, tonnageMode)
                } ?: Text("Нет данных по тоннажу", style = MaterialTheme.typography.bodyMedium)
            } else {
                FittyMetricText(
                    value = metricNumber,
                    unit = metricUnit,
                    modifier = Modifier.testTag("dynamics-exercise-selected-value"),
                    valueStyle = FittyTheme.typography.metric,
                    unitStyle = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (comparison != null) {
                    val baselineNote = when (series.weekBaseline) {
                        DynamicsComparisonBaseline.FourWeekAverage ->
                            comparison.baselineSampleSize?.let(::formatFourWeekAverageLabel)
                        else -> null
                    }
                    val sameDaysNote = if (comparison.isSameDaysToDate) {
                        " (${formatSameDaysRangeLabel(series.today)})"
                    } else {
                        ""
                    }
                    Text(
                        text = buildString {
                            append(comparison.formattedDelta)
                            if (baselineNote != null) {
                                append(" · ")
                                append(baselineNote)
                            }
                            append(sameDaysNote)
                        },
                        modifier = Modifier.testTag("dynamics-exercise-detail-delta"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (comparison.isSameDaysToDate && comparison.fullPreviousWeekValue != null) {
                        Text(
                            text = "Полный итог прошлой недели: ${
                                formatExerciseDynamicsMetricValue(
                                    series.selectedMetric,
                                    comparison.fullPreviousWeekValue,
                                )
                            }",
                            modifier = Modifier.testTag("dynamics-exercise-full-prev-week"),
                            style = MaterialTheme.typography.labelMedium,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
            }
            if (tonnageMode != TonnageDisplayMode.EXTERNAL) {
                val workout = point.loadIncreaseWorkout
                val increase = workout?.bodyWeightLoadIncrease
                if (increase != null) {
                    val baseline = workout.progressEvaluation.baselineDate
                    Text(
                        text = if (baseline == null) {
                            "Сравнение отдельных тренировок"
                        } else {
                            "Тренировки: ${baseline.dayOfMonth} ${formatHistoryShortMonth(baseline.month)} → " +
                                "${workout.localDate.dayOfMonth} ${formatHistoryShortMonth(workout.localDate.month)}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    BodyWeightLoadIncreaseText(increase)
                } else if (series.selectedMetric == DynamicsExerciseMetric.EXTERNAL_TONNAGE) {
                    EstimatedLoadReadout(point.peakEstimatedLoadKg)
                }
            }
            val contextBadges = buildList {
                if (point.programNames.isNotEmpty()) {
                    add(point.programNames.joinToString(" → "))
                }
                if (point.hasProgramSwitch) {
                    add("Смена программы")
                }
                if (point.hasMixedWeekVariants) {
                    add("Смешанные типы недель")
                } else if (point.weekVariants.size == 1) {
                    add(formatWeekVariantLabel(point.weekVariants.first()))
                }
                if (point.hasLightenedSession) {
                    add("Облегчённая")
                }
            }
            if (contextBadges.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.testTag("dynamics-exercise-week-context"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    contextBadges.forEach { badge ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = badge,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (peak != null) {
                DynamicsExercisePeakBlock(
                    peak = peak,
                    onOpenWorkoutDetails = onOpenWorkoutDetails,
                )
            }
            if (point.workouts.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dynamics-exercise-open-week-workouts")
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onOpenWeekWorkouts),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Тренировки недели (${point.workouts.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun EstimatedLoadReadout(kg: Double?) {
    if (kg != null) {
        Text(
            text = "Пиковая расчётная нагрузка: ${formatDecimal(kg)} кг",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun DynamicsExercisePeakBlock(
    peak: DynamicsExercisePeakDetail,
    onOpenWorkoutDetails: (Long) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamics-exercise-peak-open-workout")
            .clip(MaterialTheme.shapes.medium)
            .clickable { onOpenWorkoutDetails(peak.sessionId) },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Пиковый подход: ${peak.formattedSet}",
                    modifier = Modifier.testTag("dynamics-exercise-peak-detail"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Достижений пика: ${peak.achievementCount} · ${peak.dayName}",
                    modifier = Modifier.testTag("dynamics-exercise-peak-count"),
                    style = MaterialTheme.typography.labelMedium,
                    color = FittyTheme.colors.textDim,
                )
            }
            FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
        }
    }
}

@Composable
private fun DynamicsOtherExerciseMetricsSection(
    availableMetrics: List<DynamicsExerciseMetric>,
    selectedMetric: DynamicsExerciseMetric,
    valueOf: (DynamicsExerciseMetric) -> Double?,
    formattedDeltaOf: (DynamicsExerciseMetric) -> String,
    onSelectMetric: (DynamicsExerciseMetric) -> Unit,
) {
    val others = availableMetrics.filter { it != selectedMetric }
    if (others.isEmpty()) return
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            others.forEachIndexed { index, metric ->
                if (index > 0) {
                    HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dynamics-exercise-metric-${metric.name.lowercase()}")
                        .clickable { onSelectMetric(metric) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = metric.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val delta = formattedDeltaOf(metric)
                        if (delta.isNotEmpty()) {
                            Text(
                                text = delta,
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                    }
                    val (otherNum, otherUnit) = formatExerciseDynamicsMetricParts(metric, valueOf(metric))
                    FittyMetricText(
                        value = otherNum,
                        unit = otherUnit,
                        valueStyle = MaterialTheme.typography.titleSmall,
                        unitStyle = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DynamicsExercisePickerSheet(
    options: List<DynamicsExerciseOption>,
    selectedKey: String,
    onDismiss: () -> Unit,
    onSelectExercise: (String) -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .consumeSheetVerticalNestedScroll()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Выбор упражнения",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            options.forEach { option ->
                val isSelected = option.key == selectedKey
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dynamics-exercise-option-${option.key}")
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelectExercise(option.key) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = option.displayName,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${option.workoutCount} тр.",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                FittyTheme.colors.textDim
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DynamicsManualWorkoutPickerSheet(
    availableWorkouts: List<DynamicsExerciseWorkoutPoint>,
    selectedBaselineSessionId: Long?,
    onDismiss: () -> Unit,
    onSelectWorkout: (Long) -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .consumeSheetVerticalNestedScroll()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Сравнить с тренировкой",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            availableWorkouts.forEach { point ->
                val isSelected = point.sessionId == selectedBaselineSessionId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dynamics-manual-workout-${point.sessionId}")
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelectWorkout(point.sessionId) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${point.localDate.dayOfMonth} ${formatHistoryShortMonth(point.localDate.month)} · ${point.dayName}",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }
}
