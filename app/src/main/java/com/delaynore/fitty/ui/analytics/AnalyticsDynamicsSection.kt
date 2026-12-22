package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.DYNAMICS_FIRST_WEEK_LABEL
import com.delaynore.fitty.domain.DynamicsChartType
import com.delaynore.fitty.domain.DynamicsPeriod
import com.delaynore.fitty.domain.DynamicsWeekPoint
import com.delaynore.fitty.domain.DynamicsWorkoutMetric
import com.delaynore.fitty.domain.WeeklyWorkoutEntry
import com.delaynore.fitty.domain.WorkoutDynamicsSeries
import com.delaynore.fitty.domain.formatDynamicsMetricValue
import com.delaynore.fitty.domain.formatHistoryGroupedNumber
import com.delaynore.fitty.domain.formatSameDaysRangeLabel
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.consumeSheetVerticalNestedScroll
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
internal fun AnalyticsDynamicsEmptyState(horizontalPadding: Dp) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 36.dp)
            .testTag("analytics-dynamics-empty-state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.TrendUp, size = 24.dp)
            }
        }
        Text(
            text = "Здесь появится динамика после первой завершённой тренировки",
            modifier = Modifier.widthIn(max = 280.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun AnalyticsDynamicsSection(
    series: WorkoutDynamicsSeries,
    selectedWeekStart: LocalDate,
    horizontalPadding: Dp,
    onSelectPeriod: (DynamicsPeriod) -> Unit,
    onSelectMetric: (DynamicsWorkoutMetric) -> Unit,
    onSelectWeek: (LocalDate) -> Unit,
    onOpenWorkoutDetails: (Long) -> Unit,
) {
    val selectedPoint = series.weeks.firstOrNull { it.weekStart == selectedWeekStart }
        ?: series.weeks.lastOrNull()
        ?: return
    var showWeekWorkoutsSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 14.dp)
            .testTag("analytics-dynamics-content"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DynamicsSliceHeader()
        DynamicsPeriodSelector(
            selectedPeriod = series.period,
            onSelectPeriod = onSelectPeriod,
        )
        DynamicsChartCard(
            series = series,
            selectedPoint = selectedPoint,
            onSelectWeek = onSelectWeek,
        )
        DynamicsWeekDetailCard(
            series = series,
            selectedPoint = selectedPoint,
            onOpenWeekWorkouts = { showWeekWorkoutsSheet = true },
        )
        DynamicsOtherMetricsSection(
            selectedMetric = series.selectedMetric,
            selectedPoint = selectedPoint,
            onSelectMetric = onSelectMetric,
        )
    }

    if (showWeekWorkoutsSheet) {
        DynamicsWeekWorkoutsSheet(
            weekPoint = selectedPoint,
            onDismiss = { showWeekWorkoutsSheet = false },
            onOpenWorkoutDetails = { sessionId ->
                showWeekWorkoutsSheet = false
                onOpenWorkoutDetails(sessionId)
            },
        )
    }
}

@Composable
private fun DynamicsSliceHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .testTag("dynamics-slice-workouts")
                .semantics { selected = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(
                text = "Тренировки",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun DynamicsPeriodSelector(
    selectedPeriod: DynamicsPeriod,
    onSelectPeriod: (DynamicsPeriod) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DynamicsPeriod.entries.forEach { period ->
            val isSelected = period == selectedPeriod
            Surface(
                modifier = Modifier
                    .testTag("dynamics-period-${period.weeks}")
                    .clip(CircleShape)
                    .clickable(role = Role.Tab) { onSelectPeriod(period) }
                    .semantics {
                        selected = isSelected
                        role = Role.Tab
                    },
                shape = CircleShape,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surface
                },
            ) {
                Text(
                    text = period.label,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DynamicsChartCard(
    series: WorkoutDynamicsSeries,
    selectedPoint: DynamicsWeekPoint,
    onSelectWeek: (LocalDate) -> Unit,
) {
    val weeks = series.weeks
    val chartType = series.selectedMetric.chartType
    val primaryColor = MaterialTheme.colorScheme.primary
    val unselectedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val zeroBarColor = MaterialTheme.colorScheme.surfaceVariant
    val gridColor = FittyTheme.colors.surfaceHairline
    val incompleteBorderColor = FittyTheme.colors.amber
    val firstWeekMarkerColor = FittyTheme.colors.textDim
    val surfaceColor = MaterialTheme.colorScheme.surface

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamics-chart-card"),
        shape = MaterialTheme.shapes.large,
        color = surfaceColor,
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
                    text = series.selectedMetric.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (chartType == DynamicsChartType.LINE) "Линия" else "Столбцы",
                    modifier = Modifier.testTag("dynamics-chart-type-label"),
                    style = MaterialTheme.typography.labelSmall,
                    color = FittyTheme.colors.textDim,
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .testTag("dynamics-chart-canvas")
                    .pointerInput(weeks) {
                        detectTapGestures { tapOffset ->
                            if (weeks.isEmpty() || size.width <= 0) return@detectTapGestures
                            val slotWidth = size.width.toFloat() / weeks.size.toFloat()
                            val index = (tapOffset.x / slotWidth)
                                .toInt()
                                .coerceIn(0, weeks.lastIndex)
                            onSelectWeek(weeks[index].weekStart)
                        }
                    },
            ) {
                if (weeks.isEmpty()) return@Canvas
                val topPad = 12.dp.toPx()
                val bottomPad = 12.dp.toPx()
                val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val maxVal = weeks.mapNotNull { it.value }.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
                val count = weeks.size
                val slotWidth = size.width / count.toFloat()

                // Horizontal baseline & mid-grid
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad + plotHeight),
                    end = Offset(size.width, topPad + plotHeight),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = gridColor.copy(alpha = 0.5f),
                    start = Offset(0f, topPad + plotHeight * 0.5f),
                    end = Offset(size.width, topPad + plotHeight * 0.5f),
                    strokeWidth = 1.dp.toPx(),
                )

                // First history week vertical dashed marker
                weeks.forEachIndexed { index, point ->
                    if (point.isFirstHistoryWeek) {
                        val centerX = slotWidth * index + slotWidth * 0.5f
                        drawLine(
                            color = firstWeekMarkerColor.copy(alpha = 0.55f),
                            start = Offset(centerX, topPad),
                            end = Offset(centerX, topPad + plotHeight),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        )
                    }
                }

                when (chartType) {
                    DynamicsChartType.BAR -> {
                        val barWidth = (slotWidth * 0.62f).coerceIn(2.dp.toPx(), 28.dp.toPx())
                        val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        weeks.forEachIndexed { index, point ->
                            val isSelected = point.weekStart == selectedPoint.weekStart
                            val value = (point.value ?: 0.0).coerceAtLeast(0.0)
                            val fraction = (value / maxVal).toFloat().coerceIn(0f, 1f)
                            val barHeight = if (value > 0.0) {
                                (plotHeight * fraction).coerceAtLeast(4.dp.toPx())
                            } else {
                                2.dp.toPx()
                            }
                            val left = slotWidth * index + (slotWidth - barWidth) * 0.5f
                            val top = topPad + plotHeight - barHeight
                            val fillColor = when {
                                value <= 0.0 && isSelected -> primaryColor.copy(alpha = 0.6f)
                                value <= 0.0 -> zeroBarColor
                                isSelected -> primaryColor
                                else -> unselectedColor
                            }
                            drawRoundRect(
                                color = fillColor,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner,
                            )
                            if (point.isIncompleteCurrentWeek) {
                                drawRoundRect(
                                    color = incompleteBorderColor,
                                    topLeft = Offset(left, top),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = corner,
                                    style = Stroke(
                                        width = 1.5.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)),
                                    ),
                                )
                            }
                        }
                    }

                    DynamicsChartType.LINE -> {
                        val strokeWidth = 2.5.dp.toPx()
                        var activePath: Path? = null
                        weeks.forEachIndexed { index, point ->
                            val value = point.value
                            if (value == null) {
                                activePath?.let { path ->
                                    drawPath(
                                        path = path,
                                        color = primaryColor,
                                        style = Stroke(
                                            width = strokeWidth,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                        ),
                                    )
                                }
                                activePath = null
                            } else {
                                val x = slotWidth * index + slotWidth * 0.5f
                                val fraction = (value / maxVal).toFloat().coerceIn(0f, 1f)
                                val y = topPad + plotHeight * (1f - fraction)
                                if (activePath == null) {
                                    activePath = Path().apply { moveTo(x, y) }
                                } else {
                                    activePath.lineTo(x, y)
                                }
                            }
                        }
                        activePath?.let { path ->
                            drawPath(
                                path = path,
                                color = primaryColor,
                                style = Stroke(
                                    width = strokeWidth,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                        weeks.forEachIndexed { index, point ->
                            val value = point.value ?: return@forEachIndexed
                            val isSelected = point.weekStart == selectedPoint.weekStart
                            val x = slotWidth * index + slotWidth * 0.5f
                            val fraction = (value / maxVal).toFloat().coerceIn(0f, 1f)
                            val y = topPad + plotHeight * (1f - fraction)
                            val radius = if (isSelected) 5.dp.toPx() else 3.dp.toPx()
                            drawCircle(
                                color = if (point.isIncompleteCurrentWeek) incompleteBorderColor else primaryColor,
                                radius = radius,
                                center = Offset(x, y),
                            )
                            if (isSelected) {
                                drawCircle(
                                    color = surfaceColor,
                                    radius = 2.dp.toPx(),
                                    center = Offset(x, y),
                                )
                            }
                        }
                    }
                }
            }

            if (weeks.isNotEmpty()) {
                val firstLabel = formatWeeklyRangeLabel(weeks.first().weekStart)
                val lastLabel = formatWeeklyRangeLabel(weeks.last().weekStart)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = firstLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.textDim,
                    )
                    Text(
                        text = "${weeks.size} нед",
                        modifier = Modifier.testTag("dynamics-weeks-count"),
                        style = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.textDim,
                    )
                    Text(
                        text = lastLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.textDim,
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicsWeekDetailCard(
    series: WorkoutDynamicsSeries,
    selectedPoint: DynamicsWeekPoint,
    onOpenWeekWorkouts: () -> Unit,
) {
    val selectedMetric = series.selectedMetric
    val comparison = series.comparisonFor(selectedPoint.weekStart, selectedMetric)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamics-week-detail"),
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
                    text = formatWeeklyRangeLabel(selectedPoint.weekStart),
                    modifier = Modifier.testTag("dynamics-selected-week-range"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selectedPoint.isIncompleteCurrentWeek) {
                        Surface(
                            modifier = Modifier.testTag("dynamics-badge-incomplete"),
                            shape = CircleShape,
                            color = FittyTheme.colors.amber.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "Незавершённая",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.amber,
                            )
                        }
                    }
                    if (selectedPoint.isFirstHistoryWeek) {
                        Surface(
                            modifier = Modifier.testTag("dynamics-badge-first-week"),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = DYNAMICS_FIRST_WEEK_LABEL,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            FittyMetricText(
                value = formatDynamicsMetricValue(selectedMetric, selectedPoint.value),
                modifier = Modifier.testTag("dynamics-selected-value"),
                valueStyle = FittyTheme.typography.metric,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = comparison.formattedDelta,
                    modifier = Modifier.testTag("dynamics-selected-delta"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FittyTheme.colors.textDim,
                )
                if (comparison.isSameDaysToDate) {
                    Text(
                        text = "Сравнение за ${formatSameDaysRangeLabel(series.today)} прошлой недели",
                        style = MaterialTheme.typography.bodySmall,
                        color = FittyTheme.colors.textDim,
                    )
                    if (comparison.fullPreviousWeekValue != null) {
                        Text(
                            text = "Полный итог прошлой недели: ${
                                formatDynamicsMetricValue(selectedMetric, comparison.fullPreviousWeekValue)
                            }",
                            modifier = Modifier.testTag("dynamics-full-prev-week"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            HorizontalDivider(color = FittyTheme.colors.surfaceHairline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onOpenWeekWorkouts)
                    .padding(vertical = 6.dp)
                    .testTag("dynamics-open-week-workouts"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Тренировки недели (${selectedPoint.workouts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                    FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun DynamicsOtherMetricsSection(
    selectedMetric: DynamicsWorkoutMetric,
    selectedPoint: DynamicsWeekPoint,
    onSelectMetric: (DynamicsWorkoutMetric) -> Unit,
) {
    val otherMetrics = remember(selectedMetric) {
        DynamicsWorkoutMetric.entries.filter { it != selectedMetric }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamics-other-metrics"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            otherMetrics.forEachIndexed { index, metric ->
                val value = selectedPoint.metricValue(metric)
                val comparison = selectedPoint.comparisonByMetric[metric]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMetric(metric) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("dynamics-metric-${metric.name.lowercase()}"),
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (comparison != null) {
                            Text(
                                text = comparison.formattedDelta,
                                style = MaterialTheme.typography.bodySmall,
                                color = FittyTheme.colors.textDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FittyMetricText(
                        value = formatDynamicsMetricValue(metric, value),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (index < otherMetrics.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = FittyTheme.colors.surfaceHairline,
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicsWeekWorkoutsSheet(
    weekPoint: DynamicsWeekPoint,
    onDismiss: () -> Unit,
    onOpenWorkoutDetails: (Long) -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .consumeSheetVerticalNestedScroll()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("dynamics-week-workouts-sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Тренировки: ${formatWeeklyRangeLabel(weekPoint.weekStart)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (weekPoint.workouts.isEmpty()) {
                Text(
                    text = "На этой неделе тренировок не было",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FittyTheme.colors.textDim,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                weekPoint.workouts.forEach { workout ->
                    DynamicsWeekWorkoutRow(
                        workout = workout,
                        onClick = { onOpenWorkoutDetails(workout.sessionId) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DynamicsWeekWorkoutRow(
    workout: WeeklyWorkoutEntry,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("dynamics-week-workout-${workout.sessionId}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = workout.dayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = buildString {
                        append(workout.programName)
                        append(" · ")
                        append("${workout.loggedSetCount} подх.")
                        if (workout.externalTonnageKg > 0.0) {
                            append(" · ${formatHistoryGroupedNumber(workout.externalTonnageKg)} кг")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
            }
        }
    }
}
