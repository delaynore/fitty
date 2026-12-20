package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyMeasurementsDomainTest {
    @Test
    fun builtInMetricsIncludeAllFifteenWithBodyWeightPinned() {
        val all = BuiltInBodyMetrics.ALL
        assertEquals(15, all.size)
        val bodyWeight = all.single { it.id == BuiltInBodyMetrics.BODY_WEIGHT_ID }
        assertEquals("Масса тела", bodyWeight.name)
        assertEquals("кг", bodyWeight.unit)
        assertTrue(bodyWeight.isPinned)
        assertFalse(bodyWeight.supportsSide)
        assertEquals(listOf(bodyWeight), all.filter { it.isPinned })

        val pairedIds = all.filter { it.supportsSide }.map { it.id }
        assertEquals(listOf("bicep", "forearm", "wrist", "thigh", "calf"), pairedIds)
    }

    @Test
    fun parseValueAcceptsDotAndCommaWithTenthsPrecisionAndNoArtificialLimits() {
        val weight = BuiltInBodyMetrics.byId("body_weight")!!
        val height = BuiltInBodyMetrics.byId("height")!!
        val fat = BuiltInBodyMetrics.byId("body_fat_percent")!!

        assertEquals(MeasurementParseResult.Valid(78.5), parseBodyMeasurementValue("78.5", weight))
        assertEquals(MeasurementParseResult.Valid(78.5), parseBodyMeasurementValue(" 78,5 ", weight))
        assertEquals(MeasurementParseResult.Valid(450.0), parseBodyMeasurementValue("450", weight))
        assertEquals(MeasurementParseResult.Valid(310.2), parseBodyMeasurementValue("310,2", height))
        assertEquals(MeasurementParseResult.Valid(0.0), parseBodyMeasurementValue("0", fat))
        assertEquals(MeasurementParseResult.Valid(100.0), parseBodyMeasurementValue("100.0", fat))
    }

    @Test
    fun parseValueRejectsInvalidStepAndBounds() {
        val weight = BuiltInBodyMetrics.byId("body_weight")!!
        val fat = BuiltInBodyMetrics.byId("body_fat_percent")!!

        assertTrue(parseBodyMeasurementValue("0", weight) is MeasurementParseResult.Invalid)
        assertTrue(parseBodyMeasurementValue("-5", weight) is MeasurementParseResult.Invalid)
        assertTrue(parseBodyMeasurementValue("70.15", weight) is MeasurementParseResult.Invalid)
        assertTrue(parseBodyMeasurementValue("abc", weight) is MeasurementParseResult.Invalid)
        assertTrue(parseBodyMeasurementValue("-0.1", fat) is MeasurementParseResult.Invalid)
        assertTrue(parseBodyMeasurementValue("100.1", fat) is MeasurementParseResult.Invalid)
        assertTrue(parseBodyMeasurementValue("12,34", fat) is MeasurementParseResult.Invalid)
    }

    @Test
    fun minuteNormalizationAndFutureCheckWorkAtMinutePrecision() {
        val minute = 1_700_000_040_000L // divisible by 60_000
        assertEquals(minute, normalizeToMinuteMillis(minute + 59_999L))
        assertFalse(isFutureMinute(minute, minute + 10_000L))
        assertFalse(isFutureMinute(minute - 60_000L, minute))
        assertTrue(isFutureMinute(minute + 60_000L, minute + 59_999L))
    }

    @Test
    fun deviationCheckTriggersOnlyStrictlyAboveTwentyPercentWithNonZeroBaseline() {
        val weight = BuiltInBodyMetrics.byId("body_weight")!!
        val fat = BuiltInBodyMetrics.byId("body_fat_percent")!!

        assertNull(checkBodyMeasurementDeviation(weight, 100.0, null))
        assertNull(checkBodyMeasurementDeviation(fat, 15.0, 0.0))
        assertNull(checkBodyMeasurementDeviation(weight, 120.0, 100.0))
        assertNull(checkBodyMeasurementDeviation(weight, 80.0, 100.0))

        val high = checkBodyMeasurementDeviation(weight, 120.1, 100.0)
        assertNotNull(high)
        assertEquals(20.1, high!!.percentChange, 0.01)

        val low = checkBodyMeasurementDeviation(weight, 79.9, 100.0)
        assertNotNull(low)
        assertEquals(-20.1, low!!.percentChange, 0.01)
    }

    @Test
    fun buildBodyMetricSummariesKeepsPairedSidesIndependent() {
        val bicep = BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BICEP_ID)!!
        val summaries = buildBodyMetricSummaries(
            metrics = listOf(bicep),
            measurements = listOf(
                TimedBodyMeasurement(BodyMeasurement(1, 1, bicep.id, MeasurementSide.UNSPECIFIED, 35.0), 1_000_000L),
                TimedBodyMeasurement(BodyMeasurement(2, 2, bicep.id, MeasurementSide.LEFT, 36.0), 2_000_000L),
                TimedBodyMeasurement(BodyMeasurement(3, 2, bicep.id, MeasurementSide.RIGHT, 37.0), 2_000_000L),
                TimedBodyMeasurement(BodyMeasurement(4, 3, bicep.id, MeasurementSide.LEFT, 36.5), 3_000_000L),
                TimedBodyMeasurement(BodyMeasurement(5, 3, bicep.id, MeasurementSide.RIGHT, 38.0), 3_000_000L),
            ),
        )

        assertEquals(3, summaries.size)
        val bySide = summaries.associateBy { it.side }

        assertEquals(35.0, bySide.getValue(MeasurementSide.UNSPECIFIED).latest!!.value, 0.0)
        assertNull(bySide.getValue(MeasurementSide.UNSPECIFIED).delta)

        assertEquals(36.5, bySide.getValue(MeasurementSide.LEFT).latest!!.value, 0.0)
        assertEquals(0.5, bySide.getValue(MeasurementSide.LEFT).delta!!, 0.001)

        assertEquals(38.0, bySide.getValue(MeasurementSide.RIGHT).latest!!.value, 0.0)
        assertEquals(1.0, bySide.getValue(MeasurementSide.RIGHT).delta!!, 0.001)
    }

    @Test
    fun deviationWarningCarriesMeasurementSide() {
        val bicep = BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BICEP_ID)!!
        val warning = checkBodyMeasurementDeviation(bicep, 43.0, 35.0, side = MeasurementSide.LEFT)
        assertNotNull(warning)
        assertEquals(MeasurementSide.LEFT, warning!!.side)
    }
}
