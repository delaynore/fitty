package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomBodyMetricDomainTest {
    private val customMetric = BodyMetric(
        id = "custom_1",
        name = "Разница давления",
        unit = "мм",
        kind = BodyMetricKind.CUSTOM,
        supportsSide = false,
        isBuiltIn = false,
        isPinned = false,
        pinnedOrder = null,
        defaultOrder = 15,
    )

    @Test
    fun `custom metric accepts hundredths zero and negative values`() {
        assertEquals(MeasurementParseResult.Valid(0.0), parseBodyMeasurementValue("0", customMetric))
        assertEquals(MeasurementParseResult.Valid(-12.34), parseBodyMeasurementValue("-12,34", customMetric))
        assertEquals(MeasurementParseResult.Valid(5.5), parseBodyMeasurementValue("5.5", customMetric))
        assertEquals(MeasurementParseResult.Valid(42.01), parseBodyMeasurementValue(" 42.01 ", customMetric))
    }

    @Test
    fun `custom metric rejects more than two decimal places`() {
        val result = parseBodyMeasurementValue("1.234", customMetric)
        assertTrue(result is MeasurementParseResult.Invalid)
        assertEquals("Введите число с точностью до 0,01", (result as MeasurementParseResult.Invalid).message)
    }

    @Test
    fun `custom metric never triggers deviation warning`() {
        val warning = checkBodyMeasurementDeviation(
            metric = customMetric,
            newValue = 100.0,
            previousValue = 10.0,
        )
        assertNull(warning)
    }

    @Test
    fun `validateCustomMetricName rejects empty and case-insensitive duplicates`() {
        val existing = BuiltInBodyMetrics.ALL + customMetric

        val empty = validateCustomMetricName("   ", existing)
        assertTrue(empty is CustomMetricSaveResult.InvalidName)

        val builtInDup = validateCustomMetricName("  масса ТЕЛА ", existing)
        assertTrue(builtInDup is CustomMetricSaveResult.DuplicateName)

        val customDup = validateCustomMetricName("разница давления", existing)
        assertTrue(customDup is CustomMetricSaveResult.DuplicateName)

        val selfEdit = validateCustomMetricName("Разница давления", existing, excludeMetricId = customMetric.id)
        assertNull(selfEdit)

        val unique = validateCustomMetricName("Пульс покоя", existing)
        assertNull(unique)
    }
}
