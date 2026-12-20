package com.delaynore.fitty.ui.measurements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.MeasurementHistoryPeriod
import com.delaynore.fitty.domain.MeasurementMonthGroup
import com.delaynore.fitty.domain.filterAndGroupMeasurementEntries
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class MeasurementHistoryUiState(
    val metrics: List<BodyMetric> = emptyList(),
    val monthGroups: List<MeasurementMonthGroup> = emptyList(),
    val selectedPeriod: MeasurementHistoryPeriod = MeasurementHistoryPeriod.ALL,
    val selectedMetricId: String? = null,
    val isLoading: Boolean = true,
) {
    val hasActiveFilters: Boolean
        get() = selectedPeriod != MeasurementHistoryPeriod.ALL || selectedMetricId != null
}

internal class MeasurementHistoryViewModel(
    private val repository: BodyMeasurementsRepository,
    initialMetricId: String? = null,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val selectedPeriod = MutableStateFlow(MeasurementHistoryPeriod.ALL)
    private val selectedMetricId = MutableStateFlow(initialMetricId)

    val uiState: StateFlow<MeasurementHistoryUiState> = combine(
        repository.allMetrics,
        repository.entries,
        selectedPeriod,
        selectedMetricId,
    ) { metrics, entries, period, metricId ->
        MeasurementHistoryUiState(
            metrics = metrics,
            monthGroups = filterAndGroupMeasurementEntries(
                entries = entries,
                period = period,
                metricId = metricId,
                nowMillis = clock(),
            ),
            selectedPeriod = period,
            selectedMetricId = metricId,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MeasurementHistoryUiState(selectedMetricId = initialMetricId),
    )

    fun selectPeriod(period: MeasurementHistoryPeriod) {
        selectedPeriod.update { period }
    }

    fun selectMetric(metricId: String?) {
        selectedMetricId.update { current -> if (current == metricId) null else metricId }
    }

    fun resetFilters() {
        selectedPeriod.update { MeasurementHistoryPeriod.ALL }
        selectedMetricId.update { null }
    }
}
