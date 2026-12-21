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
import java.time.ZoneId

class WeeklyBalanceModelTest {
    private val utc: ZoneId = ZoneId.of("UTC")
    private val weekStart: LocalDate = LocalDate.of(2026, 4, 13) // Monday
    private val today: LocalDate = LocalDate.of(2026, 4, 19) // Sunday

    private fun epochMillis(date: LocalDate): Long =
        date.atTime(12, 0).atZone(utc).toInstant().toEpochMilli()

    private fun weightSets(count: Int): List<LoggedSet> =
        (1..count).map { LoggedSet(it, SetResult.WeightAndReps(60.0, 10)) }

    private fun distanceSets(count: Int): List<LoggedSet> =
        (1..count).map { LoggedSet(it, SetResult.Distance(1000.0)) }

    private fun exercise(
        id: Long = 1L,
        name: String = "Упражнение",
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        sets: List<LoggedSet> = weightSets(1),
        muscles: MuscleMarkup = MuscleMarkup.EMPTY,
        primaryMovement: MovementSelection? = null,
        additionalMovements: Set<MovementSelection> = emptySet(),
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        type = type,
        sets = sets,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            type = type,
            muscles = muscles,
            primaryMovement = primaryMovement,
            additionalMovements = additionalMovements,
        ),
    )

    private fun session(
        id: Long,
        date: LocalDate,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День $id",
            finishedAtMillis = epochMillis(date),
        ),
        exercises = exercises,
    )

    @Test
    fun emptyWeekReturnsEmptySummary() {
        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = emptyList(),
            weekStart = weekStart,
            today = today,
            zoneId = utc,
        )

        assertTrue(summary.isEmpty)
        assertFalse(summary.isDistanceOnly)
        assertEquals(0, summary.completedWorkoutsCount)
        assertEquals(0, summary.totalZoneSets)
        assertEquals(0, summary.unmarkedPrimarySets)
        assertEquals(3, summary.zoneShares.size)
        assertTrue(summary.zoneShares.all { it.sets == 0 && it.percent == null })
        assertFalse(summary.pressPull.hasData)
        assertNull(summary.pressPull.pressPercent)
        assertNull(summary.pressPull.pullPercent)
    }

    @Test
    fun bodyZonesCountPrimarySetsAndDeduplicateMultiZoneSetDeterministically() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Жим лёжа",
                        sets = weightSets(4),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                    ),
                    exercise(
                        id = 2L,
                        name = "Приседания",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                    ),
                    exercise(
                        id = 3L,
                        name = "Скручивания",
                        sets = weightSets(2),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.ABS)),
                    ),
                    // Multi-zone primary set: UPPER + LOWER tie -> deterministically assigned to UPPER once
                    exercise(
                        id = 4L,
                        name = "Комбо",
                        sets = weightSets(1),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.SHOULDERS, MuscleId.GLUTES)),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = today,
            zoneId = utc,
        )

        assertFalse(summary.isEmpty)
        assertEquals(10, summary.totalZoneSets)
        assertEquals(0, summary.unmarkedPrimarySets)

        val byZone = summary.zoneShares.associateBy { it.zone }
        assertEquals(5, byZone[BodyZone.UPPER]?.sets)
        assertEquals(50, byZone[BodyZone.UPPER]?.percent)
        assertEquals(3, byZone[BodyZone.LOWER]?.sets)
        assertEquals(30, byZone[BodyZone.LOWER]?.percent)
        assertEquals(2, byZone[BodyZone.CORE]?.sets)
        assertEquals(20, byZone[BodyZone.CORE]?.percent)
    }

    @Test
    fun unmarkedPrimaryAndAssistingOnlyAreExcludedFromZoneDenominatorAndDistanceIsExcludedFromBoth() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Жим лёжа",
                        sets = weightSets(4),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                    ),
                    exercise(
                        id = 2L,
                        name = "Без разметки",
                        sets = weightSets(2),
                        muscles = MuscleMarkup.EMPTY,
                    ),
                    exercise(
                        id = 3L,
                        name = "Только вспомогательная",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(assisting = setOf(MuscleId.TRICEPS)),
                    ),
                    exercise(
                        id = 4L,
                        name = "Бег",
                        type = ExerciseType.DISTANCE,
                        sets = distanceSets(5),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = today,
            zoneId = utc,
        )

        assertEquals(4, summary.totalZoneSets)
        assertEquals(5, summary.unmarkedPrimarySets)
        val byZone = summary.zoneShares.associateBy { it.zone }
        assertEquals(4, byZone[BodyZone.UPPER]?.sets)
        assertEquals(100, byZone[BodyZone.UPPER]?.percent)
        assertEquals(0, byZone[BodyZone.LOWER]?.sets)
        assertEquals(0, byZone[BodyZone.LOWER]?.percent)
    }

    @Test
    fun pressPullCountsOnlyPrimaryPressAndPullAndExcludesDeadliftLegPressAndThrusterAdditionalPress() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Жим лёжа",
                        sets = weightSets(3),
                        primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                    ),
                    exercise(
                        id = 2L,
                        name = "Армейский жим",
                        sets = weightSets(1),
                        primaryMovement = MovementSelection.Specific(Movement.VERTICAL_PRESS),
                    ),
                    exercise(
                        id = 3L,
                        name = "Подтягивания",
                        sets = weightSets(4),
                        primaryMovement = MovementSelection.Specific(Movement.VERTICAL_PULL),
                    ),
                    exercise(
                        id = 4L,
                        name = "Становая тяга",
                        sets = weightSets(5),
                        primaryMovement = MovementSelection.Specific(Movement.HIP_HINGE),
                    ),
                    exercise(
                        id = 5L,
                        name = "Жим ногами",
                        sets = weightSets(4),
                        primaryMovement = MovementSelection.Specific(Movement.LEG_PRESS),
                    ),
                    exercise(
                        id = 6L,
                        name = "Трастер",
                        sets = weightSets(3),
                        primaryMovement = MovementSelection.Specific(Movement.SQUAT),
                        additionalMovements = setOf(MovementSelection.Specific(Movement.VERTICAL_PRESS)),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = today,
            zoneId = utc,
        )

        assertEquals(4, summary.pressPull.pressSets)
        assertEquals(4, summary.pressPull.pullSets)
        assertEquals(50, summary.pressPull.pressPercent)
        assertEquals(50, summary.pressPull.pullPercent)
    }

    @Test
    fun distanceOnlyWeekMarksDistanceOnlyAndOmitsPercentages() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Бег",
                        type = ExerciseType.DISTANCE,
                        sets = distanceSets(3),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                        primaryMovement = MovementSelection.Specific(Movement.RUNNING),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = today,
            zoneId = utc,
        )

        assertFalse(summary.isEmpty)
        assertTrue(summary.isDistanceOnly)
        assertEquals(0, summary.totalZoneSets)
        assertEquals(0, summary.unmarkedPrimarySets)
        assertTrue(summary.zoneShares.all { it.percent == null })
        assertFalse(summary.pressPull.hasData)
    }

    @Test
    fun unmarkedPrimaryWithPressPullKeepsMovementBalanceWithoutZonePercentages() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Жим без мышц",
                        sets = weightSets(3),
                        muscles = MuscleMarkup.EMPTY,
                        primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                    ),
                    exercise(
                        id = 2L,
                        name = "Тяга без мышц",
                        sets = weightSets(1),
                        muscles = MuscleMarkup.EMPTY,
                        primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PULL),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = today,
            zoneId = utc,
        )

        assertFalse(summary.isEmpty)
        assertFalse(summary.isDistanceOnly)
        assertEquals(0, summary.totalZoneSets)
        assertEquals(4, summary.unmarkedPrimarySets)
        assertTrue(summary.zoneShares.all { it.percent == null })
        assertEquals(3, summary.pressPull.pressSets)
        assertEquals(1, summary.pressPull.pullSets)
        assertEquals(75, summary.pressPull.pressPercent)
        assertEquals(25, summary.pressPull.pullPercent)
    }
}
