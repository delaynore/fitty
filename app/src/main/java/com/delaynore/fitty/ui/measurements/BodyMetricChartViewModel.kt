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
import com.delaynore.fitty.domain.PAIRED_SIDES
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface BodyMetricChartEvent {
    data class MeasurementSavedOutOfPeriod(
        val message: String,
        val actionLabel: String,
        val targetTimestampMillis: Long,
    ) : BodyMetricChartEvent
}

private data class ChartLocalState(
    val period: ChartPeriodSelection,
    val mode: ChartAggregationMode = ChartAggregationMode.BY_DAY,
    val visibleSides: Set<MeasurementSide> = PAIRED_SIDES.toSet(),
    val showMovingAverage: Boolean = false,
    val selectedPointSide: MeasurementSide? = null,
    val selectedPointIndex: Int? = null,
    val showCustomRangeDialog: Boolean = false,
    val showAddEntrySheet: Boolean = false,
    val useCurrentTimeOnSave: Boolean = true,
    val entryDraftText: String = "",
    val entryLeftDraftText: String = "",
    val entryRightDraftText: String = "",
    val entryMinuteMillis: Long = 0L,
    val entryError: String? = null,
    val entryLeftError: String? = null,
    val entryRightError: String? = null,
    val pendingConflicts: List<BodyMetricConflict> = emptyList(),
    val pendingDeviations: List<DeviationWarning> = emptyList(),
    val pendingAffectedWorkouts: Int? = null,
    val pendingEvent: BodyMetricChartEvent? = null,
)

internal data class BodyMetricChartUiState(
    val metric: BodyMetric? = null,
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val period: ChartPeriodSelection = ChartPeriodSelection(),
    val mode: ChartAggregationMode = ChartAggregationMode.BY_DAY,
    val series: BodyMetricChartSeries = BodyMetricChartSeries(
        side = MeasurementSide.UNSPECIFIED,
        points = emptyList(),
        periodChange = BodyMetricPeriodChange.Empty,
        minValue = null,
        maxValue = null,
        hasNegativeValues = false,
    ),
    val sideSeries: Map<MeasurementSide, BodyMetricChartSeries> = emptyMap(),
    val visibleSides: Set<MeasurementSide> = PAIRED_SIDES.toSet(),
    val showMovingAverage: Boolean = false,
    val movingAveragePoints: List<BodyMetricMovingAveragePoint> = emptyList(),
    val selectedPointSide: MeasurementSide? = null,
    val selectedPointIndex: Int? = null,
    val selectedPointSideComparison: SameEntrySideComparison? = null,
    val showCustomRangeDialog: Boolean = false,
    val showAddEntrySheet: Boolean = false,
    val useCurrentTimeOnSave: Boolean = true,
    val entryDraftText: String = "",
    val entryLeftDraftText: String = "",
    val entryRightDraftText: String = "",
    val entryMinuteMillis: Long = 0L,
    val entryError: String? = null,
    val entryLeftError: String? = null,
    val entryRightError: String? = null,
    val pendingConflicts: List<BodyMetricConflict> = emptyList(),
    val pendingDeviations: List<DeviationWarning> = emptyList(),
    val pendingAffectedWorkouts: Int? = null,
    val pendingEvent: BodyMetricChartEvent? = null,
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

    private val initialPeriod = preferencesStore.preferences.value.chartPeriodSelection
    private val localState = MutableStateFlow(
        ChartLocalState(
            period = initialPeriod,
            entryMinuteMillis = normalizeToMinuteMillis(clock()),
        ),
    )

    private var pendingInputs: List<BodyMeasurementInput> = emptyList()
    private var pendingMinuteMillis: Long? = null

    val uiState: StateFlow<BodyMetricChartUiState> = combine(
        repository.allMetrics,
        repository.entries,
        localState,
    ) { allMetrics, entries, local ->
        val metric = allMetrics.firstOrNull { it.id == metricId }
        buildUiState(metric, entries, local, clock())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BodyMetricChartUiState(
            period = initialPeriod,
            entryMinuteMillis = normalizeToMinuteMillis(clock()),
        ),
    )

    fun currentTimeMillis(): Long = clock()

    fun consumeEvent(event: BodyMetricChartEvent) {
        localState.update { if (it.pendingEvent == event) it.copy(pendingEvent = null) else it }
    }

    fun selectPeriodType(type: ChartPeriodType) {
        if (type == ChartPeriodType.CUSTOM) {
            localState.update { it.copy(showCustomRangeDialog = true) }
            return
        }
        val next = ChartPeriodSelection(type = type)
        preferencesStore.update { it.copy(chartPeriodSelection = next) }
        localState.update {
            it.copy(
                period = next,
                selectedPointSide = null,
                selectedPointIndex = null,
                showCustomRangeDialog = false,
            )
        }
    }

    fun applyCustomRange(startMillis: Long, endMillis: Long) {
        val next = ChartPeriodSelection(
            type = ChartPeriodType.CUSTOM,
            customStartMillis = startMillis,
            customEndMillis = endMillis,
        ).normalized()
        preferencesStore.update { it.copy(chartPeriodSelection = next) }
        localState.update {
            it.copy(
                period = next,
                selectedPointSide = null,
                selectedPointIndex = null,
                showCustomRangeDialog = false,
            )
        }
    }

    fun dismissCustomRangeDialog() {
        localState.update { it.copy(showCustomRangeDialog = false) }
    }

    fun selectMode(mode: ChartAggregationMode) {
        localState.update {
            it.copy(
                mode = mode,
                selectedPointSide = null,
                selectedPointIndex = null,
            )
        }
    }

    fun toggleSideVisibility(side: MeasurementSide) {
        localState.update { state ->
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
            )
        }
    }

    fun toggleMovingAverage() {
        localState.update { it.copy(showMovingAverage = !it.showMovingAverage) }
    }

    fun selectPoint(side: MeasurementSide, index: Int?) {
        val metric = uiState.value.metric
        localState.update { state ->
            val points = if (metric?.supportsSide == true) {
                uiState.value.sideSeries[side]?.points.orEmpty()
            } else {
                uiState.value.series.points
            }
            val valid = index?.takeIf { it in points.indices }
            state.copy(
                selectedPointSide = if (valid != null) side else null,
                selectedPointIndex = valid,
            )
        }
    }

    fun openAddEntrySheet() {
        localState.update {
            it.copy(
                showAddEntrySheet = true,
                useCurrentTimeOnSave = true,
                entryDraftText = "",
                entryLeftDraftText = "",
                entryRightDraftText = "",
                entryMinuteMillis = normalizeToMinuteMillis(clock()),
                entryError = null,
                entryLeftError = null,
                entryRightError = null,
                pendingConflicts = emptyList(),
                pendingDeviations = emptyList(),
                pendingAffectedWorkouts = null,
            )
        }
    }

    fun updateUseCurrentTimeOnSave(enabled: Boolean) {
        localState.update {
            if (enabled) {
                it.copy(
                    useCurrentTimeOnSave = true,
                    entryError = null,
                    pendingConflicts = emptyList(),
                    pendingDeviations = emptyList(),
                    pendingAffectedWorkouts = null,
                )
            } else {
                it.copy(
                    useCurrentTimeOnSave = false,
                    entryMinuteMillis = normalizeToMinuteMillis(clock()),
                    entryError = null,
                    pendingConflicts = emptyList(),
                    pendingDeviations = emptyList(),
                    pendingAffectedWorkouts = null,
                )
            }
        }
    }

    fun dismissAddEntrySheet() {
        pendingInputs = emptyList()
        pendingMinuteMillis = null
        localState.update {
            it.copy(
                showAddEntrySheet = false,
                entryError = null,
                entryLeftError = null,
                entryRightError = null,
                pendingConflicts = emptyList(),
                pendingDeviations = emptyList(),
                pendingAffectedWorkouts = null,
            )
        }
    }

    fun updateEntryDraft(text: String) {
        localState.update { it.copy(entryDraftText = text, entryError = null) }
    }

    fun updateEntrySideDraft(side: MeasurementSide, text: String) {
        localState.update {
            when (side) {
                MeasurementSide.LEFT -> it.copy(entryLeftDraftText = text, entryLeftError = null, entryError = null)
                MeasurementSide.RIGHT -> it.copy(entryRightDraftText = text, entryRightError = null, entryError = null)
                MeasurementSide.UNSPECIFIED -> it.copy(entryDraftText = text, entryError = null)
            }
        }
    }

    fun updateEntryMinute(minuteMillis: Long) {
        val normalized = normalizeToMinuteMillis(minuteMillis)
        val futureError = if (isFutureMinute(normalized, clock())) {
            "Нельзя указать будущее время"
        } else {
            null
        }
        localState.update {
            it.copy(
                useCurrentTimeOnSave = false,
                entryMinuteMillis = normalized,
                entryError = futureError,
                pendingConflicts = emptyList(),
                pendingDeviations = emptyList(),
                pendingAffectedWorkouts = null,
            )
        }
    }

    fun submitEntry(skipDeviationCheck: Boolean = false, replaceExisting: Boolean = false) {
        val metric = uiState.value.metric ?: return
        val state = localState.value
        val currentNow = clock()
        val minuteMillis = if (state.useCurrentTimeOnSave && !skipDeviationCheck && !replaceExisting) {
            normalizeToMinuteMillis(currentNow)
        } else {
            normalizeToMinuteMillis(state.entryMinuteMillis)
        }
        if (isFutureMinute(minuteMillis, currentNow)) {
            localState.update { it.copy(entryError = "Нельзя указать будущее время") }
            return
        }
        if (state.useCurrentTimeOnSave) {
            localState.update { it.copy(entryMinuteMillis = minuteMillis) }
        }

        val inputs = mutableListOf<BodyMeasurementInput>()
        if (metric.supportsSide) {
            var leftError: String? = null
            var rightError: String? = null
            if (state.entryLeftDraftText.isNotBlank()) {
                when (val parsed = parseBodyMeasurementValue(state.entryLeftDraftText, metric)) {
                    is MeasurementParseResult.Valid ->
                        inputs += BodyMeasurementInput(metric.id, MeasurementSide.LEFT, parsed.value)
                    is MeasurementParseResult.Invalid -> leftError = parsed.message
                }
            }
            if (state.entryRightDraftText.isNotBlank()) {
                when (val parsed = parseBodyMeasurementValue(state.entryRightDraftText, metric)) {
                    is MeasurementParseResult.Valid ->
                        inputs += BodyMeasurementInput(metric.id, MeasurementSide.RIGHT, parsed.value)
                    is MeasurementParseResult.Invalid -> rightError = parsed.message
                }
            }
            if (leftError != null || rightError != null) {
                localState.update { it.copy(entryLeftError = leftError, entryRightError = rightError) }
                return
            }
            if (inputs.isEmpty()) {
                localState.update { it.copy(entryError = "Введите значение слева или справа") }
                return
            }
        } else {
            when (val parsed = parseBodyMeasurementValue(state.entryDraftText, metric)) {
                is MeasurementParseResult.Invalid -> {
                    localState.update { it.copy(entryError = parsed.message) }
                    return
                }
                is MeasurementParseResult.Valid -> {
                    inputs += BodyMeasurementInput(metric.id, MeasurementSide.UNSPECIFIED, parsed.value)
                }
            }
        }

        viewModelScope.launch {
            if (!skipDeviationCheck) {
                val warnings = inputs.mapNotNull { input ->
                    val previousValue = repository.getLatestValueBefore(metric.id, input.side, minuteMillis)
                    checkBodyMeasurementDeviation(metric, input.value, previousValue, input.side)
                }
                if (warnings.isNotEmpty()) {
                    pendingInputs = inputs
                    pendingMinuteMillis = minuteMillis
                    localState.update { it.copy(pendingDeviations = warnings) }
                    return@launch
                }
            }
            persistEntry(minuteMillis, inputs, replaceExisting)
        }
    }

    fun confirmDeviationWarnings() {
        val inputs = pendingInputs.takeIf { it.isNotEmpty() } ?: return
        val minuteMillis = pendingMinuteMillis ?: return
        val confirmAffectedWorkouts = localState.value.pendingAffectedWorkouts != null
        localState.update { it.copy(pendingDeviations = emptyList(), pendingAffectedWorkouts = null) }
        viewModelScope.launch {
            persistEntry(minuteMillis, inputs, replaceExisting = false, confirmAffectedWorkouts = confirmAffectedWorkouts)
        }
    }

    fun dismissDeviationWarnings() {
        pendingInputs = emptyList()
        pendingMinuteMillis = null
        localState.update { it.copy(pendingDeviations = emptyList(), pendingAffectedWorkouts = null) }
    }

    fun confirmReplaceConflicts() {
        val inputs = pendingInputs.takeIf { it.isNotEmpty() } ?: return
        val minuteMillis = pendingMinuteMillis ?: return
        localState.update { it.copy(pendingConflicts = emptyList()) }
        viewModelScope.launch {
            persistEntry(minuteMillis, inputs, replaceExisting = true)
        }
    }

    fun dismissConflicts() {
        pendingInputs = emptyList()
        pendingMinuteMillis = null
        localState.update {
            it.copy(
                pendingConflicts = emptyList(),
                useCurrentTimeOnSave = false,
            )
        }
    }

    private suspend fun persistEntry(
        minuteMillis: Long,
        inputs: List<BodyMeasurementInput>,
        replaceExisting: Boolean,
        confirmAffectedWorkouts: Boolean = false,
    ) {
        if (!replaceExisting && !confirmAffectedWorkouts && inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }) {
            val affected = repository.countAffectedCompletedWorkouts(minuteMillis)
            if (affected > 0) {
                pendingInputs = inputs
                pendingMinuteMillis = minuteMillis
                localState.update { it.copy(pendingAffectedWorkouts = affected) }
                return
            }
        }
        when (val result = repository.saveEntry(minuteMillis, inputs, replaceExisting)) {
            is SaveEntryResult.Conflict -> {
                pendingInputs = inputs
                pendingMinuteMillis = minuteMillis
                localState.update { it.copy(pendingConflicts = result.conflicts) }
            }
            is SaveEntryResult.Saved -> {
                pendingInputs = emptyList()
                pendingMinuteMillis = null
                val now = clock()
                val currentPeriod = localState.value.period
                val insidePeriod = currentPeriod.includes(minuteMillis, now)
                val event = if (insidePeriod) {
                    null
                } else {
                    BodyMetricChartEvent.MeasurementSavedOutOfPeriod(
                        message = "Замер сохранён",
                        actionLabel = "Показать",
                        targetTimestampMillis = minuteMillis,
                    )
                }
                localState.update {
                    it.copy(
                        showAddEntrySheet = false,
                        entryDraftText = "",
                        entryLeftDraftText = "",
                        entryRightDraftText = "",
                        entryError = null,
                        entryLeftError = null,
                        entryRightError = null,
                        pendingConflicts = emptyList(),
                        pendingDeviations = emptyList(),
                        pendingAffectedWorkouts = null,
                        pendingEvent = event,
                    )
                }
            }
        }
    }

    fun showSavedMeasurement(targetTimestampMillis: Long) {
        val nextPeriod = localState.value.period.expandToInclude(targetTimestampMillis, clock())
        preferencesStore.update { it.copy(chartPeriodSelection = nextPeriod) }
        localState.update {
            it.copy(
                period = nextPeriod,
                selectedPointSide = null,
                selectedPointIndex = null,
            )
        }
    }

    private fun buildUiState(
        metric: BodyMetric?,
        entries: List<BodyMeasurementEntry>,
        local: ChartLocalState,
        now: Long,
    ): BodyMetricChartUiState {
        if (metric == null) {
            return BodyMetricChartUiState(
                metric = null,
                isLoading = false,
                notFound = true,
                period = local.period,
                mode = local.mode,
                visibleSides = local.visibleSides,
                showMovingAverage = local.showMovingAverage,
                showCustomRangeDialog = local.showCustomRangeDialog,
                showAddEntrySheet = local.showAddEntrySheet,
                useCurrentTimeOnSave = local.useCurrentTimeOnSave,
                entryDraftText = local.entryDraftText,
                entryLeftDraftText = local.entryLeftDraftText,
                entryRightDraftText = local.entryRightDraftText,
                entryMinuteMillis = local.entryMinuteMillis,
                entryError = local.entryError,
                entryLeftError = local.entryLeftError,
                entryRightError = local.entryRightError,
                pendingConflicts = local.pendingConflicts,
                pendingDeviations = local.pendingDeviations,
                pendingAffectedWorkouts = local.pendingAffectedWorkouts,
                pendingEvent = local.pendingEvent,
            )
        }

        val paired = if (metric.supportsSide) {
            buildPairedChartSeries(
                metric = metric,
                entries = entries,
                period = local.period,
                mode = local.mode,
                nowMillis = now,
            )
        } else {
            emptyMap()
        }
        val series = if (metric.supportsSide) {
            paired[MeasurementSide.LEFT] ?: BodyMetricChartSeries(
                side = MeasurementSide.LEFT,
                points = emptyList(),
                periodChange = BodyMetricPeriodChange.Empty,
                minValue = null,
                maxValue = null,
                hasNegativeValues = false,
            )
        } else {
            buildChartSeries(
                metric = metric,
                entries = entries,
                period = local.period,
                mode = local.mode,
                nowMillis = now,
                side = MeasurementSide.UNSPECIFIED,
            )
        }
        val maPoints = if (metric.id == BuiltInBodyMetrics.BODY_WEIGHT_ID) {
            computeBodyWeightMovingAverage(
                metric = metric,
                entries = entries,
                period = local.period,
                nowMillis = now,
            )
        } else {
            emptyList()
        }
        val validSide = local.selectedPointSide
        val validIndex = local.selectedPointIndex?.takeIf { idx ->
            val pts = if (metric.supportsSide && validSide != null) paired[validSide]?.points else series.points
            pts != null && idx in pts.indices
        }
        val comparison = validIndex?.let { idx ->
            val pts = if (metric.supportsSide && validSide != null) paired[validSide]?.points else series.points
            pts?.getOrNull(idx)?.let { computeSameEntrySideComparison(metric, entries, it.entryId) }
        }
        return BodyMetricChartUiState(
            metric = metric,
            isLoading = false,
            notFound = false,
            period = local.period,
            mode = local.mode,
            series = series,
            sideSeries = paired,
            visibleSides = local.visibleSides,
            showMovingAverage = local.showMovingAverage,
            movingAveragePoints = maPoints,
            selectedPointSide = if (validIndex != null) validSide else null,
            selectedPointIndex = validIndex,
            selectedPointSideComparison = comparison,
            showCustomRangeDialog = local.showCustomRangeDialog,
            showAddEntrySheet = local.showAddEntrySheet,
            useCurrentTimeOnSave = local.useCurrentTimeOnSave,
            entryDraftText = local.entryDraftText,
            entryLeftDraftText = local.entryLeftDraftText,
            entryRightDraftText = local.entryRightDraftText,
            entryMinuteMillis = local.entryMinuteMillis,
            entryError = local.entryError,
            entryLeftError = local.entryLeftError,
            entryRightError = local.entryRightError,
            pendingConflicts = local.pendingConflicts,
            pendingDeviations = local.pendingDeviations,
                pendingAffectedWorkouts = local.pendingAffectedWorkouts,
            pendingEvent = local.pendingEvent,
        )
    }
}
