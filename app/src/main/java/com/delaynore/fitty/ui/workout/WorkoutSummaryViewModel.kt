package com.delaynore.fitty.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.AchievementCelebrationStore
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.WorkoutSummaryAchievements
import com.delaynore.fitty.domain.WorkoutSummaryDisplay
import com.delaynore.fitty.domain.buildWorkoutSummaryAchievements
import com.delaynore.fitty.domain.buildWorkoutSummaryDisplay
import java.time.ZoneId
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

internal data class WorkoutSummaryUiState(
    val workoutId: Long,
    val loaded: Boolean = false,
    val summary: WorkoutSummaryDisplay? = null,
    val achievements: WorkoutSummaryAchievements? = null,
    val celebrateAchievements: Boolean = true,
)

internal class WorkoutSummaryViewModel(
    workoutId: Long,
    workouts: WorkoutsRepository,
    preferencesStore: WorkoutPreferencesStore,
    celebrationStore: AchievementCelebrationStore,
    zoneId: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {
    val uiState: StateFlow<WorkoutSummaryUiState> = combine(
        workouts.observeWorkout(workoutId),
        workouts.completedWorkouts,
        preferencesStore.preferences,
        celebrationStore.markers,
    ) { session, completedWorkouts, preferences, markers ->
        val finished = session?.takeIf { it.summary.finishedAtMillis != null }
        val previousComparable = if (finished != null && !finished.summary.isLightened) {
            workouts.recentComparableNormalWorkouts(workoutId, limit = 1).firstOrNull()
        } else {
            null
        }
        val achievements = finished?.let {
            buildWorkoutSummaryAchievements(
                session = it,
                completedSessions = completedWorkouts,
                oneRmFormula = preferences.oneRmFormula,
                celebrationMarkers = markers,
                zoneId = zoneId,
            )
        }
        val prExerciseIds = if (finished != null && achievements != null && !achievements.isEmpty) {
            achievements.prExerciseIds(finished)
        } else {
            emptySet()
        }
        WorkoutSummaryUiState(
            workoutId = workoutId,
            loaded = true,
            summary = finished?.let {
                buildWorkoutSummaryDisplay(
                    session = it,
                    previousComparable = previousComparable,
                    prExerciseIds = prExerciseIds,
                )
            },
            achievements = achievements?.takeUnless { it.isEmpty },
            celebrateAchievements = preferences.celebrateAchievements,
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = WorkoutSummaryUiState(workoutId = workoutId),
        )
}
