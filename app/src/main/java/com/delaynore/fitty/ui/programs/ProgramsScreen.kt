package com.delaynore.fitty.ui.programs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.delaynore.fitty.data.programs.ProgramSelection
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.domain.ProgramMovementCoverage
import com.delaynore.fitty.domain.ProgramMovementCoverageItem
import com.delaynore.fitty.domain.ProgramMovementRole
import com.delaynore.fitty.domain.formatRecommendation
import com.delaynore.fitty.ui.AnchoredMenuAction
import com.delaynore.fitty.ui.FittyAnchoredMenu
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.ListTitleText
import com.delaynore.fitty.ui.PageHeader
import com.delaynore.fitty.ui.PulsingStatusDot
import com.delaynore.fitty.ui.UiEventEffect
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

@Composable
internal fun ProgramsScreen(
    viewModel: ProgramsViewModel,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpenProgram: (Long) -> Unit,
    onSelected: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    UiEventEffect(state.pendingEvent, viewModel::consumeEvent) { onSelected() }
    ProgramsContent(
        state = state,
        onBack = onBack,
        onCreate = onCreate,
        onOpenProgram = onOpenProgram,
        onSelect = viewModel::selectProgram,
        onToggleExpanded = viewModel::toggleExpanded,
        onRequestDelete = viewModel::requestDeleteProgram,
        onConfirmSwitch = viewModel::confirmSwitchProgram,
        onDismissSwitch = viewModel::dismissSwitchConfirmation,
        onConfirmDelete = viewModel::confirmDeleteProgram,
        onDismissDelete = viewModel::dismissDeleteConfirmation,
    )
}

@Composable
internal fun ProgramsContent(
    state: ProgramsUiState,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpenProgram: (Long) -> Unit,
    onSelect: (Long) -> Unit,
    onToggleExpanded: (Long) -> Unit,
    onRequestDelete: (Long) -> Unit,
    onConfirmSwitch: () -> Unit,
    onDismissSwitch: () -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sideZoneWidth = if (maxWidth <= 360.dp) 44.dp else 48.dp
        val entries = state.programs

        Column(Modifier.fillMaxSize()) {
            Box(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                PageHeader("МОИ ПРОГРАММЫ", onBack)
            }

            when {
                entries == null -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                entries.isEmpty() -> {
                    EmptyProgramsState(
                        error = state.error,
                        onCreate = onCreate,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(entries, key = { it.id }) { program ->
                            val isRunning = state.inProgressWorkout?.matchesProgram(program.id, program.name) == true
                            ProgramCard(
                                program = program,
                                movementCoverage = state.movementCoverageByProgramId[program.id],
                                expanded = program.id in state.expandedProgramIds,
                                hasRunningWorkout = isRunning,
                                busy = state.busy,
                                sideZoneWidth = sideZoneWidth,
                                onSelect = { onSelect(program.id) },
                                onToggleExpanded = { onToggleExpanded(program.id) },
                                onEdit = { onOpenProgram(program.id) },
                                onDelete = { onRequestDelete(program.id) },
                            )
                        }
                        state.error?.let { message ->
                            item(key = "programs-error") {
                                Text(
                                    text = message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }

                    StickyCreateProgramBar(onCreate = onCreate)
                }
            }
        }
    }

    state.switchConfirmation?.let { confirmation ->
        SwitchProgramConfirmationSheet(
            confirmation = confirmation,
            busy = state.busy,
            onConfirm = onConfirmSwitch,
            onDismiss = onDismissSwitch,
        )
    }

    state.deleteConfirmation?.let { confirmation ->
        DeleteProgramConfirmationSheet(
            confirmation = confirmation,
            busy = state.busy,
            onConfirm = onConfirmDelete,
            onDismiss = onDismissDelete,
        )
    }
}

@Composable
private fun EmptyProgramsState(
    error: String?,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Пока нет программ",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Создайте первую программу — она сразу станет активной на Главной.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onCreate,
            shape = CircleShape,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text("+ Создать программу")
        }
    }
}

@Composable
private fun StickyCreateProgramBar(onCreate: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Button(
            onClick = onCreate,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text("+ Создать программу")
        }
    }
}

@Composable
private fun ProgramCard(
    program: ProgramSelection,
    movementCoverage: ProgramMovementCoverage?,
    expanded: Boolean,
    hasRunningWorkout: Boolean,
    busy: Boolean,
    sideZoneWidth: Dp,
    onSelect: () -> Unit,
    onToggleExpanded: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var pendingMenuRemoval by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    val scope = rememberCoroutineScope()
    val openEditor by rememberUpdatedState(onEdit)
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "program-chevron",
    )
    val border = if (program.selected) {
        BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val containerColor = if (program.selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = border,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(sideZoneWidth)
                        .fillMaxHeight()
                        .heightIn(min = 64.dp)
                        .semantics {
                            contentDescription = "Выбрать программу «${program.name}»"
                            if (program.selected) stateDescription = "Выбрана"
                        }
                        .clickable(enabled = !busy, role = Role.RadioButton, onClick = onSelect),
                    contentAlignment = Alignment.Center,
                ) {
                    SelectionCircle(selected = program.selected)
                }

                VerticalDivider(
                    modifier = Modifier.fillMaxHeight(),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleExpanded)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ListTitleText(
                        text = program.name,
                        style = MaterialTheme.typography.titleMedium,
                    )

                    if (program.selected || hasRunningWorkout) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (program.selected) {
                                StatusPill(
                                    label = "На Главной",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    borderColor = FittyTheme.colors.primaryBorder,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (hasRunningWorkout) {
                                RunningWorkoutPill()
                            }
                        }
                    }

                    val exerciseCount = program.days.sumOf { it.exercises.size }
                    val metaParts = buildList {
                        add("${program.days.size} ${pluralDays(program.days.size)} · $exerciseCount упр.")
                        if (program.alternatingWeeks) add("Чередование недель")
                    }
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (movementCoverage != null && !movementCoverage.isEmpty) {
                        ProgramMovementCoverageSummary(coverage = movementCoverage)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val daysSummary = if (program.days.isEmpty()) {
                            "Нет тренировочных дней"
                        } else {
                            program.days.joinToString(" · ") { it.name }
                        }
                        Text(
                            text = daysSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = FittyTheme.colors.textDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "⌄",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.rotate(chevronRotation),
                        )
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
                        .heightIn(min = 64.dp)
                        .semantics { contentDescription = "Меню программы «${program.name}»" }
                        .clickable(enabled = !busy && pendingMenuRemoval == null, role = Role.Button) {
                            menuExpanded = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "⋮",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val menuRemoval = pendingMenuRemoval
                    if (menuRemoval != null) {
                        SideEffect { menuRemoval.complete(Unit) }
                    } else {
                        FittyAnchoredMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            actions = listOf(
                                AnchoredMenuAction(
                                    label = "Редактировать",
                                    enabled = !busy,
                                    onClick = {
                                        if (pendingMenuRemoval == null) {
                                            val removal = CompletableDeferred<Unit>()
                                            pendingMenuRemoval = removal
                                            scope.launch {
                                                try {
                                                    removal.await()
                                                    // Give the UI a frame with the menu removed before navigating.
                                                    withFrameNanos { }
                                                    withFrameNanos { }
                                                    openEditor()
                                                } finally {
                                                    pendingMenuRemoval = null
                                                }
                                            }
                                        }
                                    },
                                ),
                                AnchoredMenuAction(
                                    label = "Удалить",
                                    destructive = true,
                                    enabled = !busy,
                                    onClick = onDelete,
                                ),
                            ),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                ProgramAccordionContent(days = program.days)
            }
        }
    }
}

@Composable
private fun SelectionCircle(selected: Boolean) {
    if (selected) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onPrimary,
            ) {
                Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                    FittyGlyph(FittyIcon.Check)
                }
            }
        }
    } else {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgramMovementCoverageSummary(coverage: ProgramMovementCoverage) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        coverage.items.forEach { item ->
            MovementCoverageChip(item = item)
        }
    }
}

@Composable
private fun MovementCoverageChip(item: ProgramMovementCoverageItem) {
    val label = when (item.role) {
        ProgramMovementRole.PRIMARY -> item.family.label
        ProgramMovementRole.PRIMARY_AND_ADDITIONAL -> "${item.family.label} · осн. + доп."
        ProgramMovementRole.ADDITIONAL -> "${item.family.label} · доп."
    }
    val isPrimary = item.role != ProgramMovementRole.ADDITIONAL
    val containerColor = if (isPrimary) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surface
    }
    val contentColor = if (isPrimary) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun StatusPill(
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun RunningWorkoutPill() {
    Surface(
        shape = CircleShape,
        color = FittyTheme.colors.amberContainer,
        border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PulsingStatusDot(color = FittyTheme.colors.amber)
            Text(
                text = "Идёт тренировка",
                style = MaterialTheme.typography.labelSmall,
                color = FittyTheme.colors.onAmberContainer,
            )
        }
    }
}

@Composable
private fun ProgramAccordionContent(days: List<TrainingDay>) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (days.isEmpty()) {
                Text(
                    text = "В программе пока нет тренировочных дней.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                days.forEach { day ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = day.name,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (day.exercises.isEmpty()) {
                            Text(
                                text = "Нет упражнений",
                                style = MaterialTheme.typography.bodySmall,
                                color = FittyTheme.colors.textDim,
                            )
                        } else {
                            day.exercises.forEach { exercise ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = exercise.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    val target = formatRecommendation(exercise.recommendedSets, exercise.goal)
                                    if (target != null) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = target,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FittyTheme.colors.textDim,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchProgramConfirmationSheet(
    confirmation: ProgramSwitchConfirmation,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    FittyConfirmationSheet(
        title = "Переключить программу?",
        confirmLabel = "Переключить на «${confirmation.programName}»",
        dismissLabel = "Оставить текущую",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        busy = busy,
    ) {
        Text(
            text = "Сейчас идёт тренировка «${confirmation.activeWorkoutProgramName} — ${confirmation.activeWorkoutDayName}».",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "Текущая тренировка продолжит идти по снимку, её можно завершить или отменить на Главной. Выбранная программа откроется на Главной для будущих тренировок, история тренировок сохранится.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DeleteProgramConfirmationSheet(
    confirmation: ProgramDeleteConfirmation,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    FittyConfirmationSheet(
        title = "Удалить программу?",
        confirmLabel = "Удалить программу",
        dismissLabel = "Отмена",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true,
        busy = busy,
    ) {
        FullWrapText(
            text = confirmation.programName,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "${confirmation.dayCount} ${pluralDays(confirmation.dayCount)} · ${confirmation.exerciseCount} упр.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val historyNote = if (confirmation.completedWorkoutsCount > 0) {
            "Завершённые тренировки в истории (${confirmation.completedWorkoutsCount}) сохранятся."
        } else {
            "История тренировок не затрагивается."
        }
        Text(
            text = historyNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        confirmation.nextActiveProgramName?.let { nextName ->
            Text(
                text = "После удаления активной на Главной станет программа «$nextName».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (confirmation.hasRunningWorkout) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = FittyTheme.colors.amberContainer,
                border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "По этой программе сейчас идёт тренировка. Она продолжит идти по снимку и сохранится в истории после завершения.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.onAmberContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

private fun pluralDays(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> "дней"
        mod10 == 1 -> "день"
        mod10 in 2..4 -> "дня"
        else -> "дней"
    }
}
