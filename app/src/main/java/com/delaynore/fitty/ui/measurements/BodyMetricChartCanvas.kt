package com.delaynore.fitty.ui.measurements

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.BodyMetricChartPoint
import com.delaynore.fitty.domain.BodyMetricChartSeries
import com.delaynore.fitty.domain.BodyMetricMovingAveragePoint
import com.delaynore.fitty.domain.MeasurementSide
import kotlin.math.hypot

internal fun sideLineColor(side: MeasurementSide, colorScheme: ColorScheme): Color = when (side) {
    MeasurementSide.UNSPECIFIED -> colorScheme.primary
    MeasurementSide.LEFT -> colorScheme.secondary
    MeasurementSide.RIGHT -> colorScheme.tertiary
}

@Composable
internal fun sideSeriesColor(side: MeasurementSide): Color =
    sideLineColor(side, MaterialTheme.colorScheme)

@Composable
internal fun BodyMetricChartCanvas(
    series: List<BodyMetricChartSeries>,
    selectedSide: MeasurementSide?,
    selectedIndex: Int?,
    onSelectPoint: (MeasurementSide, Int) -> Unit,
    modifier: Modifier = Modifier,
    movingAveragePoints: List<BodyMetricMovingAveragePoint> = emptyList(),
) {
    val colorScheme = MaterialTheme.colorScheme
    val movingAverageColor = colorScheme.tertiary
    val selectedColor = colorScheme.onSurface
    val gridColor = colorScheme.outlineVariant
    val zeroLineColor = colorScheme.onSurfaceVariant
    val surfaceColor = colorScheme.surface

    val allPoints = series.flatMap { it.points }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (allPoints.isEmpty()) {
            Text(
                text = "Нет замеров за этот период",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("chart-empty-state"),
            )
            return@Box
        }

        val minTime = allPoints.minOf { it.recordedAtMinuteMillis }
        val maxTime = allPoints.maxOf { it.recordedAtMinuteMillis }
        val hasNegativeValues = series.any { it.hasNegativeValues } || movingAveragePoints.any { it.value < 0.0 }
        val rawMin = minOf(
            allPoints.minOf { it.value },
            movingAveragePoints.minOfOrNull { it.value } ?: Double.POSITIVE_INFINITY,
        )
        val rawMax = maxOf(
            allPoints.maxOf { it.value },
            movingAveragePoints.maxOfOrNull { it.value } ?: Double.NEGATIVE_INFINITY,
        )
        val yMin = if (hasNegativeValues) minOf(rawMin, 0.0) else rawMin
        val yMax = if (hasNegativeValues) maxOf(rawMax, 0.0) else rawMax
        val span = (yMax - yMin).let { if (it < 1e-9) 1.0 else it }
        val pad = span * 0.12
        val displayMin = if (hasNegativeValues) minOf(yMin - pad, -pad) else yMin - pad
        val displayMax = yMax + pad
        val displaySpan = (displayMax - displayMin).coerceAtLeast(1e-9)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("body-metric-chart-canvas")
                .pointerInput(series, minTime, maxTime, displayMin, displaySpan) {
                    val horizontalPadding = 24.dp.toPx()
                    val verticalPadding = 20.dp.toPx()
                    val selectAt = { position: Offset ->
                        val hit = findNearestPoint(
                            series = series,
                            minTime = minTime,
                            maxTime = maxTime,
                            displayMin = displayMin,
                            displaySpan = displaySpan,
                            tap = position,
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            horizontalPadding = horizontalPadding,
                            verticalPadding = verticalPadding,
                        )
                        if (hit != null) {
                            onSelectPoint(hit.first, hit.second)
                        }
                    }
                    detectTapGestures { offset -> selectAt(offset) }
                }
                .pointerInput(series, minTime, maxTime, displayMin, displaySpan) {
                    val horizontalPadding = 24.dp.toPx()
                    val verticalPadding = 20.dp.toPx()
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val hit = findNearestPoint(
                            series = series,
                            minTime = minTime,
                            maxTime = maxTime,
                            displayMin = displayMin,
                            displaySpan = displaySpan,
                            tap = change.position,
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            horizontalPadding = horizontalPadding,
                            verticalPadding = verticalPadding,
                        )
                        if (hit != null) {
                            onSelectPoint(hit.first, hit.second)
                        }
                    }
                },
        ) {
            val horizontalPadding = 24.dp.toPx()
            val verticalPadding = 20.dp.toPx()
            val chartWidth = (size.width - horizontalPadding * 2f).coerceAtLeast(1f)
            val chartHeight = (size.height - verticalPadding * 2f).coerceAtLeast(1f)

            fun xFor(timestampMillis: Long): Float {
                if (maxTime == minTime) return horizontalPadding + chartWidth / 2f
                val fraction = (timestampMillis - minTime).toFloat() / (maxTime - minTime).toFloat()
                return horizontalPadding + fraction * chartWidth
            }

            fun yFor(value: Double): Float {
                val fraction = ((value - displayMin) / displaySpan).toFloat().coerceIn(0f, 1f)
                return verticalPadding + (1f - fraction) * chartHeight
            }

            // Horizontal reference lines
            drawLine(
                color = gridColor,
                start = Offset(horizontalPadding, verticalPadding),
                end = Offset(size.width - horizontalPadding, verticalPadding),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = gridColor,
                start = Offset(horizontalPadding, verticalPadding + chartHeight),
                end = Offset(size.width - horizontalPadding, verticalPadding + chartHeight),
                strokeWidth = 1.dp.toPx(),
            )

            // Highlighted zero line when negative values are present
            if (hasNegativeValues && displayMin <= 0.0 && displayMax >= 0.0) {
                val zeroY = yFor(0.0)
                drawLine(
                    color = zeroLineColor,
                    start = Offset(horizontalPadding, zeroY),
                    end = Offset(size.width - horizontalPadding, zeroY),
                    strokeWidth = 2.dp.toPx(),
                )
            }

            // Series lines
            series.forEach { currentSeries ->
                val color = sideLineColor(currentSeries.side, colorScheme)
                val points = currentSeries.points
                if (points.size >= 2) {
                    val path = Path().apply {
                        points.forEachIndexed { index, point ->
                            val offset = Offset(xFor(point.recordedAtMinuteMillis), yFor(point.value))
                            if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }

            // Optional 7-day moving average overlay on top of raw points
            if (movingAveragePoints.size == 1) {
                val point = movingAveragePoints.first()
                drawCircle(
                    color = movingAverageColor,
                    radius = 4.dp.toPx(),
                    center = Offset(xFor(point.recordedAtMinuteMillis), yFor(point.value)),
                )
            } else if (movingAveragePoints.size >= 2) {
                val maPath = Path().apply {
                    movingAveragePoints.forEachIndexed { index, point ->
                        val offset = Offset(xFor(point.recordedAtMinuteMillis), yFor(point.value))
                        if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
                    }
                }
                drawPath(
                    path = maPath,
                    color = movingAverageColor,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            // Vertical scrub indicator
            val activeSeries = selectedSide?.let { side -> series.firstOrNull { it.side == side } }
            val activePoint: BodyMetricChartPoint? = selectedIndex?.let { idx ->
                activeSeries?.points?.getOrNull(idx)
            }
            if (activePoint != null) {
                val activeX = xFor(activePoint.recordedAtMinuteMillis)
                drawLine(
                    color = selectedColor.copy(alpha = 0.35f),
                    start = Offset(activeX, verticalPadding),
                    end = Offset(activeX, verticalPadding + chartHeight),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }

            // Raw points
            series.forEach { currentSeries ->
                val color = sideLineColor(currentSeries.side, colorScheme)
                currentSeries.points.forEachIndexed { index, point ->
                    val center = Offset(xFor(point.recordedAtMinuteMillis), yFor(point.value))
                    val isSelected = currentSeries.side == selectedSide && index == selectedIndex
                    if (isSelected) {
                        drawCircle(
                            color = selectedColor,
                            radius = 7.dp.toPx(),
                            center = center,
                        )
                        drawCircle(
                            color = surfaceColor,
                            radius = 4.dp.toPx(),
                            center = center,
                        )
                    } else {
                        drawCircle(
                            color = color,
                            radius = 4.dp.toPx(),
                            center = center,
                        )
                    }
                }
            }
        }
    }
}

private fun findNearestPoint(
    series: List<BodyMetricChartSeries>,
    minTime: Long,
    maxTime: Long,
    displayMin: Double,
    displaySpan: Double,
    tap: Offset,
    width: Float,
    height: Float,
    horizontalPadding: Float,
    verticalPadding: Float,
): Pair<MeasurementSide, Int>? {
    val chartWidth = (width - horizontalPadding * 2f).coerceAtLeast(1f)
    val chartHeight = (height - verticalPadding * 2f).coerceAtLeast(1f)
    var best: Pair<MeasurementSide, Int>? = null
    var bestDistance = Float.MAX_VALUE
    series.forEach { currentSeries ->
        currentSeries.points.forEachIndexed { index, point ->
            val px = if (maxTime == minTime) {
                horizontalPadding + chartWidth / 2f
            } else {
                val fraction = (point.recordedAtMinuteMillis - minTime).toFloat() / (maxTime - minTime).toFloat()
                horizontalPadding + fraction * chartWidth
            }
            val pyFraction = ((point.value - displayMin) / displaySpan).toFloat().coerceIn(0f, 1f)
            val py = verticalPadding + (1f - pyFraction) * chartHeight
            val dist = hypot(px - tap.x, py - tap.y)
            if (dist < bestDistance) {
                bestDistance = dist
                best = currentSeries.side to index
            }
        }
    }
    return best
}
