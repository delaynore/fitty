package com.delaynore.fitty.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.calculateTonnageTotals
import com.delaynore.fitty.domain.HistoryCalendarMonthState
import com.delaynore.fitty.domain.HistoryViewMode
import com.delaynore.fitty.domain.HistoryWorkoutComparator
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.buildHistoryCalendarMonth
import com.delaynore.fitty.domain.latestWorkoutDateInMonth
import com.delaynore.fitty.domain.reconcileCalendarSelection
import com.delaynore.fitty.domain.resolveHistoryCalendarRange
import com.delaynore.fitty.domain.workoutCompletionDate
import com.delaynore.fitty.ui.consumePendingEvent
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

internal sealed interface HistoryEvent {
    data class ResetScrollToTop(val token: Long) : HistoryEvent
}

internal data class HistoryUiState(
    val history: List<WorkoutSummary>? = null,
    val mode: HistoryViewMode = HistoryViewMode.CALENDAR,
    val calendar: HistoryCalendarMonthState? = null,
    val pendingEvent: HistoryEvent? = null,
    val monthlyTonnage: TonnageComparison? = null,
    val tonnageMode: TonnageDisplayMode = TonnageDisplayMode.BOTH,
)

private data class CalendarSelection(
    val displayedMonth: YearMonth? = null,
    val selectedDate: LocalDate? = null,
)

internal class HistoryViewModel(
    workouts: WorkoutsRepository,
    private val preferencesStore: WorkoutPreferencesStore,
    private val today: () -> LocalDate = LocalDate::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
    bodyMeasurements: BodyMeasurementsRepository? = null,
) : ViewModel() {
    private val selection = MutableStateFlow(CalendarSelection())
    private val pendingEvent = MutableStateFlow<HistoryEvent?>(null)
    private var knownIds: Set<Long>? = null
    private var nextResetToken = 0L

    private val completedHistory = workouts.history
        .map { raw -> raw.filter { it.finishedAtMillis != null } }
        .onEach(::reconcileHistoryUpdate)

    private val tonnageByMonth = if (bodyMeasurements == null) {
        flowOf(emptyMap())
    } else {
        combine(workouts.completedWorkouts, bodyMeasurements.entries) { sessions, measurements ->
            val currentZone = zoneId()
            sessions.groupBy { session ->
                workoutCompletionDate(session.summary, currentZone)?.let(YearMonth::from)
            }.mapValues { (_, monthSessions) -> calculateTonnageTotals(monthSessions, measurements) }
        }
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        completedHistory,
        preferencesStore.preferences,
        tonnageByMonth,
        selection,
        pendingEvent,
    ) { history, prefs, tonnage, sel, event ->
        val currentToday = today()
        val currentZone = zoneId()
        val displayedMonth = sel.displayedMonth ?: YearMonth.from(currentToday)
        val selectedDate = if (sel.displayedMonth == null) {
            latestWorkoutDateInMonth(history, displayedMonth, currentZone)
        } else {
            sel.selectedDate
        }
        HistoryUiState(
            history = history,
            mode = prefs.historyViewMode,
            tonnageMode = prefs.tonnageDisplayMode,
            monthlyTonnage = tonnage[displayedMonth]?.let {
                TonnageComparison(it, tonnage[displayedMonth.minusMonths(1)])
            },
            calendar = buildHistoryCalendarMonth(
                history = history,
                displayedMonth = displayedMonth,
                selectedDate = selectedDate,
                today = currentToday,
                zoneId = currentZone,
            ),
            pendingEvent = event,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState(mode = preferencesStore.preferences.value.historyViewMode),
    )

    private fun reconcileHistoryUpdate(history: List<WorkoutSummary>) {
        val currentToday = today()
        val currentZone = zoneId()
        val previousIds = knownIds
        val currentIds = history.mapTo(HashSet(history.size)) { it.id }
        knownIds = currentIds

        if (previousIds == null) {
            val currentMonth = YearMonth.from(currentToday)
            selection.value = CalendarSelection(
                displayedMonth = currentMonth,
                selectedDate = latestWorkoutDateInMonth(history, currentMonth, currentZone),
            )
            return
        }

        val newestAdded = history
            .filter { it.id !in previousIds }
            .sortedWith(HistoryWorkoutComparator)
            .firstOrNull()

        if (newestAdded != null) {
            val completionDate = workoutCompletionDate(newestAdded, currentZone) ?: currentToday
            selection.value = CalendarSelection(
                displayedMonth = YearMonth.from(completionDate),
                selectedDate = completionDate,
            )
            nextResetToken += 1L
            pendingEvent.value = HistoryEvent.ResetScrollToTop(nextResetToken)
            return
        }

        selection.update { current ->
            val currentMonth = current.displayedMonth ?: YearMonth.from(currentToday)
            val (reconciledMonth, reconciledDate) = reconcileCalendarSelection(
                displayedMonth = currentMonth,
                selectedDate = current.selectedDate,
                history = history,
                today = currentToday,
                zoneId = currentZone,
            )
            CalendarSelection(displayedMonth = reconciledMonth, selectedDate = reconciledDate)
        }
    }

    fun selectMode(mode: HistoryViewMode) {
        if (preferencesStore.preferences.value.historyViewMode == mode) return
        preferencesStore.update { it.copy(historyViewMode = mode) }
    }

    fun selectDate(date: LocalDate) {
        val calendar = uiState.value.calendar ?: return
        if (YearMonth.from(date) != calendar.displayedMonth) return
        val cell = calendar.cells.firstOrNull { it.date == date }
        if (cell?.marker == null) return
        selection.update { it.copy(displayedMonth = calendar.displayedMonth, selectedDate = date) }
    }

    fun selectMonth(month: YearMonth) {
        val history = uiState.value.history ?: return
        val currentToday = today()
        val currentZone = zoneId()
        val range = resolveHistoryCalendarRange(history, currentToday, currentZone)
        val targetMonth = month.coerceIn(range.minMonth, range.maxMonth)
        val targetDate = latestWorkoutDateInMonth(history, targetMonth, currentZone)
        selection.value = CalendarSelection(displayedMonth = targetMonth, selectedDate = targetDate)
    }

    fun previousMonth() {
        val calendar = uiState.value.calendar ?: return
        if (!calendar.canGoPrevious) return
        selectMonth(calendar.displayedMonth.minusMonths(1))
    }

    fun nextMonth() {
        val calendar = uiState.value.calendar ?: return
        if (!calendar.canGoNext) return
        selectMonth(calendar.displayedMonth.plusMonths(1))
    }

    fun goToToday() {
        selectMonth(YearMonth.from(today()))
    }

    fun consumeEvent(event: HistoryEvent) {
        pendingEvent.consumePendingEvent(
            event = event,
            pendingEvent = { it },
            clear = { null },
        )
    }
}
