package com.delaynore.fitty.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.opposite
import com.delaynore.fitty.ui.CompactText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.FittySheetContent
import com.delaynore.fitty.ui.FullWrapText
import com.delaynore.fitty.ui.toLoadLampKind
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun HomeTrainingWeekSheet(
    sheet: HomeSheet,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirmSkipDay: () -> Unit,
    onOpenConfirmEndWeekEarly: () -> Unit,
    onConfirmEndWeekEarly: () -> Unit,
    onConfirmCancelWorkout: () -> Unit,
) {
    FittyModalSheet(
        onDismissRequest = onDismiss,
        dismissible = !busy,
    ) {
        when (sheet) {
            is HomeSheet.SkipDay -> SkipDaySheetContent(
                sheet = sheet,
                busy = busy,
                error = error,
                onConfirm = onConfirmSkipDay,
                onDismiss = onDismiss,
            )
            is HomeSheet.LockedWeek -> LockedWeekSheetContent(
                sheet = sheet,
                busy = busy,
                onEndWeekEarlyClick = onOpenConfirmEndWeekEarly,
                onDismiss = onDismiss,
            )
            is HomeSheet.ConfirmEndWeekEarly -> ConfirmEndWeekEarlySheetContent(
                sheet = sheet,
                busy = busy,
                error = error,
                onConfirm = onConfirmEndWeekEarly,
                onDismiss = onDismiss,
            )
            is HomeSheet.CancelWorkout -> CancelWorkoutHomeSheetContent(
                sheet = sheet,
                busy = busy,
                error = error,
                onConfirm = onConfirmCancelWorkout,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun SkipDaySheetContent(
    sheet: HomeSheet.SkipDay,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    FittySheetContent(title = "Пропустить ${sheet.dayName} в этой неделе?") {
        FullWrapText(
            text = "День пропустится только в текущем проходе (${trainingWeekLabelLower(sheet.variant)}). " +
                "В следующей тренировочной неделе он снова будет в плане.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (sheet.willClosePass) {
            val nextWeekAccusative = trainingWeekLabelAccusative(sheet.variant.opposite())
            val firstDaySuffix = if (sheet.nextPassFirstDayName.isNotBlank()) {
                " с «${sheet.nextPassFirstDayName}»"
            } else {
                ""
            }
            Surface(
                color = FittyTheme.colors.warnContainer,
                contentColor = FittyTheme.colors.onWarnContainer,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, FittyTheme.colors.warnBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home-skip-last-day-callout"),
            ) {
                FullWrapText(
                    text = "Это последний оставшийся день прохода. После пропуска текущая неделя завершится, " +
                        "и Fitty предложит $nextWeekAccusative$firstDaySuffix.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.onWarnContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        error?.let {
            FullWrapText(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onConfirm,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("home-skip-confirm-button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FittyTheme.colors.warn,
                    contentColor = FittyTheme.colors.onWarn,
                ),
            ) {
                CompactText(
                    text = "Пропустить ${sheet.dayName}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            OutlinedButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Отмена")
            }
        }
    }
}

@Composable
private fun LockedWeekSheetContent(
    sheet: HomeSheet.LockedWeek,
    busy: Boolean,
    onEndWeekEarlyClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    FittySheetContent(title = "${sheet.variant.toLoadLampKind().label} уже идёт") {
        if (sheet.hasActiveWorkout) {
            val message = when {
                sheet.resolvedCount == 0 && sheet.isActiveWorkoutInCurrentProgram ->
                    "Сейчас запущена первая тренировка прохода — сменить вариант недели можно после её отмены."
                sheet.resolvedCount == 0 ->
                    "Сменить вариант недели можно после того, как текущая тренировка будет завершена или отменена."
                else ->
                    "Завершить неделю досрочно можно после того, как текущая тренировка будет завершена или отменена."
            }
            FullWrapText(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Понятно")
            }
        } else {
            FullWrapText(
                text = "Пройдено ${sheet.resolvedCount} из ${sheet.totalCount} дн. " +
                    "Вариант фиксируется на весь проход, чтобы сохранять чистую историю и подсказки.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val hint = when (sheet.variant) {
                TrainingWeekVariant.LIGHT ->
                    "Если силы вернулись раньше — можно завершить лёгкую неделю досрочно и открыть новую тяжёлую."
                TrainingWeekVariant.HEAVY ->
                    "Если нужна полная разгрузка — можно завершить неделю досрочно и открыть новую лёгкую."
            }
            FullWrapText(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onEndWeekEarlyClick,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("home-end-week-early-button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Text("Завершить неделю досрочно")
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Понятно")
                }
            }
        }
    }
}

@Composable
private fun ConfirmEndWeekEarlySheetContent(
    sheet: HomeSheet.ConfirmEndWeekEarly,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currentAccusative = trainingWeekLabelAccusative(sheet.variant)
    val currentPluralShort = trainingWeekShortPluralLower(sheet.variant)
    val nextAccusative = trainingWeekLabelAccusative(sheet.variant.opposite())
    FittySheetContent(title = "Завершить $currentAccusative досрочно?") {
        FullWrapText(
            text = "Выполненные дни останутся в истории как $currentPluralShort. " +
                "Оставшиеся дни (${sheet.todoCount}) закроются, и откроется новый проход — " +
                "Fitty предложит $nextAccusative.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let {
            FullWrapText(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onConfirm,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("home-end-week-confirm-button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FittyTheme.colors.warn,
                    contentColor = FittyTheme.colors.onWarn,
                ),
            ) {
                CompactText(
                    text = "Завершить и перейти к новой неделе",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            OutlinedButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Отмена")
            }
        }
    }
}

private fun trainingWeekLabelLower(variant: TrainingWeekVariant): String = when (variant) {
    TrainingWeekVariant.HEAVY -> "тяжёлая неделя"
    TrainingWeekVariant.LIGHT -> "лёгкая неделя"
}

private fun trainingWeekLabelAccusative(variant: TrainingWeekVariant): String = when (variant) {
    TrainingWeekVariant.HEAVY -> "тяжёлую неделю"
    TrainingWeekVariant.LIGHT -> "лёгкую неделю"
}

private fun trainingWeekShortPluralLower(variant: TrainingWeekVariant): String = when (variant) {
    TrainingWeekVariant.HEAVY -> "тяжёлые"
    TrainingWeekVariant.LIGHT -> "лёгкие"
}
