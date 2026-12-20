package com.delaynore.fitty.data.measurements

import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.FittyApplication
import com.delaynore.fitty.FittyDatabaseRule
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MILLIS_PER_MINUTE
import com.delaynore.fitty.domain.SaveEntryResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomBodyMeasurementsHistoryTest {
    @get:Rule
    val databaseRule = FittyDatabaseRule()

    private lateinit var repository: RoomBodyMeasurementsRepository

    @Before
    fun setUp() {
        repository = RoomBodyMeasurementsRepository(
            ApplicationProvider.getApplicationContext<FittyApplication>().database,
        )
    }

    @Test
    fun updateEntryDetectsSameMinuteConflictAndReplacesWhenConfirmed() = runTest {
        val base = 1_700_000_000_000L
        val t1 = base - (base % MILLIS_PER_MINUTE)
        val t2 = t1 + 10 * MILLIS_PER_MINUTE

        val first = repository.saveEntry(
            recordedAtMinuteMillis = t1,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.0)),
        ) as SaveEntryResult.Saved

        repository.saveEntry(
            recordedAtMinuteMillis = t2,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 81.0)),
        ) as SaveEntryResult.Saved

        val conflict = repository.updateEntry(
            entryId = first.entryId,
            recordedAtMinuteMillis = t2,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 79.5)),
            replaceExisting = false,
        )
        assertTrue(conflict is SaveEntryResult.Conflict)

        val replaced = repository.updateEntry(
            entryId = first.entryId,
            recordedAtMinuteMillis = t2,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 79.5)),
            replaceExisting = true,
        )
        assertTrue(replaced is SaveEntryResult.Saved)

        val entries = repository.entries.first()
        assertEquals(1, entries.size)
        assertEquals(t2, entries.first().recordedAtMinuteMillis)
        assertEquals(79.5, entries.first().measurements.first().value, 0.001)
    }

    @Test
    fun deletingOneMeasurementKeepsOthersAndDeletingLastDeletesEntry() = runTest {
        val base = 1_700_000_000_000L
        val t1 = base - (base % MILLIS_PER_MINUTE)

        val saved = repository.saveEntry(
            recordedAtMinuteMillis = t1,
            inputs = listOf(
                BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.0),
                BodyMeasurementInput(BuiltInBodyMetrics.WAIST_ID, value = 85.0),
            ),
        ) as SaveEntryResult.Saved

        val entry = repository.getEntryById(saved.entryId)!!
        assertEquals(2, entry.measurements.size)

        val deletedParentFirst = repository.deleteMeasurement(entry.measurements[0].id)
        assertFalse(deletedParentFirst)

        val afterFirstDelete = repository.getEntryById(saved.entryId)!!
        assertEquals(1, afterFirstDelete.measurements.size)

        val deletedParentLast = repository.deleteMeasurement(afterFirstDelete.measurements[0].id)
        assertTrue(deletedParentLast)
        assertNull(repository.getEntryById(saved.entryId))
    }
}
