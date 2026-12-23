package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MilestonesTest {
    private val zone: ZoneId = ZoneId.of("UTC")

    private fun epoch(date: LocalDate, hour: Int = 12): Long =
        LocalDateTime.of(date.year, date.month, date.dayOfMonth, hour, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

    private fun session(
        id: Long,
        date: LocalDate,
        hour: Int = 12,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "P",
            dayName = "D",
            startedAtMillis = epoch(date, hour) - 3_600_000L,
            finishedAtMillis = epoch(date, hour),
        ),
        exercises = exercises,
    )

    private fun weightedEx(
        id: Long,
        catalogExerciseId: String = "bench",
        catalogVariantId: String = "bench:base",
        name: String = "Bench",
        method: WeightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        isPerSide: Boolean = false,
        sets: List<SetResult.WeightAndReps>,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        catalogExerciseId = catalogExerciseId,
        catalogVariantId = catalogVariantId,
        type = ExerciseType.WEIGHT_AND_REPS,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = method,
            isPerSideSet = isPerSide,
        ),
        sets = sets.mapIndexed { idx, res -> LoggedSet(id = idx + 1L, position = idx + 1, result = res) },
    )

    private fun durationEx(
        id: Long,
        catalogExerciseId: String = "plank",
        catalogVariantId: String = "plank:base",
        secondsList: List<Int>,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Plank",
        catalogExerciseId = catalogExerciseId,
        catalogVariantId = catalogVariantId,
        type = ExerciseType.DURATION,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Plank",
            type = ExerciseType.DURATION,
        ),
        sets = secondsList.mapIndexed { idx, s -> LoggedSet(id = idx + 1L, position = idx + 1, result = SetResult.Duration(s)) },
    )

    private fun distanceEx(
        id: Long,
        catalogExerciseId: String = "run",
        catalogVariantId: String = "run:base",
        metersList: List<Double>,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Run",
        catalogExerciseId = catalogExerciseId,
        catalogVariantId = catalogVariantId,
        type = ExerciseType.DISTANCE,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Run",
            type = ExerciseType.DISTANCE,
        ),
        sets = metersList.mapIndexed { idx, m -> LoggedSet(id = idx + 1L, position = idx + 1, result = SetResult.Distance(m)) },
    )

    @Test
    fun baseScalesAndOneTwoPointFiveFiveTenContinuationMatchSpec() {
        assertEquals(
            listOf(10L, 25L, 50L, 100L, 250L, 500L, 1_000L, 2_500L, 5_000L, 10_000L),
            milestoneThresholds(MilestoneMetric.WORKOUTS, maxThreshold = 10_000L),
        )
        assertEquals(
            listOf(10L, 30L, 50L, 100L, 250L, 365L, 500L, 1_000L, 2_500L, 5_000L),
            milestoneThresholds(MilestoneMetric.TRAINING_DAYS, maxThreshold = 5_000L),
        )
        assertEquals(
            listOf(100L, 500L, 1_000L, 2_500L, 5_000L, 10_000L, 25_000L, 50_000L),
            milestoneThresholds(MilestoneMetric.LOGGED_SETS, maxThreshold = 50_000L),
        )
        assertEquals(
            listOf(1_000L, 5_000L, 10_000L, 25_000L, 50_000L, 100_000L, 250_000L, 500_000L, 1_000_000L),
            milestoneThresholds(MilestoneMetric.REPETITIONS, maxThreshold = 1_000_000L),
        )
        assertEquals(
            listOf(1L, 10L, 50L, 100L, 250L, 500L, 1_000L, 2_500L, 5_000L),
            milestoneThresholds(MilestoneMetric.EXTERNAL_TONNAGE_TONS, maxThreshold = 5_000L),
        )
        assertEquals(
            listOf(10L, 50L, 100L, 250L, 500L, 1_000L, 2_500L, 5_000L),
            milestoneThresholds(MilestoneMetric.DISTANCE_KM, maxThreshold = 5_000L),
        )
        assertEquals(
            listOf(1L, 5L, 10L, 25L, 50L, 100L, 250L, 500L, 1_000L, 2_500L, 5_000L),
            milestoneThresholds(MilestoneMetric.DURATION_HOURS, maxThreshold = 5_000L),
        )
    }

    @Test
    fun crossingMultipleMilestonesInOneWorkoutAwardsAllButCelebratesOnlyLargest() {
        val base = LocalDate.of(2026, 1, 5)
        // Single huge workout: 12,000 kg = 12 tons (crosses 1 t and 10 t in one session!)
        val s1 = session(
            id = 1L,
            date = base,
            exercises = listOf(
                weightedEx(
                    id = 1L,
                    sets = listOf(SetResult.WeightAndReps(120.0, 100)),
                ),
            ),
        )
        val summary = calculateGlobalMilestones(listOf(s1), zoneId = zone)

        val tonnageEvents = summary.events.filter { it.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONS }
        assertEquals(listOf(1L, 10L), tonnageEvents.map { it.threshold })
        assertEquals(listOf(false, true), tonnageEvents.map { it.isCelebrationTarget })

        val tonnageProgress = summary.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS)
        assertEquals(12.0, tonnageProgress.currentValue, 1e-9)
        assertEquals(50L, tonnageProgress.nextThreshold)
        assertEquals(38.0, tonnageProgress.remainingValue, 1e-9)
        assertEquals((12.0 / 50.0).toFloat(), tonnageProgress.progressFraction, 1e-4f)
    }

    @Test
    fun globalMilestonesCountTwoWorkoutsOnSameDayAsTwoWorkoutsOneDay() {
        val base = LocalDate.of(2026, 1, 5)
        val sessions = (0 until 10).map { idx ->
            // 5 calendar days, 2 workouts per day -> 10 workouts, 5 distinct days
            session(
                id = idx + 1L,
                date = base.plusDays((idx / 2).toLong()),
                hour = if (idx % 2 == 0) 10 else 18,
                exercises = listOf(
                    weightedEx(id = 1L, sets = listOf(SetResult.WeightAndReps(100.0, 10))),
                    durationEx(id = 2L, secondsList = listOf(360)), // 10 * 360 = 3600s = 1h
                    distanceEx(id = 3L, metersList = listOf(1000.0)), // 10 * 1000m = 10km
                ),
            )
        }
        val summary = calculateGlobalMilestones(sessions, zoneId = zone)

        assertEquals(listOf(10L), summary.progressFor(MilestoneMetric.WORKOUTS).achieved.map { it.threshold })
        assertTrue(summary.progressFor(MilestoneMetric.TRAINING_DAYS).achieved.isEmpty())
        assertEquals(5.0, summary.progressFor(MilestoneMetric.TRAINING_DAYS).currentValue, 1e-9)
        assertEquals(10L, summary.progressFor(MilestoneMetric.TRAINING_DAYS).nextThreshold)
        assertEquals(5.0, summary.progressFor(MilestoneMetric.TRAINING_DAYS).remainingValue, 1e-9)
        assertEquals(listOf(1L), summary.progressFor(MilestoneMetric.DURATION_HOURS).achieved.map { it.threshold })
        assertEquals(listOf(10L), summary.progressFor(MilestoneMetric.DISTANCE_KM).achieved.map { it.threshold })
        assertEquals(listOf(1L, 10L), summary.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).achieved.map { it.threshold })
    }

    @Test
    fun variantMilestonesFilterRelevantMetricsAndRecomputeOnDeleteAndMerge() {
        val base = LocalDate.of(2026, 1, 5)
        val target = WorkoutExercise(
            id = 0L,
            name = "Bench",
            catalogExerciseId = "bench",
            catalogVariantId = "bench:base",
            type = ExerciseType.WEIGHT_AND_REPS,
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Bench",
                type = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
            sets = emptyList(),
        )
        // Session 1 has duplicate slot for same variant (both should count)
        val s1 = session(
            id = 1L,
            date = base,
            exercises = listOf(
                weightedEx(id = 1L, sets = listOf(SetResult.WeightAndReps(100.0, 6))), // 600 kg
                weightedEx(id = 2L, sets = listOf(SetResult.WeightAndReps(100.0, 5))), // 500 kg -> 1100 kg = 1.1 t
                // Incompatible variant (different recording method) must be ignored
                weightedEx(
                    id = 3L,
                    catalogVariantId = "bench:incline",
                    method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    sets = listOf(SetResult.WeightAndReps(50.0, 20)),
                ),
            ),
        )

        val before = calculateVariantMilestones(listOf(s1), target, zoneId = zone)
        assertEquals(
            setOf(
                MilestoneMetric.WORKOUTS,
                MilestoneMetric.TRAINING_DAYS,
                MilestoneMetric.LOGGED_SETS,
                MilestoneMetric.REPETITIONS,
                MilestoneMetric.EXTERNAL_TONNAGE_TONS,
            ),
            before.progress.map { it.metric }.toSet(),
        )
        assertEquals(listOf(1L), before.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).achieved.map { it.threshold })
        assertEquals(1.1, before.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).currentValue, 1e-9)

        // Delete session 1 -> achieved milestone disappears immediately
        val afterDelete = calculateVariantMilestones(emptyList(), target, zoneId = zone)
        assertTrue(afterDelete.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).achieved.isEmpty())
        assertEquals(0.0, afterDelete.progressFor(MilestoneMetric.EXTERNAL_TONNAGE_TONS).currentValue, 1e-9)

        // Assistance variant excludes external tonnage
        val assistTarget = target.copy(
            snapshot = target.snapshot?.copy(weightRecordingMethod = WeightRecordingMethod.ASSISTANCE),
        )
        val assistSummary = calculateVariantMilestones(emptyList(), assistTarget, zoneId = zone)
        assertTrue(assistSummary.progress.none { it.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONS })
    }
}
