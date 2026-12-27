package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.domain.AnalyticsBodyMeasurementItem
import com.delaynore.fitty.domain.BodyMeasurementDirection
import com.delaynore.fitty.domain.BodyMetric
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.PAIRED_SIDES
import com.delaynore.fitty.domain.formatBodyMetricUnitSuffix
import com.delaynore.fitty.ui.DraftTextField
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.consumeSheetVerticalNestedScroll
import com.delaynore.fitty.ui.measurements.MeasurementDateTimePicker
import com.delaynore.fitty.ui.measurements.MeasurementFieldKey
import com.delaynore.fitty.ui.measurements.formatMeasurementValue
import com.delaynore.fitty.ui.theme.FittyTheme
import java.util.Locale

internal data class AnalyticsQuickMeasurementState(
    val metrics: List<BodyMetric>,
    val previousByKey: Map<MeasurementFieldKey, Double> = emptyMap(),
    val useCurrentTimeOnSave: Boolean = true,
    val entryMinuteMillis: Long,
    val draftValues: Map<MeasurementFieldKey, String> = emptyMap(),
    val fieldErrors: Map<MeasurementFieldKey, String> = emptyMap(),
    val timeError: String? = null,
    val isSaving: Boolean = false,
    val warnings: List<String> = emptyList(),
    val hasConflicts: Boolean = false,
    val saveError: String? = null,
)

@Composable
internal fun AnalyticsBodyMeasurementsSection(
    items: List<AnalyticsBodyMeasurementItem>,
    onOpenChart: (String) -> Unit,
    onOpenQuickEntry: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics-body-measurements-section"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Замеры тела",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(
                    onClick = onOpenQuickEntry,
                    modifier = Modifier.testTag("analytics-body-measurements-add"),
                ) {
                    Text("+ Замер")
                }
            }

            if (items.isEmpty()) {
                Text(
                    text = "Нет отслеживаемых показателей",
                    style = MaterialTheme.typography.bodySmall,
                    color = FittyTheme.colors.textDim,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            } else {
                items.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(color = FittyTheme.colors.surfaceHairline)
                    }
                    AnalyticsBodyMeasurementRow(
                        item = item,
                        onClick = { onOpenChart(item.metric.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalyticsBodyMeasurementRow(
    item: AnalyticsBodyMeasurementItem,
    onClick: () -> Unit,
) {
    val rowTag = if (item.side == MeasurementSide.UNSPECIFIED) {
        "analytics-body-metric-${item.metric.id}"
    } else {
        "analytics-body-metric-${item.metric.id}-${item.side.name.lowercase(Locale.ROOT)}"
    }
    val sparklineTag = if (item.side == MeasurementSide.UNSPECIFIED) {
        "analytics-body-sparkline-${item.metric.id}"
    } else {
        "analytics-body-sparkline-${item.metric.id}-${item.side.name.lowercase(Locale.ROOT)}"
    }
    val directionSymbol = when (item.direction) {
        BodyMeasurementDirection.UP -> "↑"
        BodyMeasurementDirection.DOWN -> "↓"
        BodyMeasurementDirection.FLAT, BodyMeasurementDirection.NONE -> null
    }
    val sparklineColor = when (item.direction) {
        BodyMeasurementDirection.UP -> MaterialTheme.colorScheme.primary
        BodyMeasurementDirection.DOWN -> FittyTheme.colors.loadEase
        BodyMeasurementDirection.FLAT, BodyMeasurementDirection.NONE -> FittyTheme.colors.textDim
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = item.metric.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.side != MeasurementSide.UNSPECIFIED) {
                Text(
                    text = item.side.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = FittyTheme.colors.textDim,
                    maxLines = 1,
                )
            }
        }

        if (item.sparklineValues.size >= 2) {
            BodyMeasurementSparkline(
                values = item.sparklineValues,
                lineColor = sparklineColor,
                modifier = Modifier
                    .width(64.dp)
                    .height(24.dp)
                    .testTag(sparklineTag),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val latest = item.latestValue
            if (latest != null) {
                FittyMetricText(
                    value = formatMeasurementValue(latest, item.metric.kind),
                    unit = item.metric.unit.takeIf { it.isNotBlank() },
                    valueStyle = FittyTheme.typography.metric.copy(fontSize = 18.sp, lineHeight = 20.sp),
                    unitStyle = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                Text(
                    text = "—",
                    style = FittyTheme.typography.metric.copy(fontSize = 18.sp, lineHeight = 20.sp),
                    color = FittyTheme.colors.textDim,
                )
            }
            if (directionSymbol != null) {
                Text(
                    text = directionSymbol,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = sparklineColor,
                )
            }
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.textDim) {
                FittyGlyph(FittyIcon.ChevronRight, size = 16.dp)
            }
        }
    }
}

@Composable
private fun BodyMeasurementSparkline(
    values: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minVal = values.min()
        val maxVal = values.max()
        val range = (maxVal - minVal).takeIf { it > 1e-9 } ?: 1.0
        val padY = 3.dp.toPx()
        val usableHeight = (size.height - padY * 2f).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        val path = Path()
        values.forEachIndexed { index, value ->
            val x = index * stepX
            val normalizedY = if (maxVal - minVal <= 1e-9) {
                0.5f
            } else {
                ((value - minVal) / range).toFloat()
            }
            val y = size.height - padY - normalizedY * usableHeight
            if (index == 0) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
        }

        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
        val lastNormalized = if (maxVal - minVal <= 1e-9) {
            0.5f
        } else {
            ((values.last() - minVal) / range).toFloat()
        }
        val lastPoint = Offset(
            x = size.width,
            y = size.height - padY - lastNormalized * usableHeight,
        )
        drawCircle(
            color = lineColor,
            radius = 2.5.dp.toPx(),
            center = lastPoint,
        )
    }
}

@Composable
internal fun AnalyticsQuickMeasurementSheet(
    state: AnalyticsQuickMeasurementState,
    onDismiss: () -> Unit,
    onCurrentTimeMillis: () -> Long,
    onDraftChange: (String, MeasurementSide, String) -> Unit,
    onUseCurrentTimeChange: (Boolean) -> Unit,
    onMinuteChange: (Long) -> Unit,
    onSubmit: () -> Unit,
) {
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("analytics-quick-measurement-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Быстрый замер",
                style = MaterialTheme.typography.headlineSmall,
            )

            MeasurementDateTimePicker(
                minuteMillis = state.entryMinuteMillis,
                onMinuteChange = onMinuteChange,
                onNowMillis = onCurrentTimeMillis,
                error = state.timeError,
                testTagPrefix = "analytics-quick-datetime",
                useCurrentTimeOnSave = state.useCurrentTimeOnSave,
                onUseCurrentTimeOnSaveChange = onUseCurrentTimeChange,
            )

            HorizontalDivider(color = FittyTheme.colors.surfaceHairline)

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .consumeSheetVerticalNestedScroll()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.metrics.forEach { metric ->
                    if (metric.supportsSide) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${metric.name}${formatBodyMetricUnitSuffix(metric)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PAIRED_SIDES.forEach { side ->
                                    val key = MeasurementFieldKey(metric.id, side)
                                    val previous = state.previousByKey[key]
                                    val hint = previous?.let {
                                        "Пред.: ${formatMeasurementValue(it, metric.kind)}"
                                    }
                                    DraftTextField(
                                        value = state.draftValues[key].orEmpty(),
                                        onValueChange = { onDraftChange(metric.id, side, it) },
                                        label = { Text(side.label) },
                                        placeholder = hint?.let { text -> { Text(text) } },
                                        isError = state.fieldErrors[key] != null,
                                        supportingText = state.fieldErrors[key]?.let { error -> { Text(error) } },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag(key.testTag()),
                                    )
                                }
                            }
                        }
                    } else {
                        val key = MeasurementFieldKey(metric.id, MeasurementSide.UNSPECIFIED)
                        val previous = state.previousByKey[key]
                        val hint = previous?.let {
                            "Пред.: ${formatMeasurementValue(it, metric.kind)}"
                        }
                        DraftTextField(
                            value = state.draftValues[key].orEmpty(),
                            onValueChange = { onDraftChange(metric.id, MeasurementSide.UNSPECIFIED, it) },
                            label = { Text("${metric.name}${formatBodyMetricUnitSuffix(metric)}") },
                            placeholder = hint?.let { text -> { Text(text) } },
                            isError = state.fieldErrors[key] != null,
                            supportingText = state.fieldErrors[key]?.let { error -> { Text(error) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag(key.testTag()),
                        )
                    }
                }
            }

            state.warnings.forEach { Text(it) }
            if (state.hasConflicts) Text("Заменить существующие значения за эту минуту?")
            state.saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = onSubmit,
                enabled = !state.isSaving && state.timeError == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analytics-quick-measurement-save"),
            ) {
                Text(if (state.hasConflicts || state.warnings.isNotEmpty()) "Подтвердить" else "Сохранить")
            }
        }
    }
}
