package com.delaynore.fitty.ui.analytics

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.DYNAMICS_FIRST_WEEK_LABEL
import com.delaynore.fitty.domain.DynamicsChartType
import com.delaynore.fitty.domain.DynamicsComparisonBaseline
import com.delaynore.fitty.domain.DynamicsExerciseMetric
import com.delaynore.fitty.domain.DynamicsExerciseMode
import com.delaynore.fitty.domain.DynamicsExerciseOption
import com.delaynore.fitty.domain.DynamicsExerciseWorkoutBaseline
import com.delaynore.fitty.domain.DynamicsMuscleMetric
import com.delaynore.fitty.domain.DynamicsMuscleWeekPoint
import com.delaynore.fitty.domain.DynamicsPeriod
import com.delaynore.fitty.domain.DynamicsSlice
import com.delaynore.fitty.domain.DynamicsWeekPoint
import com.delaynore.fitty.domain.TonnageDisplayMode
import androidx.compose.runtime.saveable.rememberSaveable
import com.delaynore.fitty.domain.DynamicsWorkoutMetric
import com.delaynore.fitty.domain.ExerciseDynamicsSeries
import com.delaynore.fitty.domain.MuscleCatalog
import com.delaynore.fitty.domain.MuscleDynamicsSeries
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleNodeKind
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeeklyWorkoutEntry
import com.delaynore.fitty.domain.WorkoutDynamicsSeries
import com.delaynore.fitty.domain.formatDynamicsMetricPairs
import com.delaynore.fitty.domain.formatDynamicsMetricValue
import com.delaynore.fitty.domain.formatFourWeekAverageLabel
import com.delaynore.fitty.domain.formatHistoryGroupedNumber
import com.delaynore.fitty.domain.formatMuscleDynamicsMetricParts
import com.delaynore.fitty.domain.formatMuscleDynamicsMetricValue
import com.delaynore.fitty.domain.formatSameDaysRangeLabel
import com.delaynore.fitty.domain.formatWeekVariantLabel
import com.delaynore.fitty.domain.formatWeeklyRangeLabel
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.consumeSheetVerticalNestedScroll
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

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

internal data class AnalyticsDynamicsActions(
    val onSelectSlice: (DynamicsSlice) -> Unit = {},
    val onSelectPeriod: (DynamicsPeriod) -> Unit = {},
    val onSelectMetric: (DynamicsWorkoutMetric) -> Unit = {},
    val onSelectMuscle: (MuscleId) -> Unit = {},
    val onSelectMuscleMetric: (DynamicsMuscleMetric) -> Unit = {},
    val onToggleMusclePairedBars: () -> Unit = {},
    val onSelectExercise: (String) -> Unit = {},
    val onSelectExerciseSnapshotSeries: (String) -> Unit = {},
    val onSelectExerciseMode: (DynamicsExerciseMode) -> Unit = {},
    val onSelectExerciseMetric: (DynamicsExerciseMetric) -> Unit = {},
    val onSelectExerciseWorkout: (Long) -> Unit = {},
    val onSelectExerciseWorkoutBaseline: (DynamicsExerciseWorkoutBaseline) -> Unit = {},
    val onSelectWeek: (LocalDate) -> Unit = {},
    val onShiftWindow: (Long) -> Unit = {},
    val onJumpToDate: (LocalDate) -> Unit = {},
    val onReturnToToday: () -> Unit = {},
    val onSelectComparisonBaseline: (DynamicsComparisonBaseline) -> Unit = {},
    val onToggleAverageLine: () -> Unit = {},
    val onSelectWeekVariantFilter: (WeekVariant?) -> Unit = {},
    val onOpenWorkoutDetails: (Long) -> Unit = {},
    val onOpenBodyMeasurements: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnalyticsDynamicsSection(
    slice: DynamicsSlice,
    initialTonnageMode: TonnageDisplayMode,
    series: WorkoutDynamicsSeries,
    muscleSeries: MuscleDynamicsSeries?,
    musclePairedBars: Boolean,
    exerciseOptions: List<DynamicsExerciseOption> = emptyList(),
    exerciseSeries: ExerciseDynamicsSeries? = null,
    selectedExerciseSessionId: Long? = null,
    selectedWeekStart: LocalDate,
    showAverageLine: Boolean,
    horizontalPadding: Dp,
    actions: AnalyticsDynamicsActions,
) {
    val selectedPoint = series.weeks.firstOrNull { it.weekStart == selectedWeekStart }
        ?: series.weeks.lastOrNull()
        ?: return
    val selectedMusclePoint = muscleSeries?.weeks?.firstOrNull { it.weekStart == selectedWeekStart }
        ?: muscleSeries?.weeks?.lastOrNull()
    var tonnageMode by rememberSaveable(initialTonnageMode) { mutableStateOf(initialTonnageMode) }
    var showWeekWorkoutsSheet by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showManualWeekSheet by remember { mutableStateOf(false) }
    var showMusclePickerSheet by remember { mutableStateOf(false) }
    var showExercisePickerSheet by remember { mutableStateOf(false) }
    var showManualWorkoutSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 14.dp)
            .testTag("analytics-dynamics-content"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DynamicsSliceHeader(
            selectedSlice = slice,
            onSelectSlice = actions.onSelectSlice,
        )
        if (slice == DynamicsSlice.MUSCLES && muscleSeries != null) {
            DynamicsMuscleSelectorRow(
                muscleLabel = muscleSeries.muscleLabel,
                pairedBars = musclePairedBars,
                onOpenMusclePicker = { showMusclePickerSheet = true },
                onTogglePairedBars = actions.onToggleMusclePairedBars,
            )
        }
        if (slice == DynamicsSlice.EXERCISES && exerciseSeries != null) {
            DynamicsExerciseSelectorRow(
                exerciseName = exerciseSeries.exercise.displayName,
                mode = exerciseSeries.mode,
                onOpenExercisePicker = { showExercisePickerSheet = true },
                onSelectMode = actions.onSelectExerciseMode,
            )
        }
        DynamicsPeriodSelector(
            selectedPeriod = series.period,
            isViewingCurrentPeriod = series.isViewingCurrentPeriod,
            onSelectPeriod = actions.onSelectPeriod,
            onOpenDatePicker = { showDatePicker = true },
            onReturnToToday = actions.onReturnToToday,
        )
        DynamicsControlsRow(
            showAverageLine = showAverageLine,
            onToggleAverageLine = actions.onToggleAverageLine,
            weekVariantFilter = series.weekVariantFilter,
            onSelectWeekVariantFilter = actions.onSelectWeekVariantFilter,
        )
        Crossfade(
            targetState = slice,
            label = "dynamics-slice",
        ) { activeSlice ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (activeSlice == DynamicsSlice.EXERCISES && exerciseSeries != null) {
                    AnalyticsDynamicsExerciseBody(
                        series = exerciseSeries,
                        tonnageMode = tonnageMode,
                        onSelectTonnageMode = { tonnageMode = it },
                        selectedSessionId = selectedExerciseSessionId,
                        selectedWeekStart = selectedWeekStart,
                        showAverageLine = showAverageLine,
                        onSelectWorkout = actions.onSelectExerciseWorkout,
                        onSelectSnapshotSeries = actions.onSelectExerciseSnapshotSeries,
                        onSelectWeek = actions.onSelectWeek,
                        onShiftWindow = actions.onShiftWindow,
                        onSelectWorkoutBaseline = actions.onSelectExerciseWorkoutBaseline,
                        onOpenManualWorkoutPicker = { showManualWorkoutSheet = true },
                        onSelectWeekBaseline = actions.onSelectComparisonBaseline,
                        onOpenManualWeekPicker = { showManualWeekSheet = true },
                        onSelectMetric = actions.onSelectExerciseMetric,
                        onOpenWeekWorkouts = { showWeekWorkoutsSheet = true },
                        onOpenWorkoutDetails = actions.onOpenWorkoutDetails,
                    )
                } else if (activeSlice == DynamicsSlice.MUSCLES && muscleSeries != null && selectedMusclePoint != null) {
                    DynamicsMuscleChartCard(
                        series = muscleSeries,
                        selectedPoint = selectedMusclePoint,
                        pairedBars = musclePairedBars,
                        showAverageLine = showAverageLine,
                        onSelectWeek = actions.onSelectWeek,
                        onShiftWindow = actions.onShiftWindow,
                    )
                    DynamicsComparisonSelector(
                        baseline = muscleSeries.comparisonBaseline,
                        onSelectPreviousWeek = { actions.onSelectComparisonBaseline(DynamicsComparisonBaseline.PreviousWeek) },
                        onSelectFourWeekAverage = { actions.onSelectComparisonBaseline(DynamicsComparisonBaseline.FourWeekAverage) },
                        onOpenManualWeekPicker = { showManualWeekSheet = true },
                    )
                    DynamicsMuscleWeekDetailCard(
                        series = muscleSeries,
                        selectedPoint = selectedMusclePoint,
                        pairedBars = musclePairedBars,
                        onOpenWeekWorkouts = { showWeekWorkoutsSheet = true },
                    )
                    DynamicsOtherMuscleMetricsSection(
                        selectedMetric = muscleSeries.selectedMetric,
                        pairedBars = musclePairedBars,
                        selectedPoint = selectedMusclePoint,
                        onSelectMetric = actions.onSelectMuscleMetric,
                    )
                } else {
                    if (series.selectedMetric == DynamicsWorkoutMetric.EXTERNAL_TONNAGE) {
                        DynamicsTonnageChart(
                            points = series.weeks.map { it.tonnage },
                            selectedIndex = series.weeks.indexOf(selectedPoint),
                            mode = tonnageMode,
                            onSelectMode = { tonnageMode = it },
                            onSelectIndex = { actions.onSelectWeek(series.weeks[it].weekStart) },
                            onShiftWindow = actions.onShiftWindow,
                            axisStart = series.weeks.firstOrNull()?.weekStart?.let(::formatWeeklyRangeLabel),
                            axisEnd = series.weeks.lastOrNull()?.weekStart?.let(::formatWeeklyRangeLabel),
                            canvasTag = "dynamics-chart-canvas",
                            averageExternal = series.visiblePeriodAverage.takeIf { showAverageLine },
                        )
                    } else {
                        DynamicsChartCard(
                            series = series,
                            selectedPoint = selectedPoint,
                            showAverageLine = showAverageLine,
                            onSelectWeek = actions.onSelectWeek,
                            onShiftWindow = actions.onShiftWindow,
                        )
                    }
                    DynamicsComparisonSelector(
                        baseline = series.comparisonBaseline,
                        onSelectPreviousWeek = { actions.onSelectComparisonBaseline(DynamicsComparisonBaseline.PreviousWeek) },
                        onSelectFourWeekAverage = { actions.onSelectComparisonBaseline(DynamicsComparisonBaseline.FourWeekAverage) },
                        onOpenManualWeekPicker = { showManualWeekSheet = true },
                    )
                    DynamicsWeekDetailCard(
                        series = series,
                        tonnageMode = tonnageMode,
                        selectedPoint = selectedPoint,
                        onOpenWeekWorkouts = { showWeekWorkoutsSheet = true },
                    )
                    DynamicsOtherMetricsSection(
                        selectedMetric = series.selectedMetric,
                        selectedPoint = selectedPoint,
                        onSelectMetric = actions.onSelectMetric,
                    )
                }
            }
        }

        DynamicsBodyMeasurementsLinkCard(
            onClick = actions.onOpenBodyMeasurements,
        )
    }

    if (showWeekWorkoutsSheet) {
        val selectedExerciseWeekPoint = exerciseSeries?.weekPoints?.firstOrNull {
            it.weekStart == selectedWeekStart
        } ?: exerciseSeries?.weekPoints?.lastOrNull()
        val sheetWeekStart = when {
            slice == DynamicsSlice.EXERCISES && selectedExerciseWeekPoint != null ->
                selectedExerciseWeekPoint.weekStart
            slice == DynamicsSlice.MUSCLES && selectedMusclePoint != null ->
                selectedMusclePoint.weekStart
            else -> selectedPoint.weekStart
        }
        val sheetWorkouts = when {
            slice == DynamicsSlice.EXERCISES && selectedExerciseWeekPoint != null ->
                selectedExerciseWeekPoint.workouts
            slice == DynamicsSlice.MUSCLES && selectedMusclePoint != null ->
                selectedMusclePoint.workouts
            else -> selectedPoint.workouts
        }
        DynamicsWeekWorkoutsSheet(
            weekStart = sheetWeekStart,
            workouts = sheetWorkouts,
            onDismiss = { showWeekWorkoutsSheet = false },
            onOpenWorkoutDetails = { sessionId ->
                showWeekWorkoutsSheet = false
                actions.onOpenWorkoutDetails(sessionId)
            },
        )
    }

    if (showExercisePickerSheet && exerciseSeries != null) {
        DynamicsExercisePickerSheet(
            options = exerciseOptions,
            selectedKey = exerciseSeries.exercise.key,
            onDismiss = { showExercisePickerSheet = false },
            onSelectExercise = { key ->
                showExercisePickerSheet = false
                actions.onSelectExercise(key)
            },
        )
    }

    if (showManualWorkoutSheet && exerciseSeries != null) {
        DynamicsManualWorkoutPickerSheet(
            availableWorkouts = exerciseSeries.availableWorkouts,
            selectedBaselineSessionId = (exerciseSeries.workoutBaseline as? DynamicsExerciseWorkoutBaseline.ManualWorkout)?.sessionId,
            onDismiss = { showManualWorkoutSheet = false },
            onSelectWorkout = { sessionId ->
                showManualWorkoutSheet = false
                actions.onSelectExerciseWorkoutBaseline(DynamicsExerciseWorkoutBaseline.ManualWorkout(sessionId))
            },
        )
    }

    if (showMusclePickerSheet && muscleSeries != null) {
        DynamicsMusclePickerSheet(
            selectedMuscleId = muscleSeries.muscleId,
            onDismiss = { showMusclePickerSheet = false },
            onSelectMuscle = { muscleId ->
                showMusclePickerSheet = false
                actions.onSelectMuscle(muscleId)
            },
        )
    }

    if (showManualWeekSheet) {
        DynamicsManualWeekPickerSheet(
            availableWeeks = series.availableHistoryWeeks,
            selectedBaselineWeek = (series.comparisonBaseline as? DynamicsComparisonBaseline.ManualWeek)?.weekStart,
            onDismiss = { showManualWeekSheet = false },
            onSelectWeek = { weekStart ->
                showManualWeekSheet = false
                actions.onSelectComparisonBaseline(DynamicsComparisonBaseline.ManualWeek(weekStart))
            },
        )
    }

    if (showDatePicker) {
        val initialMillis = selectedPoint.weekStart
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    modifier = Modifier.testTag("dynamics-date-picker-confirm"),
                    onClick = {
                        val pickedMillis = datePickerState.selectedDateMillis
                        showDatePicker = false
                        if (pickedMillis != null) {
                            val pickedDate = Instant.ofEpochMilli(pickedMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            actions.onJumpToDate(pickedDate)
                        }
                    },
                ) {
                    Text("Выбрать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Отмена")
                }
            },
        ) {
            DatePicker(
                state = datePickerState,
                modifier = Modifier.testTag("dynamics-date-picker-dialog"),
            )
        }
    }
}

@Composable
private fun DynamicsBodyMeasurementsLinkCard(
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("dynamics-open-body-measurements"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                FittyGlyph(FittyIcon.Scale, size = 20.dp)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Замеры тела",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Графики и история замеров",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                )
            }
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.ChevronRight, size = 18.dp)
            }
        }
    }
}

@Composable
private fun DynamicsSliceHeader(
    selectedSlice: DynamicsSlice,
    onSelectSlice: (DynamicsSlice) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DynamicsSlice.entries.forEach { slice ->
            val isSelected = slice == selectedSlice
            val tag = when (slice) {
                DynamicsSlice.WORKOUTS -> "dynamics-slice-workouts"
                DynamicsSlice.MUSCLES -> "dynamics-slice-muscles"
                DynamicsSlice.EXERCISES -> "dynamics-slice-exercises"
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .testTag(tag)
                    .clip(CircleShape)
                    .clickable(role = Role.Tab) { onSelectSlice(slice) }
                    .semantics {
                        selected = isSelected
                        role = Role.Tab
                    },
                shape = CircleShape,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = slice.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicsControlsRow(
    showAverageLine: Boolean,
    onToggleAverageLine: () -> Unit,
    weekVariantFilter: WeekVariant?,
    onSelectWeekVariantFilter: (WeekVariant?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .testTag("dynamics-average-line-toggle")
                .clip(CircleShape)
                .clickable(onClick = onToggleAverageLine)
                .semantics { selected = showAverageLine },
            shape = CircleShape,
            color = if (showAverageLine) {
                FittyTheme.colors.amber.copy(alpha = 0.2f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ) {
            Text(
                text = "Среднее",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (showAverageLine) {
                    FittyTheme.colors.amber
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
            )
        }

        val filterOptions: List<Pair<WeekVariant?, String>> = listOf(
            null to "Все недели",
            WeekVariant.REGULAR to formatWeekVariantLabel(WeekVariant.REGULAR),
            WeekVariant.HEAVY to formatWeekVariantLabel(WeekVariant.HEAVY),
            WeekVariant.LIGHT to formatWeekVariantLabel(WeekVariant.LIGHT),
        )
        filterOptions.forEach { (variant, label) ->
            val isSelected = weekVariantFilter == variant
            val tag = when (variant) {
                null -> "dynamics-filter-all"
                WeekVariant.REGULAR -> "dynamics-filter-regular"
                WeekVariant.HEAVY -> "dynamics-filter-heavy"
                WeekVariant.LIGHT -> "dynamics-filter-light"
            }
            Surface(
                modifier = Modifier
                    .testTag(tag)
                    .clip(CircleShape)
                    .clickable { onSelectWeekVariantFilter(variant) }
                    .semantics { selected = isSelected },
                shape = CircleShape,
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            ) {
                Text(
                    text = label,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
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
internal fun DynamicsComparisonSelector(
    baseline: DynamicsComparisonBaseline,
    onSelectPreviousWeek: () -> Unit,
    onSelectFourWeekAverage: () -> Unit,
    onOpenManualWeekPicker: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val isPrevious = baseline is DynamicsComparisonBaseline.PreviousWeek
        val isFourWeek = baseline is DynamicsComparisonBaseline.FourWeekAverage
        val isManual = baseline is DynamicsComparisonBaseline.ManualWeek
        val manualLabel = if (baseline is DynamicsComparisonBaseline.ManualWeek) {
            "Неделя: ${formatWeeklyRangeLabel(baseline.weekStart)}"
        } else {
            "Выбрать неделю"
        }

        DynamicsBaselineChip(
            label = "Прошлая нед.",
            selected = isPrevious,
            tag = "dynamics-baseline-previous",
            onClick = onSelectPreviousWeek,
        )
        DynamicsBaselineChip(
            label = "Среднее 4 нед.",
            selected = isFourWeek,
            tag = "dynamics-baseline-four-week",
            onClick = onSelectFourWeekAverage,
        )
        DynamicsBaselineChip(
            label = manualLabel,
            selected = isManual,
            tag = "dynamics-baseline-manual",
            onClick = onOpenManualWeekPicker,
        )
    }
}

@Composable
private fun DynamicsBaselineChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .testTag(tag)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { this.selected = selected },
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surface
        },
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun DynamicsPeriodSelector(
    selectedPeriod: DynamicsPeriod,
    isViewingCurrentPeriod: Boolean,
    onSelectPeriod: (DynamicsPeriod) -> Unit,
    onOpenDatePicker: () -> Unit,
    onReturnToToday: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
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
                        softWrap = false,
                    )
                }
            }
        }
        if (!isViewingCurrentPeriod) {
            Surface(
                modifier = Modifier
                    .testTag("dynamics-today-button")
                    .clip(CircleShape)
                    .clickable(onClick = onReturnToToday),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = "Сегодня",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Surface(
            modifier = Modifier
                .testTag("dynamics-date-picker-button")
                .clip(CircleShape)
                .clickable(onClick = onOpenDatePicker),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
        ) {
            Text(
                text = "Дата",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun DynamicsChartCard(
    series: WorkoutDynamicsSeries,
    selectedPoint: DynamicsWeekPoint,
    showAverageLine: Boolean,
    onSelectWeek: (LocalDate) -> Unit,
    onShiftWindow: (Long) -> Unit,
) {
    val weeks = series.weeks
    val chartType = series.selectedMetric.chartType
    val primaryColor = MaterialTheme.colorScheme.primary
    val unselectedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val zeroBarColor = MaterialTheme.colorScheme.surfaceVariant
    val gridColor = FittyTheme.colors.surfaceHairline
    val incompleteBorderColor = FittyTheme.colors.amber
    val averageLineColor = FittyTheme.colors.amber
    val programSwitchColor = FittyTheme.colors.loadEase
    val mixedVariantsColor = FittyTheme.colors.loadHeavy
    val firstWeekMarkerColor = FittyTheme.colors.textDim
    val surfaceColor = MaterialTheme.colorScheme.surface
    val latestOnShiftWindow by rememberUpdatedState(onShiftWindow)
    val latestOnSelectWeek by rememberUpdatedState(onSelectWeek)

    val hasAnyProgramSwitch = weeks.any { it.hasProgramSwitch }
    val hasAnyMixedVariants = weeks.any { it.hasMixedWeekVariants }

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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showAverageLine && series.visiblePeriodAverage != null) {
                        Text(
                            text = "Ср: ${formatDynamicsMetricValue(series.selectedMetric, series.visiblePeriodAverage)}",
                            modifier = Modifier.testTag("dynamics-average-line-value"),
                            style = MaterialTheme.typography.labelSmall,
                            color = averageLineColor,
                        )
                    }
                    Text(
                        text = if (chartType == DynamicsChartType.LINE) "Линия" else "Столбцы",
                        modifier = Modifier.testTag("dynamics-chart-type-label"),
                        style = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.textDim,
                    )
                }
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
                            latestOnSelectWeek(weeks[index].weekStart)
                        }
                    }
                    .pointerInput(Unit) {
                        var dragAccum = 0f
                        val thresholdPx = 48.dp.toPx()
                        detectHorizontalDragGestures(
                            onDragEnd = { dragAccum = 0f },
                            onDragCancel = { dragAccum = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragAccum += dragAmount
                                if (dragAccum >= thresholdPx) {
                                    latestOnShiftWindow(-1L)
                                    dragAccum = 0f
                                } else if (dragAccum <= -thresholdPx) {
                                    latestOnShiftWindow(1L)
                                    dragAccum = 0f
                                }
                            },
                        )
                    },
            ) {
                if (weeks.isEmpty()) return@Canvas
                val topPad = 14.dp.toPx()
                val bottomPad = 12.dp.toPx()
                val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val maxSeriesVal = weeks.mapNotNull { it.value }.maxOrNull() ?: 0.0
                val maxWithAvg = if (showAverageLine && series.visiblePeriodAverage != null) {
                    maxOf(maxSeriesVal, series.visiblePeriodAverage)
                } else {
                    maxSeriesVal
                }
                val maxVal = maxWithAvg.takeIf { it > 0.0 } ?: 1.0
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

                // First history week vertical dashed marker + program switch / mixed variant dots
                weeks.forEachIndexed { index, point ->
                    val centerX = slotWidth * index + slotWidth * 0.5f
                    if (point.isFirstHistoryWeek) {
                        drawLine(
                            color = firstWeekMarkerColor.copy(alpha = 0.55f),
                            start = Offset(centerX, topPad),
                            end = Offset(centerX, topPad + plotHeight),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        )
                    }
                    if (point.hasProgramSwitch) {
                        drawCircle(
                            color = programSwitchColor,
                            radius = 3.dp.toPx(),
                            center = Offset(centerX, 5.dp.toPx()),
                        )
                    }
                    if (point.hasMixedWeekVariants) {
                        drawCircle(
                            color = mixedVariantsColor,
                            radius = 2.5.dp.toPx(),
                            center = Offset(
                                centerX + if (point.hasProgramSwitch) 7.dp.toPx() else 0f,
                                5.dp.toPx(),
                            ),
                        )
                    }
                }

                when (chartType) {
                    DynamicsChartType.PAIRED_BAR -> Unit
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
                // Optional visible-period average horizontal dashed line
                if (showAverageLine && series.visiblePeriodAverage != null) {
                    val avgFraction = (series.visiblePeriodAverage / maxVal).toFloat().coerceIn(0f, 1f)
                    val avgY = topPad + plotHeight * (1f - avgFraction)
                    drawLine(
                        color = averageLineColor,
                        start = Offset(0f, avgY),
                        end = Offset(size.width, avgY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
                    )
                }
            }

            if (hasAnyProgramSwitch || hasAnyMixedVariants) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dynamics-chart-context-legend"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasAnyProgramSwitch) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(programSwitchColor),
                            )
                            Text(
                                text = "Смена программы",
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                    }
                    if (hasAnyMixedVariants) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(mixedVariantsColor),
                            )
                            Text(
                                text = "Разные типы недель",
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.textDim,
                            )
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
    tonnageMode: TonnageDisplayMode,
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

            if (selectedMetric == DynamicsWorkoutMetric.EXTERNAL_TONNAGE) {
                val tonnage = selectedPoint.tonnage
                if (tonnage != null && tonnage.current.estimated.totalApplicableSets > 0) {
                    DynamicsTonnageDetails(tonnage, tonnageMode)
                } else {
                    Text("Нет данных по тоннажу", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                DynamicsMetricReadout(
                    pairs = formatDynamicsMetricPairs(selectedMetric, selectedPoint.value),
                    modifier = Modifier.testTag("dynamics-selected-value"),
                    valueStyle = FittyTheme.typography.metric,
                    unitStyle = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = comparison.formattedDelta,
                        modifier = Modifier.testTag("dynamics-selected-delta"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = FittyTheme.colors.textDim,
                    )
                    when (val baseline = series.comparisonBaseline) {
                        DynamicsComparisonBaseline.PreviousWeek -> {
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

                        DynamicsComparisonBaseline.FourWeekAverage -> {
                            val sampleSize = comparison.baselineSampleSize
                            if (sampleSize != null) {
                                val label = buildString {
                                    append(formatFourWeekAverageLabel(sampleSize))
                                    if (comparison.isSameDaysToDate) {
                                        append(" (${formatSameDaysRangeLabel(series.today)})")
                                    }
                                }
                                Text(
                                    text = label,
                                    modifier = Modifier.testTag("dynamics-baseline-label"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FittyTheme.colors.textDim,
                                )
                            }
                        }

                        is DynamicsComparisonBaseline.ManualWeek -> {
                            val label = buildString {
                                append("База: ${formatWeeklyRangeLabel(baseline.weekStart)}")
                                if (comparison.isSameDaysToDate) {
                                    append(" (${formatSameDaysRangeLabel(series.today)})")
                                }
                            }
                            Text(
                                text = label,
                                modifier = Modifier.testTag("dynamics-baseline-label"),
                                style = MaterialTheme.typography.bodySmall,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                    }
                }

            }

            if (selectedPoint.programNames.isNotEmpty() || selectedPoint.weekVariants.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (selectedPoint.programNames.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = selectedPoint.programNames.joinToString(" · "),
                                modifier = Modifier.testTag("dynamics-program-context"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (selectedPoint.hasProgramSwitch) {
                                Surface(
                                    modifier = Modifier.testTag("dynamics-badge-program-switch"),
                                    shape = CircleShape,
                                    color = FittyTheme.colors.loadEase.copy(alpha = 0.18f),
                                ) {
                                    Text(
                                        text = "Смена программы",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FittyTheme.colors.loadEase,
                                    )
                                }
                            }
                        }
                    }
                    if (selectedPoint.weekVariants.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = selectedPoint.weekVariants.joinToString(" · ", transform = ::formatWeekVariantLabel),
                                modifier = Modifier.testTag("dynamics-week-variants-context"),
                                style = MaterialTheme.typography.bodySmall,
                                color = FittyTheme.colors.textDim,
                            )
                            if (selectedPoint.hasMixedWeekVariants) {
                                Surface(
                                    modifier = Modifier.testTag("dynamics-badge-mixed-variants"),
                                    shape = CircleShape,
                                    color = FittyTheme.colors.loadHeavy.copy(alpha = 0.18f),
                                ) {
                                    Text(
                                        text = "Разные типы недель",
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FittyTheme.colors.loadHeavy,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val contextBadges = buildList {
                if (selectedPoint.programNames.isNotEmpty()) {
                    add(selectedPoint.programNames.joinToString(" → "))
                }
                if (selectedPoint.hasProgramSwitch) {
                    add("Смена программы")
                }
                if (selectedPoint.hasMixedWeekVariants) {
                    add("Смешанные типы недель")
                } else if (selectedPoint.weekVariants.size == 1) {
                    add(formatWeekVariantLabel(selectedPoint.weekVariants.first()))
                }
                if (selectedPoint.hasLightenedSession) {
                    add("Облегчённая")
                }
            }
            if (contextBadges.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.testTag("dynamics-muscle-week-context"),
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
                    DynamicsMetricReadout(
                        pairs = formatDynamicsMetricPairs(metric, value),
                        valueStyle = FittyTheme.typography.metric,
                        unitStyle = MaterialTheme.typography.labelMedium,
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
    weekStart: LocalDate,
    workouts: List<WeeklyWorkoutEntry>,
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
                text = "Тренировки: ${formatWeeklyRangeLabel(weekStart)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (workouts.isEmpty()) {
                Text(
                    text = "На этой неделе тренировок не было",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FittyTheme.colors.textDim,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                workouts.forEach { workout ->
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
        color = MaterialTheme.colorScheme.surface,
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

@Composable
private fun DynamicsManualWeekPickerSheet(
    availableWeeks: List<LocalDate>,
    selectedBaselineWeek: LocalDate?,
    onDismiss: () -> Unit,
    onSelectWeek: (LocalDate) -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .consumeSheetVerticalNestedScroll()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("dynamics-manual-week-sheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Выберите неделю для сравнения",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            availableWeeks.forEach { weekStart ->
                val isSelected = weekStart == selectedBaselineWeek
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelectWeek(weekStart) }
                        .testTag("dynamics-manual-week-$weekStart"),
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                ) {
                    Text(
                        text = formatWeeklyRangeLabel(weekStart),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DynamicsMuscleSelectorRow(
    muscleLabel: String,
    pairedBars: Boolean,
    onOpenMusclePicker: () -> Unit,
    onTogglePairedBars: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .testTag("dynamics-muscle-picker-button")
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onOpenMusclePicker),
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
                    text = muscleLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                    FittyGlyph(FittyIcon.ChevronDown, size = 18.dp)
                }
            }
        }
        Surface(
            modifier = Modifier
                .testTag("dynamics-paired-bars-toggle")
                .clip(CircleShape)
                .clickable(onClick = onTogglePairedBars)
                .semantics { selected = pairedBars },
            shape = CircleShape,
            color = if (pairedBars) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ) {
            Text(
                text = "Парные",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (pairedBars) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DynamicsMusclePickerSheet(
    selectedMuscleId: MuscleId,
    onDismiss: () -> Unit,
    onSelectMuscle: (MuscleId) -> Unit,
) {
    val orderedNodes = remember {
        val regions = MuscleCatalog.allNodes.filter { it.kind == MuscleNodeKind.REGION }
        val others = MuscleCatalog.allNodes.filter { it.kind != MuscleNodeKind.REGION }
        regions + others
    }
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .consumeSheetVerticalNestedScroll()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("dynamics-muscle-picker-sheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Выберите группу мышц",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            orderedNodes.forEach { node ->
                val isSelected = node.id == selectedMuscleId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelectMuscle(node.id) }
                        .testTag("dynamics-muscle-option-${node.id.name.lowercase()}"),
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                ) {
                    Text(
                        text = node.label,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DynamicsMuscleChartCard(
    series: MuscleDynamicsSeries,
    selectedPoint: DynamicsMuscleWeekPoint,
    pairedBars: Boolean,
    showAverageLine: Boolean,
    onSelectWeek: (LocalDate) -> Unit,
    onShiftWindow: (Long) -> Unit,
) {
    val weeks = series.weeks
    val chartType = if (pairedBars) DynamicsChartType.PAIRED_BAR else series.selectedMetric.chartType
    val primaryColor = MaterialTheme.colorScheme.primary
    val unselectedPrimaryColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val assistingColor = FittyTheme.colors.loadLight
    val unselectedAssistingColor = FittyTheme.colors.loadLight.copy(alpha = 0.38f)
    val zeroBarColor = MaterialTheme.colorScheme.surfaceVariant
    val gridColor = FittyTheme.colors.surfaceHairline
    val incompleteBorderColor = FittyTheme.colors.amber
    val averageLineColor = FittyTheme.colors.amber
    val programSwitchColor = FittyTheme.colors.loadEase
    val mixedVariantsColor = FittyTheme.colors.loadHeavy
    val firstWeekMarkerColor = FittyTheme.colors.textDim
    val surfaceColor = MaterialTheme.colorScheme.surface
    val latestOnShiftWindow by rememberUpdatedState(onShiftWindow)
    val latestOnSelectWeek by rememberUpdatedState(onSelectWeek)

    val hasAnyProgramSwitch = weeks.any { it.hasProgramSwitch }
    val hasAnyMixedVariants = weeks.any { it.hasMixedWeekVariants }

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
                    text = if (pairedBars) "Прямые и вспомогательные" else series.selectedMetric.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!pairedBars && showAverageLine && series.visiblePeriodAverage != null) {
                        Text(
                            text = "Ср: ${formatMuscleDynamicsMetricValue(series.selectedMetric, series.visiblePeriodAverage)}",
                            modifier = Modifier.testTag("dynamics-average-line-value"),
                            style = MaterialTheme.typography.labelSmall,
                            color = averageLineColor,
                        )
                    }
                    Text(
                        text = when (chartType) {
                            DynamicsChartType.PAIRED_BAR -> "Парные столбцы"
                            DynamicsChartType.LINE -> "Линия"
                            DynamicsChartType.BAR -> "Столбцы"
                        },
                        modifier = Modifier.testTag("dynamics-chart-type-label"),
                        style = MaterialTheme.typography.labelSmall,
                        color = FittyTheme.colors.textDim,
                    )
                }
            }

            if (pairedBars) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dynamics-paired-bars-legend"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(primaryColor),
                        )
                        Text(
                            text = "Прямые",
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(assistingColor),
                        )
                        Text(
                            text = "Вспомогательные",
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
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
                            latestOnSelectWeek(weeks[index].weekStart)
                        }
                    }
                    .pointerInput(Unit) {
                        var dragAccum = 0f
                        val thresholdPx = 48.dp.toPx()
                        detectHorizontalDragGestures(
                            onDragEnd = { dragAccum = 0f },
                            onDragCancel = { dragAccum = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                dragAccum += dragAmount
                                if (dragAccum >= thresholdPx) {
                                    latestOnShiftWindow(-1L)
                                    dragAccum = 0f
                                } else if (dragAccum <= -thresholdPx) {
                                    latestOnShiftWindow(1L)
                                    dragAccum = 0f
                                }
                            },
                        )
                    },
            ) {
                if (weeks.isEmpty()) return@Canvas
                val topPad = 14.dp.toPx()
                val bottomPad = 12.dp.toPx()
                val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val maxSeriesVal = if (pairedBars) {
                    weeks.maxOfOrNull { maxOf(it.metrics.primarySets, it.metrics.assistingSets).toDouble() } ?: 0.0
                } else {
                    weeks.mapNotNull { it.value }.maxOrNull() ?: 0.0
                }
                val maxWithAvg = if (!pairedBars && showAverageLine && series.visiblePeriodAverage != null) {
                    maxOf(maxSeriesVal, series.visiblePeriodAverage)
                } else {
                    maxSeriesVal
                }
                val maxVal = maxWithAvg.takeIf { it > 0.0 } ?: 1.0
                val count = weeks.size
                val slotWidth = size.width / count.toFloat()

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

                weeks.forEachIndexed { index, point ->
                    val centerX = slotWidth * index + slotWidth * 0.5f
                    if (point.isFirstHistoryWeek) {
                        drawLine(
                            color = firstWeekMarkerColor.copy(alpha = 0.55f),
                            start = Offset(centerX, topPad),
                            end = Offset(centerX, topPad + plotHeight),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        )
                    }
                    if (point.hasProgramSwitch) {
                        drawCircle(
                            color = programSwitchColor,
                            radius = 3.dp.toPx(),
                            center = Offset(centerX, 5.dp.toPx()),
                        )
                    }
                    if (point.hasMixedWeekVariants) {
                        drawCircle(
                            color = mixedVariantsColor,
                            radius = 2.5.dp.toPx(),
                            center = Offset(
                                centerX + if (point.hasProgramSwitch) 7.dp.toPx() else 0f,
                                5.dp.toPx(),
                            ),
                        )
                    }
                }

                when (chartType) {
                    DynamicsChartType.PAIRED_BAR -> {
                        val gap = 2.dp.toPx()
                        val pairTotalWidth = (slotWidth * 0.72f).coerceIn(6.dp.toPx(), 32.dp.toPx())
                        val barWidth = ((pairTotalWidth - gap) * 0.5f).coerceAtLeast(2.dp.toPx())
                        val corner = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                        weeks.forEachIndexed { index, point ->
                            val isSelected = point.weekStart == selectedPoint.weekStart
                            val groupLeft = slotWidth * index + (slotWidth - (barWidth * 2f + gap)) * 0.5f

                            val primaryVal = point.metrics.primarySets.toDouble().coerceAtLeast(0.0)
                            val primaryHeight = if (primaryVal > 0.0) {
                                (plotHeight * (primaryVal / maxVal).toFloat().coerceIn(0f, 1f)).coerceAtLeast(4.dp.toPx())
                            } else {
                                2.dp.toPx()
                            }
                            drawRoundRect(
                                color = when {
                                    primaryVal <= 0.0 && isSelected -> primaryColor.copy(alpha = 0.6f)
                                    primaryVal <= 0.0 -> zeroBarColor
                                    isSelected -> primaryColor
                                    else -> unselectedPrimaryColor
                                },
                                topLeft = Offset(groupLeft, topPad + plotHeight - primaryHeight),
                                size = Size(barWidth, primaryHeight),
                                cornerRadius = corner,
                            )

                            val assistingVal = point.metrics.assistingSets.toDouble().coerceAtLeast(0.0)
                            val assistingHeight = if (assistingVal > 0.0) {
                                (plotHeight * (assistingVal / maxVal).toFloat().coerceIn(0f, 1f)).coerceAtLeast(4.dp.toPx())
                            } else {
                                2.dp.toPx()
                            }
                            drawRoundRect(
                                color = when {
                                    assistingVal <= 0.0 && isSelected -> assistingColor.copy(alpha = 0.6f)
                                    assistingVal <= 0.0 -> zeroBarColor
                                    isSelected -> assistingColor
                                    else -> unselectedAssistingColor
                                },
                                topLeft = Offset(groupLeft + barWidth + gap, topPad + plotHeight - assistingHeight),
                                size = Size(barWidth, assistingHeight),
                                cornerRadius = corner,
                            )
                        }
                    }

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
                                else -> unselectedPrimaryColor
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

                if (!pairedBars && showAverageLine && series.visiblePeriodAverage != null) {
                    val avgFraction = (series.visiblePeriodAverage / maxVal).toFloat().coerceIn(0f, 1f)
                    val avgY = topPad + plotHeight * (1f - avgFraction)
                    drawLine(
                        color = averageLineColor,
                        start = Offset(0f, avgY),
                        end = Offset(size.width, avgY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f)),
                    )
                }
            }

            if (hasAnyProgramSwitch || hasAnyMixedVariants) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dynamics-chart-context-legend"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (hasAnyProgramSwitch) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(programSwitchColor),
                            )
                            Text(
                                text = "Смена программы",
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                    }
                    if (hasAnyMixedVariants) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(mixedVariantsColor),
                            )
                            Text(
                                text = "Разные типы недель",
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.textDim,
                            )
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
private fun DynamicsMetricReadout(
    pairs: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = FittyTheme.typography.metric,
    unitStyle: TextStyle = MaterialTheme.typography.titleSmall,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    if (pairs.size == 1) {
        FittyMetricText(
            value = pairs[0].first,
            unit = pairs[0].second.takeIf(String::isNotEmpty),
            modifier = modifier,
            valueStyle = valueStyle,
            unitStyle = unitStyle,
            color = color,
        )
    } else {
        FittyMetricText(
            metrics = pairs,
            modifier = modifier,
            valueStyle = valueStyle,
            unitStyle = unitStyle,
            color = color,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DynamicsMuscleWeekDetailCard(
    series: MuscleDynamicsSeries,
    selectedPoint: DynamicsMuscleWeekPoint,
    pairedBars: Boolean,
    onOpenWeekWorkouts: () -> Unit,
) {
    val activeMetric = if (pairedBars) DynamicsMuscleMetric.PRIMARY_SETS else series.selectedMetric
    val comparison = series.comparisonFor(selectedPoint.weekStart, activeMetric)
    val assistingComparison = series.comparisonFor(selectedPoint.weekStart, DynamicsMuscleMetric.ASSISTING_SETS)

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

            if (pairedBars) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Прямые",
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                        )
                        FittyMetricText(
                            value = formatMuscleDynamicsMetricValue(
                                DynamicsMuscleMetric.PRIMARY_SETS,
                                selectedPoint.metrics.primarySets.toDouble(),
                            ),
                            modifier = Modifier.testTag("dynamics-selected-value"),
                            valueStyle = FittyTheme.typography.metric,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Вспомогательные",
                            style = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.textDim,
                        )
                        FittyMetricText(
                            value = formatMuscleDynamicsMetricValue(
                                DynamicsMuscleMetric.ASSISTING_SETS,
                                selectedPoint.metrics.assistingSets.toDouble(),
                            ),
                            modifier = Modifier.testTag("dynamics-selected-paired-assisting"),
                            valueStyle = FittyTheme.typography.metric,
                            color = FittyTheme.colors.loadLight,
                        )
                    }
                }
            } else {
                val (metricNum, metricUnit) = formatMuscleDynamicsMetricParts(
                    series.selectedMetric,
                    selectedPoint.value,
                )
                FittyMetricText(
                    value = metricNum,
                    unit = metricUnit,
                    modifier = Modifier.testTag("dynamics-selected-value"),
                    valueStyle = FittyTheme.typography.metric,
                    unitStyle = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (pairedBars) {
                        "Прямые: ${comparison.formattedDelta} · Вспом.: ${assistingComparison.formattedDelta}"
                    } else {
                        comparison.formattedDelta
                    },
                    modifier = Modifier.testTag("dynamics-selected-delta"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = FittyTheme.colors.textDim,
                )
                when (val baseline = series.comparisonBaseline) {
                    DynamicsComparisonBaseline.PreviousWeek -> {
                        if (comparison.isSameDaysToDate) {
                            Text(
                                text = "Сравнение за ${formatSameDaysRangeLabel(series.today)} прошлой недели",
                                style = MaterialTheme.typography.bodySmall,
                                color = FittyTheme.colors.textDim,
                            )
                            if (comparison.fullPreviousWeekValue != null) {
                                Text(
                                    text = "Полный итог прошлой недели: ${
                                        formatMuscleDynamicsMetricValue(activeMetric, comparison.fullPreviousWeekValue)
                                    }",
                                    modifier = Modifier.testTag("dynamics-full-prev-week"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    DynamicsComparisonBaseline.FourWeekAverage -> {
                        val sampleSize = comparison.baselineSampleSize
                        if (sampleSize != null) {
                            val label = buildString {
                                append(formatFourWeekAverageLabel(sampleSize))
                                if (comparison.isSameDaysToDate) {
                                    append(" (${formatSameDaysRangeLabel(series.today)})")
                                }
                            }
                            Text(
                                text = label,
                                modifier = Modifier.testTag("dynamics-baseline-label"),
                                style = MaterialTheme.typography.bodySmall,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                    }

                    is DynamicsComparisonBaseline.ManualWeek -> {
                        val label = buildString {
                            append("База: ${formatWeeklyRangeLabel(baseline.weekStart)}")
                            if (comparison.isSameDaysToDate) {
                                append(" (${formatSameDaysRangeLabel(series.today)})")
                            }
                        }
                        Text(
                            text = label,
                            modifier = Modifier.testTag("dynamics-baseline-label"),
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.textDim,
                        )
                    }
                }
            }

            val contextBadges = buildList {
                if (selectedPoint.programNames.isNotEmpty()) {
                    add(selectedPoint.programNames.joinToString(" → "))
                }
                if (selectedPoint.hasProgramSwitch) {
                    add("Смена программы")
                }
                if (selectedPoint.hasMixedWeekVariants) {
                    add("Смешанные типы недель")
                } else if (selectedPoint.weekVariants.size == 1) {
                    add(formatWeekVariantLabel(selectedPoint.weekVariants.first()))
                }
                if (selectedPoint.hasLightenedSession) {
                    add("Облегчённая")
                }
            }
            if (contextBadges.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.testTag("dynamics-muscle-week-context"),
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
private fun DynamicsOtherMuscleMetricsSection(
    selectedMetric: DynamicsMuscleMetric,
    pairedBars: Boolean,
    selectedPoint: DynamicsMuscleWeekPoint,
    onSelectMetric: (DynamicsMuscleMetric) -> Unit,
) {
    val metricsToShow = remember(selectedMetric, pairedBars) {
        if (pairedBars) {
            DynamicsMuscleMetric.entries
        } else {
            DynamicsMuscleMetric.entries.filter { it != selectedMetric }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dynamics-other-metrics"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            metricsToShow.forEachIndexed { index, metric ->
                val value = selectedPoint.metricValue(metric)
                val comparison = selectedPoint.comparisonByMetric[metric]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMetric(metric) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("dynamics-muscle-metric-${metric.name.lowercase()}"),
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
                        value = formatMuscleDynamicsMetricValue(metric, value),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (index < metricsToShow.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = FittyTheme.colors.surfaceHairline,
                    )
                }
            }
        }
    }
}
