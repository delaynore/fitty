package com.delaynore.fitty.data.measurements

import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.FittyApplication
import com.delaynore.fitty.FittyDatabaseRule
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.SaveEntryResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomBodyMeasurementsRepositoryTest {
    @get:Rule
    val dbRule = FittyDatabaseRule()

    private val repository by lazy {
        RoomBodyMeasurementsRepository(ApplicationProvider.getApplicationContext<FittyApplication>().database)
    }

    @Test
    fun seedsFifteenBuiltInMetricsWithBodyWeightPinnedFirst() = runBlocking {
        val metrics = repository.metrics.first()
        assertEquals(15, metrics.size)
        assertEquals(BuiltInBodyMetrics.BODY_WEIGHT_ID, metrics.first().id)
        assertTrue(metrics.first().isPinned)
    }

    @Test
    fun sameMinuteMergesDifferentMetricsAndConflictsOnSameMetric() = runBlocking {
        val minute = 1_700_000_040_000L

        val first = repository.saveEntry(
            recordedAtMinuteMillis = minute + 12_345L,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.5)),
        )
        assertTrue(first is SaveEntryResult.Saved)
        val entryId = (first as SaveEntryResult.Saved).entryId

        val merged = repository.saveEntry(
            recordedAtMinuteMillis = minute + 55_000L,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.WAIST_ID, value = 84.0)),
        )
        assertTrue(merged is SaveEntryResult.Saved)
        assertEquals(entryId, (merged as SaveEntryResult.Saved).entryId)

        val conflict = repository.saveEntry(
            recordedAtMinuteMillis = minute,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 81.0)),
            replaceExisting = false,
        )
        assertTrue(conflict is SaveEntryResult.Conflict)

        val replaced = repository.saveEntry(
            recordedAtMinuteMillis = minute,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 81.0)),
            replaceExisting = true,
        )
        assertTrue(replaced is SaveEntryResult.Saved)
        assertEquals(81.0, repository.getLatestBodyWeightAtOrBefore(minute)!!.value, 0.0)
    }

    @Test
    fun getLatestBodyWeightAtOrBeforeReturnsMostRecentValueNotAfterTimestamp() = runBlocking {
        val t1 = 1_700_000_040_000L
        val t2 = t1 + 60_000L * 60L

        repository.saveEntry(t1, listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 79.0)))
        repository.saveEntry(t2, listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.2)))

        assertNull(repository.getLatestBodyWeightAtOrBefore(t1 - 60_000L))
        assertEquals(79.0, repository.getLatestBodyWeightAtOrBefore(t1)!!.value, 0.0)
        assertEquals(79.0, repository.getLatestBodyWeightAtOrBefore(t2 - 1_000L)!!.value, 0.0)
        assertEquals(80.2, repository.getLatestBodyWeightAtOrBefore(t2 + 30_000L)!!.value, 0.0)
    }
}
