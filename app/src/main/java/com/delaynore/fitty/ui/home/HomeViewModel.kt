package com.delaynore.fitty.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.programs.ProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.InProgressWorkout
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.LightWeekHint
import com.delaynore.fitty.domain.LightenedSessionTarget
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.SetTimer
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekPassSnapshot
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.calculateLightenedSessionTarget
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.domain.formatRussianSetCount
import com.delaynore.fitty.domain.isWorkoutExerciseDone
import com.delaynore.fitty.domain.resolveEffectiveLightTarget
import com.delaynore.fitty.domain.restoreTrainingWeekPass
import com.delaynore.fitty.domain.suggestNextDayAfter
import com.delaynore.fitty.domain.suggestNextDayId
import com.delaynore.fitty.domain.truncateHeroTimerLabel
import com.delaynore.fitty.ui.UNDO_SNACKBAR_DURATION_MS
import com.delaynore.fitty.ui.launchPersistenceSave
import com.delaynore.fitty.ui.toLoadLampKind
import com.delaynore.fitty.ui.workout.ActiveWorkoutState
import com.delaynore.fitty.ui.workout.WorkoutUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class HomeTrainingWeekUi(
    val variant: TrainingWeekVariant,
    val proposedVariant: TrainingWeekVariant,
    val isLocked: Boolean,
    val resolvedCount: Int,
    val todoCount: Int,
    val totalCount: Int,
    val dayStatuses: Map<Long, TrainingWeekDayStatus>,
) {
    fun statusOf(dayId: Long): TrainingWeekDayStatus = dayStatuses[dayId] ?: TrainingWeekDayStatus.TODO
}

internal enum class HeroProgressSegment {
    DONE,
    CURRENT,
    UPCOMING,
}

internal enum class HeroTimerKind {
    EXERCISE,
    REST,
}

internal data class HomeHeroTimer(
    val kind: HeroTimerKind,
    val label: String,
    val displayText: String,
    val isOvertime: Boolean = false,
)

internal data class HomeActiveWorkoutHero(
    val sessionId: Long,
    val dayName: String,
    val weekVariant: WeekVariant,
    val isLightened: Boolean = false,
    val crossProgramName: String?,
    val currentExerciseIndex: Int,
    val exerciseCount: Int,
    val currentExerciseName: String?,
    val totalLoggedSets: Int,
    val formattedSetCount: String,
    val segments: List<HeroProgressSegment>,
    val setTimer: SetTimer?,
    val setTimerExerciseName: String?,
    val restDeadlineMillis: Long?,
) {
    fun timerAt(nowMillis: Long): HomeHeroTimer? = resolveHeroTimer(
        setTimer = setTimer,
        setTimerExerciseName = setTimerExerciseName,
        restDeadlineMillis = restDeadlineMillis,
        nowMillis = nowMillis,
    )
}

internal sealed interface HomeExerciseLiveBadge {
    data class Done(val text: String) : HomeExerciseLiveBadge
    data class Current(val text: String) : HomeExerciseLiveBadge
}

internal enum class ReadinessAnswer {
    NONE,
    RECOVERED,
    FATIGUED,
}

internal data class HomeExercisePreview(
    val id: Long,
    val name: String,
    val recommendedSets: Int?,
    val goal: ExerciseGoal?,
    val formattedTarget: String?,
    val isLightTarget: Boolean,
    val isLightenedTarget: Boolean = false,
    val liveBadge: HomeExerciseLiveBadge? = null,
)

internal sealed interface HomeSheet {
    data class SkipDay(
        val programId: Long,
        val dayId: Long,
        val dayName: String,
        val variant: TrainingWeekVariant,
        val willClosePass: Boolean,
        val nextPassFirstDayName: String,
    ) : HomeSheet

    data class LockedWeek(
        val programId: Long,
        val variant: TrainingWeekVariant,
        val resolvedCount: Int,
        val todoCount: Int,
        val totalCount: Int,
        val hasActiveWorkout: Boolean,
        val isActiveWorkoutInCurrentProgram: Boolean,
    ) : HomeSheet

    data class ConfirmEndWeekEarly(
        val programId: Long,
        val variant: TrainingWeekVariant,
        val todoCount: Int,
    ) : HomeSheet

    data class CancelWorkout(
        val workoutId: Long,
        val dayName: String,
        val weekVariant: WeekVariant,
        val isLightened: Boolean = false,
        val loggedSetCount: Int,
        val runningTimerKind: HeroTimerKind?,
    ) : HomeSheet
}

internal data class HomeUndoBanner(
    val key: Long,
    val programId: Long,
    val message: String,
    val snapshot: TrainingWeekPassSnapshot,
    val restoreDayId: Long?,
)

internal data class HomeUiState(
    val loading: Boolean = true,
    val program: TrainingProgram? = null,
    val trainingWeek: HomeTrainingWeekUi? = null,
    val readinessCheckInEnabled: Boolean = true,
    val readinessAnswer: ReadinessAnswer = ReadinessAnswer.NONE,
    val selectedLighteningMode: SessionLighteningMode? = null,
    val inProgressWorkout: InProgressWorkout? = null,
    val activeWorkoutHero: HomeActiveWorkoutHero? = null,
    val runningDayId: Long? = null,
    val selectedDayId: Long? = null,
    val suggestedDayId: Long? = null,
    val selectedDayExercises: List<HomeExercisePreview> = emptyList(),
    val starting: Boolean = false,
    val updatingPass: Boolean = false,
    val error: String? = null,
    val sheet: HomeSheet? = null,
    val undoBanner: HomeUndoBanner? = null,
    val pendingEvent: HomeEvent? = null,
) {
    val busy: Boolean
        get() = starting || updatingPass

    val showReadinessCheckIn: Boolean
        get() = readinessCheckInEnabled && program != null && inProgressWorkout == null

    val activeDayId: Long?
        get() = program?.days?.firstOrNull { it.id == selectedDayId }?.id
            ?: suggestedDayId
            ?: program?.days?.firstOrNull()?.id

    val selectedDay: TrainingDay?
        get() = program?.days?.firstOrNull { it.id == activeDayId }

    val selectedDayStatus: TrainingWeekDayStatus?
        get() = activeDayId?.let { trainingWeek?.statusOf(it) }

    val isLightWeek: Boolean
        get() = trainingWeek?.variant == TrainingWeekVariant.LIGHT

    val isActiveWorkoutInCurrentProgram: Boolean
        get() = inProgressWorkout != null &&
            program != null &&
            inProgressWorkout.matchesProgram(program.id, program.name)

    val isViewingActiveWorkoutDay: Boolean
        get() = inProgressWorkout != null && runningDayId != null && activeDayId == runningDayId
}

private data class SelectionAnchor(
    val programId: Long?,
    val alternatingWeeks: Boolean,
    val passDayStatuses: Map<Long, TrainingWeekDayStatus>?,
    val passProposedVariant: TrainingWeekVariant?,
    val passLastResolvedDayId: Long?,
    val latestCompletedWorkoutId: Long?,
    val activeWorkoutId: Long?,
)

private data class HomeUpstream(
    val program: TrainingProgram?,
    val pass: TrainingWeekPass?,
    val inProgressWorkout: InProgressWorkout?,
    val activeSession: WorkoutSession?,
    val activeWorkoutState: WorkoutUiState?,
    val history: List<WorkoutSummary>,
    val readinessCheckInEnabled: Boolean,
    val anchor: SelectionAnchor,
)

private sealed interface LocalHomeSheet {
    data class SkipDay(val programId: Long, val dayId: Long) : LocalHomeSheet
    data class LockedWeek(val programId: Long) : LocalHomeSheet
    data class ConfirmEndWeekEarly(val programId: Long) : LocalHomeSheet
    data class CancelWorkout(val workoutId: Long) : LocalHomeSheet
}

private data class LocalHomeState(
    val ui: HomeUiState = HomeUiState(),
    val validSelectionAnchors: Set<SelectionAnchor> = emptySet(),
    val localSheet: LocalHomeSheet? = null,
    val undoBanner: HomeUndoBanner? = null,
    val readinessAnswer: ReadinessAnswer = ReadinessAnswer.NONE,
    val readinessLighteningMode: SessionLighteningMode? = null,
)

internal sealed interface HomeEvent { data class OpenWorkout(val id: Long) : HomeEvent }

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeViewModel(
    private val programs: ProgramsRepository,
    private val workouts: WorkoutsRepository,
    private val activeWorkout: ActiveWorkoutState? = null,
    private val preferencesStore: WorkoutPreferencesStore? = null,
    private val onWorkoutCancelled: (Long) -> Unit = { id -> activeWorkout?.clear(id) },
) : ViewModel() {
    private val localState = MutableStateFlow(LocalHomeState())
    private var nextUndoKey: Long = 1L
    private var undoExpiryJob: Job? = null
    private var hasObservedUpstream: Boolean = false
    private var lastObservedProgramId: Long? = null
    private var lastObservedCompletedWorkoutId: Long? = null

    private val homeProgramWithPass = programs.homeProgram.flatMapLatest { program ->
        if (program != null && program.alternatingWeeks) {
            programs.observeTrainingWeekPass(program.id).map { pass -> program to pass }
        } else {
            flowOf(program to null)
        }
    }

    private val inProgressWithSession = workouts.inProgressWorkout
        .onEach { inProgress ->
            if (inProgress != null && activeWorkout != null && activeWorkout.uiState.value.sessionId != inProgress.id) {
                activeWorkout.open(inProgress.id)
            }
        }
        .flatMapLatest { inProgress ->
            if (inProgress != null) {
                workouts.observeWorkout(inProgress.id).map { session -> inProgress to session }
            } else {
                flowOf(null to null)
            }
        }

    private val activeWorkoutUiFlow = activeWorkout?.uiState ?: flowOf(null)
    private val readinessEnabledFlow = preferencesStore?.preferences?.map { it.readinessCheckInEnabled }
        ?: flowOf(WorkoutPreferences().readinessCheckInEnabled)

    private val upstream: StateFlow<HomeUpstream?> = combine(
        homeProgramWithPass,
        inProgressWithSession,
        activeWorkoutUiFlow,
        workouts.history,
        readinessEnabledFlow,
    ) { (program, pass), (workout, session), workoutUiState, history, readinessEnabled ->
        HomeUpstream(
            program = program,
            pass = pass,
            inProgressWorkout = workout,
            activeSession = session,
            activeWorkoutState = workoutUiState,
            history = history,
            readinessCheckInEnabled = readinessEnabled,
            anchor = buildSelectionAnchor(program, pass, history, workout?.id),
        )
    }.onEach { source ->
        val programId = source.program?.id
        val completedId = source.anchor.latestCompletedWorkoutId
        val programChanged = hasObservedUpstream && programId != lastObservedProgramId
        val workoutCompleted = hasObservedUpstream && completedId != lastObservedCompletedWorkoutId
        val alternatingOff = source.program?.alternatingWeeks != true
        val hasActiveWorkout = source.inProgressWorkout != null
        hasObservedUpstream = true
        lastObservedProgramId = programId
        lastObservedCompletedWorkoutId = completedId

        if (programChanged || alternatingOff || hasActiveWorkout || workoutCompleted) {
            clearUndoSlot()
        }
        if (programChanged || alternatingOff) {
            localState.update { state ->
                if (state.localSheet is LocalHomeSheet.CancelWorkout) state else state.copy(localSheet = null)
            }
        }
        if (programChanged || hasActiveWorkout || !source.readinessCheckInEnabled) {
            localState.update { state ->
                if (state.readinessAnswer != ReadinessAnswer.NONE || state.readinessLighteningMode != null) {
                    state.copy(readinessAnswer = ReadinessAnswer.NONE, readinessLighteningMode = null)
                } else {
                    state
                }
            }
        }
        if (!hasActiveWorkout) {
            localState.update { state ->
                if (state.localSheet is LocalHomeSheet.CancelWorkout) state.copy(localSheet = null) else state
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), null)

    val uiState: StateFlow<HomeUiState> = combine(upstream, localState) { source, local ->
        if (source == null) {
            return@combine local.ui.copy(loading = true)
        }
        val program = source.program
        val workout = source.inProgressWorkout
        val pass = source.pass
        val manualDayId = local.ui.selectedDayId?.takeIf { source.anchor in local.validSelectionAnchors }
        val trainingWeek = if (program != null && program.alternatingWeeks && pass != null) {
            val dayIds = program.days.map { it.id }
            HomeTrainingWeekUi(
                variant = pass.variant,
                proposedVariant = pass.proposedVariant,
                isLocked = pass.isLocked(dayIds, hasActiveWorkout = workout != null),
                resolvedCount = pass.resolvedCount(dayIds),
                todoCount = pass.todoCount(dayIds),
                totalCount = dayIds.size,
                dayStatuses = dayIds.associateWith { pass.statusOf(it) },
            )
        } else {
            null
        }
        val nowMillis = nowMillis()
        val hero = workout?.let { active ->
            buildActiveWorkoutHero(
                inProgress = active,
                session = source.activeSession,
                activeWorkoutState = source.activeWorkoutState,
                homeProgram = program,
            )
        }
        val runningDayId = resolveRunningDayId(program, workout)
        val suggestedDayId = suggestDefaultDayId(program, pass, source.history, runningDayId)
        val activeDayId = program?.days?.firstOrNull { it.id == manualDayId }?.id
            ?: suggestedDayId
            ?: program?.days?.firstOrNull()?.id
        val selectedDay = program?.days?.firstOrNull { it.id == activeDayId }
        val isActiveWorkoutInCurrentProgram =
            workout != null && program != null && workout.matchesProgram(program.id, program.name)
        val isViewingActiveWorkoutDay = workout != null && runningDayId != null && activeDayId == runningDayId
        val useLightTargets = trainingWeek?.variant == TrainingWeekVariant.LIGHT
        val readinessEnabled = source.readinessCheckInEnabled
        val readinessAnswer = if (readinessEnabled && program != null && workout == null) {
            local.readinessAnswer
        } else {
            ReadinessAnswer.NONE
        }
        val selectedLighteningMode = if (readinessAnswer == ReadinessAnswer.FATIGUED) {
            local.readinessLighteningMode
        } else {
            null
        }
        val exercises = if (isViewingActiveWorkoutDay && source.activeSession != null) {
            resolveActiveSessionExercises(
                session = source.activeSession,
                currentExerciseIndex = hero?.currentExerciseIndex ?: 0,
            )
        } else {
            selectedDay?.exercises.orEmpty().map { exercise ->
                resolvePreviewExercise(
                    exercise = exercise,
                    program = program,
                    useLightTargets = useLightTargets,
                    lighteningMode = selectedLighteningMode,
                )
            }
        }
        val resolvedSheet = resolveSheet(
            localSheet = local.localSheet,
            program = program,
            trainingWeek = trainingWeek,
            hero = hero,
            hasActiveWorkout = workout != null,
            isActiveWorkoutInCurrentProgram = isActiveWorkoutInCurrentProgram,
            nowMillis = nowMillis,
        )
        val visibleUndo = local.undoBanner?.takeIf {
            program != null && program.alternatingWeeks && it.programId == program.id && workout == null
        }
        local.ui.copy(
            loading = false,
            program = program,
            trainingWeek = trainingWeek,
            readinessCheckInEnabled = readinessEnabled,
            readinessAnswer = readinessAnswer,
            selectedLighteningMode = selectedLighteningMode,
            inProgressWorkout = workout,
            activeWorkoutHero = hero,
            runningDayId = runningDayId,
            selectedDayId = manualDayId,
            suggestedDayId = suggestedDayId,
            selectedDayExercises = exercises,
            sheet = resolvedSheet,
            undoBanner = visibleUndo,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun nowMillis(): Long = activeWorkout?.setTimerNowMillis() ?: 0L

    fun expireRestTimer(deadlineMillis: Long) {
        activeWorkout?.expireRestTimer(deadlineMillis)
    }

    fun selectDay(dayId: Long?) {
        val anchor = upstream.value?.anchor
        localState.update {
            it.copy(
                ui = it.ui.copy(selectedDayId = dayId, error = null),
                validSelectionAnchors = if (dayId != null && anchor != null) setOf(anchor) else emptySet(),
            )
        }
    }

    fun selectWeekVariant(variant: TrainingWeekVariant) {
        val current = uiState.value
        val program = current.program ?: return
        val week = current.trainingWeek ?: return
        if (week.isLocked || week.variant == variant) return
        clearUndoSlot()
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.ui.busy },
            onStart = { it.copy(ui = it.ui.copy(updatingPass = true, error = null), undoBanner = null) },
            onFailure = { it.copy(ui = it.ui.copy(error = "Не удалось сменить вариант недели")) },
            onFinish = { it.copy(ui = it.ui.copy(updatingPass = false)) },
            operation = { programs.selectWeekVariant(program.id, variant) },
        )
    }

    fun openSkipDaySheet() {
        val current = uiState.value
        val program = current.program ?: return
        val week = current.trainingWeek ?: return
        val day = current.selectedDay ?: return
        if (current.inProgressWorkout != null) return
        if (week.statusOf(day.id) != TrainingWeekDayStatus.TODO) return
        localState.update {
            it.copy(
                ui = it.ui.copy(error = null),
                localSheet = LocalHomeSheet.SkipDay(programId = program.id, dayId = day.id),
            )
        }
    }

    fun openLockedWeekSheet() {
        val current = uiState.value
        val program = current.program ?: return
        val week = current.trainingWeek ?: return
        if (!week.isLocked) return
        localState.update {
            it.copy(
                ui = it.ui.copy(error = null),
                localSheet = LocalHomeSheet.LockedWeek(programId = program.id),
            )
        }
    }

    fun openConfirmEndWeekEarly() {
        val current = uiState.value
        val program = current.program ?: return
        val week = current.trainingWeek ?: return
        if (current.inProgressWorkout != null || week.resolvedCount == 0) return
        localState.update {
            it.copy(
                ui = it.ui.copy(error = null),
                localSheet = LocalHomeSheet.ConfirmEndWeekEarly(programId = program.id),
            )
        }
    }

    fun openCancelWorkoutSheet() {
        val workoutId = uiState.value.inProgressWorkout?.id ?: return
        localState.update {
            it.copy(
                ui = it.ui.copy(error = null),
                localSheet = LocalHomeSheet.CancelWorkout(workoutId = workoutId),
            )
        }
    }

    fun dismissSheet() {
        localState.update {
            it.copy(
                ui = it.ui.copy(error = null),
                localSheet = null,
            )
        }
    }

    fun confirmSkipDay() {
        val current = uiState.value
        val skipSheet = current.sheet as? HomeSheet.SkipDay ?: return
        if (current.inProgressWorkout != null) return
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.ui.busy },
            onStart = { it.copy(ui = it.ui.copy(updatingPass = true, error = null)) },
            onFailure = { it.copy(ui = it.ui.copy(error = "Не удалось пропустить день")) },
            onFinish = { it.copy(ui = it.ui.copy(updatingPass = false)) },
            operation = {
                val snapshot = programs.skipTrainingDay(skipSheet.programId, skipSheet.dayId)
                    ?: return@launchPersistenceSave false
                showUndoBanner(
                    programId = skipSheet.programId,
                    message = "${skipSheet.dayName} пропущен в этой неделе",
                    snapshot = snapshot,
                    restoreDayId = skipSheet.dayId,
                )
                true
            },
        )
    }

    fun confirmEndWeekEarly() {
        val current = uiState.value
        val confirmSheet = current.sheet as? HomeSheet.ConfirmEndWeekEarly ?: return
        if (current.inProgressWorkout != null) return
        val restoreDayId = current.activeDayId
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.ui.busy },
            onStart = { it.copy(ui = it.ui.copy(updatingPass = true, error = null)) },
            onFailure = { it.copy(ui = it.ui.copy(error = "Не удалось завершить неделю досрочно")) },
            onFinish = { it.copy(ui = it.ui.copy(updatingPass = false)) },
            operation = {
                val snapshot = programs.endTrainingWeekEarly(confirmSheet.programId)
                    ?: return@launchPersistenceSave false
                showUndoBanner(
                    programId = confirmSheet.programId,
                    message = "${confirmSheet.variant.toLoadLampKind().label} завершена досрочно",
                    snapshot = snapshot,
                    restoreDayId = restoreDayId,
                )
                true
            },
        )
    }

    fun confirmCancelWorkout() {
        val cancelSheet = uiState.value.sheet as? HomeSheet.CancelWorkout ?: return
        changeWorkout("Не удалось отменить тренировку") {
            if (!workouts.cancelWorkout(cancelSheet.workoutId)) return@changeWorkout false
            onWorkoutCancelled(cancelSheet.workoutId)
            localState.update { it.copy(localSheet = null) }
            true
        }
    }

    fun restoreSkippedDay() {
        val current = uiState.value
        val program = current.program ?: return
        val week = current.trainingWeek ?: return
        val day = current.selectedDay ?: return
        if (current.inProgressWorkout != null) return
        if (week.statusOf(day.id) != TrainingWeekDayStatus.SKIPPED) return
        val currentSource = upstream.value
        val currentAnchor = currentSource?.anchor
        val currentPass = currentSource?.pass
        val dayIds = program.days.map { it.id }
        val expectedPass = currentPass?.restoreSkippedDay(day.id, dayIds, hasActiveWorkout = false)
        val expectedAnchor = currentAnchor?.let { anchor ->
            if (expectedPass != null) {
                anchor.copy(
                    passDayStatuses = expectedPass.dayStatuses,
                    passProposedVariant = expectedPass.proposedVariant,
                    passLastResolvedDayId = expectedPass.lastResolvedDayId,
                )
            } else {
                anchor
            }
        }
        clearUndoSlot()
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.ui.busy },
            onStart = { it.copy(ui = it.ui.copy(updatingPass = true, error = null), undoBanner = null) },
            onFailure = { it.copy(ui = it.ui.copy(error = "Не удалось вернуть день в неделю")) },
            onFinish = { it.copy(ui = it.ui.copy(updatingPass = false)) },
            operation = {
                if (!programs.restoreSkippedTrainingDay(program.id, day.id)) {
                    return@launchPersistenceSave false
                }
                localState.update {
                    it.copy(
                        ui = it.ui.copy(selectedDayId = day.id),
                        validSelectionAnchors = setOfNotNull(currentAnchor, expectedAnchor),
                        undoBanner = null,
                    )
                }
                true
            },
        )
    }

    fun undo() {
        val current = uiState.value
        val undo = current.undoBanner ?: return
        val program = current.program?.takeIf { it.id == undo.programId } ?: return
        if (current.inProgressWorkout != null) return
        val currentSource = upstream.value
        val currentAnchor = currentSource?.anchor
        val restoredPass = restoreTrainingWeekPass(undo.snapshot, program.days.map { it.id })
        val expectedAnchor = currentAnchor?.copy(
            passDayStatuses = restoredPass.dayStatuses,
            passProposedVariant = restoredPass.proposedVariant,
            passLastResolvedDayId = restoredPass.lastResolvedDayId,
        )
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.ui.busy },
            onStart = { it.copy(ui = it.ui.copy(updatingPass = true, error = null)) },
            onFailure = { it.copy(ui = it.ui.copy(error = "Не удалось отменить действие")) },
            onFinish = { it.copy(ui = it.ui.copy(updatingPass = false)) },
            operation = {
                if (!programs.restoreTrainingWeekPass(undo.programId, undo.snapshot)) {
                    return@launchPersistenceSave false
                }
                undoExpiryJob?.cancel()
                undoExpiryJob = null
                localState.update { state ->
                    val restoreDayId = undo.restoreDayId?.takeIf { id -> program.days.any { it.id == id } }
                    state.copy(
                        ui = state.ui.copy(selectedDayId = restoreDayId),
                        validSelectionAnchors = if (restoreDayId != null) {
                            setOfNotNull(currentAnchor, expectedAnchor)
                        } else {
                            emptySet()
                        },
                        undoBanner = state.undoBanner?.takeUnless { it.key == undo.key },
                    )
                }
                true
            },
        )
    }

    fun selectReadinessRecovered() {
        val current = uiState.value
        if (!current.showReadinessCheckIn) return
        localState.update {
            it.copy(
                readinessAnswer = ReadinessAnswer.RECOVERED,
                readinessLighteningMode = null,
            )
        }
    }

    fun selectReadinessFatigued() {
        val current = uiState.value
        if (!current.showReadinessCheckIn) return
        localState.update { state ->
            state.copy(
                readinessAnswer = ReadinessAnswer.FATIGUED,
                readinessLighteningMode = state.readinessLighteningMode ?: SessionLighteningMode.FEWER_SETS,
            )
        }
    }

    fun selectLighteningMode(mode: SessionLighteningMode) {
        val current = uiState.value
        if (!current.showReadinessCheckIn) return
        localState.update {
            it.copy(
                readinessAnswer = ReadinessAnswer.FATIGUED,
                readinessLighteningMode = mode,
            )
        }
    }

    fun resetReadinessCheckIn() {
        localState.update {
            it.copy(
                readinessAnswer = ReadinessAnswer.NONE,
                readinessLighteningMode = null,
            )
        }
    }

    fun startWorkout() {
        val current = uiState.value
        val program = current.program ?: return
        val dayId = current.activeDayId ?: return
        val weekVariant = if (program.alternatingWeeks) current.trainingWeek?.variant else null
        val lighteningMode = current.selectedLighteningMode
        changeWorkout("Не удалось начать тренировку") {
            val sessionId = workouts.startWorkout(
                dayId = dayId,
                weekVariant = weekVariant,
                activeLighteningMode = lighteningMode,
            ) ?: return@changeWorkout false
            undoExpiryJob?.cancel()
            undoExpiryJob = null
            localState.update {
                it.copy(
                    ui = it.ui.copy(pendingEvent = HomeEvent.OpenWorkout(sessionId)),
                    localSheet = null,
                    undoBanner = null,
                    readinessAnswer = ReadinessAnswer.NONE,
                    readinessLighteningMode = null,
                )
            }
            true
        }
    }

    fun consumeEvent(event: HomeEvent) {
        localState.update { current ->
            if (current.ui.pendingEvent == event) current.copy(ui = current.ui.copy(pendingEvent = null)) else current
        }
    }

    private fun showUndoBanner(
        programId: Long,
        message: String,
        snapshot: TrainingWeekPassSnapshot,
        restoreDayId: Long?,
    ) {
        val undoKey = nextUndoKey++
        undoExpiryJob?.cancel()
        localState.update {
            it.copy(
                ui = it.ui.copy(selectedDayId = null),
                validSelectionAnchors = emptySet(),
                localSheet = null,
                undoBanner = HomeUndoBanner(
                    key = undoKey,
                    programId = programId,
                    message = message,
                    snapshot = snapshot,
                    restoreDayId = restoreDayId,
                ),
            )
        }
        undoExpiryJob = viewModelScope.launch {
            delay(UNDO_SNACKBAR_DURATION_MS)
            localState.update { current ->
                if (current.undoBanner?.key == undoKey) current.copy(undoBanner = null) else current
            }
        }
    }

    private fun clearUndoSlot() {
        undoExpiryJob?.cancel()
        undoExpiryJob = null
        localState.update { current ->
            if (current.undoBanner != null) current.copy(undoBanner = null) else current
        }
    }

    private fun changeWorkout(failureMessage: String, change: suspend () -> Boolean) {
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.ui.busy },
            onStart = { it.copy(ui = it.ui.copy(starting = true, error = null)) },
            onFailure = { it.copy(ui = it.ui.copy(error = failureMessage)) },
            onFinish = { it.copy(ui = it.ui.copy(starting = false)) },
            operation = change,
        )
    }
}

internal fun resolveHeroTimer(
    setTimer: SetTimer?,
    setTimerExerciseName: String?,
    restDeadlineMillis: Long?,
    nowMillis: Long,
): HomeHeroTimer? {
    if (setTimer != null && setTimer.stoppedAtMillis == null && setTimerExerciseName != null) {
        val readout = setTimer.readout(nowMillis)
        val label = if (readout.isOvertime) "ЦЕЛЬ ✓" else truncateHeroTimerLabel(setTimerExerciseName)
        return HomeHeroTimer(
            kind = HeroTimerKind.EXERCISE,
            label = label,
            displayText = readout.displayText,
            isOvertime = readout.isOvertime,
        )
    }
    if (restDeadlineMillis != null) {
        val remainingMillis = (restDeadlineMillis - nowMillis).coerceAtLeast(0L)
        if (remainingMillis > 0L) {
            val remainingSeconds = ((remainingMillis + 999L) / 1_000L).toInt()
            return HomeHeroTimer(
                kind = HeroTimerKind.REST,
                label = "ОТДЫХ",
                displayText = formatMinSec(remainingSeconds),
                isOvertime = false,
            )
        }
    }
    return null
}

private fun buildActiveWorkoutHero(
    inProgress: InProgressWorkout,
    session: WorkoutSession?,
    activeWorkoutState: WorkoutUiState?,
    homeProgram: TrainingProgram?,
): HomeActiveWorkoutHero {
    val exercises = session?.exercises.orEmpty()
    val matchingWorkoutUi = activeWorkoutState?.takeIf { it.sessionId == inProgress.id }
    val rawIndex = matchingWorkoutUi?.exerciseIndex ?: 0
    val clampedIndex = if (exercises.isNotEmpty()) rawIndex.coerceIn(0, exercises.lastIndex) else 0
    val totalLoggedSets = session?.exercises?.sumOf { it.sets.size } ?: inProgress.setCount
    val activeLighteningMode = session?.summary?.activeLighteningMode ?: inProgress.activeLighteningMode
    val isLightened = (session?.summary?.isLightened == true) ||
        inProgress.isLightened ||
        activeLighteningMode != null
    val segments = exercises.mapIndexed { idx, exercise ->
        val effectivePlannedSets = calculateLightenedSessionTarget(exercise, activeLighteningMode).sets
        when {
            isWorkoutExerciseDone(exercise, effectivePlannedSets) -> HeroProgressSegment.DONE
            idx == clampedIndex -> HeroProgressSegment.CURRENT
            else -> HeroProgressSegment.UPCOMING
        }
    }
    val isSameProgram = homeProgram != null && inProgress.matchesProgram(homeProgram.id, homeProgram.name)
    val crossProgramName = inProgress.programName.takeIf { !isSameProgram && it.isNotBlank() }

    val candidateSetTimer = matchingWorkoutUi?.setTimer?.takeIf {
        it.workoutId == inProgress.id && it.stoppedAtMillis == null
    }
    val timerExercise = candidateSetTimer?.let { timer ->
        exercises.firstOrNull { exercise ->
            timer.matches(exercise) &&
                timer.position !in exercise.removedPositions &&
                exercise.sets.none { it.position == timer.position }
        }
    }
    val activeSetTimer = candidateSetTimer.takeIf { timerExercise != null }
    val restDeadlineMillis = matchingWorkoutUi?.restDeadlineMillis
    return HomeActiveWorkoutHero(
        sessionId = inProgress.id,
        dayName = session?.summary?.dayName ?: inProgress.dayName,
        weekVariant = session?.summary?.weekVariant ?: inProgress.weekVariant,
        isLightened = isLightened,
        crossProgramName = crossProgramName,
        currentExerciseIndex = clampedIndex,
        exerciseCount = exercises.size,
        currentExerciseName = exercises.getOrNull(clampedIndex)?.name,
        totalLoggedSets = totalLoggedSets,
        formattedSetCount = formatRussianSetCount(totalLoggedSets),
        segments = segments,
        setTimer = activeSetTimer,
        setTimerExerciseName = timerExercise?.name,
        restDeadlineMillis = restDeadlineMillis,
    )
}

private fun resolveRunningDayId(
    program: TrainingProgram?,
    inProgress: InProgressWorkout?,
): Long? {
    if (program == null || inProgress == null) return null
    if (!inProgress.matchesProgram(program.id, program.name)) return null
    val recordedDayId = inProgress.trainingDayId
    if (recordedDayId != null) {
        return program.days.firstOrNull { it.id == recordedDayId }?.id
    }
    return program.days.firstOrNull { it.name == inProgress.dayName }?.id
}

private fun resolveActiveSessionExercises(
    session: WorkoutSession,
    currentExerciseIndex: Int,
): List<HomeExercisePreview> {
    val clampedIndex = if (session.exercises.isNotEmpty()) {
        currentExerciseIndex.coerceIn(0, session.exercises.lastIndex)
    } else {
        0
    }
    val isLight = session.summary.weekVariant == WeekVariant.LIGHT
    val activeLighteningMode = session.summary.activeLighteningMode
    return session.exercises.mapIndexed { idx, exercise ->
        val effectiveTarget = calculateLightenedSessionTarget(exercise, activeLighteningMode)
        val logged = exercise.sets.size
        val planned = effectiveTarget.sets?.takeIf { it > 0 }
        val done = isWorkoutExerciseDone(exercise, effectiveTarget.sets)
        val isCurrent = idx == clampedIndex && !done
        val badge = when {
            done -> HomeExerciseLiveBadge.Done(if (planned != null) "$logged/$planned ✓" else "$logged ✓")
            isCurrent -> HomeExerciseLiveBadge.Current(if (planned != null) "$logged/$planned · сейчас" else "$logged · сейчас")
            else -> null
        }
        val formattedTarget = if (activeLighteningMode != null) {
            formatLightenedRecommendation(effectiveTarget)
        } else {
            formatRecommendation(exercise.recommendedSets, exercise.goal)
        }
        HomeExercisePreview(
            id = exercise.id,
            name = exercise.name,
            recommendedSets = effectiveTarget.sets,
            goal = effectiveTarget.goal,
            formattedTarget = formattedTarget,
            isLightTarget = isLight,
            isLightenedTarget = activeLighteningMode != null,
            liveBadge = badge,
        )
    }
}

private fun resolveSheet(
    localSheet: LocalHomeSheet?,
    program: TrainingProgram?,
    trainingWeek: HomeTrainingWeekUi?,
    hero: HomeActiveWorkoutHero?,
    hasActiveWorkout: Boolean,
    isActiveWorkoutInCurrentProgram: Boolean,
    nowMillis: Long,
): HomeSheet? {
    if (localSheet == null) return null
    if (localSheet is LocalHomeSheet.CancelWorkout) {
        val activeHero = hero?.takeIf { it.sessionId == localSheet.workoutId } ?: return null
        return HomeSheet.CancelWorkout(
            workoutId = activeHero.sessionId,
            dayName = activeHero.dayName,
            weekVariant = activeHero.weekVariant,
            isLightened = activeHero.isLightened,
            loggedSetCount = activeHero.totalLoggedSets,
            runningTimerKind = activeHero.timerAt(nowMillis)?.kind,
        )
    }
    if (program == null || trainingWeek == null) return null
    return when (localSheet) {
        is LocalHomeSheet.SkipDay -> {
            if (hasActiveWorkout || localSheet.programId != program.id) return null
            val day = program.days.firstOrNull { it.id == localSheet.dayId } ?: return null
            if (trainingWeek.statusOf(day.id) != TrainingWeekDayStatus.TODO) return null
            HomeSheet.SkipDay(
                programId = program.id,
                dayId = day.id,
                dayName = day.name,
                variant = trainingWeek.variant,
                willClosePass = trainingWeek.todoCount == 1,
                nextPassFirstDayName = program.days.firstOrNull()?.name.orEmpty(),
            )
        }
        is LocalHomeSheet.LockedWeek -> {
            if (localSheet.programId != program.id || !trainingWeek.isLocked) return null
            HomeSheet.LockedWeek(
                programId = program.id,
                variant = trainingWeek.variant,
                resolvedCount = trainingWeek.resolvedCount,
                todoCount = trainingWeek.todoCount,
                totalCount = trainingWeek.totalCount,
                hasActiveWorkout = hasActiveWorkout,
                isActiveWorkoutInCurrentProgram = isActiveWorkoutInCurrentProgram,
            )
        }
        is LocalHomeSheet.ConfirmEndWeekEarly -> {
            if (hasActiveWorkout || localSheet.programId != program.id || trainingWeek.resolvedCount == 0) {
                return null
            }
            HomeSheet.ConfirmEndWeekEarly(
                programId = program.id,
                variant = trainingWeek.variant,
                todoCount = trainingWeek.todoCount,
            )
        }
        is LocalHomeSheet.CancelWorkout -> null
    }
}

private fun buildSelectionAnchor(
    program: TrainingProgram?,
    pass: TrainingWeekPass?,
    history: List<WorkoutSummary>,
    activeWorkoutId: Long?,
): SelectionAnchor {
    val latestCompletedId = program?.let { activeProgram ->
        latestCompletedSummaryForProgram(activeProgram, history)?.id
    }
    return SelectionAnchor(
        programId = program?.id,
        alternatingWeeks = program?.alternatingWeeks == true,
        passDayStatuses = pass?.dayStatuses,
        passProposedVariant = pass?.proposedVariant,
        passLastResolvedDayId = pass?.lastResolvedDayId,
        latestCompletedWorkoutId = latestCompletedId,
        activeWorkoutId = activeWorkoutId,
    )
}

private fun suggestDefaultDayId(
    program: TrainingProgram?,
    pass: TrainingWeekPass?,
    history: List<WorkoutSummary>,
    runningDayId: Long?,
): Long? {
    if (program == null || program.days.isEmpty()) return null
    if (runningDayId != null && program.days.any { it.id == runningDayId }) {
        return runningDayId
    }
    val dayIds = program.days.map { it.id }
    if (program.alternatingWeeks && pass != null) {
        return suggestNextDayId(dayIds, pass)
    }
    val dayIdSet = dayIds.toSet()
    val lastCompletedDayId = latestCompletedSummaryForProgram(program, history)?.let { summary ->
        summary.trainingDayId?.takeIf { it in dayIdSet }
            ?: program.days.firstOrNull { it.name == summary.dayName }?.id
    }
    return suggestNextDayAfter(dayIds, lastCompletedDayId)
}

private fun latestCompletedSummaryForProgram(
    program: TrainingProgram,
    history: List<WorkoutSummary>,
): WorkoutSummary? = history
    .filter { it.matchesProgram(program.id, program.name) }
    .maxWithOrNull(compareBy<WorkoutSummary> { it.finishedAtMillis ?: Long.MIN_VALUE }.thenBy { it.id })

private fun resolvePreviewExercise(
    exercise: TrainingExercise,
    program: TrainingProgram?,
    useLightTargets: Boolean,
    lighteningMode: SessionLighteningMode?,
): HomeExercisePreview {
    val (baseSets, baseGoal) = if (useLightTargets && program != null) {
        val target = resolveEffectiveLightTarget(
            type = exercise.type,
            heavySets = exercise.recommendedSets,
            heavyGoal = exercise.goal,
            lightWeekRule = program.lightWeekRule,
            progressionEnabled = exercise.progressionEnabled,
            lightManualOverride = exercise.lightManualOverride,
            lightSets = exercise.lightRecommendedSets,
            lightGoal = exercise.lightGoal,
        )
        target.sets to target.goal
    } else {
        exercise.recommendedSets to exercise.goal
    }
    if (lighteningMode != null) {
        val lightened = calculateLightenedSessionTarget(
            type = exercise.type,
            plannedSets = baseSets,
            plannedGoal = baseGoal,
            mode = lighteningMode,
        )
        return HomeExercisePreview(
            id = exercise.id,
            name = exercise.name,
            recommendedSets = lightened.sets,
            goal = lightened.goal,
            formattedTarget = formatLightenedRecommendation(lightened),
            isLightTarget = useLightTargets,
            isLightenedTarget = true,
        )
    }
    return HomeExercisePreview(
        id = exercise.id,
        name = exercise.name,
        recommendedSets = baseSets,
        goal = baseGoal,
        formattedTarget = formatRecommendation(baseSets, baseGoal),
        isLightTarget = useLightTargets,
        isLightenedTarget = false,
    )
}

private fun formatLightenedRecommendation(target: LightenedSessionTarget): String? {
    val base = formatRecommendation(target.sets, target.goal)
    val hintSuffix = when (target.hint) {
        LightWeekHint.LOWER_WEIGHT_BY_FEEL -> "легче вес"
        LightWeekHint.EASIER_BY_FEEL -> "легче"
        null -> null
    }
    return when {
        base != null && hintSuffix != null -> "$base · $hintSuffix"
        base != null -> base
        target.hint == LightWeekHint.EASIER_BY_FEEL -> "Легче"
        target.hint == LightWeekHint.LOWER_WEIGHT_BY_FEEL -> "Легче вес"
        else -> null
    }
}
