package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.MILLIS_PER_MINUTE
import com.delaynore.fitty.domain.normalizeToMinuteMillis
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

private val CompactPickerButtonPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)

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
) {
    val zoneId = remember { ZoneId.systemDefault() }
    val zoned = remember(minuteMillis, zoneId) {
        Instant.ofEpochMilli(minuteMillis).atZone(zoneId)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Дата",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(52.dp),
            )
            OutlinedButton(
                onClick = { showDatePicker = true },
                contentPadding = CompactPickerButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .testTag("$testTagPrefix-date-button"),
            ) {
                Text(
                    text = zoned.toLocalDate().format(PICKER_DATE_FORMAT),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { showTimePicker = true },
                contentPadding = CompactPickerButtonPadding,
                modifier = Modifier.testTag("$testTagPrefix-time-button"),
            ) {
                Text(
                    text = zoned.toLocalTime().format(PICKER_TIME_FORMAT),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            OutlinedButton(
                onClick = { onMinuteChange(minuteMillis - MILLIS_PER_MINUTE) },
                contentPadding = CompactPickerButtonPadding,
                modifier = Modifier.testTag("$testTagPrefix-minus-min"),
            ) {
                Text("−1 м", maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { onMinuteChange(minuteMillis + MILLIS_PER_MINUTE) },
                contentPadding = CompactPickerButtonPadding,
                modifier = Modifier.testTag("$testTagPrefix-plus-min"),
            ) {
                Text("+1 м", maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { onMinuteChange(normalizeToMinuteMillis(onNowMillis())) },
                contentPadding = CompactPickerButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .testTag("$testTagPrefix-now"),
            ) {
                Text("Сейчас", maxLines = 1, softWrap = false)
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

private fun combineDateAndTime(
    date: LocalDate,
    time: LocalTime,
    zoneId: ZoneId,
): Long = LocalDateTime.of(date, time)
    .atZone(zoneId)
    .toInstant()
    .toEpochMilli()
    .let(::normalizeToMinuteMillis)
