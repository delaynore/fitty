package com.delaynore.fitty.ui.programs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.domain.DAY_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.PROGRAM_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.evaluateTextLimit
import com.delaynore.fitty.domain.validateDayName
import com.delaynore.fitty.domain.validateProgramName
import com.delaynore.fitty.ui.AnchoredMenuAction
import com.delaynore.fitty.ui.DragHandleZone
import com.delaynore.fitty.ui.DragReorderState
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyAnchoredMenu
import com.delaynore.fitty.ui.FittyUndoSnackbar
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.ScreenColumn
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.dragReorderItem
import com.delaynore.fitty.ui.limitSupportingText
import com.delaynore.fitty.ui.rememberDragReorderState
import com.delaynore.fitty.ui.theme.FittyTheme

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
        state = state,
        onBack = onBack,
        onNameChange = viewModel::changeName,
        onAlternatingWeeksChange = viewModel::setAlternatingWeeks,
        onLightWeekRuleChange = viewModel::changeLightWeekRule,
        onMoveDay = viewModel::moveDay,
        onDuplicateDay = viewModel::duplicateDay,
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
    onMoveDay: (Long, Int) -> Unit = { _, _ -> },
    onDuplicateDay: (Long) -> Unit = {},
    onRemoveDay: (Long) -> Unit,
    onRestoreDay: (Long) -> Unit,
    onOpenDay: (Long) -> Unit,
    onAddDay: () -> Unit,
    onSave: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var showRuleSheet by remember { mutableStateOf(false) }
    val reorderState = rememberDragReorderState()

    BoxWithConstraints(Modifier.fillMaxHeight()) {
        val sideZoneWidth = if (maxWidth <= 360.dp) 40.dp else 44.dp
        Column(Modifier.fillMaxHeight()) {
            ScreenColumn(Modifier.weight(1f)) {
                PageHeader(
                    if (state.editingExistingProgram) "Редактирование программы" else "Новая программа",
                    onBack,
                )
                if (state.hasRunningWorkout) {
                    ActiveWorkoutEditorBanner()
                }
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
                val dayIds = state.visibleDays.map { it.id }
                state.visibleDays.forEachIndexed { index, day ->
                    key(day.id) {
                        TrainingDayCard(
                            day = day,
                            index = index,
                            dayCount = state.visibleDays.size,
                            dayIds = dayIds,
                            sideZoneWidth = sideZoneWidth,
                            showInvalid = state.showProgramErrors && !day.valid,
                            showManualLightPill = state.alternatingWeeks && day.manualLightOverridesCount > 0,
                            enabled = !state.saving,
                            reorderState = reorderState,
                            onMove = onMoveDay,
                            onOpen = {
                                focus.clearFocus()
                                onOpenDay(day.id)
                            },
                            onDuplicate = {
                                focus.clearFocus()
                                onDuplicateDay(day.id)
                            },
                            onDelete = {
                                focus.clearFocus()
                                onRemoveDay(day.id)
                            },
                        )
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.pendingDayUndo?.let { undo ->
                    val name = undo.day.name.ifBlank { "День без названия" }
                    FittyUndoSnackbar(
                        undoKey = undo.token,
                        message = "Удалён день «$name»",
                        actionLabel = "Отменить",
                        actionContentDescription = "Вернуть день «$name»",
                        enabled = !state.saving,
                        onUndo = { onRestoreDay(undo.day.id) },
                    )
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
private fun ActiveWorkoutEditorBanner() {
    val transition = rememberInfiniteTransition(label = "editor-running-banner")
    val dotAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "editor-running-dot",
    )
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary),
            )
            Row(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "●",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.alpha(dotAlpha),
                )
                Text(
                    text = "Идёт тренировка — изменения применятся к будущим тренировкам.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TrainingDayCard(
    day: TrainingDayDraft,
    index: Int,
    dayCount: Int,
    dayIds: List<Long>,
    sideZoneWidth: Dp,
    showInvalid: Boolean,
    showManualLightPill: Boolean,
    enabled: Boolean,
    reorderState: DragReorderState,
    onMove: (Long, Int) -> Unit,
    onOpen: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val name = day.name.ifBlank { "День без названия" }
    val isDragging = reorderState.draggingId == day.id
    val containerColor = when {
        isDragging -> MaterialTheme.colorScheme.surfaceContainer
        showInvalid -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val border = when {
        isDragging -> BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
        showInvalid -> BorderStroke(1.dp, FittyTheme.colors.errorBorder)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("training-day-$name")
            .dragReorderItem(day.id, reorderState),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DragHandleZone(
                id = day.id,
                index = index,
                itemCount = dayCount,
                orderedIds = dayIds,
                itemLabel = name,
                enabled = enabled && dayCount > 1,
                reorderState = reorderState,
                onMove = onMove,
                modifier = Modifier
                    .width(sideZoneWidth)
                    .fillMaxHeight()
                    .heightIn(min = 60.dp),
            )

            VerticalDivider(
                modifier = Modifier.fillMaxHeight(),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(enabled = enabled, onClick = onOpen)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ListTitleText(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Упражнения: ${day.exercises.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (showManualLightPill) {
                        Surface(
                            shape = CircleShape,
                            color = FittyTheme.colors.loadLightContainer,
                            border = BorderStroke(1.dp, FittyTheme.colors.loadLightBorder),
                        ) {
                            Text(
                                text = "Своя лёгкая: ${day.manualLightOverridesCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.onLoadLightContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (showInvalid) {
                    day.validationMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            VerticalDivider(
                modifier = Modifier.fillMaxHeight(),
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            Box(
                modifier = Modifier
                    .width(sideZoneWidth)
                    .fillMaxHeight()
                    .heightIn(min = 60.dp)
                    .semantics { contentDescription = "Меню дня «$name»" }
                    .clickable(enabled = enabled, role = Role.Button) { menuExpanded = true },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "⋮",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FittyAnchoredMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    actions = listOf(
                        AnchoredMenuAction(label = "Редактировать", enabled = enabled, onClick = onOpen),
                        AnchoredMenuAction(label = "Дублировать", enabled = enabled, onClick = onDuplicate),
                        AnchoredMenuAction(label = "Удалить", destructive = true, enabled = enabled, onClick = onDelete),
                    ),
                )
            }
        }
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

    val handleBack = {
        viewModel.leaveDayEditor()
        onBack()
    }
    BackHandler(onBack = handleBack)
    UiEventEffect(state.pendingEvent as? ProgramEditorEvent.DayFinished, viewModel::consumeEvent) { onBack() }
    val day = state.editingDay ?: return
    key(state.draftVersion, day.id) {
        TrainingDayEditorContent(
            day = day,
            title = if (state.isCopyDaySession) "Копия дня" else "Тренировочный день",
            expandedExerciseId = state.expandedExerciseId,
            alternatingWeeks = state.alternatingWeeks,
            lightWeekRule = state.lightWeekRule,
            pendingExerciseUndo = state.pendingExerciseUndo?.takeIf { it.dayId == day.id },
            showErrors = state.showDayErrors,
            onBack = handleBack,
            onPickExercise = onPickExercise,
            onDayNameChange = viewModel::changeDayName,
            onToggleExercise = viewModel::toggleExerciseExpanded,
            onCollapseExercise = viewModel::collapseExercise,
            onChangeExercise = viewModel::changeExercise,
            onResetLightToRule = viewModel::resetExerciseLightToRule,
            onEnableManualLight = viewModel::enableManualLightForExercise,
            onDeleteExercise = viewModel::deleteExercise,
            onRestoreExercise = viewModel::restoreExercise,
            onMoveExercise = viewModel::moveExercise,
            onSave = viewModel::finishDay,
        )
    }
}

@Composable
internal fun TrainingDayEditorContent(
    day: TrainingDayDraft,
    title: String = "Тренировочный день",
    expandedExerciseId: Long? = null,
    alternatingWeeks: Boolean = false,
    lightWeekRule: LightWeekRule = LightWeekRule.EASIER_SETS,
    pendingExerciseUndo: PendingExerciseUndo? = null,
    showErrors: Boolean,
    onBack: () -> Unit,
    onPickExercise: (Long?) -> Unit,
    onDayNameChange: (String) -> Unit,
    onToggleExercise: (Long) -> Unit = {},
    onCollapseExercise: () -> Unit = {},
    onChangeExercise: (Long, (ExerciseDraft) -> ExerciseDraft) -> Unit,
    onResetLightToRule: (Long) -> Unit = {},
    onEnableManualLight: (Long) -> Unit = {},
    onDeleteExercise: (Long) -> Unit,
    onRestoreExercise: () -> Unit = {},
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
            PageHeader(title, onBack)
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
                expandedExerciseId = expandedExerciseId,
                alternatingWeeks = alternatingWeeks,
                lightWeekRule = lightWeekRule,
                showErrors = showErrors,
                scrollState = scrollState,
                viewport = { viewport },
                onToggleExpanded = onToggleExercise,
                onCollapseExpanded = onCollapseExercise,
                onPickExercise = onPickExercise,
                onChange = onChangeExercise,
                onResetLightToRule = onResetLightToRule,
                onEnableManualLight = onEnableManualLight,
                onDelete = onDeleteExercise,
                onMove = onMoveExercise,
            )
            if (showErrors && day.exercises.isEmpty()) {
                Text("Добавь хотя бы одно упражнение", color = MaterialTheme.colorScheme.error)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            pendingExerciseUndo?.let { undo ->
                FittyUndoSnackbar(
                    undoKey = undo.token,
                    message = "Удалено «${undo.exercise.name}»",
                    actionLabel = "Отменить",
                    actionContentDescription = "Вернуть упражнение «${undo.exercise.name}»",
                    onUndo = onRestoreExercise,
                )
            }
            Button(
                onClick = {
                    focus.clearFocus()
                    onSave()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) { Text("Сохранить день") }
        }
    }
}
