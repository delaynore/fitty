package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSummaryAchievementsTest {
    private val zone = ZoneId.of("UTC")

    private fun epochAt(date: String, hour: Int = 12): Long =
        LocalDate.parse(date).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun benchExercise(
        id: Long,
        vararg sets: Pair<Double, Int>,
        method: WeightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
    ) = WorkoutExercise(
        id = id,
        name = "Жим штанги лёжа",
        catalogExerciseId = "bench",
        catalogVariantId = "bench:barbell",
        type = ExerciseType.WEIGHT_AND_REPS,
        sets = sets.mapIndexed { idx, (weight, reps) ->
            LoggedSet(
                position = idx + 1,
                result = SetResult.WeightAndReps(weight, reps),
                id = id * 100L + idx + 1,
            )
        },
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = "Жим штанги лёжа",
            type = ExerciseType.WEIGHT_AND_REPS,
            weightRecordingMethod = method,
        ),
    )

    private fun session(
        id: Long,
        date: String,
        hour: Int = 12,
        exercises: List<WorkoutExercise>,
    ) = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День А",
            startedAtMillis = epochAt(date, hour) - 3_600_000L,
            finishedAtMillis = epochAt(date, hour),
        ),
        exercises = exercises,
    )

    @Test
    fun firstWorkoutInHistoryProducesNoAchievements() {
        val first = session(
            id = 1L,
            date = "2026-01-05",
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )

        val result = buildWorkoutSummaryAchievements(
            session = first,
            completedSessions = listOf(first),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            zoneId = zone,
        )

        assertTrue(result.isEmpty)
        assertEquals(0, result.totalCount)
        assertEquals(AchievementCelebrationStyle.NONE, result.celebrationStyle)
    }

    @Test
    fun matchedRecordsAloneDoNotAppearAsNewAchievements() {
        val first = session(
            id = 1L,
            date = "2026-01-05",
            exercises = listOf(benchExercise(10L, 40.0 to 8)), // 320 kg
        )
        val matched = session(
            id = 2L,
            date = "2026-01-12",
            exercises = listOf(benchExercise(20L, 40.0 to 8)), // cumulative 640 kg (< 1 t)
        )

        val result = buildWorkoutSummaryAchievements(
            session = matched,
            completedSessions = listOf(first, matched),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            zoneId = zone,
        )

        assertTrue(result.isEmpty)
        assertEquals(AchievementCelebrationStyle.NONE, result.celebrationStyle)
    }

    @Test
    fun ordersCardsByStrictPriorityAndSplitsTopThreeFromOverflow() {
        // Baseline: week 1 with 900 kg tonnage (0.9 t) and 80 kg x 5 (e1RM 93, vol 400).
        // Second workout crosses:
        // - Global EXTERNAL_TONNAGE_TONNES = 1t milestone (Priority 1)
        // - MAX_WEIGHT = 90 kg on set 1 (Priority 2)
        // - e1RM updated (also on set 1, grouped into Priority 2 card)
        // - Wait: to get distinct Priority 3 e1RM card, put higher weight with low reps on set 2,
        //   and higher e1RM on set 1!
        val baseline = session(
            id = 1L,
            date = "2026-01-05",
            exercises = listOf(benchExercise(10L, 80.0 to 5, 60.0 to 5)),
        )
        // Baseline totals: bench vol = 400 + 300 = 700 kg (0.7t).
        // Current session (next week Mon 2026-01-12):
        // Set 1: 85 x 10 (e1RM Epley = 113, vol = 850) -> new e1RM (113 > 93), max set tonnage (850 > 400)
        // Set 2: 95 x 1 (e1RM = 95, max weight = 95 > 80) -> new MAX_WEIGHT (95 > 80)
        // Set 3: 80 x 6 (reps at 80kg: 6 > 5) -> new MAX_REPS_AT_WEIGHT (6 > 5 at 80kg)
        // Also session tonnage = 850 + 95 + 480 = 1425 kg (new session PR, new week PR, crosses 1t global & variant milestone!)
        val current = session(
            id = 2L,
            date = "2026-01-12",
            exercises = listOf(benchExercise(20L, 85.0 to 10, 95.0 to 1, 80.0 to 6)),
        )

        val result = buildWorkoutSummaryAchievements(
            session = current,
            completedSessions = listOf(baseline, current),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            zoneId = zone,
        )

        assertTrue(result.totalCount >= 6)
        assertTrue(result.hasOverflow)
        assertEquals(3, result.topCards.size)
        assertEquals(result.totalCount - 3, result.overflowCards.size)
        assertTrue(result.hasMajorMilestone)
        assertEquals(AchievementCelebrationStyle.FESTIVE, result.celebrationStyle)

        val priorities = result.cards.map { it.priorityRank }
        assertEquals(priorities.sorted(), priorities)

        // Priority 1: Milestone first
        assertTrue(result.cards[0] is WorkoutAchievementCard.Milestone)

        // Priority 2: Set 2 MAX_WEIGHT card appears before Priority 3 e1RM card
        val idxMaxWeight = result.cards.indexOfFirst {
            it is WorkoutAchievementCard.SetPersonalRecord &&
                it.events.any { e -> e.metric == PersonalRecordMetric.MAX_WEIGHT }
        }
        val idxOneRm = result.cards.indexOfFirst {
            it is WorkoutAchievementCard.SetPersonalRecord &&
                it.events.any { e -> e.metric == PersonalRecordMetric.ESTIMATED_ONE_RM }
        }
        val idxSession = result.cards.indexOfFirst { it is WorkoutAchievementCard.SessionRecord }
        val idxWeek = result.cards.indexOfFirst { it is WorkoutAchievementCard.WeekRecord }
        val idxExerciseVolume = result.cards.indexOfFirst { it is WorkoutAchievementCard.ExerciseVolume }
        val idxRepsAtWeight = result.cards.indexOfFirst {
            it is WorkoutAchievementCard.SetPersonalRecord &&
                it.events.any { e -> e.metric == PersonalRecordMetric.MAX_REPS_AT_WEIGHT }
        }

        assertTrue(idxMaxWeight in 1 until idxOneRm)
        assertTrue(idxOneRm < idxSession)
        assertTrue(idxOneRm < idxWeek)
        assertTrue(idxSession < idxExerciseVolume)
        assertTrue(idxWeek < idxExerciseVolume)
        assertTrue(idxExerciseVolume < idxRepsAtWeight)
    }

    @Test
    fun groupsMultipleRecordsOfSameSetAndKeepsOnlyBestResultPerMetricInSession() {
        // Baseline: 80 x 8 (maxWeight = 80, e1RM = 101, setTonnage = 640)
        val baseline = session(
            id = 1L,
            date = "2026-01-05",
            exercises = listOf(benchExercise(10L, 80.0 to 8)),
        )
        // Set 1: 90 x 8 (e1RM = 114, setTonnage = 720, maxWeight = 90)
        // Set 2: 95 x 5 (e1RM = 111, setTonnage = 475, maxWeight = 95) -> beats Set 1's maxWeight!
        // Expected:
        // - MAX_WEIGHT appears ONLY ONCE, with value 95.0 on set 2
        // - Set 1 groups ESTIMATED_ONE_RM (114) and MAX_SET_TONNAGE (720) (and MAX_WEIGHT_AT_REPS 8 -> 90) into ONE card
        val current = session(
            id = 2L,
            date = "2026-01-12",
            exercises = listOf(benchExercise(20L, 90.0 to 8, 95.0 to 5)),
        )

        val result = buildWorkoutSummaryAchievements(
            session = current,
            completedSessions = listOf(baseline, current),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            zoneId = zone,
        )

        val setCards = result.cards.filterIsInstance<WorkoutAchievementCard.SetPersonalRecord>()
        val allSetEvents = setCards.flatMap { it.events }

        val maxWeightEvents = allSetEvents.filter { it.metric == PersonalRecordMetric.MAX_WEIGHT }
        assertEquals(1, maxWeightEvents.size)
        assertEquals(95.0, maxWeightEvents.single().value, 1e-6)
        assertEquals(2, maxWeightEvents.single().setPosition)

        val set1Card = setCards.single { it.setPosition == 1 }
        val set1Metrics = set1Card.events.map { it.metric }.toSet()
        assertTrue(PersonalRecordMetric.ESTIMATED_ONE_RM in set1Metrics)
        assertTrue(PersonalRecordMetric.MAX_SET_TONNAGE in set1Metrics)
        assertTrue(PersonalRecordMetric.MAX_WEIGHT_AT_REPS in set1Metrics)
        assertFalse(PersonalRecordMetric.MAX_WEIGHT in set1Metrics)
    }

    @Test
    fun secondWorkoutInSameWeekDoesNotRepeatWeekRecordCelebration() {
        val week1 = session(
            id = 1L,
            date = "2026-01-05", // Mon W2
            exercises = listOf(benchExercise(10L, 60.0 to 10)), // 600 kg
        )
        val week2First = session(
            id = 2L,
            date = "2026-01-12", // Mon W3
            exercises = listOf(benchExercise(20L, 70.0 to 10)), // 700 kg -> beats week1 600 kg
        )
        val week2Second = session(
            id = 3L,
            date = "2026-01-14", // Wed W3
            exercises = listOf(benchExercise(30L, 50.0 to 10)), // week total = 1200 kg (same week!)
        )

        val all = listOf(week1, week2First, week2Second)
        val firstInWeekSummary = buildWorkoutSummaryAchievements(
            session = week2First,
            completedSessions = all,
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            zoneId = zone,
        )
        val secondInWeekSummary = buildWorkoutSummaryAchievements(
            session = week2Second,
            completedSessions = all,
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            zoneId = zone,
        )

        val firstWeekMetrics = firstInWeekSummary.cards
            .filterIsInstance<WorkoutAchievementCard.WeekRecord>()
            .map { it.event.metric }
            .toSet()
        val secondWeekMetrics = secondInWeekSummary.cards
            .filterIsInstance<WorkoutAchievementCard.WeekRecord>()
            .map { it.event.metric }
            .toSet()

        assertTrue(WeekRecordMetric.EXTERNAL_TONNAGE_KG in firstWeekMetrics)
        assertFalse(WeekRecordMetric.EXTERNAL_TONNAGE_KG in secondWeekMetrics)
        assertTrue(WeekRecordMetric.LOGGED_SETS in secondWeekMetrics)
        assertTrue(WeekRecordMetric.WORKOUT_COUNT in secondWeekMetrics)
    }

    @Test
    fun cutoffSuppressesRetroactiveCelebrationWhileKeepingDynamicCards() {
        val baseline = session(
            id = 1L,
            date = "2026-01-05",
            exercises = listOf(benchExercise(10L, 60.0 to 10)),
        )
        val preUpdatePr = session(
            id = 2L,
            date = "2026-01-12",
            exercises = listOf(benchExercise(20L, 70.0 to 10)),
        )
        val postUpdatePr = session(
            id = 3L,
            date = "2026-01-19",
            exercises = listOf(benchExercise(30L, 80.0 to 10)),
        )
        val cutoff = preUpdatePr.summary.finishedAtMillis!!
        val markers = AchievementCelebrationMarkers(historyCutoffMillis = cutoff)

        val preUpdateResult = buildWorkoutSummaryAchievements(
            session = preUpdatePr,
            completedSessions = listOf(baseline, preUpdatePr, postUpdatePr),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = markers,
            zoneId = zone,
        )
        val postUpdateResult = buildWorkoutSummaryAchievements(
            session = postUpdatePr,
            completedSessions = listOf(baseline, preUpdatePr, postUpdatePr),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = markers,
            zoneId = zone,
        )

        assertFalse(preUpdateResult.isEmpty)
        assertFalse(preUpdateResult.isCelebrationEligible)
        assertEquals(AchievementCelebrationStyle.NONE, preUpdateResult.celebrationStyle)

        assertFalse(postUpdateResult.isEmpty)
        assertTrue(postUpdateResult.isCelebrationEligible)
        assertTrue(postUpdateResult.celebrationStyle != AchievementCelebrationStyle.NONE)
    }

    @Test
    fun regularPrUsesTrophyStyleWhileMilestoneUsesFestiveStyle() {
        val baseline = session(
            id = 1L,
            date = "2026-01-05",
            exercises = listOf(benchExercise(10L, 20.0 to 5)), // 100 kg
        )
        val prOnly = session(
            id = 2L,
            date = "2026-01-12",
            exercises = listOf(benchExercise(20L, 22.5 to 5)), // 112.5 kg (total 212.5 kg < 1t)
        )

        val prOnlyResult = buildWorkoutSummaryAchievements(
            session = prOnly,
            completedSessions = listOf(baseline, prOnly),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            zoneId = zone,
        )

        assertFalse(prOnlyResult.hasMajorMilestone)
        assertEquals(AchievementCelebrationStyle.TROPHY, prOnlyResult.celebrationStyle)
        assertEquals(setOf(20L), prOnlyResult.prExerciseIds(prOnly))
    }

    @Test
    fun includesOnlyHighestCrossedMilestonePerMetricAndIncludesStreakMilestones() {
        // 4 consecutive Monday workouts -> 4-week ONE_DAY streak milestone!
        val w1 = session(1L, "2026-01-05", exercises = listOf(benchExercise(11L, 10.0 to 5)))
        val w2 = session(2L, "2026-01-12", exercises = listOf(benchExercise(12L, 10.0 to 5)))
        val w3 = session(3L, "2026-01-19", exercises = listOf(benchExercise(13L, 10.0 to 5)))
        // Huge tonnage jump on w4: crosses 1t, 10t -> only 10t should be celebrated!
        val w4 = session(
            4L,
            "2026-01-26",
            exercises = listOf(benchExercise(14L, 100.0 to 120)), // 12,000 kg = 12t
        )

        val result = buildWorkoutSummaryAchievements(
            session = w4,
            completedSessions = listOf(w1, w2, w3, w4),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = AchievementCelebrationMarkers(historyCutoffMillis = 0L),
            zoneId = zone,
        )

        val globalTonnageMilestones = result.cards
            .filterIsInstance<WorkoutAchievementCard.Milestone>()
            .filter { it.event.scope == MilestoneScope.Global && it.event.metric == MilestoneMetric.EXTERNAL_TONNAGE_TONNES }
        assertEquals(listOf(10L), globalTonnageMilestones.map { it.event.threshold })

        val streakMilestones = result.cards
            .filterIsInstance<WorkoutAchievementCard.Streak>()
            .filter { it.event.kind == StreakEventKind.MILESTONE_REACHED && it.event.category == StreakCategory.ONE_DAY }
        assertEquals(listOf(4), streakMilestones.map { it.event.milestoneWeeks })
        assertEquals(AchievementCelebrationStyle.FESTIVE, result.celebrationStyle)
    }

    @Test
    fun deletingWrongHistoryRecordDynamicallyRemovesPrAndAllowsRealPrLater() {
        val wrong = session(1L, "2026-01-05", exercises = listOf(benchExercise(10L, 120.0 to 5)))
        val realBaseline = session(2L, "2026-01-12", exercises = listOf(benchExercise(20L, 80.0 to 5)))
        val realPr = session(3L, "2026-01-19", exercises = listOf(benchExercise(30L, 90.0 to 5)))
        val markers = AchievementCelebrationMarkers(historyCutoffMillis = wrong.summary.finishedAtMillis)

        val withWrong = buildWorkoutSummaryAchievements(
            session = realPr,
            completedSessions = listOf(wrong, realBaseline, realPr),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = markers,
            zoneId = zone,
        )
        assertTrue(
            withWrong.cards
                .filterIsInstance<WorkoutAchievementCard.SetPersonalRecord>()
                .flatMap { it.events }
                .none { it.metric == PersonalRecordMetric.MAX_WEIGHT },
        )

        // After deleting the erroneous 120 kg entry, 90 kg becomes a real MAX_WEIGHT PR and celebrates!
        val afterDelete = buildWorkoutSummaryAchievements(
            session = realPr,
            completedSessions = listOf(realBaseline, realPr),
            oneRmFormula = OneRmFormula.EPLEY,
            celebrationMarkers = markers,
            zoneId = zone,
        )
        assertTrue(
            afterDelete.cards
                .filterIsInstance<WorkoutAchievementCard.SetPersonalRecord>()
                .flatMap { it.events }
                .any { it.metric == PersonalRecordMetric.MAX_WEIGHT && it.value == 90.0 },
        )
        assertTrue(afterDelete.isCelebrationEligible)
    }
}
