package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.BodyMetricKind
import com.delaynore.fitty.domain.BodyMetricSummary
import com.delaynore.fitty.domain.MeasurementSide
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val MEASUREMENT_DATE_FORMAT =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("ru"))

internal data class MeasurementFieldKey(
    val metricId: String,
    val side: MeasurementSide = MeasurementSide.UNSPECIFIED,
) {
    fun testTag(): String = if (side == MeasurementSide.UNSPECIFIED) {
        "measurement-input-$metricId"
    } else {
        "measurement-input-$metricId-${side.name.lowercase(Locale.ROOT)}"
    }
}

internal fun formatMeasurementValue(
    value: Double,
    kind: BodyMetricKind = BodyMetricKind.BODY_WEIGHT,
): String {
    val ru = Locale.forLanguageTag("ru")
    return if (kind == BodyMetricKind.CUSTOM) {
        val twoDecimals = String.format(ru, "%.2f", value)
        if (twoDecimals.endsWith("0")) String.format(ru, "%.1f", value) else twoDecimals
    } else {
        String.format(ru, "%.1f", value)
    }
}

internal fun formatMeasurementDelta(
    delta: Double,
    unit: String,
    kind: BodyMetricKind = BodyMetricKind.BODY_WEIGHT,
): String {
    val sign = if (delta > 0) "+" else if (delta < 0) "−" else ""
    val suffix = if (unit.isNotBlank()) " $unit" else ""
    return "$sign${formatMeasurementValue(abs(delta), kind)}$suffix"
}

internal fun formatMinuteMillis(minuteMillis: Long): String =
    Instant.ofEpochMilli(minuteMillis)
        .atZone(ZoneId.systemDefault())
        .format(MEASUREMENT_DATE_FORMAT)

internal fun formatMetricWithSide(metricName: String, side: MeasurementSide): String =
    if (side == MeasurementSide.UNSPECIFIED) {
        metricName
    } else {
        "$metricName (${side.label.lowercase(Locale.forLanguageTag("ru"))})"
    }

@Composable
internal fun PairedBodyMetricSummaryCard(
    metric: BodyMetric,
    summaries: List<BodyMetricSummary>,
) {
    val recordedSides = summaries.filter { it.latest != null }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("paired-metric-card-${metric.id}"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = metric.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (metric.isPinned) {
                    Text(
                        text = "Закреплён",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (recordedSides.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Нет замеров",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else {
                recordedSides.forEachIndexed { index, summary ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paired-metric-row-${metric.id}-${summary.side.name.lowercase(Locale.ROOT)}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = summary.side.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = summary.latestRecordedAtMinuteMillis?.let(::formatMinuteMillis)
                                    ?: "Нет замеров",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val latestText = summary.latest?.let {
                                "${formatMeasurementValue(it.value)} ${metric.unit}"
                            } ?: "—"
                            Text(
                                text = latestText,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val deltaText = summary.delta?.let {
                                formatMeasurementDelta(it, metric.unit)
                            } ?: "—"
                            Text(
                                text = deltaText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val ENTRY_SIDE_ORDER = listOf(
    MeasurementSide.LEFT,
    MeasurementSide.RIGHT,
    MeasurementSide.UNSPECIFIED,
)

@Composable
internal fun PairedMetricEntryFields(
    metric: BodyMetric,
    summariesBySide: Map<MeasurementSide, BodyMetricSummary>,
    draftValues: Map<MeasurementFieldKey, String>,
    fieldErrors: Map<MeasurementFieldKey, String>,
    onDraftChange: (String, MeasurementSide, String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "${metric.name} (${metric.unit})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ENTRY_SIDE_ORDER.forEach { side ->
            val key = MeasurementFieldKey(metric.id, side)
            val value = draftValues[key].orEmpty()
            val error = fieldErrors[key]
            val hint = summariesBySide[side]?.latest?.let { formatMeasurementValue(it.value) }
            OutlinedTextField(
                value = value,
                onValueChange = { onDraftChange(metric.id, side, it) },
                label = { Text(side.label) },
                placeholder = hint?.let { { Text(it) } },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(key.testTag()),
            )
        }
    }
}
