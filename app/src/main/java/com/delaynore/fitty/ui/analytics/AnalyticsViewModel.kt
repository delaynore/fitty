package com.delaynore.fitty.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.DynamicsComparisonBaseline
import com.delaynore.fitty.domain.DynamicsExerciseMetric
import com.delaynore.fitty.domain.DynamicsExerciseMode
import com.delaynore.fitty.domain.DynamicsExerciseOption
import com.delaynore.fitty.domain.DynamicsExerciseWorkoutBaseline
import com.delaynore.fitty.domain.DynamicsMuscleMetric
import com.delaynore.fitty.domain.DynamicsPeriod
import com.delaynore.fitty.domain.DynamicsSlice
import com.delaynore.fitty.domain.DynamicsWorkoutMetric
import com.delaynore.fitty.domain.ExerciseDynamicsSeries
import com.delaynore.fitty.domain.MuscleDynamicsSeries
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapRatingSummary
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeeklyBalanceSummary
import com.delaynore.fitty.domain.WeeklyLoadSummary
import com.delaynore.fitty.domain.WorkoutDynamicsSeries
import com.delaynore.fitty.domain.calculateExerciseDynamicsSeries
import com.delaynore.fitty.domain.calculateMuscleDynamicsSeries
import com.delaynore.fitty.domain.calculateMuscleMapRating
import com.delaynore.fitty.domain.calculateWeeklyBalanceSummary
import com.delaynore.fitty.domain.calculateWeeklyLoadSummary
import com.delaynore.fitty.domain.calculateWorkoutDynamicsSeries
import com.delaynore.fitty.domain.calendarWeekStart
import com.delaynore.fitty.domain.listDynamicsExerciseOptions
import com.delaynore.fitty.domain.toZoneLoads
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId

internal enum class AnalyticsMode {
    WEEK,
    DYNAMICS,
}

internal data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val hasCompletedWorkouts: Boolean = false,
    val mode: AnalyticsMode = AnalyticsMode.WEEK,
    val selectedWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    val currentWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    val weeklySummary: WeeklyLoadSummary? = null,
    val weeklyBalance: WeeklyBalanceSummary? = null,
    val muscleMapZones: Map<MuscleMapZone, MuscleLoadLevel> = emptyMap(),
    val muscleMapRating: MuscleMapRatingSummary? = null,
    val dynamicsSlice: DynamicsSlice = DynamicsSlice.WORKOUTS,
    val dynamicsPeriod: DynamicsPeriod = DynamicsPeriod.DEFAULT,
    val dynamicsMetric: DynamicsWorkoutMetric = DynamicsWorkoutMetric.DEFAULT,
    val dynamicsMuscleId: MuscleId = MuscleId.CHEST,
    val dynamicsMuscleMetric: DynamicsMuscleMetric = DynamicsMuscleMetric.DEFAULT,
    val dynamicsMusclePairedBars: Boolean = false,
    val dynamicsSelectedWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    val dynamicsShowAverageLine: Boolean = false,
    val dynamicsSeries: WorkoutDynamicsSeries? = null,
    val dynamicsMuscleSeries: MuscleDynamicsSeries? = null,
    val dynamicsExerciseOptions: List<DynamicsExerciseOption> = emptyList(),
    val dynamicsExerciseSeries: ExerciseDynamicsSeries? = null,
    val dynamicsSelectedExerciseSessionId: Long? = null,
) {
    val canGoNextWeek: Boolean
        get() = selectedWeekStart.isBefore(currentWeekStart)
}

private data class DynamicsMuscleControlsState(
    val slice: DynamicsSlice,
    val muscleId: MuscleId,
    val muscleMetric: DynamicsMuscleMetric,
    val pairedBars: Boolean,
)

private data class DynamicsExerciseControlsState(
    val exerciseKey: String?,
    val snapshotSeriesKey: String?,
    val mode: DynamicsExerciseMode,
    val metric: DynamicsExerciseMetric?,
    val selectedSessionId: Long?,
    val workoutBaseline: DynamicsExerciseWorkoutBaseline,
)

private data class DynamicsControlsState(
    val period: DynamicsPeriod,
    val metric: DynamicsWorkoutMetric,
    val selectedWeekStart: LocalDate?,
    val windowEndWeekStart: LocalDate?,
    val comparisonBaseline: DynamicsComparisonBaseline,
    val weekVariantFilter: WeekVariant?,
    val showAverageLine: Boolean,
)

internal class AnalyticsViewModel(
    workouts: WorkoutsRepository,
    private val weekSelection: AnalyticsWeekSelection = AnalyticsWeekSelection(),
    private val today: () -> LocalDate = LocalDate::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    private val selectedMode = MutableStateFlow(AnalyticsMode.WEEK)
    private val selectedDynamicsSlice = MutableStateFlow(DynamicsSlice.WORKOUTS)
    private val selectedDynamicsPeriod = MutableStateFlow(DynamicsPeriod.DEFAULT)
    private val selectedDynamicsMetric = MutableStateFlow(DynamicsWorkoutMetric.DEFAULT)
    private val selectedDynamicsMuscleId = MutableStateFlow(MuscleId.CHEST)
    private val selectedDynamicsMuscleMetric = MutableStateFlow(DynamicsMuscleMetric.DEFAULT)
    private val selectedDynamicsMusclePairedBars = MutableStateFlow(false)
    private val selectedDynamicsWeekStart = MutableStateFlow<LocalDate?>(null)
    private val selectedDynamicsWindowEnd = MutableStateFlow<LocalDate?>(null)
    private val selectedDynamicsBaseline = MutableStateFlow<DynamicsComparisonBaseline>(
        DynamicsComparisonBaseline.PreviousWeek,
    )
    private val selectedDynamicsWeekVariant = MutableStateFlow<WeekVariant?>(null)
    private val showDynamicsAverageLine = MutableStateFlow(false)
    private val selectedDynamicsExerciseKey = MutableStateFlow<String?>(null)
    private val selectedDynamicsExerciseSnapshotSeriesKey = MutableStateFlow<String?>(null)
    private val selectedDynamicsExerciseMode = MutableStateFlow(DynamicsExerciseMode.BY_WORKOUT)
    private val selectedDynamicsExerciseMetric = MutableStateFlow<DynamicsExerciseMetric?>(null)
    private val selectedDynamicsExerciseSessionId = MutableStateFlow<Long?>(null)
    private val selectedDynamicsExerciseWorkoutBaseline =
        MutableStateFlow<DynamicsExerciseWorkoutBaseline>(
            DynamicsExerciseWorkoutBaseline.PreviousWorkout,
        )

    private val dynamicsExercisePrimaryFlow = combine(
        selectedDynamicsExerciseKey,
        selectedDynamicsExerciseSnapshotSeriesKey,
        selectedDynamicsExerciseMode,
        selectedDynamicsExerciseMetric,
    ) { key, snapshotSeriesKey, mode, metric ->
        DynamicsExerciseControlsState(
            exerciseKey = key,
            snapshotSeriesKey = snapshotSeriesKey,
            mode = mode,
            metric = metric,
            selectedSessionId = null,
            workoutBaseline = DynamicsExerciseWorkoutBaseline.PreviousWorkout,
        )
    }

    private val dynamicsExerciseFlow = combine(
        dynamicsExercisePrimaryFlow,
        selectedDynamicsExerciseSessionId,
        selectedDynamicsExerciseWorkoutBaseline,
    ) { primary, sessionId, workoutBaseline ->
        primary.copy(
            selectedSessionId = sessionId,
            workoutBaseline = workoutBaseline,
        )
    }

    private val dynamicsMuscleFlow = combine(
        selectedDynamicsSlice,
        selectedDynamicsMuscleId,
        selectedDynamicsMuscleMetric,
        selectedDynamicsMusclePairedBars,
    ) { slice, muscleId, muscleMetric, pairedBars ->
        DynamicsMuscleControlsState(
            slice = slice,
            muscleId = muscleId,
            muscleMetric = muscleMetric,
            pairedBars = pairedBars,
        )
    }

    private val dynamicsPrimaryFlow = combine(
        selectedDynamicsPeriod,
        selectedDynamicsMetric,
        selectedDynamicsWeekStart,
        selectedDynamicsWindowEnd,
    ) { period, metric, weekStart, windowEnd ->
        DynamicsControlsState(
            period = period,
            metric = metric,
            selectedWeekStart = weekStart,
            windowEndWeekStart = windowEnd,
            comparisonBaseline = DynamicsComparisonBaseline.PreviousWeek,
            weekVariantFilter = null,
            showAverageLine = false,
        )
    }

    private val dynamicsSelectionFlow = combine(
        dynamicsPrimaryFlow,
        selectedDynamicsBaseline,
        selectedDynamicsWeekVariant,
        showDynamicsAverageLine,
    ) { primary, baseline, weekVariant, showAverage ->
        primary.copy(
            comparisonBaseline = baseline,
            weekVariantFilter = weekVariant,
            showAverageLine = showAverage,
        )
    }

    private val dynamicsAllControlsFlow = combine(
        dynamicsSelectionFlow,
        dynamicsMuscleFlow,
        dynamicsExerciseFlow,
    ) { dynamics, muscle, exercise ->
        Triple(dynamics, muscle, exercise)
    }

    val uiState: StateFlow<AnalyticsUiState> = combine(
        workouts.completedWorkouts,
        selectedMode,
        weekSelection.selectedWeekStart,
        dynamicsAllControlsFlow,
    ) { completedWorkouts, mode, chosenWeekStart, (dynamics, muscleControls, exerciseControls) ->
        val currentDate = today()
        val currentZone = zoneId()
        val currentWeekStart = calendarWeekStart(currentDate)
        val effectiveWeekStart = resolveEffectiveWeekStart(chosenWeekStart, currentWeekStart)
        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = completedWorkouts,
            weekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
        )
        val hasCompleted = completedWorkouts.any { session ->
            session.exercises.any { exercise -> exercise.sets.any { it.result.isValid() } }
        }
        val muscleMapRating = calculateMuscleMapRating(
            completedWorkouts = completedWorkouts,
            weekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
        )
        val weeklyBalance = calculateWeeklyBalanceSummary(
            completedWorkouts = completedWorkouts,
            weekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
        )
        val effectiveWindowEnd = dynamics.windowEndWeekStart
            ?.let(::calendarWeekStart)
            ?.takeIf { !it.isAfter(currentWeekStart) }
            ?: currentWeekStart
        val dynamicsSeries = calculateWorkoutDynamicsSeries(
            completedWorkouts = completedWorkouts,
            period = dynamics.period,
            selectedMetric = dynamics.metric,
            today = currentDate,
            zoneId = currentZone,
            windowEndWeekStart = effectiveWindowEnd,
            comparisonBaseline = dynamics.comparisonBaseline,
            weekVariantFilter = dynamics.weekVariantFilter,
        )
        val dynamicsMuscleSeries = calculateMuscleDynamicsSeries(
            completedWorkouts = completedWorkouts,
            muscleId = muscleControls.muscleId,
            period = dynamics.period,
            selectedMetric = muscleControls.muscleMetric,
            today = currentDate,
            zoneId = currentZone,
            windowEndWeekStart = effectiveWindowEnd,
            comparisonBaseline = dynamics.comparisonBaseline,
            weekVariantFilter = dynamics.weekVariantFilter,
        )
        val dynamicsExerciseOptions = listDynamicsExerciseOptions(completedWorkouts)
        val effectiveExerciseKey = exerciseControls.exerciseKey
            ?.takeIf { candidate -> dynamicsExerciseOptions.any { it.key == candidate } }
            ?: dynamicsExerciseOptions.firstOrNull()?.key
        val dynamicsExerciseSeries = effectiveExerciseKey?.let { key ->
            calculateExerciseDynamicsSeries(
                completedWorkouts = completedWorkouts,
                exerciseKey = key,
                mode = exerciseControls.mode,
                period = dynamics.period,
                selectedMetric = exerciseControls.metric,
                selectedSnapshotSeriesKey = exerciseControls.snapshotSeriesKey,
                today = currentDate,
                zoneId = currentZone,
                windowEndWeekStart = effectiveWindowEnd,
                workoutBaseline = exerciseControls.workoutBaseline,
                weekBaseline = dynamics.comparisonBaseline,
                weekVariantFilter = dynamics.weekVariantFilter,
            )
        }
        val effectiveExerciseSessionId = exerciseControls.selectedSessionId
            ?.takeIf { candidate ->
                dynamicsExerciseSeries?.workoutPoints?.any { it.sessionId == candidate } == true
            }
            ?: dynamicsExerciseSeries?.workoutPoints?.lastOrNull()?.sessionId
        val effectiveDynamicsWeekStart = dynamics.selectedWeekStart
            ?.takeIf { candidate -> dynamicsSeries.weeks.any { it.weekStart == candidate } }
            ?: dynamicsSeries.weeks.lastOrNull()?.weekStart
            ?: currentWeekStart
        AnalyticsUiState(
            isLoading = false,
            hasCompletedWorkouts = hasCompleted,
            mode = mode,
            selectedWeekStart = effectiveWeekStart,
            currentWeekStart = currentWeekStart,
            weeklySummary = summary,
            weeklyBalance = weeklyBalance,
            muscleMapZones = muscleMapRating.toZoneLoads(),
            muscleMapRating = muscleMapRating,
            dynamicsSlice = muscleControls.slice,
            dynamicsPeriod = dynamics.period,
            dynamicsMetric = dynamics.metric,
            dynamicsMuscleId = muscleControls.muscleId,
            dynamicsMuscleMetric = muscleControls.muscleMetric,
            dynamicsMusclePairedBars = muscleControls.pairedBars,
            dynamicsSelectedWeekStart = effectiveDynamicsWeekStart,
            dynamicsShowAverageLine = dynamics.showAverageLine,
            dynamicsSeries = dynamicsSeries,
            dynamicsMuscleSeries = dynamicsMuscleSeries,
            dynamicsExerciseOptions = dynamicsExerciseOptions,
            dynamicsExerciseSeries = dynamicsExerciseSeries,
            dynamicsSelectedExerciseSessionId = effectiveExerciseSessionId,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AnalyticsUiState(
            selectedWeekStart = calendarWeekStart(today()),
            currentWeekStart = calendarWeekStart(today()),
            dynamicsSelectedWeekStart = calendarWeekStart(today()),
        ),
    )

    fun selectMode(mode: AnalyticsMode) {
        selectedMode.value = mode
    }

    fun selectDynamicsSlice(slice: DynamicsSlice) {
        selectedDynamicsSlice.value = slice
    }

    fun selectDynamicsMuscle(muscleId: MuscleId) {
        selectedDynamicsMuscleId.value = muscleId
    }

    fun selectDynamicsMuscleMetric(metric: DynamicsMuscleMetric) {
        selectedDynamicsMuscleMetric.value = metric
        selectedDynamicsMusclePairedBars.value = false
    }

    fun toggleDynamicsMusclePairedBars() {
        selectedDynamicsMusclePairedBars.value = !selectedDynamicsMusclePairedBars.value
    }

    fun selectDynamicsExercise(exerciseKey: String) {
        if (selectedDynamicsExerciseKey.value != exerciseKey) {
            selectedDynamicsExerciseKey.value = exerciseKey
            selectedDynamicsExerciseSnapshotSeriesKey.value = null
            selectedDynamicsExerciseMetric.value = null
            selectedDynamicsExerciseSessionId.value = null
            selectedDynamicsExerciseWorkoutBaseline.value =
                DynamicsExerciseWorkoutBaseline.PreviousWorkout
        }
    }

    fun selectDynamicsExerciseSnapshotSeries(seriesKey: String) {
        if (selectedDynamicsExerciseSnapshotSeriesKey.value != seriesKey) {
            selectedDynamicsExerciseSnapshotSeriesKey.value = seriesKey
            selectedDynamicsExerciseSessionId.value = null
            selectedDynamicsExerciseWorkoutBaseline.value =
                DynamicsExerciseWorkoutBaseline.PreviousWorkout
        }
    }

    fun selectDynamicsExerciseMode(mode: DynamicsExerciseMode) {
        selectedDynamicsExerciseMode.value = mode
    }

    fun selectDynamicsExerciseMetric(metric: DynamicsExerciseMetric) {
        selectedDynamicsExerciseMetric.value = metric
    }

    fun selectDynamicsExerciseWorkout(sessionId: Long) {
        selectedDynamicsExerciseSessionId.value = sessionId
    }

    fun selectDynamicsExerciseWorkoutBaseline(baseline: DynamicsExerciseWorkoutBaseline) {
        selectedDynamicsExerciseWorkoutBaseline.value = baseline
    }

    fun selectDynamicsPeriod(period: DynamicsPeriod) {
        selectedDynamicsPeriod.value = period
    }

    fun selectDynamicsMetric(metric: DynamicsWorkoutMetric) {
        selectedDynamicsMetric.value = metric
    }

    fun selectDynamicsWeek(weekStart: LocalDate) {
        selectedDynamicsWeekStart.value = calendarWeekStart(weekStart)
    }

    fun shiftDynamicsWindow(weeksDelta: Long) {
        if (weeksDelta == 0L) return
        val currentWeekStart = calendarWeekStart(today())
        val currentEnd = selectedDynamicsWindowEnd.value ?: currentWeekStart
        val firstHistory = uiState.value.dynamicsSeries?.firstHistoryWeekStart
        val candidate = currentEnd.plusWeeks(weeksDelta)
        val clamped = when {
            candidate.isAfter(currentWeekStart) -> currentWeekStart
            firstHistory != null && candidate.isBefore(firstHistory) -> firstHistory
            else -> candidate
        }
        selectedDynamicsWindowEnd.value = if (clamped == currentWeekStart) null else clamped
        selectedDynamicsWeekStart.value = clamped
    }

    fun jumpDynamicsToDate(date: LocalDate) {
        val currentWeekStart = calendarWeekStart(today())
        val targetWeek = calendarWeekStart(date).let {
            if (it.isAfter(currentWeekStart)) currentWeekStart else it
        }
        selectedDynamicsWindowEnd.value = if (targetWeek == currentWeekStart) null else targetWeek
        selectedDynamicsWeekStart.value = targetWeek
    }

    fun returnDynamicsToToday() {
        selectedDynamicsWindowEnd.value = null
        selectedDynamicsWeekStart.value = null
    }

    fun selectDynamicsComparisonBaseline(baseline: DynamicsComparisonBaseline) {
        selectedDynamicsBaseline.value = baseline
    }

    fun toggleDynamicsAverageLine() {
        showDynamicsAverageLine.value = !showDynamicsAverageLine.value
    }

    fun selectDynamicsWeekVariantFilter(variant: WeekVariant?) {
        selectedDynamicsWeekVariant.value = variant
    }

    fun selectPreviousWeek() {
        val current = currentEffectiveWeekStart()
        weekSelection.select(current.minusWeeks(1))
    }

    fun selectNextWeek() {
        val currentWeekStart = calendarWeekStart(today())
        val selected = currentEffectiveWeekStart()
        val next = selected.plusWeeks(1)
        if (next.isBefore(currentWeekStart)) {
            weekSelection.select(next)
        } else {
            weekSelection.resetToCurrent()
        }
    }

    fun returnToCurrentWeek() {
        weekSelection.resetToCurrent()
    }

    private fun currentEffectiveWeekStart(): LocalDate =
        resolveEffectiveWeekStart(
            chosenWeekStart = weekSelection.selectedWeekStart.value,
            currentWeekStart = calendarWeekStart(today()),
        )

    private fun resolveEffectiveWeekStart(
        chosenWeekStart: LocalDate?,
        currentWeekStart: LocalDate,
    ): LocalDate = chosenWeekStart
        ?.let(::calendarWeekStart)
        ?.takeIf { !it.isAfter(currentWeekStart) }
        ?: currentWeekStart
}
