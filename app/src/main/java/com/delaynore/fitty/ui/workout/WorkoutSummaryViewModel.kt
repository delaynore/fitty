package com.delaynore.fitty.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.AchievementCelebrationMarkersStore
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.WorkoutSummaryAchievements
import com.delaynore.fitty.domain.WorkoutSummaryDisplay
import com.delaynore.fitty.domain.buildWorkoutSummaryAchievements
import com.delaynore.fitty.domain.buildWorkoutSummaryDisplay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId

internal data class WorkoutSummaryUiState(
    val workoutId: Long,
    val loaded: Boolean = false,
    val summary: WorkoutSummaryDisplay? = null,
    val achievements: WorkoutSummaryAchievements = WorkoutSummaryAchievements.EMPTY,
)

internal class WorkoutSummaryViewModel(
    workoutId: Long,
    workouts: WorkoutsRepository,
    preferencesStore: WorkoutPreferencesStore? = null,
    achievementMarkers: AchievementCelebrationMarkersStore? = null,
    today: () -> LocalDate = { LocalDate.now() },
    zoneId: () -> ZoneId = { ZoneId.systemDefault() },
) : ViewModel() {
    private val preferencesFlow = preferencesStore?.preferences ?: flowOf(WorkoutPreferences())
    private val cutoffFlow = achievementMarkers?.historyCutoff ?: flowOf(null)

    val uiState: StateFlow<WorkoutSummaryUiState> = combine(
        workouts.observeWorkout(workoutId),
        workouts.completedWorkouts,
        preferencesFlow,
        cutoffFlow,
    ) { session, completed, prefs, cutoff ->
        val finished = session?.takeIf { it.summary.finishedAtMillis != null }
        val previousComparable = if (finished != null && !finished.summary.isLightened) {
            workouts.recentComparableNormalWorkouts(workoutId, limit = 1).firstOrNull()
        } else {
            null
        }
        val achievements = if (finished != null) {
            buildWorkoutSummaryAchievements(
                completed = completed,
                target = finished,
                oneRmFormula = prefs.oneRmFormula,
                today = today(),
                zoneId = zoneId(),
                historyCutoff = cutoff,
                celebrateAchievementsEnabled = prefs.celebrateAchievementsEnabled,
            )
        } else {
            WorkoutSummaryAchievements.EMPTY
        }
        WorkoutSummaryUiState(
            workoutId = workoutId,
            loaded = true,
            summary = finished?.let { buildWorkoutSummaryDisplay(it, previousComparable) },
            achievements = achievements,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutSummaryUiState(workoutId = workoutId),
    )
}
