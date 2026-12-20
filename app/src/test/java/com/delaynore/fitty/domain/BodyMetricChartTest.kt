package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BodyMetricChartTest {
    private val zoneId = ZoneId.of("UTC")
    private val bodyWeight = BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BODY_WEIGHT_ID)!!
    private val bodyFat = BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BODY_FAT_PERCENT_ID)!!
    private val customUnitless = BodyMetric(
        id = "custom_score",
        name = "Оценка",
        unit = "",
        kind = BodyMetricKind.CUSTOM,
        supportsSide = false,
        isBuiltIn = false,
        isPinned = false,
        pinnedOrder = null,
        defaultOrder = 100,
    )

    private fun at(year: Int, month: Int, day: Int, hour: Int = 9, minute: Int = 0): Long =
        LocalDate.of(year, month, day)
            .atTime(hour, minute)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

    private fun entry(id: Long, timeMillis: Long, metricId: String, value: Double, side: MeasurementSide = MeasurementSide.UNSPECIFIED) =
        BodyMeasurementEntry(
            id = id,
            recordedAtMinuteMillis = timeMillis,
            measurements = listOf(
                BodyMeasurement(
                    id = id * 10,
                    entryId = id,
                    metricId = metricId,
                    side = side,
                    value = value,
                ),
            ),
        )

    @Test
    fun periodChange_emptyReturnsEmpty() {
        val result = computePeriodChange(bodyWeight, emptyList())
        assertEquals(BodyMetricPeriodChange.Empty, result)
    }

    @Test
    fun periodChange_singlePointReturnsSinglePoint() {
        val ts = at(2026, 6, 1)
        val result = computePeriodChange(
            bodyWeight,
            listOf(BodyMetricChartPoint(1L, 10L, ts, 80.0, MeasurementSide.UNSPECIFIED)),
        )
        assertEquals(BodyMetricPeriodChange.SinglePoint(ts), result)
    }

    @Test
    fun periodChange_equalValuesShowZeroWithUnitAndZeroPercent() {
        val result = computePeriodChange(
            bodyWeight,
            listOf(
                BodyMetricChartPoint(1L, 10L, at(2026, 6, 1), 80.0, MeasurementSide.UNSPECIFIED),
                BodyMetricChartPoint(2L, 20L, at(2026, 6, 10), 80.0, MeasurementSide.UNSPECIFIED),
            ),
        ) as BodyMetricPeriodChange.Comparison
        assertEquals("0 кг (0%)", result.formattedText)
        assertEquals(0.0, result.percentChange!!, 1e-9)
    }

    @Test
    fun periodChange_equalUnitlessValuesShowZeroWithoutExtraSpace() {
        val result = computePeriodChange(
            customUnitless,
            listOf(
                BodyMetricChartPoint(1L, 10L, at(2026, 6, 1), 5.0, MeasurementSide.UNSPECIFIED),
                BodyMetricChartPoint(2L, 20L, at(2026, 6, 10), 5.0, MeasurementSide.UNSPECIFIED),
            ),
        ) as BodyMetricPeriodChange.Comparison
        assertEquals("0 (0%)", result.formattedText)
    }

    @Test
    fun periodChange_nonPositiveBaselineOmitsPercent() {
        val result = computePeriodChange(
            customUnitless,
            listOf(
                BodyMetricChartPoint(1L, 10L, at(2026, 6, 1), -2.0, MeasurementSide.UNSPECIFIED),
                BodyMetricChartPoint(2L, 20L, at(2026, 6, 10), 3.0, MeasurementSide.UNSPECIFIED),
            ),
        ) as BodyMetricPeriodChange.Comparison
        assertNull(result.percentChange)
        assertEquals("+5", result.formattedText)

        val zeroStart = computePeriodChange(
            customUnitless,
            listOf(
                BodyMetricChartPoint(1L, 10L, at(2026, 6, 1), 0.0, MeasurementSide.UNSPECIFIED),
                BodyMetricChartPoint(2L, 20L, at(2026, 6, 10), 4.0, MeasurementSide.UNSPECIFIED),
            ),
        ) as BodyMetricPeriodChange.Comparison
        assertNull(zeroStart.percentChange)
        assertEquals("+4", zeroStart.formattedText)
    }

    @Test
    fun periodChange_bodyFatUsesPercentagePointsAndPercent() {
        val result = computePeriodChange(
            bodyFat,
            listOf(
                BodyMetricChartPoint(1L, 10L, at(2026, 6, 1), 20.0, MeasurementSide.UNSPECIFIED),
                BodyMetricChartPoint(2L, 20L, at(2026, 6, 10), 18.0, MeasurementSide.UNSPECIFIED),
            ),
        ) as BodyMetricPeriodChange.Comparison
        assertEquals("-2 п. п. (-10%)", result.formattedText)
    }

    @Test
    fun buildChartSeries_byDayTakesLatestMeasurementOfEachDay() {
        val now = at(2026, 6, 15, 20, 0)
        val entries = listOf(
            entry(1L, at(2026, 6, 10, 8, 0), bodyWeight.id, 80.5),
            entry(2L, at(2026, 6, 10, 19, 30), bodyWeight.id, 81.2),
            entry(3L, at(2026, 6, 12, 9, 0), bodyWeight.id, 80.2),
        )

        val byDay = buildChartSeries(
            metric = bodyWeight,
            entries = entries,
            period = ChartPeriodSelection(ChartPeriodType.DAYS_30),
            mode = ChartAggregationMode.BY_DAY,
            nowMillis = now,
            zoneId = zoneId,
        )
        assertEquals(2, byDay.points.size)
        assertEquals(81.2, byDay.points[0].value, 1e-9)
        assertEquals(80.2, byDay.points[1].value, 1e-9)
        assertEquals(-1.0, byDay.points[1].deltaFromPrevious!!, 1e-9)

        val all = buildChartSeries(
            metric = bodyWeight,
            entries = entries,
            period = ChartPeriodSelection(ChartPeriodType.DAYS_30),
            mode = ChartAggregationMode.ALL_MEASUREMENTS,
            nowMillis = now,
            zoneId = zoneId,
        )
        assertEquals(3, all.points.size)
        assertEquals(80.5, all.points[0].value, 1e-9)
        assertEquals(81.2, all.points[1].value, 1e-9)
        assertEquals(0.7, all.points[1].deltaFromPrevious!!, 1e-9)
    }

    @Test
    fun buildChartSeries_filtersByCustomRangeAndDetectsNegativeValues() {
        val now = at(2026, 6, 20)
        val entries = listOf(
            entry(1L, at(2026, 6, 1), customUnitless.id, -3.5),
            entry(2L, at(2026, 6, 10), customUnitless.id, 2.0),
            entry(3L, at(2026, 6, 18), customUnitless.id, 5.0),
        )
        val custom = ChartPeriodSelection(
            type = ChartPeriodType.CUSTOM,
            customStartMillis = at(2026, 6, 1),
            customEndMillis = at(2026, 6, 12),
        )
        val series = buildChartSeries(
            metric = customUnitless,
            entries = entries,
            period = custom,
            mode = ChartAggregationMode.ALL_MEASUREMENTS,
            nowMillis = now,
            zoneId = zoneId,
        )
        assertEquals(2, series.points.size)
        assertTrue(series.hasNegativeValues)
        assertEquals(-3.5, series.minValue!!, 1e-9)
        assertEquals(2.0, series.maxValue!!, 1e-9)
    }

    @Test
    fun expandToInclude_selectsSmallestCoveringPreset() {
        val now = at(2026, 6, 20)
        val current = ChartPeriodSelection(ChartPeriodType.DAYS_7)
        val twoWeeksAgo = at(2026, 6, 5)
        assertFalse(current.includes(twoWeeksAgo, now, zoneId))
        val expanded = current.expandToInclude(twoWeeksAgo, now, zoneId)
        assertEquals(ChartPeriodType.DAYS_30, expanded.type)
        assertTrue(expanded.includes(twoWeeksAgo, now, zoneId))

        val twoYearsAgo = at(2024, 1, 1)
        assertEquals(ChartPeriodType.ALL_TIME, current.expandToInclude(twoYearsAgo, now, zoneId).type)
    }

    @Test
    fun movingAverage_requiresAtLeastThreeDaysInWindow() {
        val now = at(2026, 6, 20)
        val entries = listOf(
            entry(1L, at(2026, 6, 15, 9, 0), bodyWeight.id, 80.0),
            entry(2L, at(2026, 6, 16, 9, 0), bodyWeight.id, 81.0),
            entry(3L, at(2026, 6, 18, 9, 0), bodyWeight.id, 82.0),
        )
        val ma = computeBodyWeightMovingAverage(
            metric = bodyWeight,
            entries = entries,
            period = ChartPeriodSelection(ChartPeriodType.DAYS_7),
            nowMillis = now,
            zoneId = zoneId,
        )
        // Day 15 (1 day) -> omitted; Day 16 (2 days) -> omitted; Day 18 (3 days) -> (80+81+82)/3 = 81.0
        assertEquals(1, ma.size)
        assertEquals(81.0, ma[0].value, 1e-9)
        assertEquals(3, ma[0].daysInWindow)
    }

    @Test
    fun movingAverage_usesLatestWeighInPerDayAndIncludesPrePeriodTail() {
        val now = at(2026, 6, 20)
        val entries = listOf(
            // Pre-period tail for DAYS_7 (start = 2026-06-13)
            entry(1L, at(2026, 6, 11, 8, 0), bodyWeight.id, 78.0),
            entry(2L, at(2026, 6, 11, 20, 0), bodyWeight.id, 79.0), // latest of June 11
            entry(3L, at(2026, 6, 12, 9, 0), bodyWeight.id, 80.0),
            // Inside DAYS_7
            entry(4L, at(2026, 6, 14, 9, 0), bodyWeight.id, 81.0),
            entry(5L, at(2026, 6, 14, 18, 0), bodyWeight.id, 84.0), // latest of June 14
        )
        val ma = computeBodyWeightMovingAverage(
            metric = bodyWeight,
            entries = entries,
            period = ChartPeriodSelection(ChartPeriodType.DAYS_7),
            nowMillis = now,
            zoneId = zoneId,
        )
        // Window for June 14 is June 8..14 -> contains June 11 (79), June 12 (80), June 14 (84) -> avg = 81.0
        assertEquals(1, ma.size)
        assertEquals(81.0, ma[0].value, 1e-9)
        assertEquals(3, ma[0].daysInWindow)
    }

    @Test
    fun movingAverage_nonBodyWeightReturnsEmpty() {
        val now = at(2026, 6, 20)
        val entries = listOf(
            entry(1L, at(2026, 6, 15), bodyFat.id, 18.0),
            entry(2L, at(2026, 6, 16), bodyFat.id, 17.5),
            entry(3L, at(2026, 6, 17), bodyFat.id, 17.0),
        )
        val ma = computeBodyWeightMovingAverage(
            metric = bodyFat,
            entries = entries,
            period = ChartPeriodSelection(ChartPeriodType.DAYS_7),
            nowMillis = now,
            zoneId = zoneId,
        )
        assertTrue(ma.isEmpty())
    }

    private val bicep = BodyMetric(
        id = "bicep",
        name = "Бицепс",
        unit = "см",
        kind = BodyMetricKind.CIRCUMFERENCE,
        supportsSide = true,
        isBuiltIn = true,
        isPinned = false,
        pinnedOrder = null,
        defaultOrder = 10,
    )

    @Test
    fun buildPairedChartSeries_buildsIndependentSeriesPerSide() {
        val now = at(2026, 6, 20)
        val entries = listOf(
            BodyMeasurementEntry(
                id = 1L,
                recordedAtMinuteMillis = at(2026, 6, 1),
                measurements = listOf(
                    BodyMeasurement(1L, 1L, bicep.id, MeasurementSide.UNSPECIFIED, 35.0),
                    BodyMeasurement(2L, 1L, bicep.id, MeasurementSide.LEFT, 36.0),
                    BodyMeasurement(3L, 1L, bicep.id, MeasurementSide.RIGHT, 37.0),
                ),
            ),
            BodyMeasurementEntry(
                id = 2L,
                recordedAtMinuteMillis = at(2026, 6, 10),
                measurements = listOf(
                    BodyMeasurement(4L, 2L, bicep.id, MeasurementSide.LEFT, 36.5),
                    BodyMeasurement(5L, 2L, bicep.id, MeasurementSide.RIGHT, 37.2),
                ),
            ),
        )
        val paired = buildPairedChartSeries(
            metric = bicep,
            entries = entries,
            period = ChartPeriodSelection(ChartPeriodType.DAYS_30),
            mode = ChartAggregationMode.BY_DAY,
            nowMillis = now,
            zoneId = zoneId,
        )
        assertEquals(setOf(MeasurementSide.LEFT, MeasurementSide.RIGHT), paired.keys)
        assertEquals(2, paired[MeasurementSide.LEFT]!!.points.size)
        assertEquals(2, paired[MeasurementSide.RIGHT]!!.points.size)
        assertEquals(36.0, paired[MeasurementSide.LEFT]!!.points[0].value, 1e-9)
        assertEquals(37.2, paired[MeasurementSide.RIGHT]!!.points[1].value, 1e-9)
    }

    @Test
    fun sameEntrySideComparison_computesDiffOnlyWhenBothSidesInSameEntry() {
        val entries = listOf(
            BodyMeasurementEntry(
                id = 1L,
                recordedAtMinuteMillis = at(2026, 6, 1),
                measurements = listOf(
                    BodyMeasurement(1L, 1L, bicep.id, MeasurementSide.LEFT, 36.5),
                    BodyMeasurement(2L, 1L, bicep.id, MeasurementSide.RIGHT, 36.0),
                ),
            ),
            BodyMeasurementEntry(
                id = 2L,
                recordedAtMinuteMillis = at(2026, 6, 2),
                measurements = listOf(
                    BodyMeasurement(3L, 2L, bicep.id, MeasurementSide.LEFT, 36.8),
                ),
            ),
            BodyMeasurementEntry(
                id = 3L,
                recordedAtMinuteMillis = at(2026, 6, 3),
                measurements = listOf(
                    BodyMeasurement(4L, 3L, bicep.id, MeasurementSide.RIGHT, 36.2),
                ),
            ),
        )

        val both = computeSameEntrySideComparison(bicep, entries, entryId = 1L)
        assertEquals(0.5, both!!.leftMinusRight, 1e-9)
        assertEquals(-0.5, both.rightMinusLeft, 1e-9)
        assertEquals("Л − П: +0,5 см", both.formattedText)

        assertNull(computeSameEntrySideComparison(bicep, entries, entryId = 2L))
        assertNull(computeSameEntrySideComparison(bicep, entries, entryId = 3L))
    }
}
