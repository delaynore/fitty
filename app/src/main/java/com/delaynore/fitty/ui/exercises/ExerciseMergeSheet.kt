package com.delaynore.fitty.ui.exercises

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantMergeAction
import com.delaynore.fitty.domain.compatibleTargetVariantsForExerciseMerge
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FittySheetContent
import com.delaynore.fitty.ui.FullWrapText

@Composable
internal fun ExerciseMergeModalSheet(
    sourceExercise: Exercise,
    sheet: ExerciseMergeSheetState,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onSelectTargetExercise: (String) -> Unit,
    onUpdateVariantMapping: (String, VariantMergeAction) -> Unit,
    onProceedToConfirm: () -> Unit,
    onSelectConfirmedEquipment: (PrimaryEquipment) -> Unit,
    onToggleEquipmentConfirmed: (Boolean) -> Unit,
    onConfirmMergeExercise: () -> Unit,
    onSelectTargetVariant: (String) -> Unit,
    onConfirmMergeVariant: () -> Unit,
) {
    val merging = (sheet as? ExerciseMergeSheetState.ExerciseWizard)?.merging == true ||
        (sheet as? ExerciseMergeSheetState.VariantWizard)?.merging == true
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !merging,
    ) {
        when (sheet) {
            is ExerciseMergeSheetState.BlockedByActiveWorkout -> {
                BlockedByActiveWorkoutContent(
                    variantName = sheet.variantName,
                    onClose = onDismiss,
                )
            }
            is ExerciseMergeSheetState.ExerciseWizard -> {
                val customSource = sourceExercise as? Exercise.Custom
                if (customSource != null) {
                    ExerciseMergeWizardContent(
                        source = customSource,
                        sheet = sheet,
                        onBack = onBack,
                        onDismiss = onDismiss,
                        onSelectTargetExercise = onSelectTargetExercise,
                        onUpdateVariantMapping = onUpdateVariantMapping,
                        onProceedToConfirm = onProceedToConfirm,
                        onSelectConfirmedEquipment = onSelectConfirmedEquipment,
                        onToggleEquipmentConfirmed = onToggleEquipmentConfirmed,
                        onConfirmMergeExercise = onConfirmMergeExercise,
                    )
                }
            }
            is ExerciseMergeSheetState.VariantWizard -> {
                VariantMergeWizardContent(
                    exercise = sourceExercise,
                    sheet = sheet,
                    onBack = onBack,
                    onDismiss = onDismiss,
                    onSelectTargetVariant = onSelectTargetVariant,
                    onConfirmMergeVariant = onConfirmMergeVariant,
                )
            }
        }
    }
}

@Composable
private fun BlockedByActiveWorkoutContent(
    variantName: String?,
    onClose: () -> Unit,
) {
    val subject = if (variantName != null) "Вариант «$variantName»" else "Это упражнение"
    FittySheetContent(
        title = "Объединение недоступно",
    ) {
        Text(
            text = "$subject сейчас используется в активной тренировке. Завершите или отмените тренировку, чтобы объединить дубликат.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onClose,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .testTag("merge-blocked-close"),
        ) {
            Text("Понятно")
        }
    }
}

@Composable
private fun ExerciseMergeWizardContent(
    source: Exercise.Custom,
    sheet: ExerciseMergeSheetState.ExerciseWizard,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    onSelectTargetExercise: (String) -> Unit,
    onUpdateVariantMapping: (String, VariantMergeAction) -> Unit,
    onProceedToConfirm: () -> Unit,
    onSelectConfirmedEquipment: (PrimaryEquipment) -> Unit,
    onToggleEquipmentConfirmed: (Boolean) -> Unit,
    onConfirmMergeExercise: () -> Unit,
) {
    when (sheet.step) {
        ExerciseMergeStep.SELECT_TARGET -> {
            FittySheetContent(
                title = "Объединить упражнение",
            ) {
                Text(
                    text = "Выберите совместимое целевое упражнение. Ссылки в программах переключатся автоматически, снимки истории сохранятся.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (sheet.compatibleTargets.isEmpty()) {
                    Text(
                        text = "Нет совместимых упражнений для объединения.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("merge-no-targets"),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sheet.compatibleTargets.forEach { target ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(role = Role.Button) { onSelectTargetExercise(target.id) }
                                    .testTag("merge-target-${target.id}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    FullWrapText(
                                        text = target.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = buildString {
                                            append(if (target.isBuiltIn) "Встроенное" else "Своё")
                                            append(" · ")
                                            append(primaryEquipmentLabel(target.primaryEquipment))
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Отмена")
                }
            }
        }

        ExerciseMergeStep.MAP_VARIANTS -> {
            val target = sheet.selectedTarget ?: return
            val sourceVariants = buildList<ExerciseVariant> {
                add(source.baseVariant)
                addAll(source.namedVariants)
            }
            FittySheetContent(
                title = "Сопоставление вариантов",
            ) {
                Text(
                    text = "Укажите, в какой вариант «${target.name}» перенести каждый вариант исходного упражнения.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    sourceVariants.forEach { sourceVariant ->
                        val sourceLabel = when (sourceVariant) {
                            is ExerciseVariant.Base -> "Базовый вариант"
                            is ExerciseVariant.Named -> sourceVariant.name
                        }
                        val compatibleTargets = compatibleTargetVariantsForExerciseMerge(sourceVariant, target)
                        val currentAction = sheet.variantMappings[sourceVariant.id]
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = if (sourceVariant.isPerSideSet) "$sourceLabel · на каждую сторону" else sourceLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                compatibleTargets.forEach { targetVariant ->
                                    val targetLabel = when (targetVariant) {
                                        is ExerciseVariant.Base -> "Базовый вариант"
                                        is ExerciseVariant.Named -> targetVariant.name
                                    }
                                    val selected = (currentAction as? VariantMergeAction.MergeInto)?.targetVariantId == targetVariant.id
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(role = Role.RadioButton) {
                                                onUpdateVariantMapping(
                                                    sourceVariant.id,
                                                    VariantMergeAction.MergeInto(targetVariant.id),
                                                )
                                            }
                                            .testTag("merge-map-${sourceVariant.id}-into-${targetVariant.id}"),
                                    ) {
                                        RadioButton(selected = selected, onClick = null)
                                        Text(
                                            text = "Объединить с: $targetLabel",
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                                val isTransfer = currentAction is VariantMergeAction.TransferAsNew
                                val transferName = (currentAction as? VariantMergeAction.TransferAsNew)?.name
                                    ?: when (sourceVariant) {
                                        is ExerciseVariant.Base -> source.name
                                        is ExerciseVariant.Named -> sourceVariant.name
                                    }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.RadioButton) {
                                            onUpdateVariantMapping(
                                                sourceVariant.id,
                                                VariantMergeAction.TransferAsNew(transferName),
                                            )
                                        }
                                        .testTag("merge-map-${sourceVariant.id}-transfer"),
                                ) {
                                    RadioButton(selected = isTransfer, onClick = null)
                                    Text(
                                        text = "Перенести как отдельный вариант",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                if (isTransfer) {
                                    DraftTextField(
                                        value = transferName,
                                        onValueChange = { next ->
                                            onUpdateVariantMapping(
                                                sourceVariant.id,
                                                VariantMergeAction.TransferAsNew(next),
                                            )
                                        },
                                        placeholder = { Text("Название варианта") },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("merge-transfer-name-${sourceVariant.id}"),
                                    )
                                }
                            }
                        }
                    }
                }
                if (sheet.mappingError != null) {
                    Text(
                        text = sheet.mappingError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("merge-mapping-error"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Назад")
                    }
                    Button(
                        onClick = onProceedToConfirm,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("merge-next-confirm"),
                    ) {
                        Text("Далее")
                    }
                }
            }
        }

        ExerciseMergeStep.CONFIRM -> {
            val target = sheet.selectedTarget ?: return
            FittySheetContent(
                title = "Подтвердите объединение",
            ) {
                Text(
                    text = "«${source.name}» будет объединено с «${target.name}» и удалено окончательно без архива и отмены. Ссылки в программах переключатся автоматически, снимки истории сохранят исходные названия.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (sheet.requiresEquipmentConfirmation) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Итоговый основной инвентарь цели",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            sheet.equipmentOptions.forEach { option ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(role = Role.RadioButton) {
                                            onSelectConfirmedEquipment(option)
                                        }
                                        .testTag("merge-equipment-option-${primaryEquipmentTag(option)}"),
                                ) {
                                    RadioButton(
                                        selected = sheet.confirmedEquipment == option,
                                        onClick = null,
                                    )
                                    Text(
                                        text = primaryEquipmentLabel(option),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Checkbox) {
                                        onToggleEquipmentConfirmed(!sheet.equipmentConfirmed)
                                    }
                                    .testTag("merge-equipment-confirm-checkbox"),
                            ) {
                                Checkbox(
                                    checked = sheet.equipmentConfirmed,
                                    onCheckedChange = null,
                                )
                                Text(
                                    text = "Подтверждаю итоговый основной инвентарь",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
                if (sheet.failed) {
                    Text(
                        text = "Не удалось выполнить объединение. Попробуйте ещё раз.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                val canConfirm = !sheet.merging &&
                    (!sheet.requiresEquipmentConfirmation || (sheet.equipmentConfirmed && sheet.confirmedEquipment != null))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        enabled = !sheet.merging,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Назад")
                    }
                    Button(
                        onClick = onConfirmMergeExercise,
                        enabled = canConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("merge-confirm-button"),
                    ) {
                        Text(if (sheet.merging) "Объединяем…" else "Объединить")
                    }
                }
            }
        }
    }
}

@Composable
private fun VariantMergeWizardContent(
    exercise: Exercise,
    sheet: ExerciseMergeSheetState.VariantWizard,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    onSelectTargetVariant: (String) -> Unit,
    onConfirmMergeVariant: () -> Unit,
) {
    if (!sheet.confirming) {
        FittySheetContent(
            title = "Объединить вариант",
        ) {
            Text(
                text = "Выберите целевой вариант упражнения «${exercise.name}» с тем же типом подхода.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sheet.compatibleTargets.isEmpty()) {
                Text(
                    text = "Нет совместимых вариантов для объединения.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("merge-variant-no-targets"),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sheet.compatibleTargets.forEach { targetVariant ->
                        val label = when (targetVariant) {
                            is ExerciseVariant.Base -> "Базовый вариант"
                            is ExerciseVariant.Named -> targetVariant.name
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(role = Role.Button) { onSelectTargetVariant(targetVariant.id) }
                                .testTag("merge-variant-target-${targetVariant.id}"),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Отмена")
            }
        }
    } else {
        val targetVariant = sheet.compatibleTargets.find { it.id == sheet.selectedTargetVariantId }
        val targetLabel = when (targetVariant) {
            is ExerciseVariant.Base -> "базовый вариант"
            is ExerciseVariant.Named -> "«${targetVariant.name}»"
            null -> ""
        }
        FittySheetContent(
            title = "Подтвердите объединение",
        ) {
            Text(
                text = "Вариант «${sheet.sourceVariantName}» будет объединён с $targetLabel и удалён окончательно без архива и отмены. Ссылки в программах переключатся автоматически, снимки истории сохранятся.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sheet.failed) {
                Text(
                    text = "Не удалось выполнить объединение. Попробуйте ещё раз.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onBack,
                    enabled = !sheet.merging,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Назад")
                }
                Button(
                    onClick = onConfirmMergeVariant,
                    enabled = !sheet.merging,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("merge-variant-confirm-button"),
                ) {
                    Text(if (sheet.merging) "Объединяем…" else "Объединить")
                }
            }
        }
    }
}

private fun primaryEquipmentLabel(equipment: PrimaryEquipment): String = when (equipment) {
    is PrimaryEquipment.Specific -> equipment.equipment.label
    PrimaryEquipment.EquipmentFree -> "Без инвентаря"
    PrimaryEquipment.Unspecified -> "Не указан"
}

private fun primaryEquipmentTag(equipment: PrimaryEquipment): String = when (equipment) {
    is PrimaryEquipment.Specific -> equipment.equipment.id
    PrimaryEquipment.EquipmentFree -> "equipment_free"
    PrimaryEquipment.Unspecified -> "unspecified"
}
