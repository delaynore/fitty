package com.delaynore.fitty.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlin.math.round

internal const val DEFAULT_ONE_RM_SAMPLE_WEIGHT_KG: Double = 60.0
internal const val DEFAULT_ONE_RM_SAMPLE_REPS: Int = 8
internal const val DEFAULT_ONE_RM_TARGET_REPS: Int = 10

internal val OneRmFormula.displayName: String
    get() = when (this) {
        OneRmFormula.EPLEY -> "Эпли"
        OneRmFormula.BRZYCKI -> "Бжицки"
        OneRmFormula.OCONNER -> "О’Коннер"
        OneRmFormula.LOMBARDI -> "Ломбарди"
        OneRmFormula.LANDER -> "Ландер"
        OneRmFormula.MAYHEW -> "Мейхью"
        OneRmFormula.WATHAN -> "Уотан"
    }

internal val OneRmFormula.hint: String
    get() = when (this) {
        OneRmFormula.EPLEY -> "Классика, хорошо работает на 5–12 повт."
        OneRmFormula.BRZYCKI -> "Точнее на малых повторениях (2–10)"
        OneRmFormula.OCONNER -> "Более консервативная оценка 1RM"
        OneRmFormula.LOMBARDI -> "Степенная модель (вес × повт.^0.10)"
        OneRmFormula.LANDER -> "Линейный % от максимума"
        OneRmFormula.MAYHEW -> "Экспоненциальная модель"
        OneRmFormula.WATHAN -> "Близка к Эпли в среднем диапазоне"
    }

internal fun formatEstimatedWeight(weightKg: Double): String {
    val rounded = round(weightKg * 100.0) / 100.0
    return formatDecimal(rounded)
}

@Composable
internal fun OneRmFormulaSheet(
    selectedFormula: OneRmFormula,
    onSelectFormula: (OneRmFormula) -> Unit,
    onDismiss: () -> Unit,
    sampleWeightKg: Double = DEFAULT_ONE_RM_SAMPLE_WEIGHT_KG,
    sampleReps: Int = DEFAULT_ONE_RM_SAMPLE_REPS,
    targetReps: Int = DEFAULT_ONE_RM_TARGET_REPS,
    description: String = "Используется в подборе веса «По повторениям». Пример для замера ${
        if (sampleWeightKg.isFinite()) formatDecimal(sampleWeightKg) else "—"
    } кг × $sampleReps повт. под цель $targetReps повт.:",
    dismissLabel: String = "Готово",
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        FittySheetContent(
            title = "Формула расчёта 1RM",
            modifier = Modifier.verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OneRmFormula.entries.forEach { formula ->
                    val selected = formula == selectedFormula
                    val estimated = formula.estimateWorkingWeight(
                        weightKg = sampleWeightKg,
                        reps = sampleReps,
                        targetReps = targetReps,
                    )
                    OneRmFormulaOptionCard(
                        formula = formula,
                        selected = selected,
                        estimatedWeightKg = estimated,
                        onClick = { onSelectFormula(formula) },
                    )
                }
            }

            Column(Modifier.padding(top = 4.dp)) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(dismissLabel)
                }
            }
        }
    }
}

@Composable
internal fun OneRmFormulaOptionCard(
    formula: OneRmFormula,
    selected: Boolean,
    estimatedWeightKg: Double?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (selected) {
        BorderStroke(1.dp, FittyTheme.colors.primaryBorder)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    val title = if (formula == OneRmFormula.DEFAULT) {
        "${formula.displayName} · по умолчанию"
    } else {
        formula.displayName
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FormulaRadioIndicator(selected = selected)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = formula.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (estimatedWeightKg != null) {
                Text(
                    text = "≈ ${formatEstimatedWeight(estimatedWeightKg)} кг",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun FormulaRadioIndicator(selected: Boolean) {
    val modifier = if (selected) {
        Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
    } else {
        Modifier
            .size(20.dp)
            .clip(CircleShape)
            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimary) {
                Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                    FittyGlyph(FittyIcon.Check)
                }
            }
        }
    }
}
