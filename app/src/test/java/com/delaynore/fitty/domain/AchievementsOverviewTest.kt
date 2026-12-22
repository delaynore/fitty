package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AchievementsOverviewTest {
    private val utc: ZoneId = ZoneId.of("UTC")

    private fun millis(date: LocalDate, hour: Int = 18, minute: Int = 0): Long =
        ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, minute, 0, 0, utc)
            .toInstant()
            .toEpochMilli()

    private fun benchExercise(
        id: Long,
        sets: List<Pair<Double, Int>>,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Жим штанги лёжа",
        catalogExerciseId = "barbell-bench-press",
        catalogVariantId = "barbell-bench-press:base",
        type = ExerciseType.WEIGHT_AND_REPS,
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим штанги лёжа",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        ),
        sets = sets.mapIndexed { index, (w, r) ->
            LoggedSet(
                position = index + 1,
                result = SetResult.WeightAndReps(w, r),
                id = id * 100 + index + 1,
            )
        },
    )

    private fun session(
        id: Long,
        date: LocalDate,
        exercises: List<WorkoutExercise>,
        hour: Int = 18,
    ): WorkoutSession {
        val finishedAt = millis(date, hour)
        return WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "Силовая",
                dayName = "День $id",
                startedAtMillis = finishedAt - 45 * 60_000L,
                finishedAtMillis = finishedAt,
            ),
            exercises = exercises,
        )
    }

    @Test
    fun emptyHistoryReturnsEmptyOverviewAndNullTileSummary() {
        val overview = buildAchievementsOverview(
            completed = emptyList(),
            selectedWeekStart = LocalDate.of(2025, 1, 6),
            today = LocalDate.of(2025, 1, 8),
            zoneId = utc,
        )

        assertTrue(overview.currentExerciseRecords.isEmpty())
        assertTrue(overview.currentWorkoutRecords.isEmpty())
        assertTrue(overview.currentWeekRecords.isEmpty())
        assertTrue(overview.feed.isEmpty())
        assertEquals(0, overview.tileSummary.bestCurrentStreakWeeks)
        assertEquals(0, overview.tileSummary.newPrCountInSelectedWeek)
    }

    @Test
    fun buildsCurrentRecordsStreaksMilestonesAndReverseChronologicalFeed() {
        val week1Mon = LocalDate.of(2025, 1, 6)
        val week2Mon = LocalDate.of(2025, 1, 13)
        val week3Mon = LocalDate.of(2025, 1, 20)

        val s1 = session(1L, week1Mon, listOf(benchExercise(11L, listOf(60.0 to 8, 60.0 to 8))))
        val s2 = session(2L, week1Mon.plusDays(2), listOf(benchExercise(21L, listOf(70.0 to 5, 70.0 to 5))))
        val s3 = session(3L, week2Mon, listOf(benchExercise(31L, listOf(75.0 to 5, 75.0 to 5))))
        val s4 = session(4L, week3Mon, listOf(benchExercise(41L, listOf(80.0 to 5, 80.0 to 5))))

        val overview = buildAchievementsOverview(
            completed = listOf(s1, s2, s3, s4),
            selectedWeekStart = week3Mon,
            today = week3Mon.plusDays(1),
            zoneId = utc,
        )

        // Exercise current PR reflects latest 80 kg
        val benchMaxWeight = overview.currentExerciseRecords.firstOrNull {
            it.catalogExerciseId == "barbell-bench-press" && it.metricLabel == "Макс. вес"
        }
        assertNotNull(benchMaxWeight)
        assertEquals("80 кг", benchMaxWeight?.valueText)
        assertEquals(4L, benchMaxWeight?.sessionId)

        // Workout & week current records populated
        assertTrue(overview.currentWorkoutRecords.isNotEmpty())
        assertTrue(overview.currentWeekRecords.isNotEmpty())

        // Streaks: 1-day streak is 3 weeks, 2-day streak ended in week1
        assertEquals(3, overview.streaks.forCategory(WeeklyStreakCategory.ONE_DAY).currentLengthWeeks)
        assertEquals(3, overview.tileSummary.bestCurrentStreakWeeks)

        // Milestones: nearest milestone selected with progress in (0..1)
        assertNotNull(overview.tileSummary.nearestMilestone)
        assertTrue(overview.tileSummary.nearestMilestone!!.progressFraction in 0f..1f)

        // Feed is reverse-chronological and contains both Exercise and Workout navigation targets
        assertTrue(overview.feed.isNotEmpty())
        for (i in 0 until overview.feed.size - 1) {
            assertTrue(overview.feed[i].finishedAtMillis >= overview.feed[i + 1].finishedAtMillis)
        }
        assertTrue(overview.feed.any { it.navigationTarget is AchievementNavigationTarget.Exercise })
        assertTrue(overview.feed.any { it.navigationTarget is AchievementNavigationTarget.Workout })

        // Selected week has NEW PRs (s4 hit 80 kg PR)
        assertTrue(overview.tileSummary.newPrCountInSelectedWeek > 0)
    }

    @Test
    fun recomputesDynamicallyWhenRecordWorkoutIsDeletedOrFormulaChanges() {
        val d1 = LocalDate.of(2025, 2, 3)
        val d2 = LocalDate.of(2025, 2, 10)
        val d3 = LocalDate.of(2025, 2, 17)

        val s1 = session(1L, d1, listOf(benchExercise(11L, listOf(80.0 to 8))))
        val s2 = session(2L, d2, listOf(benchExercise(21L, listOf(90.0 to 8))))
        val s3 = session(3L, d3, listOf(benchExercise(31L, listOf(100.0 to 8))))

        val withAll = buildAchievementsOverview(
            completed = listOf(s1, s2, s3),
            oneRmFormula = OneRmFormula.EPLEY,
            selectedWeekStart = d3,
            today = d3,
            zoneId = utc,
        )
        val withDeleted = buildAchievementsOverview(
            completed = listOf(s1, s2),
            oneRmFormula = OneRmFormula.EPLEY,
            selectedWeekStart = d2,
            today = d3,
            zoneId = utc,
        )
        val withBrzycki = buildAchievementsOverview(
            completed = listOf(s1, s2, s3),
            oneRmFormula = OneRmFormula.BRZYCKI,
            selectedWeekStart = d3,
            today = d3,
            zoneId = utc,
        )

        val epley1rm = withAll.currentExerciseRecords.first { it.metricLabel == "e1RM" }.valueText
        val brzycki1rm = withBrzycki.currentExerciseRecords.first { it.metricLabel == "e1RM" }.valueText
        assertTrue("Expected Epley and Brzycki e1RM to differ ($epley1rm vs $brzycki1rm)", epley1rm != brzycki1rm)

        val deletedMax = withDeleted.currentExerciseRecords.first { it.metricLabel == "Макс. вес" }
        assertEquals("90 кг", deletedMax.valueText)
        assertEquals(2L, deletedMax.sessionId)
    }

    @Test
    fun includesAchievedTrainingAnniversariesInFeedAndRemovesWhenEarliestWorkoutDeleted() {
        val d1 = LocalDate.of(2024, 1, 10)
        val d2 = LocalDate.of(2025, 2, 1)
        val today = LocalDate.of(2025, 3, 1)

        val s1 = session(1L, d1, listOf(benchExercise(11L, listOf(60.0 to 10))))
        val s2 = session(2L, d2, listOf(benchExercise(21L, listOf(80.0 to 10))))

        val withAnniversary = buildAchievementsOverview(
            completed = listOf(s1, s2),
            selectedWeekStart = calendarWeekStart(today),
            today = today,
            zoneId = utc,
        )
        val anniversaryItem = withAnniversary.feed.firstOrNull { it.badgeText == "ГОДОВЩИНА" }
        assertNotNull(anniversaryItem)
        assertEquals("1 год тренировок", anniversaryItem!!.title)
        assertEquals("1 год", anniversaryItem.valueText)
        assertEquals(1, anniversaryItem.priorityTier)
        assertTrue(anniversaryItem.isFestive)

        val withoutEarliest = buildAchievementsOverview(
            completed = listOf(s2),
            selectedWeekStart = calendarWeekStart(today),
            today = today,
            zoneId = utc,
        )
        assertTrue(withoutEarliest.feed.none { it.badgeText == "ГОДОВЩИНА" })
    }

    @Test
    fun includesVariantMilestonesInFeedAndKeepsKeysUniqueAcrossMultiVariantExercises() {
        val d1 = LocalDate.of(2025, 1, 6)
        val d2 = LocalDate.of(2025, 1, 13)
        val baseV1 = WorkoutExercise(
            id = 11L,
            name = "Жим штанги лёжа",
            catalogExerciseId = "barbell-bench-press",
            catalogVariantId = "barbell-bench-press:base",
            type = ExerciseType.WEIGHT_AND_REPS,
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Жим штанги лёжа",
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 10), id = 1101L)),
        )
        val narrowV1 = WorkoutExercise(
            id = 12L,
            name = "Жим штанги лёжа — Узким хватом",
            catalogExerciseId = "barbell-bench-press",
            catalogVariantId = "barbell-bench-press:narrow",
            type = ExerciseType.WEIGHT_AND_REPS,
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Жим штанги лёжа",
                variantName = "Узким хватом",
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(50.0, 10), id = 1201L)),
        )
        val baseV2 = baseV1.copy(
            id = 21L,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(80.0, 10), id = 2101L)),
        )
        val narrowV2 = narrowV1.copy(
            id = 22L,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 10), id = 2201L)),
        )

        val overview = buildAchievementsOverview(
            completed = listOf(
                session(1L, d1, listOf(baseV1, narrowV1)),
                session(2L, d2, listOf(baseV2, narrowV2)),
            ),
            selectedWeekStart = d2,
            today = d2,
            zoneId = utc,
        )

        // All feed item IDs must be strictly unique for LazyColumn keys
        val ids = overview.feed.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        // Base variant crossed 1 ton (600 + 800 = 1400 kg) -> variant milestone appears in feed
        val variantMs = overview.feed.firstOrNull {
            it.badgeText == "РУБЕЖ" &&
                it.subtitle == "Жим штанги лёжа" &&
                it.valueText == "1 т"
        }
        assertNotNull(variantMs)
        assertTrue(variantMs!!.navigationTarget is AchievementNavigationTarget.Exercise)
    }

    @Test
    fun formatsAssistancePeakPrAsMinAssistance() {
        val assisted1 = WorkoutExercise(
            id = 11L,
            name = "Подтягивания с гравитроном",
            catalogExerciseId = "assisted-pullup",
            catalogVariantId = "assisted-pullup:base",
            type = ExerciseType.WEIGHT_AND_REPS,
            snapshot = WorkoutExerciseSnapshot(
                exerciseName = "Подтягивания с гравитроном",
                weightRecordingMethod = WeightRecordingMethod.ASSISTANCE,
            ),
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(30.0, 8), id = 1101L)),
        )
        val assisted2 = assisted1.copy(
            id = 21L,
            sets = listOf(LoggedSet(1, SetResult.WeightAndReps(20.0, 8), id = 2101L)),
        )
        val overview = buildAchievementsOverview(
            completed = listOf(
                session(1L, LocalDate.of(2025, 1, 6), listOf(assisted1)),
                session(2L, LocalDate.of(2025, 1, 13), listOf(assisted2)),
            ),
            selectedWeekStart = LocalDate.of(2025, 1, 13),
            today = LocalDate.of(2025, 1, 13),
            zoneId = utc,
        )
        val record = overview.currentExerciseRecords.firstOrNull {
            it.catalogExerciseId == "assisted-pullup" && it.metricLabel == "Мин. помощь"
        }
        assertNotNull(record)
        assertEquals("20 кг", record!!.valueText)
    }
}
