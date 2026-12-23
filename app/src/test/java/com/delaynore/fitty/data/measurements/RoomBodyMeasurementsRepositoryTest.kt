package com.delaynore.fitty.data.measurements

import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.FittyApplication
import com.delaynore.fitty.FittyDatabaseRule
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.encode
import com.delaynore.fitty.data.local.StoredWorkoutExerciseSnapshot
import com.delaynore.fitty.data.local.WorkoutExerciseEntity
import com.delaynore.fitty.data.local.WorkoutSessionEntity
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.SaveEntryResult
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.checkBodyMeasurementDeviation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    @Test
    fun pinUnpinAndReorderPinnedMetricsPersistsInOrder() = runBlocking {
        repository.setMetricPinned(BuiltInBodyMetrics.WAIST_ID, true)
        repository.setMetricPinned(BuiltInBodyMetrics.CHEST_ID, true)

        val afterPin = repository.metrics.first().filter { it.isPinned }.map { it.id }
        assertEquals(
            listOf(BuiltInBodyMetrics.BODY_WEIGHT_ID, BuiltInBodyMetrics.WAIST_ID, BuiltInBodyMetrics.CHEST_ID),
            afterPin,
        )

        repository.reorderPinnedMetrics(
            listOf(BuiltInBodyMetrics.CHEST_ID, BuiltInBodyMetrics.BODY_WEIGHT_ID, BuiltInBodyMetrics.WAIST_ID),
        )
        val afterReorder = repository.metrics.first().filter { it.isPinned }.map { it.id }
        assertEquals(
            listOf(BuiltInBodyMetrics.CHEST_ID, BuiltInBodyMetrics.BODY_WEIGHT_ID, BuiltInBodyMetrics.WAIST_ID),
            afterReorder,
        )

        repository.setMetricPinned(BuiltInBodyMetrics.BODY_WEIGHT_ID, false)
        val afterUnpin = repository.metrics.first().filter { it.isPinned }
        assertEquals(
            listOf(BuiltInBodyMetrics.CHEST_ID, BuiltInBodyMetrics.WAIST_ID),
            afterUnpin.map { it.id },
        )
        assertEquals(listOf(0, 1), afterUnpin.map { it.pinnedOrder })
    }

    @Test
    fun presetsSupportSharedMetricsEditAndDeleteWithoutTouchingMeasurements() = runBlocking {
        val minute = 1_700_000_040_000L
        repository.saveEntry(
            recordedAtMinuteMillis = minute,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 82.5)),
        )

        val dailyId = repository.savePreset(
            name = "Ежедневные",
            metricIds = listOf(BuiltInBodyMetrics.BODY_WEIGHT_ID, BuiltInBodyMetrics.WAIST_ID),
        )
        val girthsId = repository.savePreset(
            name = "Обхваты",
            metricIds = listOf(BuiltInBodyMetrics.CHEST_ID, BuiltInBodyMetrics.BODY_WEIGHT_ID, BuiltInBodyMetrics.HIPS_ID),
        )

        val created = repository.presets.first()
        assertEquals(2, created.size)
        assertEquals("Ежедневные", created[0].name)
        assertEquals(listOf(BuiltInBodyMetrics.BODY_WEIGHT_ID, BuiltInBodyMetrics.WAIST_ID), created[0].metricIds)
        assertEquals("Обхваты", created[1].name)
        assertEquals(
            listOf(BuiltInBodyMetrics.CHEST_ID, BuiltInBodyMetrics.BODY_WEIGHT_ID, BuiltInBodyMetrics.HIPS_ID),
            created[1].metricIds,
        )

        repository.savePreset(
            id = dailyId,
            name = "Утренние",
            metricIds = listOf(BuiltInBodyMetrics.WAIST_ID, BuiltInBodyMetrics.BODY_WEIGHT_ID),
        )
        val edited = repository.presets.first().first { it.id == dailyId }
        assertEquals("Утренние", edited.name)
        assertEquals(listOf(BuiltInBodyMetrics.WAIST_ID, BuiltInBodyMetrics.BODY_WEIGHT_ID), edited.metricIds)

        repository.deletePreset(girthsId)
        val remaining = repository.presets.first()
        assertEquals(listOf(dailyId), remaining.map { it.id })

        // Recorded measurements must remain untouched
        assertEquals(82.5, repository.getLatestBodyWeightAtOrBefore(minute)!!.value, 0.0)
    }

    @Test
    fun pairedMetricKeepsIndependentLeftAndRightHistoriesAndMergesInSameMinute() = runBlocking {
        val t1 = 1_700_000_040_000L
        val t2 = t1 + 60_000L * 60L

        val initialLeft = repository.saveEntry(
            recordedAtMinuteMillis = t1,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 35.0)),
        )
        assertTrue(initialLeft is SaveEntryResult.Saved)

        val leftSaved = repository.saveEntry(
            recordedAtMinuteMillis = t2,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 36.0)),
        )
        val rightSaved = repository.saveEntry(
            recordedAtMinuteMillis = t2,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.RIGHT, 37.5)),
        )
        assertTrue(leftSaved is SaveEntryResult.Saved)
        assertTrue(rightSaved is SaveEntryResult.Saved)
        assertEquals(
            (leftSaved as SaveEntryResult.Saved).entryId,
            (rightSaved as SaveEntryResult.Saved).entryId,
        )

        val conflict = repository.saveEntry(
            recordedAtMinuteMillis = t2,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 36.5)),
            replaceExisting = false,
        )
        assertTrue(conflict is SaveEntryResult.Conflict)
        assertEquals(MeasurementSide.LEFT, (conflict as SaveEntryResult.Conflict).conflicts.single().side)

        val replaced = repository.saveEntry(
            recordedAtMinuteMillis = t2,
            inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, 36.5)),
            replaceExisting = true,
        )
        assertTrue(replaced is SaveEntryResult.Saved)

        val bicepSummaries = repository.summaries.first()
            .filter { it.metric.id == BuiltInBodyMetrics.BICEP_ID }
            .associateBy { it.side }

        assertEquals(setOf(MeasurementSide.LEFT, MeasurementSide.RIGHT), bicepSummaries.keys)
        assertEquals(36.5, bicepSummaries.getValue(MeasurementSide.LEFT).latest!!.value, 0.0)
        assertEquals(37.5, bicepSummaries.getValue(MeasurementSide.RIGHT).latest!!.value, 0.0)

        assertEquals(36.5, repository.getLatestValueBefore(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.LEFT, t2 + 60_000L)!!, 0.0)
        assertEquals(37.5, repository.getLatestValueBefore(BuiltInBodyMetrics.BICEP_ID, MeasurementSide.RIGHT, t2 + 60_000L)!!, 0.0)
    }

    @Test
    fun countAffectedCompletedWorkoutsCountsOnlyCompletedBodyweightWorkoutsInRange() = runBlocking {
        val db = ApplicationProvider.getApplicationContext<FittyApplication>().database
        val workoutDao = db.workouts()
        val base = 1_700_000_040_000L
        val hour = 3_600_000L

        // Completed with FULL participation (ADDED_WEIGHT) -> COUNTED
        val s1 = workoutDao.insertSession(
            WorkoutSessionEntity(programName = "P", dayName = "D", startedAtMillis = base + hour, finishedAtMillis = base + 2 * hour),
        )
        workoutDao.insertExercises(
            listOf(
                WorkoutExerciseEntity(
                    sessionId = s1,
                    position = 0,
                    name = "Pull-ups",
                    snapshot = StoredWorkoutExerciseSnapshot(
                        exerciseName = "Pull-ups",
                        primaryEquipment = PrimaryEquipment.EquipmentFree.encode(),
                        weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
                        bodyWeightParticipation = BodyWeightParticipation.FULL,
                    ),
                ),
            ),
        )

        // Completed with FULL participation (ASSISTANCE) -> COUNTED
        val s2 = workoutDao.insertSession(
            WorkoutSessionEntity(programName = "P", dayName = "D", startedAtMillis = base + 3 * hour, finishedAtMillis = base + 4 * hour),
        )
        workoutDao.insertExercises(
            listOf(
                WorkoutExerciseEntity(
                    sessionId = s2,
                    position = 0,
                    name = "Assisted Dips",
                    snapshot = StoredWorkoutExerciseSnapshot(
                        exerciseName = "Assisted Dips",
                        primaryEquipment = PrimaryEquipment.Unspecified.encode(),
                        weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                        bodyWeightParticipation = BodyWeightParticipation.FULL,
                    ),
                ),
            ),
        )

        // Completed with PARTIAL participation -> NOT COUNTED
        val s3 = workoutDao.insertSession(
            WorkoutSessionEntity(programName = "P", dayName = "D", startedAtMillis = base + 5 * hour, finishedAtMillis = base + 6 * hour),
        )
        workoutDao.insertExercises(
            listOf(
                WorkoutExerciseEntity(
                    sessionId = s3,
                    position = 0,
                    name = "Push-ups",
                    type = ExerciseType.REPS,
                    snapshot = StoredWorkoutExerciseSnapshot(
                        exerciseName = "Push-ups",
                        primaryEquipment = PrimaryEquipment.EquipmentFree.encode(),
                        bodyWeightParticipation = BodyWeightParticipation.PARTIAL,
                    ),
                ),
            ),
        )

        // Completed with NONE participation (barbell) -> NOT COUNTED
        val s4 = workoutDao.insertSession(
            WorkoutSessionEntity(programName = "P", dayName = "D", startedAtMillis = base + 7 * hour, finishedAtMillis = base + 8 * hour),
        )
        workoutDao.insertExercises(
            listOf(
                WorkoutExerciseEntity(
                    sessionId = s4,
                    position = 0,
                    name = "Bench Press",
                    snapshot = StoredWorkoutExerciseSnapshot(
                        exerciseName = "Bench Press",
                        primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL).encode(),
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                        bodyWeightParticipation = BodyWeightParticipation.NONE,
                    ),
                ),
            ),
        )

        // Unfinished FULL bodyweight workout -> NOT COUNTED
        val s5 = workoutDao.insertSession(
            WorkoutSessionEntity(programName = "P", dayName = "D", startedAtMillis = base + 9 * hour, finishedAtMillis = null),
        )
        workoutDao.insertExercises(
            listOf(
                WorkoutExerciseEntity(
                    sessionId = s5,
                    position = 0,
                    name = "Pull-ups",
                    type = ExerciseType.REPS,
                    snapshot = StoredWorkoutExerciseSnapshot(
                        exerciseName = "Pull-ups",
                        primaryEquipment = PrimaryEquipment.EquipmentFree.encode(),
                        bodyWeightParticipation = BodyWeightParticipation.FULL,
                    ),
                ),
            ),
        )

        assertEquals(2, repository.countAffectedCompletedWorkouts(base))
    }

    @Test
    fun getLatestValueBeforeReturnsNearestEarlierBaselineForBackfillDeviation() = runBlocking {
        val t1 = 1_700_000_040_000L
        val tMid = t1 + 86_400_000L
        val t2 = t1 + 2 * 86_400_000L

        repository.saveEntry(t1, listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.0)))
        repository.saveEntry(t2, listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 95.0)))

        val baseline = repository.getLatestValueBefore(
            metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
            side = MeasurementSide.UNSPECIFIED,
            beforeMinuteMillis = tMid,
        )
        assertEquals(80.0, baseline!!, 0.0)

        val metric = BuiltInBodyMetrics.byId(BuiltInBodyMetrics.BODY_WEIGHT_ID)!!
        val warning = checkBodyMeasurementDeviation(metric, newValue = 100.0, previousValue = baseline)
        assertNotNull(warning)
        assertEquals(80.0, warning!!.previousValue, 0.0)
        assertEquals(100.0, warning.newValue, 0.0)
    }
}
