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

    @Test
    fun muscleFrequencyCountsSameDayBothRolesAsOneEachAndOneTotalWithPrimaryPriorityWithinSet() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    // CHEST primary + assisting in same set -> only primary counts
                    exercise(
                        id = 1L,
                        name = "Жим лёжа",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.PECTORALIS_MAJOR),
                            assisting = setOf(MuscleId.PECTORALIS_MAJOR_CLAVICULAR, MuscleId.TRICEPS),
                        ),
                    ),
                    // Different exercise on the same day where CHEST is assisting
                    exercise(
                        id = 2L,
                        name = "Пуловер",
                        sets = weightSets(2),
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.LATISSIMUS_DORSI),
                            assisting = setOf(MuscleId.CHEST),
                        ),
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

        val byZone = summary.muscleFrequencies.associateBy { it.zone }
        val chest = requireNotNull(byZone[MuscleMapZone.CHEST])
        assertEquals(1, chest.directDays)
        assertEquals(1, chest.assistingDays)
        assertEquals(1, chest.totalDays)

        val triceps = requireNotNull(byZone[MuscleMapZone.TRICEPS])
        assertEquals(0, triceps.directDays)
        assertEquals(1, triceps.assistingDays)
        assertEquals(1, triceps.totalDays)
        assertNull(triceps.daysSinceLastDirectLoad)
    }

    @Test
    fun assistingLoadThisWeekDoesNotResetDirectRecencyFromPreviousWeek() {
        val lastWeekDirectDate = weekStart.minusDays(5) // Wednesday of previous week
        val currentWeekToday = weekStart.plusDays(2) // Wednesday of current week
        val workouts = listOf(
            session(
                id = 1L,
                date = lastWeekDirectDate,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Разгибания на трицепс",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.TRICEPS)),
                    ),
                ),
            ),
            session(
                id = 2L,
                date = weekStart.plusDays(1), // Tuesday of current week
                exercises = listOf(
                    exercise(
                        id = 2L,
                        name = "Жим лёжа",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.CHEST),
                            assisting = setOf(MuscleId.TRICEPS),
                        ),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = currentWeekToday,
            zoneId = utc,
        )

        val triceps = requireNotNull(summary.muscleFrequencies.find { it.zone == MuscleMapZone.TRICEPS })
        assertEquals(0, triceps.directDays)
        assertEquals(1, triceps.assistingDays)
        assertEquals(1, triceps.totalDays)
        assertEquals(lastWeekDirectDate, triceps.lastDirectLoadDate)
        assertEquals(7, triceps.daysSinceLastDirectLoad)
    }

    @Test
    fun pastWeekRecencyUsesSundayCutoffAndIgnoresNewerCurrentWeekDirectLoad() {
        val pastWeekStart = weekStart.minusWeeks(1) // 2026-04-06 (Mon)
        val pastWeekSunday = pastWeekStart.plusDays(6) // 2026-04-12 (Sun)
        val pastWeekDirectDate = pastWeekStart.plusDays(2) // 2026-04-08 (Wed)
        val workouts = listOf(
            session(
                id = 1L,
                date = pastWeekDirectDate,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Жим лёжа",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                    ),
                ),
            ),
            // Newer direct load in current week (after pastWeekSunday)
            session(
                id = 2L,
                date = weekStart.plusDays(1), // 2026-04-14
                exercises = listOf(
                    exercise(
                        id = 2L,
                        name = "Жим гантелей",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = pastWeekStart,
            today = weekStart.plusDays(3), // 2026-04-16
            zoneId = utc,
        )

        assertFalse(summary.isCurrentWeek)
        val chest = requireNotNull(summary.muscleFrequencies.find { it.zone == MuscleMapZone.CHEST })
        assertEquals(pastWeekDirectDate, chest.lastDirectLoadDate)
        assertEquals(4, chest.daysSinceLastDirectLoad) // 2026-04-12 - 2026-04-08 = 4 days
        assertEquals(pastWeekSunday, summary.weekEnd)
    }

    @Test
    fun assistingOnlySetsWithoutPrimaryPreserveMuscleFrequencyWhileOmittingZonePercentages() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Упражнение без основной группы",
                        sets = weightSets(2),
                        muscles = MuscleMarkup(assisting = setOf(MuscleId.TRICEPS, MuscleId.SHOULDERS)),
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

        assertEquals(0, summary.totalZoneSets)
        assertEquals(2, summary.unmarkedPrimarySets)
        assertTrue(summary.zoneShares.all { it.percent == null })

        val byZone = summary.muscleFrequencies.associateBy { it.zone }
        val triceps = requireNotNull(byZone[MuscleMapZone.TRICEPS])
        assertEquals(0, triceps.directDays)
        assertEquals(1, triceps.assistingDays)
        assertEquals(1, triceps.totalDays)
        assertNull(triceps.lastDirectLoadDate)
        assertNull(triceps.daysSinceLastDirectLoad)

        val shoulders = requireNotNull(byZone[MuscleMapZone.SHOULDERS])
        assertEquals(0, shoulders.directDays)
        assertEquals(1, shoulders.assistingDays)
        assertEquals(1, shoulders.totalDays)
        assertNull(shoulders.daysSinceLastDirectLoad)
    }

    @Test
    fun dailyActivitySumsMultipleWorkoutsOnSameDayIncludingDistanceAndMultiMuscleOncePerSet() {
        val pastToday = LocalDate.of(2026, 4, 22) // Next week -> weekStart is a completed past week
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart, // Monday, workout 1
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Жим лёжа",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.CHEST, MuscleId.TRICEPS),
                            assisting = setOf(MuscleId.SHOULDERS),
                        ),
                        primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                    ),
                ),
            ),
            session(
                id = 2L,
                date = weekStart, // Monday, workout 2
                exercises = listOf(
                    exercise(
                        id = 2L,
                        name = "Бег",
                        type = ExerciseType.DISTANCE,
                        sets = distanceSets(2),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                    ),
                ),
            ),
            session(
                id = 3L,
                date = weekStart.plusDays(2), // Wednesday
                exercises = listOf(exercise(id = 3L, sets = weightSets(4))),
            ),
            session(
                id = 4L,
                date = weekStart.plusDays(4), // Friday
                exercises = listOf(exercise(id = 4L, sets = weightSets(1))),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = pastToday,
            zoneId = utc,
        )

        val activity = summary.dailyActivity
        assertEquals(7, activity.days.size)
        assertEquals(listOf(5, 0, 4, 0, 1, 0, 0), activity.days.map { it.loggedSets })
        assertTrue(activity.days.none { it.isFuture })
        assertEquals(3, activity.trainingDaysCount)
        assertEquals(4, activity.restDaysCount)
    }

    @Test
    fun dailyActivityExcludesFutureDaysOfCurrentWeekFromBarsAndCounters() {
        val wednesday = weekStart.plusDays(2) // 2026-04-15 (Wednesday)
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart, // Monday
                exercises = listOf(exercise(id = 1L, sets = weightSets(3))),
            ),
            session(
                id = 2L,
                date = wednesday, // Wednesday
                exercises = listOf(exercise(id = 2L, sets = weightSets(2))),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = wednesday,
            zoneId = utc,
        )

        val activity = summary.dailyActivity
        assertEquals(7, activity.days.size)
        assertEquals(listOf(3, 0, 2, 0, 0, 0, 0), activity.days.map { it.loggedSets })
        assertEquals(
            listOf(false, false, false, true, true, true, true),
            activity.days.map { it.isFuture },
        )
        assertEquals(2, activity.trainingDaysCount)
        assertEquals(1, activity.restDaysCount)
    }

    @Test
    fun distanceOnlyWeekStillPopulatesDailyActivityAndCounters() {
        val pastToday = LocalDate.of(2026, 4, 22)
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart.plusDays(1), // Tuesday
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Бег",
                        type = ExerciseType.DISTANCE,
                        sets = distanceSets(4),
                    ),
                ),
            ),
        )

        val summary = calculateWeeklyBalanceSummary(
            completedWorkouts = workouts,
            weekStart = weekStart,
            today = pastToday,
            zoneId = utc,
        )

        assertTrue(summary.isDistanceOnly)
        assertEquals(listOf(0, 4, 0, 0, 0, 0, 0), summary.dailyActivity.days.map { it.loggedSets })
        assertEquals(1, summary.dailyActivity.trainingDaysCount)
        assertEquals(6, summary.dailyActivity.restDaysCount)
    }

    @Test
    fun muscleFrequenciesIncludeAllZonesWithHistoricalRecencyRollbackAndUntouchedOmittedRecency() {
        val twoWeeksAgo = weekStart.minusDays(10)
        val lastWeek = weekStart.minusDays(3)
        val currentWorkout = session(
            id = 3L,
            date = weekStart.plusDays(1),
            exercises = listOf(
                exercise(
                    id = 3L,
                    name = "Жим лёжа",
                    sets = weightSets(3),
                    muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                ),
            ),
        )
        val priorWorkouts = listOf(
            session(
                id = 1L,
                date = twoWeeksAgo,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Жим лёжа раньше",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                    ),
                ),
            ),
            session(
                id = 2L,
                date = lastWeek,
                exercises = listOf(
                    exercise(
                        id = 2L,
                        name = "Приседания",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                    ),
                ),
            ),
        )

        val summaryWithCurrent = calculateWeeklyBalanceSummary(
            completedWorkouts = priorWorkouts + currentWorkout,
            weekStart = weekStart,
            today = today,
            zoneId = utc,
        )

        assertEquals(MuscleMapZone.entries.size, summaryWithCurrent.muscleFrequencies.size)
        val byZone = summaryWithCurrent.muscleFrequencies.associateBy { it.zone }

        // Active this week first
        assertEquals(MuscleMapZone.CHEST, summaryWithCurrent.muscleFrequencies[0].zone)
        // Historical-only group next with 0 weekly days and historical recency
        val quads = requireNotNull(byZone[MuscleMapZone.QUADRICEPS])
        assertEquals(0, quads.directDays)
        assertEquals(0, quads.assistingDays)
        assertEquals(0, quads.totalDays)
        assertEquals(lastWeek, quads.lastDirectLoadDate)
        assertEquals(9, quads.daysSinceLastDirectLoad)
        assertEquals(MuscleMapZone.QUADRICEPS, summaryWithCurrent.muscleFrequencies[1].zone)

        // Never directly trained group has null recency
        val calves = requireNotNull(byZone[MuscleMapZone.CALVES])
        assertEquals(0, calves.totalDays)
        assertNull(calves.lastDirectLoadDate)
        assertNull(calves.daysSinceLastDirectLoad)

        // Deleting current week's chest workout rolls chest recency back to twoWeeksAgo instead of vanishing
        val summaryAfterDelete = calculateWeeklyBalanceSummary(
            completedWorkouts = priorWorkouts,
            weekStart = weekStart,
            today = today,
            zoneId = utc,
        )
        val chestAfterDelete = requireNotNull(summaryAfterDelete.muscleFrequencies.find { it.zone == MuscleMapZone.CHEST })
        assertEquals(0, chestAfterDelete.totalDays)
        assertEquals(twoWeeksAgo, chestAfterDelete.lastDirectLoadDate)
        assertEquals(16, chestAfterDelete.daysSinceLastDirectLoad)
    }

    @Test
    fun muscleFrequencySuppressesHierarchicalOverlapBetweenBackUpperTrapsAndLowerBackInSameSet() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    // BACK primary + UPPER_TRAPS / LOWER_BACK assisting -> assisting suppressed
                    exercise(
                        id = 1L,
                        name = "Тяга в наклоне",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.BACK),
                            assisting = setOf(MuscleId.TRAPEZIUS_UPPER, MuscleId.LOWER_BACK, MuscleId.BICEPS),
                        ),
                    ),
                ),
            ),
            session(
                id = 2L,
                date = weekStart.plusDays(1),
                exercises = listOf(
                    // UPPER_TRAPS primary + BACK assisting -> BACK assisting suppressed
                    exercise(
                        id = 2L,
                        name = "Шраги",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.TRAPEZIUS_UPPER),
                            assisting = setOf(MuscleId.BACK),
                        ),
                    ),
                    // LOWER_BACK primary + BACK assisting -> BACK assisting suppressed
                    exercise(
                        id = 3L,
                        name = "Гиперэкстензия",
                        sets = weightSets(3),
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.LOWER_BACK),
                            assisting = setOf(MuscleId.BACK),
                        ),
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
        val byZone = summary.muscleFrequencies.associateBy { it.zone }

        val back = requireNotNull(byZone[MuscleMapZone.BACK])
        assertEquals(1, back.directDays)
        assertEquals(0, back.assistingDays)
        assertEquals(1, back.totalDays)

        val upperTraps = requireNotNull(byZone[MuscleMapZone.UPPER_TRAPS])
        assertEquals(1, upperTraps.directDays)
        assertEquals(0, upperTraps.assistingDays)
        assertEquals(1, upperTraps.totalDays)

        val lowerBack = requireNotNull(byZone[MuscleMapZone.LOWER_BACK])
        assertEquals(1, lowerBack.directDays)
        assertEquals(0, lowerBack.assistingDays)
        assertEquals(1, lowerBack.totalDays)

        // Unrelated assisting muscle (BICEPS) is still counted
        val biceps = requireNotNull(byZone[MuscleMapZone.BICEPS])
        assertEquals(0, biceps.directDays)
        assertEquals(1, biceps.assistingDays)
        assertEquals(1, biceps.totalDays)
    }

    @Test
    fun neckPrimarySetsCountTowardUpperBodyZoneAndNotUnmarkedPrimary() {
        val workouts = listOf(
            session(
                id = 1L,
                date = weekStart,
                exercises = listOf(
                    exercise(
                        id = 1L,
                        name = "Сгибания шеи",
                        sets = weightSets(2),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.NECK_FLEXORS)),
                    ),
                    exercise(
                        id = 2L,
                        name = "Разгибания шеи",
                        sets = weightSets(2),
                        muscles = MuscleMarkup(primary = setOf(MuscleId.NECK)),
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
        assertEquals(0, summary.unmarkedPrimarySets)
        val upper = summary.zoneShares.first { it.zone == BodyZone.UPPER }
        assertEquals(4, upper.sets)
        assertEquals(100, upper.percent)
    }
}
