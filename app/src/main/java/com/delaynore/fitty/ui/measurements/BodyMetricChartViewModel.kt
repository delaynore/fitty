package com.delaynore.fitty.ui.measurements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.BodyMeasurementEntry
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricChartPoint
import com.delaynore.fitty.domain.BodyMetricChartSeries
import com.delaynore.fitty.domain.BodyMetricConflict
import com.delaynore.fitty.domain.BodyMetricMovingAveragePoint
import com.delaynore.fitty.domain.BodyMetricPeriodChange
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.ChartAggregationMode
import com.delaynore.fitty.domain.ChartPeriodSelection
import com.delaynore.fitty.domain.ChartPeriodType
import com.delaynore.fitty.domain.DeviationWarning
import com.delaynore.fitty.domain.MeasurementParseResult
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.SameEntrySideComparison
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.domain.buildChartSeries
import com.delaynore.fitty.domain.buildPairedChartSeries
import com.delaynore.fitty.domain.checkBodyMeasurementDeviation
import com.delaynore.fitty.domain.computeBodyWeightMovingAverage
import com.delaynore.fitty.domain.computeSameEntrySideComparison
import com.delaynore.fitty.domain.isFutureMinute
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.domain.parseBodyMeasurementValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class BodyMetricChartUiState(
    val metric: BodyMetric? = null,
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val period: ChartPeriodSelection = ChartPeriodSelection(),
    val mode: ChartAggregationMode = ChartAggregationMode.BY_DAY,
    val selectedSide: MeasurementSide = MeasurementSide.UNSPECIFIED,
    val series: BodyMetricChartSeries = BodyMetricChartSeries(
        side = MeasurementSide.UNSPECIFIED,
        points = emptyList(),
        periodChange = BodyMetricPeriodChange.Empty,
        minValue = null,
        maxValue = null,
        hasNegativeValues = false,
    ),
    val sideSeries: Map<MeasurementSide, BodyMetricChartSeries> = emptyMap(),
    val visibleSides: Set<MeasurementSide> = MeasurementSide.entries.toSet(),
    val showMovingAverage: Boolean = false,
    val movingAveragePoints: List<BodyMetricMovingAveragePoint> = emptyList(),
    val selectedPointSide: MeasurementSide? = null,
    val selectedPointIndex: Int? = null,
    val selectedPointSideComparison: SameEntrySideComparison? = null,
    val showCustomRangeDialog: Boolean = false,
    val showAddEntrySheet: Boolean = false,
    val entryDraftText: String = "",
    val entrySide: MeasurementSide = MeasurementSide.UNSPECIFIED,
    val entryMinuteMillis: Long = 0L,
    val entryError: String? = null,
    val pendingConflicts: List<BodyMetricConflict> = emptyList(),
    val pendingDeviations: List<DeviationWarning> = emptyList(),
    val snackbarMessage: String? = null,
    val snackbarActionLabel: String? = null,
    val snackbarTargetTimestampMillis: Long? = null,
) {
    val isBodyWeight: Boolean
        get() = metric?.id == BuiltInBodyMetrics.BODY_WEIGHT_ID

    val selectedPoint: BodyMetricChartPoint?
        get() {
            val idx = selectedPointIndex ?: return null
            return if (metric?.supportsSide == true && selectedPointSide != null) {
                sideSeries[selectedPointSide]?.points?.getOrNull(idx)
            } else {
                series.points.getOrNull(idx)
            }
        }
}

internal class BodyMetricChartViewModel(
    private val metricId: String,
    private val repository: BodyMeasurementsRepository,
    private val preferencesStore: WorkoutPreferencesStore,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        BodyMetricChartUiState(
            period = preferencesStore.preferences.value.chartPeriodSelection,
            entryMinuteMillis = normalizeToMinuteMillis(clock()),
        ),
    )
    val uiState: StateFlow<BodyMetricChartUiState> = _uiState.asStateFlow()

    private var latestEntries: List<BodyMeasurementEntry> = emptyList()
    private var latestMetric: BodyMetric? = null
    private var pendingInput: BodyMeasurementInput? = null
    private var pendingMinuteMillis: Long? = null

    init {
        viewModelScope.launch {
            combine(
                repository.metrics,
                repository.archivedMetrics,
                repository.entries,
            ) { activeMetrics, archivedMetrics, entries ->
                val metric = (activeMetrics + archivedMetrics).firstOrNull { it.id == metricId }
                metric to entries
            }.collect { (metric, entries) ->
                latestMetric = metric
                latestEntries = entries
                recomputeState()
            }
        }
    }

    fun selectPeriodType(type: ChartPeriodType) {
        if (type == ChartPeriodType.CUSTOM) {
            _uiState.update { it.copy(showCustomRangeDialog = true) }
            return
        }
        val next = ChartPeriodSelection(type = type)
        preferencesStore.update { it.copy(chartPeriodSelection = next) }
        _uiState.update {
            it.copy(
                period = next,
                selectedPointIndex = null,
                showCustomRangeDialog = false,
            )
        }
        recomputeState()
    }

    fun applyCustomRange(startMillis: Long, endMillis: Long) {
        val next = ChartPeriodSelection(
            type = ChartPeriodType.CUSTOM,
            customStartMillis = startMillis,
            customEndMillis = endMillis,
        ).normalized()
        preferencesStore.update { it.copy(chartPeriodSelection = next) }
        _uiState.update {
            it.copy(
                period = next,
                selectedPointIndex = null,
                showCustomRangeDialog = false,
            )
        }
        recomputeState()
    }

    fun dismissCustomRangeDialog() {
        _uiState.update { it.copy(showCustomRangeDialog = false) }
    }

    fun selectMode(mode: ChartAggregationMode) {
        _uiState.update { it.copy(mode = mode, selectedPointIndex = null) }
        recomputeState()
    }

    fun selectSide(side: MeasurementSide) {
        _uiState.update { it.copy(selectedSide = side, selectedPointSide = side, selectedPointIndex = null, selectedPointSideComparison = null) }
        recomputeState()
    }

    fun toggleSideVisibility(side: MeasurementSide) {
        _uiState.update { state ->
            val next = if (side in state.visibleSides) {
                state.visibleSides - side
            } else {
                state.visibleSides + side
            }
            val clearSelection = state.selectedPointSide == side && side !in next
            state.copy(
                visibleSides = next,
                selectedPointSide = if (clearSelection) null else state.selectedPointSide,
                selectedPointIndex = if (clearSelection) null else state.selectedPointIndex,
                selectedPointSideComparison = if (clearSelection) null else state.selectedPointSideComparison,
            )
        }
    }

    fun toggleMovingAverage() {
        _uiState.update { it.copy(showMovingAverage = !it.showMovingAverage) }
    }

    fun selectPointIndex(index: Int?) {
        selectPoint(_uiState.value.selectedSide, index)
    }

    fun selectPoint(side: MeasurementSide, index: Int?) {
        val metric = latestMetric
        _uiState.update { state ->
            val points = if (metric?.supportsSide == true) {
                state.sideSeries[side]?.points.orEmpty()
            } else {
                state.series.points
            }
            val valid = index?.takeIf { it in points.indices }
            val point = valid?.let { points[it] }
            val comparison = if (metric != null && point != null) {
                computeSameEntrySideComparison(metric, latestEntries, point.entryId)
            } else {
                null
            }
            state.copy(
                selectedPointSide = if (valid != null) side else null,
                selectedPointIndex = valid,
                selectedPointSideComparison = comparison,
            )
        }
    }

    fun openAddEntrySheet() {
        val metric = latestMetric
        _uiState.update {
            it.copy(
                showAddEntrySheet = true,
                entryDraftText = "",
                entrySide = if (metric?.supportsSide == true) it.selectedSide else MeasurementSide.UNSPECIFIED,
                entryMinuteMillis = normalizeToMinuteMillis(clock()),
                entryError = null,
                pendingConflicts = emptyList(),
                pendingDeviations = emptyList(),
            )
        }
    }

    fun updateEntrySide(side: MeasurementSide) {
        _uiState.update { it.copy(entrySide = side, entryError = null) }
    }

    fun dismissAddEntrySheet() {
        pendingInput = null
        pendingMinuteMillis = null
        _uiState.update {
            it.copy(
                showAddEntrySheet = false,
                entryError = null,
                pendingConflicts = emptyList(),
                pendingDeviations = emptyList(),
            )
        }
    }

    fun updateEntryDraft(text: String) {
        _uiState.update { it.copy(entryDraftText = text, entryError = null) }
    }

    fun updateEntryMinute(minuteMillis: Long) {
        _uiState.update { it.copy(entryMinuteMillis = normalizeToMinuteMillis(minuteMillis), entryError = null) }
    }

    fun submitEntry(skipDeviationCheck: Boolean = false, replaceExisting: Boolean = false) {
        val metric = latestMetric ?: return
        val state = _uiState.value
        val minuteMillis = normalizeToMinuteMillis(state.entryMinuteMillis)
        if (isFutureMinute(minuteMillis, clock())) {
            _uiState.update { it.copy(entryError = "Нельзя указать будущее время") }
            return
        }
        val parsed = parseBodyMeasurementValue(state.entryDraftText, metric)
        if (parsed is MeasurementParseResult.Invalid) {
            _uiState.update { it.copy(entryError = parsed.message) }
            return
        }
        val value = (parsed as MeasurementParseResult.Valid).value
        val side = if (metric.supportsSide) state.entrySide else MeasurementSide.UNSPECIFIED
        val input = BodyMeasurementInput(metricId = metric.id, side = side, value = value)

        viewModelScope.launch {
            if (!skipDeviationCheck) {
                val previousValue = repository.getLatestValueBefore(metric.id, side, minuteMillis)
                val warning = checkBodyMeasurementDeviation(metric, value, previousValue, side)
                if (warning != null) {
                    pendingInput = input
                    pendingMinuteMillis = minuteMillis
                    _uiState.update { it.copy(pendingDeviations = listOf(warning)) }
                    return@launch
                }
            }
            persistEntry(minuteMillis, input, replaceExisting)
        }
    }

    fun confirmDeviationWarnings() {
        val input = pendingInput ?: return
        val minuteMillis = pendingMinuteMillis ?: return
        _uiState.update { it.copy(pendingDeviations = emptyList()) }
        viewModelScope.launch {
            persistEntry(minuteMillis, input, replaceExisting = false)
        }
    }

    fun dismissDeviationWarnings() {
        pendingInput = null
        pendingMinuteMillis = null
        _uiState.update { it.copy(pendingDeviations = emptyList()) }
    }

    fun confirmReplaceConflicts() {
        val input = pendingInput ?: return
        val minuteMillis = pendingMinuteMillis ?: return
        _uiState.update { it.copy(pendingConflicts = emptyList()) }
        viewModelScope.launch {
            persistEntry(minuteMillis, input, replaceExisting = true)
        }
    }

    fun dismissConflicts() {
        pendingInput = null
        pendingMinuteMillis = null
        _uiState.update { it.copy(pendingConflicts = emptyList()) }
    }

    private suspend fun persistEntry(
        minuteMillis: Long,
        input: BodyMeasurementInput,
        replaceExisting: Boolean,
    ) {
        when (val result = repository.saveEntry(minuteMillis, listOf(input), replaceExisting)) {
            is SaveEntryResult.Conflict -> {
                pendingInput = input
                pendingMinuteMillis = minuteMillis
                _uiState.update { it.copy(pendingConflicts = result.conflicts) }
            }
            is SaveEntryResult.Saved -> {
                pendingInput = null
                pendingMinuteMillis = null
                val now = clock()
                val currentPeriod = _uiState.value.period
                val insidePeriod = currentPeriod.includes(minuteMillis, now)
                _uiState.update {
                    it.copy(
                        showAddEntrySheet = false,
                        entryDraftText = "",
                        entryError = null,
                        pendingConflicts = emptyList(),
                        pendingDeviations = emptyList(),
                        snackbarMessage = if (insidePeriod) null else "Замер сохранён",
                        snackbarActionLabel = if (insidePeriod) null else "Показать",
                        snackbarTargetTimestampMillis = if (insidePeriod) null else minuteMillis,
                    )
                }
            }
        }
    }

    fun showSavedMeasurement() {
        val targetMillis = _uiState.value.snackbarTargetTimestampMillis ?: return
        val nextPeriod = _uiState.value.period.expandToInclude(targetMillis, clock())
        preferencesStore.update { it.copy(chartPeriodSelection = nextPeriod) }
        _uiState.update {
            it.copy(
                period = nextPeriod,
                snackbarMessage = null,
                snackbarActionLabel = null,
                snackbarTargetTimestampMillis = null,
                selectedPointIndex = null,
            )
        }
        recomputeState()
    }

    fun dismissSnackbar() {
        _uiState.update {
            it.copy(
                snackbarMessage = null,
                snackbarActionLabel = null,
                snackbarTargetTimestampMillis = null,
            )
        }
    }

    private fun recomputeState() {
        val metric = latestMetric
        if (metric == null) {
            _uiState.update { it.copy(metric = null, isLoading = false, notFound = true) }
            return
        }
        val state = _uiState.value
        val now = clock()
        val effectiveSide = if (metric.supportsSide) state.selectedSide else MeasurementSide.UNSPECIFIED
        val paired = if (metric.supportsSide) {
            buildPairedChartSeries(
                metric = metric,
                entries = latestEntries,
                period = state.period,
                mode = state.mode,
                nowMillis = now,
            )
        } else {
            emptyMap()
        }
        val series = if (metric.supportsSide) {
            paired[effectiveSide] ?: BodyMetricChartSeries(
                side = effectiveSide,
                points = emptyList(),
                periodChange = BodyMetricPeriodChange.Empty,
                minValue = null,
                maxValue = null,
                hasNegativeValues = false,
            )
        } else {
            buildChartSeries(
                metric = metric,
                entries = latestEntries,
                period = state.period,
                mode = state.mode,
                nowMillis = now,
                side = effectiveSide,
            )
        }
        val maPoints = if (metric.id == BuiltInBodyMetrics.BODY_WEIGHT_ID) {
            computeBodyWeightMovingAverage(
                metric = metric,
                entries = latestEntries,
                period = state.period,
                nowMillis = now,
            )
        } else {
            emptyList()
        }
        val validSide = state.selectedPointSide
        val validIndex = state.selectedPointIndex?.takeIf { idx ->
            val pts = if (metric.supportsSide && validSide != null) paired[validSide]?.points else series.points
            pts != null && idx in pts.indices
        }
        val comparison = validIndex?.let { idx ->
            val pts = if (metric.supportsSide && validSide != null) paired[validSide]?.points else series.points
            pts?.getOrNull(idx)?.let { computeSameEntrySideComparison(metric, latestEntries, it.entryId) }
        }
        _uiState.update {
            it.copy(
                metric = metric,
                isLoading = false,
                notFound = false,
                selectedSide = effectiveSide,
                series = series,
                sideSeries = paired,
                movingAveragePoints = maPoints,
                selectedPointSide = if (validIndex != null) validSide else null,
                selectedPointIndex = validIndex,
                selectedPointSideComparison = comparison,
            )
        }
    }
}
