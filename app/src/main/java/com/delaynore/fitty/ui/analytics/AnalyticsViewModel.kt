package com.delaynore.fitty.ui.analytics

import androidx.lifecycle.ViewModel
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.checkEntryWarnings
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.AchievementsTileSummary
import com.delaynore.fitty.domain.AnalyticsBodyMeasurementItem
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.DynamicsAutoComparisonBaseline
import com.delaynore.fitty.domain.MeasurementParseResult
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.buildAnalyticsBodyMeasurementItems
import com.delaynore.fitty.domain.isFutureMinute
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.domain.parseBodyMeasurementValue
import com.delaynore.fitty.ui.measurements.MeasurementFieldKey
import com.delaynore.fitty.domain.DynamicsComparisonBaseline
import com.delaynore.fitty.domain.DynamicsExerciseMetric
import com.delaynore.fitty.domain.DynamicsExerciseMode
import com.delaynore.fitty.domain.DynamicsExerciseOption
import com.delaynore.fitty.domain.DynamicsExerciseWorkoutBaseline
import com.delaynore.fitty.domain.DynamicsMuscleMetric
import com.delaynore.fitty.domain.DynamicsPeriod
import com.delaynore.fitty.domain.DynamicsPreferences
import com.delaynore.fitty.domain.DynamicsSlice
import com.delaynore.fitty.domain.DynamicsWorkoutMetric
import com.delaynore.fitty.domain.ExerciseDynamicsSeries
import com.delaynore.fitty.domain.MuscleDynamicsSeries
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapRatingSummary
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WeeklyBalanceSummary
import com.delaynore.fitty.domain.WeeklyFactAction
import com.delaynore.fitty.domain.WeeklyFactsSummary
import com.delaynore.fitty.domain.WeeklyLoadSummary
import com.delaynore.fitty.domain.WorkoutDynamicsSeries
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.buildAchievementsOverview
import com.delaynore.fitty.domain.calculateExerciseDynamicsSeries
import com.delaynore.fitty.domain.calculateMuscleDynamicsSeries
import com.delaynore.fitty.domain.calculateMuscleMapRating
import com.delaynore.fitty.domain.calculateWeeklyBalanceSummary
import com.delaynore.fitty.domain.calculateWeeklyFacts
import com.delaynore.fitty.domain.calculateWeeklyLoadSummary
import com.delaynore.fitty.domain.calculateWorkoutDynamicsSeries
import com.delaynore.fitty.domain.calendarWeekStart
import com.delaynore.fitty.domain.listDynamicsExerciseOptions
import com.delaynore.fitty.domain.toMuscleId
import com.delaynore.fitty.domain.toZoneLoads
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

internal enum class AnalyticsMode {
    WEEK,
    DYNAMICS,
}

internal sealed interface AnalyticsEvent {
    data class OpenDynamicsFact(val action: WeeklyFactAction) : AnalyticsEvent
}

internal data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val hasCompletedWorkouts: Boolean = false,
    val mode: AnalyticsMode = AnalyticsMode.WEEK,
    val selectedWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    val currentWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    val weeklySummary: WeeklyLoadSummary? = null,
    val tonnageMode: TonnageDisplayMode = TonnageDisplayMode.BOTH,
    val weeklyBalance: WeeklyBalanceSummary? = null,
    val weeklyFacts: WeeklyFactsSummary? = null,
    val muscleMapZones: Map<MuscleMapZone, MuscleLoadLevel> = emptyMap(),
    val muscleMapRating: MuscleMapRatingSummary? = null,
    val achievementsTile: AchievementsTileSummary = AchievementsTileSummary(),
    val dynamicsSlice: DynamicsSlice = DynamicsSlice.WORKOUTS,
    val dynamicsMusclePairedBars: Boolean = false,
    val dynamicsSelectedWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    val dynamicsShowAverageLine: Boolean = false,
    val dynamicsSeries: WorkoutDynamicsSeries? = null,
    val dynamicsMuscleSeries: MuscleDynamicsSeries? = null,
    val dynamicsExerciseOptions: List<DynamicsExerciseOption> = emptyList(),
    val dynamicsExerciseSeries: ExerciseDynamicsSeries? = null,
    val dynamicsSelectedExerciseSessionId: Long? = null,
    val bodyMeasurementItems: List<AnalyticsBodyMeasurementItem> = emptyList(),
    val quickMeasurementEntry: AnalyticsQuickMeasurementState? = null,
    val pendingEvent: AnalyticsEvent? = null,
) {
    val canGoNextWeek: Boolean
        get() = selectedWeekStart.isBefore(currentWeekStart)
}

private data class DynamicsMuscleControlsState(
    val slice: DynamicsSlice,
    val muscleId: MuscleId,
    val pairedBars: Boolean,
)

private data class DynamicsExerciseControlsState(
    val exerciseKey: String?,
    val snapshotSeriesKey: String?,
    val selectedSessionId: Long?,
    val workoutBaseline: DynamicsExerciseWorkoutBaseline,
)

private data class DynamicsSessionControlsState(
    val selectedWeekStart: LocalDate?,
    val windowEndWeekStart: LocalDate?,
    val manualComparisonWeek: LocalDate?,
    val weekVariantFilter: WeekVariant?,
)

private data class AnalyticsControls(
    val preferences: DynamicsPreferences,
    val tonnageMode: TonnageDisplayMode,
    val oneRmFormula: OneRmFormula,
    val session: DynamicsSessionControlsState,
    val muscle: DynamicsMuscleControlsState,
    val exercise: DynamicsExerciseControlsState,
)

private data class AnalyticsSelectionInputs(
    val chosenWeekStart: LocalDate?,
    val pendingDynamicsAction: WeeklyFactAction?,
)

internal class AnalyticsViewModel(
    workouts: WorkoutsRepository,
    private val preferencesStore: WorkoutPreferencesStore,
    private val weekSelection: AnalyticsWeekSelection = AnalyticsWeekSelection(),
    private val dynamicsHandoff: AnalyticsDynamicsHandoff = AnalyticsDynamicsHandoff(),
    private val oneRmFormula: Flow<OneRmFormula> = flowOf(OneRmFormula.DEFAULT),
    private val bodyMeasurements: BodyMeasurementsRepository? = null,
    private val today: () -> LocalDate = LocalDate::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val selectedMode = MutableStateFlow(AnalyticsMode.WEEK)
    private val selectedDynamicsSlice = MutableStateFlow(DynamicsSlice.WORKOUTS)
    private val selectedDynamicsMuscleId = MutableStateFlow(MuscleId.CHEST)
    private val selectedDynamicsMusclePairedBars = MutableStateFlow(false)
    private val selectedDynamicsWeekStart = MutableStateFlow<LocalDate?>(null)
    private val selectedDynamicsWindowEnd = MutableStateFlow<LocalDate?>(null)
    private val manualDynamicsComparisonWeek = MutableStateFlow<LocalDate?>(null)
    private val selectedDynamicsWeekVariant = MutableStateFlow<WeekVariant?>(null)
    private val selectedDynamicsExerciseKey = MutableStateFlow<String?>(null)
    private val selectedDynamicsExerciseSnapshotSeriesKey = MutableStateFlow<String?>(null)
    private val selectedDynamicsExerciseSessionId = MutableStateFlow<Long?>(null)
    private val selectedDynamicsExerciseWorkoutBaseline =
        MutableStateFlow<DynamicsExerciseWorkoutBaseline>(
            DynamicsExerciseWorkoutBaseline.PreviousWorkout,
        )
    private val quickMeasurementState = MutableStateFlow<AnalyticsQuickMeasurementState?>(null)
    private var latestActiveMetrics: List<BodyMetric> = emptyList()

    private val bodyMeasurementsItemsFlow: Flow<List<AnalyticsBodyMeasurementItem>> =
        if (bodyMeasurements == null) {
            flowOf(emptyList())
        } else {
            combine(bodyMeasurements.metrics, bodyMeasurements.entries) { metrics, entries ->
                latestActiveMetrics = metrics
                buildAnalyticsBodyMeasurementItems(metrics = metrics, entries = entries)
            }
        }

    private val bodyMeasurementsPanelFlow = combine(
        bodyMeasurementsItemsFlow,
        quickMeasurementState,
    ) { items, quickEntry ->
        items to quickEntry
    }

    private val dynamicsExerciseFlow = combine(
        selectedDynamicsExerciseKey,
        selectedDynamicsExerciseSnapshotSeriesKey,
        selectedDynamicsExerciseSessionId,
        selectedDynamicsExerciseWorkoutBaseline,
    ) { key, snapshotSeriesKey, sessionId, workoutBaseline ->
        DynamicsExerciseControlsState(
            exerciseKey = key,
            snapshotSeriesKey = snapshotSeriesKey,
            selectedSessionId = sessionId,
            workoutBaseline = workoutBaseline,
        )
    }

    private val dynamicsMuscleFlow = combine(
        selectedDynamicsSlice,
        selectedDynamicsMuscleId,
        selectedDynamicsMusclePairedBars,
    ) { slice, muscleId, pairedBars ->
        DynamicsMuscleControlsState(
            slice = slice,
            muscleId = muscleId,
            pairedBars = pairedBars,
        )
    }

    private val dynamicsSessionFlow = combine(
        selectedDynamicsWeekStart,
        selectedDynamicsWindowEnd,
        manualDynamicsComparisonWeek,
        selectedDynamicsWeekVariant,
    ) { weekStart, windowEnd, manualBaselineWeek, weekVariant ->
        DynamicsSessionControlsState(
            selectedWeekStart = weekStart,
            windowEndWeekStart = windowEnd,
            manualComparisonWeek = manualBaselineWeek,
            weekVariantFilter = weekVariant,
        )
    }

    private val analyticsControlsFlow = combine(
        preferencesStore.preferences,
        dynamicsSessionFlow,
        dynamicsMuscleFlow,
        dynamicsExerciseFlow,
    ) { workoutPreferences, session, muscle, exercise ->
        AnalyticsControls(
            preferences = workoutPreferences.dynamicsPreferences,
            tonnageMode = workoutPreferences.tonnageDisplayMode,
            oneRmFormula = workoutPreferences.oneRmFormula,
            session = session,
            muscle = muscle,
            exercise = exercise,
        )
    }

    private val selectionInputsFlow = combine(
        weekSelection.selectedWeekStart,
        dynamicsHandoff.pendingAction,
    ) { chosenWeekStart, pendingAction ->
        AnalyticsSelectionInputs(chosenWeekStart, pendingAction)
    }

    private val formulaAndMeasurementsFlow = combine(
        oneRmFormula,
        bodyMeasurements?.entries ?: flowOf(emptyList()),
        ::Pair,
    )

    private val coreAnalyticsFlow = combine(
        workouts.completedWorkouts,
        selectedMode,
        selectionInputsFlow,
        analyticsControlsFlow,
        formulaAndMeasurementsFlow,
    ) { completedWorkouts, mode, selectionInputs, controls, (formula, measurements) ->
        val chosenWeekStart = selectionInputs.chosenWeekStart
        val dynamicsPrefs = controls.preferences
        val session = controls.session
        val muscleControls = controls.muscle
        val exerciseControls = controls.exercise
        val comparisonBaseline = session.manualComparisonWeek
            ?.let(DynamicsComparisonBaseline::ManualWeek)
            ?: dynamicsPrefs.autoComparisonBaseline.toComparisonBaseline()
        val currentDate = today()
        val currentZone = zoneId()
        val currentWeekStart = calendarWeekStart(currentDate)
        val effectiveWeekStart = resolveEffectiveWeekStart(chosenWeekStart, currentWeekStart)
        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = completedWorkouts,
            weekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
            measurements = measurements,
        )
        val hasCompleted = completedWorkouts.any { sessionItem ->
            sessionItem.exercises.any { exercise -> exercise.sets.any { it.result.isValid() } }
        }
        val muscleMapRating = calculateMuscleMapRating(
            completedWorkouts = completedWorkouts,
            weekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
        )
        val achievementsTile = if (hasCompleted) {
            buildAchievementsOverview(
                completed = completedWorkouts,
                oneRmFormula = formula,
                selectedWeekStart = effectiveWeekStart,
                today = currentDate,
                zoneId = currentZone,
                measurements = measurements,
            ).tileSummary
        } else {
            AchievementsTileSummary()
        }
        val weeklyBalance = calculateWeeklyBalanceSummary(
            completedWorkouts = completedWorkouts,
            weekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
        )
        val weeklyFacts = calculateWeeklyFacts(
            completedWorkouts = completedWorkouts,
            weekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
        )
        val effectiveWindowEnd = session.windowEndWeekStart
            ?.let(::calendarWeekStart)
            ?.takeIf { !it.isAfter(currentWeekStart) }
            ?: currentWeekStart
        val dynamicsSeries = calculateWorkoutDynamicsSeries(
            completedWorkouts = completedWorkouts,
            period = dynamicsPrefs.period,
            selectedMetric = dynamicsPrefs.workoutMetric,
            measurements = measurements,
            today = currentDate,
            zoneId = currentZone,
            windowEndWeekStart = effectiveWindowEnd,
            comparisonBaseline = comparisonBaseline,
            weekVariantFilter = session.weekVariantFilter,
        )
        val dynamicsMuscleSeries = calculateMuscleDynamicsSeries(
            completedWorkouts = completedWorkouts,
            muscleId = muscleControls.muscleId,
            period = dynamicsPrefs.period,
            selectedMetric = dynamicsPrefs.muscleMetric,
            today = currentDate,
            zoneId = currentZone,
            windowEndWeekStart = effectiveWindowEnd,
            comparisonBaseline = comparisonBaseline,
            weekVariantFilter = session.weekVariantFilter,
        )
        val dynamicsExerciseOptions = listDynamicsExerciseOptions(completedWorkouts)
        val effectiveExerciseKey = exerciseControls.exerciseKey
            ?.takeIf { candidate -> dynamicsExerciseOptions.any { it.key == candidate } }
            ?: dynamicsExerciseOptions.firstOrNull()?.key
        val dynamicsExerciseSeries = effectiveExerciseKey?.let { key ->
            calculateExerciseDynamicsSeries(
                completedWorkouts = completedWorkouts,
                exerciseKey = key,
                mode = dynamicsPrefs.exerciseMode,
                period = dynamicsPrefs.period,
                savedMetricsByCategory = dynamicsPrefs.exerciseMetricsByCategory,
                selectedSnapshotSeriesKey = exerciseControls.snapshotSeriesKey,
                measurements = measurements,
                today = currentDate,
                zoneId = currentZone,
                windowEndWeekStart = effectiveWindowEnd,
                workoutBaseline = exerciseControls.workoutBaseline,
                weekBaseline = comparisonBaseline,
                weekVariantFilter = session.weekVariantFilter,
                oneRmFormula = controls.oneRmFormula,
            )
        }
        val effectiveExerciseSessionId = exerciseControls.selectedSessionId
            ?.takeIf { candidate ->
                dynamicsExerciseSeries?.workoutPoints?.any { it.sessionId == candidate } == true
            }
            ?: dynamicsExerciseSeries?.workoutPoints?.lastOrNull()?.sessionId
        val effectiveDynamicsWeekStart = session.selectedWeekStart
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
            tonnageMode = controls.tonnageMode,
            weeklyBalance = weeklyBalance,
            weeklyFacts = weeklyFacts,
            muscleMapZones = muscleMapRating.toZoneLoads(),
            muscleMapRating = muscleMapRating,
            achievementsTile = achievementsTile,
            dynamicsSlice = muscleControls.slice,
            dynamicsMusclePairedBars = muscleControls.pairedBars,
            dynamicsSelectedWeekStart = effectiveDynamicsWeekStart,
            dynamicsShowAverageLine = dynamicsPrefs.showAverageLine,
            dynamicsSeries = dynamicsSeries,
            dynamicsMuscleSeries = dynamicsMuscleSeries,
            dynamicsExerciseOptions = dynamicsExerciseOptions,
            dynamicsExerciseSeries = dynamicsExerciseSeries,
            dynamicsSelectedExerciseSessionId = effectiveExerciseSessionId,
            pendingEvent = selectionInputs.pendingDynamicsAction?.let(AnalyticsEvent::OpenDynamicsFact),
        )
    }

    val uiState: StateFlow<AnalyticsUiState> = combine(
        coreAnalyticsFlow,
        bodyMeasurementsPanelFlow,
    ) { core, (items, quickEntry) ->
        core.copy(
            bodyMeasurementItems = items,
            quickMeasurementEntry = quickEntry,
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

    fun currentTimeMillis(): Long = nowMillis()

    fun openQuickMeasurementEntry() {
        val repo = bodyMeasurements ?: return
        val items = uiState.value.bodyMeasurementItems
        val pinnedMetrics = latestActiveMetrics
            .filter { !it.isArchived && it.isPinned }
            .sortedWith(compareBy<BodyMetric> { it.pinnedOrder ?: Int.MAX_VALUE }.thenBy { it.defaultOrder })
        val entryMetrics = (pinnedMetrics.ifEmpty {
            latestActiveMetrics.filterNot { it.isArchived }
        }.ifEmpty {
            items.map { it.metric }.distinctBy { it.id }
        } + listOfNotNull(BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BODY_WEIGHT_ID))).distinctBy { it.id }
        val latestByKey = items
            .mapNotNull { item ->
                item.latestValue?.let { value ->
                    MeasurementFieldKey(item.metric.id, item.side) to value
                }
            }
            .toMap()
        quickMeasurementState.value = AnalyticsQuickMeasurementState(
            metrics = entryMetrics,
            latestByKey = latestByKey,
            useCurrentTimeOnSave = true,
            entryMinuteMillis = normalizeToMinuteMillis(nowMillis()),
        )
    }

    fun dismissQuickMeasurementEntry() {
        quickMeasurementState.value = null
    }

    fun updateQuickMeasurementDraft(metricId: String, side: MeasurementSide, raw: String) {
        val key = MeasurementFieldKey(metricId, side)
        quickMeasurementState.update { state ->
            state?.copy(
                draftValues = state.draftValues + (key to raw),
                fieldErrors = state.fieldErrors - key,
                warnings = emptyList(),
                hasConflicts = false,
            )
        }
    }

    fun updateQuickMeasurementUseCurrentTime(enabled: Boolean) {
        val minute = normalizeToMinuteMillis(nowMillis())
        quickMeasurementState.update { state ->
            state?.copy(
                useCurrentTimeOnSave = enabled,
                entryMinuteMillis = if (enabled) state.entryMinuteMillis else minute,
                timeError = null,
                warnings = emptyList(),
                hasConflicts = false,
            )
        }
    }

    fun updateQuickMeasurementMinute(timestampMillis: Long) {
        val normalized = normalizeToMinuteMillis(timestampMillis)
        val futureError = if (isFutureMinute(normalized, nowMillis())) {
            "Нельзя сохранить замер в будущем"
        } else {
            null
        }
        quickMeasurementState.update { state ->
            state?.copy(
                useCurrentTimeOnSave = false,
                entryMinuteMillis = normalized,
                timeError = futureError,
                warnings = emptyList(),
                hasConflicts = false,
            )
        }
    }

    fun submitQuickMeasurementEntry() {
        val repo = bodyMeasurements ?: return
        val state = quickMeasurementState.value ?: return
        if (state.isSaving) return
        val minute = if (state.useCurrentTimeOnSave && state.warnings.isEmpty() && !state.hasConflicts) {
            normalizeToMinuteMillis(nowMillis())
        } else {
            state.entryMinuteMillis
        }
        if (isFutureMinute(minute, nowMillis())) {
            quickMeasurementState.update { it?.copy(timeError = "Нельзя сохранить замер в будущем") }
            return
        }
        val metricsById = state.metrics.associateBy { it.id }
        val errors = mutableMapOf<MeasurementFieldKey, String>()
        val inputs = mutableListOf<BodyMeasurementInput>()
        for ((key, raw) in state.draftValues) {
            if (raw.isBlank()) continue
            val metric = metricsById[key.metricId] ?: continue
            when (val parsed = parseBodyMeasurementValue(raw, metric)) {
                is MeasurementParseResult.Valid -> inputs.add(
                    BodyMeasurementInput(metric.id, key.side, parsed.value),
                )
                is MeasurementParseResult.Invalid -> errors[key] = parsed.message
            }
        }
        if (errors.isNotEmpty()) {
            quickMeasurementState.update { it?.copy(fieldErrors = errors) }
            return
        }
        if (inputs.isEmpty()) {
            quickMeasurementState.value = null
            return
        }
        quickMeasurementState.update { it?.copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                if (state.warnings.isEmpty() && !state.hasConflicts) {
                    val warnings = repo.checkEntryWarnings(minute, inputs, state.metrics)
                    if (warnings.isNotEmpty()) {
                        quickMeasurementState.update {
                            it?.copy(isSaving = false, entryMinuteMillis = minute, warnings = warnings)
                        }
                        return@launch
                    }
                }
                when (repo.saveEntry(minute, inputs, replaceExisting = state.hasConflicts)) {
                    is SaveEntryResult.Saved -> quickMeasurementState.value = null
                    is SaveEntryResult.Conflict -> quickMeasurementState.update {
                        it?.copy(isSaving = false, entryMinuteMillis = minute, hasConflicts = true)
                    }
                }
            } catch (_: StorageException) {
                quickMeasurementState.update {
                    it?.copy(isSaving = false, saveError = "Не удалось сохранить замер")
                }
            }
        }
    }

    fun consumeEvent(event: AnalyticsEvent) {
        when (event) {
            is AnalyticsEvent.OpenDynamicsFact -> dynamicsHandoff.consume(event.action)
        }
    }

    /**
     * Opens the Dynamics view for a weekly fact. The week the fact was shown for stays selected,
     * so a fact from a past week lands on that week instead of the current one.
     */
    fun openDynamicsFromFact(action: WeeklyFactAction) {
        val contextWeek = uiState.value.selectedWeekStart
        when (action) {
            is WeeklyFactAction.OpenExercise -> {
                enterDynamics(DynamicsSlice.EXERCISES, contextWeek)
                selectDynamicsExercise(action.exerciseKey)
            }
            is WeeklyFactAction.OpenDynamicsWorkoutMetric -> {
                enterDynamics(DynamicsSlice.WORKOUTS, contextWeek)
                selectDynamicsMetric(action.metric)
                selectDynamicsPeriod(action.period)
            }
            is WeeklyFactAction.OpenDynamicsMuscle -> {
                enterDynamics(DynamicsSlice.MUSCLES, contextWeek)
                selectDynamicsMuscle(action.zone.toMuscleId())
                selectDynamicsMuscleMetric(DynamicsMuscleMetric.PRIMARY_SHARE)
                selectDynamicsPeriod(action.period)
            }
            is WeeklyFactAction.OpenWorkout,
            is WeeklyFactAction.OpenMuscleMap,
            -> Unit
        }
        // Switch to Dynamics last, so observers never see the mode before the target is applied.
        if (action !is WeeklyFactAction.OpenWorkout && action !is WeeklyFactAction.OpenMuscleMap) {
            selectedMode.value = AnalyticsMode.DYNAMICS
        }
    }

    private fun enterDynamics(slice: DynamicsSlice, contextWeek: LocalDate) {
        if (selectedMode.value != AnalyticsMode.DYNAMICS) resetDynamicsTransientState()
        jumpDynamicsToDate(contextWeek)
        selectDynamicsSlice(slice)
    }

    fun selectMode(mode: AnalyticsMode) {
        if (mode == AnalyticsMode.DYNAMICS && selectedMode.value != AnalyticsMode.DYNAMICS) {
            resetDynamicsTransientState()
        }
        selectedMode.value = mode
    }

    fun resetDynamicsTransientState() {
        selectedDynamicsWeekStart.value = null
        selectedDynamicsWindowEnd.value = null
        manualDynamicsComparisonWeek.value = null
        selectedDynamicsWeekVariant.value = null
        selectedDynamicsExerciseSessionId.value = null
        selectedDynamicsExerciseWorkoutBaseline.value =
            DynamicsExerciseWorkoutBaseline.PreviousWorkout
    }

    fun selectDynamicsSlice(slice: DynamicsSlice) {
        selectedDynamicsSlice.value = slice
    }

    fun selectDynamicsMuscle(muscleId: MuscleId) {
        selectedDynamicsMuscleId.value = muscleId
    }

    fun selectDynamicsMuscleMetric(metric: DynamicsMuscleMetric) {
        preferencesStore.update { prefs ->
            prefs.copy(
                dynamicsPreferences = prefs.dynamicsPreferences.copy(muscleMetric = metric),
            )
        }
        selectedDynamicsMusclePairedBars.value = false
    }

    fun toggleDynamicsMusclePairedBars() {
        selectedDynamicsMusclePairedBars.value = !selectedDynamicsMusclePairedBars.value
    }

    fun selectDynamicsExercise(exerciseKey: String) {
        if (selectedDynamicsExerciseKey.value != exerciseKey) {
            selectedDynamicsExerciseKey.value = exerciseKey
            selectedDynamicsExerciseSnapshotSeriesKey.value = null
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
        preferencesStore.update { prefs ->
            prefs.copy(
                dynamicsPreferences = prefs.dynamicsPreferences.copy(exerciseMode = mode),
            )
        }
    }

    fun selectDynamicsExerciseMetric(metric: DynamicsExerciseMetric) {
        val category = uiState.value.dynamicsExerciseSeries?.metricCategory ?: return
        preferencesStore.update { prefs ->
            prefs.copy(
                dynamicsPreferences = prefs.dynamicsPreferences.copy(
                    exerciseMetricsByCategory = prefs.dynamicsPreferences.exerciseMetricsByCategory + (category to metric),
                ),
            )
        }
    }

    fun selectDynamicsExerciseWorkout(sessionId: Long) {
        selectedDynamicsExerciseSessionId.value = sessionId
    }

    fun selectDynamicsExerciseWorkoutBaseline(baseline: DynamicsExerciseWorkoutBaseline) {
        selectedDynamicsExerciseWorkoutBaseline.value = baseline
    }

    fun selectDynamicsPeriod(period: DynamicsPeriod) {
        preferencesStore.update { prefs ->
            prefs.copy(
                dynamicsPreferences = prefs.dynamicsPreferences.copy(period = period),
            )
        }
    }

    fun selectDynamicsMetric(metric: DynamicsWorkoutMetric) {
        preferencesStore.update { prefs ->
            prefs.copy(
                dynamicsPreferences = prefs.dynamicsPreferences.copy(workoutMetric = metric),
            )
        }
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
        when (baseline) {
            DynamicsComparisonBaseline.PreviousWeek -> {
                manualDynamicsComparisonWeek.value = null
                preferencesStore.update { prefs ->
                    prefs.copy(
                        dynamicsPreferences = prefs.dynamicsPreferences.copy(
                            autoComparisonBaseline = DynamicsAutoComparisonBaseline.PREVIOUS_WEEK,
                        ),
                    )
                }
            }
            DynamicsComparisonBaseline.FourWeekAverage -> {
                manualDynamicsComparisonWeek.value = null
                preferencesStore.update { prefs ->
                    prefs.copy(
                        dynamicsPreferences = prefs.dynamicsPreferences.copy(
                            autoComparisonBaseline = DynamicsAutoComparisonBaseline.FOUR_WEEK_AVERAGE,
                        ),
                    )
                }
            }
            is DynamicsComparisonBaseline.ManualWeek -> {
                manualDynamicsComparisonWeek.value = calendarWeekStart(baseline.weekStart)
            }
        }
    }

    fun toggleDynamicsAverageLine() {
        preferencesStore.update { prefs ->
            prefs.copy(
                dynamicsPreferences = prefs.dynamicsPreferences.copy(
                    showAverageLine = !prefs.dynamicsPreferences.showAverageLine,
                ),
            )
        }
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
