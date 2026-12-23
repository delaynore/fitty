package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal sealed interface AchievementNavigationTarget {
    data class Workout(val workoutId: Long) : AchievementNavigationTarget
    data class Exercise(
        val catalogExerciseId: String,
    ) : AchievementNavigationTarget
}

internal data class CurrentExerciseRecordItem(
    val id: String,
    val exerciseName: String,
    val catalogExerciseId: String?,
    val metricLabel: String,
    val valueText: String,
    val sessionId: Long,
    val finishedAtMillis: Long,
    val priorityTier: Int,
    val reason: String? = null,
)

internal data class CurrentPeriodRecordItem(
    val id: String,
    val metricLabel: String,
    val valueText: String,
    val sessionId: Long,
    val finishedAtMillis: Long,
)

internal data class AchievementFeedItem(
    val id: String,
    val badgeText: String,
    val title: String,
    val subtitle: String,
    val valueText: String,
    val finishedAtMillis: Long,
    val sessionId: Long,
    val priorityTier: Int,
    val isFestive: Boolean,
    val navigationTarget: AchievementNavigationTarget,
)

internal data class AchievementsTileSummary(
    val bestCurrentStreakWeeks: Int = 0,
    val bestCurrentStreakCategory: WeeklyStreakCategory = WeeklyStreakCategory.ONE_DAY,
    val newPrCountInSelectedWeek: Int = 0,
    val nearestMilestone: MilestoneMetricProgress? = null,
    val totalActiveRecordsCount: Int = 0,
)

internal data class AchievementsOverview(
    val tileSummary: AchievementsTileSummary,
    val currentExerciseRecords: List<CurrentExerciseRecordItem>,
    val currentWorkoutRecords: List<CurrentPeriodRecordItem>,
    val currentWeekRecords: List<CurrentPeriodRecordItem>,
    val streaks: WeeklyStreaksSummary,
    val milestones: MilestonesSummary,
    val nearestMilestones: List<MilestoneMetricProgress>,
    val feed: List<AchievementFeedItem>,
)

internal fun buildAchievementsOverview(
    completed: List<WorkoutSession>,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    selectedWeekStart: LocalDate = calendarWeekStart(LocalDate.now()),
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    measurements: List<BodyMeasurementEntry> = emptyList(),
): AchievementsOverview {
    val finishedSessions = completed
        .filter { it.summary.finishedAtMillis != null }
        .sortedWith(
            compareBy<WorkoutSession> { it.summary.finishedAtMillis!! }
                .thenBy { it.summary.id },
        )

    val streaks = calculateWeeklyStreaks(finishedSessions, today, zoneId)
    val milestones = calculateGlobalMilestones(finishedSessions, zoneId)
    val workoutWeek = calculateWorkoutAndWeekRecords(finishedSessions, zoneId, measurements)

    // Deduplicate compatible exercise variants across the whole history
    val uniqueVariants = distinctExerciseVariantsFromSessions(finishedSessions)

    val currentExerciseRecords = mutableListOf<CurrentExerciseRecordItem>()
    val feedItems = mutableListOf<AchievementFeedItem>()

    for (variant in uniqueVariants) {
        val summary = calculateExerciseVariantPrs(finishedSessions, variant, oneRmFormula, measurements)
        if (!summary.hasComparableHistory) continue
        val catalogId = variant.catalogExerciseId
        val weightMethod = variant.effectiveWeightRecordingMethod()
        val key = listOf(
            catalogId ?: variant.normalizedNameForMatch(),
            variant.effectiveVariantId(),
            variant.type.name,
            weightMethod?.name ?: "NONE",
            if (variant.snapshot?.isPerSideSet == true) "PS" else "BI",
            (variant.snapshot?.machineStartingResistanceMode ?: MachineStartingResistanceMode.FULL_WEIGHT).name,
        ).joinToString("|")

        // Variant milestones in chronological feed (celebration targets only)
        val variantMilestones = calculateVariantMilestones(finishedSessions, variant, zoneId)
        variantMilestones.events
            .filter { it.isCelebrationTarget }
            .forEach { ms ->
                val navTarget = if (catalogId != null) {
                    AchievementNavigationTarget.Exercise(catalogId)
                } else {
                    AchievementNavigationTarget.Workout(ms.sessionId)
                }
                feedItems.add(
                    AchievementFeedItem(
                        id = "feed-variant-ms-$key-${ms.metric.name}-${ms.sessionId}-${ms.threshold}",
                        badgeText = "РУБЕЖ",
                        title = milestoneLabel(ms.metric),
                        subtitle = variant.name,
                        valueText = formatMilestoneValue(ms.metric, ms.threshold),
                        finishedAtMillis = ms.finishedAtMillis,
                        sessionId = ms.sessionId,
                        priorityTier = 1,
                        isFestive = true,
                        navigationTarget = navTarget,
                    ),
                )
            }

        // Current key records per variant (peak set metric, e1RM, session volume)
        val keyMetrics = listOf(
            ExercisePrMetric.MAX_WEIGHT,
            ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP,
            ExercisePrMetric.ESTIMATED_ONE_RM,
            ExercisePrMetric.MAX_REPS,
            ExercisePrMetric.MAX_DURATION_SECONDS,
            ExercisePrMetric.MAX_DISTANCE_METERS,
            ExercisePrMetric.SESSION_EXTERNAL_TONNAGE,
        )
        for (metric in keyMetrics) {
            val event = summary.currentRecords[metric] ?: continue
            currentExerciseRecords.add(
                CurrentExerciseRecordItem(
                    id = "cur-ex-$key-${metric.name}",
                    exerciseName = variant.name,
                    catalogExerciseId = catalogId,
                    metricLabel = formatExercisePrMetricLabel(event, weightMethod),
                    valueText = formatExercisePrMetricValue(event.metric, event.value, DistanceUnit.METERS),
                    sessionId = event.sessionId,
                    finishedAtMillis = event.finishedAtMillis,
                    priorityTier = exercisePrPriorityTier(metric),
                    reason = event.bodyWeightRecordReason(),
                ),
            )
        }

        // Feed entries for personal records (skip BASELINE and REPEAT)
        summary.events
            .filter { it.status == RecordStatus.PERSONAL_RECORD }
            .forEach { ev ->
                val prev = ev.previousBestValue?.let {
                    "Было: ${formatExercisePrMetricValue(ev.metric, it, DistanceUnit.METERS)}"
                }
                val navTarget = if (catalogId != null) {
                    AchievementNavigationTarget.Exercise(catalogId)
                } else {
                    AchievementNavigationTarget.Workout(ev.sessionId)
                }
                feedItems.add(
                    AchievementFeedItem(
                        id = "feed-ex-$key-${ev.sessionId}-${ev.setId ?: 0L}-${ev.metric.name}-${ev.qualifierWeightKg ?: 0.0}-${ev.qualifierReps ?: 0}",
                        badgeText = "NEW PR",
                        title = variant.name,
                        subtitle = listOfNotNull(
                            ev.bodyWeightRecordReason(), formatExercisePrMetricLabel(ev, weightMethod), prev,
                        ).joinToString(" · "),
                        valueText = formatExercisePrMetricValue(ev.metric, ev.value, DistanceUnit.METERS),
                        finishedAtMillis = ev.finishedAtMillis,
                        sessionId = ev.sessionId,
                        priorityTier = exercisePrPriorityTier(ev.metric),
                        isFestive = false,
                        navigationTarget = navTarget,
                    ),
                )
            }
    }

    val currentWorkoutRecords = workoutWeek.currentWorkoutRecords.values
        .sortedBy { it.metric.ordinal }
        .map { ev ->
            CurrentPeriodRecordItem(
                id = "cur-workout-${ev.metric.name}",
                metricLabel = formatWorkoutPrLabel(ev.metric),
                valueText = formatWorkoutPrValue(ev.metric, ev.value),
                sessionId = ev.sessionId,
                finishedAtMillis = ev.finishedAtMillis,
            )
        }

    val currentWeekRecords = workoutWeek.currentWeekRecords.values
        .sortedBy { it.metric.ordinal }
        .map { ev ->
            CurrentPeriodRecordItem(
                id = "cur-week-${ev.metric.name}",
                metricLabel = formatWeekPrLabel(ev.metric),
                valueText = formatWeekPrValue(ev.metric, ev.value),
                sessionId = ev.sessionId,
                finishedAtMillis = ev.finishedAtMillis,
            )
        }

    // Workout PR feed items
    workoutWeek.workoutEvents
        .filter { it.status == RecordStatus.PERSONAL_RECORD }
        .forEach { ev ->
            val prev = ev.previousBestValue?.let { "Было: ${formatWorkoutPrValue(ev.metric, it)}" }
            feedItems.add(
                AchievementFeedItem(
                    id = "feed-workout-${ev.sessionId}-${ev.metric.name}",
                    badgeText = "NEW PR",
                    title = formatWorkoutPrLabel(ev.metric),
                    subtitle = listOfNotNull("Рекорд тренировки", prev).joinToString(" · "),
                    valueText = formatWorkoutPrValue(ev.metric, ev.value),
                    finishedAtMillis = ev.finishedAtMillis,
                    sessionId = ev.sessionId,
                    priorityTier = 4,
                    isFestive = false,
                    navigationTarget = AchievementNavigationTarget.Workout(ev.sessionId),
                ),
            )
        }

    // Week PR feed items
    workoutWeek.weekEvents
        .filter { it.status == RecordStatus.PERSONAL_RECORD }
        .forEach { ev ->
            val prev = ev.previousBestValue?.let { "Было: ${formatWeekPrValue(ev.metric, it)}" }
            feedItems.add(
                AchievementFeedItem(
                    id = "feed-week-${ev.sessionId}-${ev.metric.name}",
                    badgeText = "NEW PR",
                    title = formatWeekPrLabel(ev.metric),
                    subtitle = listOfNotNull("Рекорд недели", prev).joinToString(" · "),
                    valueText = formatWeekPrValue(ev.metric, ev.value),
                    finishedAtMillis = ev.finishedAtMillis,
                    sessionId = ev.sessionId,
                    priorityTier = 4,
                    isFestive = false,
                    navigationTarget = AchievementNavigationTarget.Workout(ev.sessionId),
                ),
            )
        }

    // Weekly streak feed items
    streaks.categories.flatMap { it.events }.forEach { ev ->
        when (ev.kind) {
            WeeklyStreakEventKind.MILESTONE -> {
                val weeks = ev.milestoneWeeks ?: ev.lengthWeeks
                feedItems.add(
                    AchievementFeedItem(
                        id = "feed-streak-ms-${ev.category.name}-${ev.sessionId}-$weeks",
                        badgeText = "СЕРИЯ",
                        title = "Серия недель (${streakCategoryLabel(ev.category)})",
                        subtitle = "Рубеж пройден впервые",
                        valueText = "$weeks нед.",
                        finishedAtMillis = ev.finishedAtMillis,
                        sessionId = ev.sessionId,
                        priorityTier = 1,
                        isFestive = true,
                        navigationTarget = AchievementNavigationTarget.Workout(ev.sessionId),
                    ),
                )
            }
            WeeklyStreakEventKind.RECORD -> {
                val prev = ev.previousBestWeeks?.let { "Было: $it нед." } ?: "Новый максимум"
                feedItems.add(
                    AchievementFeedItem(
                        id = "feed-streak-rec-${ev.category.name}-${ev.sessionId}-${ev.lengthWeeks}",
                        badgeText = "NEW PR",
                        title = "Рекорд серии (${streakCategoryLabel(ev.category)})",
                        subtitle = prev,
                        valueText = "${ev.lengthWeeks} нед.",
                        finishedAtMillis = ev.finishedAtMillis,
                        sessionId = ev.sessionId,
                        priorityTier = 4,
                        isFestive = false,
                        navigationTarget = AchievementNavigationTarget.Workout(ev.sessionId),
                    ),
                )
            }
            WeeklyStreakEventKind.RECORD_REPEAT -> Unit
        }
    }

    // Global milestone feed items (only celebration targets to avoid noise)
    milestones.events
        .filter { it.isCelebrationTarget }
        .forEach { ms ->
            feedItems.add(
                AchievementFeedItem(
                    id = "feed-ms-${ms.metric.name}-${ms.sessionId}-${ms.threshold}",
                    badgeText = "РУБЕЖ",
                    title = milestoneLabel(ms.metric),
                    subtitle = "Накопительный рубеж за всё время",
                    valueText = formatMilestoneValue(ms.metric, ms.threshold),
                    finishedAtMillis = ms.finishedAtMillis,
                    sessionId = ms.sessionId,
                    priorityTier = 1,
                    isFestive = true,
                    navigationTarget = AchievementNavigationTarget.Workout(ms.sessionId),
                ),
            )
        }

    // Achieved training anniversaries (top priority alongside milestones & streak milestones)
    calculateTrainingAnniversaries(finishedSessions, oneRmFormula, today, zoneId).forEach { anniversary ->
        feedItems.add(
            AchievementFeedItem(
                id = "feed-anniversary-${anniversary.year}",
                badgeText = "ГОДОВЩИНА",
                title = formatAnniversaryTitle(anniversary.year),
                subtitle = "${anniversary.completedWorkoutsCount} трен. · ${formatAnniversaryTonnage(anniversary.externalTonnageKg)} · ${anniversary.personalRecordCount} PR",
                valueText = "${anniversary.year} ${formatAnniversaryYearsWord(anniversary.year)}",
                finishedAtMillis = anniversary.achievedAtMillis,
                sessionId = anniversary.firstWorkoutSessionId,
                priorityTier = 1,
                isFestive = true,
                navigationTarget = AchievementNavigationTarget.Workout(anniversary.firstWorkoutSessionId),
            ),
        )
    }

    val sortedExerciseRecords = currentExerciseRecords.sortedWith(
        compareBy<CurrentExerciseRecordItem> { it.priorityTier }
            .thenByDescending { it.finishedAtMillis }
            .thenBy { it.exerciseName },
    )

    val sortedFeed = feedItems.sortedWith(
        compareByDescending<AchievementFeedItem> { it.finishedAtMillis }
            .thenByDescending { it.sessionId }
            .thenBy { it.priorityTier }
            .thenBy { it.title },
    )

    val nearestMilestones = milestones.progress
        .filter { it.currentValue > RECORD_EPSILON }
        .sortedByDescending { it.progressFraction }
        .ifEmpty { milestones.progress.sortedByDescending { it.progressFraction } }

    val selectedWeekEnd = selectedWeekStart.plusDays(6)
    val newPrCountInSelectedWeek = sortedFeed.count { item ->
        val date = Instant.ofEpochMilli(item.finishedAtMillis).atZone(zoneId).toLocalDate()
        !date.isBefore(selectedWeekStart) && !date.isAfter(selectedWeekEnd)
    }

    val bestActiveStreak = streaks.categories
        .maxWithOrNull(
            compareBy<WeeklyStreakCategorySummary> { it.currentLengthWeeks }
                .thenBy { it.category.requiredDaysPerWeek },
        )

    val tileSummary = AchievementsTileSummary(
        bestCurrentStreakWeeks = bestActiveStreak?.currentLengthWeeks ?: 0,
        bestCurrentStreakCategory = bestActiveStreak?.category ?: WeeklyStreakCategory.ONE_DAY,
        newPrCountInSelectedWeek = newPrCountInSelectedWeek,
        nearestMilestone = nearestMilestones.firstOrNull(),
        totalActiveRecordsCount = sortedExerciseRecords.size + currentWorkoutRecords.size + currentWeekRecords.size,
    )

    return AchievementsOverview(
        tileSummary = tileSummary,
        currentExerciseRecords = sortedExerciseRecords,
        currentWorkoutRecords = currentWorkoutRecords,
        currentWeekRecords = currentWeekRecords,
        streaks = streaks,
        milestones = milestones,
        nearestMilestones = nearestMilestones,
        feed = sortedFeed,
    )
}

internal fun formatAchievementDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
    val date = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
    return date.format(achievementDateFormatter)
}

internal fun formatAchievementWeekRange(startWeek: LocalDate, endWeek: LocalDate): String {
    val endSunday = endWeek.plusDays(6)
    return "${startWeek.format(achievementDateFormatter)} – ${endSunday.format(achievementDateFormatter)}"
}

private val achievementDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("ru"))
