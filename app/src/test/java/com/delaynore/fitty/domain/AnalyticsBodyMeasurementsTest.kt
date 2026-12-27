package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnalyticsBodyMeasurementsTest {

    @Test
    fun previousValuesIgnoreSameMinuteAndFutureMeasurementsAndKeepSidesSeparate() {
        fun entry(id: Long, side: MeasurementSide, value: Double) = BodyMeasurementEntry(
            id, id * 60_000L, listOf(BodyMeasurement(id, id, "arm", side, value)),
        )
        val entries = listOf(
            entry(3, MeasurementSide.LEFT, 33.0),
            entry(1, MeasurementSide.LEFT, 31.0),
            entry(5, MeasurementSide.RIGHT, 35.0),
            entry(4, MeasurementSide.LEFT, 34.0),
            entry(2, MeasurementSide.RIGHT, 32.0),
        )
        val previous = previousMeasurementsBefore(entries, beforeMinute = 240_000L)
        assertEquals(
            mapOf(MeasurementSide.LEFT to 33.0, MeasurementSide.RIGHT to 32.0),
            previous.associate { it.side to it.value },
        )
    }

    @Test
    fun ordersPinnedFirstThenRecordedUnpinnedAndComputesSparklineAndDirection() {
        val weight = BuiltInBodyMetrics.ALL.first { it.id == BuiltInBodyMetrics.BODY_WEIGHT_ID }
            .copy(isPinned = true, pinnedOrder = 1)
        val waist = BuiltInBodyMetrics.ALL.first { it.id == BuiltInBodyMetrics.WAIST_ID }
            .copy(isPinned = true, pinnedOrder = 0)
        val chest = BuiltInBodyMetrics.ALL.first { it.id == BuiltInBodyMetrics.CHEST_ID }
            .copy(isPinned = false, pinnedOrder = null)
        val neck = BuiltInBodyMetrics.ALL.first { it.id == BuiltInBodyMetrics.NECK_ID }
            .copy(isPinned = false, pinnedOrder = null)

        val entries = listOf(
            BodyMeasurementEntry(
                id = 1L,
                recordedAtMinuteMillis = 1_000L * 60,
                measurements = listOf(
                    BodyMeasurement(1L, 1L, weight.id, MeasurementSide.UNSPECIFIED, 80.0),
                    BodyMeasurement(2L, 1L, chest.id, MeasurementSide.UNSPECIFIED, 100.0),
                ),
            ),
            BodyMeasurementEntry(
                id = 2L,
                recordedAtMinuteMillis = 2_000L * 60,
                measurements = listOf(
                    BodyMeasurement(3L, 2L, weight.id, MeasurementSide.UNSPECIFIED, 79.2),
                    BodyMeasurement(4L, 2L, chest.id, MeasurementSide.UNSPECIFIED, 101.5),
                ),
            ),
            BodyMeasurementEntry(
                id = 3L,
                recordedAtMinuteMillis = 3_000L * 60,
                measurements = listOf(
                    BodyMeasurement(5L, 3L, weight.id, MeasurementSide.UNSPECIFIED, 78.8),
                ),
            ),
        )

        val items = buildAnalyticsBodyMeasurementItems(
            metrics = listOf(neck, chest, weight, waist),
            entries = entries,
        )

        // Pinned in pinnedOrder: waist (0, even with no entries), weight (1), then recorded unpinned: chest.
        // Neck has no entries and is not pinned -> excluded.
        assertEquals(listOf(waist.id, weight.id, chest.id), items.map { it.metric.id })

        val waistItem = items[0]
        assertNull(waistItem.latestValue)
        assertEquals(BodyMeasurementDirection.NONE, waistItem.direction)
        assertEquals(emptyList<Double>(), waistItem.sparklineValues)

        val weightItem = items[1]
        assertEquals(78.8, weightItem.latestValue!!, 1e-6)
        assertEquals(BodyMeasurementDirection.DOWN, weightItem.direction)
        assertEquals(listOf(80.0, 79.2, 78.8), weightItem.sparklineValues)

        val chestItem = items[2]
        assertEquals(101.5, chestItem.latestValue!!, 1e-6)
        assertEquals(BodyMeasurementDirection.UP, chestItem.direction)
        assertEquals(listOf(100.0, 101.5), chestItem.sparklineValues)
    }

    @Test
    fun pairedMetricKeepsLeftAndRightSidesSeparateWithIndependentDirections() {
        val bicep = BuiltInBodyMetrics.ALL.first { it.id == BuiltInBodyMetrics.BICEP_ID }
            .copy(isPinned = true, pinnedOrder = 0)

        val entries = listOf(
            BodyMeasurementEntry(
                id = 1L,
                recordedAtMinuteMillis = 1_000L * 60,
                measurements = listOf(
                    BodyMeasurement(1L, 1L, bicep.id, MeasurementSide.LEFT, 38.0),
                    BodyMeasurement(2L, 1L, bicep.id, MeasurementSide.RIGHT, 39.0),
                ),
            ),
            BodyMeasurementEntry(
                id = 2L,
                recordedAtMinuteMillis = 2_000L * 60,
                measurements = listOf(
                    BodyMeasurement(3L, 2L, bicep.id, MeasurementSide.LEFT, 38.5),
                    BodyMeasurement(4L, 2L, bicep.id, MeasurementSide.RIGHT, 38.7),
                ),
            ),
        )

        val items = buildAnalyticsBodyMeasurementItems(
            metrics = listOf(bicep),
            entries = entries,
        )

        assertEquals(2, items.size)
        assertEquals(MeasurementSide.LEFT, items[0].side)
        assertEquals(38.5, items[0].latestValue!!, 1e-6)
        assertEquals(BodyMeasurementDirection.UP, items[0].direction)
        assertEquals(listOf(38.0, 38.5), items[0].sparklineValues)

        assertEquals(MeasurementSide.RIGHT, items[1].side)
        assertEquals(38.7, items[1].latestValue!!, 1e-6)
        assertEquals(BodyMeasurementDirection.DOWN, items[1].direction)
        assertEquals(listOf(39.0, 38.7), items[1].sparklineValues)
    }
}
