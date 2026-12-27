package com.delaynore.fitty.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.data.workouts.CompletedExerciseSnapshotEdit
import com.delaynore.fitty.data.workouts.CompletedPlatesOnlyEntry
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.domain.AdditionalEquipment
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.EffectiveExerciseVariant
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.EquipmentRequirement
import com.delaynore.fitty.domain.HistorySetDraft
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FullWrapText

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistorySnapshotEditorSheet(
    exercise: WorkoutExercise,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (CompletedExerciseSnapshotEdit) -> Unit,
) {
    val snapshot = exercise.snapshot
    var exerciseName by remember(exercise.id) { mutableStateOf(snapshot?.exerciseName ?: exercise.name) }
    var variantName by remember(exercise.id) { mutableStateOf(snapshot?.variantName.orEmpty()) }
    var technique by remember(exercise.id) { mutableStateOf(snapshot?.technique.orEmpty()) }
    var primaryEquipment by remember(exercise.id) {
        mutableStateOf(snapshot?.primaryEquipment ?: PrimaryEquipment.Unspecified)
    }
    var additionalEquipment by remember(exercise.id) {
        mutableStateOf(snapshot?.additionalEquipment ?: emptySet())
    }
    var weightRecordingMethod by remember(exercise.id) {
        mutableStateOf(
            snapshot?.weightRecordingMethod
                ?: if (exercise.type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null,
        )
    }
    var startingResistanceMode by remember(exercise.id) {
        mutableStateOf(snapshot?.machineStartingResistanceMode ?: MachineStartingResistanceMode.FULL_WEIGHT)
    }
    var bodyWeightParticipation by remember(exercise.id) {
        mutableStateOf(snapshot?.bodyWeightParticipation ?: BodyWeightParticipation.UNSPECIFIED)
    }

    val canSave = exerciseName.isNotBlank() &&
        (exercise.type != ExerciseType.WEIGHT_AND_REPS || weightRecordingMethod != null)

    FittyModalSheet(onDismissRequest = onDismiss, dismissible = !saving) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FullWrapText(
                text = "Исправить снимок упражнения",
                style = MaterialTheme.typography.headlineSmall,
            )
            OutlinedTextField(
                value = exerciseName,
                onValueChange = { exerciseName = it },
                label = { Text("Название упражнения") },
                enabled = !saving,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("history-snapshot-name"),
            )
            OutlinedTextField(
                value = variantName,
                onValueChange = { variantName = it },
                label = { Text("Вариант (необязательно)") },
                enabled = !saving,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("history-snapshot-variant-name"),
            )
            OutlinedTextField(
                value = technique,
                onValueChange = { technique = it },
                label = { Text("Техника") },
                enabled = !saving,
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("history-snapshot-technique"),
            )

            Text("Основной инвентарь", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = primaryEquipment is PrimaryEquipment.Unspecified,
                    onClick = { primaryEquipment = PrimaryEquipment.Unspecified },
                    enabled = !saving,
                    label = { Text("Не указан") },
                )
                FilterChip(
                    selected = primaryEquipment is PrimaryEquipment.EquipmentFree,
                    onClick = { primaryEquipment = PrimaryEquipment.EquipmentFree },
                    enabled = !saving,
                    label = { Text("Без инвентаря") },
                )
                EquipmentKind.entries.forEach { kind ->
                    val target = PrimaryEquipment.Specific(kind)
                    FilterChip(
                        selected = primaryEquipment == target,
                        onClick = {
                            primaryEquipment = target
                            additionalEquipment = additionalEquipment.filterNot { it.equipment == kind }.toSet()
                        },
                        enabled = !saving,
                        label = { Text(kind.label) },
                    )
                }
            }

            Text("Дополнительный инвентарь", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val primaryKind = (primaryEquipment as? PrimaryEquipment.Specific)?.equipment
                EquipmentKind.entries
                    .filter { it != primaryKind }
                    .forEach { kind ->
                        val selected = additionalEquipment.any { it.equipment == kind }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                additionalEquipment = if (selected) {
                                    additionalEquipment.filterNot { it.equipment == kind }.toSet()
                                } else {
                                    additionalEquipment + AdditionalEquipment(kind, EquipmentRequirement.OPTIONAL)
                                }
                            },
                            enabled = !saving,
                            label = { Text(kind.label) },
                            modifier = Modifier.testTag("history-snapshot-add-equip-${kind.name}"),
                        )
                    }
            }

            if (exercise.type == ExerciseType.WEIGHT_AND_REPS) {
                Text("Способ записи веса", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WeightRecordingMethod.entries.forEach { method ->
                        FilterChip(
                            selected = weightRecordingMethod == method,
                            onClick = { weightRecordingMethod = method },
                            enabled = !saving,
                            label = { Text(method.label) },
                            modifier = Modifier.testTag("history-snapshot-method-${method.name}"),
                        )
                    }
                }

                Text("Начальное сопротивление", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = startingResistanceMode == MachineStartingResistanceMode.FULL_WEIGHT,
                        onClick = { startingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT },
                        enabled = !saving,
                        label = { Text("Полный вес") },
                    )
                    FilterChip(
                        selected = startingResistanceMode == MachineStartingResistanceMode.PLATES_ONLY,
                        onClick = { startingResistanceMode = MachineStartingResistanceMode.PLATES_ONLY },
                        enabled = !saving,
                        label = { Text("Только блины") },
                    )
                }
            }

            Text("Участие массы тела", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BodyWeightParticipation.entries.forEach { option ->
                    FilterChip(
                        selected = bodyWeightParticipation == option,
                        onClick = { bodyWeightParticipation = option },
                        enabled = !saving,
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("history-snapshot-bodyweight-${option.name}"),
                    )
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !saving,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text("Отмена")
                }
                Button(
                    onClick = {
                        onSave(
                            CompletedExerciseSnapshotEdit(
                                exerciseName = exerciseName,
                                variantName = variantName.ifBlank { null },
                                primaryEquipment = primaryEquipment,
                                additionalEquipment = additionalEquipment,
                                weightRecordingMethod = weightRecordingMethod,
                                technique = technique.ifBlank { null },
                                machineStartingResistanceMode = startingResistanceMode,
                                bodyWeightParticipation = bodyWeightParticipation,
                            ),
                        )
                    },
                    enabled = !saving && canSave,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("history-snapshot-save"),
                ) {
                    Text("Сохранить")
                }
            }
        }
    }
}

@Composable
internal fun HistoryVariantChangeSheet(
    exercise: WorkoutExercise,
    catalogVariants: List<EffectiveExerciseVariant>,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (CatalogExercise, Map<Long, SetResult>) -> Unit,
) {
    var query by remember(exercise.id) { mutableStateOf("") }
    var selectedReplacement by remember(exercise.id) { mutableStateOf<EffectiveExerciseVariant?>(null) }
    val currentMethod = exercise.snapshot?.weightRecordingMethod
        ?: if (exercise.type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null
    val currentPerSide = exercise.snapshot?.isPerSideSet == true
    val manualDrafts = remember(exercise.id, selectedReplacement?.exerciseId, selectedReplacement?.variantId) {
        mutableStateMapOf<Long, HistorySetDraft>().apply {
            val replacement = selectedReplacement ?: return@apply
            val targetMethod = replacement.weightRecordingMethod
                ?: if (replacement.type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null
            val needsManual = replacement.type != exercise.type ||
                targetMethod != currentMethod ||
                replacement.isPerSideSet != currentPerSide
            if (needsManual) {
                exercise.sets.forEach { set ->
                    val draft = if (replacement.type == exercise.type) {
                        HistorySetDraft.from(set.result, targetMethod)
                    } else {
                        defaultDraftForType(replacement.type, targetMethod)
                    }
                    put(set.id, draft)
                }
            }
        }
    }

    val filteredCatalog = remember(catalogVariants, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) catalogVariants
        else catalogVariants.filter {
            it.displayName.contains(trimmed, ignoreCase = true) ||
                it.exerciseName.contains(trimmed, ignoreCase = true)
        }
    }

    FittyModalSheet(onDismissRequest = onDismiss, dismissible = !saving) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FullWrapText(
                text = "Сменить выполненный вариант",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "Плановые цели тренировки сохранятся.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val replacement = selectedReplacement
            if (replacement == null) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Поиск в каталоге") },
                    enabled = !saving,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("history-variant-search"),
                )
                filteredCatalog.take(30).forEach { candidate ->
                    Surface(
                        onClick = { selectedReplacement = candidate },
                        enabled = !saving,
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history-variant-option-${candidate.variantId}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(candidate.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = candidate.type.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Новый вариант: ${replacement.displayName}",
                    style = MaterialTheme.typography.titleMedium,
                )
                val targetMethod = replacement.weightRecordingMethod
                    ?: if (replacement.type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null
                val needsManualSets = replacement.type != exercise.type ||
                    targetMethod != currentMethod ||
                    replacement.isPerSideSet != currentPerSide
                if (needsManualSets) {
                    Text(
                        text = "Параметры учёта нагрузки изменились — проверьте или исправьте значения подходов вручную:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    exercise.sets.sortedBy { it.position }.forEachIndexed { index, set ->
                        val draft = manualDrafts[set.id] ?: defaultDraftForType(replacement.type, targetMethod)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Подход ${index + 1}", style = MaterialTheme.typography.labelLarge)
                            if (replacement.type == ExerciseType.WEIGHT_AND_REPS) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = draft.weight,
                                        onValueChange = { manualDrafts[set.id] = draft.copy(weight = it) },
                                        label = { Text("Вес, кг") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("history-variant-set-weight-${set.id}"),
                                    )
                                    OutlinedTextField(
                                        value = draft.measure,
                                        onValueChange = { manualDrafts[set.id] = draft.copy(measure = it) },
                                        label = { Text("Повторения") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("history-variant-set-measure-${set.id}"),
                                    )
                                }
                            } else {
                                OutlinedTextField(
                                    value = draft.measure,
                                    onValueChange = { manualDrafts[set.id] = draft.copy(measure = it) },
                                    label = { Text(replacement.type.label) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("history-variant-set-measure-${set.id}"),
                                )
                            }
                        }
                    }
                }

                val resolvedSets = if (needsManualSets) {
                    exercise.sets.mapNotNull { set ->
                        manualDrafts[set.id]?.result()?.let { set.id to it }
                    }.toMap()
                } else {
                    emptyMap()
                }
                val canConfirm = !needsManualSets || resolvedSets.size == exercise.sets.size

                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { selectedReplacement = null },
                        enabled = !saving,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("Назад")
                    }
                    Button(
                        onClick = { onConfirm(replacement.toLegacyCatalogExercise(), resolvedSets) },
                        enabled = !saving && canConfirm,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("history-variant-confirm"),
                    ) {
                        Text("Применить")
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryPlatesOnlyConversionSheet(
    currentExerciseId: Long,
    entries: List<CompletedPlatesOnlyEntry>,
    saving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConvert: (Set<Long>, Double) -> Unit,
) {
    var startingResistanceText by remember(currentExerciseId) { mutableStateOf("") }
    var selectedIds by remember(currentExerciseId, entries) {
        mutableStateOf(
            entries.map { it.exerciseId }.filter { it == currentExerciseId }.toSet()
                .ifEmpty { setOf(currentExerciseId) },
        )
    }
    val parsedResistance = startingResistanceText.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it > 0.0 }
    val canConvert = parsedResistance != null && selectedIds.isNotEmpty()

    FittyModalSheet(onDismissRequest = onDismiss, dismissible = !saving) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FullWrapText(
                text = "Пересчитать «только блины» в полный вес",
                style = MaterialTheme.typography.headlineSmall,
            )
            OutlinedTextField(
                value = startingResistanceText,
                onValueChange = { startingResistanceText = it },
                label = { Text("Начальное сопротивление, кг") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                enabled = !saving,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("history-plates-starting-resistance"),
            )

            Text("Выберите прошлые записи для пересчёта", style = MaterialTheme.typography.labelLarge)
            entries.forEach { entry ->
                val checked = entry.exerciseId in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !saving) {
                            selectedIds = if (checked) selectedIds - entry.exerciseId else selectedIds + entry.exerciseId
                        }
                        .padding(vertical = 4.dp)
                        .testTag("history-plates-entry-${entry.exerciseId}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            selectedIds = if (isChecked) selectedIds + entry.exerciseId else selectedIds - entry.exerciseId
                        },
                        enabled = !saving,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.dayName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${entry.programName} · ${entry.setCount} подх.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !saving,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Text("Отмена")
                }
                Button(
                    onClick = { parsedResistance?.let { onConvert(selectedIds, it) } },
                    enabled = !saving && canConvert,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("history-plates-convert-confirm"),
                ) {
                    Text("Пересчитать")
                }
            }
        }
    }
}

private fun defaultDraftForType(
    type: ExerciseType,
    weightRecordingMethod: WeightRecordingMethod? = null,
): HistorySetDraft = when (type) {
    ExerciseType.WEIGHT_AND_REPS -> HistorySetDraft.from(SetResult.WeightAndReps(20.0, 10), weightRecordingMethod)
    ExerciseType.REPS -> HistorySetDraft.from(SetResult.Reps(10))
    ExerciseType.DURATION -> HistorySetDraft.from(SetResult.Duration(30))
    ExerciseType.DISTANCE -> HistorySetDraft.from(SetResult.Distance(100.0))
}
