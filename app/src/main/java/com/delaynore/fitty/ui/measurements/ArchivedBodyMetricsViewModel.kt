package com.delaynore.fitty.ui.measurements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.ArchivedBodyMetricItem
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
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
    private val localState = MutableStateFlow(ArchivedBodyMetricsUiState())
    val uiState: StateFlow<ArchivedBodyMetricsUiState> = combine(
        repository.archivedMetrics,
        localState,
    ) { archived, local ->
        val items = archived.map { metric ->
            ArchivedBodyMetricItem(
                metric = metric,
                measurementCount = repository.countMeasurementsForMetric(metric.id),
            )
        }
        local.copy(items = items)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ArchivedBodyMetricsUiState(),
    )

    fun consumeEvent(event: ArchivedBodyMetricsEvent) {
        localState.update { if (it.pendingEvent == event) it.copy(pendingEvent = null) else it }
    }

    fun restoreMetric(metricId: String) {
        viewModelScope.launch {
            val restored = repository.setMetricArchived(metricId, archived = false)
            if (restored) {
                localState.update {
                    it.copy(pendingEvent = ArchivedBodyMetricsEvent.ShowMessage("Показатель восстановлен"))
                }
            }
        }
    }

    fun requestDelete(item: ArchivedBodyMetricItem) {
        localState.update { it.copy(pendingDelete = item) }
    }

    fun dismissDelete() {
        localState.update { it.copy(pendingDelete = null) }
    }

    fun confirmDelete() {
        val target = localState.value.pendingDelete ?: return
        viewModelScope.launch {
            val deletedCount = repository.deleteCustomMetric(target.metric.id)
            localState.update {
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
