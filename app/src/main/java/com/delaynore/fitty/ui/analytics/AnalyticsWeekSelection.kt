package com.delaynore.fitty.ui.analytics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Process-scoped holder for the calendar week selected in Analytics.
 * A null weekStart tracks the current calendar week.
 */
internal class AnalyticsWeekSelection(
    initialWeekStart: LocalDate? = null,
) {
    private val _selectedWeekStart = MutableStateFlow(initialWeekStart)
    val selectedWeekStart: StateFlow<LocalDate?> = _selectedWeekStart.asStateFlow()

    fun select(weekStart: LocalDate?) {
        _selectedWeekStart.value = weekStart
    }

    fun resetToCurrent() {
        _selectedWeekStart.value = null
    }
}
