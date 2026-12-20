package com.delaynore.fitty.ui.measurements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetricConflict
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.DeviationWarning
import com.delaynore.fitty.domain.MeasurementParseResult
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.checkBodyMeasurementDeviation
import com.delaynore.fitty.domain.isFutureMinute
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.domain.parseBodyMeasurementValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface BodyMeasurementsEvent {
    data class ShowMessage(val text: String) : BodyMeasurementsEvent
}

internal data class BodyMeasurementsUiState(
    val summaries: List<BodyMetricSummary> = emptyList(),
    val isEntrySheetOpen: Boolean = false,
    val entryMinuteMillis: Long = 0L,
    val draftValues: Map<MeasurementFieldKey, String> = emptyMap(),
    val fieldErrors: Map<MeasurementFieldKey, String> = emptyMap(),
    val timeError: String? = null,
    val isSaving: Boolean = false,
    val pendingConflicts: List<BodyMetricConflict> = emptyList(),
    val pendingDeviationWarnings: List<DeviationWarning> = emptyList(),
    val pendingEvent: BodyMeasurementsEvent? = null,
)

internal class BodyMeasurementsViewModel(
    private val repository: BodyMeasurementsRepository,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        BodyMeasurementsUiState(entryMinuteMillis = normalizeToMinuteMillis(nowMillis())),
    )
    val uiState: StateFlow<BodyMeasurementsUiState> = _uiState.asStateFlow()

    init {
        repository.summaries
            .onEach { list -> _uiState.update { it.copy(summaries = list) } }
            .launchIn(viewModelScope)
    }

    fun consumeEvent() {
        _uiState.update { it.copy(pendingEvent = null) }
    }

    fun openEntrySheet() {
        val currentMinute = normalizeToMinuteMillis(nowMillis())
        _uiState.update {
            it.copy(
                isEntrySheetOpen = true,
                entryMinuteMillis = currentMinute,
                draftValues = emptyMap(),
                fieldErrors = emptyMap(),
                timeError = null,
                pendingConflicts = emptyList(),
                pendingDeviationWarnings = emptyList(),
            )
        }
    }

    fun dismissEntrySheet() {
        _uiState.update {
            it.copy(
                isEntrySheetOpen = false,
                pendingConflicts = emptyList(),
                pendingDeviationWarnings = emptyList(),
            )
        }
    }

    fun updateDraft(metricId: String, raw: String) {
        updateDraft(metricId, MeasurementSide.UNSPECIFIED, raw)
    }

    fun updateDraft(metricId: String, side: MeasurementSide, raw: String) {
        val key = MeasurementFieldKey(metricId, side)
        _uiState.update { state ->
            state.copy(
                draftValues = state.draftValues + (key to raw),
                fieldErrors = state.fieldErrors - key,
            )
        }
    }

    fun updateEntryMinute(timestampMillis: Long) {
        val normalized = normalizeToMinuteMillis(timestampMillis)
        val futureError = if (isFutureMinute(normalized, nowMillis())) {
            "Нельзя сохранить замер в будущем"
        } else {
            null
        }
        _uiState.update {
            it.copy(
                entryMinuteMillis = normalized,
                timeError = futureError,
                pendingConflicts = emptyList(),
                pendingDeviationWarnings = emptyList(),
            )
        }
    }

    fun dismissConflicts() {
        _uiState.update { it.copy(pendingConflicts = emptyList()) }
    }

    fun confirmReplaceConflicts() {
        submitEntry(replaceExisting = true, ignoreDeviationWarning = true)
    }

    fun dismissDeviationWarnings() {
        _uiState.update { it.copy(pendingDeviationWarnings = emptyList()) }
    }

    fun confirmDeviationWarnings() {
        submitEntry(replaceExisting = false, ignoreDeviationWarning = true)
    }

    fun submitEntry(
        replaceExisting: Boolean = false,
        ignoreDeviationWarning: Boolean = false,
    ) {
        val state = _uiState.value
        val minuteMillis = normalizeToMinuteMillis(state.entryMinuteMillis)
        if (isFutureMinute(minuteMillis, nowMillis())) {
            _uiState.update { it.copy(timeError = "Нельзя сохранить замер в будущем") }
            return
        }

        val metricsById = state.summaries.associate { it.metric.id to it.metric }
        val errors = mutableMapOf<MeasurementFieldKey, String>()
        val inputs = mutableListOf<BodyMeasurementInput>()

        for ((key, raw) in state.draftValues) {
            if (raw.isBlank()) continue
            val metric = metricsById[key.metricId] ?: continue
            when (val parsed = parseBodyMeasurementValue(raw, metric)) {
                is MeasurementParseResult.Valid -> {
                    inputs.add(
                        BodyMeasurementInput(
                            metricId = metric.id,
                            side = key.side,
                            value = parsed.value,
                        ),
                    )
                }
                is MeasurementParseResult.Invalid -> {
                    errors[key] = parsed.message
                }
            }
        }

        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(fieldErrors = errors) }
            return
        }
        if (inputs.isEmpty()) {
            _uiState.update {
                it.copy(pendingEvent = BodyMeasurementsEvent.ShowMessage("Заполните хотя бы один показатель"))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, pendingDeviationWarnings = emptyList()) }
            try {
                if (!ignoreDeviationWarning) {
                    val warnings = inputs.mapNotNull { input ->
                        val metric = metricsById[input.metricId] ?: return@mapNotNull null
                        val previous = repository.getLatestValueBefore(
                            metricId = input.metricId,
                            side = input.side,
                            beforeMinuteMillis = minuteMillis,
                        )
                        checkBodyMeasurementDeviation(metric, input.value, previous, side = input.side)
                    }
                    if (warnings.isNotEmpty()) {
                        _uiState.update {
                            it.copy(isSaving = false, pendingDeviationWarnings = warnings)
                        }
                        return@launch
                    }
                }

                when (val result = repository.saveEntry(minuteMillis, inputs, replaceExisting)) {
                    is SaveEntryResult.Conflict -> {
                        _uiState.update {
                            it.copy(isSaving = false, pendingConflicts = result.conflicts)
                        }
                    }
                    is SaveEntryResult.Saved -> {
                        val message = if (result.affectedCompletedWorkouts > 0) {
                            "Замеры сохранены. Затронуто тренировок: ${result.affectedCompletedWorkouts}"
                        } else {
                            "Замеры сохранены"
                        }
                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                isEntrySheetOpen = false,
                                pendingConflicts = emptyList(),
                                pendingDeviationWarnings = emptyList(),
                                draftValues = emptyMap(),
                                fieldErrors = emptyMap(),
                                pendingEvent = BodyMeasurementsEvent.ShowMessage(message),
                            )
                        }
                    }
                }
            } finally {
                _uiState.update { if (it.isSaving) it.copy(isSaving = false) else it }
            }
        }
    }
}
