package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal const val ACHIEVEMENT_PRIORITY_ANNIVERSARY: Int = 0
private const val RECENT_PR_WINDOW_DAYS: Long = 6L
private const val DEFAULT_NEAREST_MILESTONES_COUNT: Int = 3

internal sealed interface AchievementFeedTarget {
    data class Workout(val sessionId: Long) : AchievementFeedTarget
    data class Exercise(val catalogExerciseId: String) : AchievementFeedTarget
}

/**
 * Chronological feed item for the Records & Achievements screen.
 * Designed so #379 can add `Training anniversary` items with
 * `priorityRank = ACHIEVEMENT_PRIORITY_ANNIVERSARY` into the same feed.
 */
internal sealed interface AchievementFeedItem {
    val stableKey: String
    val sessionId: Long
    val achievedAtMillis: Long
    val date: LocalDate
    val priorityRank: Int
    val tieOrder: Int
    val target: AchievementFeedTarget

    data class Anniversary(
        val anniversary: TrainingAnniversary,
    ) : AchievementFeedItem {
        override val stableKey: String
            get() = "anniversary:${anniversary.yearNumber}"
        override val sessionId: Long get() = anniversary.firstSessionId
        override val achievedAtMillis: Long get() = anniversary.achievedAtMillis
        override val date: LocalDate get() = anniversary.date
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_ANNIVERSARY
        override val tieOrder: Int = 0
        override val target: AchievementFeedTarget
            get() = AchievementFeedTarget.Workout(anniversary.firstSessionId)
    }

    data class Milestone(
        val event: MilestoneEvent,
        override val date: LocalDate,
        override val target: AchievementFeedTarget,
    ) : AchievementFeedItem {
        override val stableKey: String
            get() = when (val scope = event.scope) {
                MilestoneScope.Global -> "milestone:global:${event.metric.name}:${event.threshold}:${event.sessionId}"
                is MilestoneScope.Variant ->
                    "milestone:variant:${scope.key.hashCode()}:${event.metric.name}:${event.threshold}:${event.sessionId}"
            }
        override val sessionId: Long get() = event.sessionId
        override val achievedAtMillis: Long get() = event.achievedAtMillis
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_MILESTONE_AND_STREAK
        override val tieOrder: Int
            get() = when (event.scope) {
                MilestoneScope.Global -> 10 + event.metric.ordinal
                is MilestoneScope.Variant -> 40 + event.metric.ordinal
            }
    }

    data class Streak(
        val event: StreakEvent,
        override val date: LocalDate,
    ) : AchievementFeedItem {
        override val stableKey: String
            get() = "streak:${event.category.name}:${event.kind.name}:${event.lengthWeeks}:${event.sessionId}"
        override val sessionId: Long get() = event.sessionId
        override val achievedAtMillis: Long get() = event.achievedAtMillis
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_MILESTONE_AND_STREAK
        override val tieOrder: Int
            get() = when (event.kind) {
                StreakEventKind.MILESTONE_REACHED -> 20 + event.category.ordinal
                StreakEventKind.NEW_RECORD -> 30 + event.category.ordinal
                StreakEventKind.RECORD_MATCHED -> 35 + event.category.ordinal
            }
        override val target: AchievementFeedTarget
            get() = AchievementFeedTarget.Workout(event.sessionId)
    }

    data class ExerciseRecord(
        val event: ExerciseRecordEvent,
        val exerciseName: String,
        override val date: LocalDate,
        override val target: AchievementFeedTarget,
    ) : AchievementFeedItem {
        override val stableKey: String
            get() = "exercise:${event.key.hashCode()}:${event.metric.name}:${event.sessionId}:${event.setPosition ?: 0}:${event.qualifierReps ?: 0}:${event.qualifierWeightKg ?: 0.0}"
        override val sessionId: Long get() = event.sessionId
        override val achievedAtMillis: Long get() = event.achievedAtMillis
        override val priorityRank: Int = personalRecordPriority(event.metric)
        override val tieOrder: Int = 100 + event.metric.ordinal
    }

    data class SessionRecord(
        val event: SessionRecordEvent,
        override val date: LocalDate,
    ) : AchievementFeedItem {
        override val stableKey: String
            get() = "session:${event.metric.name}:${event.sessionId}"
        override val sessionId: Long get() = event.sessionId
        override val achievedAtMillis: Long get() = event.achievedAtMillis
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_SESSION_AND_WEEK
        override val tieOrder: Int = 200 + event.metric.ordinal
        override val target: AchievementFeedTarget
            get() = AchievementFeedTarget.Workout(event.sessionId)
    }

    data class WeekRecord(
        val event: WeekRecordEvent,
        override val date: LocalDate,
    ) : AchievementFeedItem {
        override val stableKey: String
            get() = "week:${event.metric.name}:${event.weekStart}:${event.sessionId}"
        override val sessionId: Long get() = event.sessionId
        override val achievedAtMillis: Long get() = event.achievedAtMillis
        override val priorityRank: Int = ACHIEVEMENT_PRIORITY_SESSION_AND_WEEK
        override val tieOrder: Int = 220 + event.metric.ordinal
        override val target: AchievementFeedTarget
            get() = AchievementFeedTarget.Workout(event.sessionId)
    }
}

internal data class SessionBestEntry(
    val metric: SessionRecordMetric,
    val value: Double,
    val date: LocalDate,
    val sessionId: Long,
)

internal data class WeekBestEntry(
    val metric: WeekRecordMetric,
    val value: Double,
    val weekStart: LocalDate,
    val sessionId: Long,
)

internal data class ExerciseRecordHighlight(
    val key: ExerciseRecordKey,
    val exerciseName: String,
    val primaryMetric: PersonalRecordMetric,
    val primaryValue: Double,
    val primaryDate: LocalDate,
    val primarySessionId: Long,
    val estimatedOneRmKg: Int?,
    val estimatedOneRmDate: LocalDate?,
    val latestAchievedAtMillis: Long,
    val target: AchievementFeedTarget,
)

internal data class AchievedMilestoneEntry(
    val scope: MilestoneScope,
    val metric: MilestoneMetric,
    val threshold: Long,
    val date: LocalDate,
    val sessionId: Long,
    val achievedAtMillis: Long,
    val target: AchievementFeedTarget,
)

internal data class AchievementsOverview(
    val hasCompletedWorkouts: Boolean,
    val oneRmFormula: OneRmFormula,
    val recentPrCount: Int,
    val streaks: List<WeeklyStreakStatus>,
    val primaryStreak: WeeklyStreakStatus,
    val globalMilestones: List<MilestoneProgress>,
    val nearestMilestones: List<MilestoneProgress>,
    val remainingMilestones: List<MilestoneProgress>,
    val nextHighlightMilestone: MilestoneProgress?,
    val achievedMilestones: List<AchievedMilestoneEntry>,
    val achievedVariantMilestones: List<AchievedMilestoneEntry>,
    val sessionRecords: List<SessionBestEntry>,
    val weekRecords: List<WeekBestEntry>,
    val exerciseHighlights: List<ExerciseRecordHighlight>,
    val feed: List<AchievementFeedItem>,
)

internal val ACHIEVEMENT_FEED_COMPARATOR: Comparator<AchievementFeedItem> =
    compareByDescending<AchievementFeedItem> { it.date }
        .thenBy { it.priorityRank }
        .thenByDescending { it.achievedAtMillis }
        .thenBy { it.tieOrder }
        .thenBy { it.stableKey }

internal fun buildAchievementsOverview(
    completedSessions: List<WorkoutSession>,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): AchievementsOverview {
    val chronological = chronologicalCompletedSessions(completedSessions)
    val streakHistory = calculateWeeklyStreaks(chronological, today = today, zoneId = zoneId)
    val streaks = StreakCategory.entries.map { streakHistory.status(it) }
    val primaryStreak = streaks
        .filter { it.currentLengthWeeks > 0 }
        .maxWithOrNull(
            compareBy<WeeklyStreakStatus> { it.currentLengthWeeks }
                .thenBy { it.category.requiredDaysPerWeek },
        )
        ?: streakHistory.status(StreakCategory.ONE_DAY)

    val milestoneHistory = calculateTrainingMilestones(chronological, zoneId = zoneId)
    val globalMilestones = milestoneHistory.globalMilestones
    val activeGlobal = globalMilestones.filter { it.currentValue > 0.0 }
    val nearestSource = if (activeGlobal.isNotEmpty()) activeGlobal else globalMilestones
    val nearestMilestones = nearestSource
        .sortedWith(
            compareByDescending<MilestoneProgress> { it.progressFraction }
                .thenBy { it.metric.ordinal },
        )
        .take(DEFAULT_NEAREST_MILESTONES_COUNT)
    val nearestMetrics = nearestMilestones.mapTo(mutableSetOf()) { it.metric }
    val remainingMilestones = globalMilestones.filter { it.metric !in nearestMetrics }
    val nextHighlightMilestone = nearestMilestones.firstOrNull()

    fun millisToDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    if (chronological.isEmpty()) {
        return AchievementsOverview(
            hasCompletedWorkouts = false,
            oneRmFormula = oneRmFormula,
            recentPrCount = 0,
            streaks = streaks,
            primaryStreak = primaryStreak,
            globalMilestones = globalMilestones,
            nearestMilestones = nearestMilestones,
            remainingMilestones = remainingMilestones,
            nextHighlightMilestone = nextHighlightMilestone,
            achievedMilestones = emptyList(),
            achievedVariantMilestones = emptyList(),
            sessionRecords = emptyList(),
            weekRecords = emptyList(),
            exerciseHighlights = emptyList(),
            feed = emptyList(),
        )
    }

    val exerciseHistory = calculateExercisePersonalRecords(chronological, oneRmFormula)
    val sessionWeekHistory = calculateSessionAndWeekRecords(chronological, zoneId = zoneId)

    val sessionRecords = SessionRecordMetric.entries.mapNotNull { metric ->
        val holder = sessionWeekHistory.bestSessionRecords[metric] ?: return@mapNotNull null
        SessionBestEntry(
            metric = metric,
            value = holder.value,
            date = millisToDate(holder.achievedAtMillis),
            sessionId = holder.sessionId,
        )
    }

    val weekRecords = WeekRecordMetric.entries.mapNotNull { metric ->
        val holder = sessionWeekHistory.bestWeekRecords[metric] ?: return@mapNotNull null
        WeekBestEntry(
            metric = metric,
            value = holder.value,
            weekStart = holder.weekStart,
            sessionId = holder.sessionId,
        )
    }

    val exerciseHighlights = exerciseHistory.summariesByKey.values
        .mapNotNull { summary -> summary.toHighlight(::millisToDate) }
        .sortedWith(
            compareByDescending<ExerciseRecordHighlight> { it.latestAchievedAtMillis }
                .thenBy { it.exerciseName },
        )

    val achievedGlobal = globalMilestones
        .flatMap { progress ->
            progress.achieved.map { entry ->
                AchievedMilestoneEntry(
                    scope = MilestoneScope.Global,
                    metric = entry.metric,
                    threshold = entry.threshold,
                    date = millisToDate(entry.achievedAtMillis),
                    sessionId = entry.sessionId,
                    achievedAtMillis = entry.achievedAtMillis,
                    target = AchievementFeedTarget.Workout(entry.sessionId),
                )
            }
        }
        .sortedWith(
            compareByDescending<AchievedMilestoneEntry> { it.achievedAtMillis }
                .thenByDescending { it.threshold },
        )

    val achievedVariant = milestoneHistory.variantMilestonesByKey.entries
        .flatMap { (key, list) ->
            val name = exerciseHistory.summariesByKey[key]?.exerciseName.orEmpty()
            val scope = MilestoneScope.Variant(key = key, exerciseName = name)
            list.flatMap { progress ->
                progress.achieved.map { entry ->
                    AchievedMilestoneEntry(
                        scope = scope,
                        metric = entry.metric,
                        threshold = entry.threshold,
                        date = millisToDate(entry.achievedAtMillis),
                        sessionId = entry.sessionId,
                        achievedAtMillis = entry.achievedAtMillis,
                        target = resolveExerciseTarget(key.catalogExerciseId, entry.sessionId),
                    )
                }
            }
        }
        .sortedWith(
            compareByDescending<AchievedMilestoneEntry> { it.achievedAtMillis }
                .thenByDescending { it.threshold },
        )

    val feedItems = mutableListOf<AchievementFeedItem>()

    val anniversaries = calculateTrainingAnniversaries(
        completedSessions = chronological,
        oneRmFormula = oneRmFormula,
        today = today,
        zoneId = zoneId,
        precomputedExerciseHistory = exerciseHistory,
        precomputedSessionWeekHistory = sessionWeekHistory,
    )
    for (anniversary in anniversaries) {
        feedItems += AchievementFeedItem.Anniversary(anniversary = anniversary)
    }

    for (events in milestoneHistory.eventsBySessionId.values) {
        for (event in events) {
            if (!event.isCelebrationCandidate) continue
            val target = when (val scope = event.scope) {
                MilestoneScope.Global -> AchievementFeedTarget.Workout(event.sessionId)
                is MilestoneScope.Variant -> resolveExerciseTarget(scope.key.catalogExerciseId, event.sessionId)
            }
            feedItems += AchievementFeedItem.Milestone(
                event = event,
                date = millisToDate(event.achievedAtMillis),
                target = target,
            )
        }
    }

    for (events in streakHistory.eventsBySessionId.values) {
        for (event in events) {
            if (event.kind != StreakEventKind.MILESTONE_REACHED && event.kind != StreakEventKind.NEW_RECORD) {
                continue
            }
            feedItems += AchievementFeedItem.Streak(
                event = event,
                date = millisToDate(event.achievedAtMillis),
            )
        }
    }

    for (sessionRecordList in exerciseHistory.bySessionId.values) {
        for (exerciseRecords in sessionRecordList) {
            for (event in exerciseRecords.newRecords) {
                feedItems += AchievementFeedItem.ExerciseRecord(
                    event = event,
                    exerciseName = exerciseRecords.exerciseName,
                    date = millisToDate(event.achievedAtMillis),
                    target = resolveExerciseTarget(exerciseRecords.key.catalogExerciseId, event.sessionId),
                )
            }
        }
    }

    for (events in sessionWeekHistory.sessionEventsBySessionId.values) {
        for (event in events) {
            if (event.status != RecordEventStatus.NEW_RECORD) continue
            feedItems += AchievementFeedItem.SessionRecord(
                event = event,
                date = millisToDate(event.achievedAtMillis),
            )
        }
    }

    for (events in sessionWeekHistory.weekEventsBySessionId.values) {
        for (event in events) {
            if (event.status != RecordEventStatus.NEW_RECORD) continue
            feedItems += AchievementFeedItem.WeekRecord(
                event = event,
                date = millisToDate(event.achievedAtMillis),
            )
        }
    }

    val sortedFeed = feedItems.sortedWith(ACHIEVEMENT_FEED_COMPARATOR)
    val recentSince = today.minusDays(RECENT_PR_WINDOW_DAYS)
    val recentPrCount = sortedFeed.count { item ->
        val isPr = item is AchievementFeedItem.ExerciseRecord ||
            item is AchievementFeedItem.SessionRecord ||
            item is AchievementFeedItem.WeekRecord
        isPr && !item.date.isBefore(recentSince) && !item.date.isAfter(today)
    }

    return AchievementsOverview(
        hasCompletedWorkouts = true,
        oneRmFormula = oneRmFormula,
        recentPrCount = recentPrCount,
        streaks = streaks,
        primaryStreak = primaryStreak,
        globalMilestones = globalMilestones,
        nearestMilestones = nearestMilestones,
        remainingMilestones = remainingMilestones,
        nextHighlightMilestone = nextHighlightMilestone,
        achievedMilestones = achievedGlobal,
        achievedVariantMilestones = achievedVariant,
        sessionRecords = sessionRecords,
        weekRecords = weekRecords,
        exerciseHighlights = exerciseHighlights,
        feed = sortedFeed,
    )
}

private fun resolveExerciseTarget(catalogExerciseId: String?, sessionId: Long): AchievementFeedTarget =
    if (!catalogExerciseId.isNullOrBlank()) {
        AchievementFeedTarget.Exercise(catalogExerciseId)
    } else {
        AchievementFeedTarget.Workout(sessionId)
    }

private fun ExerciseVariantRecordSummary.toHighlight(
    millisToDate: (Long) -> LocalDate,
): ExerciseRecordHighlight? {
    val primaryPair: Pair<PersonalRecordMetric, RecordHolderSnapshot>? = when (key.type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            if (key.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
                minAssistanceHolder?.let { PersonalRecordMetric.MIN_ASSISTANCE to it }
            } else {
                maxWeightHolder?.let { PersonalRecordMetric.MAX_WEIGHT to it }
            }
        }
        ExerciseType.REPS -> maxSetRepsHolder?.let { PersonalRecordMetric.MAX_SET_REPS to it }
        ExerciseType.DURATION -> maxSetDurationHolder?.let { PersonalRecordMetric.MAX_SET_DURATION to it }
        ExerciseType.DISTANCE -> maxSetDistanceHolder?.let { PersonalRecordMetric.MAX_SET_DISTANCE to it }
    }
    val (metric, holder) = primaryPair ?: return null
    val oneRmHolder = estimatedOneRmHolder
    val latestMillis = maxOf(holder.achievedAtMillis, oneRmHolder?.achievedAtMillis ?: 0L)
    return ExerciseRecordHighlight(
        key = key,
        exerciseName = exerciseName,
        primaryMetric = metric,
        primaryValue = holder.value,
        primaryDate = millisToDate(holder.achievedAtMillis),
        primarySessionId = holder.sessionId,
        estimatedOneRmKg = estimatedOneRmKg,
        estimatedOneRmDate = oneRmHolder?.let { millisToDate(it.achievedAtMillis) },
        latestAchievedAtMillis = latestMillis,
        target = resolveExerciseTarget(key.catalogExerciseId, holder.sessionId),
    )
}
