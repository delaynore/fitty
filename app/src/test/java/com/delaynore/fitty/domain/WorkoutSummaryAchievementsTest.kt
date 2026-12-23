package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WorkoutSummaryAchievementsTest {
    private val zone = ZoneOffset.UTC
    private val baseDate = LocalDate.of(2026, 3, 2) // Monday

    private fun epochAt(date: LocalDate, hour: Int = 12): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun session(
        id: Long,
        date: LocalDate,
        hour: Int = 12,
        exercises: List<WorkoutExercise>,
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День А",
            finishedAtMillis = epochAt(date, hour),
        ),
        exercises = exercises,
    )

    private fun bench(
        id: Long,
        vararg sets: SetResult.WeightAndReps,
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = "Жим штанги лёжа",
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = sets.mapIndexed { idx, res ->
            LoggedSet(
                position = idx + 1,
                result = res,
                id = id * 100L + idx + 1L,
            )
        },
    )

    @Test
    fun firstWorkoutProducesNoFalsePersonalRecords() {
        val s1 = session(1L, baseDate, exercises = listOf(bench(1L, SetResult.WeightAndReps(80.0, 8))))
        val result = buildWorkoutSummaryAchievements(
            completed = listOf(s1),
            target = s1,
            today = baseDate,
            zoneId = zone,
        )

        assertTrue(result.cards.isEmpty())
        assertEquals(0, result.totalCount)
        assertFalse(result.hasFestiveAchievement)
    }

    @Test
    fun sortsAchievementsByStrictSixTierPriorityOrder() {
        // Session 1 establishes baseline across 9 sessions so session 10 hits the 10-workout milestone (tier 1).
        val history = (1L..9L).map { idx ->
            session(
                id = idx,
                date = baseDate.plusDays(idx * 7L - 7L), // separate weeks
                exercises = listOf(
                    bench(
                        id = idx * 10L,
                        SetResult.WeightAndReps(60.0, 5), // baseline: 60x5 -> maxW 60, e1RM 70, 5RM 60, reps@60 = 5, vol 300
                        SetResult.WeightAndReps(50.0, 10), // baseline: reps@50 = 10, 10RM 50, vol 500
                        SetResult.WeightAndReps(40.0, 16), // baseline: set tonnage = 640 -> total 1440
                    ),
                ),
            )
        }
        // Session 10:
        // - Tier 1: 10 workouts global milestone (festive)
        // - Tier 2: Set 1 hits MAX_WEIGHT (80 > 60) AND Tier 3 e1RM (93 > 70) AND Tier 6 MAX_WEIGHT_FOR_REPS (5RM 80 > 60) -> merged card at Tier 2!
        // - Tier 3: standalone e1RM? Tested via Set 2 on another exercise (squat) that doesn't beat max weight
        // - Tier 4: Workout & Week PRs (external tonnage, logged sets)
        // - Tier 5: Exercise session external tonnage
        // - Tier 6: Set 2 beats reps@50 (12 > 10) without beating max weight/e1RM
        val squatBaseline = session(
            id = 20L,
            date = baseDate.plusDays(3L),
            exercises = listOf(
                WorkoutExercise(
                    id = 200L,
                    name = "Приседания",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        LoggedSet(1, SetResult.WeightAndReps(100.0, 1), id = 2001L), // maxW=100, e1RM=100
                        LoggedSet(2, SetResult.WeightAndReps(80.0, 5), id = 2002L), // 5RM=80
                    ),
                ),
            ),
        )
        val s10 = session(
            id = 10L,
            date = baseDate.plusDays(9L * 7L),
            exercises = listOf(
                bench(
                    id = 100L,
                    SetResult.WeightAndReps(80.0, 5), // Tier 2 (merged: MAX_WEIGHT, e1RM, 5RM)
                    SetResult.WeightAndReps(50.0, 12), // Tier 6 (pure REPS_AT_WEIGHT 50kg -> 12)
                    SetResult.WeightAndReps(40.0, 16), // keeps session tonnage above baseline (1640 > 1440) -> Tier 5
                ),
                WorkoutExercise(
                    id = 101L,
                    name = "Приседания",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(
                        // 90x6 -> e1RM = 108 (>100), weight 90 (<100), so Tier 3!
                        LoggedSet(1, SetResult.WeightAndReps(90.0, 6), id = 1011L),
                    ),
                ),
            ),
        )

        val all = history + squatBaseline + s10
        val result = buildWorkoutSummaryAchievements(
            completed = all,
            target = s10,
            today = baseDate.plusDays(9L * 7L),
            zoneId = zone,
        )

        val tiers = result.cards.map { it.priorityTier }
        assertEquals("Cards must be sorted in non-decreasing priorityTier (1..6)", tiers.sorted(), tiers)
        assertTrue("Expected at least 6 cards, got ${result.cards.size}", result.cards.size >= 6)
        assertEquals(1, result.cards.first().priorityTier)
        assertEquals(SummaryCelebrationKind.FESTIVE, result.cards.first().celebrationKind)
        assertTrue(result.hasFestiveAchievement)

        // Verify all 6 priority tiers are present in exact order
        assertTrue(tiers.contains(1))
        assertTrue(tiers.contains(2))
        assertTrue(tiers.contains(3))
        assertTrue(tiers.contains(4))
        assertTrue(tiers.contains(5))
        assertTrue(tiers.contains(6))
    }

    @Test
    fun mergesMultiplePrsFromSameSetAndDeduplicatesBestMetricInSession() {
        val s1 = session(1L, baseDate, exercises = listOf(bench(1L, SetResult.WeightAndReps(60.0, 5))))
        // In s2, set 1 beats max weight (70x5), set 2 beats max weight even further (80x5).
        // Only the best MAX_WEIGHT (80 kg) must be awarded; set 2 merges MAX_WEIGHT + e1RM + SET_TONNAGE + 5RM into one card.
        val s2 = session(
            2L,
            baseDate.plusDays(7L),
            exercises = listOf(
                bench(
                    2L,
                    SetResult.WeightAndReps(70.0, 5),
                    SetResult.WeightAndReps(80.0, 5),
                ),
            ),
        )

        val result = buildWorkoutSummaryAchievements(
            completed = listOf(s1, s2),
            target = s2,
            today = baseDate.plusDays(7L),
            zoneId = zone,
        )

        val maxWeightCards = result.cards.filter { card ->
            card.details.any { it.label == "Макс. вес" }
        }
        assertEquals("Should deduplicate MAX_WEIGHT to a single card", 1, maxWeightCards.size)
        val merged = maxWeightCards.single()
        assertEquals("80 кг", merged.valueText)
        assertTrue("Merged card should contain multiple metrics", merged.details.size >= 3)
        assertEquals(2, merged.priorityTier)
    }

    @Test
    fun weekRecordCelebratesOnceAndQuietlyUpdatesOnLaterWorkoutSameWeek() {
        val week1 = session(1L, baseDate, exercises = listOf(bench(1L, SetResult.WeightAndReps(60.0, 10)))) // 600 kg
        val week2Mon = session(2L, baseDate.plusDays(7L), exercises = listOf(bench(2L, SetResult.WeightAndReps(70.0, 10)))) // 700 kg -> week PR
        val week2Wed = session(3L, baseDate.plusDays(9L), exercises = listOf(bench(3L, SetResult.WeightAndReps(50.0, 10)))) // total 1200 kg -> quiet update

        val completed = listOf(week1, week2Mon, week2Wed)
        val resMon = buildWorkoutSummaryAchievements(completed, week2Mon, today = baseDate.plusDays(7L), zoneId = zone)
        val resWed = buildWorkoutSummaryAchievements(completed, week2Wed, today = baseDate.plusDays(9L), zoneId = zone)

        assertTrue(
            "Monday workout should show week tonnage PR",
            resMon.cards.any { it.title == "Тоннаж недели" },
        )
        assertFalse(
            "Wednesday workout should NOT re-celebrate week tonnage PR",
            resWed.cards.any { it.title == "Тоннаж недели" },
        )
    }

    @Test
    fun respectsUpgradeCutoffForCelebrationFlagWhileKeepingCardsVisible() {
        val s1 = session(1L, baseDate, exercises = listOf(bench(1L, SetResult.WeightAndReps(60.0, 5))))
        val s2 = session(2L, baseDate.plusDays(7L), exercises = listOf(bench(2L, SetResult.WeightAndReps(80.0, 5))))
        val cutoff = AchievementCutoff(finishedAtMillis = epochAt(baseDate.plusDays(7L)), sessionId = 2L)

        val preCutoff = buildWorkoutSummaryAchievements(
            completed = listOf(s1, s2),
            target = s2,
            today = baseDate.plusDays(7L),
            zoneId = zone,
            historyCutoff = cutoff,
        )
        assertTrue(preCutoff.cards.isNotEmpty())
        assertFalse(preCutoff.shouldCelebrate)

        val s3 = session(3L, baseDate.plusDays(14L), exercises = listOf(bench(3L, SetResult.WeightAndReps(90.0, 5))))
        val postCutoff = buildWorkoutSummaryAchievements(
            completed = listOf(s1, s2, s3),
            target = s3,
            today = baseDate.plusDays(14L),
            zoneId = zone,
            historyCutoff = cutoff,
        )
        assertTrue(postCutoff.cards.isNotEmpty())
        assertTrue(postCutoff.shouldCelebrate)
    }

    @Test
    fun recomputesDynamicallyWhenErroneousHistoryIsDeleted() {
        val s1 = session(1L, baseDate, exercises = listOf(bench(1L, SetResult.WeightAndReps(60.0, 5))))
        val erroneous = session(2L, baseDate.plusDays(3L), exercises = listOf(bench(2L, SetResult.WeightAndReps(200.0, 5))))
        val real = session(3L, baseDate.plusDays(7L), exercises = listOf(bench(3L, SetResult.WeightAndReps(80.0, 5))))

        val withError = buildWorkoutSummaryAchievements(listOf(s1, erroneous, real), real, today = baseDate.plusDays(7L), zoneId = zone)
        assertFalse(withError.cards.any { it.details.any { d -> d.label == "Макс. вес" } })

        val afterDelete = buildWorkoutSummaryAchievements(listOf(s1, real), real, today = baseDate.plusDays(7L), zoneId = zone)
        assertTrue(afterDelete.cards.any { it.details.any { d -> d.label == "Макс. вес" } && it.valueText == "80 кг" })
    }

    @Test
    fun multipleMilestonesCrossedInSameWorkoutCelebrateOnlyLargest() {
        // Jump from 0 tonnage to 12 tons in one workout -> crosses 1t and 10t; only 10t is celebrated.
        val s1 = session(
            1L,
            baseDate,
            exercises = listOf(
                bench(
                    1L,
                    *Array(12) { SetResult.WeightAndReps(100.0, 10) }, // 12 * 1000 = 12,000 kg = 12 tons
                ),
            ),
        )
        val result = buildWorkoutSummaryAchievements(
            completed = listOf(s1),
            target = s1,
            today = baseDate,
            zoneId = zone,
        )

        val tonnageMilestones = result.cards.filter { it.title.contains("Тоннаж") && it.badgeText == "РУБЕЖ" }
        // Both global and variant milestones cross 1t and 10t; each should celebrate only 10t (never 1t).
        assertTrue(tonnageMilestones.isNotEmpty())
        assertTrue(tonnageMilestones.all { it.valueText == "10 т" })
    }
}
