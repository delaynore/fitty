package com.delaynore.fitty.ui.measurements

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.domain.MILLIS_PER_MINUTE
import com.delaynore.fitty.domain.normalizeToMinuteMillis
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PICKER_DATE_FORMAT =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("ru"))
private val PICKER_TIME_FORMAT =
    DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("ru"))

private val StepperControlHeight = 44.dp
private val StepperButtonWidth = 48.dp

private val ConsumeVerticalPostScrollConnection = object : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = Offset(0f, available.y)

    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity = Velocity(0f, available.y)
}

/**
 * Prevents vertical overscroll inside a scrollable modal sheet body from bubbling up
 * to ModalBottomSheet's dismiss drag gesture. Dragging the sheet handle/header still dismisses it.
 */
internal fun Modifier.consumeSheetVerticalNestedScroll(): Modifier =
    nestedScroll(ConsumeVerticalPostScrollConnection)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MeasurementDateTimePicker(
    minuteMillis: Long,
    onMinuteChange: (Long) -> Unit,
    onNowMillis: () -> Long,
    modifier: Modifier = Modifier,
    error: String? = null,
    testTagPrefix: String = "measurement-datetime",
    useCurrentTimeOnSave: Boolean? = null,
    onUseCurrentTimeOnSaveChange: ((Boolean) -> Unit)? = null,
) {
    val zoneId = remember { ZoneId.systemDefault() }
    val zoned = remember(minuteMillis, zoneId) {
        Instant.ofEpochMilli(minuteMillis).atZone(zoneId)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val hasAutoToggle = useCurrentTimeOnSave != null && onUseCurrentTimeOnSaveChange != null
    val showManualPickers = !hasAutoToggle || !useCurrentTimeOnSave

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (hasAutoToggle) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Текущее время",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (useCurrentTimeOnSave) {
                                "Дата и время запишутся при сохранении"
                            } else {
                                "Укажите нужные дату и время вручную"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = useCurrentTimeOnSave,
                        onCheckedChange = onUseCurrentTimeOnSaveChange,
                        modifier = Modifier.testTag("$testTagPrefix-use-current-switch"),
                    )
                }
            }

            AnimatedVisibility(
                visible = showManualPickers,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (hasAutoToggle) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    // Date stepper row
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Дата",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DateTimeStepButton(
                                label = "−1д",
                                description = "Предыдущий день",
                                tag = "$testTagPrefix-minus-day",
                                onClick = {
                                    val updated = combineDateAndTime(
                                        zoned.toLocalDate().minusDays(1),
                                        zoned.toLocalTime(),
                                        zoneId,
                                    )
                                    onMinuteChange(updated)
                                },
                            )
                            DateTimeValueCapsule(
                                text = zoned.toLocalDate().format(PICKER_DATE_FORMAT),
                                isMetricFont = false,
                                tag = "$testTagPrefix-date-button",
                                modifier = Modifier.weight(1f),
                                onClick = { showDatePicker = true },
                            )
                            DateTimeStepButton(
                                label = "+1д",
                                description = "Следующий день",
                                tag = "$testTagPrefix-plus-day",
                                onClick = {
                                    val updated = combineDateAndTime(
                                        zoned.toLocalDate().plusDays(1),
                                        zoned.toLocalTime(),
                                        zoneId,
                                    )
                                    onMinuteChange(updated)
                                },
                            )
                        }
                    }

                    // Time stepper row
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Время",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Сейчас",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable(role = Role.Button) {
                                        onMinuteChange(normalizeToMinuteMillis(onNowMillis()))
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("$testTagPrefix-now"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DateTimeStepButton(
                                label = "−1",
                                description = "Уменьшить время на 1 минуту",
                                tag = "$testTagPrefix-minus-min",
                                onClick = { onMinuteChange(minuteMillis - MILLIS_PER_MINUTE) },
                            )
                            DateTimeValueCapsule(
                                text = zoned.toLocalTime().format(PICKER_TIME_FORMAT),
                                isMetricFont = true,
                                tag = "$testTagPrefix-time-button",
                                modifier = Modifier.weight(1f),
                                onClick = { showTimePicker = true },
                            )
                            DateTimeStepButton(
                                label = "+1",
                                description = "Увеличить время на 1 минуту",
                                tag = "$testTagPrefix-plus-min",
                                onClick = { onMinuteChange(minuteMillis + MILLIS_PER_MINUTE) },
                            )
                        }
                    }
                }
            }

            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("$testTagPrefix-error"),
                )
            }
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = zoned.toLocalDate()
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedUtcMillis = datePickerState.selectedDateMillis
                        if (selectedUtcMillis != null) {
                            val selectedDate = Instant.ofEpochMilli(selectedUtcMillis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val updatedMillis = combineDateAndTime(selectedDate, zoned.toLocalTime(), zoneId)
                            onMinuteChange(updatedMillis)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Отмена")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = zoned.hour,
            initialMinute = zoned.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Выберите время") },
            text = {
                TimePicker(state = timePickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        val updatedMillis = combineDateAndTime(zoned.toLocalDate(), selectedTime, zoneId)
                        onMinuteChange(updatedMillis)
                        showTimePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Отмена")
                }
            },
        )
    }
}

@Composable
private fun DateTimeStepButton(
    label: String,
    description: String,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, FittyTheme.colors.quickChipBorder),
        modifier = Modifier
            .height(StepperControlHeight)
            .width(StepperButtonWidth)
            .testTag(tag)
            .semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = FittyTheme.typography.metric.copy(fontSize = 15.sp, lineHeight = 16.sp),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun DateTimeValueCapsule(
    text: String,
    isMetricFont: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .height(StepperControlHeight)
            .testTag(tag),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = if (isMetricFont) {
                    FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 22.sp)
                } else {
                    MaterialTheme.typography.bodyLarge
                },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun combineDateAndTime(
    date: LocalDate,
    time: LocalTime,
    zoneId: ZoneId,
): Long = LocalDateTime.of(date, time)
    .atZone(zoneId)
    .toInstant()
    .toEpochMilli()
    .let(::normalizeToMinuteMillis)
