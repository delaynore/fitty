package com.delaynore.fitty.ui.measurements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyMeasurementsRepository
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricConflict
import com.delaynore.fitty.domain.BodyMetricPreset
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.CustomMetricSaveResult
import com.delaynore.fitty.domain.DeviationWarning
import com.delaynore.fitty.domain.MeasurementParseResult
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.checkBodyMeasurementDeviation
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

internal sealed interface BodyMeasurementsEvent {
    data class ShowMessage(val text: String) : BodyMeasurementsEvent
}

internal data class BodyMeasurementsUiState(
    val summaries: List<BodyMetricSummary> = emptyList(),
    val presets: List<BodyMetricPreset> = emptyList(),
    val selectedEntryPresetId: String? = null,
    val extraEntryMetricIds: Set<String> = emptySet(),
    val isPresetsSheetOpen: Boolean = false,
    val isEntrySheetOpen: Boolean = false,
    val useCurrentTimeOnSave: Boolean = true,
    val entryMinuteMillis: Long = 0L,
    val draftValues: Map<MeasurementFieldKey, String> = emptyMap(),
    val fieldErrors: Map<MeasurementFieldKey, String> = emptyMap(),
    val timeError: String? = null,
    val isSaving: Boolean = false,
    val pendingConflicts: List<BodyMetricConflict> = emptyList(),
    val pendingDeviationWarnings: List<DeviationWarning> = emptyList(),
    val pendingAffectedWorkoutsCount: Int? = null,
    val customMetricEditor: CustomMetricEditorState? = null,
    val pendingEvent: BodyMeasurementsEvent? = null,
) {
    val entrySummaries: List<BodyMetricSummary>
        get() {
            val byId = summaries.groupBy { it.metric.id }
            val preset = selectedEntryPresetId?.let { id -> presets.firstOrNull { it.id == id } }
            val baseSummaries = if (preset != null) {
                preset.metricIds.flatMap { byId[it].orEmpty() }
            } else {
                val pinned = summaries.filter { it.metric.isPinned }
                pinned.ifEmpty { summaries }
            }
            if (extraEntryMetricIds.isEmpty()) return baseSummaries
            val baseMetricIds = baseSummaries.map { it.metric.id }.toSet()
            val extraSummaries = extraEntryMetricIds
                .filterNot { it in baseMetricIds }
                .flatMap { byId[it].orEmpty() }
            return baseSummaries + extraSummaries
        }
}

internal class BodyMeasurementsViewModel(
    private val repository: BodyMeasurementsRepository,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val initialMinuteMillis = normalizeToMinuteMillis(nowMillis())
    private val localState = MutableStateFlow(
        BodyMeasurementsUiState(entryMinuteMillis = initialMinuteMillis),
    )

    val uiState: StateFlow<BodyMeasurementsUiState> = combine(
        repository.summaries,
        repository.presets,
        localState,
    ) { summaries, presets, state ->
        val selected = state.selectedEntryPresetId?.takeIf { id -> presets.any { it.id == id } }
        state.copy(
            summaries = summaries,
            presets = presets,
            selectedEntryPresetId = selected,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BodyMeasurementsUiState(entryMinuteMillis = initialMinuteMillis),
    )

    fun openPresetsSheet() {
        localState.update { it.copy(isPresetsSheetOpen = true) }
    }

    fun dismissPresetsSheet() {
        localState.update { it.copy(isPresetsSheetOpen = false) }
    }

    fun selectEntryPreset(presetId: String?) {
        localState.update { it.copy(selectedEntryPresetId = presetId) }
    }

    fun addEntryMetric(metricId: String) {
        localState.update { state ->
            state.copy(extraEntryMetricIds = state.extraEntryMetricIds + metricId)
        }
    }

    fun togglePin(metricId: String, isPinned: Boolean) {
        viewModelScope.launch {
            repository.setMetricPinned(metricId, isPinned)
        }
    }

    fun reorderPinnedMetric(metricId: String, targetIndex: Int) {
        val pinnedIds = uiState.value.summaries
            .filter { it.metric.isPinned }
            .map { it.metric.id }
            .distinct()
            .toMutableList()
        val currentIndex = pinnedIds.indexOf(metricId)
        if (currentIndex < 0 || targetIndex !in pinnedIds.indices || targetIndex == currentIndex) return
        val item = pinnedIds.removeAt(currentIndex)
        pinnedIds.add(targetIndex, item)
        viewModelScope.launch {
            repository.reorderPinnedMetrics(pinnedIds)
        }
    }

    fun movePinnedMetricUp(metricId: String) {
        movePinnedMetric(metricId, delta = -1)
    }

    fun movePinnedMetricDown(metricId: String) {
        movePinnedMetric(metricId, delta = 1)
    }

    private fun movePinnedMetric(metricId: String, delta: Int) {
        val pinnedIds = uiState.value.summaries
            .filter { it.metric.isPinned }
            .map { it.metric.id }
            .distinct()
            .toMutableList()
        val index = pinnedIds.indexOf(metricId)
        val target = index + delta
        if (index < 0 || target !in pinnedIds.indices) return
        val item = pinnedIds.removeAt(index)
        pinnedIds.add(target, item)
        viewModelScope.launch {
            repository.reorderPinnedMetrics(pinnedIds)
        }
    }

    fun savePreset(id: String?, name: String, metricIds: List<String>) {
        viewModelScope.launch {
            repository.savePreset(id = id, name = name, metricIds = metricIds)
        }
    }

    fun deletePreset(presetId: String) {
        viewModelScope.launch {
            repository.deletePreset(presetId)
        }
    }

    fun currentTimeMillis(): Long = nowMillis()

    fun consumeEvent(event: BodyMeasurementsEvent) {
        localState.update { if (it.pendingEvent == event) it.copy(pendingEvent = null) else it }
    }

    fun openEntrySheet() {
        val currentMinute = normalizeToMinuteMillis(nowMillis())
        localState.update {
            it.copy(
                isEntrySheetOpen = true,
                useCurrentTimeOnSave = true,
                entryMinuteMillis = currentMinute,
                extraEntryMetricIds = emptySet(),
                draftValues = emptyMap(),
                fieldErrors = emptyMap(),
                timeError = null,
                pendingConflicts = emptyList(),
                pendingDeviationWarnings = emptyList(),
            )
        }
    }

    fun updateUseCurrentTimeOnSave(enabled: Boolean) {
        localState.update {
            if (enabled) {
                it.copy(
                    useCurrentTimeOnSave = true,
                    timeError = null,
                    pendingConflicts = emptyList(),
                    pendingDeviationWarnings = emptyList(),
                )
            } else {
                it.copy(
                    useCurrentTimeOnSave = false,
                    entryMinuteMillis = normalizeToMinuteMillis(nowMillis()),
                    timeError = null,
                    pendingConflicts = emptyList(),
                    pendingDeviationWarnings = emptyList(),
                )
            }
        }
    }

    fun dismissEntrySheet() {
        localState.update {
            it.copy(
                isEntrySheetOpen = false,
                extraEntryMetricIds = emptySet(),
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
        localState.update { state ->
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
        localState.update {
            it.copy(
                useCurrentTimeOnSave = false,
                entryMinuteMillis = normalized,
                timeError = futureError,
                pendingConflicts = emptyList(),
                pendingDeviationWarnings = emptyList(),
            )
        }
    }

    fun dismissConflicts() {
        localState.update {
            it.copy(
                pendingConflicts = emptyList(),
                useCurrentTimeOnSave = false,
            )
        }
    }

    fun confirmReplaceConflicts() {
        submitEntry(replaceExisting = true, ignoreDeviationWarning = true, ignoreAffectedWorkouts = true)
    }

    fun dismissDeviationWarnings() {
        localState.update { it.copy(pendingDeviationWarnings = emptyList()) }
    }

    fun confirmDeviationWarnings() {
        submitEntry(replaceExisting = false, ignoreDeviationWarning = true)
    }

    fun dismissAffectedWorkoutsWarning() {
        localState.update { it.copy(pendingAffectedWorkoutsCount = null) }
    }

    fun confirmAffectedWorkoutsWarning() {
        submitEntry(replaceExisting = false, ignoreDeviationWarning = true, ignoreAffectedWorkouts = true)
    }

    fun openCreateCustomMetric() {
        localState.update { it.copy(customMetricEditor = CustomMetricEditorState()) }
    }

    fun openEditCustomMetric(metric: BodyMetric) {
        if (metric.isBuiltIn) return
        viewModelScope.launch {
            val count = repository.countMeasurementsForMetric(metric.id)
            localState.update {
                it.copy(
                    customMetricEditor = CustomMetricEditorState(
                        editingMetricId = metric.id,
                        name = metric.name,
                        unit = metric.unit,
                        supportsSide = metric.supportsSide,
                        measurementCount = count,
                    ),
                )
            }
        }
    }

    fun dismissCustomMetricEditor() {
        localState.update { it.copy(customMetricEditor = null) }
    }

    fun updateCustomMetricName(name: String) {
        localState.update { state ->
            state.copy(customMetricEditor = state.customMetricEditor?.copy(name = name, nameError = null))
        }
    }

    fun updateCustomMetricUnit(unit: String) {
        localState.update { state ->
            state.copy(customMetricEditor = state.customMetricEditor?.copy(unit = unit))
        }
    }

    fun updateCustomMetricSupportsSide(supportsSide: Boolean) {
        localState.update { state ->
            state.copy(customMetricEditor = state.customMetricEditor?.copy(supportsSide = supportsSide))
        }
    }

    fun saveCustomMetric() {
        val editor = localState.value.customMetricEditor ?: return
        viewModelScope.launch {
            localState.update { it.copy(customMetricEditor = it.customMetricEditor?.copy(isSaving = true, nameError = null)) }
            val result = if (editor.editingMetricId == null) {
                repository.createCustomMetric(
                    name = editor.name,
                    unit = editor.unit,
                    supportsSide = editor.supportsSide,
                    createdAtMillis = nowMillis(),
                )
            } else {
                repository.updateCustomMetric(
                    metricId = editor.editingMetricId,
                    name = editor.name,
                    unit = editor.unit,
                    supportsSide = editor.supportsSide,
                )
            }
            when (result) {
                is CustomMetricSaveResult.Success -> {
                    val message = if (editor.isEditing) "Показатель обновлён" else "Показатель создан"
                    localState.update {
                        it.copy(
                            customMetricEditor = null,
                            pendingEvent = BodyMeasurementsEvent.ShowMessage(message),
                        )
                    }
                }
                is CustomMetricSaveResult.InvalidName -> {
                    localState.update {
                        it.copy(customMetricEditor = it.customMetricEditor?.copy(isSaving = false, nameError = result.message))
                    }
                }
                is CustomMetricSaveResult.DuplicateName -> {
                    localState.update {
                        it.copy(
                            customMetricEditor = it.customMetricEditor?.copy(
                                isSaving = false,
                                nameError = "Показатель «${result.name}» уже существует",
                            ),
                        )
                    }
                }
                CustomMetricSaveResult.NotFound, CustomMetricSaveResult.NotCustomMetric -> {
                    localState.update { it.copy(customMetricEditor = null) }
                }
            }
        }
    }

    fun archiveEditingCustomMetric() {
        val metricId = localState.value.customMetricEditor?.editingMetricId ?: return
        viewModelScope.launch {
            val archived = repository.setMetricArchived(metricId, archived = true)
            if (archived) {
                localState.update {
                    it.copy(
                        customMetricEditor = null,
                        pendingEvent = BodyMeasurementsEvent.ShowMessage("Показатель перенесён в архив"),
                    )
                }
            }
        }
    }

    fun requestDeleteEditingCustomMetric() {
        localState.update { state ->
            state.copy(customMetricEditor = state.customMetricEditor?.copy(isDeleteConfirmOpen = true))
        }
    }

    fun dismissDeleteEditingCustomMetric() {
        localState.update { state ->
            state.copy(customMetricEditor = state.customMetricEditor?.copy(isDeleteConfirmOpen = false))
        }
    }

    fun confirmDeleteEditingCustomMetric() {
        val metricId = localState.value.customMetricEditor?.editingMetricId ?: return
        viewModelScope.launch {
            val deletedCount = repository.deleteCustomMetric(metricId)
            localState.update {
                it.copy(
                    customMetricEditor = null,
                    pendingEvent = BodyMeasurementsEvent.ShowMessage("Показатель удалён (замеров: $deletedCount)"),
                )
            }
        }
    }

    fun submitEntry(
        replaceExisting: Boolean = false,
        ignoreDeviationWarning: Boolean = false,
        ignoreAffectedWorkouts: Boolean = false,
    ) {
        val state = uiState.value
        val currentNow = nowMillis()
        val minuteMillis = if (state.useCurrentTimeOnSave && !replaceExisting && !ignoreDeviationWarning) {
            normalizeToMinuteMillis(currentNow)
        } else {
            normalizeToMinuteMillis(state.entryMinuteMillis)
        }
        if (isFutureMinute(minuteMillis, currentNow)) {
            localState.update { it.copy(timeError = "Нельзя сохранить замер в будущем") }
            return
        }
        if (state.useCurrentTimeOnSave) {
            localState.update { it.copy(entryMinuteMillis = minuteMillis) }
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
            localState.update { it.copy(fieldErrors = errors) }
            return
        }
        if (inputs.isEmpty()) {
            localState.update {
                it.copy(pendingEvent = BodyMeasurementsEvent.ShowMessage("Заполните хотя бы один показатель"))
            }
            return
        }

        viewModelScope.launch {
            localState.update {
                it.copy(
                    isSaving = true,
                    pendingDeviationWarnings = emptyList(),
                    pendingAffectedWorkoutsCount = null,
                )
            }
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
                        localState.update {
                            it.copy(isSaving = false, pendingDeviationWarnings = warnings)
                        }
                        return@launch
                    }
                }

                if (!ignoreAffectedWorkouts && inputs.any { it.metricId == BuiltInBodyMetrics.BODY_WEIGHT_ID }) {
                    val affected = repository.countAffectedCompletedWorkouts(minuteMillis)
                    if (affected > 0) {
                        localState.update {
                            it.copy(isSaving = false, pendingAffectedWorkoutsCount = affected)
                        }
                        return@launch
                    }
                }

                when (val result = repository.saveEntry(minuteMillis, inputs, replaceExisting)) {
                    is SaveEntryResult.Conflict -> {
                        localState.update {
                            it.copy(isSaving = false, pendingConflicts = result.conflicts)
                        }
                    }
                    is SaveEntryResult.Saved -> {
                        val message = if (result.affectedCompletedWorkouts > 0) {
                            "Замеры сохранены. Затронуто тренировок: ${result.affectedCompletedWorkouts}"
                        } else {
                            "Замеры сохранены"
                        }
                        localState.update {
                            it.copy(
                                isSaving = false,
                                isEntrySheetOpen = false,
                                extraEntryMetricIds = emptySet(),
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
                localState.update { if (it.isSaving) it.copy(isSaving = false) else it }
            }
        }
    }
}
