package com.delaynore.fitty.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.BARBELL_BASE_PRESETS_KG
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.parseSymmetricLoadDraft
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyModalSheet

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeightCalculatorSheet(
    state: WeightCalculatorSheetState,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSelectBasePreset: (Double) -> Unit,
    onBaseChange: (String) -> Unit,
    onPerSideChange: (String) -> Unit,
    onTogglePlatesOnly: (Boolean) -> Unit,
    onApply: () -> Unit,
) {
    var baseResetVersion by remember(state.exerciseId, state.position) { mutableIntStateOf(0) }
    val mode = if (state.platesOnly) {
        MachineStartingResistanceMode.PLATES_ONLY
    } else {
        MachineStartingResistanceMode.FULL_WEIGHT
    }
    val parsed = parseSymmetricLoadDraft(
        baseText = state.baseText,
        perSideText = state.perSideText,
        mode = mode,
    )
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !saving,
        modifier = Modifier.testTag("weight-calculator-sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Калькулятор веса",
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.supportsPlatesOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Только блины",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Неизвестное начальное сопротивление тренажёра",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.platesOnly,
                        onCheckedChange = onTogglePlatesOnly,
                        enabled = !saving,
                        modifier = Modifier.testTag("calc-plates-only-toggle"),
                    )
                }
            }

            if (!state.platesOnly) {
                Text(
                    text = "Пресеты грифа",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BARBELL_BASE_PRESETS_KG.forEach { preset ->
                        val label = formatDecimal(preset)
                        val selected = state.baseText.trim().replace(',', '.').toDoubleOrNull() == preset
                        FilterChip(
                            selected = selected,
                            onClick = {
                                baseResetVersion++
                                onSelectBasePreset(preset)
                            },
                            enabled = !saving,
                            label = { Text("$label кг") },
                            modifier = Modifier.testTag("calc-preset-$label"),
                        )
                    }
                }
                DraftTextField(
                    value = state.baseText,
                    onValueChange = onBaseChange,
                    resetKey = Triple(state.exerciseId, state.position, baseResetVersion),
                    enabled = !saving,
                    singleLine = true,
                    label = { Text("База / гриф, кг") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calc-base-input"),
                )
            }

            DraftTextField(
                value = state.perSideText,
                onValueChange = onPerSideChange,
                resetKey = state.exerciseId to state.position,
                enabled = !saving,
                singleLine = true,
                label = { Text("Блины на сторону, кг") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc-per-side-input"),
            )

            val previewText = if (parsed != null) {
                if (state.platesOnly) {
                    "2 × ${formatDecimal(parsed.perSideKg)} = ${formatDecimal(parsed.totalWeightKg)} кг (только блины)"
                } else {
                    "${formatDecimal(parsed.baseKg)} + 2 × ${formatDecimal(parsed.perSideKg)} = ${formatDecimal(parsed.totalWeightKg)} кг"
                }
            } else {
                "Введите вес блинов на сторону"
            }
            Text(
                text = previewText,
                style = MaterialTheme.typography.titleSmall,
                color = if (parsed != null) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.testTag("calc-preview-text"),
            )

            Button(
                onClick = onApply,
                enabled = !saving && parsed != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calc-apply-button"),
            ) {
                Text("Применить")
            }
        }
    }
}
