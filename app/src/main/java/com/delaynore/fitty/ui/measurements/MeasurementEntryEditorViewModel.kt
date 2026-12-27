package com.delaynore.fitty.ui.measurements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricConflict
import com.delaynore.fitty.domain.BuiltInBodyMetrics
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class MeasurementDraftRow(
    val key: String,
    val measurementId: Long?,
    val metric: BodyMetric,
    val side: MeasurementSide,
    val draftText: String,
    val error: String? = null,
)

data class MeasurementEntryEditorUiState(
    val entryId: Long,
    val recordedAtMinuteMillis: Long = 0L,
    val originalRecordedAtMinuteMillis: Long = 0L,
    val hadBodyWeightOriginally: Boolean = false,
    val rows: List<MeasurementDraftRow> = emptyList(),
    val availableMetrics: List<BodyMetric> = emptyList(),
    val timeError: String? = null,
    val isLoading: Boolean = true,
    val isNotFound: Boolean = false,
    val isSaving: Boolean = false,
    val showAddMetricSheet: Boolean = false,
    val pendingConflicts: List<BodyMetricConflict> = emptyList(),
    val pendingDeviations: List<DeviationWarning> = emptyList(),
    val pendingDeleteLastMeasurementKey: String? = null,
    val pendingDeleteEntryConfirm: Boolean = false,
    val pendingDeleteAffectedWorkoutsCount: Int = 0,
    val pendingAffectedWorkoutsCount: Int? = null,
    val saveError: String? = null,
    val pendingEvent: MeasurementEntryEditorEvent? = null,
)

sealed interface MeasurementEntryEditorEvent {
    data object NavigateBack : MeasurementEntryEditorEvent
}

internal class MeasurementEntryEditorViewModel(
    private val entryId: Long,
    private val repository: BodyMeasurementsRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val _uiState = MutableStateFlow(MeasurementEntryEditorUiState(entryId = entryId))
    val uiState: StateFlow<MeasurementEntryEditorUiState> = _uiState.asStateFlow()

    private var allMetricsById: Map<String, BodyMetric> = emptyMap()
    private var nextDraftKeyIndex = 0

    fun currentTimeMillis(): Long = clock()

    fun consumeEvent(event: MeasurementEntryEditorEvent) {
        _uiState.update { if (it.pendingEvent == event) it.copy(pendingEvent = null) else it }
    }

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val allMetrics = repository.allMetrics.first()
            val metricsById = allMetrics.associateBy { it.id }
            allMetricsById = metricsById
            val activeMetrics = allMetrics.filterNot { it.isArchived }
            val entry = repository.getEntryById(entryId)
            if (entry == null) {
                _uiState.update {
                    it.copy(
                        availableMetrics = activeMetrics,
                        isLoading = false,
                        isNotFound = true,
                    )
                }
                return@launch
            }
            val rows = entry.measurements.mapNotNull { measurement ->
                val metric = metricsById[measurement.metricId] ?: return@mapNotNull null
                MeasurementDraftRow(
                    key = "m-${measurement.id}",
                    measurementId = measurement.id,
                    metric = metric,
                    side = measurement.side,
                    draftText = formatEditableValue(measurement.value, metric),
                )
            }
            val hadWeight = entry.measurements.any {
                it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID
            }
            _uiState.update {
                it.copy(
                    recordedAtMinuteMillis = entry.recordedAtMinuteMillis,
                    originalRecordedAtMinuteMillis = entry.recordedAtMinuteMillis,
                    hadBodyWeightOriginally = hadWeight,
                    rows = rows,
                    availableMetrics = activeMetrics,
                    isLoading = false,
                    isNotFound = false,
                )
            }
        }
    }

    fun updateDraft(rowKey: String, value: String) {
        _uiState.update { state ->
            state.copy(
                rows = state.rows.map { row ->
                    if (row.key == rowKey) row.copy(draftText = value, error = null) else row
                },
                saveError = null,
            )
        }
    }

    fun updateEntryMinute(newMinuteMillis: Long) {
        val normalized = normalizeToMinuteMillis(newMinuteMillis)
        _uiState.update { state ->
            val timeError = if (isFutureMinute(normalized, clock())) {
                "Нельзя выбрать время в будущем"
            } else {
                null
            }
            state.copy(
                recordedAtMinuteMillis = normalized,
                timeError = timeError,
                pendingConflicts = emptyList(),
                saveError = null,
            )
        }
    }

    fun openAddMetricSheet() {
        _uiState.update { it.copy(showAddMetricSheet = true) }
    }

    fun dismissAddMetricSheet() {
        _uiState.update { it.copy(showAddMetricSheet = false) }
    }

    fun addMetricRow(metric: BodyMetric, side: MeasurementSide = MeasurementSide.UNSPECIFIED) {
        val nextKey = "new-${nextDraftKeyIndex++}"
        _uiState.update { state ->
            if (state.rows.any { it.metric.id == metric.id && it.side == side }) {
                return@update state.copy(showAddMetricSheet = false)
            }
            state.copy(
                rows = state.rows + MeasurementDraftRow(
                    key = nextKey,
                    measurementId = null,
                    metric = metric,
                    side = side,
                    draftText = "",
                ),
                showAddMetricSheet = false,
                saveError = null,
            )
        }
    }

    fun requestRemoveRow(rowKey: String) {
        val current = _uiState.value
        val row = current.rows.firstOrNull { it.key == rowKey } ?: return
        if (current.rows.size <= 1) {
            val affectsWeight = current.hadBodyWeightOriginally ||
                row.metric.id == BuiltInBodyMetrics.BODY_WEIGHT_ID
            viewModelScope.launch {
                val affected = if (affectsWeight) {
                    repository.countAffectedCompletedWorkouts(current.originalRecordedAtMinuteMillis)
                } else {
                    0
                }
                _uiState.update {
                    it.copy(
                        pendingDeleteLastMeasurementKey = rowKey,
                        pendingDeleteAffectedWorkoutsCount = affected,
                    )
                }
            }
            return
        }
        _uiState.update { state ->
            state.copy(rows = state.rows.filterNot { it.key == rowKey })
        }
    }

    fun dismissDeleteLastMeasurement() {
        _uiState.update {
            it.copy(
                pendingDeleteLastMeasurementKey = null,
                pendingDeleteAffectedWorkoutsCount = 0,
            )
        }
    }

    fun confirmDeleteLastMeasurement() {
        val rowKey = _uiState.value.pendingDeleteLastMeasurementKey ?: return
        val row = _uiState.value.rows.firstOrNull { it.key == rowKey }
        _uiState.update {
            it.copy(
                pendingDeleteLastMeasurementKey = null,
                pendingDeleteAffectedWorkoutsCount = 0,
            )
        }
        viewModelScope.launch {
            if (row?.measurementId != null) {
                repository.deleteMeasurement(row.measurementId)
            } else {
                repository.deleteEntry(entryId)
            }
            _uiState.update { it.copy(pendingEvent = MeasurementEntryEditorEvent.NavigateBack) }
        }
    }

    fun requestDeleteEntry() {
        val current = _uiState.value
        viewModelScope.launch {
            val affected = if (current.hadBodyWeightOriginally) {
                repository.countAffectedCompletedWorkouts(current.originalRecordedAtMinuteMillis)
            } else {
                0
            }
            _uiState.update {
                it.copy(
                    pendingDeleteEntryConfirm = true,
                    pendingDeleteAffectedWorkoutsCount = affected,
                )
            }
        }
    }

    fun dismissDeleteEntry() {
        _uiState.update {
            it.copy(
                pendingDeleteEntryConfirm = false,
                pendingDeleteAffectedWorkoutsCount = 0,
            )
        }
    }

    fun confirmDeleteEntry() {
        _uiState.update {
            it.copy(
                pendingDeleteEntryConfirm = false,
                pendingDeleteAffectedWorkoutsCount = 0,
            )
        }
        viewModelScope.launch {
            repository.deleteEntry(entryId)
            _uiState.update { it.copy(pendingEvent = MeasurementEntryEditorEvent.NavigateBack) }
        }
    }

    fun submit(
        skipDeviationCheck: Boolean = false,
        replaceExisting: Boolean = false,
        skipAffectedWorkoutsCheck: Boolean = false,
    ) {
        val state = _uiState.value
        if (state.isSaving) return

        val minute = normalizeToMinuteMillis(state.recordedAtMinuteMillis)
        if (isFutureMinute(minute, clock())) {
            _uiState.update { it.copy(timeError = "Нельзя выбрать время в будущем") }
            return
        }

        val updatedRows = mutableListOf<MeasurementDraftRow>()
        val inputs = mutableListOf<BodyMeasurementInput>()
        var hasErrors = false

        for (row in state.rows) {
            if (row.draftText.isBlank()) {
                updatedRows.add(row.copy(error = "Введите значение"))
                hasErrors = true
                continue
            }
            when (val parsed = parseBodyMeasurementValue(row.draftText, row.metric)) {
                is MeasurementParseResult.Invalid -> {
                    updatedRows.add(row.copy(error = parsed.message))
                    hasErrors = true
                }
                is MeasurementParseResult.Valid -> {
                    updatedRows.add(row.copy(error = null))
                    inputs.add(
                        BodyMeasurementInput(
                            metricId = row.metric.id,
                            side = row.side,
                            value = parsed.value,
                        ),
                    )
                }
            }
        }

        if (hasErrors) {
            _uiState.update { it.copy(rows = updatedRows) }
            return
        }

        if (inputs.isEmpty()) {
            _uiState.update { it.copy(pendingDeleteEntryConfirm = true) }
            return
        }

        viewModelScope.launch {
            if (!skipDeviationCheck) {
                val warnings = inputs.mapNotNull { input ->
                    val metric = allMetricsById[input.metricId]
                        ?: state.availableMetrics.find { it.id == input.metricId }
                        ?: return@mapNotNull null
                    if (!metric.isBuiltIn) return@mapNotNull null
                    val prev = repository.getLatestValueBefore(
                        metricId = input.metricId,
                        side = input.side,
                        beforeMinuteMillis = minute,
                    )
                    checkBodyMeasurementDeviation(metric, input.value, prev, side = input.side)
                }
                if (warnings.isNotEmpty()) {
                    _uiState.update { it.copy(pendingDeviations = warnings) }
                    return@launch
                }
            }

            if (!skipAffectedWorkoutsCheck) {
                val hasWeight = inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }
                if (state.hadBodyWeightOriginally || hasWeight) {
                    val affected = repository.countAffectedCompletedWorkoutsForEdit(
                        originalMinute = state.originalRecordedAtMinuteMillis,
                        newMinute = minute,
                        hadWeight = state.hadBodyWeightOriginally,
                        hasWeight = hasWeight,
                    )
                    if (affected > 0) {
                        _uiState.update { it.copy(pendingAffectedWorkoutsCount = affected) }
                        return@launch
                    }
                }
            }

            _uiState.update { it.copy(isSaving = true, saveError = null) }
            when (
                val result = repository.updateEntry(
                    entryId = entryId,
                    recordedAtMinuteMillis = minute,
                    inputs = inputs,
                    replaceExisting = replaceExisting,
                )
            ) {
                is SaveEntryResult.Conflict -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            pendingConflicts = result.conflicts,
                        )
                    }
                }
                is SaveEntryResult.Saved -> {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            pendingConflicts = emptyList(),
                            pendingDeviations = emptyList(),
                            pendingAffectedWorkoutsCount = null,
                            pendingEvent = MeasurementEntryEditorEvent.NavigateBack,
                        )
                    }
                }
            }
        }
    }

    fun confirmDeviations() {
        _uiState.update { it.copy(pendingDeviations = emptyList()) }
        submit(skipDeviationCheck = true)
    }

    fun dismissDeviations() {
        _uiState.update { it.copy(pendingDeviations = emptyList()) }
    }

    fun confirmReplaceConflicts() {
        _uiState.update { it.copy(pendingConflicts = emptyList()) }
        submit(
            skipDeviationCheck = true,
            replaceExisting = true,
            skipAffectedWorkoutsCheck = true,
        )
    }

    fun dismissConflicts() {
        _uiState.update { it.copy(pendingConflicts = emptyList()) }
    }

    fun confirmAffectedWorkouts() {
        _uiState.update { it.copy(pendingAffectedWorkoutsCount = null) }
        submit(
            skipDeviationCheck = true,
            skipAffectedWorkoutsCheck = true,
        )
    }

    fun dismissAffectedWorkouts() {
        _uiState.update { it.copy(pendingAffectedWorkoutsCount = null) }
    }

    private fun formatEditableValue(value: Double, metric: BodyMetric): String =
        if (metric.isBuiltIn) {
            String.format(Locale.US, "%.1f", value)
        } else {
            String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
        }
}
