package com.delaynore.fitty.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.WorkoutSummaryDisplay
import com.delaynore.fitty.domain.buildWorkoutSummaryDisplay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

internal data class WorkoutSummaryUiState(
    val workoutId: Long,
    val loaded: Boolean = false,
    val summary: WorkoutSummaryDisplay? = null,
)

internal class WorkoutSummaryViewModel(
    workoutId: Long,
    workouts: WorkoutsRepository,
) : ViewModel() {
    val uiState: StateFlow<WorkoutSummaryUiState> = workouts.observeWorkout(workoutId)
        .map { session ->
            val finished = session?.takeIf { it.summary.finishedAtMillis != null }
            val previousComparable = if (finished != null && !finished.summary.isLightened) {
                workouts.recentComparableNormalWorkouts(workoutId, limit = 1).firstOrNull()
            } else {
                null
            }
            WorkoutSummaryUiState(
                workoutId = workoutId,
                loaded = true,
                summary = finished?.let { buildWorkoutSummaryDisplay(it, previousComparable) },
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = WorkoutSummaryUiState(workoutId = workoutId),
        )
}
