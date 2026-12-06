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
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.domain.resolveEffectiveLightTarget
import com.delaynore.fitty.domain.suggestNextDayAfter
import com.delaynore.fitty.domain.suggestNextDayId
import com.delaynore.fitty.ui.launchPersistenceSave
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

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

internal data class HomeUiState(
    val loading: Boolean = true,
    val program: TrainingProgram? = null,
    val trainingWeek: HomeTrainingWeekUi? = null,
    val inProgressWorkout: InProgressWorkout? = null,
    val selectedDayId: Long? = null,
    val suggestedDayId: Long? = null,
    val selectedDayExercises: List<HomeExercisePreview> = emptyList(),
    val starting: Boolean = false,
    val error: String? = null,
    val confirmingCancelWorkoutId: Long? = null,
    val pendingEvent: HomeEvent? = null,
) {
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

private data class LocalHomeState(
    val ui: HomeUiState = HomeUiState(),
    val selectionAnchor: SelectionAnchor? = null,
    val updatingWeekVariant: Boolean = false,
)

internal sealed interface HomeEvent { data class OpenWorkout(val id: Long) : HomeEvent }

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeViewModel(
    private val programs: ProgramsRepository,
    private val workouts: WorkoutsRepository,
    private val onWorkoutCancelled: (Long) -> Unit,
) : ViewModel() {
    private val localState = MutableStateFlow(LocalHomeState())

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), null)

    val uiState: StateFlow<HomeUiState> = combine(upstream, localState) { source, local ->
        if (source == null) {
            return@combine local.ui.copy(loading = true)
        }
        val program = source.program
        val workout = source.inProgressWorkout
        val pass = source.pass
        val manualDayId = local.ui.selectedDayId?.takeIf { local.selectionAnchor == source.anchor }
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
        local.ui.copy(
            loading = false,
            program = program,
            trainingWeek = trainingWeek,
            inProgressWorkout = workout,
            selectedDayId = manualDayId,
            suggestedDayId = suggestedDayId,
            selectedDayExercises = exercises,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun selectDay(dayId: Long?) {
        val anchor = upstream.value?.anchor
        localState.update {
            it.copy(
                ui = it.ui.copy(selectedDayId = dayId, error = null),
                selectionAnchor = anchor,
            )
        }
    }

    fun selectWeekVariant(variant: TrainingWeekVariant) {
        val current = uiState.value
        val program = current.program ?: return
        val week = current.trainingWeek ?: return
        if (week.isLocked || week.variant == variant) return
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.updatingWeekVariant || it.ui.starting },
            onStart = { it.copy(updatingWeekVariant = true, ui = it.ui.copy(error = null)) },
            onFailure = { it.copy(ui = it.ui.copy(error = "Не удалось сменить вариант недели")) },
            onFinish = { it.copy(updatingWeekVariant = false) },
            operation = { programs.selectWeekVariant(program.id, variant) },
        )
    }

    fun startWorkout() {
        val current = uiState.value
        val program = current.program ?: return
        val dayId = current.activeDayId ?: return
        val weekVariant = if (program.alternatingWeeks) current.trainingWeek?.variant else null
        changeWorkout("Не удалось начать тренировку") {
            val sessionId = workouts.startWorkout(dayId, weekVariant) ?: return@changeWorkout false
            localState.update { it.copy(ui = it.ui.copy(pendingEvent = HomeEvent.OpenWorkout(sessionId))) }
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

    private fun changeWorkout(failureMessage: String, change: suspend () -> Boolean) {
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.ui.starting },
            onStart = { it.copy(ui = it.ui.copy(starting = true, error = null)) },
            onFailure = { it.copy(ui = it.ui.copy(error = failureMessage)) },
            onFinish = { it.copy(ui = it.ui.copy(starting = false)) },
            operation = change,
        )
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
