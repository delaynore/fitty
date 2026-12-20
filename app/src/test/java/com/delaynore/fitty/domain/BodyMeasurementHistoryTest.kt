package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class BodyMeasurementHistoryTest {
    private val zone = ZoneId.of("UTC")

    private fun minuteMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun entry(
        id: Long,
        minuteMillis: Long,
        vararg pairs: Pair<String, Double>,
    ) = BodyMeasurementEntry(
        id = id,
        recordedAtMinuteMillis = minuteMillis,
        measurements = pairs.mapIndexed { idx, (metricId, value) ->
            BodyMeasurement(
                id = id * 100 + idx,
                entryId = id,
                metricId = metricId,
                side = MeasurementSide.UNSPECIFIED,
                value = value,
            )
        },
    )

    @Test
    fun groupsEntriesByMonthNewestToOldestAndKeepsSameDayEntriesOrdered() {
        val e1 = entry(1, minuteMillis(2026, 10, 5, 8, 15), BuiltInBodyMetrics.BODY_WEIGHT_ID to 80.0)
        val e2 = entry(2, minuteMillis(2026, 12, 10, 7, 30), BuiltInBodyMetrics.BODY_WEIGHT_ID to 79.0)
        val e3 = entry(3, minuteMillis(2026, 12, 10, 21, 45), BuiltInBodyMetrics.BODY_WEIGHT_ID to 79.8)
        val e4 = entry(4, minuteMillis(2026, 11, 20, 9, 0), BuiltInBodyMetrics.WAIST_ID to 84.0)

        val groups = filterAndGroupMeasurementEntries(
            entries = listOf(e1, e2, e3, e4),
            period = MeasurementHistoryPeriod.ALL,
            metricId = null,
            nowMillis = minuteMillis(2026, 12, 20, 12, 0),
            zoneId = zone,
        )

        assertEquals(
            listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 10)),
            groups.map { it.yearMonth },
        )
        assertEquals(listOf(3L, 2L), groups[0].entries.map { it.id })
        assertEquals(listOf(4L), groups[1].entries.map { it.id })
        assertEquals(listOf(1L), groups[2].entries.map { it.id })
    }

    @Test
    fun filtersByPeriodAndMetricIdAndResetRestoresAll() {
        val now = minuteMillis(2026, 12, 20, 12, 0)
        val old = entry(1, minuteMillis(2026, 10, 1, 8, 0), BuiltInBodyMetrics.BODY_WEIGHT_ID to 81.0)
        val recentWeight = entry(2, minuteMillis(2026, 12, 18, 8, 0), BuiltInBodyMetrics.BODY_WEIGHT_ID to 79.5)
        val recentWaist = entry(3, minuteMillis(2026, 12, 19, 8, 0), BuiltInBodyMetrics.WAIST_ID to 83.0)

        val all = listOf(old, recentWeight, recentWaist)

        val filteredByPeriod = filterAndGroupMeasurementEntries(
            entries = all,
            period = MeasurementHistoryPeriod.DAYS_7,
            metricId = null,
            nowMillis = now,
            zoneId = zone,
        )
        assertEquals(listOf(3L, 2L), filteredByPeriod.flatMap { it.entries }.map { it.id })

        val filteredByBoth = filterAndGroupMeasurementEntries(
            entries = all,
            period = MeasurementHistoryPeriod.DAYS_7,
            metricId = BuiltInBodyMetrics.WAIST_ID,
            nowMillis = now,
            zoneId = zone,
        )
        assertEquals(listOf(3L), filteredByBoth.flatMap { it.entries }.map { it.id })

        val empty = filterAndGroupMeasurementEntries(
            entries = all,
            period = MeasurementHistoryPeriod.DAYS_7,
            metricId = BuiltInBodyMetrics.CHEST_ID,
            nowMillis = now,
            zoneId = zone,
        )
        assertTrue(empty.isEmpty())

        val reset = filterAndGroupMeasurementEntries(
            entries = all,
            period = MeasurementHistoryPeriod.ALL,
            metricId = null,
            nowMillis = now,
            zoneId = zone,
        )
        assertEquals(3, reset.flatMap { it.entries }.size)
    }
}
