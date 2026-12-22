package com.delaynore.fitty.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.AchievementsTileSummary
import com.delaynore.fitty.domain.MuscleLoadLevel
import com.delaynore.fitty.domain.MuscleMapRatingSummary
import com.delaynore.fitty.domain.MuscleMapZone
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.WeeklyBalanceSummary
import com.delaynore.fitty.domain.WeeklyLoadSummary
import com.delaynore.fitty.domain.buildAchievementsOverview
import com.delaynore.fitty.domain.calculateMuscleMapRating
import com.delaynore.fitty.domain.calculateWeeklyBalanceSummary
import com.delaynore.fitty.domain.calculateWeeklyLoadSummary
import com.delaynore.fitty.domain.calendarWeekStart
import com.delaynore.fitty.domain.toZoneLoads
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId

internal enum class AnalyticsMode {
    WEEK,
    DYNAMICS,
}

internal data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val hasCompletedWorkouts: Boolean = false,
    val mode: AnalyticsMode = AnalyticsMode.WEEK,
    val selectedWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    val currentWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    val weeklySummary: WeeklyLoadSummary? = null,
    val weeklyBalance: WeeklyBalanceSummary? = null,
    val muscleMapZones: Map<MuscleMapZone, MuscleLoadLevel> = emptyMap(),
    val muscleMapRating: MuscleMapRatingSummary? = null,
    val achievementsTile: AchievementsTileSummary = AchievementsTileSummary(),
) {
    val canGoNextWeek: Boolean
        get() = selectedWeekStart.isBefore(currentWeekStart)
}

internal class AnalyticsViewModel(
    workouts: WorkoutsRepository,
    private val weekSelection: AnalyticsWeekSelection = AnalyticsWeekSelection(),
    private val oneRmFormula: Flow<OneRmFormula> = flowOf(OneRmFormula.DEFAULT),
    private val today: () -> LocalDate = LocalDate::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    private val selectedMode = MutableStateFlow(AnalyticsMode.WEEK)

    val uiState: StateFlow<AnalyticsUiState> = combine(
        workouts.completedWorkouts,
        selectedMode,
        weekSelection.selectedWeekStart,
        oneRmFormula,
    ) { completedWorkouts, mode, chosenWeekStart, formula ->
        val currentDate = today()
        val currentZone = zoneId()
        val currentWeekStart = calendarWeekStart(currentDate)
        val effectiveWeekStart = resolveEffectiveWeekStart(chosenWeekStart, currentWeekStart)
        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = completedWorkouts,
            weekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
        )
        val hasCompleted = completedWorkouts.any { session ->
            session.exercises.any { exercise -> exercise.sets.any { it.result.isValid() } }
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
        AnalyticsUiState(
            isLoading = false,
            hasCompletedWorkouts = hasCompleted,
            mode = mode,
            selectedWeekStart = effectiveWeekStart,
            currentWeekStart = currentWeekStart,
            weeklySummary = summary,
            weeklyBalance = weeklyBalance,
            muscleMapZones = muscleMapRating.toZoneLoads(),
            muscleMapRating = muscleMapRating,
            achievementsTile = achievementsTile,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AnalyticsUiState(
            selectedWeekStart = calendarWeekStart(today()),
            currentWeekStart = calendarWeekStart(today()),
        ),
    )

    fun selectMode(mode: AnalyticsMode) {
        selectedMode.value = mode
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
