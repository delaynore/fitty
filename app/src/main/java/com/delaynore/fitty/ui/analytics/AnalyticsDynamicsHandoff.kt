package com.delaynore.fitty.ui.analytics

import com.delaynore.fitty.domain.WeeklyFactAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-scoped input that carries a Dynamics deep link from a child screen (such as the weekly
 * facts list) back to the Analytics tab. [AnalyticsViewModel] folds it into
 * [AnalyticsUiState.pendingEvent] and acknowledges it through `consumeEvent`, so it never leaves
 * the single `UiState` stream.
 */
internal class AnalyticsDynamicsHandoff {
    private val _pendingAction = MutableStateFlow<WeeklyFactAction?>(null)
    val pendingAction: StateFlow<WeeklyFactAction?> = _pendingAction.asStateFlow()

    fun request(action: WeeklyFactAction) {
        _pendingAction.value = action
    }

    fun consume(action: WeeklyFactAction) {
        _pendingAction.compareAndSet(action, null)
    }
}
