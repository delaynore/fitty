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

class ExercisePersonalRecordsTest {

    private fun weightedSession(
        id: Long,
        finishedAtMillis: Long,
        exerciseId: String = "bench",
        variantId: String = "bench:base",
        exerciseName: String = "Жим штанги лёжа",
        method: WeightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        isPerSideSet: Boolean = false,
        resistanceMode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
        programName: String = "Программа А",
        dayName: String = "День 1",
        weekVariant: WeekVariant = WeekVariant.REGULAR,
        isLightened: Boolean = false,
        sets: List<LoggedSet>,
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = programName,
            dayName = dayName,
            finishedAtMillis = finishedAtMillis,
            weekVariant = weekVariant,
            isLightened = isLightened,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = id * 100,
                name = exerciseName,
                catalogExerciseId = exerciseId,
                catalogVariantId = variantId,
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = sets,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = exerciseName,
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = method,
                    isPerSideSet = isPerSideSet,
                    machineStartingResistanceMode = resistanceMode,
                ),
            ),
        ),
    )

    @Test
    fun firstSessionSetsBaselineWithoutPrs_secondStrictlyHigherIsPr_equalIsMatched() {
        val sessions = listOf(
            weightedSession(
                id = 1L,
                finishedAtMillis = 1_000L,
                sets = listOf(LoggedSet(position = 1, id = 11L, result = SetResult.WeightAndReps(80.0, 5))),
            ),
            weightedSession(
                id = 2L,
                finishedAtMillis = 2_000L,
                sets = listOf(LoggedSet(position = 1, id = 21L, result = SetResult.WeightAndReps(80.0, 5))),
            ),
            weightedSession(
                id = 3L,
                finishedAtMillis = 3_000L,
                sets = listOf(LoggedSet(position = 1, id = 31L, result = SetResult.WeightAndReps(85.0, 5))),
            ),
        )

        val history = calculateExercisePersonalRecords(sessions, oneRmFormula = OneRmFormula.EPLEY)

        val session1 = history.sessionRecords(1L).single()
        assertTrue(session1.newRecords.isEmpty())
        assertTrue(session1.matchedRecords.isEmpty())

        val session2 = history.sessionRecords(2L).single()
        assertTrue(session2.newRecords.isEmpty())
        assertTrue(session2.matchedRecords.any { it.metric == PersonalRecordMetric.MAX_WEIGHT })
        assertTrue(session2.matchedRecords.any { it.metric == PersonalRecordMetric.MAX_WEIGHT_AT_REPS && it.qualifierReps == 5 })
        assertTrue(session2.matchedRecords.all { it.status == RecordEventStatus.MATCHED })

        val session3 = history.sessionRecords(3L).single()
        val maxWeightPr = session3.newRecords.single { it.metric == PersonalRecordMetric.MAX_WEIGHT }
        assertEquals(RecordEventStatus.NEW_RECORD, maxWeightPr.status)
        assertEquals(80.0, maxWeightPr.previousValue!!, 1e-9)
        assertEquals(85.0, maxWeightPr.value, 1e-9)
        assertEquals(31L, maxWeightPr.setId)

        val variantSummary = history.variantSummary(
            ExerciseRecordQuery(
                catalogExerciseId = "bench",
                catalogVariantId = "bench:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )
        assertNotNull(variantSummary)
        assertEquals(85.0, variantSummary!!.maxWeightKg!!, 1e-9)
        val repMax5 = variantSummary.repMaxTable.single()
        assertEquals(5, repMax5.repetitions)
        assertEquals(85.0, repMax5.weightKg, 1e-9)
        assertEquals(3_000L, repMax5.achievedAtMillis)
        assertEquals(3L, repMax5.sessionId)
        assertNull(history.variantSummary(
            ExerciseRecordQuery(
                catalogExerciseId = "bench",
                catalogVariantId = "bench:incline",
                type = ExerciseType.WEIGHT_AND_REPS,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        ))
    }

    @Test
    fun standardWeightedMethodsTrackAllSixMetricsAndRespectOneRmMaxRepsAndFormula() {
        val methods = listOf(
            WeightRecordingMethod.TOTAL_WEIGHT,
            WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
            WeightRecordingMethod.MACHINE_LOAD,
        )
        for (method in methods) {
            val multiplier = if (method == WeightRecordingMethod.WEIGHT_PER_IMPLEMENT) 2.0 else 1.0
            val sessions = listOf(
                weightedSession(
                    id = 1L,
                    finishedAtMillis = 1_000L,
                    method = method,
                    sets = listOf(
                        LoggedSet(position = 1, id = 11L, result = SetResult.WeightAndReps(60.0, 8)), // Epley=76, O'Conner=72, tonnage=480
                        LoggedSet(position = 2, id = 12L, result = SetResult.WeightAndReps(30.0, 16)), // >15 reps: no e1RM, tonnage=480
                    ),
                ),
                weightedSession(
                    id = 2L,
                    finishedAtMillis = 2_000L,
                    method = method,
                    sets = listOf(
                        // Rounds to same Epley 76 kg (60.25 * (1+8/30) = 76.316 -> 76) -> MATCHED on e1RM
                        LoggedSet(position = 1, id = 21L, result = SetResult.WeightAndReps(60.25, 8)),
                    ),
                ),
                weightedSession(
                    id = 3L,
                    finishedAtMillis = 3_000L,
                    method = method,
                    sets = listOf(
                        // 65 x 8: Epley=82.33->82, O'Conner=78; beats weight, e1RM, set tonnage, rep-max(8), session volume
                        LoggedSet(position = 1, id = 31L, result = SetResult.WeightAndReps(65.0, 8)),
                    ),
                ),
            )

            val epleyHistory = calculateExercisePersonalRecords(sessions, OneRmFormula.EPLEY)
            val s2 = epleyHistory.sessionRecords(2L).single()
            assertTrue(
                "Expected e1RM MATCHED for $method",
                s2.matchedRecords.any { it.metric == PersonalRecordMetric.ESTIMATED_ONE_RM && it.estimatedOneRmKg == 76 },
            )
            assertTrue(
                "Expected e1RM not a NEW_RECORD on rounded tie for $method",
                s2.newRecords.none { it.metric == PersonalRecordMetric.ESTIMATED_ONE_RM },
            )

            val s3 = epleyHistory.sessionRecords(3L).single()
            val s3NewMetrics = s3.newRecords.map { it.metric }.toSet()
            assertTrue(PersonalRecordMetric.MAX_WEIGHT in s3NewMetrics)
            assertTrue(PersonalRecordMetric.ESTIMATED_ONE_RM in s3NewMetrics)
            assertTrue(PersonalRecordMetric.MAX_SET_TONNAGE in s3NewMetrics)
            assertTrue(PersonalRecordMetric.MAX_WEIGHT_AT_REPS in s3NewMetrics)
            assertFalse(PersonalRecordMetric.SESSION_VOLUME in s3NewMetrics) // 520 < 480 + 480 = 960

            val setTonnagePr = s3.newRecords.single { it.metric == PersonalRecordMetric.MAX_SET_TONNAGE }
            assertEquals(65.0 * 8 * multiplier, setTonnagePr.value, 1e-9)

            val summary = epleyHistory.variantSummary(
                ExerciseRecordQuery("bench", "bench:base", ExerciseType.WEIGHT_AND_REPS, method),
            )!!
            assertTrue(summary.supportsRepMaxTable)
            assertEquals(82, summary.estimatedOneRmKg)
            assertEquals(listOf(8, 16), summary.repMaxTable.map { it.repetitions })
            assertEquals(82, summary.repMaxTable.first { it.repetitions == 8 }.estimatedOneRmKg)
            assertNull(summary.repMaxTable.first { it.repetitions == 16 }.estimatedOneRmKg)
            assertEquals(65.0, summary.repMaxTable.first { it.repetitions == 8 }.weightKg, 1e-9)
            assertEquals(3L, summary.repMaxTable.first { it.repetitions == 8 }.sessionId)
            assertEquals(1L, summary.repMaxTable.first { it.repetitions == 16 }.sessionId)

            val heldFor8 = summary.repMaxTable.first { it.repetitions == 8 }.heldMetricKinds
            assertTrue(PersonalRecordMetric.MAX_WEIGHT_AT_REPS in heldFor8)
            assertTrue(PersonalRecordMetric.MAX_WEIGHT in heldFor8)
            assertTrue(PersonalRecordMetric.ESTIMATED_ONE_RM in heldFor8)
            assertTrue(PersonalRecordMetric.MAX_SET_TONNAGE in heldFor8)

            // Switching formula recalculates e1RM dynamically
            val oconnerHistory = calculateExercisePersonalRecords(sessions, OneRmFormula.OCONNER)
            val oconnerSummary = oconnerHistory.variantSummary(
                ExerciseRecordQuery("bench", "bench:base", ExerciseType.WEIGHT_AND_REPS, method),
            )!!
            assertEquals(78, oconnerSummary.estimatedOneRmKg)
        }
    }

    @Test
    fun repsOver15AloneProducesNoOneRmRecord() {
        val sessions = listOf(
            weightedSession(
                id = 1L,
                finishedAtMillis = 1_000L,
                sets = listOf(LoggedSet(position = 1, id = 11L, result = SetResult.WeightAndReps(40.0, 16))),
            ),
            weightedSession(
                id = 2L,
                finishedAtMillis = 2_000L,
                sets = listOf(LoggedSet(position = 1, id = 21L, result = SetResult.WeightAndReps(45.0, 20))),
            ),
        )

        val history = calculateExercisePersonalRecords(sessions, OneRmFormula.EPLEY)
        val s2 = history.sessionRecords(2L).single()
        assertTrue(s2.newRecords.none { it.metric == PersonalRecordMetric.ESTIMATED_ONE_RM })
        assertTrue(s2.newRecords.any { it.metric == PersonalRecordMetric.MAX_WEIGHT })
        val summary = history.variantSummary(
            ExerciseRecordQuery("bench", "bench:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.TOTAL_WEIGHT),
        )!!
        assertNull(summary.estimatedOneRmKg)
    }

    @Test
    fun addedWeightTracksWeightRepsAtWeightAndExternalTonnageWithoutOneRmOrRepMaxTable() {
        val sessions = listOf(
            weightedSession(
                id = 1L,
                finishedAtMillis = 1_000L,
                exerciseId = "pullups",
                variantId = "pullups:base",
                method = WeightRecordingMethod.ADDED_WEIGHT,
                sets = listOf(LoggedSet(position = 1, id = 11L, result = SetResult.WeightAndReps(10.0, 8))),
            ),
            weightedSession(
                id = 2L,
                finishedAtMillis = 2_000L,
                exerciseId = "pullups",
                variantId = "pullups:base",
                method = WeightRecordingMethod.ADDED_WEIGHT,
                sets = listOf(
                    LoggedSet(position = 1, id = 21L, result = SetResult.WeightAndReps(10.0, 10)),
                    LoggedSet(position = 2, id = 22L, result = SetResult.WeightAndReps(15.0, 6)),
                ),
            ),
        )

        val history = calculateExercisePersonalRecords(sessions, OneRmFormula.EPLEY)
        val s2 = history.sessionRecords(2L).single()
        val newMetrics = s2.newRecords.map { it.metric }.toSet()
        assertEquals(
            setOf(
                PersonalRecordMetric.MAX_WEIGHT,
                PersonalRecordMetric.MAX_REPS_AT_WEIGHT,
                PersonalRecordMetric.SESSION_VOLUME,
            ),
            newMetrics,
        )
        assertEquals(190.0, s2.newRecords.single { it.metric == PersonalRecordMetric.SESSION_VOLUME }.value, 1e-9)
        assertEquals(10.0, s2.newRecords.single { it.metric == PersonalRecordMetric.MAX_REPS_AT_WEIGHT }.qualifierWeightKg!!, 1e-9)
        assertEquals(10.0, s2.newRecords.single { it.metric == PersonalRecordMetric.MAX_REPS_AT_WEIGHT }.value, 1e-9)

        val summary = history.variantSummary(
            ExerciseRecordQuery("pullups", "pullups:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.ADDED_WEIGHT),
        )!!
        assertEquals(false, summary.supportsRepMaxTable)
        assertNull(summary.estimatedOneRmKg)
        assertTrue(summary.repMaxTable.isEmpty())
    }

    @Test
    fun assistanceInvertsMinAssistanceTracksRepsAtAssistanceAndTotalRepsWithoutOneRm() {
        val sessions = listOf(
            weightedSession(
                id = 1L,
                finishedAtMillis = 1_000L,
                exerciseId = "gravitron",
                variantId = "gravitron:base",
                method = WeightRecordingMethod.ASSISTANCE,
                sets = listOf(LoggedSet(position = 1, id = 11L, result = SetResult.WeightAndReps(30.0, 8))),
            ),
            weightedSession(
                id = 2L,
                finishedAtMillis = 2_000L,
                exerciseId = "gravitron",
                variantId = "gravitron:base",
                method = WeightRecordingMethod.ASSISTANCE,
                sets = listOf(
                    LoggedSet(position = 1, id = 21L, result = SetResult.WeightAndReps(30.0, 10)),
                    LoggedSet(position = 2, id = 22L, result = SetResult.WeightAndReps(25.0, 6)),
                ),
            ),
            weightedSession(
                id = 3L,
                finishedAtMillis = 3_000L,
                exerciseId = "gravitron",
                variantId = "gravitron:base",
                method = WeightRecordingMethod.ASSISTANCE,
                sets = listOf(
                    LoggedSet(position = 1, id = 31L, result = SetResult.WeightAndReps(25.0, 5)),
                ),
            ),
        )

        val history = calculateExercisePersonalRecords(sessions, OneRmFormula.EPLEY)
        val s2 = history.sessionRecords(2L).single()
        val s2NewMetrics = s2.newRecords.map { it.metric }.toSet()
        assertEquals(
            setOf(
                PersonalRecordMetric.MIN_ASSISTANCE,
                PersonalRecordMetric.MAX_REPS_AT_WEIGHT,
                PersonalRecordMetric.SESSION_VOLUME,
            ),
            s2NewMetrics,
        )
        val minAssistPr = s2.newRecords.single { it.metric == PersonalRecordMetric.MIN_ASSISTANCE }
        assertEquals(30.0, minAssistPr.previousValue!!, 1e-9)
        assertEquals(25.0, minAssistPr.value, 1e-9)
        assertEquals(16.0, s2.newRecords.single { it.metric == PersonalRecordMetric.SESSION_VOLUME }.value, 1e-9)

        val s3 = history.sessionRecords(3L).single()
        assertTrue(s3.newRecords.isEmpty())
        assertTrue(s3.matchedRecords.any { it.metric == PersonalRecordMetric.MIN_ASSISTANCE && it.value == 25.0 })

        val summary = history.variantSummary(
            ExerciseRecordQuery("gravitron", "gravitron:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.ASSISTANCE),
        )!!
        assertEquals(false, summary.supportsRepMaxTable)
        assertNull(summary.estimatedOneRmKg)
        assertEquals(25.0, summary.minAssistanceKg!!, 1e-9)
        assertTrue(summary.repMaxTable.isEmpty())
    }

    @Test
    fun repsDurationAndDistanceTrackSetPeakAndSessionSum() {
        fun simpleSession(id: Long, ts: Long, exId: String, type: ExerciseType, sets: List<LoggedSet>) = WorkoutSession(
            summary = WorkoutSummary(id = id, programName = "P", dayName = "D", finishedAtMillis = ts),
            exercises = listOf(
                WorkoutExercise(
                    id = id * 10,
                    name = exId,
                    catalogExerciseId = exId,
                    catalogVariantId = "$exId:base",
                    type = type,
                    sets = sets,
                    snapshot = WorkoutExerciseSnapshot(exerciseName = exId, type = type, weightRecordingMethod = null),
                ),
            ),
        )

        val sessions = listOf(
            simpleSession(1L, 1_000L, "pushups", ExerciseType.REPS, listOf(LoggedSet(1, SetResult.Reps(15), 11L))),
            simpleSession(2L, 2_000L, "pushups", ExerciseType.REPS, listOf(LoggedSet(1, SetResult.Reps(20), 21L), LoggedSet(2, SetResult.Reps(10), 22L))),
            simpleSession(3L, 1_000L, "plank", ExerciseType.DURATION, listOf(LoggedSet(1, SetResult.Duration(60), 31L))),
            simpleSession(4L, 2_000L, "plank", ExerciseType.DURATION, listOf(LoggedSet(1, SetResult.Duration(90), 41L), LoggedSet(2, SetResult.Duration(45), 42L))),
            simpleSession(5L, 1_000L, "run", ExerciseType.DISTANCE, listOf(LoggedSet(1, SetResult.Distance(400.0), 51L))),
            simpleSession(6L, 2_000L, "run", ExerciseType.DISTANCE, listOf(LoggedSet(1, SetResult.Distance(600.0), 61L), LoggedSet(2, SetResult.Distance(200.0), 62L))),
        )

        val history = calculateExercisePersonalRecords(sessions)

        val pushups = history.sessionRecords(2L).single().newRecords.associate { it.metric to it.value }
        assertEquals(mapOf(PersonalRecordMetric.MAX_SET_REPS to 20.0, PersonalRecordMetric.SESSION_VOLUME to 30.0), pushups)

        val plank = history.sessionRecords(4L).single().newRecords.associate { it.metric to it.value }
        assertEquals(mapOf(PersonalRecordMetric.MAX_SET_DURATION to 90.0, PersonalRecordMetric.SESSION_VOLUME to 135.0), plank)

        val run = history.sessionRecords(6L).single().newRecords.associate { it.metric to it.value }
        assertEquals(mapOf(PersonalRecordMetric.MAX_SET_DISTANCE to 600.0, PersonalRecordMetric.SESSION_VOLUME to 800.0), run)
    }

    @Test
    fun newWeightAndNewRepCountEstablishBaselineWithoutPrs() {
        val sessions = listOf(
            weightedSession(
                id = 1L,
                finishedAtMillis = 1_000L,
                sets = listOf(LoggedSet(position = 1, id = 11L, result = SetResult.WeightAndReps(80.0, 5))),
            ),
            weightedSession(
                id = 2L,
                finishedAtMillis = 2_000L,
                sets = listOf(
                    // First time doing 70 kg and first time doing 10 reps: sets baseline, no PR for those two metrics
                    LoggedSet(position = 1, id = 21L, result = SetResult.WeightAndReps(70.0, 10)),
                    LoggedSet(position = 2, id = 22L, result = SetResult.WeightAndReps(70.0, 12)),
                ),
            ),
        )

        val history = calculateExercisePersonalRecords(sessions)
        val s2 = history.sessionRecords(2L).single()
        assertTrue(s2.newRecords.none { it.metric == PersonalRecordMetric.MAX_REPS_AT_WEIGHT })
        assertTrue(s2.newRecords.none { it.metric == PersonalRecordMetric.MAX_WEIGHT_AT_REPS })
        assertTrue(s2.matchedRecords.none { it.metric == PersonalRecordMetric.MAX_REPS_AT_WEIGHT })
        assertTrue(s2.matchedRecords.none { it.metric == PersonalRecordMetric.MAX_WEIGHT_AT_REPS })

        val summary = history.variantSummary(
            ExerciseRecordQuery("bench", "bench:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.TOTAL_WEIGHT),
        )!!
        assertEquals(listOf(5, 10, 12), summary.repMaxTable.map { it.repetitions })
    }

    @Test
    fun comparesAcrossProgramsDaysWeekVariantsAndLightenedSessionsButIsolatesIncompatibleSnapshots() {
        val sessions = listOf(
            weightedSession(
                id = 1L,
                finishedAtMillis = 1_000L,
                programName = "Программа А",
                dayName = "День 1",
                weekVariant = WeekVariant.HEAVY,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(80.0, 5), 11L)),
            ),
            weightedSession(
                id = 2L,
                finishedAtMillis = 2_000L,
                programName = "Программа Б",
                dayName = "День 2",
                weekVariant = WeekVariant.LIGHT,
                isLightened = true,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(90.0, 5), 21L)),
            ),
            // Incompatible: MACHINE_LOAD
            weightedSession(
                id = 3L,
                finishedAtMillis = 3_000L,
                method = WeightRecordingMethod.MACHINE_LOAD,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(150.0, 5), 31L)),
            ),
            // Incompatible: PLATES_ONLY
            weightedSession(
                id = 4L,
                finishedAtMillis = 4_000L,
                resistanceMode = MachineStartingResistanceMode.PLATES_ONLY,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(120.0, 5), 41L)),
            ),
            // Incompatible: per-side set
            weightedSession(
                id = 5L,
                finishedAtMillis = 5_000L,
                isPerSideSet = true,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(110.0, 5), 51L)),
            ),
        )

        val history = calculateExercisePersonalRecords(sessions)
        assertTrue(history.sessionRecords(2L).single().newRecords.any { it.metric == PersonalRecordMetric.MAX_WEIGHT && it.value == 90.0 })
        // Sessions 3, 4, 5 are each the FIRST session of their own incompatible bucket -> NO PRs
        assertTrue(history.sessionRecords(3L).single().newRecords.isEmpty())
        assertTrue(history.sessionRecords(4L).single().newRecords.isEmpty())
        assertTrue(history.sessionRecords(5L).single().newRecords.isEmpty())

        val fullWeightSummary = history.variantSummary(
            ExerciseRecordQuery("bench", "bench:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.TOTAL_WEIGHT),
        )!!
        assertEquals(90.0, fullWeightSummary.maxWeightKg!!, 1e-9)
        assertEquals(2, fullWeightSummary.sessionCount)
    }

    @Test
    fun perSideSetComparesPeakPerSideAndDoublesVolumeWhileCountingOneSet() {
        val sessions = listOf(
            weightedSession(
                id = 1L,
                finishedAtMillis = 1_000L,
                method = WeightRecordingMethod.TOTAL_WEIGHT,
                isPerSideSet = true,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 10), 11L)),
            ),
            weightedSession(
                id = 2L,
                finishedAtMillis = 2_000L,
                method = WeightRecordingMethod.TOTAL_WEIGHT,
                isPerSideSet = true,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(25.0, 10), 21L)),
            ),
        )

        val history = calculateExercisePersonalRecords(sessions)
        val s2 = history.sessionRecords(2L).single()
        assertEquals(1, s2.setCount)
        assertEquals(25.0, s2.newRecords.single { it.metric == PersonalRecordMetric.MAX_WEIGHT }.value, 1e-9)
        assertEquals(500.0, s2.newRecords.single { it.metric == PersonalRecordMetric.MAX_SET_TONNAGE }.value, 1e-9)
        assertEquals(500.0, s2.newRecords.single { it.metric == PersonalRecordMetric.SESSION_VOLUME }.value, 1e-9)
        assertEquals(500.0, s2.sessionVolume, 1e-9)
    }

    @Test
    fun collapsesDuplicateCompatibleSlotsInOneSessionOrderIndependently() {
        val snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        )
        val baseline = weightedSession(
            id = 1L,
            finishedAtMillis = 1_000L,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(80.0, 5), 11L)),
        )
        val slotA = WorkoutExercise(
            id = 201L,
            name = "Жим",
            catalogExerciseId = "bench",
            catalogVariantId = "bench:base",
            type = ExerciseType.WEIGHT_AND_REPS,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(85.0, 5), 21L)),
            snapshot = snapshot,
        )
        val slotB = WorkoutExercise(
            id = 202L,
            name = "Жим",
            catalogExerciseId = "bench",
            catalogVariantId = "bench:base",
            type = ExerciseType.WEIGHT_AND_REPS,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(90.0, 5), 22L)),
            snapshot = snapshot,
        )
        val sessionAB = WorkoutSession(WorkoutSummary(2L, "P", "D", 2_000L), listOf(slotA, slotB))
        val sessionBA = WorkoutSession(WorkoutSummary(2L, "P", "D", 2_000L), listOf(slotB, slotA))

        val ab = calculateExercisePersonalRecords(listOf(baseline, sessionAB)).sessionRecords(2L).single()
        val ba = calculateExercisePersonalRecords(listOf(baseline, sessionBA)).sessionRecords(2L).single()

        assertEquals(2, ab.setCount)
        assertEquals(875.0, ab.sessionVolume, 1e-9)
        assertEquals(ab.sessionVolume, ba.sessionVolume, 1e-9)
        assertEquals(90.0, ab.newRecords.single { it.metric == PersonalRecordMetric.MAX_WEIGHT }.value, 1e-9)
        assertEquals(90.0, ba.newRecords.single { it.metric == PersonalRecordMetric.MAX_WEIGHT }.value, 1e-9)
    }

    @Test
    fun canonicalWeightKeyIgnoresNegativeZeroAndTinyFloatingNoiseAndDynamicRecalcRemovesDeletedPr() {
        val sessions = listOf(
            // Deliberately unsorted input
            weightedSession(
                id = 2L,
                finishedAtMillis = 2_000L,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(80.0 + 1e-12, 6), 21L)),
            ),
            weightedSession(
                id = 1L,
                finishedAtMillis = 1_000L,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(80.0, 5), 11L)),
            ),
            // Session with zero valid sets is ignored
            weightedSession(id = 3L, finishedAtMillis = 3_000L, sets = emptyList()),
        )

        val full = calculateExercisePersonalRecords(sessions)
        val s2 = full.sessionRecords(2L).single()
        assertTrue(s2.matchedRecords.any { it.metric == PersonalRecordMetric.MAX_WEIGHT })
        assertTrue(s2.newRecords.any { it.metric == PersonalRecordMetric.MAX_REPS_AT_WEIGHT && it.value == 6.0 })
        assertTrue(full.sessionRecords(3L).isEmpty())

        // After deleting session 2, session 1 is the sole holder and rep-max for 6 vanishes
        val afterDelete = calculateExercisePersonalRecords(listOf(sessions[1]))
        val summary = afterDelete.variantSummary(
            ExerciseRecordQuery("bench", "bench:base", ExerciseType.WEIGHT_AND_REPS, WeightRecordingMethod.TOTAL_WEIGHT),
        )!!
        assertEquals(listOf(5), summary.repMaxTable.map { it.repetitions })
    }
}
