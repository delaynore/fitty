package com.delaynore.fitty.ui.programs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.exercises.ExerciseCatalogRepository
import com.delaynore.fitty.data.programs.ProgramSelection
import com.delaynore.fitty.data.programs.ProgramsRepository
import com.delaynore.fitty.data.workouts.InProgressWorkout
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.ProgramMovementCoverage
import com.delaynore.fitty.domain.calculateProgramMovementCoverage
import com.delaynore.fitty.ui.consumePendingEvent
import com.delaynore.fitty.ui.launchPersistenceSave
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

internal data class ProgramSwitchConfirmation(
    val programId: Long,
    val programName: String,
    val activeWorkoutProgramName: String,
    val activeWorkoutDayName: String,
)

internal data class ProgramDeleteConfirmation(
    val programId: Long,
    val programName: String,
    val dayCount: Int,
    val exerciseCount: Int,
    val completedWorkoutsCount: Int,
    val nextActiveProgramName: String?,
    val hasRunningWorkout: Boolean,
)

internal data class ProgramsUiState(
    val programs: List<ProgramSelection>? = null,
    val movementCoverageByProgramId: Map<Long, ProgramMovementCoverage> = emptyMap(),
    val inProgressWorkout: InProgressWorkout? = null,
    val expandedProgramIds: Set<Long> = emptySet(),
    val switchConfirmation: ProgramSwitchConfirmation? = null,
    val deleteConfirmation: ProgramDeleteConfirmation? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val pendingEvent: ProgramsEvent? = null,
)

internal sealed interface ProgramsEvent {
    data object ProgramSelected : ProgramsEvent
}

internal class ProgramsViewModel(
    private val programs: ProgramsRepository,
    private val workouts: WorkoutsRepository,
    private val exercises: ExerciseCatalogRepository,
) : ViewModel() {
    private val localState = MutableStateFlow(ProgramsUiState())
    private var latestPrograms: List<ProgramSelection> = emptyList()
    private var latestInProgress: InProgressWorkout? = null
    private var latestHistory: List<WorkoutSummary> = emptyList()

    val uiState = combine(
        programs.allPrograms,
        exercises.exercises,
        workouts.inProgressWorkout,
        workouts.history,
        localState,
    ) { list, catalogExercises, inProgress, history, local ->
        latestPrograms = list
        latestInProgress = inProgress
        latestHistory = history
        val validIds = list.mapTo(HashSet()) { it.id }
        val coverage = list.associate { program ->
            program.id to calculateProgramMovementCoverage(program.days, catalogExercises)
        }
        local.copy(
            programs = list,
            movementCoverageByProgramId = coverage,
            inProgressWorkout = inProgress,
            expandedProgramIds = local.expandedProgramIds.intersect(validIds),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgramsUiState())

    fun toggleExpanded(programId: Long) {
        localState.update { state ->
            val updated = if (programId in state.expandedProgramIds) {
                state.expandedProgramIds - programId
            } else {
                state.expandedProgramIds + programId
            }
            state.copy(expandedProgramIds = updated)
        }
    }

    fun selectProgram(id: Long) {
        if (localState.value.busy) return
        val target = latestPrograms.firstOrNull { it.id == id } ?: return
        if (target.selected) {
            localState.update { it.copy(error = null, pendingEvent = ProgramsEvent.ProgramSelected) }
            return
        }
        val running = latestInProgress
        if (running != null) {
            localState.update {
                it.copy(
                    error = null,
                    switchConfirmation = ProgramSwitchConfirmation(
                        programId = target.id,
                        programName = target.name,
                        activeWorkoutProgramName = running.programName,
                        activeWorkoutDayName = running.dayName,
                    ),
                )
            }
            return
        }
        performSelectProgram(id)
    }

    fun confirmSwitchProgram() {
        val confirmation = localState.value.switchConfirmation ?: return
        localState.update { it.copy(switchConfirmation = null) }
        performSelectProgram(confirmation.programId)
    }

    fun dismissSwitchConfirmation() {
        if (localState.value.busy) return
        localState.update { it.copy(switchConfirmation = null) }
    }

    fun requestDeleteProgram(id: Long) {
        if (localState.value.busy) return
        val target = latestPrograms.firstOrNull { it.id == id } ?: return
        val dayCount = target.days.size
        val exerciseCount = target.days.sumOf { it.exercises.size }
        val completedCount = latestHistory.count { it.matchesProgram(target.id, target.name) }
        val nextActive = if (target.selected) {
            latestPrograms.firstOrNull { it.id != target.id }?.name
        } else {
            null
        }
        val hasRunning = latestInProgress?.matchesProgram(target.id, target.name) == true
        localState.update {
            it.copy(
                error = null,
                deleteConfirmation = ProgramDeleteConfirmation(
                    programId = target.id,
                    programName = target.name,
                    dayCount = dayCount,
                    exerciseCount = exerciseCount,
                    completedWorkoutsCount = completedCount,
                    nextActiveProgramName = nextActive,
                    hasRunningWorkout = hasRunning,
                ),
            )
        }
    }

    fun confirmDeleteProgram() {
        val confirmation = localState.value.deleteConfirmation ?: return
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.busy },
            onStart = { it.copy(busy = true, error = null) },
            onFailure = { it.copy(error = "Не удалось удалить программу") },
            onFinish = { it.copy(busy = false) },
        ) {
            programs.deleteProgram(confirmation.programId)
            localState.update {
                it.copy(
                    deleteConfirmation = null,
                    expandedProgramIds = it.expandedProgramIds - confirmation.programId,
                )
            }
            true
        }
    }

    fun dismissDeleteConfirmation() {
        if (localState.value.busy) return
        localState.update { it.copy(deleteConfirmation = null) }
    }

    fun consumeEvent(event: ProgramsEvent) {
        localState.consumePendingEvent(event, ProgramsUiState::pendingEvent) { it.copy(pendingEvent = null) }
    }

    private fun performSelectProgram(id: Long) {
        viewModelScope.launchPersistenceSave(
            state = localState,
            isBusy = { it.busy },
            onStart = { it.copy(busy = true, error = null) },
            onFailure = { it.copy(error = "Не удалось выбрать программу") },
            onFinish = { it.copy(busy = false) },
        ) {
            programs.selectProgram(id)
            localState.update { it.copy(pendingEvent = ProgramsEvent.ProgramSelected) }
            true
        }
    }
}
