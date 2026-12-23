package com.delaynore.fitty.ui.analytics

import com.delaynore.fitty.domain.WeeklyFactAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Process-scoped holder for the calendar week selected in Analytics
 * and any pending deep-link action into Analytics Dynamics.
 * A null weekStart tracks the current calendar week.
 */
internal class AnalyticsWeekSelection(
    initialWeekStart: LocalDate? = null,
) {
    private val _selectedWeekStart = MutableStateFlow(initialWeekStart)
    val selectedWeekStart: StateFlow<LocalDate?> = _selectedWeekStart.asStateFlow()

    private val _pendingDynamicsFactAction = MutableStateFlow<WeeklyFactAction?>(null)
    val pendingDynamicsFactAction: StateFlow<WeeklyFactAction?> = _pendingDynamicsFactAction.asStateFlow()

    fun select(weekStart: LocalDate?) {
        _selectedWeekStart.value = weekStart
    }

    fun resetToCurrent() {
        _selectedWeekStart.value = null
    }

    fun requestDynamicsFactAction(action: WeeklyFactAction) {
        _pendingDynamicsFactAction.value = action
    }

    fun consumeDynamicsFactAction(): WeeklyFactAction? {
        val action = _pendingDynamicsFactAction.value
        if (action != null) {
            _pendingDynamicsFactAction.value = null
        }
        return action
    }
}
