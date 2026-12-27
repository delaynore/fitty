package com.delaynore.fitty.ui.workout

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.ui.launchPersistenceSave
import com.delaynore.fitty.domain.BodyMeasurementEntry
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.checkEntryWarnings
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.CalibrationTrialErrors
import com.delaynore.fitty.domain.CalibrationTrialParseResult
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.MeasurementParseResult
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.ResolvedBodyWeight
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.domain.parseBodyMeasurementValue
import com.delaynore.fitty.domain.resolveBodyWeightAtOrBefore
import com.delaynore.fitty.domain.LightenedSessionTarget
import com.delaynore.fitty.domain.LiveExerciseNotification
import com.delaynore.fitty.domain.LiveRestNotification
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.PreliminarySetPr
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.ProgressionPrompt
import com.delaynore.fitty.domain.RecordStatus
import com.delaynore.fitty.domain.RepMaxCalibrationResult
import com.delaynore.fitty.domain.SavedRestTimer
import com.delaynore.fitty.domain.SavedSessionState
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.SetTimerSignalScheduler
import com.delaynore.fitty.domain.StorageException
import com.delaynore.fitty.domain.VariantReferenceHint
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.WorkoutTimerStore
import com.delaynore.fitty.domain.WorkoutTimersSnapshot
import com.delaynore.fitty.domain.adjustSessionDurationTarget
import com.delaynore.fitty.domain.applyQuickAdjust
import com.delaynore.fitty.domain.calculateLightenedFirstSetSuggestion
import com.delaynore.fitty.domain.calculateLightenedSessionTarget
import com.delaynore.fitty.domain.calculatePreliminarySetPrs
import com.delaynore.fitty.domain.canCalibrateExercise
import com.delaynore.fitty.domain.isOneRmCalibrationAllowed
import com.delaynore.fitty.domain.convertDistanceDraft
import com.delaynore.fitty.domain.evaluateRepMaxCalibration
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.isExerciseEligibleForProgressionPrompt
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.parseCalibrationTrial
import com.delaynore.fitty.domain.parseSymmetricLoadDraft
import com.delaynore.fitty.domain.restoreSetTimer
import com.delaynore.fitty.domain.roundCalibrationWeightKg
import com.delaynore.fitty.domain.saved
import com.delaynore.fitty.domain.shouldDiscardAccidentalStop
import com.delaynore.fitty.domain.supportsPlatesOnlyMode
import com.delaynore.fitty.domain.toInput
import com.delaynore.fitty.ui.consumePendingEvent
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch

private const val UNDO_MILLIS = 5_000L
internal const val REST_DURATION_MILLIS = WorkoutPreferences.DEFAULT_REST_SECONDS * 1_000L
internal const val REST_GUARD_ARMED_MILLIS = 4_000L
internal const val CALIBRATION_SNACKBAR_DURATION_MS = 4_500L

internal data class RestGuardArmed(
    val exerciseId: Long,
    val position: Int,
    val armedAtMillis: Long,
    val expiresAtMillis: Long,
)

internal data class SymmetricLoadDraftParams(
    val baseKg: Double,
    val perSideKg: Double,
)

internal data class WeightCalculatorSheetState(
    val exerciseId: Long,
    val position: Int,
    val isSetEdit: Boolean = false,
    val baseText: String = "",
    val perSideText: String = "",
    val platesOnly: Boolean = false,
    val supportsPlatesOnly: Boolean = false,
    val catalogVariantId: String? = null,
)

internal data class WorkoutRowDrafts(
    val addedThrough: Int = 0,
    val inputs: Map<Int, SetInput> = emptyMap(),
    val resetVersions: Map<Int, Long> = emptyMap(),
    val calculatorParams: Map<Int, SymmetricLoadDraftParams> = emptyMap(),
)

internal data class WorkoutSetEdit(
    val exerciseId: Long,
    val exerciseName: String,
    val number: Int,
    val position: Int,
    val input: SetInput,
    val version: Long,
    val calculatorBaseKg: Double? = null,
    val calculatorPerSideKg: Double? = null,
)

internal data class RemovedWorkoutRow(
    val exerciseId: Long,
    val exerciseName: String,
    val position: Int,
    val number: Int,
    val set: LoggedSet?,
    val draft: SetInput?,
    val deadlineMillis: Long,
)

internal enum class CalibrationMode {
    FEEL,
    REP_MAX,
}

internal enum class CalibrationFeelFeedback {
    TOO_LIGHT,
    TOO_HEAVY,
}

internal data class WeightCalibrationSheetState(
    val exerciseId: Long,
    val weightRecordingMethod: WeightRecordingMethod? = null,
    val mode: CalibrationMode = CalibrationMode.FEEL,
    val feelWeight: String = "",
    val feelReps: String = "",
    val feelErrors: CalibrationTrialErrors? = null,
    val feelFeedback: CalibrationFeelFeedback? = null,
    val repMaxWeight: String = "",
    val repMaxReps: String = "",
    val formulaPickerOpen: Boolean = false,
    val draftResetVersion: Long = 0L,
)

internal data class CalibrationSnackbar(
    val key: Long,
    val exerciseId: Long,
    val message: String,
)

internal data class QuickBodyWeightSheetState(
    val weightText: String = "",
    val recordedAtMinuteMillis: Long,
    val error: String? = null,
    val warnings: List<String> = emptyList(),
    val hasConflicts: Boolean = false,
    val saving: Boolean = false,
    val draftResetVersion: Long = 0L,
)

internal data class WorkoutUiState(
    val sessionId: Long? = null,
    val session: WorkoutSession? = null,
    val sessionLoaded: Boolean = false,
    val pendingEvent: WorkoutEvent? = null,
    val exerciseIndex: Int = 0,
    val rowsByExercise: Map<Long, WorkoutRowDrafts> = emptyMap(),
    val pendingRemovals: List<RemovedWorkoutRow> = emptyList(),
    val savedPosition: Int? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val editingSet: WorkoutSetEdit? = null,
    val finishWarning: WorkoutFinishCheck.NeedsWarning? = null,
    val cancelConfirmOpen: Boolean = false,
    val restDeadlineMillis: Long? = null,
    val restTotalDurationMillis: Long = REST_DURATION_MILLIS,
    val restOwnerExerciseId: Long? = null,
    val restGuardArmed: RestGuardArmed? = null,
    val restDefaultSeconds: Int = WorkoutPreferences.DEFAULT_REST_SECONDS,
    val restAutoStart: Boolean = true,
    val oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    val loadPromptsEnabled: Boolean = true,
    val celebrateAchievementsEnabled: Boolean = true,
    val durationManualMode: Boolean = false,
    val preliminaryPrsByExercise: Map<Long, Map<Int, PreliminarySetPr>> = emptyMap(),
    val sessionDurationTargets: Map<Long, Int?> = emptyMap(),
    val distanceUnitsByExercise: Map<Long, DistanceUnit> = emptyMap(),
    val firstSetSuggestions: Map<Long, SetResult> = emptyMap(),
    val variantReferenceHints: Map<Long, VariantReferenceHint> = emptyMap(),
    val progressionPrompts: Map<Long, ProgressionPrompt> = emptyMap(),
    val dismissedProgressionPromptIds: Set<Long> = emptySet(),
    val calibratedSuggestions: Map<Long, SetResult.WeightAndReps> = emptyMap(),
    val exercisesWithNormalHistory: Set<Long> = emptySet(),
    val calibration: WeightCalibrationSheetState? = null,
    val calibrationSnackbar: CalibrationSnackbar? = null,
    val weightCalculator: WeightCalculatorSheetState? = null,
    val setTimer: SetTimer? = null,
    val resolvedBodyWeight: ResolvedBodyWeight? = null,
    val quickBodyWeightSheet: QuickBodyWeightSheetState? = null,
) {
    val activeLighteningMode: SessionLighteningMode?
        get() = session?.summary?.activeLighteningMode

    val isSessionLightened: Boolean
        get() = session?.summary?.isLightened == true

    val showLightenedLamp: Boolean
        get() = activeLighteningMode != null || isSessionLightened

    fun rows(exerciseId: Long) = rowsByExercise[exerciseId] ?: WorkoutRowDrafts()

    fun preliminaryPrFor(exerciseId: Long, position: Int): PreliminarySetPr? =
        preliminaryPrsByExercise[exerciseId]?.get(position)

    fun effectiveTarget(exercise: WorkoutExercise): LightenedSessionTarget =
        calculateLightenedSessionTarget(
            exercise = exercise,
            mode = activeLighteningMode,
            lastNormalSet = firstSetSuggestions[exercise.id],
        )

    fun effectivePlannedSets(exercise: WorkoutExercise): Int? = effectiveTarget(exercise).sets

    fun effectiveGoal(exercise: WorkoutExercise): ExerciseGoal? = effectiveTarget(exercise).goal

    fun effectiveDefaultRowCount(exercise: WorkoutExercise): Int = effectiveTarget(exercise).defaultRowCount

    fun canCalibrate(exercise: WorkoutExercise): Boolean =
        canCalibrateExercise(exercise, exercisesWithNormalHistory)

    fun activeProgressionPrompt(exercise: WorkoutExercise): ProgressionPrompt? {
        val summary = session?.summary ?: return null
        if (exercise.id in dismissedProgressionPromptIds) return null
        if (!isExerciseEligibleForProgressionPrompt(summary, exercise, loadPromptsEnabled)) return null
        return progressionPrompts[exercise.id]
    }

    fun distanceUnitFor(exercise: WorkoutExercise): DistanceUnit =
        distanceUnitsByExercise[exercise.id]
            ?: rows(exercise.id).inputs.values.firstOrNull { it.measure.isNotBlank() }?.distanceUnit
            ?: if ((effectiveGoal(exercise) as? ExerciseGoal.Distance)?.meters?.let { it >= 1_000.0 } == true) {
                DistanceUnit.KILOMETERS
            } else {
                DistanceUnit.METERS
            }

    fun sessionDurationTargetFor(exercise: WorkoutExercise): Int? =
        if (exercise.id in sessionDurationTargets) {
            sessionDurationTargets[exercise.id]
        } else {
            (effectiveGoal(exercise) as? ExerciseGoal.Duration)?.seconds
        }

    fun suggestionFor(exercise: WorkoutExercise, position: Int): SetInput? {
        val unit = distanceUnitFor(exercise)
        val previous = exercise.sets
            .filter { it.position < position }
            .maxByOrNull { it.position }
        if (previous != null) return previous.result.toInput(unit)
        val calibrated = calibratedSuggestions[exercise.id]?.takeIf { exercise.type == ExerciseType.WEIGHT_AND_REPS }
        if (calibrated != null) return calibrated.toInput(unit)
        return calculateLightenedFirstSetSuggestion(
            type = exercise.type,
            plannedGoal = exercise.goal,
            mode = activeLighteningMode,
            lastNormalSet = firstSetSuggestions[exercise.id],
        )?.toInput(unit)
    }

    fun manualDraftExercises(): List<WorkoutExercise> {
        val exercises = session?.exercises ?: return emptyList()
        return exercises.filter { exercise ->
            val loggedPositions = exercise.sets.mapTo(mutableSetOf()) { it.position }
            val drafts = rows(exercise.id).inputs
            drafts.any { (pos, input) ->
                pos !in loggedPositions &&
                    pos !in exercise.removedPositions &&
                    (input.weight.isNotBlank() || input.measure.isNotBlank())
            }
        }
    }

    fun hasManualDraft(): Boolean = manualDraftExercises().isNotEmpty()

    fun evaluateFinish(): WorkoutFinishCheck {
        val exercises = session?.exercises.orEmpty()
        val loggedSetCount = exercises.sumOf { it.sets.size }
        if (loggedSetCount == 0) return WorkoutFinishCheck.ZeroSets
        val completedExerciseCount = exercises.count { it.sets.isNotEmpty() }
        val runningTimerExerciseName = setTimer?.let { timer ->
            exercises.firstOrNull(timer::matches)?.name
        }
        val manualDraftNames = manualDraftExercises().map { it.name }
        return if (runningTimerExerciseName != null || manualDraftNames.isNotEmpty()) {
            WorkoutFinishCheck.NeedsWarning(
                loggedSetCount = loggedSetCount,
                completedExerciseCount = completedExerciseCount,
                runningTimerExerciseName = runningTimerExerciseName,
                manualDraftExerciseNames = manualDraftNames,
            )
        } else {
            WorkoutFinishCheck.Ready
        }
    }
}

internal sealed interface WorkoutFinishCheck {
    data object ZeroSets : WorkoutFinishCheck
    data object Ready : WorkoutFinishCheck
    data class NeedsWarning(
        val loggedSetCount: Int,
        val completedExerciseCount: Int,
        val runningTimerExerciseName: String?,
        val manualDraftExerciseNames: List<String>,
    ) : WorkoutFinishCheck
}

internal sealed interface WorkoutEvent {
    data class Finished(val sessionId: Long) : WorkoutEvent
    data class Cancelled(val sessionId: Long) : WorkoutEvent
    data class PreliminaryPrCelebrated(
        val exerciseId: Long,
        val position: Int,
        val token: Long,
    ) : WorkoutEvent
}

private data class CalibrationSnackbarDraft(
    val key: Long,
    val exerciseId: Long,
    val repMaxWeight: String,
    val repMaxReps: String,
)

internal class ActiveWorkoutState(
    private val workouts: WorkoutsRepository,
    private val bootCount: Int,
    private val timerClock: () -> Long,
    private val setTimerSignals: SetTimerSignalScheduler,
    private val scope: CoroutineScope,
    private val timerStore: WorkoutTimerStore,
    private val preferencesStore: WorkoutPreferencesStore,
    private val tokenGenerator: () -> String = { UUID.randomUUID().toString() },
    private val onWorkoutFinished: () -> Unit = {},
    private val bodyMeasurements: BodyMeasurementsRepository? = null,
) {
    private var timers = timerStore.read()
    private val state = MutableStateFlow(
        WorkoutUiState(
            restDefaultSeconds = preferencesStore.preferences.value.restDefaultSeconds,
            restAutoStart = preferencesStore.preferences.value.restAutoStart,
            oneRmFormula = preferencesStore.preferences.value.oneRmFormula,
            loadPromptsEnabled = preferencesStore.preferences.value.loadPromptsEnabled,
            celebrateAchievementsEnabled = preferencesStore.preferences.value.celebrateAchievementsEnabled,
            durationManualMode = preferencesStore.preferences.value.durationManualMode,
        ),
    )
    val uiState = state.asStateFlow()
    private var sessionJob: Job? = null
    private var historyRefreshJob: Job? = null
    private var restGuardJob: Job? = null
    private var calibrationSnackbarJob: Job? = null
    private var calibrationSnackbarDraft: CalibrationSnackbarDraft? = null
    private var pendingFocusExerciseId: Long? = null
    private var nextEditVersion = 0L
    private var nextCalibrationSnackbarKey = 0L
    private var nextPrCelebrationToken = 1L
    private var completedWorkoutsCache: List<WorkoutSession> = emptyList()
    private var bodyMeasurementEntriesCache: List<BodyMeasurementEntry> = emptyList()
    private val cachedVariantCalculatorBases = mutableMapOf<String, Double>()

    init {
        scope.launch {
            setTimerSignals.failures.collect { failed ->
                if (state.value.setTimer?.token == failed.token) {
                    state.update { it.copy(error = "Не удалось запустить сигнал цели") }
                }
            }
        }
        scope.launch {
            preferencesStore.preferences.collect { prefs ->
                state.update {
                    val formulaChanged = it.oneRmFormula != prefs.oneRmFormula
                    val nextPrs = if (formulaChanged) {
                        computePreliminaryPrs(it.session, prefs.oneRmFormula)
                    } else {
                        it.preliminaryPrsByExercise
                    }
                    it.copy(
                        restDefaultSeconds = prefs.restDefaultSeconds,
                        restAutoStart = prefs.restAutoStart,
                        oneRmFormula = prefs.oneRmFormula,
                        loadPromptsEnabled = prefs.loadPromptsEnabled,
                        celebrateAchievementsEnabled = prefs.celebrateAchievementsEnabled,
                        durationManualMode = prefs.durationManualMode,
                        preliminaryPrsByExercise = nextPrs,
                    )
                }
            }
        }
    }

    private fun computePreliminaryPrs(
        workout: WorkoutSession?,
        oneRmFormula: OneRmFormula,
    ): Map<Long, Map<Int, PreliminarySetPr>> {
        if (workout == null || completedWorkoutsCache.isEmpty()) return emptyMap()
        val sessionId = workout.summary.id
        return buildMap {
            for (exercise in workout.exercises) {
                val marks = calculatePreliminarySetPrs(
                    completed = completedWorkoutsCache,
                    exercise = exercise,
                    oneRmFormula = oneRmFormula,
                    currentSessionId = sessionId,
                )
                if (marks.isNotEmpty()) put(exercise.id, marks)
            }
        }
    }

    fun open(id: Long) {
        if (id == state.value.sessionId) {
            state.value.restDeadlineMillis?.let(::expireRestTimer)
            return
        }
        sessionJob?.cancel()
        historyRefreshJob?.cancel()
        clearCalibrationSnackbarTracking()
        discardSetTimer()
        val timer = restoreSetTimer(timers.setTimer, id, bootCount, timerClock())
        if (timer == null && timers.setTimer != null) saveTimers(timers.copy(setTimer = null))
        val restoredRest = restoreRestTimer(id)
        val restoredSession = restoreSessionState(id)
        val prefs = preferencesStore.preferences.value
        state.value = WorkoutUiState(
            sessionId = id,
            exerciseIndex = restoredSession?.activeExerciseIndex ?: 0,
            restDeadlineMillis = restoredRest?.deadlineMillis,
            restTotalDurationMillis = restoredRest?.totalDurationMillis ?: (prefs.restDefaultSeconds * 1_000L),
            restOwnerExerciseId = restoredRest?.ownerExerciseId,
            restDefaultSeconds = prefs.restDefaultSeconds,
            restAutoStart = prefs.restAutoStart,
            oneRmFormula = prefs.oneRmFormula,
            loadPromptsEnabled = prefs.loadPromptsEnabled,
            celebrateAchievementsEnabled = prefs.celebrateAchievementsEnabled,
            durationManualMode = prefs.durationManualMode,
            sessionDurationTargets = restoredSession?.durationTargets.orEmpty(),
            setTimer = timer,
        )
        if (restoredRest != null && timer == null) {
            setTimerSignals.showRestNotification(
                LiveRestNotification(
                    workoutId = id,
                    deadlineMillis = restoredRest.deadlineMillis,
                    totalDurationMillis = restoredRest.totalDurationMillis,
                ),
            )
        }
        requestHistoryRefresh(id)
        sessionJob = scope.launch {
            if (bodyMeasurements != null) {
                launch {
                    bodyMeasurements.entries
                        .retryWhen { failure, _ ->
                            if (failure !is StorageException) return@retryWhen false
                            delay(1_000)
                            true
                        }
                        .collect { entries ->
                            bodyMeasurementEntriesCache = entries
                            if (state.value.sessionId == id) {
                                state.update { current ->
                                    current.copy(
                                        resolvedBodyWeight = current.session?.summary?.startedAtMillis?.let { started ->
                                            resolveBodyWeightAtOrBefore(started, entries)
                                        },
                                    )
                                }
                            }
                        }
                }
            }
            launch {
                workouts.completedWorkouts
                    .retryWhen { failure, _ ->
                        if (failure !is StorageException) return@retryWhen false
                        delay(1_000)
                        true
                    }
                    .collect { completed ->
                        completedWorkoutsCache = completed
                        if (state.value.sessionId == id) {
                            state.update { current ->
                                current.copy(
                                    preliminaryPrsByExercise = computePreliminaryPrs(
                                        workout = current.session,
                                        oneRmFormula = current.oneRmFormula,
                                    ),
                                )
                            }
                        }
                    }
            }
            launch {
                workouts.completedHistoryChanges
                    .retryWhen { failure, _ ->
                        if (failure !is StorageException) return@retryWhen false
                        delay(1_000)
                        true
                    }
                    .collect { requestHistoryRefresh(id) }
            }
            workouts.observeWorkout(id).collect { workout ->
                validateSetTimer(id, workout)
                showSession(workout)
            }
        }
    }

    private fun requestHistoryRefresh(sessionId: Long) {
        if (state.value.sessionId != sessionId) return
        historyRefreshJob?.cancel()
        historyRefreshJob = scope.launch { refreshHistoryContext(sessionId) }
    }

    private suspend fun refreshHistoryContext(sessionId: Long) {
        val suggestions = try {
            workouts.firstSetSuggestions(sessionId)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            emptyMap()
        }
        val referenceHints = try {
            workouts.variantReferenceHints(sessionId)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            emptyMap()
        }
        val withNormalHistory = try {
            workouts.exercisesWithNormalHistory(sessionId)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            emptySet()
        }
        val prompts = try {
            workouts.progressionPrompts(sessionId)
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            emptyMap()
        }
        kotlin.coroutines.coroutineContext.ensureActive()
        if (state.value.sessionId == sessionId) {
            updateStateSyncingCalibrationSnackbar { current ->
                current.copy(
                    firstSetSuggestions = suggestions,
                    variantReferenceHints = referenceHints,
                    progressionPrompts = prompts,
                    calibratedSuggestions = current.calibratedSuggestions - withNormalHistory,
                    exercisesWithNormalHistory = withNormalHistory,
                    calibration = current.calibration?.takeUnless { it.exerciseId in withNormalHistory },
                    calibrationSnackbar = current.calibrationSnackbar?.takeUnless { it.exerciseId in withNormalHistory },
                )
            }
        }
    }

    private fun showSession(workout: WorkoutSession?) {
        val current = state.value
        val focusedIndex = pendingFocusExerciseId?.let { targetId ->
            workout?.exercises?.indexOfFirst { it.id == targetId }?.takeIf { it >= 0 }
        }
        if (focusedIndex != null) pendingFocusExerciseId = null
        val rawIndex = focusedIndex ?: current.exerciseIndex
        val clampedIndex = if (workout != null && workout.exercises.isNotEmpty()) {
            rawIndex.coerceIn(0, workout.exercises.lastIndex)
        } else {
            0
        }
        val selected = workout?.exercises?.getOrNull(clampedIndex)

        // A new exercise can reach the collector before replaceExercise returns.
        val previousExercises = current.session?.exercises.orEmpty().associateBy(WorkoutExercise::id)
        val replaced = workout?.exercises.orEmpty().mapNotNull { exercise ->
            val previous = previousExercises[exercise.id] ?: return@mapNotNull null
            exercise.id.takeIf {
                previous.catalogExerciseId != exercise.catalogExerciseId ||
                    previous.catalogVariantId != exercise.catalogVariantId ||
                    previous.type != exercise.type ||
                    previous.name != exercise.name ||
                    previous.originalExercise != exercise.originalExercise
            }
        }.toSet()
        val updatedTargets = current.sessionDurationTargets - replaced
        val targetsChanged = updatedTargets != current.sessionDurationTargets
        updateStateSyncingCalibrationSnackbar {
            val exercisesById = workout?.exercises.orEmpty().associateBy(WorkoutExercise::id)
            fun isCalibrationAllowed(exerciseId: Long): Boolean {
                if (exerciseId in replaced) return false
                val target = exercisesById[exerciseId] ?: return false
                return canCalibrateExercise(target, it.exercisesWithNormalHistory)
            }
            val activeCalibration = it.calibration?.takeIf { cal -> isCalibrationAllowed(cal.exerciseId) }
            val nextCalibratedSuggestions = it.calibratedSuggestions.filterKeys(::isCalibrationAllowed)
            val nextSnackbar = it.calibrationSnackbar?.takeIf { snack -> isCalibrationAllowed(snack.exerciseId) }
            it.copy(
                session = workout,
                sessionLoaded = true,
                exerciseIndex = clampedIndex,
                rowsByExercise = it.rowsByExercise - replaced,
                pendingRemovals = it.pendingRemovals.filterNot { row -> row.exerciseId in replaced },
                savedPosition = if (selected?.id in replaced) null else it.savedPosition,
                editingSet = it.editingSet?.takeUnless { edit -> edit.exerciseId in replaced },
                restOwnerExerciseId = if (it.restOwnerExerciseId in replaced) null else it.restOwnerExerciseId,
                sessionDurationTargets = updatedTargets,
                firstSetSuggestions = it.firstSetSuggestions - replaced,
                variantReferenceHints = it.variantReferenceHints - replaced,
                progressionPrompts = it.progressionPrompts - replaced,
                dismissedProgressionPromptIds = it.dismissedProgressionPromptIds - replaced,
                calibratedSuggestions = nextCalibratedSuggestions,
                calibration = activeCalibration,
                calibrationSnackbar = nextSnackbar,
                preliminaryPrsByExercise = computePreliminaryPrs(workout, it.oneRmFormula),
                resolvedBodyWeight = workout?.summary?.startedAtMillis?.let { started ->
                    resolveBodyWeightAtOrBefore(started, bodyMeasurementEntriesCache)
                },
            )
        }
        if (targetsChanged || focusedIndex != null) {
            persistSessionState(exerciseIndex = clampedIndex, targets = updatedTargets)
        }
        if (replaced.isNotEmpty() && timers.restTimer?.ownerExerciseId in replaced) {
            timers.restTimer?.let { savedRest ->
                saveTimers(timers.copy(restTimer = savedRest.copy(ownerExerciseId = null)))
            }
        }
        if (replaced.isNotEmpty() && workout != null) {
            requestHistoryRefresh(workout.summary.id)
        }
    }

    fun openQuickBodyWeightSheet() {
        val startedAtMillis = state.value.session?.summary?.startedAtMillis ?: return
        val currentWeight = state.value.resolvedBodyWeight?.weightKg?.let(::formatDecimal).orEmpty()
        val version = ++nextEditVersion
        state.update {
            it.copy(
                quickBodyWeightSheet = QuickBodyWeightSheetState(
                    weightText = currentWeight,
                    recordedAtMinuteMillis = normalizeToMinuteMillis(startedAtMillis),
                    draftResetVersion = version,
                ),
            )
        }
    }

    fun closeQuickBodyWeightSheet() {
        state.update { it.copy(quickBodyWeightSheet = null) }
    }

    fun updateQuickBodyWeightText(text: String) {
        state.update { current ->
            val sheet = current.quickBodyWeightSheet ?: return@update current
            current.copy(quickBodyWeightSheet = sheet.copy(weightText = text, error = null, warnings = emptyList(), hasConflicts = false))
        }
    }

    fun updateQuickBodyWeightMinute(minuteMillis: Long) {
        state.update { current ->
            val sheet = current.quickBodyWeightSheet ?: return@update current
            current.copy(
                quickBodyWeightSheet = sheet.copy(
                    recordedAtMinuteMillis = normalizeToMinuteMillis(minuteMillis),
                    error = null,
                    warnings = emptyList(),
                    hasConflicts = false,
                ),
            )
        }
    }

    fun saveQuickBodyWeight() {
        val repo = bodyMeasurements ?: return
        val sheet = state.value.quickBodyWeightSheet ?: return
        if (sheet.saving) return
        val metric = BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BODY_WEIGHT_ID) ?: return
        when (val parsed = parseBodyMeasurementValue(sheet.weightText, metric)) {
            is MeasurementParseResult.Invalid -> {
                state.update { current ->
                    val active = current.quickBodyWeightSheet ?: return@update current
                    current.copy(quickBodyWeightSheet = active.copy(error = parsed.message))
                }
            }
            is MeasurementParseResult.Valid -> {
                state.update { current ->
                    val active = current.quickBodyWeightSheet ?: return@update current
                    current.copy(quickBodyWeightSheet = active.copy(saving = true, error = null))
                }
                scope.launch {
                    try {
                        val minute = sheet.recordedAtMinuteMillis
                        val inputs = listOf(
                            BodyMeasurementInput(metric.id, MeasurementSide.UNSPECIFIED, parsed.value),
                        )
                        if (sheet.warnings.isEmpty() && !sheet.hasConflicts) {
                            val warnings = repo.checkEntryWarnings(minute, inputs, listOf(metric))
                            if (warnings.isNotEmpty()) {
                                state.update {
                                    it.copy(quickBodyWeightSheet = sheet.copy(warnings = warnings))
                                }
                                return@launch
                            }
                        }
                        val nextSheet = when (repo.saveEntry(minute, inputs, replaceExisting = sheet.hasConflicts)) {
                            is SaveEntryResult.Saved -> null
                            is SaveEntryResult.Conflict -> sheet.copy(hasConflicts = true)
                        }
                        state.update { it.copy(quickBodyWeightSheet = nextSheet) }
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (_: Exception) {
                        state.update { current ->
                            val active = current.quickBodyWeightSheet ?: return@update current
                            current.copy(
                                quickBodyWeightSheet = active.copy(
                                    saving = false,
                                    error = "Не удалось сохранить замер",
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    fun startRestTimer(ownerExerciseId: Long? = currentExerciseId()) {
        val id = state.value.sessionId ?: return
        val durationMillis = preferencesStore.preferences.value.restDefaultSeconds * 1_000L
        val deadline = timerClock() + durationMillis
        state.update {
            it.copy(
                restDeadlineMillis = deadline,
                restTotalDurationMillis = durationMillis,
                restOwnerExerciseId = ownerExerciseId,
            )
        }
        if (bootCount >= 0) {
            saveTimers(
                timers.copy(
                    restTimer = SavedRestTimer(id, deadline, bootCount, durationMillis, ownerExerciseId),
                ),
            )
        }
        setTimerSignals.showRestNotification(
            buildRestNotification(id, deadline, durationMillis, ownerExerciseId),
        )
    }

    fun adjustRestTimer(deltaSeconds: Int) {
        val current = state.value
        val id = current.sessionId ?: return
        val currentDeadline = current.restDeadlineMillis ?: return
        val now = timerClock()
        val remaining = (currentDeadline - now).coerceAtLeast(0L)
        if (remaining == 0L) {
            resetRestTimer()
            return
        }
        val deltaMillis = deltaSeconds * 1_000L
        val newRemaining = (remaining + deltaMillis).coerceAtLeast(0L)
        if (newRemaining == 0L) {
            resetRestTimer()
            return
        }
        val newDeadline = now + newRemaining
        val newTotal = maxOf(current.restTotalDurationMillis, newRemaining)
        state.update {
            it.copy(
                restDeadlineMillis = newDeadline,
                restTotalDurationMillis = newTotal,
            )
        }
        if (bootCount >= 0) {
            saveTimers(
                timers.copy(
                    restTimer = SavedRestTimer(id, newDeadline, bootCount, newTotal, current.restOwnerExerciseId),
                ),
            )
        }
        setTimerSignals.showRestNotification(
            buildRestNotification(id, newDeadline, newTotal, current.restOwnerExerciseId),
        )
    }

    private fun buildRestNotification(
        workoutId: Long,
        deadlineMillis: Long,
        totalDurationMillis: Long,
        ownerExerciseId: Long?,
    ): LiveRestNotification {
        val current = state.value
        val ownerExercise = current.session?.exercises?.firstOrNull { it.id == ownerExerciseId }
            ?: current.session?.exercises?.getOrNull(current.exerciseIndex)
        return LiveRestNotification(
            workoutId = workoutId,
            deadlineMillis = deadlineMillis,
            totalDurationMillis = totalDurationMillis,
            exerciseName = ownerExercise?.name,
            setNumber = ownerExercise?.sets?.size?.takeIf { it > 0 },
            totalSets = ownerExercise?.let(current::effectivePlannedSets),
        )
    }

    fun setRestDefaultSeconds(seconds: Int) {
        preferencesStore.update { it.copy(restDefaultSeconds = seconds) }
    }

    fun stepRestDefaultSeconds(deltaSteps: Int) {
        preferencesStore.update {
            it.copy(restDefaultSeconds = WorkoutPreferences.stepRestSeconds(it.restDefaultSeconds, deltaSteps))
        }
    }

    fun setRestAutoStart(enabled: Boolean) {
        preferencesStore.update { it.copy(restAutoStart = enabled) }
    }

    fun resetRestTimer() {
        val sessionId = state.value.sessionId
        clearRestGuard()
        state.update {
            it.copy(
                restDeadlineMillis = null,
                restOwnerExerciseId = null,
            )
        }
        saveTimers(timers.copy(restTimer = null))
        if (sessionId != null) setTimerSignals.clearRestNotification(sessionId)
    }

    private fun clearRestGuard() {
        restGuardJob?.cancel()
        restGuardJob = null
        if (state.value.restGuardArmed != null) {
            state.update { it.copy(restGuardArmed = null) }
        }
    }

    private fun armRestGuard(exerciseId: Long, position: Int) {
        val now = timerClock()
        val armed = RestGuardArmed(
            exerciseId = exerciseId,
            position = position,
            armedAtMillis = now,
            expiresAtMillis = now + REST_GUARD_ARMED_MILLIS,
        )
        restGuardJob?.cancel()
        state.update { it.copy(restGuardArmed = armed) }
        restGuardJob = scope.launch {
            delay(REST_GUARD_ARMED_MILLIS)
            state.update { current ->
                if (current.restGuardArmed == armed) current.copy(restGuardArmed = null) else current
            }
        }
    }

    fun isRestGuardActiveFor(exerciseId: Long): Boolean {
        val current = state.value
        val deadline = current.restDeadlineMillis ?: return false
        return remainingRestMillis(deadline) > 0L
    }

    fun expireRestTimer(deadline: Long) {
        if (state.value.restDeadlineMillis == deadline && remainingRestMillis(deadline) == 0L) {
            // Clear UI & persisted state without cancelling SetTimerSignalService's 0:00 signal.
            clearRestGuard()
            state.update {
                it.copy(
                    restDeadlineMillis = null,
                    restOwnerExerciseId = null,
                )
            }
            saveTimers(timers.copy(restTimer = null))
        }
    }

    fun remainingRestMillis(deadline: Long): Long = (deadline - timerClock()).coerceAtLeast(0L)

    private fun currentExerciseId(): Long? {
        val current = state.value
        return current.session?.exercises?.getOrNull(current.exerciseIndex)?.id
    }

    fun stepSessionDurationTarget(exercise: WorkoutExercise, deltaSteps: Int) {
        if (exercise.type != ExerciseType.DURATION || state.value.saving) return
        if (state.value.setTimer?.matches(exercise) == true) return
        val currentTarget = state.value.sessionDurationTargetFor(exercise)
        val nextTarget = adjustSessionDurationTarget(currentTarget, deltaSteps)
        val updatedTargets = state.value.sessionDurationTargets + (exercise.id to nextTarget)
        state.update { it.copy(sessionDurationTargets = updatedTargets) }
        persistSessionState(targets = updatedTargets)
    }

    fun startSetTimer(workoutId: Long, exerciseId: Long, position: Int) {
        if (state.value.saving || state.value.setTimer != null) return
        val workout = state.value.session?.takeIf { it.summary.id == workoutId && it.summary.finishedAtMillis == null } ?: return
        val exercise = workout.exercises.getOrNull(state.value.exerciseIndex) ?: return
        if (exercise.id != exerciseId || exercise.type != ExerciseType.DURATION ||
            position in exercise.removedPositions || exercise.sets.any { it.position == position }
        ) return
        if (state.value.restDeadlineMillis != null) resetRestTimer()
        state.update { it.copy(error = null) }
        val startedAt = timerClock()
        val targetSeconds = state.value.sessionDurationTargetFor(exercise)
        val goalAt = targetSeconds?.let { startedAt + it * 1_000L }
        val timer = SetTimer(
            tokenGenerator(), workoutId, exerciseId, exercise.catalogExerciseId, position, startedAt, goalAt,
        )
        storeSetTimer(timer)
        scheduleFutureCue(timer)
        setTimerSignals.showExerciseNotification(
            LiveExerciseNotification(
                token = timer.token,
                workoutId = workoutId,
                exerciseId = exerciseId,
                exerciseName = exercise.name,
                setNumber = exercise.sets.size + 1,
                totalSets = state.value.effectivePlannedSets(exercise),
                startedAtMillis = startedAt,
                goalAtMillis = goalAt,
            ),
        )
    }

    fun elapsedSetMillis(timer: SetTimer): Long = timer.elapsedMillis(timerClock())

    fun setTimerNowMillis(): Long = timerClock()

    fun stopSetTimer(token: String) {
        val timer = state.value.setTimer?.takeIf { it.token == token } ?: return
        if (state.value.saving) return
        val workout = state.value.session?.takeIf { it.summary.id == timer.workoutId && it.summary.finishedAtMillis == null }
        val exercise = workout?.exercises?.firstOrNull(timer::matches)
        if (exercise == null) {
            discardSetTimer()
            return
        }
        val stoppedAt = timer.stoppedAtMillis ?: timerClock()
        val elapsedMillis = timer.elapsedMillis(stoppedAt)
        if (shouldDiscardAccidentalStop(elapsedMillis)) {
            setTimerSignals.cancel(token)
            clearSetTimer()
            return
        }
        val stopped = timer.copy(stoppedAtMillis = stoppedAt)
        storeSetTimer(stopped)
        if (timer.goalAtMillis == null || stoppedAt < timer.goalAtMillis) setTimerSignals.cancel(token)
        val seconds = (elapsedMillis / 1_000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val set = LoggedSet(timer.position, SetResult.Duration(seconds))
        save("Не удалось записать подход") {
            if (!persistSet(timer.workoutId, exercise, set)) return@save false
            if (state.value.setTimer?.token == token) clearSetTimer()
            true
        }
    }

    private fun storeSetTimer(timer: SetTimer) {
        state.update { it.copy(setTimer = timer) }
        if (bootCount >= 0) saveTimers(timers.copy(setTimer = timer.saved(bootCount)))
    }

    private fun validateSetTimer(id: Long, workout: WorkoutSession?) {
        val timer = state.value.setTimer?.takeIf { it.workoutId == id } ?: return
        val exercise = workout?.takeIf { it.summary.finishedAtMillis == null }?.exercises?.firstOrNull(timer::matches)
        if (exercise == null || timer.position in exercise.removedPositions) {
            discardSetTimer()
        } else if (exercise.sets.any { it.position == timer.position }) {
            if (timer.stoppedAtMillis == null) {
                discardSetTimer()
            } else if (!state.value.saving) {
                // While stopSetTimer is still saving, let it start the rest timer before clearing the exercise notification.
                clearSetTimer()
            }
        } else {
            scheduleFutureCue(timer)
            if (timer.stoppedAtMillis == null) {
                setTimerSignals.showExerciseNotification(
                    LiveExerciseNotification(
                        token = timer.token,
                        workoutId = id,
                        exerciseId = exercise.id,
                        exerciseName = exercise.name,
                        setNumber = exercise.sets.size + 1,
                        totalSets = calculateLightenedSessionTarget(
                            exercise = exercise,
                            mode = workout.summary.activeLighteningMode,
                            lastNormalSet = state.value.firstSetSuggestions[exercise.id],
                        ).sets,
                        startedAtMillis = timer.startedAtMillis,
                        goalAtMillis = timer.goalAtMillis,
                    ),
                )
            }
        }
    }

    private fun scheduleFutureCue(timer: SetTimer) {
        val deadline = timer.goalAtMillis ?: return
        if (timer.stoppedAtMillis != null || deadline <= timerClock()) return
        if (!setTimerSignals.schedule(timer.token, timer.workoutId, deadline)) {
            state.update { it.copy(error = "Не удалось запустить сигнал цели") }
        }
    }

    private fun discardSetTimer() {
        val timer = state.value.setTimer ?: return
        setTimerSignals.cancel(timer.token)
        clearSetTimer()
    }

    private fun clearSetTimer() {
        val token = state.value.setTimer?.token
        state.update { it.copy(setTimer = null) }
        saveTimers(timers.copy(setTimer = null))
        if (token != null) setTimerSignals.clearExerciseNotification(token)
    }

    fun focusExerciseById(workoutId: Long, exerciseId: Long) {
        val workout = state.value.session?.takeIf { it.summary.id == workoutId }
        if (workout == null) {
            pendingFocusExerciseId = exerciseId
            return
        }
        val index = workout.exercises.indexOfFirst { it.id == exerciseId }
        if (index >= 0) {
            pendingFocusExerciseId = null
            selectExercise(index)
        }
    }

    private fun restoreRestTimer(id: Long): SavedRestTimer? {
        val timer = timers.restTimer
        if (timer != null) {
            if (timer.workoutId == id && bootCount >= 0 && timer.bootCount == bootCount &&
                remainingRestMillis(timer.deadlineMillis) > 0L
            ) return timer
        }
        if (timer != null) saveTimers(timers.copy(restTimer = null))
        return null
    }

    private fun restoreSessionState(id: Long): SavedSessionState? {
        val saved = timers.sessionState
        if (saved != null && saved.workoutId == id) return saved
        if (saved != null) saveTimers(timers.copy(sessionState = null))
        return null
    }

    private fun persistSessionState(exerciseIndex: Int = state.value.exerciseIndex, targets: Map<Long, Int?> = state.value.sessionDurationTargets) {
        val id = state.value.sessionId ?: return
        saveTimers(timers.copy(sessionState = SavedSessionState(id, exerciseIndex, targets)))
    }

    fun setLighteningMode(sessionId: Long, mode: SessionLighteningMode?) {
        val current = state.value
        if (current.sessionId != sessionId || current.saving) return
        if (current.session?.summary?.activeLighteningMode == mode) return
        save("Не удалось изменить режим облегчения") {
            if (!workouts.setSessionLighteningMode(sessionId, mode)) return@save false
            if (mode == null) requestHistoryRefresh(sessionId)
            true
        }
    }

    fun dismissProgressionPrompt(exerciseId: Long) {
        state.update { current ->
            if (exerciseId in current.dismissedProgressionPromptIds) {
                current
            } else {
                current.copy(dismissedProgressionPromptIds = current.dismissedProgressionPromptIds + exerciseId)
            }
        }
    }

    fun selectExercise(index: Int) {
        clearRestGuard()
        clearCalibrationSnackbarTracking()
        val clamped = state.value.session?.exercises?.takeIf { it.isNotEmpty() }?.let {
            index.coerceIn(0, it.lastIndex)
        } ?: index.coerceAtLeast(0)
        state.update {
            it.copy(
                exerciseIndex = clamped,
                savedPosition = null,
                error = null,
                calibration = null,
                calibrationSnackbar = null,
            )
        }
        persistSessionState(exerciseIndex = clamped)
    }

    fun replaceExercise(exerciseId: Long, replacement: CatalogExercise) {
        val sessionId = state.value.sessionId ?: return
        save("Не удалось заменить упражнение") {
            if (!workouts.replaceExercise(sessionId, exerciseId, replacement)) return@save false
            if (state.value.sessionId != sessionId) return@save true
            clearReplacedSlotState(exerciseId)
            requestHistoryRefresh(sessionId)
            true
        }
    }

    fun revertExercise(exerciseId: Long) {
        val sessionId = state.value.sessionId ?: return
        save("Не удалось вернуть исходное упражнение") {
            if (!workouts.revertWorkoutExercise(sessionId, exerciseId)) return@save false
            if (state.value.sessionId != sessionId) return@save true
            clearReplacedSlotState(exerciseId)
            requestHistoryRefresh(sessionId)
            true
        }
    }

    private fun clearReplacedSlotState(exerciseId: Long) {
        if (state.value.setTimer?.exerciseId == exerciseId) discardSetTimer()
        if (state.value.restGuardArmed?.exerciseId == exerciseId) clearRestGuard()
        val updated = updateStateSyncingCalibrationSnackbar {
            val activeExerciseId = it.session?.exercises?.getOrNull(it.exerciseIndex)?.id
            it.copy(
                rowsByExercise = it.rowsByExercise - exerciseId,
                pendingRemovals = it.pendingRemovals.filterNot { row -> row.exerciseId == exerciseId },
                savedPosition = if (activeExerciseId == exerciseId) null else it.savedPosition,
                editingSet = it.editingSet?.takeUnless { edit -> edit.exerciseId == exerciseId },
                restOwnerExerciseId = if (it.restOwnerExerciseId == exerciseId) null else it.restOwnerExerciseId,
                sessionDurationTargets = it.sessionDurationTargets - exerciseId,
                firstSetSuggestions = it.firstSetSuggestions - exerciseId,
                progressionPrompts = it.progressionPrompts - exerciseId,
                dismissedProgressionPromptIds = it.dismissedProgressionPromptIds - exerciseId,
                calibratedSuggestions = it.calibratedSuggestions - exerciseId,
                calibration = it.calibration?.takeUnless { cal -> cal.exerciseId == exerciseId },
                calibrationSnackbar = it.calibrationSnackbar?.takeUnless { snack -> snack.exerciseId == exerciseId },
            )
        }
        persistSessionState(targets = updated.sessionDurationTargets)
        timers.restTimer?.takeIf { it.ownerExerciseId == exerciseId }?.let { savedRest ->
            saveTimers(timers.copy(restTimer = savedRest.copy(ownerExerciseId = null)))
        }
    }

    fun changeDraft(exercise: WorkoutExercise, position: Int, field: SetInputField, text: String) {
        val current = state.value
        val active = current.session?.exercises?.getOrNull(current.exerciseIndex)
        if (current.saving || active?.id != exercise.id || active.catalogExerciseId != exercise.catalogExerciseId) return
        val unit = current.distanceUnitFor(exercise)
        val method = exercise.snapshot?.weightRecordingMethod
        updateRows(exercise.id) { rows ->
            val input = rows.inputs[position]?.copy(distanceUnit = unit, weightRecordingMethod = method)
                ?: SetInput(exercise.type, distanceUnit = unit, weightRecordingMethod = method)
            val nextParams = if (field == SetInputField.Weight) rows.calculatorParams - position else rows.calculatorParams
            rows.copy(
                inputs = rows.inputs + (position to input.change(field, text)),
                calculatorParams = nextParams,
            )
        }
    }

    fun clearDraftInput(exercise: WorkoutExercise, position: Int) {
        val current = state.value
        if (current.saving) return
        if (current.setTimer?.let { it.matches(exercise) && it.position == position } == true) return
        val draft = current.rows(exercise.id).inputs[position]
        if (draft == null || (draft.weight.isBlank() && draft.measure.isBlank() && draft.errors == null)) return
        val armed = current.restGuardArmed
        if (armed != null && armed.exerciseId == exercise.id && armed.position == position) {
            clearRestGuard()
        }
        updateRows(exercise.id) { rows ->
            rows.copy(
                inputs = rows.inputs - position,
                resetVersions = rows.resetVersions + (position to ((rows.resetVersions[position] ?: 0L) + 1L)),
            )
        }
    }

    fun clearLoggedSet(sessionId: Long, exercise: WorkoutExercise, position: Int) {
        val current = state.value
        if (current.sessionId != sessionId || current.saving) return
        if (current.setTimer?.let { it.matches(exercise) && it.position == position } == true) return
        save("Не удалось отменить ввод") {
            if (!workouts.clearInProgressSet(sessionId, exercise, position)) return@save false
            if (state.value.sessionId == sessionId) {
                state.update { s ->
                    val rows = s.rows(exercise.id)
                    val nextEditing = s.editingSet?.takeUnless {
                        it.exerciseId == exercise.id && it.position == position
                    }
                    s.copy(
                        editingSet = nextEditing,
                        rowsByExercise = s.rowsByExercise + (
                            exercise.id to rows.copy(
                                inputs = rows.inputs - position,
                                resetVersions = rows.resetVersions + (position to ((rows.resetVersions[position] ?: 0L) + 1L)),
                            )
                        ),
                    )
                }
            }
            true
        }
    }

    fun setDistanceUnit(exercise: WorkoutExercise, unit: DistanceUnit) {
        if (exercise.type != ExerciseType.DISTANCE || state.value.saving) return
        val current = state.value
        val oldUnit = current.distanceUnitFor(exercise)
        if (oldUnit == unit) return
        state.update { s ->
            val rows = s.rows(exercise.id)
            val convertedInputs = rows.inputs.mapValues { (_, input) ->
                val convertedMeasure = convertDistanceDraft(input.measure, oldUnit, unit)
                input.copy(measure = convertedMeasure, distanceUnit = unit)
            }
            val bumpedVersions = rows.resetVersions.toMutableMap()
            convertedInputs.keys.forEach { pos ->
                bumpedVersions[pos] = (bumpedVersions[pos] ?: 0L) + 1L
            }
            s.copy(
                distanceUnitsByExercise = s.distanceUnitsByExercise + (exercise.id to unit),
                rowsByExercise = s.rowsByExercise + (
                    exercise.id to rows.copy(inputs = convertedInputs, resetVersions = bumpedVersions)
                ),
            )
        }
    }

    fun quickAdjustMeasure(exercise: WorkoutExercise, position: Int, delta: Double) {
        val current = state.value
        if (current.saving) return
        val unit = current.distanceUnitFor(exercise)
        val draft = current.rows(exercise.id).inputs[position]
        val suggestion = current.suggestionFor(exercise, position)
        val baseText = draft?.measure?.takeIf { it.isNotBlank() } ?: suggestion?.measure.orEmpty()
        val baseValue = when (exercise.type) {
            ExerciseType.DISTANCE -> baseText.trim().replace(',', '.').toDoubleOrNull()
            ExerciseType.REPS, ExerciseType.DURATION -> baseText.trim().toDoubleOrNull()
            else -> null
        }
        val nextText = applyQuickAdjust(exercise.type, baseValue, delta, unit)
        updateRows(exercise.id) { rows ->
            val input = (rows.inputs[position] ?: SetInput(exercise.type, distanceUnit = unit))
                .copy(distanceUnit = unit)
                .change(SetInputField.Measure, nextText)
            rows.copy(
                inputs = rows.inputs + (position to input),
                resetVersions = rows.resetVersions + (position to ((rows.resetVersions[position] ?: 0L) + 1L)),
            )
        }
    }

    fun addSetRow(exerciseId: Long, lastPosition: Int) {
        if (!state.value.saving && lastPosition < Int.MAX_VALUE) {
            updateRows(exerciseId) { it.copy(addedThrough = lastPosition + 1) }
        }
    }

    private fun updateRows(exerciseId: Long, change: (WorkoutRowDrafts) -> WorkoutRowDrafts) {
        state.update {
            it.copy(rowsByExercise = it.rowsByExercise + (exerciseId to change(it.rows(exerciseId))))
        }
    }

    fun logSet(sessionId: Long, exercise: WorkoutExercise, position: Int) {
        val current = state.value
        if (sessionId != current.sessionId || current.saving) return
        if (current.setTimer?.let { it.matches(exercise) && it.position == position } == true) return
        val unit = current.distanceUnitFor(exercise)
        val method = exercise.snapshot?.weightRecordingMethod
        val draft = (current.rows(exercise.id).inputs[position]
            ?: SetInput(exercise.type, distanceUnit = unit, weightRecordingMethod = method))
            .copy(distanceUnit = unit, weightRecordingMethod = method)
        val suggestion = current.suggestionFor(exercise, position)
        val effective = if (suggestion != null) {
            SetInput(
                type = exercise.type,
                weight = draft.weight.ifBlank { suggestion.weight },
                measure = draft.measure.ifBlank { suggestion.measure },
                distanceUnit = unit,
                weightRecordingMethod = method,
            )
        } else {
            draft
        }
        val parsedSet = effective.toLoggedSet(position)
        if (parsedSet == null) {
            updateRows(exercise.id) { it.copy(inputs = it.inputs + (position to effective.validate().copy(weight = draft.weight, measure = draft.measure))) }
            return
        }
        val calcParams = current.rows(exercise.id).calculatorParams[position]
        val set = parsedSet.copy(
            calculatorBaseKg = calcParams?.baseKg,
            calculatorPerSideKg = calcParams?.perSideKg,
        )
        if (isRestGuardActiveFor(exercise.id)) {
            val armed = current.restGuardArmed
            val isArmedForRow = armed != null &&
                armed.exerciseId == exercise.id &&
                armed.position == position &&
                timerClock() < armed.expiresAtMillis
            if (!isArmedForRow) {
                armRestGuard(exercise.id, position)
                return
            }
        }
        clearRestGuard()
        save("Не удалось записать подход") {
            if (!persistSet(sessionId, exercise, set)) return@save false
            if (state.value.sessionId == sessionId) state.update { it.copy(savedPosition = set.position) }
            true
        }
    }

    private suspend fun persistSet(sessionId: Long, exercise: WorkoutExercise, set: LoggedSet): Boolean {
        val currentSession = state.value.session
        val latestExercise = currentSession?.exercises?.firstOrNull { it.id == exercise.id } ?: exercise
        val projectedSets = latestExercise.sets.filterNot { it.position == set.position } + set
        val projectedPr = calculatePreliminarySetPrs(
            completed = completedWorkoutsCache,
            exercise = latestExercise.copy(sets = projectedSets),
            oneRmFormula = preferencesStore.preferences.value.oneRmFormula,
            currentSessionId = sessionId,
        )[set.position]
        if (!workouts.logSet(sessionId, exercise, set)) return false
        if (state.value.sessionId == sessionId) {
            val celebrate = projectedPr?.status == RecordStatus.PERSONAL_RECORD &&
                preferencesStore.preferences.value.celebrateAchievementsEnabled
            val celebration = if (celebrate) {
                WorkoutEvent.PreliminaryPrCelebrated(
                    exerciseId = exercise.id,
                    position = set.position,
                    token = nextPrCelebrationToken++,
                )
            } else {
                null
            }
            updateStateSyncingCalibrationSnackbar { current ->
                val rows = current.rows(exercise.id)
                current.copy(
                    rowsByExercise = current.rowsByExercise + (
                        exercise.id to rows.copy(
                            inputs = rows.inputs - set.position,
                            calculatorParams = rows.calculatorParams - set.position,
                        )
                    ),
                    calibratedSuggestions = current.calibratedSuggestions - exercise.id,
                    calibration = current.calibration?.takeUnless { it.exerciseId == exercise.id },
                    calibrationSnackbar = current.calibrationSnackbar?.takeUnless { it.exerciseId == exercise.id },
                    pendingEvent = celebration ?: current.pendingEvent,
                )
            }
            if (preferencesStore.preferences.value.restAutoStart) {
                startRestTimer(ownerExerciseId = exercise.id)
            } else if (state.value.restDeadlineMillis != null) {
                resetRestTimer()
            }
        }
        return true
    }

    fun setOneRmFormula(formula: OneRmFormula) {
        preferencesStore.update { it.copy(oneRmFormula = formula) }
        state.update { current ->
            current.copy(
                oneRmFormula = formula,
                calibration = current.calibration?.copy(formulaPickerOpen = false),
            )
        }
    }

    fun openCalibration(exercise: WorkoutExercise) {
        val current = state.value
        if (current.saving || !current.canCalibrate(exercise)) return
        clearCalibrationSnackbarTracking()
        state.update {
            it.copy(
                calibration = WeightCalibrationSheetState(
                    exerciseId = exercise.id,
                    weightRecordingMethod = exercise.snapshot?.weightRecordingMethod,
                    draftResetVersion = nextEditVersion++,
                ),
                calibrationSnackbar = null,
                error = null,
            )
        }
    }

    fun closeCalibration() {
        if (state.value.saving) return
        state.update { it.copy(calibration = null, error = null) }
    }

    fun selectCalibrationMode(mode: CalibrationMode) {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            val exercise = current.session?.exercises?.firstOrNull { it.id == cal.exerciseId }
            if (mode == CalibrationMode.REP_MAX &&
                !isOneRmCalibrationAllowed(exercise?.snapshot?.weightRecordingMethod)
            ) {
                return@update current
            }
            if (cal.mode == mode && !cal.formulaPickerOpen) return@update current
            current.copy(
                calibration = cal.copy(
                    mode = mode,
                    formulaPickerOpen = false,
                    feelFeedback = null,
                    feelErrors = null,
                ),
                error = null,
            )
        }
    }

    fun openCalibrationFormulaPicker() {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            current.copy(
                calibration = cal.copy(formulaPickerOpen = true),
                error = null,
            )
        }
    }

    fun closeCalibrationFormulaPicker() {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            current.copy(
                calibration = cal.copy(formulaPickerOpen = false),
                error = null,
            )
        }
    }

    fun changeCalibrationRepMaxWeight(text: String) {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            current.copy(
                calibration = cal.copy(repMaxWeight = text),
                error = null,
            )
        }
    }

    fun changeCalibrationRepMaxReps(text: String) {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            current.copy(
                calibration = cal.copy(repMaxReps = text),
                error = null,
            )
        }
    }

    fun submitCalibrationRepMaxEstimate(exercise: WorkoutExercise) {
        val current = state.value
        if (current.saving || !current.canCalibrate(exercise)) return
        val cal = current.calibration?.takeIf { it.exerciseId == exercise.id } ?: return
        val result = evaluateRepMaxCalibration(
            weightText = cal.repMaxWeight,
            repetitionsText = cal.repMaxReps,
            goal = current.effectiveGoal(exercise),
            formula = current.oneRmFormula,
        )
        if (result !is RepMaxCalibrationResult.Estimate) return
        applyCalibrationEstimate(
            exercise = exercise,
            weightKg = result.workingWeightKg,
            targetReps = result.targetRepetitions,
            repMaxWeight = cal.repMaxWeight,
            repMaxReps = cal.repMaxReps,
        )
    }

    fun applyCalibrationEstimate(
        exercise: WorkoutExercise,
        weightKg: Double,
        targetReps: Int,
        repMaxWeight: String = "",
        repMaxReps: String = "",
    ) {
        val current = state.value
        if (current.saving || !current.canCalibrate(exercise)) return
        if (!weightKg.isFinite() || weightKg <= 0.0 || targetReps < 1) return
        val roundedWeight = roundCalibrationWeightKg(weightKg)
        val suggestion = SetResult.WeightAndReps(roundedWeight, targetReps)
        if (!suggestion.isValid()) return
        val firstPosition = (1..Int.MAX_VALUE).first { it !in exercise.removedPositions }
        val snackbarKey = ++nextCalibrationSnackbarKey
        val snackbar = CalibrationSnackbar(
            key = snackbarKey,
            exerciseId = exercise.id,
            message = "Ориентир ≈ ${formatDecimal(roundedWeight)} кг × $targetReps в подходе 1 · замер не записан",
        )
        clearCalibrationSnackbarTracking()
        calibrationSnackbarDraft = CalibrationSnackbarDraft(
            key = snackbarKey,
            exerciseId = exercise.id,
            repMaxWeight = repMaxWeight,
            repMaxReps = repMaxReps,
        )
        state.update { s ->
            val rows = s.rows(exercise.id)
            val updatedRows = if (firstPosition in rows.inputs) {
                rows.copy(
                    inputs = rows.inputs - firstPosition,
                    resetVersions = rows.resetVersions + (
                        firstPosition to ((rows.resetVersions[firstPosition] ?: 0L) + 1L)
                    ),
                )
            } else {
                rows
            }
            s.copy(
                rowsByExercise = if (updatedRows === rows) {
                    s.rowsByExercise
                } else {
                    s.rowsByExercise + (exercise.id to updatedRows)
                },
                calibratedSuggestions = s.calibratedSuggestions + (exercise.id to suggestion),
                calibration = null,
                calibrationSnackbar = snackbar,
                error = null,
            )
        }
        calibrationSnackbarJob = scope.launch {
            delay(CALIBRATION_SNACKBAR_DURATION_MS)
            updateStateSyncingCalibrationSnackbar { s ->
                if (s.calibrationSnackbar?.key == snackbar.key) {
                    s.copy(calibrationSnackbar = null)
                } else {
                    s
                }
            }
        }
    }

    fun dismissCalibrationSnackbar() {
        clearCalibrationSnackbarTracking()
        if (state.value.calibrationSnackbar != null) {
            state.update { it.copy(calibrationSnackbar = null) }
        }
    }

    fun resetCalibrationEstimate(exerciseId: Long) {
        if (state.value.saving) return
        val restoreDraft = calibrationSnackbarDraft?.takeIf { it.exerciseId == exerciseId }
        clearCalibrationSnackbarTracking()
        state.update { current ->
            val snackbar = current.calibrationSnackbar?.takeIf { it.exerciseId == exerciseId }
            val matchingDraft = restoreDraft?.takeIf { snackbar != null && it.key == snackbar.key }
            val eligibleExercise = current.session?.exercises
                ?.firstOrNull { it.id == exerciseId }
                ?.takeIf { current.canCalibrate(it) }
            current.copy(
                calibratedSuggestions = current.calibratedSuggestions - exerciseId,
                calibrationSnackbar = null,
                calibration = if (eligibleExercise != null) {
                    WeightCalibrationSheetState(
                        exerciseId = exerciseId,
                        mode = CalibrationMode.REP_MAX,
                        repMaxWeight = matchingDraft?.repMaxWeight.orEmpty(),
                        repMaxReps = matchingDraft?.repMaxReps.orEmpty(),
                        draftResetVersion = nextEditVersion++,
                    )
                } else {
                    null
                },
                error = null,
            )
        }
    }

    private inline fun updateStateSyncingCalibrationSnackbar(
        transform: (WorkoutUiState) -> WorkoutUiState,
    ): WorkoutUiState {
        val updated = state.updateAndGet(transform)
        if (updated.calibrationSnackbar == null) {
            clearCalibrationSnackbarTracking()
        }
        return updated
    }

    private fun clearCalibrationSnackbarTracking() {
        calibrationSnackbarJob?.cancel()
        calibrationSnackbarJob = null
        calibrationSnackbarDraft = null
    }

    fun changeCalibrationFeelWeight(text: String) {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            val nextErrors = if (cal.feelErrors != null) {
                (parseCalibrationTrial(text, cal.feelReps, cal.weightRecordingMethod) as? CalibrationTrialParseResult.Invalid)?.errors
            } else {
                null
            }
            current.copy(
                calibration = cal.copy(
                    feelWeight = text,
                    feelErrors = nextErrors,
                    feelFeedback = null,
                ),
                error = null,
            )
        }
    }

    fun changeCalibrationFeelReps(text: String) {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            val nextErrors = if (cal.feelErrors != null) {
                (parseCalibrationTrial(cal.feelWeight, text, cal.weightRecordingMethod) as? CalibrationTrialParseResult.Invalid)?.errors
            } else {
                null
            }
            current.copy(
                calibration = cal.copy(
                    feelReps = text,
                    feelErrors = nextErrors,
                    feelFeedback = null,
                ),
                error = null,
            )
        }
    }

    fun selectCalibrationFeelTooLight() {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            current.copy(
                calibration = cal.copy(
                    feelFeedback = CalibrationFeelFeedback.TOO_LIGHT,
                    feelErrors = null,
                ),
                error = null,
            )
        }
    }

    fun selectCalibrationFeelTooHeavy() {
        if (state.value.saving) return
        state.update { current ->
            val cal = current.calibration ?: return@update current
            current.copy(
                calibration = cal.copy(
                    feelFeedback = CalibrationFeelFeedback.TOO_HEAVY,
                    feelErrors = null,
                ),
                error = null,
            )
        }
    }

    fun submitCalibrationFeelJustRight(sessionId: Long, exercise: WorkoutExercise) {
        val current = state.value
        if (sessionId != current.sessionId || current.saving) return
        val cal = current.calibration?.takeIf { it.exerciseId == exercise.id } ?: return
        when (val parsed = parseCalibrationTrial(cal.feelWeight, cal.feelReps, cal.weightRecordingMethod)) {
            is CalibrationTrialParseResult.Invalid -> {
                state.update { stateNow ->
                    val latest = stateNow.calibration?.takeIf { it.exerciseId == exercise.id } ?: return@update stateNow
                    stateNow.copy(
                        calibration = latest.copy(
                            feelErrors = parsed.errors,
                            feelFeedback = null,
                        ),
                    )
                }
            }
            is CalibrationTrialParseResult.Valid -> {
                acceptCalibrationTrial(
                    sessionId = sessionId,
                    exercise = exercise,
                    weightKg = parsed.values.weightKg,
                    repetitions = parsed.values.repetitions,
                )
            }
        }
    }

    fun acceptCalibrationTrial(
        sessionId: Long,
        exercise: WorkoutExercise,
        weightKg: Double,
        repetitions: Int,
    ) {
        val current = state.value
        if (sessionId != current.sessionId || current.saving) return
        if (exercise.type != ExerciseType.WEIGHT_AND_REPS || exercise.sets.isNotEmpty()) return
        val result = SetResult.WeightAndReps(weightKg, repetitions)
        if (!result.isValid()) return
        val position = (1..Int.MAX_VALUE).first { it !in exercise.removedPositions }
        val set = LoggedSet(position, result)
        clearRestGuard()
        save("Не удалось записать подход") {
            if (!persistSet(sessionId, exercise, set)) return@save false
            if (state.value.sessionId == sessionId) {
                state.update {
                    it.copy(
                        savedPosition = set.position,
                        calibration = null,
                    )
                }
            }
            true
        }
    }

    fun clearFocusRequest() {
        state.update { it.copy(savedPosition = null) }
    }

    fun deleteRow(sessionId: Long, exercise: WorkoutExercise, position: Int, number: Int, isRecorded: Boolean) {
        save("Не удалось удалить подход") {
            val result = workouts.removeSetPosition(sessionId, exercise, position, isRecorded) ?: return@save false
            val current = state.value
            if (current.sessionId != sessionId) return@save true
            val rows = current.rows(exercise.id)
            val removed = RemovedWorkoutRow(
                exercise.id, exercise.name, position, number, result.set, rows.inputs[position],
                timerClock() + UNDO_MILLIS,
            )
            state.update {
                it.copy(
                    rowsByExercise = it.rowsByExercise + (exercise.id to rows.copy(inputs = rows.inputs - position)),
                    pendingRemovals = it.pendingRemovals + removed,
                )
            }
            scope.launch {
                delay(UNDO_MILLIS)
                state.update { it.copy(pendingRemovals = it.pendingRemovals - removed) }
            }
            true
        }
    }

    fun restoreRow(sessionId: Long, removed: RemovedWorkoutRow) {
        if (removed !in state.value.pendingRemovals || timerClock() >= removed.deadlineMillis) {
            state.update { it.copy(pendingRemovals = it.pendingRemovals - removed) }
            return
        }
        save("Не удалось вернуть подход") {
            if (!workouts.restoreSetPosition(sessionId, removed.exerciseId, removed.position, removed.set)) return@save false
            if (state.value.sessionId != sessionId) return@save true
            state.update {
                val draft = removed.draft
                val rows = it.rows(removed.exerciseId)
                it.copy(
                    rowsByExercise = if (draft == null) it.rowsByExercise else it.rowsByExercise + (
                        removed.exerciseId to rows.copy(
                            inputs = rows.inputs + (removed.position to draft),
                            resetVersions = rows.resetVersions + (
                                removed.position to ((rows.resetVersions[removed.position] ?: 0L) + 1)
                            ),
                        )
                    ),
                    pendingRemovals = it.pendingRemovals - removed,
                )
            }
            true
        }
    }

    fun openSetEditor(exercise: WorkoutExercise, number: Int, set: LoggedSet) {
        if (state.value.saving) return
        val unit = state.value.distanceUnitFor(exercise)
        val edit = WorkoutSetEdit(
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            number = number,
            position = set.position,
            input = set.result.toInput(unit, weightRecordingMethod = exercise.snapshot?.weightRecordingMethod),
            version = nextEditVersion++,
            calculatorBaseKg = set.calculatorBaseKg,
            calculatorPerSideKg = set.calculatorPerSideKg,
        )
        state.update {
            it.copy(error = null, editingSet = edit)
        }
    }

    fun openFinishWarning(warning: WorkoutFinishCheck.NeedsWarning) {
        if (state.value.saving) return
        state.update { it.copy(finishWarning = warning, error = null) }
    }

    fun dismissFinishWarning() {
        if (state.value.saving) return
        state.update { it.copy(finishWarning = null, error = null) }
    }

    fun openCancelConfirm() {
        if (state.value.saving) return
        state.update { it.copy(cancelConfirmOpen = true, error = null) }
    }

    fun dismissCancelConfirm() {
        if (state.value.saving) return
        state.update { it.copy(cancelConfirmOpen = false, error = null) }
    }

    fun changeSetEdit(field: SetInputField, text: String) {
        if (state.value.saving) return
        state.update { current ->
            val edit = current.editingSet ?: return@update current
            val updated = if (field == SetInputField.Weight) {
                edit.copy(
                    input = edit.input.change(field, text),
                    calculatorBaseKg = null,
                    calculatorPerSideKg = null,
                )
            } else {
                edit.copy(input = edit.input.change(field, text))
            }
            current.copy(editingSet = updated, error = null)
        }
    }

    fun closeSetEditor() {
        if (state.value.saving) return
        state.update { it.copy(editingSet = null, error = null) }
    }

    fun saveSetEdit(sessionId: Long) {
        val current = state.value
        if (current.sessionId != sessionId || current.saving) return
        val edit = current.editingSet ?: return
        val parsedSet = edit.input.toLoggedSet(edit.position)
        if (parsedSet == null) {
            state.update { it.copy(editingSet = edit.copy(input = edit.input.validate())) }
            return
        }
        val set = parsedSet.copy(
            calculatorBaseKg = edit.calculatorBaseKg,
            calculatorPerSideKg = edit.calculatorPerSideKg,
        )
        save("Не удалось сохранить подход") {
            if (!workouts.updateInProgressSet(sessionId, edit.exerciseId, set)) return@save false
            if (state.value.sessionId == sessionId) state.update { it.copy(editingSet = null) }
            true
        }
    }

    fun openWeightCalculatorForSetEdit(exercise: WorkoutExercise) {
        val current = state.value
        val edit = current.editingSet ?: return
        if (current.saving || exercise.type != ExerciseType.WEIGHT_AND_REPS || edit.exerciseId != exercise.id) return
        val supportsPlatesOnly = supportsPlatesOnlyMode(
            exerciseType = exercise.type,
            weightRecordingMethod = exercise.snapshot?.weightRecordingMethod,
            primaryEquipment = exercise.snapshot?.primaryEquipment ?: PrimaryEquipment.Unspecified,
        )
        val platesOnly = supportsPlatesOnly &&
            exercise.snapshot?.machineStartingResistanceMode == MachineStartingResistanceMode.PLATES_ONLY
        val variantKey = exercise.catalogVariantId ?: exercise.catalogExerciseId
        val initialBase = edit.calculatorBaseKg ?: variantKey?.let(cachedVariantCalculatorBases::get)
        val sheetState = WeightCalculatorSheetState(
            exerciseId = exercise.id,
            position = edit.position,
            isSetEdit = true,
            baseText = initialBase?.let(::formatDecimal).orEmpty(),
            perSideText = edit.calculatorPerSideKg?.let(::formatDecimal).orEmpty(),
            platesOnly = platesOnly,
            supportsPlatesOnly = supportsPlatesOnly,
            catalogVariantId = variantKey,
        )
        state.update { it.copy(weightCalculator = sheetState, error = null) }
    }

    fun openWeightCalculator(exercise: WorkoutExercise, position: Int) {
        val current = state.value
        if (current.saving || exercise.type != ExerciseType.WEIGHT_AND_REPS) return
        val supportsPlatesOnly = supportsPlatesOnlyMode(
            exerciseType = exercise.type,
            weightRecordingMethod = exercise.snapshot?.weightRecordingMethod,
            primaryEquipment = exercise.snapshot?.primaryEquipment ?: PrimaryEquipment.Unspecified,
        )
        val platesOnly = supportsPlatesOnly &&
            exercise.snapshot?.machineStartingResistanceMode == MachineStartingResistanceMode.PLATES_ONLY
        val variantKey = exercise.catalogVariantId ?: exercise.catalogExerciseId
        val existingParams = current.rows(exercise.id).calculatorParams[position]
        val initialBase = existingParams?.baseKg ?: variantKey?.let(cachedVariantCalculatorBases::get)
        val sheetState = WeightCalculatorSheetState(
            exerciseId = exercise.id,
            position = position,
            isSetEdit = false,
            baseText = initialBase?.let(::formatDecimal).orEmpty(),
            perSideText = existingParams?.perSideKg?.let(::formatDecimal).orEmpty(),
            platesOnly = platesOnly,
            supportsPlatesOnly = supportsPlatesOnly,
            catalogVariantId = variantKey,
        )
        state.update { it.copy(weightCalculator = sheetState, error = null) }
        if (existingParams == null && initialBase == null && variantKey != null) {
            scope.launch {
                val savedBase = try {
                    workouts.variantCalculatorBaseKg(variantKey)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                    null
                }
                if (savedBase != null) {
                    cachedVariantCalculatorBases[variantKey] = savedBase
                    state.update { s ->
                        val calc = s.weightCalculator ?: return@update s
                        if (calc.exerciseId == exercise.id &&
                            calc.position == position &&
                            !calc.isSetEdit &&
                            calc.baseText.isEmpty()
                        ) {
                            s.copy(weightCalculator = calc.copy(baseText = formatDecimal(savedBase)))
                        } else {
                            s
                        }
                    }
                }
            }
        }
    }

    fun closeWeightCalculator() {
        if (state.value.saving) return
        state.update { it.copy(weightCalculator = null) }
    }

    fun selectCalculatorBasePreset(presetKg: Double) {
        state.update { s ->
            val calc = s.weightCalculator ?: return@update s
            s.copy(weightCalculator = calc.copy(baseText = formatDecimal(presetKg)))
        }
    }

    fun changeCalculatorBase(text: String) {
        state.update { s ->
            val calc = s.weightCalculator ?: return@update s
            s.copy(weightCalculator = calc.copy(baseText = text))
        }
    }

    fun changeCalculatorPerSide(text: String) {
        state.update { s ->
            val calc = s.weightCalculator ?: return@update s
            s.copy(weightCalculator = calc.copy(perSideText = text))
        }
    }

    fun toggleCalculatorPlatesOnly(enabled: Boolean) {
        state.update { s ->
            val calc = s.weightCalculator ?: return@update s
            if (!calc.supportsPlatesOnly) return@update s
            s.copy(weightCalculator = calc.copy(platesOnly = enabled))
        }
    }

    fun applyWeightCalculator(sessionId: Long) {
        val current = state.value
        if (current.sessionId != sessionId || current.saving) return
        val calc = current.weightCalculator ?: return
        val mode = if (calc.platesOnly) {
            MachineStartingResistanceMode.PLATES_ONLY
        } else {
            MachineStartingResistanceMode.FULL_WEIGHT
        }
        val parsed = parseSymmetricLoadDraft(
            baseText = calc.baseText,
            perSideText = calc.perSideText,
            mode = mode,
        ) ?: return
        val weightText = formatDecimal(parsed.totalWeightKg)
        if (!calc.platesOnly && calc.catalogVariantId != null) {
            cachedVariantCalculatorBases[calc.catalogVariantId] = parsed.baseKg
        }
        state.update { s ->
            if (calc.isSetEdit) {
                val edit = s.editingSet
                if (edit != null && edit.exerciseId == calc.exerciseId && edit.position == calc.position) {
                    s.copy(
                        weightCalculator = null,
                        editingSet = edit.copy(
                            input = edit.input.change(SetInputField.Weight, weightText),
                            version = nextEditVersion++,
                            calculatorBaseKg = if (calc.platesOnly) null else parsed.baseKg,
                            calculatorPerSideKg = parsed.perSideKg,
                        ),
                    )
                } else {
                    s.copy(weightCalculator = null)
                }
            } else {
                val rows = s.rows(calc.exerciseId)
                val existing = rows.inputs[calc.position] ?: SetInput(ExerciseType.WEIGHT_AND_REPS)
                val updatedInput = existing.change(SetInputField.Weight, weightText)
                s.copy(
                    weightCalculator = null,
                    rowsByExercise = s.rowsByExercise + (
                        calc.exerciseId to rows.copy(
                            inputs = rows.inputs + (calc.position to updatedInput),
                            resetVersions = rows.resetVersions + (calc.position to ((rows.resetVersions[calc.position] ?: 0L) + 1L)),
                            calculatorParams = rows.calculatorParams + (
                                calc.position to SymmetricLoadDraftParams(
                                    baseKg = parsed.baseKg,
                                    perSideKg = parsed.perSideKg,
                                )
                            ),
                        )
                    ),
                )
            }
        }
        scope.launch {
            if (!calc.platesOnly && calc.catalogVariantId != null) {
                try {
                    workouts.saveVariantCalculatorBaseKg(calc.catalogVariantId, parsed.baseKg)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                }
            }
            if (calc.supportsPlatesOnly) {
                try {
                    workouts.updateExerciseStartingResistanceMode(sessionId, calc.exerciseId, mode)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                }
            }
        }
    }

    fun setExercisePlatesOnlyMode(sessionId: Long, exercise: WorkoutExercise, platesOnly: Boolean) {
        val current = state.value
        if (current.sessionId != sessionId || current.saving) return
        val mode = if (platesOnly) {
            MachineStartingResistanceMode.PLATES_ONLY
        } else {
            MachineStartingResistanceMode.FULL_WEIGHT
        }
        save("Не удалось обновить режим веса") {
            workouts.updateExerciseStartingResistanceMode(sessionId, exercise.id, mode)
        }
    }

    fun finish(sessionId: Long) {
        save("Не удалось завершить тренировку") {
            if (!workouts.finishWorkout(sessionId)) return@save false
            onWorkoutFinished()
            clear(
                sessionId,
                WorkoutUiState(
                    sessionId = sessionId,
                    pendingEvent = WorkoutEvent.Finished(sessionId),
                ),
            )
            true
        }
    }

    fun cancel(sessionId: Long) {
        save("Не удалось отменить тренировку") {
            if (!workouts.cancelWorkout(sessionId)) return@save false
            clear(
                sessionId,
                WorkoutUiState(
                    sessionId = sessionId,
                    pendingEvent = WorkoutEvent.Cancelled(sessionId),
                ),
            )
            true
        }
    }

    fun consumeEvent(event: WorkoutEvent) {
        state.consumePendingEvent(event, WorkoutUiState::pendingEvent) { it.copy(pendingEvent = null) }
    }

    fun clear(sessionId: Long) = clear(sessionId, WorkoutUiState())

    private fun clear(sessionId: Long, nextState: WorkoutUiState) {
        setTimerSignals.cancelWorkout(sessionId)
        val snapshot = timers
        saveTimers(snapshot.copy(
            restTimer = snapshot.restTimer?.takeUnless { it.workoutId == sessionId },
            setTimer = snapshot.setTimer?.takeUnless { it.workoutId == sessionId },
            sessionState = snapshot.sessionState?.takeUnless { it.workoutId == sessionId },
        ))
        if (state.value.sessionId == sessionId) {
            sessionJob?.cancel()
            historyRefreshJob?.cancel()
            clearCalibrationSnackbarTracking()
            val prefs = preferencesStore.preferences.value
            state.value = nextState.copy(
                restDefaultSeconds = prefs.restDefaultSeconds,
                restAutoStart = prefs.restAutoStart,
                oneRmFormula = prefs.oneRmFormula,
                loadPromptsEnabled = prefs.loadPromptsEnabled,
                durationManualMode = prefs.durationManualMode,
            )
        }
    }

    fun setDurationManualMode(manual: Boolean) {
        preferencesStore.update { it.copy(durationManualMode = manual) }
    }

    fun resetScreenState() {
        clearRestGuard()
        clearCalibrationSnackbarTracking()
        state.update {
            it.copy(
                rowsByExercise = emptyMap(),
                pendingRemovals = emptyList(),
                savedPosition = null,
                error = null,
                editingSet = null,
                finishWarning = null,
                cancelConfirmOpen = false,
                calibratedSuggestions = emptyMap(),
                calibration = null,
                calibrationSnackbar = null,
            )
        }
    }

    private fun saveTimers(snapshot: WorkoutTimersSnapshot) {
        timers = snapshot
        timerStore.save(snapshot)
    }

    private fun save(errorMessage: String, operation: suspend () -> Boolean) {
        val sessionId = state.value.sessionId
        scope.launchPersistenceSave(
            state = state,
            isBusy = { it.saving },
            onStart = { it.copy(saving = true, error = null) },
            onFailure = { if (it.sessionId == sessionId) it.copy(error = errorMessage) else it },
            onFinish = { if (it.sessionId == sessionId) it.copy(saving = false) else it },
            operation = operation,
        )
    }
}
