package com.delaynore.fitty.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.AchievementCelebrationMarkersStore
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyWeightLoadIncrease
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.calculateTonnageTotals
import com.delaynore.fitty.domain.compareBodyWeightLoad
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
    val tonnage: TonnageComparison? = null,
    val tonnageMode: TonnageDisplayMode = TonnageDisplayMode.BOTH,
    val bodyWeightLoadIncreases: Map<Long, BodyWeightLoadIncrease> = emptyMap(),
)

internal class WorkoutSummaryViewModel(
    workoutId: Long,
    workouts: WorkoutsRepository,
    preferencesStore: WorkoutPreferencesStore? = null,
    achievementMarkers: AchievementCelebrationMarkersStore? = null,
    today: () -> LocalDate = { LocalDate.now() },
    zoneId: () -> ZoneId = { ZoneId.systemDefault() },
    bodyMeasurements: BodyMeasurementsRepository? = null,
) : ViewModel() {
    private val preferencesFlow = preferencesStore?.preferences ?: flowOf(WorkoutPreferences())
    private val cutoffFlow = achievementMarkers?.historyCutoff ?: flowOf(null)
    private var initialEstimatedRecordIds: Set<String>? = null

    val uiState: StateFlow<WorkoutSummaryUiState> = combine(
        workouts.observeWorkout(workoutId),
        workouts.completedWorkouts,
        preferencesFlow,
        cutoffFlow,
        bodyMeasurements?.entries ?: flowOf(emptyList()),
    ) { session, completed, prefs, cutoff, measurements ->
        val finished = session?.takeIf { it.summary.finishedAtMillis != null }
        val previousComparable = if (finished != null && !finished.summary.isLightened) {
            workouts.recentComparableNormalWorkouts(workoutId, limit = 1).firstOrNull()
        } else {
            null
        }
        val achievements = if (finished != null && completed.any { it.summary.id == workoutId }) {
            buildWorkoutSummaryAchievements(
                completed = completed,
                target = finished,
                oneRmFormula = prefs.oneRmFormula,
                today = today(),
                zoneId = zoneId(),
                historyCutoff = cutoff,
                celebrateAchievementsEnabled = prefs.celebrateAchievementsEnabled,
                measurements = measurements,
            ).let { calculated ->
                val eligibleIds = initialEstimatedRecordIds ?: calculated.cards
                    .filter { it.isEstimatedRecord }
                    .mapTo(hashSetOf()) { it.id }
                    .also { initialEstimatedRecordIds = it }
                calculated.copy(
                    shouldCelebrate = calculated.shouldCelebrate && calculated.cards.any {
                        !it.isEstimatedRecord || it.id in eligibleIds
                    },
                )
            }
        } else {
            WorkoutSummaryAchievements.EMPTY
        }
        WorkoutSummaryUiState(
            workoutId = workoutId,
            loaded = true,
            summary = finished?.let { buildWorkoutSummaryDisplay(it, previousComparable) },
            achievements = achievements,
            tonnage = finished?.let {
                TonnageComparison(
                    current = calculateTonnageTotals(listOf(it), measurements),
                    previous = previousComparable?.let { prior -> calculateTonnageTotals(listOf(prior), measurements) },
                )
            },
            tonnageMode = prefs.tonnageDisplayMode,
            bodyWeightLoadIncreases = finished?.let {
                compareBodyWeightLoad(it, previousComparable, measurements)
            }.orEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutSummaryUiState(workoutId = workoutId),
    )
}
