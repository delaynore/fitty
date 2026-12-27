package com.delaynore.fitty.ui.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.TonnageComparison
import com.delaynore.fitty.domain.TonnageDisplayMode
import com.delaynore.fitty.ui.TonnageCard

private val modeLabels = mapOf(
    TonnageDisplayMode.EXTERNAL to "Внешний",
    TonnageDisplayMode.ESTIMATED to "Расчётный",
    TonnageDisplayMode.BOTH to "Оба",
)

@Composable
internal fun DynamicsTonnageChart(
    points: List<TonnageComparison?>,
    selectedIndex: Int,
    mode: TonnageDisplayMode,
    onSelectMode: (TonnageDisplayMode) -> Unit,
    onSelectIndex: (Int) -> Unit,
    onShiftWindow: (Long) -> Unit,
    axisStart: String?,
    axisEnd: String?,
    canvasTag: String,
    averageExternal: Double? = null,
) {
    val latestOnSelect by rememberUpdatedState(onSelectIndex)
    val latestOnShift by rememberUpdatedState(onShiftWindow)
    val external = points.map { it?.current?.externalKg }
    val estimated = points.map { it?.current?.estimated }
    val showExternal = mode != TonnageDisplayMode.ESTIMATED
    val showEstimated = mode != TonnageDisplayMode.EXTERNAL
    val maxValue = maxOf(
        1.0,
        if (showExternal) external.filterNotNull().maxOrNull() ?: 0.0 else 0.0,
        if (showExternal) averageExternal ?: 0.0 else 0.0,
        if (showEstimated) estimated.mapNotNull { it?.tonnageKg }.maxOrNull() ?: 0.0 else 0.0,
    )
    val externalColor = MaterialTheme.colorScheme.primary
    val estimatedColor = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface

    Surface(shape = MaterialTheme.shapes.large, color = surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Тоннаж", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Линия",
                    modifier = Modifier.testTag("dynamics-chart-type-label"),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                modeLabels.forEach { (option, label) ->
                    FilterChip(
                        selected = mode == option,
                        onClick = { onSelectMode(option) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("dynamics-tonnage-${option.name.lowercase()}"),
                    )
                }
            }
            Text(
                "Внешний тоннаж",
                modifier = if (showExternal) {
                    Modifier.testTag("dynamics-tonnage-external-series")
                } else {
                    Modifier.alpha(0f).clearAndSetSemantics {}
                },
                color = externalColor,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                "Расчётный тоннаж · полая точка — неполный расчёт",
                modifier = if (showEstimated) {
                    Modifier.testTag("dynamics-tonnage-estimated-series")
                } else {
                    Modifier.alpha(0f).clearAndSetSemantics {}
                },
                color = estimatedColor,
                style = MaterialTheme.typography.labelMedium,
            )
            if (points.isEmpty()) {
                Text("Нет тренировок за выбранный период")
                return@Column
            }
            Canvas(
                modifier = Modifier.fillMaxWidth().height(152.dp).testTag(canvasTag)
                    .pointerInput(points.size) {
                        detectTapGestures {
                            val index = (it.x / size.width * points.size).toInt().coerceIn(points.indices)
                            latestOnSelect(index)
                        }
                    }
                    .pointerInput(Unit) {
                        var drag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onHorizontalDrag = { _, amount -> drag += amount },
                            onDragEnd = {
                                if (drag > 48.dp.toPx()) latestOnShift(-1)
                                if (drag < -48.dp.toPx()) latestOnShift(1)
                            },
                        )
                    },
            ) {
                val slot = size.width / points.size
                val padding = 12.dp.toPx()
                val height = size.height - 2 * padding
                fun x(index: Int) = slot * (index + 0.5f)
                fun y(value: Double) = padding + (height * (1 - value / maxValue)).toFloat()
                fun point(index: Int, value: Double) = Offset(x(index), y(value))

                drawLine(grid, Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1.dp.toPx())
                if (selectedIndex in points.indices) {
                    drawLine(grid, Offset(x(selectedIndex), padding), Offset(x(selectedIndex), y(0.0)), 1.dp.toPx())
                }
                if (showExternal && averageExternal != null) {
                    drawLine(
                        externalColor.copy(alpha = 0.6f),
                        Offset(0f, y(averageExternal)),
                        Offset(size.width, y(averageExternal)),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                    )
                }
                if (showExternal) {
                    drawTonnageSeries(external, externalColor, surface, selectedIndex, ::point)
                }
                if (showEstimated) {
                    val values = estimated.map { it?.tonnageKg }
                    drawTonnageSeries(values, estimatedColor, surface, selectedIndex, ::point, dashed = showExternal) { index ->
                        estimated[index]?.isComplete == false
                    }
                    estimated.forEachIndexed { index, estimate ->
                        if (estimate?.isComplete == false && estimate.tonnageKg == null) {
                            drawCircle(estimatedColor, 3.5.dp.toPx(), point(index, 0.0), style = Stroke(1.5.dp.toPx()))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(axisStart.orEmpty(), style = MaterialTheme.typography.labelSmall)
                Text(axisEnd.orEmpty(), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun DrawScope.drawTonnageSeries(
    values: List<Double?>,
    color: Color,
    surface: Color,
    selectedIndex: Int,
    point: (Int, Double) -> Offset,
    dashed: Boolean = false,
    hollow: (Int) -> Boolean = { false },
) {
    values.zipWithNext().forEachIndexed { index, (current, next) ->
        if (current != null && next != null) {
            drawLine(
                color = color,
                start = point(index, current),
                end = point(index + 1, next),
                strokeWidth = 2.dp.toPx(),
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())) else null,
            )
        }
    }
    values.forEachIndexed { index, value ->
        if (value != null) {
            val center = point(index, value)
            val radius = if (index == selectedIndex) 5.dp.toPx() else 3.5.dp.toPx()
            if (hollow(index)) {
                drawCircle(surface, radius, center)
                drawCircle(color, radius, center, style = Stroke(1.5.dp.toPx()))
            } else {
                drawCircle(color, radius, center)
            }
        }
    }
}

@Composable
internal fun DynamicsTonnageDetails(comparison: TonnageComparison, mode: TonnageDisplayMode) {
    TonnageCard(comparison, mode, showEqualEstimates = true)
    val previous = comparison.previous ?: return
    if (previous.estimated.totalApplicableSets == 0) return
    Text("Период сравнения", style = MaterialTheme.typography.labelMedium)
    TonnageCard(
        comparison = TonnageComparison(previous, null),
        mode = mode,
        showEqualEstimates = true,
    )
}
