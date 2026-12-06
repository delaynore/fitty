package com.delaynore.fitty.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.programs.ProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.InProgressWorkout
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekPassSnapshot
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.domain.resolveEffectiveLightTarget
import com.delaynore.fitty.domain.restoreTrainingWeekPass
import com.delaynore.fitty.domain.suggestNextDayAfter
import com.delaynore.fitty.domain.suggestNextDayId
import com.delaynore.fitty.ui.UNDO_SNACKBAR_DURATION_MS
import com.delaynore.fitty.ui.launchPersistenceSave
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

internal data class HomeExercisePreview(
    val id: Long,
    val name: String,
    val recommendedSets: Int?,
    val goal: ExerciseGoal?,
    val formattedTarget: String?,
    val isLightTarget: Boolean,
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
    ) : HomeSheet

    data class ConfirmEndWeekEarly(
        val programId: Long,
        val variant: TrainingWeekVariant,
        val todoCount: Int,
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
    val inProgressWorkout: InProgressWorkout? = null,
    val selectedDayId: Long? = null,
    val suggestedDayId: Long? = null,
    val selectedDayExercises: List<HomeExercisePreview> = emptyList(),
    val starting: Boolean = false,
    val updatingPass: Boolean = false,
    val error: String? = null,
    val confirmingCancelWorkoutId: Long? = null,
    val sheet: HomeSheet? = null,
    val undoBanner: HomeUndoBanner? = null,
    val pendingEvent: HomeEvent? = null,
) {
    val busy: Boolean
        get() = starting || updatingPass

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
}

private data class SelectionAnchor(
    val programId: Long?,
    val alternatingWeeks: Boolean,
    val passDayStatuses: Map<Long, TrainingWeekDayStatus>?,
    val passProposedVariant: TrainingWeekVariant?,
    val passLastResolvedDayId: Long?,
    val latestCompletedWorkoutId: Long?,
)

private data class HomeUpstream(
    val program: TrainingProgram?,
    val pass: TrainingWeekPass?,
    val inProgressWorkout: InProgressWorkout?,
    val history: List<WorkoutSummary>,
    val anchor: SelectionAnchor,
)

private sealed interface LocalHomeSheet {
    data class SkipDay(val programId: Long, val dayId: Long) : LocalHomeSheet
    data class LockedWeek(val programId: Long) : LocalHomeSheet
    data class ConfirmEndWeekEarly(val programId: Long) : LocalHomeSheet
}

private data class LocalHomeState(
    val ui: HomeUiState = HomeUiState(),
    val validSelectionAnchors: Set<SelectionAnchor> = emptySet(),
    val localSheet: LocalHomeSheet? = null,
    val undoBanner: HomeUndoBanner? = null,
)

internal sealed interface HomeEvent { data class OpenWorkout(val id: Long) : HomeEvent }

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeViewModel(
    private val programs: ProgramsRepository,
    private val workouts: WorkoutsRepository,
    private val onWorkoutCancelled: (Long) -> Unit,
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

    private val upstream: StateFlow<HomeUpstream?> = combine(
        homeProgramWithPass,
        workouts.inProgressWorkout,
        workouts.history,
    ) { (program, pass), workout, history ->
        HomeUpstream(
            program = program,
            pass = pass,
            inProgressWorkout = workout,
            history = history,
            anchor = buildSelectionAnchor(program, pass, history),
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
            localState.update { it.copy(localSheet = null) }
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
        val suggestedDayId = suggestDefaultDayId(program, pass, source.history)
        val activeDayId = program?.days?.firstOrNull { it.id == manualDayId }?.id
            ?: suggestedDayId
            ?: program?.days?.firstOrNull()?.id
        val selectedDay = program?.days?.firstOrNull { it.id == activeDayId }
        val useLightTargets = trainingWeek?.variant == TrainingWeekVariant.LIGHT
        val exercises = selectedDay?.exercises.orEmpty().map { exercise ->
            resolvePreviewExercise(
                exercise = exercise,
                program = program,
                useLightTargets = useLightTargets,
            )
        }
        val resolvedSheet = resolveSheet(
            localSheet = local.localSheet,
            program = program,
            trainingWeek = trainingWeek,
            hasActiveWorkout = workout != null,
        )
        val visibleUndo = local.undoBanner?.takeIf {
            program != null && program.alternatingWeeks && it.programId == program.id && workout == null
        }
        local.ui.copy(
            loading = false,
            program = program,
            trainingWeek = trainingWeek,
            inProgressWorkout = workout,
            selectedDayId = manualDayId,
            suggestedDayId = suggestedDayId,
            selectedDayExercises = exercises,
            sheet = resolvedSheet,
            undoBanner = visibleUndo,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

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
                    message = "${trainingWeekLabel(confirmSheet.variant)} завершена досрочно",
                    snapshot = snapshot,
                    restoreDayId = restoreDayId,
                )
                true
            },
        )
    }

    fun dismissUndo() {
        clearUndoSlot()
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

    fun startWorkout() {
        val current = uiState.value
        val program = current.program ?: return
        val dayId = current.activeDayId ?: return
        val weekVariant = if (program.alternatingWeeks) current.trainingWeek?.variant else null
        changeWorkout("Не удалось начать тренировку") {
            val sessionId = workouts.startWorkout(dayId, weekVariant) ?: return@changeWorkout false
            undoExpiryJob?.cancel()
            undoExpiryJob = null
            localState.update {
                it.copy(
                    ui = it.ui.copy(pendingEvent = HomeEvent.OpenWorkout(sessionId)),
                    localSheet = null,
                    undoBanner = null,
                )
            }
            true
        }
    }

    fun confirmCancelWorkout(id: Long) {
        localState.update { it.copy(ui = it.ui.copy(confirmingCancelWorkoutId = id, error = null)) }
    }

    fun dismissCancelWorkout() {
        localState.update { it.copy(ui = it.ui.copy(confirmingCancelWorkoutId = null, error = null)) }
    }

    fun cancelWorkout(id: Long) {
        changeWorkout("Не удалось отменить тренировку") {
            if (!workouts.cancelWorkout(id)) return@changeWorkout false
            onWorkoutCancelled(id)
            localState.update { it.copy(ui = it.ui.copy(confirmingCancelWorkoutId = null)) }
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

internal fun trainingWeekLabel(variant: TrainingWeekVariant): String = when (variant) {
    TrainingWeekVariant.HEAVY -> "Тяжёлая неделя"
    TrainingWeekVariant.LIGHT -> "Лёгкая неделя"
}

private fun resolveSheet(
    localSheet: LocalHomeSheet?,
    program: TrainingProgram?,
    trainingWeek: HomeTrainingWeekUi?,
    hasActiveWorkout: Boolean,
): HomeSheet? {
    if (localSheet == null || program == null || trainingWeek == null) return null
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
    }
}

private fun buildSelectionAnchor(
    program: TrainingProgram?,
    pass: TrainingWeekPass?,
    history: List<WorkoutSummary>,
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
    )
}

private fun suggestDefaultDayId(
    program: TrainingProgram?,
    pass: TrainingWeekPass?,
    history: List<WorkoutSummary>,
): Long? {
    if (program == null || program.days.isEmpty()) return null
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
): HomeExercisePreview {
    if (useLightTargets && program != null) {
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
        return HomeExercisePreview(
            id = exercise.id,
            name = exercise.name,
            recommendedSets = target.sets,
            goal = target.goal,
            formattedTarget = formatRecommendation(target.sets, target.goal),
            isLightTarget = true,
        )
    }
    return HomeExercisePreview(
        id = exercise.id,
        name = exercise.name,
        recommendedSets = exercise.recommendedSets,
        goal = exercise.goal,
        formattedTarget = formatRecommendation(exercise.recommendedSets, exercise.goal),
        isLightTarget = false,
    )
}
