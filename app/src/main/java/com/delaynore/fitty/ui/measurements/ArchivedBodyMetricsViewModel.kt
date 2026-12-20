package com.delaynore.fitty.ui.measurements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.ArchivedBodyMetricItem
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface ArchivedBodyMetricsEvent {
    data class ShowMessage(val text: String) : ArchivedBodyMetricsEvent
}

internal data class ArchivedBodyMetricsUiState(
    val items: List<ArchivedBodyMetricItem> = emptyList(),
    val pendingDelete: ArchivedBodyMetricItem? = null,
    val pendingEvent: ArchivedBodyMetricsEvent? = null,
)

internal class ArchivedBodyMetricsViewModel(
    private val repository: BodyMeasurementsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ArchivedBodyMetricsUiState())
    val uiState: StateFlow<ArchivedBodyMetricsUiState> = _uiState.asStateFlow()

    init {
        repository.archivedMetrics
            .onEach { archived ->
                val items = archived.map { metric ->
                    ArchivedBodyMetricItem(
                        metric = metric,
                        measurementCount = repository.countMeasurementsForMetric(metric.id),
                    )
                }
                _uiState.update { it.copy(items = items) }
            }
            .launchIn(viewModelScope)
    }

    fun consumeEvent() {
        _uiState.update { it.copy(pendingEvent = null) }
    }

    fun restoreMetric(metricId: String) {
        viewModelScope.launch {
            val restored = repository.setMetricArchived(metricId, archived = false)
            if (restored) {
                _uiState.update {
                    it.copy(pendingEvent = ArchivedBodyMetricsEvent.ShowMessage("Показатель восстановлен"))
                }
            }
        }
    }

    fun requestDelete(item: ArchivedBodyMetricItem) {
        _uiState.update { it.copy(pendingDelete = item) }
    }

    fun dismissDelete() {
        _uiState.update { it.copy(pendingDelete = null) }
    }

    fun confirmDelete() {
        val target = _uiState.value.pendingDelete ?: return
        viewModelScope.launch {
            val deletedCount = repository.deleteCustomMetric(target.metric.id)
            _uiState.update {
                it.copy(
                    pendingDelete = null,
                    pendingEvent = ArchivedBodyMetricsEvent.ShowMessage(
                        "Показатель удалён (замеров: $deletedCount)",
                    ),
                )
            }
        }
    }
}
