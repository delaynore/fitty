package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.ZoneId

internal const val WORKOUT_SUMMARY_DEFAULT_VISIBLE_ACHIEVEMENTS: Int = 3

internal const val ACHIEVEMENT_PRIORITY_MILESTONE_AND_STREAK: Int = 1
internal const val ACHIEVEMENT_PRIORITY_SET_PRIMARY: Int = 2
internal const val ACHIEVEMENT_PRIORITY_ESTIMATED_ONE_RM: Int = 3
internal const val ACHIEVEMENT_PRIORITY_SESSION_AND_WEEK: Int = 4
internal const val ACHIEVEMENT_PRIORITY_EXERCISE_VOLUME: Int = 5
internal const val ACHIEVEMENT_PRIORITY_SET_SPECIFIC: Int = 6

internal enum class AchievementCelebrationStyle {
    NONE,
    TROPHY,
    FESTIVE,
}

internal sealed interface WorkoutAchievementCard {
    val stableKey: String
    val priorityRank: Int
    val tieOrder: Int
    val metricCount: Int

    data class Milestone(
        val event: MilestoneEvent,
    ) : WorkoutAchievementCard {
        override val stableKey: String
            get() = when (val scope = event.scope) {
                MilestoneScope.Global -> "milestone:global:${event.metric.name}:${event.threshold}"
                is MilestoneScope.Variant ->
                    "milestone:variant:${scope.key.hashCode()}:${event.metric.name}:${event.threshold}"
            }
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_MILESTONE_AND_STREAK
        override val tieOrder: Int
            get() = when (event.scope) {
                MilestoneScope.Global -> 10 + milestoneMetricOrder(event.metric)
                is MilestoneScope.Variant -> 40 + milestoneMetricOrder(event.metric)
            }
        override val metricCount: Int = 1
    }

    data class Streak(
        val event: StreakEvent,
    ) : WorkoutAchievementCard {
        override val stableKey: String
            get() = "streak:${event.category.name}:${event.kind.name}:${event.lengthWeeks}"
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_MILESTONE_AND_STREAK
        override val tieOrder: Int
            get() = when (event.kind) {
                StreakEventKind.MILESTONE_REACHED -> 20 + event.category.ordinal
                StreakEventKind.NEW_RECORD -> 30 + event.category.ordinal
                StreakEventKind.RECORD_MATCHED -> 35 + event.category.ordinal
            }
        override val metricCount: Int = 1
    }

    data class SetPersonalRecord(
        val exerciseKey: ExerciseRecordKey,
        val exerciseName: String,
        val exerciseId: Long,
        val setPosition: Int,
        val setId: Long,
        val result: SetResult?,
        val events: List<ExerciseRecordEvent>,
    ) : WorkoutAchievementCard {
        val primaryEvent: ExerciseRecordEvent get() = events.first()
        override val stableKey: String
            get() = "set:$exerciseId:$setPosition:$setId"
        override val priorityRank: Int = events.minOf { personalRecordPriority(it.metric) }
        override val tieOrder: Int = 100 + personalRecordSubOrder(primaryEvent.metric)
        override val metricCount: Int = events.size
    }

    data class SessionRecord(
        val event: SessionRecordEvent,
    ) : WorkoutAchievementCard {
        override val stableKey: String
            get() = "session:${event.metric.name}:${event.sessionId}"
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_SESSION_AND_WEEK
        override val tieOrder: Int = 200 + event.metric.ordinal
        override val metricCount: Int = 1
    }

    data class WeekRecord(
        val event: WeekRecordEvent,
    ) : WorkoutAchievementCard {
        override val stableKey: String
            get() = "week:${event.metric.name}:${event.weekStart}"
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_SESSION_AND_WEEK
        override val tieOrder: Int = 220 + event.metric.ordinal
        override val metricCount: Int = 1
    }

    data class ExerciseVolume(
        val exerciseKey: ExerciseRecordKey,
        val exerciseName: String,
        val event: ExerciseRecordEvent,
    ) : WorkoutAchievementCard {
        override val stableKey: String
            get() = "volume:${exerciseKey.hashCode()}:${event.sessionId}"
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_EXERCISE_VOLUME
        override val tieOrder: Int = 300
        override val metricCount: Int = 1
    }
}

internal data class WorkoutSummaryAchievements(
    val workoutId: Long,
    val cards: List<WorkoutAchievementCard>,
    val totalMetricCount: Int,
    val oneRmFormula: OneRmFormula,
    val isCelebrationEligible: Boolean,
    val hasMajorMilestone: Boolean,
) {
    val isEmpty: Boolean get() = cards.isEmpty()
    val totalCount: Int get() = cards.size
    val topCards: List<WorkoutAchievementCard> get() = cards.take(WORKOUT_SUMMARY_DEFAULT_VISIBLE_ACHIEVEMENTS)
    val overflowCards: List<WorkoutAchievementCard> get() = cards.drop(WORKOUT_SUMMARY_DEFAULT_VISIBLE_ACHIEVEMENTS)
    val hasOverflow: Boolean get() = cards.size > WORKOUT_SUMMARY_DEFAULT_VISIBLE_ACHIEVEMENTS

    val celebrationStyle: AchievementCelebrationStyle
        get() = when {
            isEmpty || !isCelebrationEligible -> AchievementCelebrationStyle.NONE
            hasMajorMilestone -> AchievementCelebrationStyle.FESTIVE
            else -> AchievementCelebrationStyle.TROPHY
        }

    fun prExerciseIds(session: WorkoutSession): Set<Long> = buildSet {
        for (card in cards) {
            when (card) {
                is WorkoutAchievementCard.SetPersonalRecord -> add(card.exerciseId)
                is WorkoutAchievementCard.ExerciseVolume -> {
                    session.exercises
                        .filter { it.toExerciseRecordKey() == card.exerciseKey }
                        .forEach { add(it.id) }
                }
                is WorkoutAchievementCard.Milestone,
                is WorkoutAchievementCard.Streak,
                is WorkoutAchievementCard.SessionRecord,
                is WorkoutAchievementCard.WeekRecord,
                -> Unit
            }
        }
    }
}

private data class SetGroupKey(
    val exerciseKey: ExerciseRecordKey,
    val exerciseId: Long,
    val setPosition: Int,
    val setId: Long,
)

internal fun buildWorkoutSummaryAchievements(
    session: WorkoutSession,
    completedSessions: List<WorkoutSession>,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    celebrationMarkers: AchievementCelebrationMarkers = AchievementCelebrationMarkers(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): WorkoutSummaryAchievements {
    val finishedAt = session.summary.finishedAtMillis
    if (finishedAt == null) {
        return WorkoutSummaryAchievements(
            workoutId = session.summary.id,
            cards = emptyList(),
            totalMetricCount = 0,
            oneRmFormula = oneRmFormula,
            isCelebrationEligible = false,
            hasMajorMilestone = false,
        )
    }

    val effectiveHistory = if (completedSessions.any { it.summary.id == session.summary.id }) {
        completedSessions
    } else {
        completedSessions + session
    }
    val sessionId = session.summary.id
    val completionDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()

    val exerciseHistory = calculateExercisePersonalRecords(effectiveHistory, oneRmFormula)
    val sessionWeekHistory = calculateSessionAndWeekRecords(effectiveHistory, zoneId)
    val streakHistory = calculateWeeklyStreaks(effectiveHistory, today = completionDate, zoneId = zoneId)
    val milestoneHistory = calculateTrainingMilestones(effectiveHistory, zoneId)

    val cards = mutableListOf<WorkoutAchievementCard>()

    // 1. Cumulative milestones (only highest crossed threshold per metric via isCelebrationCandidate).
    for (event in milestoneHistory.celebrationEvents(sessionId)) {
        cards += WorkoutAchievementCard.Milestone(event)
    }

    // 2. Weekly streak milestones and new personal bests (excluding RECORD_MATCHED).
    for (event in streakHistory.events(sessionId)) {
        if (event.kind == StreakEventKind.MILESTONE_REACHED || event.kind == StreakEventKind.NEW_RECORD) {
            cards += WorkoutAchievementCard.Streak(event)
        }
    }

    // 3. Exercise variant PRs: group multiple NEW_RECORD events from the same set into one card;
    //    SESSION_VOLUME becomes its own card.
    val exerciseSessionRecords = exerciseHistory.sessionRecords(sessionId)
    val setGroups = linkedMapOf<SetGroupKey, MutableList<ExerciseRecordEvent>>()
    val setExerciseNames = mutableMapOf<SetGroupKey, String>()
    for (exerciseRecords in exerciseSessionRecords) {
        for (event in exerciseRecords.newRecords) {
            val exerciseId = event.exerciseId
            val setPosition = event.setPosition
            if (event.metric == PersonalRecordMetric.SESSION_VOLUME || exerciseId == null || setPosition == null) {
                cards += WorkoutAchievementCard.ExerciseVolume(
                    exerciseKey = exerciseRecords.key,
                    exerciseName = exerciseRecords.exerciseName,
                    event = event,
                )
            } else {
                val groupKey = SetGroupKey(
                    exerciseKey = exerciseRecords.key,
                    exerciseId = exerciseId,
                    setPosition = setPosition,
                    setId = event.setId ?: 0L,
                )
                setGroups.getOrPut(groupKey) { mutableListOf() } += event
                setExerciseNames[groupKey] = exerciseRecords.exerciseName
            }
        }
    }
    for ((groupKey, events) in setGroups) {
        val sortedEvents = events.sortedWith(
            compareBy<ExerciseRecordEvent> { personalRecordPriority(it.metric) }
                .thenBy { personalRecordSubOrder(it.metric) },
        )
        cards += WorkoutAchievementCard.SetPersonalRecord(
            exerciseKey = groupKey.exerciseKey,
            exerciseName = setExerciseNames[groupKey].orEmpty(),
            exerciseId = groupKey.exerciseId,
            setPosition = groupKey.setPosition,
            setId = groupKey.setId,
            result = sortedEvents.firstOrNull { it.result != null }?.result,
            events = sortedEvents,
        )
    }

    // 4. Whole-workout and calendar-week PRs (only NEW_RECORD; weekly PRs are emitted once per week).
    for (event in sessionWeekHistory.sessionEvents(sessionId)) {
        if (event.status == RecordEventStatus.NEW_RECORD) {
            cards += WorkoutAchievementCard.SessionRecord(event)
        }
    }
    for (event in sessionWeekHistory.weekEvents(sessionId)) {
        if (event.status == RecordEventStatus.NEW_RECORD) {
            cards += WorkoutAchievementCard.WeekRecord(event)
        }
    }

    val orderedCards = cards.sortedWith(
        compareBy<WorkoutAchievementCard> { it.priorityRank }
            .thenBy { it.tieOrder }
            .thenBy { it.stableKey },
    )
    val hasMajorMilestone = orderedCards.any { card ->
        card is WorkoutAchievementCard.Milestone ||
            (card is WorkoutAchievementCard.Streak && card.event.kind == StreakEventKind.MILESTONE_REACHED)
    }

    return WorkoutSummaryAchievements(
        workoutId = sessionId,
        cards = orderedCards,
        totalMetricCount = orderedCards.sumOf { it.metricCount },
        oneRmFormula = oneRmFormula,
        isCelebrationEligible = celebrationMarkers.isEligibleForCelebration(finishedAt),
        hasMajorMilestone = hasMajorMilestone,
    )
}

internal fun personalRecordPriority(metric: PersonalRecordMetric): Int = when (metric) {
    PersonalRecordMetric.MAX_WEIGHT,
    PersonalRecordMetric.MIN_ASSISTANCE,
    PersonalRecordMetric.MAX_SET_REPS,
    PersonalRecordMetric.MAX_SET_DURATION,
    PersonalRecordMetric.MAX_SET_DISTANCE,
    -> ACHIEVEMENT_PRIORITY_SET_PRIMARY

    PersonalRecordMetric.ESTIMATED_ONE_RM -> ACHIEVEMENT_PRIORITY_ESTIMATED_ONE_RM

    PersonalRecordMetric.SESSION_VOLUME,
    PersonalRecordMetric.MAX_SET_TONNAGE,
    -> ACHIEVEMENT_PRIORITY_EXERCISE_VOLUME

    PersonalRecordMetric.MAX_WEIGHT_AT_REPS,
    PersonalRecordMetric.MAX_REPS_AT_WEIGHT,
    -> ACHIEVEMENT_PRIORITY_SET_SPECIFIC
}

private fun personalRecordSubOrder(metric: PersonalRecordMetric): Int = when (metric) {
    PersonalRecordMetric.MAX_WEIGHT -> 0
    PersonalRecordMetric.MIN_ASSISTANCE -> 1
    PersonalRecordMetric.MAX_SET_REPS -> 2
    PersonalRecordMetric.MAX_SET_DURATION -> 3
    PersonalRecordMetric.MAX_SET_DISTANCE -> 4
    PersonalRecordMetric.ESTIMATED_ONE_RM -> 5
    PersonalRecordMetric.SESSION_VOLUME -> 6
    PersonalRecordMetric.MAX_SET_TONNAGE -> 7
    PersonalRecordMetric.MAX_WEIGHT_AT_REPS -> 8
    PersonalRecordMetric.MAX_REPS_AT_WEIGHT -> 9
}

private fun milestoneMetricOrder(metric: MilestoneMetric): Int = when (metric) {
    MilestoneMetric.WORKOUTS -> 0
    MilestoneMetric.TRAINING_DAYS -> 1
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES -> 2
    MilestoneMetric.DISTANCE_KM -> 3
    MilestoneMetric.DURATION_HOURS -> 4
    MilestoneMetric.LOGGED_SETS -> 5
    MilestoneMetric.REPS -> 6
}
