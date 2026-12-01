package com.delaynore.fitty.ui.programs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.DAY_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.PROGRAM_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.evaluateTextLimit
import com.delaynore.fitty.domain.validateDayName
import com.delaynore.fitty.domain.validateProgramName
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.limitSupportingText
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.SwipeToRevealDelete
import com.delaynore.fitty.ui.UiEventEffect

@Composable
internal fun ProgramEditorScreen(
    viewModel: ProgramEditorViewModel,
    onBack: () -> Unit,
    onEditDay: (Long) -> Unit,
    onSaved: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    UiEventEffect(
        state.pendingEvent?.takeUnless { it is ProgramEditorEvent.DayFinished },
        viewModel::consumeEvent,
    ) { event ->
        when (event) {
            is ProgramEditorEvent.OpenDay -> onEditDay(event.id)
            ProgramEditorEvent.Saved -> onSaved()
            ProgramEditorEvent.DayFinished -> Unit
        }
    }
    ProgramEditorContent(
        state, onBack,
        onNameChange = viewModel::changeName,
        onAlternatingWeeksChange = viewModel::setAlternatingWeeks,
        onLightWeekRuleChange = viewModel::changeLightWeekRule,
        onRemoveDay = viewModel::removeDay,
        onRestoreDay = viewModel::restoreDay,
        onOpenDay = viewModel::openDay,
        onAddDay = viewModel::addDay,
        onSave = viewModel::saveProgram,
    )
}

@Composable
internal fun ProgramEditorContent(
    state: ProgramEditorUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onAlternatingWeeksChange: (Boolean) -> Unit,
    onLightWeekRuleChange: (LightWeekRule) -> Unit,
    onRemoveDay: (Long) -> Unit,
    onRestoreDay: (Long) -> Unit,
    onOpenDay: (Long) -> Unit,
    onAddDay: () -> Unit,
    onSave: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var showRuleSheet by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxHeight()) {
        ScreenColumn(Modifier.weight(1f)) {
            PageHeader(
                if (state.editingExistingProgram) "Редактирование программы" else "Новая программа",
                onBack,
            )
            val programNameLimit = evaluateTextLimit(state.name, PROGRAM_NAME_MAX_GRAPHEMES)
            val programNameError = validateProgramName(state.name)
                ?.takeIf { state.showProgramErrors || programNameLimit.isOverLimit }
            DraftTextField(
                value = state.name,
                resetKey = state.draftVersion,
                onValueChange = onNameChange,
                label = { Text("Название программы") },
                singleLine = true,
                enabled = !state.saving,
                isError = programNameError != null,
                supportingText = limitSupportingText(programNameLimit, programNameError),
                modifier = Modifier.fillMaxWidth().testTag("program-name"),
            )
            WeeksAndLoadCard(
                alternatingWeeks = state.alternatingWeeks,
                lightWeekRule = state.lightWeekRule,
                manualLightOverridesCount = state.manualLightOverridesCount,
                enabled = !state.saving,
                onAlternatingWeeksChange = {
                    focus.clearFocus()
                    onAlternatingWeeksChange(it)
                },
                onOpenRuleSheet = {
                    focus.clearFocus()
                    showRuleSheet = true
                },
            )
            Text("Тренировочные дни", style = MaterialTheme.typography.titleMedium)
            state.visibleDays.forEach { day ->
                key(day.id) {
                    val name = day.name.ifBlank { "День без названия" }
                    SwipeToRevealDelete(
                        description = "Удалить день «$name»",
                        modifier = Modifier.testTag("training-day-$name"),
                        onDelete = { if (!state.saving) onRemoveDay(day.id) },
                    ) {
                        Surface(
                            onClick = {
                                focus.clearFocus()
                                onOpenDay(day.id)
                            },
                            enabled = !state.saving,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ListTitleText(
                                    name,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text("Упражнения: ${day.exercises.size}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = {
                    focus.clearFocus()
                    onAddDay()
                },
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Добавить день") }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            if (state.removedDays.isNotEmpty()) {
                Column(
                    Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    state.removedDays.forEach { day ->
                        key(day.id) {
                            val name = day.name.ifBlank { "День без названия" }
                            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CompactText("Удалён день «$name»", Modifier.weight(1f))
                                    TextButton(
                                        onClick = { onRestoreDay(day.id) },
                                        enabled = !state.saving,
                                        modifier = Modifier.semantics { contentDescription = "Вернуть день «$name»" },
                                    ) { Text("Вернуть") }
                                }
                            }
                        }
                    }
                }
            }
            Button(
                onClick = {
                    focus.clearFocus()
                    onSave()
                },
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("Сохранить программу") }
        }
    }
    if (showRuleSheet) {
        LightWeekRuleSheet(
            selectedRule = state.lightWeekRule,
            onSelectRule = onLightWeekRuleChange,
            onDismiss = { showRuleSheet = false },
        )
    }
}

@Composable
internal fun TrainingDayEditorScreen(
    viewModel: ProgramEditorViewModel,
    dayId: Long,
    onMissingDay: () -> Unit,
    onBack: () -> Unit,
    onPickExercise: (Long?) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, state.editing, dayId) {
        val current = viewModel.uiState.value
        if (current.editing && current.editingDayId != dayId) {
            if (current.visibleDays.any { it.id == dayId }) viewModel.selectEditingDay(dayId)
            else onMissingDay()
        }
    }
    if (state.editingDayId != dayId) return

    UiEventEffect(state.pendingEvent as? ProgramEditorEvent.DayFinished, viewModel::consumeEvent) { onBack() }
    val day = state.editingDay ?: return
    key(state.draftVersion, day.id) {
        TrainingDayEditorContent(
            day = day,
            showErrors = state.showDayErrors,
            onBack = onBack,
            onPickExercise = onPickExercise,
            onDayNameChange = viewModel::changeDayName,
            onChangeExercise = viewModel::changeExercise,
            onDeleteExercise = viewModel::deleteExercise,
            onMoveExercise = viewModel::moveExercise,
            onSave = viewModel::finishDay,
        )
    }
}

@Composable
internal fun TrainingDayEditorContent(
    day: TrainingDayDraft,
    showErrors: Boolean,
    onBack: () -> Unit,
    onPickExercise: (Long?) -> Unit,
    onDayNameChange: (String) -> Unit,
    onChangeExercise: (Long, (ExerciseDraft) -> ExerciseDraft) -> Unit,
    onDeleteExercise: (Long) -> Unit,
    onMoveExercise: (Long, Int) -> Unit,
    onSave: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val scrollState = rememberScrollState()
    var viewport by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Column(Modifier.fillMaxHeight()) {
        ScreenColumn(
            modifier = Modifier.weight(1f).onGloballyPositioned { viewport = it }.testTag("day-editor-scroll"),
            scrollState = scrollState,
        ) {
            PageHeader("Тренировочный день", onBack)
            val dayNameLimit = evaluateTextLimit(day.name, DAY_NAME_MAX_GRAPHEMES)
            val dayNameError = validateDayName(day.name)
                ?.takeIf { showErrors || dayNameLimit.isOverLimit }
            DraftTextField(
                value = day.name,
                resetKey = day.id,
                onValueChange = onDayNameChange,
                label = { Text("Название дня") },
                singleLine = true,
                isError = dayNameError != null,
                supportingText = limitSupportingText(dayNameLimit, dayNameError),
                modifier = Modifier.fillMaxWidth().testTag("day-name"),
            )
            DayExercisesEditor(
                day = day,
                showErrors = showErrors,
                scrollState = scrollState,
                viewport = { viewport },
                onPickExercise = onPickExercise,
                onChange = onChangeExercise,
                onDelete = onDeleteExercise,
                onMove = onMoveExercise,
            )
            if (showErrors && day.exercises.isEmpty()) {
                Text("Добавь хотя бы одно упражнение", color = MaterialTheme.colorScheme.error)
            }
        }
        Button(
            onClick = {
                focus.clearFocus()
                onSave()
            },
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)
                .heightIn(min = 52.dp),
        ) { Text("Сохранить день") }
    }
}
