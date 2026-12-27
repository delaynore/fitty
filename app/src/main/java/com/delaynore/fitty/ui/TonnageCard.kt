package com.delaynore.fitty.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.BodyWeightLoadIncrease
import com.delaynore.fitty.domain.EstimatedLoadIncompletenessReason
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.domain.WorkoutEstimatedTonnage
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.formatHistoryGroupedNumber
import com.delaynore.fitty.domain.formatHistoryMonthlyTonnage
import kotlin.math.round

internal fun TonnageComparison.showsEstimated(mode: TonnageDisplayMode): Boolean =
    current.estimated.totalApplicableSets > 0 && when (mode) {
        TonnageDisplayMode.EXTERNAL -> false
        TonnageDisplayMode.ESTIMATED -> true
        TonnageDisplayMode.BOTH -> current.includesBodyWeight ||
            (current.estimated.tonnageKg != current.externalKg)
    }

@Composable
internal fun TonnageCard(
    comparison: TonnageComparison,
    mode: TonnageDisplayMode,
    modifier: Modifier = Modifier,
    monthly: Boolean = false,
    showEqualEstimates: Boolean = false,
    showIncompletePeriods: Boolean = false,
) {
    val current = comparison.current
    val previous = comparison.previous
    val showExternal = mode != TonnageDisplayMode.ESTIMATED && current.externalKg != null
    val previousEstimate = previous?.estimated
    val compareIncomplete = showIncompletePeriods && previousEstimate != null &&
        (!current.estimated.isComplete || !previousEstimate.isComplete)
    val showEstimated = (compareIncomplete && mode != TonnageDisplayMode.EXTERNAL) ||
        comparison.showsEstimated(mode) ||
        (showEqualEstimates && mode == TonnageDisplayMode.BOTH && current.estimated.totalApplicableSets > 0)
    if (!showExternal && !showEstimated) return

    val estimate = current.estimated
    var showReasons by rememberSaveable { mutableStateOf(false) }
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showExternal) {
                TonnageValue(
                    label = "Внешний тоннаж",
                    value = tonnageLabel(current.externalKg, monthly),
                    delta = tonnageDelta(current.externalKg, previous?.externalKg),
                )
            }
            if (showEstimated) {
                val value = tonnageLabel(estimate.tonnageKg, monthly && estimate.isComplete)
                val label = if (estimate.isLowerBound) "≥ $value" else value
                val delta = if (estimate.isComplete && previous?.estimated?.isComplete == true) {
                    tonnageDelta(estimate.tonnageKg, previous.estimated.tonnageKg)
                } else {
                    null
                }
                if (compareIncomplete) {
                    TextButton(
                        onClick = { showReasons = true },
                        modifier = Modifier.testTag("tonnage-incompleteness"),
                    ) {
                        Column {
                            Text("Расчётный тоннаж", style = MaterialTheme.typography.labelMedium)
                            Text("Выбранная неделя · ${estimate.completenessLabel(monthly)}")
                            Text("Предыдущая неделя · ${previousEstimate.completenessLabel(monthly)}")
                        }
                    }
                } else if (estimate.isComplete) {
                    TonnageValue("Расчётный тоннаж", label, delta)
                } else {
                    TextButton(
                        onClick = { showReasons = true },
                        modifier = Modifier.testTag("tonnage-incompleteness"),
                    ) {
                        TonnageValue(
                            label = "Расчётный тоннаж",
                            value = estimate.completenessLabel(monthly),
                            delta = null,
                        )
                    }
                }
            }
        }
    }

    if (showReasons && showEstimated && (!estimate.isComplete || compareIncomplete)) {
        FittyModalSheet(onDismissRequest = { showReasons = false }) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .consumeSheetVerticalNestedScroll()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
                    .testTag("tonnage-incompleteness-sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Почему тоннаж рассчитан не полностью", style = MaterialTheme.typography.titleLarge)
                val incomplete = if (compareIncomplete) {
                    estimate.incompleteExercises + previousEstimate.incompleteExercises
                } else {
                    estimate.incompleteExercises
                }
                incomplete.groupBy { it.reason }.forEach { (reason, exercises) ->
                    Text(reason.label(), style = MaterialTheme.typography.titleSmall)
                    exercises.groupBy { it.exerciseName }.forEach { (name, entries) ->
                        Text("$name · Подходов: ${entries.sumOf { it.incompleteSets }}")
                    }
                }
            }
        }
    }
}

@Composable
private fun TonnageValue(label: String, value: String, delta: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleSmall)
        delta?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun BodyWeightLoadIncreaseText(increase: BodyWeightLoadIncrease) {
    val before = increase.previousPerRepKg
    val after = increase.currentPerRepKg
    val delta = after - before
    Text("Результат для прогрессии без изменений", style = MaterialTheme.typography.bodyMedium)
    Text(
        "Расчётная нагрузка ${formatDecimal(before)} → ${formatDecimal(after)} кг " +
            "(+${formatDecimal(delta)} кг, +${formatDecimal(round(delta / before * 1000) / 10)}%)",
        style = MaterialTheme.typography.bodySmall,
    )
    Text(
        "Расчётный тоннаж ${formatDecimal(increase.previousTonnageKg)} → ${formatDecimal(increase.currentTonnageKg)} кг",
        style = MaterialTheme.typography.bodySmall,
    )
    Text(
        "Подсказки прогрессии опираются на записанное отягощение или помощь и повторы.",
        style = MaterialTheme.typography.bodySmall,
    )
}

private fun WorkoutEstimatedTonnage.completenessLabel(monthly: Boolean): String {
    val value = tonnageLabel(tonnageKg, monthly && isComplete)
    val label = if (isLowerBound) "≥ $value" else value
    return "$label · Полностью учтено подходов: $completeSets из $totalApplicableSets"
}

private fun tonnageLabel(kg: Double?, monthly: Boolean): String = when {
    kg == null -> "—"
    monthly -> formatHistoryMonthlyTonnage(kg) ?: "—"
    else -> "${formatHistoryGroupedNumber(kg)} кг"
}

private fun tonnageDelta(current: Double?, previous: Double?): String? {
    if (current == null || previous == null) return null
    val delta = current - previous
    val prefix = if (delta > 0) "+" else ""
    val weight = "$prefix${formatHistoryGroupedNumber(delta)} кг"
    if (previous == 0.0) return weight
    return "$weight ($prefix${formatDecimal(round(delta / previous * 1000) / 10)}%)"
}

private fun EstimatedLoadIncompletenessReason.label(): String = when (this) {
    EstimatedLoadIncompletenessReason.MISSING_BODY_WEIGHT -> "Нет замера массы тела на момент тренировки"
    EstimatedLoadIncompletenessReason.ASSISTANCE_EXCEEDS_BODY_WEIGHT -> "Помощь не меньше массы тела"
    EstimatedLoadIncompletenessReason.PARTIAL_BODY_WEIGHT_PARTICIPATION -> "Масса тела участвует частично"
    EstimatedLoadIncompletenessReason.UNSPECIFIED_BODY_WEIGHT_PARTICIPATION -> "Участие массы тела не указано"
}
