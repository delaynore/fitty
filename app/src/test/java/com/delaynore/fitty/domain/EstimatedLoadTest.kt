package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstimatedLoadTest {

    private val dayMs = 86_400_000L
    private val baseTime = 1_750_000_000_000L

    private fun bodyWeightEntry(id: Long, atMillis: Long, weightKg: Double) = BodyMeasurementEntry(
        id = id,
        recordedAtMinuteMillis = normalizeToMinuteMillis(atMillis),
        measurements = listOf(
            BodyMeasurement(
                id = id,
                entryId = id,
                metricId = BuiltInBodyMetrics.BODY_WEIGHT_ID,
                side = MeasurementSide.UNSPECIFIED,
                value = weightKg,
            ),
        ),
    )

    private fun workoutExercise(
        id: Long,
        name: String,
        type: ExerciseType,
        participation: BodyWeightParticipation,
        method: WeightRecordingMethod? = if (type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null,
        isPerSideSet: Boolean = false,
        sets: List<SetResult>,
    ) = WorkoutExercise(
        id = id,
        name = name,
        type = type,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            weightRecordingMethod = method,
            isPerSideSet = isPerSideSet,
            bodyWeightParticipation = participation,
        ),
        sets = sets.mapIndexed { index, result ->
            LoggedSet(
                id = id * 100 + index + 1,
                position = index + 1,
                result = result,
            )
        },
    )

    // --- 9 examples from #291 table ---

    @Test
    fun example1_benchPress60kg_noneParticipation_isComplete() {
        val load = calculateEstimatedSetLoad(
            result = SetResult.WeightAndReps(weightKg = 60.0, repetitions = 10),
            participation = BodyWeightParticipation.NONE,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            bodyWeightKg = 80.0,
        )
        assertTrue(load.isComplete)
        assertFalse(load.isLowerBound)
        assertNull(load.incompletenessReason)
        assertEquals(60.0, load.perRepLoadKg!!, 1e-6)
        assertEquals(600.0, load.tonnageKg!!, 1e-6)
    }

    @Test
    fun example2_pullUpsAt80kgBodyWeight_fullParticipation_isComplete() {
        val load = calculateEstimatedSetLoad(
            result = SetResult.Reps(repetitions = 10),
            participation = BodyWeightParticipation.FULL,
            weightRecordingMethod = null,
            bodyWeightKg = 80.0,
        )
        assertTrue(load.isComplete)
        assertFalse(load.isLowerBound)
        assertNull(load.incompletenessReason)
        assertEquals(80.0, load.perRepLoadKg!!, 1e-6)
        assertEquals(800.0, load.tonnageKg!!, 1e-6)
        assertEquals("80 кг массы тела", formatEstimatedLoadFormula(load.formula!!))
    }

    @Test
    fun example3_weightedPullUpsPlus10kgAt80kg_fullParticipation_isComplete() {
        val load = calculateEstimatedSetLoad(
            result = SetResult.WeightAndReps(weightKg = 10.0, repetitions = 8),
            participation = BodyWeightParticipation.FULL,
            weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
            bodyWeightKg = 80.0,
        )
        assertTrue(load.isComplete)
        assertFalse(load.isLowerBound)
        assertEquals(90.0, load.perRepLoadKg!!, 1e-6)
        assertEquals(720.0, load.tonnageKg!!, 1e-6)
        assertEquals("80 кг массы тела + 10 кг отягощения", formatEstimatedLoadFormula(load.formula!!))
    }

    @Test
    fun example4_gravitronMinus30kgAt80kg_fullParticipation_isComplete() {
        val load = calculateEstimatedSetLoad(
            result = SetResult.WeightAndReps(weightKg = 30.0, repetitions = 10),
            participation = BodyWeightParticipation.FULL,
            weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
            bodyWeightKg = 80.0,
        )
        assertTrue(load.isComplete)
        assertFalse(load.isLowerBound)
        assertEquals(50.0, load.perRepLoadKg!!, 1e-6)
        assertEquals(500.0, load.tonnageKg!!, 1e-6)
        assertEquals("80 кг массы тела − 30 кг помощи", formatEstimatedLoadFormula(load.formula!!))
    }

    @Test
    fun example5_gravitronAssistance80or90kgAt80kg_isUnknownAndIncomplete() {
        for (assistance in listOf(80.0, 90.0)) {
            val load = calculateEstimatedSetLoad(
                result = SetResult.WeightAndReps(weightKg = assistance, repetitions = 10),
                participation = BodyWeightParticipation.FULL,
                weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                bodyWeightKg = 80.0,
            )
            assertFalse(load.isComplete)
            assertFalse(load.isLowerBound)
            assertEquals(EstimatedLoadIncompletenessReason.ASSISTANCE_EXCEEDS_BODY_WEIGHT, load.incompletenessReason)
            assertNull(load.perRepLoadKg)
            assertNull(load.tonnageKg)
        }
    }

    @Test
    fun example6_weightedPullUps15kgWithoutBodyWeight_isLowerBoundAndIncomplete() {
        val load = calculateEstimatedSetLoad(
            result = SetResult.WeightAndReps(weightKg = 15.0, repetitions = 8),
            participation = BodyWeightParticipation.FULL,
            weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
            bodyWeightKg = null,
        )
        assertFalse(load.isComplete)
        assertTrue(load.isLowerBound)
        assertEquals(EstimatedLoadIncompletenessReason.MISSING_BODY_WEIGHT, load.incompletenessReason)
        assertEquals(15.0, load.perRepLoadKg!!, 1e-6)
        assertEquals(120.0, load.tonnageKg!!, 1e-6)
    }

    @Test
    fun example7_pushUpsWithoutWeight_partialParticipation_isIncompleteWithNullLoad() {
        val load = calculateEstimatedSetLoad(
            result = SetResult.Reps(repetitions = 15),
            participation = BodyWeightParticipation.PARTIAL,
            weightRecordingMethod = null,
            bodyWeightKg = 80.0,
        )
        assertFalse(load.isComplete)
        assertFalse(load.isLowerBound)
        assertEquals(EstimatedLoadIncompletenessReason.PARTIAL_BODY_WEIGHT_PARTICIPATION, load.incompletenessReason)
        assertNull(load.perRepLoadKg)
        assertNull(load.tonnageKg)
    }

    @Test
    fun example8_pushUpsWith10kg_partialParticipation_isLowerBoundAndIncomplete() {
        val load = calculateEstimatedSetLoad(
            result = SetResult.WeightAndReps(weightKg = 10.0, repetitions = 12),
            participation = BodyWeightParticipation.PARTIAL,
            weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
            bodyWeightKg = 80.0,
        )
        assertFalse(load.isComplete)
        assertTrue(load.isLowerBound)
        assertEquals(EstimatedLoadIncompletenessReason.PARTIAL_BODY_WEIGHT_PARTICIPATION, load.incompletenessReason)
        assertEquals(10.0, load.perRepLoadKg!!, 1e-6)
        assertEquals(120.0, load.tonnageKg!!, 1e-6)
    }

    @Test
    fun example9_customUnspecifiedWith20kg_isLowerBoundAndIncomplete() {
        val load = calculateEstimatedSetLoad(
            result = SetResult.WeightAndReps(weightKg = 20.0, repetitions = 10),
            participation = BodyWeightParticipation.UNSPECIFIED,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            bodyWeightKg = 80.0,
        )
        assertFalse(load.isComplete)
        assertTrue(load.isLowerBound)
        assertEquals(EstimatedLoadIncompletenessReason.UNSPECIFIED_BODY_WEIGHT_PARTICIPATION, load.incompletenessReason)
        assertEquals(20.0, load.perRepLoadKg!!, 1e-6)
        assertEquals(200.0, load.tonnageKg!!, 1e-6)
    }

    // --- Paired implements & Per-side set ---

    @Test
    fun pairedImplementAndPerSideSet_rulesArePreserved() {
        val paired = calculateEstimatedSetLoad(
            result = SetResult.WeightAndReps(weightKg = 10.0, repetitions = 10),
            participation = BodyWeightParticipation.FULL,
            weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            bodyWeightKg = 80.0,
            isPerSideSet = false,
        )
        assertTrue(paired.isComplete)
        assertEquals(100.0, paired.perRepLoadKg!!, 1e-6)
        assertEquals(1000.0, paired.tonnageKg!!, 1e-6)

        val perSide = calculateEstimatedSetLoad(
            result = SetResult.Reps(repetitions = 10),
            participation = BodyWeightParticipation.FULL,
            weightRecordingMethod = null,
            bodyWeightKg = 80.0,
            isPerSideSet = true,
        )
        assertTrue(perSide.isComplete)
        assertEquals(80.0, perSide.perRepLoadKg!!, 1e-6)
        assertEquals(1600.0, perSide.tonnageKg!!, 1e-6)
    }

    // --- Body weight lookup & staleness ---

    @Test
    fun resolveBodyWeight_picksLatestAtOrBeforeStartedAt_noFutureLookahead_noExpiry() {
        val entries = listOf(
            bodyWeightEntry(1, baseTime - 400 * dayMs, 75.0),
            bodyWeightEntry(2, baseTime - 5 * dayMs, 80.0),
            bodyWeightEntry(3, baseTime + 1 * dayMs, 85.0), // future: must be ignored
        )
        val resolved = resolveBodyWeightAtOrBefore(baseTime, entries)
        assertNotNull(resolved)
        assertEquals(80.0, resolved!!.weightKg, 1e-6)
        assertEquals(5, resolved.ageDays)
        assertFalse(resolved.isStale)

        // Exact boundary: no expiry even at 400 days, but stale (> 30 days)
        val onlyOld = resolveBodyWeightAtOrBefore(baseTime, listOf(entries.first()))
        assertNotNull(onlyOld)
        assertEquals(75.0, onlyOld!!.weightKg, 1e-6)
        assertEquals(400, onlyOld.ageDays)
        assertTrue(onlyOld.isStale)

        // Exactly 30 days is not stale; 31 days is stale
        val at30 = resolveBodyWeightAtOrBefore(baseTime, listOf(bodyWeightEntry(10, baseTime - 30 * dayMs, 79.0)))
        assertFalse(at30!!.isStale)
        val at31 = resolveBodyWeightAtOrBefore(baseTime, listOf(bodyWeightEntry(11, baseTime - 31 * dayMs, 79.0)))
        assertTrue(at31!!.isStale)

        // Only future measurement -> null
        val onlyFuture = resolveBodyWeightAtOrBefore(baseTime, listOf(entries.last()))
        assertNull(onlyFuture)
    }

    // --- Completeness excluding Duration & Distance ---

    @Test
    fun workoutEstimatedTonnage_completeness32of36_excludesDurationAndDistance() {
        val completeExercise = workoutExercise(
            id = 1,
            name = "Жим лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            participation = BodyWeightParticipation.NONE,
            sets = List(32) { SetResult.WeightAndReps(50.0, 10) },
        )
        val incompleteExercise = workoutExercise(
            id = 2,
            name = "Отжимания",
            type = ExerciseType.REPS,
            participation = BodyWeightParticipation.PARTIAL,
            sets = List(4) { SetResult.Reps(15) },
        )
        val plank = workoutExercise(
            id = 3,
            name = "Планка",
            type = ExerciseType.DURATION,
            participation = BodyWeightParticipation.PARTIAL,
            sets = List(3) { SetResult.Duration(60) },
        )
        val run = workoutExercise(
            id = 4,
            name = "Бег",
            type = ExerciseType.DISTANCE,
            participation = BodyWeightParticipation.NONE,
            sets = List(2) { SetResult.Distance(1000.0) },
        )

        val result = calculateWorkoutEstimatedTonnage(
            exercises = listOf(completeExercise, incompleteExercise, plank, run),
            bodyWeightKg = 80.0,
        )
        assertFalse(result.isComplete)
        assertTrue(result.isLowerBound)
        assertEquals(32, result.completeSets)
        assertEquals(36, result.totalApplicableSets)
        assertEquals(16_000.0, result.tonnageKg!!, 1e-6)
        assertEquals(1, result.incompleteExercises.size)
        assertEquals("Отжимания", result.incompleteExercises.single().exerciseName)
        assertEquals(4, result.incompleteExercises.single().incompleteSets)
        assertEquals(
            EstimatedLoadIncompletenessReason.PARTIAL_BODY_WEIGHT_PARTICIPATION,
            result.incompleteExercises.single().reason,
        )
    }

    @Test
    fun unchangedAssistanceShowsIncreaseFromBodyWeightAndRecalculatesAfterEdit() {
        val assistedPullUp = workoutExercise(
            id = 1,
            name = "Гравитрон",
            type = ExerciseType.WEIGHT_AND_REPS,
            participation = BodyWeightParticipation.FULL,
            method = WeightRecordingMethod.ASSISTANCE,
            sets = listOf(SetResult.WeightAndReps(30.0, 10)),
        )
        val previous = WorkoutSession(
            summary = WorkoutSummary(1, "Программа", "День", baseTime - dayMs + 3_600_000L, startedAtMillis = baseTime - dayMs),
            exercises = listOf(assistedPullUp),
        )
        val current = previous.copy(
            summary = previous.summary.copy(id = 2, startedAtMillis = baseTime),
        )
        val firstMeasurement = bodyWeightEntry(1, baseTime - dayMs, 80.0)
        val secondMeasurement = bodyWeightEntry(2, baseTime, 85.0)

        assertEquals(
            BodyWeightLoadIncrease(50.0, 55.0, 500.0, 550.0),
            compareBodyWeightLoad(current, previous, listOf(firstMeasurement, secondMeasurement))[1],
        )
        assertTrue(compareBodyWeightLoad(current, previous, listOf(firstMeasurement)).isEmpty())
        assertEquals(500.0, calculateTonnageTotals(listOf(current), listOf(firstMeasurement)).estimated.tonnageKg)
    }

    // --- DoubleProgression & Set suggestion invariance ---

    @Test
    fun doubleProgression_isUnaffectedByBodyWeightParticipation() {
        val prevExercise = workoutExercise(
            id = 10,
            name = "Подтягивания с отягощением",
            type = ExerciseType.WEIGHT_AND_REPS,
            participation = BodyWeightParticipation.FULL,
            method = WeightRecordingMethod.ADDED_WEIGHT,
            sets = listOf(
                SetResult.WeightAndReps(10.0, 10),
                SetResult.WeightAndReps(10.0, 10),
                SetResult.WeightAndReps(10.0, 10),
            ),
        ).copy(recommendedSets = 3, goal = ExerciseGoal.Repetitions(8, 10))

        val currentExercise = prevExercise.copy(id = 20, sets = emptyList())

        val pastSession = WorkoutSession(
            summary = WorkoutSummary(
                id = 1,
                programId = 1,
                programName = "P",
                dayName = "Day 1",
                startedAtMillis = baseTime - 7 * dayMs,
                finishedAtMillis = baseTime - 7 * dayMs + 3_600_000L,
            ),
            exercises = listOf(prevExercise),
        )
        val currentSession = WorkoutSession(
            summary = WorkoutSummary(
                id = 2,
                programId = 1,
                programName = "P",
                dayName = "Day 1",
                startedAtMillis = baseTime,
                finishedAtMillis = null,
            ),
            exercises = listOf(currentExercise),
        )

        val promptsFull = resolveProgressionPrompts(currentSession, listOf(pastSession))
        val promptsNone = resolveProgressionPrompts(
            currentSession.copy(
                exercises = listOf(
                    currentExercise.copy(
                        snapshot = currentExercise.snapshot?.copy(bodyWeightParticipation = BodyWeightParticipation.NONE),
                    ),
                ),
            ),
            listOf(
                pastSession.copy(
                    exercises = listOf(
                        prevExercise.copy(
                            snapshot = prevExercise.snapshot?.copy(bodyWeightParticipation = BodyWeightParticipation.NONE),
                        ),
                    ),
                ),
            ),
        )

        assertEquals(promptsNone, promptsFull)
        assertEquals(ProgressionDirection.INCREASE, promptsFull[20]?.direction)
    }
}
