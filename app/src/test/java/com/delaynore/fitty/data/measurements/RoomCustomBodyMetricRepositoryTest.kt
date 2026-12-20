package com.delaynore.fitty.data.measurements

import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.FittyApplication
import com.delaynore.fitty.FittyDatabaseRule
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.CustomMetricSaveResult
import com.delaynore.fitty.domain.MeasurementSide
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomCustomBodyMetricRepositoryTest {
    @get:Rule
    val dbRule = FittyDatabaseRule()

    private val database by lazy {
        ApplicationProvider.getApplicationContext<FittyApplication>().database
    }

    @Test
    fun `create rejects duplicate names case-insensitively and trimmed`() = runTest {
        val repo = RoomBodyMeasurementsRepository(database)

        val builtInDup = repo.createCustomMetric("  масса тела ", "кг", false, 1000L)
        assertTrue(builtInDup is CustomMetricSaveResult.DuplicateName)

        val created = repo.createCustomMetric("  Пульс покоя  ", "уд/мин", false, 1000L)
        assertTrue(created is CustomMetricSaveResult.Success)
        val metric = (created as CustomMetricSaveResult.Success).metric
        assertEquals("Пульс покоя", metric.name)
        assertEquals("уд/мин", metric.unit)

        val customDup = repo.createCustomMetric("ПУЛЬС покоя", "", true, 2000L)
        assertTrue(customDup is CustomMetricSaveResult.DuplicateName)
    }

    @Test
    fun `edit allows all fields before first measurement and locks unit and side after`() = runTest {
        val repo = RoomBodyMeasurementsRepository(database)
        val created = (repo.createCustomMetric("Тест", "ед", false, 1000L) as CustomMetricSaveResult.Success).metric

        val editedBefore = repo.updateCustomMetric(created.id, "Тест 2", "балл", true)
        assertTrue(editedBefore is CustomMetricSaveResult.Success)
        val updatedBefore = (editedBefore as CustomMetricSaveResult.Success).metric
        assertEquals("Тест 2", updatedBefore.name)
        assertEquals("балл", updatedBefore.unit)
        assertTrue(updatedBefore.supportsSide)

        repo.saveEntry(
            recordedAtMinuteMillis = 120_000L,
            inputs = listOf(BodyMeasurementInput(created.id, MeasurementSide.UNSPECIFIED, 5.25)),
        )

        val editedAfter = repo.updateCustomMetric(created.id, "Тест 3", "см", false)
        assertTrue(editedAfter is CustomMetricSaveResult.Success)
        val updatedAfter = (editedAfter as CustomMetricSaveResult.Success).metric
        assertEquals("Тест 3", updatedAfter.name)
        assertEquals("балл", updatedAfter.unit)
        assertTrue(updatedAfter.supportsSide)
    }

    @Test
    fun `archive hides metric from active list and restore brings it back`() = runTest {
        val repo = RoomBodyMeasurementsRepository(database)
        val created = (repo.createCustomMetric("Индекс", "", false, 1000L) as CustomMetricSaveResult.Success).metric

        assertTrue(repo.metrics.first().any { it.id == created.id })
        assertTrue(repo.setMetricArchived(created.id, true))
        assertFalse(repo.metrics.first().any { it.id == created.id })
        assertTrue(repo.archivedMetrics.first().any { it.id == created.id })

        assertTrue(repo.setMetricArchived(created.id, false))
        assertTrue(repo.metrics.first().any { it.id == created.id })
        assertFalse(repo.archivedMetrics.first().any { it.id == created.id })
    }

    @Test
    fun `delete removes custom metric measurements and cleans up empty entries`() = runTest {
        val repo = RoomBodyMeasurementsRepository(database)
        val created = (repo.createCustomMetric("Удаляемый", "ед", false, 1000L) as CustomMetricSaveResult.Success).metric

        // Entry with only custom metric -> should be cleaned up on delete
        repo.saveEntry(
            recordedAtMinuteMillis = 60_000L,
            inputs = listOf(BodyMeasurementInput(created.id, MeasurementSide.UNSPECIFIED, 1.5)),
        )
        // Entry with both custom metric and built-in weight -> entry should remain with weight
        repo.saveEntry(
            recordedAtMinuteMillis = 120_000L,
            inputs = listOf(
                BodyMeasurementInput(created.id, MeasurementSide.UNSPECIFIED, -2.25),
                BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.0),
            ),
        )

        assertEquals(2, repo.countMeasurementsForMetric(created.id))
        val deletedCount = repo.deleteCustomMetric(created.id)
        assertEquals(2, deletedCount)
        assertEquals(0, repo.countMeasurementsForMetric(created.id))
        assertFalse(repo.metrics.first().any { it.id == created.id })
        assertTrue(database.bodyMeasurements().getEntryByMinute(60_000L) == null)
        assertTrue(database.bodyMeasurements().getEntryByMinute(120_000L) != null)
    }
}
