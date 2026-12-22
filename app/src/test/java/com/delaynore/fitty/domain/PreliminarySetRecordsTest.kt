package com.delaynore.fitty.domain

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

class PreliminarySetRecordsTest {

    @Test
    fun firstComparableWorkoutEstablishesBaselineWithNoPreliminaryRecords() {
        val active = session(
            id = 1L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 10L,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(60.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(80.0, 8)),
                        LoggedSet(3, SetResult.WeightAndReps(100.0, 5)),
                    ),
                ),
            ),
        )

        val records = calculatePreliminarySetRecords(
            activeSession = active,
            completedSessions = emptyList(),
        )

        assertTrue(records.isEmpty())
    }

    @Test
    fun strictBeatProducesNewRecordAndEqualityProducesMatched() {
        val history = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 5))),
                    ),
                ),
            ),
        )
        val active = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 20L,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(100.0, 5)),
                    ),
                ),
            ),
        )

        val matchedRecords = calculatePreliminarySetRecords(active, history)
        val matched = requireNotNull(matchedRecords[PreliminarySetKey(20L, 1)])
        assertFalse(matched.hasNewRecord)
        assertTrue(matched.hasMatchedOnly)
        assertEquals(RecordEventStatus.MATCHED, matched.status)
        assertTrue(matched.events.any { it.metric == PersonalRecordMetric.MAX_WEIGHT })

        val beaten = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 20L,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(105.0, 5)),
                    ),
                ),
            ),
        )
        val newRecords = calculatePreliminarySetRecords(beaten, history)
        val summary = requireNotNull(newRecords[PreliminarySetKey(20L, 1)])
        assertTrue(summary.hasNewRecord)
        assertFalse(summary.hasMatchedOnly)
        val maxWeight = summary.newRecords.first { it.metric == PersonalRecordMetric.MAX_WEIGHT }
        assertEquals(105.0, maxWeight.value, 1e-6)
        assertEquals(100.0, maxWeight.previousValue, 1e-6)
        assertEquals(1_000L, maxWeight.previousAchievedAtMillis)
        assertTrue(summary.newRecords.any { it.metric == PersonalRecordMetric.ESTIMATED_ONE_RM })
        assertTrue(summary.newRecords.any { it.metric == PersonalRecordMetric.MAX_SET_TONNAGE })
        assertTrue(summary.newRecords.any { it.metric == PersonalRecordMetric.MAX_WEIGHT_AT_REPS && it.qualifierReps == 5 })
        // 105 kg is a brand new weight -> sets baseline without MAX_REPS_AT_WEIGHT PR.
        assertFalse(summary.events.any { it.metric == PersonalRecordMetric.MAX_REPS_AT_WEIGHT })
    }

    @Test
    fun laterBetterSetTakesTrophyAndRemovingItMovesTrophyBackToEarlierSet() {
        val history = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(id = 1L, sets = listOf(LoggedSet(1, SetResult.WeightAndReps(90.0, 5)))),
                ),
            ),
        )
        val activeTwoBeats = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 20L,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(100.0, 5)),
                        LoggedSet(2, SetResult.WeightAndReps(110.0, 5)),
                    ),
                ),
            ),
        )

        val recordsTwo = calculatePreliminarySetRecords(activeTwoBeats, history)
        assertNull(recordsTwo[PreliminarySetKey(20L, 1)])
        val winner = requireNotNull(recordsTwo[PreliminarySetKey(20L, 2)])
        val maxWeight = winner.newRecords.first { it.metric == PersonalRecordMetric.MAX_WEIGHT }
        assertEquals(110.0, maxWeight.value, 1e-6)
        assertEquals(90.0, maxWeight.previousValue, 1e-6)

        // Delete set 2 (or edit it down below 100 kg) -> trophy returns to set 1!
        val activeSet2EditedDown = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 20L,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(100.0, 5)),
                        LoggedSet(2, SetResult.WeightAndReps(85.0, 5)),
                    ),
                ),
            ),
        )
        val recordsAfterEdit = calculatePreliminarySetRecords(activeSet2EditedDown, history)
        assertNull(recordsAfterEdit[PreliminarySetKey(20L, 2)])
        val fallbackWinner = requireNotNull(recordsAfterEdit[PreliminarySetKey(20L, 1)])
        assertEquals(
            100.0,
            fallbackWinner.newRecords.first { it.metric == PersonalRecordMetric.MAX_WEIGHT }.value,
            1e-6,
        )
    }

    @Test
    fun lightenedSessionAndOtherProgramsParticipateInComparableBaseline() {
        val history = listOf(
            session(
                id = 1L,
                programId = 99L,
                programName = "Другая программа",
                dayName = "Другой день",
                weekVariant = WeekVariant.LIGHT,
                isLightened = true,
                finishedAtMillis = 5_000L,
                exercises = listOf(
                    exercise(id = 1L, sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 8)))),
                ),
            ),
        )
        val active = session(
            id = 2L,
            programId = 1L,
            weekVariant = WeekVariant.HEAVY,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 20L,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(95.0, 8)),
                        LoggedSet(2, SetResult.WeightAndReps(100.0, 8)),
                    ),
                ),
            ),
        )

        val records = calculatePreliminarySetRecords(active, history)
        assertNull(records[PreliminarySetKey(20L, 1)])
        val matched = requireNotNull(records[PreliminarySetKey(20L, 2)])
        assertTrue(matched.hasMatchedOnly)
    }

    @Test
    fun addedWeightAndAssistanceFollowRecordingMethodRules() {
        val addedHistory = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        catalogExerciseId = "dips",
                        method = WeightRecordingMethod.ADDED_WEIGHT,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 8))),
                    ),
                ),
            ),
        )
        val addedActive = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "dips",
                    method = WeightRecordingMethod.ADDED_WEIGHT,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(25.0, 8))),
                ),
            ),
        )
        val addedRecords = requireNotNull(calculatePreliminarySetRecords(addedActive, addedHistory)[PreliminarySetKey(10L, 1)])
        assertEquals(setOf(PersonalRecordMetric.MAX_WEIGHT), addedRecords.newRecords.map { it.metric }.toSet())

        val assistanceHistory = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        catalogExerciseId = "assisted-pullup",
                        method = WeightRecordingMethod.ASSISTANCE,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(30.0, 8))),
                    ),
                ),
            ),
        )
        val assistanceActive = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "assisted-pullup",
                    method = WeightRecordingMethod.ASSISTANCE,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(25.0, 6)),
                        LoggedSet(2, SetResult.WeightAndReps(30.0, 10)),
                    ),
                ),
            ),
        )
        val assistanceRecords = calculatePreliminarySetRecords(assistanceActive, assistanceHistory)
        val minAssist = requireNotNull(assistanceRecords[PreliminarySetKey(20L, 1)])
        assertEquals(PersonalRecordMetric.MIN_ASSISTANCE, minAssist.newRecords.single().metric)
        assertEquals(25.0, minAssist.newRecords.single().value, 1e-6)
        assertEquals(30.0, minAssist.newRecords.single().previousValue, 1e-6)
        val repsAtAssist = requireNotNull(assistanceRecords[PreliminarySetKey(20L, 2)])
        assertEquals(PersonalRecordMetric.MAX_REPS_AT_WEIGHT, repsAtAssist.newRecords.single().metric)
        assertEquals(10.0, repsAtAssist.newRecords.single().value, 1e-6)
        assertEquals(8.0, repsAtAssist.newRecords.single().previousValue, 1e-6)
    }

    @Test
    fun repsDurationAndDistanceEvaluateTheirSingleSetMetrics() {
        val history = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(1L, "pullup", ExerciseType.REPS, null, listOf(LoggedSet(1, SetResult.Reps(10)))),
                    exercise(2L, "plank", ExerciseType.DURATION, null, listOf(LoggedSet(1, SetResult.Duration(60)))),
                    exercise(3L, "run", ExerciseType.DISTANCE, null, listOf(LoggedSet(1, SetResult.Distance(500.0)))),
                ),
            ),
        )
        val active = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(11L, "pullup", ExerciseType.REPS, null, listOf(LoggedSet(1, SetResult.Reps(12)))),
                exercise(12L, "plank", ExerciseType.DURATION, null, listOf(LoggedSet(1, SetResult.Duration(75)))),
                exercise(13L, "run", ExerciseType.DISTANCE, null, listOf(LoggedSet(1, SetResult.Distance(500.0)))),
            ),
        )
        val records = calculatePreliminarySetRecords(active, history)
        assertEquals(PersonalRecordMetric.MAX_SET_REPS, records[PreliminarySetKey(11L, 1)]?.newRecords?.single()?.metric)
        assertEquals(PersonalRecordMetric.MAX_SET_DURATION, records[PreliminarySetKey(12L, 1)]?.newRecords?.single()?.metric)
        val runMatched = requireNotNull(records[PreliminarySetKey(13L, 1)])
        assertTrue(runMatched.hasMatchedOnly)
        assertEquals(PersonalRecordMetric.MAX_SET_DISTANCE, runMatched.matchedRecords.single().metric)
    }

    @Test
    fun strictVariantAndMethodIsolationPreventsCrossComparison() {
        val history = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        catalogExerciseId = "press",
                        catalogVariantId = "press:base",
                        method = WeightRecordingMethod.TOTAL_WEIGHT,
                        isPerSideSet = false,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(50.0, 8))),
                    ),
                ),
            ),
        )
        val activeDifferentMethod = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 10L,
                    catalogExerciseId = "press",
                    catalogVariantId = "press:base",
                    method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    isPerSideSet = false,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 8))),
                ),
                exercise(
                    id = 11L,
                    catalogExerciseId = "press",
                    catalogVariantId = "press:base",
                    method = WeightRecordingMethod.TOTAL_WEIGHT,
                    isPerSideSet = true,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 8))),
                ),
                exercise(
                    id = 12L,
                    catalogExerciseId = "press",
                    catalogVariantId = "press:incline",
                    method = WeightRecordingMethod.TOTAL_WEIGHT,
                    isPerSideSet = false,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 8))),
                ),
            ),
        )

        assertTrue(calculatePreliminarySetRecords(activeDifferentMethod, history).isEmpty())
    }

    @Test
    fun perSideSetUsesPeakPerSideAndDoublesExternalTonnage() {
        val history = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        catalogExerciseId = "split-squat",
                        method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                        isPerSideSet = true,
                        sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 8))),
                    ),
                ),
            ),
        )
        val active = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(
                    id = 20L,
                    catalogExerciseId = "split-squat",
                    method = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    isPerSideSet = true,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 10))),
                ),
            ),
        )
        val records = requireNotNull(calculatePreliminarySetRecords(active, history)[PreliminarySetKey(20L, 1)])
        // 20 kg * 2 implements * 2 sides * 10 reps = 800 kg (prev 640 kg)
        val tonnage = records.newRecords.first { it.metric == PersonalRecordMetric.MAX_SET_TONNAGE }
        assertEquals(800.0, tonnage.value, 1e-6)
        assertEquals(640.0, tonnage.previousValue, 1e-6)
        val repsAtWeight = records.newRecords.first { it.metric == PersonalRecordMetric.MAX_REPS_AT_WEIGHT }
        assertEquals(10.0, repsAtWeight.value, 1e-6)
        assertEquals(8.0, repsAtWeight.previousValue, 1e-6)
    }

    @Test
    fun oneRmFormulaChangeUpdatesPreliminaryOneRmRecordDynamically() {
        val history = listOf(
            session(
                id = 1L,
                finishedAtMillis = 1_000L,
                exercises = listOf(
                    exercise(1L, sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 5)))),
                ),
            ),
        )
        // Epley: 100*(1+5/30) = 117 vs 88*(1+10/30) = 117 (MATCHED)
        // Brzycki: 100*(36/32) = 113 vs 88*(36/27) = 117 (NEW_RECORD)
        val active = session(
            id = 2L,
            finishedAtMillis = null,
            exercises = listOf(
                exercise(20L, sets = listOf(LoggedSet(1, SetResult.WeightAndReps(88.0, 10)))),
            ),
        )
        val epley = requireNotNull(calculatePreliminarySetRecords(active, history, OneRmFormula.EPLEY)[PreliminarySetKey(20L, 1)])
        assertEquals(RecordEventStatus.MATCHED, epley.events.first { it.metric == PersonalRecordMetric.ESTIMATED_ONE_RM }.status)

        val brzycki = requireNotNull(calculatePreliminarySetRecords(active, history, OneRmFormula.BRZYCKI)[PreliminarySetKey(20L, 1)])
        val oneRmBrzycki = brzycki.events.first { it.metric == PersonalRecordMetric.ESTIMATED_ONE_RM }
        assertEquals(RecordEventStatus.NEW_RECORD, oneRmBrzycki.status)
        assertEquals(117, oneRmBrzycki.estimatedOneRmKg)
        assertEquals(113.0, oneRmBrzycki.previousValue, 1e-6)
    }

    private fun session(
        id: Long,
        finishedAtMillis: Long?,
        exercises: List<WorkoutExercise>,
        programId: Long = 1L,
        programName: String = "Силовая",
        dayName: String = "День А",
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
    ) = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = programName,
            dayName = dayName,
            finishedAtMillis = finishedAtMillis,
            programId = programId,
            trainingDayId = 10L,
            weekVariant = weekVariant,
            isLightened = isLightened,
        ),
        exercises = exercises,
    )

    private fun exercise(
        id: Long,
        catalogExerciseId: String = "bench",
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        method: WeightRecordingMethod? = WeightRecordingMethod.TOTAL_WEIGHT,
        sets: List<LoggedSet>,
        catalogVariantId: String = "$catalogExerciseId:base",
        isPerSideSet: Boolean = false,
    ) = WorkoutExercise(
        id = id,
        name = catalogExerciseId,
        sets = sets,
        catalogExerciseId = catalogExerciseId,
        catalogVariantId = catalogVariantId,
        type = type,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = catalogExerciseId,
            type = type,
            weightRecordingMethod = method,
            isPerSideSet = isPerSideSet,
        ),
    )
}
