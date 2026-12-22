package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingMilestonesTest {

    private val zone = ZoneOffset.UTC

    private fun millisAt(date: LocalDate, hour: Int = 12): Long =
        date.atTime(LocalTime.of(hour, 0)).toInstant(zone).toEpochMilli()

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
            finishedAtMillis = millisAt(date, hour),
        ),
        exercises = exercises,
    )

    private fun weightedExercise(
        id: Long,
        catalogId: String = "bench",
        variantId: String = "bench:base",
        method: WeightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        isPerSideSet: Boolean = false,
        sets: List<SetResult.WeightAndReps>,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Жим",
        catalogExerciseId = catalogId,
        catalogVariantId = variantId,
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = sets.mapIndexed { idx, r -> LoggedSet(idx + 1, r, id = id * 100 + idx + 1) },
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = method,
            isPerSideSet = isPerSideSet,
        ),
    )

    @Test
    fun allSevenGlobalScalesAndContinuationFollow1_2_5_5_10Rule() {
        assertEquals(10L, nextScaleMilestoneAfter(0.0, MilestoneMetric.WORKOUTS.baseScale))
        assertEquals(1000L, nextScaleMilestoneAfter(500.0, MilestoneMetric.WORKOUTS.baseScale))
        assertEquals(2500L, nextScaleMilestoneAfter(1000.0, MilestoneMetric.WORKOUTS.baseScale))
        assertEquals(5000L, nextScaleMilestoneAfter(2500.0, MilestoneMetric.WORKOUTS.baseScale))
        assertEquals(10_000L, nextScaleMilestoneAfter(5000.0, MilestoneMetric.WORKOUTS.baseScale))
        assertEquals(25_000L, nextScaleMilestoneAfter(10_000.0, MilestoneMetric.WORKOUTS.baseScale))

        assertEquals(365L, nextScaleMilestoneAfter(250.0, MilestoneMetric.TRAINING_DAYS.baseScale))
        assertEquals(2500L, nextScaleMilestoneAfter(1000.0, MilestoneMetric.TRAINING_DAYS.baseScale))

        assertEquals(10_000L, nextScaleMilestoneAfter(5000.0, MilestoneMetric.LOGGED_SETS.baseScale))
        assertEquals(25_000L, nextScaleMilestoneAfter(10_000.0, MilestoneMetric.LOGGED_SETS.baseScale))
        assertEquals(50_000L, nextScaleMilestoneAfter(25_000.0, MilestoneMetric.LOGGED_SETS.baseScale))
        assertEquals(100_000L, nextScaleMilestoneAfter(50_000.0, MilestoneMetric.LOGGED_SETS.baseScale))

        assertEquals(250_000L, nextScaleMilestoneAfter(100_000.0, MilestoneMetric.REPS.baseScale))
        assertEquals(500_000L, nextScaleMilestoneAfter(250_000.0, MilestoneMetric.REPS.baseScale))

        assertEquals(1000L, nextScaleMilestoneAfter(500.0, MilestoneMetric.DURATION_HOURS.baseScale))
        assertEquals(2500L, nextScaleMilestoneAfter(1000.0, MilestoneMetric.DURATION_HOURS.baseScale))
        assertEquals(5000L, nextScaleMilestoneAfter(2500.0, MilestoneMetric.DURATION_HOURS.baseScale))

        assertEquals(listOf(1L, 10L, 50L), milestoneTargetsCrossed(0.0, 55.0, MilestoneMetric.EXTERNAL_TONNAGE_TONNES.baseScale))
        assertEquals(listOf(500L, 1000L, 2500L), milestoneTargetsCrossed(499.0, 2500.0, MilestoneMetric.DURATION_HOURS.baseScale))
    }

    @Test
    fun crossingMultipleMilestonesInOneSessionRecordsAllAndCelebratesOnlyHighest() {
        val d1 = LocalDate.of(2026, 1, 5)
        // Single session with 55 tonnes (55,000 kg = 110 * 500 kg) crosses 1, 10, 50 tonnes!
        val sessions = listOf(
            session(
                id = 1L,
                date = d1,
                exercises = listOf(
                    weightedExercise(
                        id = 1L,
                        sets = listOf(SetResult.WeightAndReps(500.0, 110)),
                    ),
                ),
            ),
        )

        val history = calculateTrainingMilestones(sessions, zoneId = zone)

        val globalTonnage = history.globalMilestone(MilestoneMetric.EXTERNAL_TONNAGE_TONNES)!!
        assertEquals(55.0, globalTonnage.currentValue, 1e-9)
        assertEquals(listOf(1L, 10L, 50L), globalTonnage.achieved.map { it.threshold })
        assertEquals(100L, globalTonnage.nextTarget)
        assertEquals(45.0, globalTonnage.remaining, 1e-9)
        assertEquals(0.1f, globalTonnage.progressFraction, 1e-4f) // (55 - 50) / (100 - 50) = 0.1

        val globalTonnageEvents = history.events(1L).filter {
            it.scope == MilestoneScope.Global && it.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONNES
        }
        assertEquals(listOf(1L, 10L, 50L), globalTonnageEvents.map { it.threshold })
        val celebrated = globalTonnageEvents.filter { it.isCelebrationCandidate }
        assertEquals(listOf(50L), celebrated.map { it.threshold })

        val variantTonnageEvents = history.events(1L).filter {
            it.scope is MilestoneScope.Variant && it.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONNES
        }
        assertEquals(listOf(1L, 10L, 50L), variantTonnageEvents.map { it.threshold })
        assertEquals(listOf(50L), variantTonnageEvents.filter { it.isCelebrationCandidate }.map { it.threshold })
    }

    @Test
    fun variantMilestonesRespectTypeAndWeightRecordingMethodAndCollapseDuplicateSlots() {
        val d1 = LocalDate.of(2026, 2, 1)
        val sessions = listOf(
            session(
                id = 1L,
                date = d1,
                hour = 9,
                exercises = listOf(
                    // Two duplicate slots of bench:base in same session -> 1 workout, 1 day, 2 sets
                    weightedExercise(id = 1, catalogId = "bench", variantId = "bench:base", sets = listOf(SetResult.WeightAndReps(100.0, 5))),
                    weightedExercise(id = 2, catalogId = "bench", variantId = "bench:base", sets = listOf(SetResult.WeightAndReps(100.0, 5))),
                    // Assistance variant -> NO EXTERNAL_TONNAGE_TONNES milestone
                    weightedExercise(
                        id = 3,
                        catalogId = "gravitron",
                        variantId = "gravitron:base",
                        method = WeightRecordingMethod.ASSISTANCE,
                        sets = listOf(SetResult.WeightAndReps(30.0, 10)),
                    ),
                    // Duration variant -> DURATION_HOURS, NO REPS/TONNAGE/DISTANCE
                    WorkoutExercise(
                        id = 4,
                        name = "Планка",
                        catalogExerciseId = "plank",
                        catalogVariantId = "plank:base",
                        type = ExerciseType.DURATION,
                        sets = listOf(LoggedSet(1, SetResult.Duration(1800), id = 401)),
                        snapshot = WorkoutExerciseSnapshot(exerciseName = "Планка", type = ExerciseType.DURATION, isPerSideSet = true),
                    ),
                    // Distance variant -> DISTANCE_KM
                    WorkoutExercise(
                        id = 5,
                        name = "Бег",
                        catalogExerciseId = "run",
                        catalogVariantId = "run:base",
                        type = ExerciseType.DISTANCE,
                        sets = listOf(LoggedSet(1, SetResult.Distance(10_000.0), id = 501)),
                        snapshot = WorkoutExerciseSnapshot(exerciseName = "Бег", type = ExerciseType.DISTANCE),
                    ),
                ),
            ),
            // Second session same day for bench:base -> 2 workouts, 1 training day!
            session(
                id = 2L,
                date = d1,
                hour = 18,
                exercises = listOf(
                    weightedExercise(id = 6, catalogId = "bench", variantId = "bench:base", sets = listOf(SetResult.WeightAndReps(100.0, 5))),
                ),
            ),
        )

        val history = calculateTrainingMilestones(sessions, zoneId = zone)

        val bench = history.variantMilestones(
            ExerciseRecordQuery("bench", "bench:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.TOTAL_WEIGHT),
        ).associateBy { it.metric }
        assertEquals(2.0, bench.getValue(MilestoneMetric.WORKOUTS).currentValue, 1e-9)
        assertEquals(1.0, bench.getValue(MilestoneMetric.TRAINING_DAYS).currentValue, 1e-9)
        assertEquals(3.0, bench.getValue(MilestoneMetric.LOGGED_SETS).currentValue, 1e-9)
        assertEquals(15.0, bench.getValue(MilestoneMetric.REPS).currentValue, 1e-9)
        assertEquals(1.5, bench.getValue(MilestoneMetric.EXTERNAL_TONNAGE_TONNES).currentValue, 1e-9)
        assertEquals(listOf(1L), bench.getValue(MilestoneMetric.EXTERNAL_TONNAGE_TONNES).achieved.map { it.threshold })

        val gravitron = history.variantMilestones(
            ExerciseRecordQuery("gravitron", "gravitron:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.ASSISTANCE),
        ).map { it.metric }.toSet()
        assertEquals(setOf(MilestoneMetric.WORKOUTS, MilestoneMetric.TRAINING_DAYS, MilestoneMetric.LOGGED_SETS, MilestoneMetric.REPS), gravitron)

        val plank = history.variantMilestones(
            ExerciseRecordQuery("plank", "plank:base", ExerciseType.DURATION, null, isPerSideSet = true),
        ).associateBy { it.metric }
        // Per-side 1800s * 2 = 3600s = 1.0 hour -> reaches 1h milestone!
        assertEquals(1.0, plank.getValue(MilestoneMetric.DURATION_HOURS).currentValue, 1e-9)
        assertEquals(listOf(1L), plank.getValue(MilestoneMetric.DURATION_HOURS).achieved.map { it.threshold })
        assertFalse(MilestoneMetric.REPS in plank)

        val run = history.variantMilestones(
            ExerciseRecordQuery("run", "run:base", ExerciseType.DISTANCE, null),
        ).associateBy { it.metric }
        assertEquals(10.0, run.getValue(MilestoneMetric.DISTANCE_KM).currentValue, 1e-9)
        assertEquals(listOf(10L), run.getValue(MilestoneMetric.DISTANCE_KM).achieved.map { it.threshold })
    }

    @Test
    fun editDeleteAndMergeRecalculateMilestonesDynamicallyAndRemoveFalseAchievements() {
        val d1 = LocalDate.of(2026, 3, 1)
        val s1 = session(
            id = 1L,
            date = d1,
            exercises = listOf(weightedExercise(1, catalogId = "bench", variantId = "bench:base", sets = listOf(SetResult.WeightAndReps(100.0, 6)))),
        )
        val s2 = session(
            id = 2L,
            date = d1.plusDays(1),
            exercises = listOf(weightedExercise(2, catalogId = "bench", variantId = "bench:other", sets = listOf(SetResult.WeightAndReps(100.0, 6)))),
        )
        val query = ExerciseRecordQuery("bench", "bench:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.TOTAL_WEIGHT)

        // Before merge: bench:base has 0.6 t (no 1 t milestone)
        val beforeMerge = calculateTrainingMilestones(listOf(s1, s2), zoneId = zone)
        val beforeTonnage = beforeMerge.variantMilestones(query).single { it.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONNES }
        assertTrue(beforeTonnage.achieved.isEmpty())
        assertEquals(0.4, beforeTonnage.remaining, 1e-9)
        assertEquals(0.6f, beforeTonnage.progressFraction, 1e-4f)

        // After merge (s2 moved into bench:base): 1.2 t -> 1 t milestone achieved!
        val mergedS2 = s2.copy(exercises = s2.exercises.map { it.copy(catalogVariantId = "bench:base") })
        val afterMerge = calculateTrainingMilestones(listOf(s1, mergedS2), zoneId = zone)
        val afterTonnage = afterMerge.variantMilestones(query).single { it.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONNES }
        assertEquals(listOf(1L), afterTonnage.achieved.map { it.threshold })
        assertEquals(10L, afterTonnage.nextTarget)

        // After deleting s2: drops back to 0.6 t -> 1 t milestone disappears!
        val afterDelete = calculateTrainingMilestones(listOf(s1), zoneId = zone)
        val deletedTonnage = afterDelete.variantMilestones(query).single { it.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONNES }
        assertTrue(deletedTonnage.achieved.isEmpty())
        assertNotNull(afterDelete.globalMilestone(MilestoneMetric.WORKOUTS))
    }

    @Test
    fun milestoneIsRecordedOnlyOnceAcrossHistory() {
        val d1 = LocalDate.of(2026, 4, 1)
        val sessions = (1..12).map { index ->
            session(
                id = index.toLong(),
                date = d1.plusDays(index.toLong()),
                exercises = listOf(weightedExercise(index.toLong(), sets = listOf(SetResult.WeightAndReps(50.0, 5)))),
            )
        }
        val history = calculateTrainingMilestones(sessions, zoneId = zone)
        val workoutEvents = sessions.flatMap { history.events(it.summary.id) }
            .filter { it.scope == MilestoneScope.Global && it.metric == MilestoneMetric.WORKOUTS }
        assertEquals(1, workoutEvents.size)
        assertEquals(10L, workoutEvents.single().threshold)
        assertEquals(10L, workoutEvents.single().sessionId)
    }
}
