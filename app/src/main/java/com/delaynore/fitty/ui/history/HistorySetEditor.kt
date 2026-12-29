package com.delaynore.fitty.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.HistorySetDraft
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.SetInput
import com.delaynore.fitty.domain.SetInputField
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.formatHistoryExerciseTotal
import com.delaynore.fitty.domain.formatQuickAdjustLabel
import com.delaynore.fitty.domain.parseSymmetricLoadDraft
import com.delaynore.fitty.ui.workout.WeightCalculatorSheet
import com.delaynore.fitty.ui.workout.WeightCalculatorSheetState
import com.delaynore.fitty.ui.DistanceUnitToggle
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.SET_WEIGHT_LABEL
import com.delaynore.fitty.ui.SetFields
import com.delaynore.fitty.ui.SingleMeasureCapsuleInput
import com.delaynore.fitty.ui.measureLabel
import com.delaynore.fitty.ui.measureTag
import com.delaynore.fitty.ui.rememberDraftInput
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun HistorySetEditor(
    exercise: WorkoutExercise,
    set: LoggedSet,
    lastSet: Boolean,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onClearError: () -> Unit,
    onSave: (HistorySetDraft, Double?, Double?) -> Unit,
    onDeleteSet: () -> Unit,
    onDeleteWorkout: () -> Unit,
) {
    val weightRecordingMethod = exercise.snapshot?.weightRecordingMethod
    val isPerSideSet = exercise.snapshot?.isPerSideSet == true
    val initial = remember(set.id, weightRecordingMethod) {
        HistorySetDraft.from(set.result, weightRecordingMethod)
    }
    var draft by rememberSaveable(set.id, stateSaver = listSaver(
        save = { listOf(it.weight, it.measure, it.minutes, it.distanceUnit.name) },
        restore = { initial.copy(weight = it[0], measure = it[1], minutes = it[2], distanceUnit = DistanceUnit.valueOf(it[3])) },
    )) { mutableStateOf(initial) }
    var calculatorBaseKg by rememberSaveable(set.id) { mutableStateOf(set.calculatorBaseKg) }
    var calculatorPerSideKg by rememberSaveable(set.id) { mutableStateOf(set.calculatorPerSideKg) }
    var calculatorSheet by remember(set.id) { mutableStateOf<WeightCalculatorSheetState?>(null) }
    var weightResetVersion by remember(set.id) { mutableIntStateOf(0) }
    var measureResetVersion by remember(set.id) { mutableIntStateOf(0) }
    val result = draft.result()
    val sets = exercise.sets.sortedBy { it.position }
    val setNumber = sets.indexOfFirst { it.id == set.id } + 1
    val projectedTotal = formatHistoryExerciseTotal(
        type = exercise.type,
        results = sets.map { if (it.id == set.id && result != null) result else it.result },
        weightRecordingMethod = weightRecordingMethod,
        isPerSideSet = isPerSideSet,
    )
    val canOpenCalculator = exercise.type == ExerciseType.WEIGHT_AND_REPS

    FittyModalSheet(onDismissRequest = onDismiss, dismissible = !saving) {
        Column(
            modifier = Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FullWrapText(
                    text = exercise.name,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    "Подход $setNumber из ${sets.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExerciseTotalPreview(projectedTotal)
            HistorySetFields(
                draft = draft,
                enabled = !saving,
                weightResetKey = set.id to weightResetVersion,
                measureResetKey = set.id to measureResetVersion,
                onChange = { transform ->
                    val next = transform(draft)
                    if (next.weight != draft.weight) {
                        calculatorBaseKg = null
                        calculatorPerSideKg = null
                    }
                    draft = next
                    if (error != null) onClearError()
                },
                onProgrammaticWeightChange = { transform ->
                    draft = transform(draft)
                    calculatorBaseKg = null
                    calculatorPerSideKg = null
                    weightResetVersion++
                    if (error != null) onClearError()
                },
                onProgrammaticMeasureChange = { transform ->
                    draft = transform(draft)
                    measureResetVersion++
                    if (error != null) onClearError()
                },
            )
            if (canOpenCalculator) {
                OutlinedButton(
                    onClick = {
                        val isPlatesOnly = exercise.snapshot?.machineStartingResistanceMode ==
                            MachineStartingResistanceMode.PLATES_ONLY
                        calculatorSheet = WeightCalculatorSheetState(
                            exerciseId = exercise.id,
                            position = set.position,
                            catalogVariantId = exercise.catalogVariantId,
                            baseText = calculatorBaseKg?.let(::formatDecimal) ?: "20",
                            perSideText = calculatorPerSideKg?.let(::formatDecimal).orEmpty(),
                            platesOnly = isPlatesOnly,
                            supportsPlatesOnly = false,
                            isSetEdit = true,
                        )
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().testTag("history-set-calculator-button"),
                ) {
                    Text(
                        if (calculatorPerSideKg != null) {
                            "Калькулятор веса (${formatDecimal(calculatorPerSideKg ?: 0.0)} кг/ст.)"
                        } else {
                            "Калькулятор веса"
                        },
                    )
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            HistorySetActions(
                lastSet = lastSet,
                enabled = !saving,
                saveEnabled = result != null,
                onSave = { onSave(draft, calculatorBaseKg, calculatorPerSideKg) },
                onDeleteSet = onDeleteSet,
                onDeleteWorkout = onDeleteWorkout,
            )
        }
    }

    calculatorSheet?.let { calc ->
        WeightCalculatorSheet(
            state = calc,
            saving = saving,
            onDismiss = { calculatorSheet = null },
            onSelectBasePreset = { preset ->
                calculatorSheet = calc.copy(baseText = formatDecimal(preset))
            },
            onBaseChange = { text ->
                calculatorSheet = calc.copy(baseText = text)
            },
            onPerSideChange = { text ->
                calculatorSheet = calc.copy(perSideText = text)
            },
            onTogglePlatesOnly = { enabled ->
                calculatorSheet = calc.copy(platesOnly = enabled)
            },
            onApply = {
                val mode = if (calc.platesOnly) {
                    MachineStartingResistanceMode.PLATES_ONLY
                } else {
                    MachineStartingResistanceMode.FULL_WEIGHT
                }
                val parsed = parseSymmetricLoadDraft(calc.baseText, calc.perSideText, mode) ?: return@WeightCalculatorSheet
                draft = draft.copy(weight = formatDecimal(parsed.totalWeightKg))
                calculatorBaseKg = if (calc.platesOnly) null else parsed.baseKg
                calculatorPerSideKg = parsed.perSideKg
                weightResetVersion++
                calculatorSheet = null
                if (error != null) onClearError()
            },
        )
    }
}

@Composable
private fun ExerciseTotalPreview(total: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Итог упражнения после правки",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FittyMetricText(
                value = total.substringBeforeLast(' '),
                unit = total.substringAfterLast(' ', ""),
                modifier = Modifier.testTag("history-set-exercise-total"),
                valueStyle = FittyTheme.typography.metric.copy(fontSize = 21.sp),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun HistorySetFields(
    draft: HistorySetDraft,
    enabled: Boolean,
    weightResetKey: Any,
    measureResetKey: Any,
    onChange: ((HistorySetDraft) -> HistorySetDraft) -> Unit,
    onProgrammaticWeightChange: ((HistorySetDraft) -> HistorySetDraft) -> Unit,
    onProgrammaticMeasureChange: ((HistorySetDraft) -> HistorySetDraft) -> Unit,
) {
    val errors = draft.errors()
    val measureTag = "history-set-${draft.type.measureTag}"
    when (draft.type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SetFields(
                        input = SetInput(
                            type = draft.type,
                            weight = draft.weight,
                            measure = draft.measure,
                            errors = errors,
                            distanceUnit = draft.distanceUnit,
                        ),
                        onFieldChange = { field, text ->
                            onChange {
                                when (field) {
                                    SetInputField.Weight -> it.copy(weight = text)
                                    SetInputField.Measure -> it.copy(measure = text)
                                }
                            }
                        },
                        enabled = enabled,
                        weightModifier = Modifier.weight(1f).testTag("history-set-weight"),
                        measureModifier = Modifier.weight(1f).testTag(measureTag),
                        showLabels = true,
                        keepDraftBuffer = true,
                        centeredNumeric = true,
                        showInlineErrors = true,
                        weightResetKey = weightResetKey,
                        measureResetKey = measureResetKey,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAdjustButtons(
                        label = SET_WEIGHT_LABEL,
                        steps = listOf(-2.5, 2.5),
                        enabled = enabled,
                        onStep = { delta -> onProgrammaticWeightChange { it.adjustWeight(delta) } },
                        modifier = Modifier.weight(1f),
                    )
                    QuickAdjustButtons(
                        label = draft.type.measureLabel,
                        steps = listOf(-1.0, 1.0),
                        enabled = enabled,
                        onStep = { delta -> onProgrammaticMeasureChange { it.adjustRepetitions(delta.toInt()) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        ExerciseType.REPS -> {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SingleMeasureCapsuleInput(
                    value = draft.measure,
                    resetKey = measureResetKey,
                    placeholderText = "",
                    unitLabel = "повт.",
                    keyboardType = KeyboardType.Number,
                    enabled = enabled,
                    dashedSuggestion = false,
                    hasValue = draft.measure.isNotBlank(),
                    error = errors.measure,
                    onValueChange = { text -> onChange { it.copy(measure = text) } },
                    fieldModifier = Modifier.testTag(measureTag),
                )
                QuickAdjustButtons(
                    label = draft.type.measureLabel,
                    steps = listOf(-2.0, -1.0, 1.0, 2.0),
                    enabled = enabled,
                    onStep = { delta -> onProgrammaticMeasureChange { it.adjustRepetitions(delta.toInt()) } },
                )
                errors.measure?.let { InputError(it) }
            }
        }
        ExerciseType.DISTANCE -> {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DistanceUnitToggle(
                        selected = draft.distanceUnit,
                        onSelect = { unit -> onProgrammaticMeasureChange { it.changeDistanceUnit(unit) } },
                        enabled = enabled,
                        uppercaseLabels = false,
                        tagPrefix = "history",
                    )
                }
                SingleMeasureCapsuleInput(
                    value = draft.measure,
                    resetKey = measureResetKey,
                    placeholderText = "",
                    unitLabel = draft.distanceUnit.label,
                    keyboardType = KeyboardType.Decimal,
                    enabled = enabled,
                    dashedSuggestion = false,
                    hasValue = draft.measure.isNotBlank(),
                    error = errors.measure,
                    onValueChange = { text -> onChange { it.copy(measure = text) } },
                    fieldModifier = Modifier.testTag(measureTag),
                )
                QuickAdjustButtons(
                    label = draft.type.measureLabel(draft.distanceUnit),
                    steps = if (draft.distanceUnit == DistanceUnit.METERS) {
                        listOf(-10.0, -5.0, 5.0, 10.0)
                    } else {
                        listOf(-0.5, -0.1, 0.1, 0.5)
                    },
                    enabled = enabled,
                    onStep = { delta -> onProgrammaticMeasureChange { it.adjustDistance(delta) } },
                )
                errors.measure?.let { InputError(it) }
            }
        }
        ExerciseType.DURATION -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                DurationStepper(
                    label = "Минуты", value = draft.minutes, tag = "history-set-minutes", step = 1,
                    enabled = enabled, invalid = errors.measure != null, modifier = Modifier.weight(1f),
                    resetKey = measureResetKey,
                    onChange = { text -> onChange { it.copy(minutes = text) } },
                    onStep = { delta -> onProgrammaticMeasureChange { it.adjustDuration(delta * 60) } },
                )
                Text(":", modifier = Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge)
                DurationStepper(
                    label = "Секунды", value = draft.measure, tag = measureTag, step = 5,
                    enabled = enabled, invalid = errors.measure != null, modifier = Modifier.weight(1f),
                    resetKey = measureResetKey,
                    onChange = { text -> onChange { it.copy(measure = text) } },
                    onStep = { delta -> onProgrammaticMeasureChange { it.adjustDuration(delta) } },
                )
            }
            errors.measure?.let { InputError(it) }
        }
    }
}

@Composable
private fun QuickAdjustButtons(
    label: String,
    steps: List<Double>,
    enabled: Boolean,
    onStep: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEach { step ->
            val stepLabel = formatQuickAdjustLabel(step)
            OutlinedButton(
                onClick = { onStep(step) },
                enabled = enabled,
                modifier = Modifier.weight(1f).semantics { contentDescription = "$label, $stepLabel" },
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) { Text(stepLabel, maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
private fun DurationStepper(
    label: String,
    value: String,
    tag: String,
    step: Int,
    resetKey: Any,
    enabled: Boolean,
    invalid: Boolean,
    modifier: Modifier,
    onChange: (String) -> Unit,
    onStep: (Int) -> Unit,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onStep(-step) }, enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = "$label, −$step" },
                ) { Text("−", style = MaterialTheme.typography.titleMedium) }
                val textColor = if (enabled) MaterialTheme.colorScheme.onSurface else FittyTheme.colors.textDisabled
                val field = rememberDraftInput(value, resetKey, onChange)
                BasicTextField(
                    state = field.state,
                    inputTransformation = field.transformation,
                    enabled = enabled,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.weight(1f).testTag(tag).semantics { contentDescription = label },
                    textStyle = FittyTheme.typography.metric.copy(fontSize = 22.sp, textAlign = TextAlign.Center, color = textColor),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
                IconButton(
                    onClick = { onStep(step) }, enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = "$label, +$step" },
                ) { Text("+", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

@Composable
private fun InputError(message: String) {
    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun HistorySetActions(
    lastSet: Boolean,
    enabled: Boolean,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    onDeleteSet: () -> Unit,
    onDeleteWorkout: () -> Unit,
) {
    if (lastSet) {
        Surface(
            color = FittyTheme.colors.amberContainer,
            contentColor = FittyTheme.colors.onAmberContainer,
            border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
            shape = MaterialTheme.shapes.medium,
        ) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Последний подход в тренировке", style = MaterialTheme.typography.titleSmall)
                Text("В истории хранятся только тренировки с подходами. Можно исправить значения или удалить тренировку целиком.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!lastSet) {
            Button(
                onClick = onDeleteSet, enabled = enabled,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
                border = BorderStroke(1.dp, FittyTheme.colors.errorBorder),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FittyGlyph(FittyIcon.Trash, size = 16.dp)
                    Text("Удалить", maxLines = 1, softWrap = false)
                }
            }
        }
        Button(
            onClick = onSave, enabled = enabled && saveEnabled,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) { Text("Сохранить", maxLines = 1, softWrap = false) }
    }
    if (lastSet) {
        TextButton(onClick = onDeleteWorkout, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
            Text("Удалить тренировку из истории", color = MaterialTheme.colorScheme.error)
        }
    }
}
