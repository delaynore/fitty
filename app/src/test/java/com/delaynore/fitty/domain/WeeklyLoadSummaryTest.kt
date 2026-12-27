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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class WeeklyLoadSummaryTest {
    private val zone: ZoneId = ZoneId.of("Europe/Moscow")

    private fun millis(dateTime: String): Long =
        LocalDateTime.parse(dateTime).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun calculatesAllFourExerciseTypesAndKeepsWorkoutDurationSeparateFromExerciseDuration() {
        val monday = LocalDate.of(2026, 4, 13)
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 1L,
                programName = "Full Body",
                dayName = "Day A",
                startedAtMillis = millis("2026-04-13T10:00:00"),
                finishedAtMillis = millis("2026-04-13T11:15:00"),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 10L,
                    name = "Bench Press",
                    catalogExerciseId = "bench",
                    catalogVariantId = "bench:barbell",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(80.0, 10)),
                        LoggedSet(2, SetResult.WeightAndReps(80.0, 8)),
                    ),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Bench Press",
                        bodyWeightParticipation = BodyWeightParticipation.NONE,
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                        muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                    ),
                ),
                WorkoutExercise(
                    id = 11L,
                    name = "Push-ups",
                    catalogExerciseId = "pushup",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(20))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Push-ups",
                        bodyWeightParticipation = BodyWeightParticipation.FULL,
                        type = ExerciseType.REPS,
                        muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                    ),
                ),
                WorkoutExercise(
                    id = 12L,
                    name = "Plank",
                    catalogExerciseId = "plank",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(90))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Plank",
                        type = ExerciseType.DURATION,
                        muscles = MuscleMarkup(primary = setOf(MuscleId.ABS)),
                    ),
                ),
                WorkoutExercise(
                    id = 13L,
                    name = "Running",
                    catalogExerciseId = "run",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(1500.0))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Running",
                        type = ExerciseType.DISTANCE,
                    ),
                ),
            ),
        )

        val priorMonday = session.copy(summary = session.summary.copy(
            id = 2L,
            startedAtMillis = millis("2026-04-06T10:00:00"),
            finishedAtMillis = millis("2026-04-06T11:15:00"),
        ))
        val priorThursday = session.copy(summary = session.summary.copy(
            id = 3L,
            startedAtMillis = millis("2026-04-09T10:00:00"),
            finishedAtMillis = millis("2026-04-09T11:15:00"),
        ))
        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = listOf(session, priorMonday, priorThursday),
            weekStart = monday,
            today = LocalDate.of(2026, 4, 15),
            zoneId = zone,
            measurements = listOf(
                BodyMeasurementEntry(
                    id = 1L,
                    recordedAtMinuteMillis = millis("2026-04-08T10:00:00"),
                    measurements = listOf(
                        BodyMeasurement(1L, 1L, BuiltInBodyMetrics.BODY_WEIGHT_ID, MeasurementSide.UNSPECIFIED, 80.0),
                    ),
                ),
            ),
        )

        val tonnage = checkNotNull(summary.tonnageComparison)
        assertEquals(3040.0, checkNotNull(tonnage.current.estimated.tonnageKg), 1e-6)
        assertEquals(3, tonnage.current.estimated.totalApplicableSets)
        assertTrue(tonnage.current.estimated.isComplete)
        val previous = checkNotNull(tonnage.previous)
        assertEquals(1440.0, checkNotNull(previous.externalKg), 1e-6)
        assertEquals(1440.0, checkNotNull(previous.estimated.tonnageKg), 1e-6)
        assertTrue(previous.estimated.isLowerBound)
        assertEquals(2, previous.estimated.completeSets)
        assertEquals(3, previous.estimated.totalApplicableSets)

        assertTrue(summary.isCurrentWeek)
        assertEquals(monday, summary.weekStart)
        assertEquals(LocalDate.of(2026, 4, 19), summary.weekEnd)
        assertEquals(1, summary.completedWorkoutsCount)
        assertEquals(75L * 60_000L, summary.totalWorkoutDurationMillis)
        assertEquals(1, summary.workoutsWithDurationCount)
        assertEquals(5, summary.totalLoggedSets)
        assertEquals(18, summary.weightedReps)
        assertEquals(1440.0, checkNotNull(summary.externalTonnageKg), 1e-6)
        assertEquals(20, summary.bodyweightReps)
        assertEquals(90, summary.durationExerciseSeconds)
        assertEquals(1500.0, checkNotNull(summary.distanceMeters), 1e-6)
        assertEquals(4, summary.uniqueExercisesCount)
        assertEquals(1, summary.muscleParticipation.excludedDistanceSets)
        assertEquals(0, summary.muscleParticipation.unmarkedSets)
        assertEquals(3, summary.muscleParticipation.countForAnatomical(MuscleId.CHEST).primarySets)
        assertEquals(1, summary.muscleParticipation.countForAnatomical(MuscleId.ABS).primarySets)
    }

    @Test
    fun perSideSetCountsAsOneSetInTotalsAndMusclesAndDoublesVolume() {
        val monday = LocalDate.of(2026, 4, 13)
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 2L,
                programName = "Legs",
                dayName = "Day B",
                finishedAtMillis = millis("2026-04-14T18:00:00"),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 20L,
                    name = "Dumbbell Row",
                    catalogExerciseId = "db_row",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 10))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Dumbbell Row",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                        isPerSideSet = true,
                        muscles = MuscleMarkup(primary = setOf(MuscleId.LATISSIMUS_DORSI)),
                    ),
                ),
                WorkoutExercise(
                    id = 21L,
                    name = "Single-leg Squat",
                    catalogExerciseId = "pistol",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(8))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Single-leg Squat",
                        type = ExerciseType.REPS,
                        isPerSideSet = true,
                        muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                    ),
                ),
                WorkoutExercise(
                    id = 22L,
                    name = "Side Plank",
                    catalogExerciseId = "side_plank",
                    type = ExerciseType.DURATION,
                    sets = listOf(LoggedSet(1, SetResult.Duration(45))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Side Plank",
                        type = ExerciseType.DURATION,
                        isPerSideSet = true,
                        muscles = MuscleMarkup(primary = setOf(MuscleId.ABS)),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = listOf(session),
            weekStart = monday,
            today = LocalDate.of(2026, 4, 20),
            zoneId = zone,
        )

        assertFalse(summary.isCurrentWeek)
        assertEquals(3, summary.totalLoggedSets)
        assertEquals(20, summary.weightedReps)
        assertEquals(400.0, checkNotNull(summary.externalTonnageKg), 1e-6)
        assertEquals(16, summary.bodyweightReps)
        assertEquals(90, summary.durationExerciseSeconds)
        assertEquals(1, summary.muscleParticipation.countForAnatomical(MuscleId.LATISSIMUS_DORSI).primarySets)
        assertEquals(1, summary.muscleParticipation.countForAnatomical(MuscleId.QUADRICEPS).primarySets)
        assertEquals(1, summary.muscleParticipation.countForAnatomical(MuscleId.ABS).primarySets)
    }

    @Test
    fun excludesAssistanceFromExternalTonnageWhileCountingReps() {
        val monday = LocalDate.of(2026, 4, 13)
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 3L,
                programName = "Pull",
                dayName = "Pull Day",
                finishedAtMillis = millis("2026-04-15T12:00:00"),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 30L,
                    name = "Assisted Pull-up",
                    catalogExerciseId = "assisted_pullup",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(25.0, 12))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Assisted Pull-up",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
                        muscles = MuscleMarkup(primary = setOf(MuscleId.LATISSIMUS_DORSI)),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = listOf(session),
            weekStart = monday,
            today = LocalDate.of(2026, 4, 16),
            zoneId = zone,
        )

        assertEquals(12, summary.weightedReps)
        assertNull(summary.externalTonnageKg)
        assertNull(summary.bodyweightReps)
        assertNull(summary.durationExerciseSeconds)
        assertNull(summary.distanceMeters)
    }

    @Test
    fun routesUnmarkedToUnmarkedGroupAssistingOnlyToAssistingAndExcludesDistance() {
        val monday = LocalDate.of(2026, 4, 13)
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 4L,
                programName = "Mix",
                dayName = "Day M",
                finishedAtMillis = millis("2026-04-16T09:00:00"),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 40L,
                    name = "Custom Mystery",
                    catalogExerciseId = "deleted_custom",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(10))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Custom Mystery",
                        type = ExerciseType.REPS,
                        muscles = MuscleMarkup.EMPTY,
                    ),
                ),
                WorkoutExercise(
                    id = 41L,
                    name = "Assisting Only",
                    catalogExerciseId = "assist_only",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(15))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Assisting Only",
                        type = ExerciseType.REPS,
                        muscles = MuscleMarkup(assisting = setOf(MuscleId.TRICEPS)),
                    ),
                ),
                WorkoutExercise(
                    id = 42L,
                    name = "Swim",
                    catalogExerciseId = "swim",
                    type = ExerciseType.DISTANCE,
                    sets = listOf(LoggedSet(1, SetResult.Distance(500.0))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Swim",
                        type = ExerciseType.DISTANCE,
                        muscles = MuscleMarkup.EMPTY,
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = listOf(session),
            weekStart = monday,
            today = LocalDate.of(2026, 4, 19),
            zoneId = zone,
        )

        assertEquals(3, summary.totalLoggedSets)
        assertEquals(1, summary.muscleParticipation.unmarkedSets)
        assertEquals(1, summary.muscleParticipation.excludedDistanceSets)
        assertEquals(1, summary.muscleParticipation.countForAnatomical(MuscleId.TRICEPS).assistingSets)
        assertEquals(0, summary.muscleParticipation.countForAnatomical(MuscleId.TRICEPS).primarySets)
    }

    @Test
    fun countsUniqueExercisesByCanonicalIdAndExcludesEmptyWorkoutsAndPreservesWeekVariants() {
        val monday = LocalDate.of(2026, 4, 13)
        val heavySession = WorkoutSession(
            summary = WorkoutSummary(
                id = 5L,
                programName = "Upper/Lower",
                dayName = "Upper",
                finishedAtMillis = millis("2026-04-13T18:00:00"),
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 50L,
                    name = "Bench (Barbell)",
                    catalogExerciseId = "bench",
                    catalogVariantId = "bench:barbell",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(100.0, 5))),
                ),
                WorkoutExercise(
                    id = 51L,
                    name = "Empty Exercise",
                    catalogExerciseId = "unused_ex",
                    type = ExerciseType.REPS,
                    sets = emptyList(),
                ),
            ),
        )
        val lightLightenedSession = WorkoutSession(
            summary = WorkoutSummary(
                id = 6L,
                programName = "Upper/Lower",
                dayName = "Upper Light",
                finishedAtMillis = millis("2026-04-19T23:55:00"),
                weekVariant = WeekVariant.LIGHT,
                isLightened = true,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 60L,
                    name = "Bench (Dumbbell)",
                    catalogExerciseId = "bench",
                    catalogVariantId = "bench:dumbbell",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(30.0, 10))),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Bench",
                        variantName = "Dumbbell",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                    ),
                ),
            ),
        )
        val emptyCompletedSession = WorkoutSession(
            summary = WorkoutSummary(
                id = 7L,
                programName = "Oops",
                dayName = "Deleted Sets",
                finishedAtMillis = millis("2026-04-15T10:00:00"),
            ),
            exercises = emptyList(),
        )
        val nextWeekSession = WorkoutSession(
            summary = WorkoutSummary(
                id = 8L,
                programName = "Next",
                dayName = "Monday Next",
                finishedAtMillis = millis("2026-04-20T00:05:00"),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 80L,
                    name = "Squat",
                    catalogExerciseId = "squat",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(120.0, 5))),
                ),
            ),
        )

        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = listOf(heavySession, lightLightenedSession, emptyCompletedSession, nextWeekSession),
            weekStart = monday,
            today = LocalDate.of(2026, 4, 19),
            zoneId = zone,
        )

        assertEquals(2, summary.completedWorkoutsCount)
        assertEquals(1, summary.uniqueExercisesCount)
        // Heavy: 100*5 = 500; Light lightened (actual work, no adjustments, dumbbell * 2): 30*2*10 = 600
        assertEquals(1100.0, checkNotNull(summary.externalTonnageKg), 1e-6)
        assertEquals(2, summary.workouts.size)
        val heavyEntry = summary.workouts.first { it.sessionId == 5L }
        val lightEntry = summary.workouts.first { it.sessionId == 6L }
        assertEquals(WeekVariant.HEAVY, heavyEntry.weekVariant)
        assertFalse(heavyEntry.isLightened)
        assertEquals(WeekVariant.LIGHT, lightEntry.weekVariant)
        assertTrue(lightEntry.isLightened)
    }

    @Test
    fun excludesFutureDaysInCurrentIncompleteWeek() {
        val monday = LocalDate.of(2026, 4, 13)
        val today = LocalDate.of(2026, 4, 15)
        val pastSession = WorkoutSession(
            summary = WorkoutSummary(
                id = 9L,
                programName = "P",
                dayName = "Today",
                finishedAtMillis = millis("2026-04-15T20:00:00"),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 90L,
                    name = "Pull-ups",
                    catalogExerciseId = "pullup",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(10))),
                ),
            ),
        )
        val futureSession = WorkoutSession(
            summary = WorkoutSummary(
                id = 10L,
                programName = "P",
                dayName = "Tomorrow",
                finishedAtMillis = millis("2026-04-16T08:00:00"),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 100L,
                    name = "Dips",
                    catalogExerciseId = "dips",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(15))),
                ),
            ),
        )

        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = listOf(pastSession, futureSession),
            weekStart = monday,
            today = today,
            zoneId = zone,
        )

        assertTrue(summary.isCurrentWeek)
        assertEquals(1, summary.completedWorkoutsCount)
        assertEquals(10, summary.bodyweightReps)
    }

    @Test
    fun normalizesLegacyExerciseNamesWithYoAndIsolatesCatalogNamespace() {
        val monday = LocalDate.of(2026, 4, 13)
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 11L,
                programName = "P",
                dayName = "Day",
                finishedAtMillis = millis("2026-04-14T10:00:00"),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 110L,
                    name = "  Жим Лёжа  ",
                    catalogExerciseId = null,
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(10))),
                ),
                WorkoutExercise(
                    id = 111L,
                    name = "жим лежа",
                    catalogExerciseId = null,
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(12))),
                ),
                WorkoutExercise(
                    id = 112L,
                    name = "Custom Bench",
                    catalogExerciseId = "bench",
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(8))),
                ),
                WorkoutExercise(
                    id = 113L,
                    name = "bench",
                    catalogExerciseId = null,
                    type = ExerciseType.REPS,
                    sets = listOf(LoggedSet(1, SetResult.Reps(6))),
                ),
            ),
        )

        val summary = calculateWeeklyLoadSummary(
            completedWorkouts = listOf(session),
            weekStart = monday,
            today = LocalDate.of(2026, 4, 15),
            zoneId = zone,
        )

        // "Жим Лёжа" & "жим лежа" collapse to 1 legacy key; id:"bench" & name:"bench" stay distinct
        assertEquals(3, summary.uniqueExercisesCount)
    }

    @Test
    fun formatsWeeklyRangeAndDurationsAndDistances() {
        assertEquals("13–19 апр", formatWeeklyRangeLabel(LocalDate.of(2026, 4, 13)))
        assertEquals("27 апр – 3 мая", formatWeeklyRangeLabel(LocalDate.of(2026, 4, 27)))
        assertEquals("28 дек – 3 янв", formatWeeklyRangeLabel(LocalDate.of(2026, 12, 28)))
        assertEquals(listOf("1" to "ч", "15" to "мин"), formatTotalWorkoutDurationPairs(75L * 60_000L))
        assertEquals(listOf("45" to "мин"), formatTotalWorkoutDurationPairs(45L * 60_000L))
        assertEquals(listOf("2" to "ч"), formatTotalWorkoutDurationPairs(120L * 60_000L))
        assertEquals(listOf("< 1" to "мин"), formatTotalWorkoutDurationPairs(30_000L))
        assertEquals("1 ч 15 мин", formatTotalWorkoutDuration(75L * 60_000L))
        assertEquals("45 мин", formatTotalWorkoutDuration(45L * 60_000L))
        assertEquals("2 ч", formatTotalWorkoutDuration(120L * 60_000L))
        assertEquals("< 1 мин", formatTotalWorkoutDuration(30_000L))
        assertEquals("800" to "м", formatWeeklyDistance(800.0))
        assertEquals("1,5" to "км", formatWeeklyDistance(1500.0))
    }
}
