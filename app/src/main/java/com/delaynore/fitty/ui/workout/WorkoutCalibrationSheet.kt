package com.delaynore.fitty.ui.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.CalibrationTargetReps
import com.delaynore.fitty.domain.MAX_CALIBRATION_REPS
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.RepMaxCalibrationResult
import com.delaynore.fitty.domain.evaluateRepMaxCalibration
import com.delaynore.fitty.domain.parseCalibrationRepetitions
import com.delaynore.fitty.domain.parseCalibrationWeightKg
import com.delaynore.fitty.domain.resolveCalibrationTargetReps
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittySheetHandle
import com.delaynore.fitty.ui.FittyUndoSnackbar
import com.delaynore.fitty.ui.OneRmFormulaOptionCard
import com.delaynore.fitty.ui.displayName
import com.delaynore.fitty.ui.formatEstimatedWeight
import com.delaynore.fitty.ui.theme.FittyTheme

private const val DISMISS_VELOCITY_PX = 800f
private const val SNACKBAR_DISMISS_VELOCITY_PX = 400f

@Immutable
internal data class WorkoutCalibrationCallbacks(
    val onOpen: (WorkoutExercise) -> Unit = {},
    val onClose: () -> Unit = {},
    val onSelectMode: (CalibrationMode) -> Unit = {},
    val onFeelWeightChange: (String) -> Unit = {},
    val onFeelRepsChange: (String) -> Unit = {},
    val onFeelTooLight: () -> Unit = {},
    val onFeelTooHeavy: () -> Unit = {},
    val onFeelJustRight: (WorkoutExercise) -> Unit = {},
    val onRepMaxWeightChange: (String) -> Unit = {},
    val onRepMaxRepsChange: (String) -> Unit = {},
    val onOpenFormulaPicker: () -> Unit = {},
    val onCloseFormulaPicker: () -> Unit = {},
    val onSelectFormula: (OneRmFormula) -> Unit = {},
    val onApplyRepMaxEstimate: (WorkoutExercise) -> Unit = {},
    val onResetEstimate: (Long) -> Unit = {},
    val onDismissSnackbar: () -> Unit = {},
)

@Composable
internal fun WorkoutCalibrationSheet(
    exercise: WorkoutExercise,
    effectiveGoal: ExerciseGoal?,
    state: WeightCalibrationSheetState,
    formula: OneRmFormula,
    saving: Boolean,
    error: String?,
    callbacks: WorkoutCalibrationCallbacks,
    onOpenReplacement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val dismissSheet: () -> Unit = {
        focus.clearFocus()
        callbacks.onClose()
    }
    BackHandler(enabled = !saving) {
        if (state.formulaPickerOpen) {
            callbacks.onCloseFormulaPicker()
        } else {
            dismissSheet()
        }
    }

    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 56.dp.toPx() }
    var dragOffsetPx by remember(state.exerciseId) { mutableFloatStateOf(0f) }
    val scrollState = rememberScrollState()
    LaunchedEffect(state.exerciseId, state.mode, state.formulaPickerOpen) {
        scrollState.scrollTo(0)
    }
    val dragState = rememberDraggableState { delta ->
        if (!saving) {
            dragOffsetPx = (dragOffsetPx + delta).coerceAtLeast(0f)
        }
    }

    val targetReps = remember(effectiveGoal) { resolveCalibrationTargetReps(effectiveGoal) }
    val sheetShape = MaterialTheme.shapes.extraLarge.copy(
        bottomStart = CornerSize(0.dp),
        bottomEnd = CornerSize(0.dp),
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim)
            .testTag("workout-calibration-overlay"),
    ) {
        val maxSheetHeight = (maxHeight - 24.dp).coerceAtLeast(120.dp)
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(
                        enabled = !saving,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = dismissSheet,
                    )
                    .semantics { contentDescription = "Закрыть подбор веса" }
                    .testTag("workout-calibration-scrim"),
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .graphicsLayer { translationY = dragOffsetPx }
                    .imePadding()
                    .testTag("workout-calibration-sheet"),
                color = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shape = sheetShape,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    FittySheetHandle(
                        modifier = Modifier
                            .draggable(
                                state = dragState,
                                orientation = Orientation.Vertical,
                                enabled = !saving,
                                onDragStopped = { velocity ->
                                    if (dragOffsetPx >= dismissThresholdPx || velocity > DISMISS_VELOCITY_PX) {
                                        dragOffsetPx = 0f
                                        dismissSheet()
                                    } else {
                                        dragOffsetPx = 0f
                                    }
                                },
                            )
                            .testTag("workout-calibration-handle"),
                    )
                    if (!state.formulaPickerOpen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Подобрать рабочий вес",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { heading() },
                            )
                            IconButton(
                                onClick = dismissSheet,
                                enabled = !saving,
                                modifier = Modifier
                                    .size(36.dp)
                                    .semantics { contentDescription = "Закрыть" }
                                    .testTag("calibration-close-button"),
                            ) {
                                Text(
                                    text = "✕",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.formulaPickerOpen) {
                            CalibrationFormulaPickerContent(
                                state = state,
                                selectedFormula = formula,
                                targetReps = targetReps,
                                saving = saving,
                                onSelectFormula = callbacks.onSelectFormula,
                                onBack = callbacks.onCloseFormulaPicker,
                            )
                        } else {
                            CalibrationModeSwitch(
                                mode = state.mode,
                                saving = saving,
                                onSelectMode = callbacks.onSelectMode,
                            )

                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = CircleShape,
                                modifier = Modifier.testTag("calibration-target-guideline"),
                            ) {
                                Text(
                                    text = if (targetReps.isDefaultGuideline) {
                                        "Ориентир: ${targetReps.displayText} повт."
                                    } else {
                                        "Цель дня: ${targetReps.displayText} повт."
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }

                            when (state.mode) {
                                CalibrationMode.FEEL -> {
                                    CalibrationFeelContent(
                                        state = state,
                                        saving = saving,
                                        onWeightChange = callbacks.onFeelWeightChange,
                                        onRepsChange = callbacks.onFeelRepsChange,
                                        onTooLight = callbacks.onFeelTooLight,
                                        onJustRight = {
                                            focus.clearFocus()
                                            callbacks.onFeelJustRight(exercise)
                                        },
                                        onTooHeavy = callbacks.onFeelTooHeavy,
                                        onOpenReplacement = onOpenReplacement,
                                    )
                                }
                                CalibrationMode.REP_MAX -> {
                                    CalibrationRepMaxContent(
                                        effectiveGoal = effectiveGoal,
                                        state = state,
                                        formula = formula,
                                        targetReps = targetReps,
                                        saving = saving,
                                        onWeightChange = callbacks.onRepMaxWeightChange,
                                        onRepsChange = callbacks.onRepMaxRepsChange,
                                        onOpenFormulaPicker = callbacks.onOpenFormulaPicker,
                                        onSwitchToFeel = { callbacks.onSelectMode(CalibrationMode.FEEL) },
                                        onApplyEstimate = {
                                            focus.clearFocus()
                                            callbacks.onApplyRepMaxEstimate(exercise)
                                        },
                                    )
                                }
                            }
                        }

                        if (error != null) {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalibrationModeSwitch(
    mode: CalibrationMode,
    saving: Boolean,
    onSelectMode: (CalibrationMode) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = CircleShape,
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .testTag("calibration-mode-switch"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val feelSelected = mode == CalibrationMode.FEEL
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 36.dp)
                    .clip(CircleShape)
                    .background(
                        if (feelSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    )
                    .selectable(
                        selected = feelSelected,
                        enabled = !saving,
                        role = Role.Tab,
                        onClick = { onSelectMode(CalibrationMode.FEEL) },
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("calibration-mode-feel"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "По ощущениям",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (feelSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = "Рек.",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            val repMaxSelected = mode == CalibrationMode.REP_MAX
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 36.dp)
                    .clip(CircleShape)
                    .background(
                        if (repMaxSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    )
                    .selectable(
                        selected = repMaxSelected,
                        enabled = !saving,
                        role = Role.Tab,
                        onClick = { onSelectMode(CalibrationMode.REP_MAX) },
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("calibration-mode-rep-max"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "По повторениям",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (repMaxSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CalibrationRepMaxContent(
    effectiveGoal: ExerciseGoal?,
    state: WeightCalibrationSheetState,
    formula: OneRmFormula,
    targetReps: CalibrationTargetReps,
    saving: Boolean,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onOpenFormulaPicker: () -> Unit,
    onSwitchToFeel: () -> Unit,
    onApplyEstimate: () -> Unit,
) {
    val result = remember(state.repMaxWeight, state.repMaxReps, effectiveGoal, formula) {
        evaluateRepMaxCalibration(
            weightText = state.repMaxWeight,
            repetitionsText = state.repMaxReps,
            goal = effectiveGoal,
            formula = formula,
        )
    }
    val overCap = result is RepMaxCalibrationResult.TooManyReps
    val estimate = result as? RepMaxCalibrationResult.Estimate

    Text(
        text = "Один чистый подход до потери техники (не выше $MAX_CALIBRATION_REPS повт.). Замер не попадёт в историю — подставим ориентир в строку 1.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        DraftTextField(
            value = state.repMaxWeight,
            onValueChange = onWeightChange,
            resetKey = Triple(state.exerciseId, state.mode, state.draftResetVersion),
            enabled = !saving,
            label = {
                Text(
                    text = "Вес, кг",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            placeholder = { Text("—") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next,
            ),
            centeredNumeric = true,
            highlightedBorder = state.repMaxWeight.isNotBlank(),
            modifier = Modifier
                .weight(1f)
                .testTag("calibration-repmax-weight"),
        )
        DraftTextField(
            value = state.repMaxReps,
            onValueChange = onRepsChange,
            resetKey = Triple(state.exerciseId, state.mode, state.draftResetVersion),
            enabled = !saving,
            label = {
                Text(
                    text = "Повторения (до $MAX_CALIBRATION_REPS)",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            placeholder = { Text("—") },
            singleLine = true,
            isError = overCap,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            centeredNumeric = true,
            highlightedBorder = state.repMaxReps.isNotBlank(),
            modifier = Modifier
                .weight(1f)
                .testTag("calibration-repmax-reps"),
        )
    }

    Surface(
        onClick = onOpenFormulaPicker,
        enabled = !saving,
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calibration-formula-trigger"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Формула: ${formula.displayName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val oneRmLabel = estimate?.let { "${formatEstimatedWeight(it.oneRmKg)} кг" } ?: "—"
                Text(
                    text = "1RM ≈ $oneRmLabel · пересчёт под цель + ${OneRmFormula.WORKING_WEIGHT_REP_BUFFER}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Сменить",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    if (overCap) {
        Surface(
            color = FittyTheme.colors.amberContainer,
            border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calibration-repmax-over-cap-callout"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Выше $MAX_CALIBRATION_REPS повторений формула 1RM неточна — возьмите вес тяжелее или перейдите в подбор «По ощущениям».",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.onAmberContainer,
                )
                OutlinedButton(
                    onClick = onSwitchToFeel,
                    enabled = !saving,
                    border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 42.dp)
                        .testTag("calibration-switch-to-feel"),
                ) {
                    Text(
                        text = "Перейти «По ощущениям»",
                        style = MaterialTheme.typography.labelLarge,
                        color = FittyTheme.colors.onAmberContainer,
                    )
                }
            }
        }
    } else {
        Surface(
            color = FittyTheme.colors.calibrationEstimateBoxBg,
            border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calibration-repmax-estimate-box"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = estimate?.let { "≈ ${formatEstimatedWeight(it.workingWeightKg)}" } ?: "—",
                            style = FittyTheme.typography.displayMedium,
                            color = if (estimate != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                FittyTheme.colors.textDim
                            },
                            modifier = Modifier.testTag("calibration-repmax-estimate-value"),
                        )
                        Text(
                            text = "кг × ${targetReps.formulaTargetReps}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    Text(
                        text = "округлите к снаряду",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Button(
                    onClick = onApplyEstimate,
                    enabled = estimate != null && !saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("calibration-repmax-apply"),
                ) {
                    Text(
                        text = "Подставить ориентир в подход 1",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalibrationFormulaPickerContent(
    state: WeightCalibrationSheetState,
    selectedFormula: OneRmFormula,
    targetReps: CalibrationTargetReps,
    saving: Boolean,
    onSelectFormula: (OneRmFormula) -> Unit,
    onBack: () -> Unit,
) {
    val parsedWeight = remember(state.repMaxWeight) {
        parseCalibrationWeightKg(state.repMaxWeight)?.takeIf { it > 0.0 }
    }
    val parsedReps = remember(state.repMaxReps) {
        parseCalibrationRepetitions(state.repMaxReps)?.takeIf { it in 1..MAX_CALIBRATION_REPS }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Формула расчёта 1RM",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        TextButton(
            onClick = onBack,
            enabled = !saving,
            modifier = Modifier.testTag("calibration-formula-back"),
        ) {
            Text(
                text = "Назад",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }

    Text(
        text = "Изменение здесь обновит формулу и в Настройках.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OneRmFormula.entries.forEach { formula ->
            val previewKg = if (parsedWeight != null && parsedReps != null) {
                formula.estimateWorkingWeight(
                    weightKg = parsedWeight,
                    reps = parsedReps,
                    targetReps = targetReps.formulaTargetReps,
                )
            } else {
                null
            }
            OneRmFormulaOptionCard(
                formula = formula,
                selected = formula == selectedFormula,
                estimatedWeightKg = previewKg,
                onClick = { if (!saving) onSelectFormula(formula) },
                modifier = Modifier.testTag("calibration-formula-${formula.name}"),
            )
        }
    }
}

@Composable
internal fun CalibrationEstimateSnackbar(
    snackbar: CalibrationSnackbar,
    saving: Boolean,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 28.dp.toPx() }
    var dragOffsetPx by remember(snackbar.key) { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { delta ->
        dragOffsetPx = (dragOffsetPx + delta).coerceAtLeast(0f)
    }

    FittyUndoSnackbar(
        undoKey = snackbar.key,
        message = snackbar.message,
        actionLabel = "Сбросить",
        actionContentDescription = "Сбросить ориентир",
        enabled = !saving,
        durationMillis = CALIBRATION_SNACKBAR_DURATION_MS,
        maxLines = 2,
        onUndo = onReset,
        modifier = modifier
            .graphicsLayer { translationY = dragOffsetPx }
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (dragOffsetPx >= dismissThresholdPx || velocity > SNACKBAR_DISMISS_VELOCITY_PX) {
                        dragOffsetPx = 0f
                        onDismiss()
                    } else {
                        dragOffsetPx = 0f
                    }
                },
            )
            .testTag("calibration-estimate-snackbar"),
    )
}

@Composable
private fun CalibrationFeelContent(
    state: WeightCalibrationSheetState,
    saving: Boolean,
    onWeightChange: (String) -> Unit,
    onRepsChange: (String) -> Unit,
    onTooLight: () -> Unit,
    onJustRight: () -> Unit,
    onTooHeavy: () -> Unit,
    onOpenReplacement: () -> Unit,
) {
    Text(
        text = "Сделайте лёгкий пробный подход и отметьте ощущения. В историю попадёт только вариант «В самый раз».",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        DraftTextField(
            value = state.feelWeight,
            onValueChange = onWeightChange,
            resetKey = state.exerciseId to state.draftResetVersion,
            enabled = !saving,
            label = {
                Text(
                    text = "Вес пробы, кг",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            placeholder = { Text("—") },
            singleLine = true,
            isError = state.feelErrors?.weight != null,
            supportingText = state.feelErrors?.weight?.let { err -> { Text(err) } },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Next,
            ),
            centeredNumeric = true,
            highlightedBorder = state.feelWeight.isNotBlank(),
            modifier = Modifier
                .weight(1f)
                .testTag("calibration-feel-weight"),
        )
        DraftTextField(
            value = state.feelReps,
            onValueChange = onRepsChange,
            resetKey = state.exerciseId to state.draftResetVersion,
            enabled = !saving,
            label = {
                Text(
                    text = "Повторения",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            },
            placeholder = { Text("—") },
            singleLine = true,
            isError = state.feelErrors?.repetitions != null,
            supportingText = state.feelErrors?.repetitions?.let { err -> { Text(err) } },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            centeredNumeric = true,
            highlightedBorder = state.feelReps.isNotBlank(),
            modifier = Modifier
                .weight(1f)
                .testTag("calibration-feel-reps"),
        )
    }

    val isTooLight = state.feelFeedback == CalibrationFeelFeedback.TOO_LIGHT
    val isTooHeavy = state.feelFeedback == CalibrationFeelFeedback.TOO_HEAVY

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CalibrationFeelCard(
            glyph = "↑",
            title = "Слишком легко",
            subtitle = "Отдохните и возьмите следующий комфортный вес тяжелее",
            containerColor = if (isTooLight) FittyTheme.colors.amberContainer else MaterialTheme.colorScheme.background,
            borderColor = if (isTooLight) FittyTheme.colors.amberBorder else MaterialTheme.colorScheme.outlineVariant,
            glyphContainerColor = if (isTooLight) FittyTheme.colors.amber else MaterialTheme.colorScheme.surfaceVariant,
            glyphContentColor = if (isTooLight) FittyTheme.colors.onWarn else MaterialTheme.colorScheme.onSurface,
            enabled = !saving,
            onClick = onTooLight,
            modifier = Modifier.testTag("calibration-feel-too-light"),
        )
        CalibrationFeelCard(
            glyph = "✓",
            title = "В самый раз (~2–3 в запасе)",
            subtitle = "Запишет подход 1 и подскажет вес для подхода 2",
            containerColor = FittyTheme.colors.calibrationJustRightBg,
            borderColor = FittyTheme.colors.primaryBorder,
            glyphContainerColor = MaterialTheme.colorScheme.primary,
            glyphContentColor = MaterialTheme.colorScheme.onPrimary,
            enabled = !saving,
            onClick = onJustRight,
            modifier = Modifier.testTag("calibration-feel-just-right"),
        )
        CalibrationFeelCard(
            glyph = "↓",
            title = "Слишком тяжело",
            subtitle = "Попробуйте легче · если вес минимальный — замените упражнение",
            containerColor = if (isTooHeavy) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.background,
            borderColor = if (isTooHeavy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
            glyphContainerColor = if (isTooHeavy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceVariant,
            glyphContentColor = if (isTooHeavy) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurface,
            enabled = !saving,
            onClick = onTooHeavy,
            modifier = Modifier.testTag("calibration-feel-too-heavy"),
        )
    }

    when (state.feelFeedback) {
        CalibrationFeelFeedback.TOO_LIGHT -> {
            Surface(
                color = FittyTheme.colors.amberContainer,
                border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calibration-too-light-callout"),
            ) {
                Text(
                    text = "Отдохните и попробуйте следующий комфортный вес тяжелее. Проба не сохранена.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.onAmberContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        CalibrationFeelFeedback.TOO_HEAVY -> {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calibration-too-heavy-callout"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Возьмите вес легче или замените упражнение в каталоге. Проба не сохранена.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FittyTheme.colors.calibrationErrorCalloutText,
                    )
                    OutlinedButton(
                        onClick = onOpenReplacement,
                        enabled = !saving,
                        border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .testTag("calibration-replace-exercise"),
                    ) {
                        Text(
                            text = "Заменить упражнение",
                            style = MaterialTheme.typography.labelLarge,
                            color = FittyTheme.colors.calibrationErrorCalloutText,
                        )
                    }
                }
            }
        }
        null -> Unit
    }
}

@Composable
private fun CalibrationFeelCard(
    glyph: String,
    title: String,
    subtitle: String,
    containerColor: Color,
    borderColor: Color,
    glyphContainerColor: Color,
    glyphContentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = containerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(glyphContainerColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = glyph,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = glyphContentColor,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
