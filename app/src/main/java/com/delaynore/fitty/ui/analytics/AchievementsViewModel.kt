package com.delaynore.fitty.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.AchievementsOverview
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.buildAchievementsOverview
import com.delaynore.fitty.domain.calendarWeekStart
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId

internal data class AchievementsUiState(
    val isLoading: Boolean = true,
    val overview: AchievementsOverview? = null,
    val zoneId: ZoneId = ZoneId.systemDefault(),
)

internal class AchievementsViewModel(
    workouts: WorkoutsRepository,
    oneRmFormula: Flow<OneRmFormula> = flowOf(OneRmFormula.DEFAULT),
    private val weekSelection: AnalyticsWeekSelection = AnalyticsWeekSelection(),
    private val today: () -> LocalDate = LocalDate::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    bodyMeasurements: BodyMeasurementsRepository? = null,
) : ViewModel() {
    val uiState: StateFlow<AchievementsUiState> = combine(
        workouts.completedWorkouts,
        oneRmFormula,
        weekSelection.selectedWeekStart,
        bodyMeasurements?.entries ?: flowOf(emptyList()),
    ) { completedWorkouts, formula, chosenWeekStart, measurements ->
        val currentDate = today()
        val currentZone = zoneId()
        val currentWeekStart = calendarWeekStart(currentDate)
        val effectiveWeekStart = chosenWeekStart
            ?.let(::calendarWeekStart)
            ?.takeIf { !it.isAfter(currentWeekStart) }
            ?: currentWeekStart
        val overview = buildAchievementsOverview(
            completed = completedWorkouts,
            oneRmFormula = formula,
            selectedWeekStart = effectiveWeekStart,
            today = currentDate,
            zoneId = currentZone,
            measurements = measurements,
        )
        AchievementsUiState(
            isLoading = false,
            overview = overview,
            zoneId = currentZone,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AchievementsUiState(zoneId = zoneId()),
    )
}
