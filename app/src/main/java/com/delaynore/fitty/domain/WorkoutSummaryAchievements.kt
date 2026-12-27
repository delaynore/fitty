package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

internal const val SUMMARY_ACHIEVEMENTS_COLLAPSED_LIMIT = 3

internal enum class SummaryCelebrationKind {
    TROPHY,
    FESTIVE,
}

internal data class SummaryAchievementDetail(
    val label: String,
    val valueText: String,
    val previousText: String? = null,
)

internal data class SummaryAchievementCard(
    val id: String,
    val priorityTier: Int,
    val celebrationKind: SummaryCelebrationKind,
    val badgeText: String,
    val title: String,
    val subtitle: String?,
    val valueText: String,
    val details: List<SummaryAchievementDetail> = emptyList(),
    val isEstimatedRecord: Boolean = false,
)

internal data class WorkoutSummaryAchievements(
    val cards: List<SummaryAchievementCard> = emptyList(),
    val shouldCelebrate: Boolean = false,
) {
    val totalCount: Int get() = cards.size
    val hasFestiveAchievement: Boolean
        get() = cards.any { it.celebrationKind == SummaryCelebrationKind.FESTIVE }

    companion object {
        val EMPTY = WorkoutSummaryAchievements()
    }
}

internal fun buildWorkoutSummaryAchievements(
    completed: List<WorkoutSession>,
    target: WorkoutSession,
    oneRmFormula: OneRmFormula = OneRmFormula.DEFAULT,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    historyCutoff: AchievementCutoff? = null,
    celebrateAchievementsEnabled: Boolean = true,
    measurements: List<BodyMeasurementEntry> = emptyList(),
): WorkoutSummaryAchievements {
    val sessionId = target.summary.id
    val finishedAtMillis = target.summary.finishedAtMillis ?: return WorkoutSummaryAchievements.EMPTY
    val cards = mutableListOf<SummaryAchievementCard>()

    // 1. Global milestones (only largest threshold crossed per metric)
    val globalMilestones = calculateGlobalMilestones(completed, zoneId)
    globalMilestones.eventsBySession[sessionId]
        ?.filter { it.isCelebrationTarget }
        ?.forEach { milestone ->
            cards.add(
                SummaryAchievementCard(
                    id = "global-milestone-${milestone.metric.name}-${milestone.threshold}",
                    priorityTier = TIER_MILESTONE,
                    celebrationKind = SummaryCelebrationKind.FESTIVE,
                    badgeText = "РУБЕЖ",
                    title = milestoneLabel(milestone.metric),
                    subtitle = "За всё время",
                    valueText = formatMilestoneValue(milestone.metric, milestone.threshold),
                ),
            )
        }

    // 2. Weekly streaks (milestones -> tier 1 festive, new records -> tier 4 trophy)
    val streaks = calculateWeeklyStreaks(completed, today, zoneId)
    streaks.eventsBySession[sessionId].orEmpty().forEach { event ->
        when (event.kind) {
            WeeklyStreakEventKind.MILESTONE -> {
                val weeks = event.milestoneWeeks ?: event.lengthWeeks
                cards.add(
                    SummaryAchievementCard(
                        id = "streak-milestone-${event.category.name}-$weeks",
                        priorityTier = TIER_MILESTONE,
                        celebrationKind = SummaryCelebrationKind.FESTIVE,
                        badgeText = "СЕРИЯ",
                        title = "Серия недель (${streakCategoryLabel(event.category)})",
                        subtitle = "Рубеж пройден впервые",
                        valueText = "$weeks нед.",
                    ),
                )
            }
            WeeklyStreakEventKind.RECORD -> {
                val prev = event.previousBestWeeks
                cards.add(
                    SummaryAchievementCard(
                        id = "streak-record-${event.category.name}-${event.lengthWeeks}",
                        priorityTier = TIER_WORKOUT_OR_WEEK_PR,
                        celebrationKind = SummaryCelebrationKind.TROPHY,
                        badgeText = "NEW PR",
                        title = "Рекорд серии (${streakCategoryLabel(event.category)})",
                        subtitle = prev?.let { "Было: $it нед." },
                        valueText = "${event.lengthWeeks} нед.",
                    ),
                )
            }
            WeeklyStreakEventKind.RECORD_REPEAT -> Unit
        }
    }

    // 3. Deduplicate exercise variants inside target session (handles duplicate/merged slots)
    val distinctVariants = distinctExerciseVariants(target.exercises)

    for (exercise in distinctVariants) {
        val distanceUnit = DistanceUnit.METERS
        val weightMethod = exercise.effectiveWeightRecordingMethod()
        val variantKey = "${exercise.id}-${exercise.effectiveVariantId()}"

        // 3a. Variant milestones (only largest threshold crossed per metric)
        val variantMilestones = calculateVariantMilestones(completed, exercise, zoneId)
        variantMilestones.eventsBySession[sessionId]
            ?.filter { it.isCelebrationTarget }
            ?.forEach { milestone ->
                cards.add(
                    SummaryAchievementCard(
                        id = "variant-milestone-$variantKey-${milestone.metric.name}-${milestone.threshold}",
                        priorityTier = TIER_MILESTONE,
                        celebrationKind = SummaryCelebrationKind.FESTIVE,
                        badgeText = "РУБЕЖ",
                        title = milestoneLabel(milestone.metric),
                        subtitle = exercise.name,
                        valueText = formatMilestoneValue(milestone.metric, milestone.threshold),
                    ),
                )
            }

        // 3b. Exercise variant PRs (PERSONAL_RECORD only; group same-set PRs into one card)
        val variantPrs = calculateExerciseVariantPrs(completed, exercise, oneRmFormula, measurements)
        val sessionPrs = variantPrs.sessionEvents[sessionId]
            .orEmpty()
            .filter { it.status == RecordStatus.PERSONAL_RECORD }
        if (sessionPrs.isEmpty()) continue

        val setGrouped = sessionPrs.filter {
            it.setId != null && it.metric != ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP
        }.groupBy { it.setId!! }
        val sessionLevel = sessionPrs.filter {
            it.setId == null || it.metric == ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP
        }

        setGrouped.forEach { (setId, eventsForSet) ->
            val sortedEvents = eventsForSet.sortedWith(
                compareBy<ExercisePrEvent> { exercisePrPriorityTier(it.metric) }
                    .thenBy { it.metric.ordinal },
            )
            val topEvent = sortedEvents.first()
            val details = sortedEvents.map { ev ->
                SummaryAchievementDetail(
                    label = formatExercisePrMetricLabel(ev, weightMethod),
                    valueText = formatExercisePrMetricValue(ev.metric, ev.value, distanceUnit),
                    previousText = ev.previousBestValue?.let { prev ->
                        "Было: ${formatExercisePrMetricValue(ev.metric, prev, distanceUnit)}"
                    },
                )
            }
            val title = if (sortedEvents.size == 1) {
                formatExercisePrMetricLabel(topEvent, weightMethod)
            } else {
                "${formatExercisePrMetricLabel(topEvent, weightMethod)} +${sortedEvents.size - 1}"
            }
            val subtitle = if (sortedEvents.size == 1) {
                val prev = topEvent.previousBestValue?.let {
                    "Было: ${formatExercisePrMetricValue(topEvent.metric, it, distanceUnit)}"
                }
                listOfNotNull(exercise.name, prev).joinToString(" · ")
            } else {
                exercise.name
            }
            cards.add(
                SummaryAchievementCard(
                    id = "set-pr-$variantKey-$setId",
                    priorityTier = exercisePrPriorityTier(topEvent.metric),
                    celebrationKind = SummaryCelebrationKind.TROPHY,
                    badgeText = "NEW PR",
                    title = title,
                    subtitle = subtitle,
                    valueText = formatExercisePrMetricValue(topEvent.metric, topEvent.value, distanceUnit),
                    details = details,
                ),
            )
        }

        sessionLevel.forEach { ev ->
            val prev = ev.previousBestValue?.let {
                "Было: ${formatExercisePrMetricValue(ev.metric, it, distanceUnit)}"
            }
            cards.add(
                SummaryAchievementCard(
                    id = "exercise-volume-pr-$variantKey-${ev.metric.name}",
                    priorityTier = exercisePrPriorityTier(ev.metric),
                    celebrationKind = SummaryCelebrationKind.TROPHY,
                    badgeText = "NEW PR",
                    title = formatExercisePrMetricLabel(ev, weightMethod),
                    subtitle = listOfNotNull(exercise.name, ev.bodyWeightRecordReason(), prev)
                        .joinToString(" · "),
                    isEstimatedRecord = ev.metric == ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP,
                    valueText = formatExercisePrMetricValue(ev.metric, ev.value, distanceUnit),
                    details = listOf(
                        SummaryAchievementDetail(
                            label = formatExercisePrMetricLabel(ev, weightMethod),
                            valueText = formatExercisePrMetricValue(ev.metric, ev.value, distanceUnit),
                            previousText = prev,
                        ),
                    ),
                ),
            )
        }
    }

    // 4. Workout & calendar-week PRs (tier 4)
    val workoutWeekSummary = calculateWorkoutAndWeekRecords(completed, zoneId, measurements)
    workoutWeekSummary.workoutEventsBySession[sessionId]
        .orEmpty()
        .filter { it.status == RecordStatus.PERSONAL_RECORD }
        .forEach { ev ->
            val prev = ev.previousBestValue?.let { "Было: ${formatWorkoutPrValue(ev.metric, it)}" }
            cards.add(
                SummaryAchievementCard(
                    id = "workout-pr-${ev.metric.name}",
                    priorityTier = TIER_WORKOUT_OR_WEEK_PR,
                    celebrationKind = SummaryCelebrationKind.TROPHY,
                    badgeText = "NEW PR",
                    title = formatWorkoutPrLabel(ev.metric),
                    isEstimatedRecord = ev.metric == WorkoutPrMetric.ESTIMATED_TONNAGE_KG,
                    subtitle = listOfNotNull("Рекорд тренировки", prev).joinToString(" · "),
                    valueText = formatWorkoutPrValue(ev.metric, ev.value),
                ),
            )
        }

    workoutWeekSummary.weekEventsBySession[sessionId]
        .orEmpty()
        .filter { it.status == RecordStatus.PERSONAL_RECORD }
        .forEach { ev ->
            val prev = ev.previousBestValue?.let { "Было: ${formatWeekPrValue(ev.metric, it)}" }
            cards.add(
                SummaryAchievementCard(
                    id = "week-pr-${ev.metric.name}",
                    priorityTier = TIER_WORKOUT_OR_WEEK_PR,
                    celebrationKind = SummaryCelebrationKind.TROPHY,
                    badgeText = "NEW PR",
                    title = formatWeekPrLabel(ev.metric),
                    isEstimatedRecord = ev.metric == WeekPrMetric.ESTIMATED_TONNAGE_KG,
                    subtitle = listOfNotNull("Рекорд недели", prev).joinToString(" · "),
                    valueText = formatWeekPrValue(ev.metric, ev.value),
                ),
            )
        }

    val sortedCards = cards.sortedWith(
        compareBy<SummaryAchievementCard> { it.priorityTier }
            .thenBy { if (it.celebrationKind == SummaryCelebrationKind.FESTIVE) 0 else 1 }
            .thenBy { it.title }
            .thenBy { it.id },
    )

    val shouldCelebrate = sortedCards.isNotEmpty() &&
        celebrateAchievementsEnabled &&
        isSessionAfterCutoff(finishedAtMillis, sessionId, historyCutoff)

    return WorkoutSummaryAchievements(
        cards = sortedCards,
        shouldCelebrate = shouldCelebrate,
    )
}

internal fun exercisePrPriorityTier(metric: ExercisePrMetric): Int = when (metric) {
    ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP,
    ExercisePrMetric.MAX_WEIGHT,
    ExercisePrMetric.MAX_REPS,
    ExercisePrMetric.MAX_DISTANCE_METERS,
    ExercisePrMetric.MAX_DURATION_SECONDS,
    -> TIER_SET_PEAK

    ExercisePrMetric.ESTIMATED_ONE_RM -> TIER_ESTIMATED_ONE_RM

    ExercisePrMetric.SESSION_EXTERNAL_TONNAGE,
    ExercisePrMetric.SESSION_TOTAL_REPS,
    ExercisePrMetric.SESSION_TOTAL_DISTANCE_METERS,
    ExercisePrMetric.SESSION_TOTAL_DURATION_SECONDS,
    ExercisePrMetric.SET_TONNAGE,
    -> TIER_EXERCISE_VOLUME

    ExercisePrMetric.REPS_AT_WEIGHT,
    ExercisePrMetric.MAX_WEIGHT_FOR_REPS,
    -> TIER_SPECIFIC_WEIGHT_OR_REPS
}

internal fun ExercisePrEvent.bodyWeightRecordReason(): String? =
    "Масса тела увеличилась".takeIf { isDueToBodyWeightIncrease }

internal fun formatExercisePrMetricLabel(
    event: ExercisePrEvent,
    weightRecordingMethod: WeightRecordingMethod? = null,
): String = when (event.metric) {
    ExercisePrMetric.MAX_WEIGHT -> if (weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
        "Мин. помощь"
    } else {
        "Макс. вес"
    }
    ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP -> "Макс. расчётная нагрузка за повторение"
    ExercisePrMetric.ESTIMATED_ONE_RM -> "e1RM"
    ExercisePrMetric.REPS_AT_WEIGHT -> {
        val w = event.qualifierWeightKg?.let(::formatDecimal)
        if (w != null) "Повторы с $w кг" else "Повторы с весом"
    }
    ExercisePrMetric.SET_TONNAGE -> "Тоннаж подхода"
    ExercisePrMetric.MAX_WEIGHT_FOR_REPS -> {
        val r = event.qualifierReps
        if (r != null) "Макс. вес на $r повт." else "Макс. вес на повторы"
    }
    ExercisePrMetric.SESSION_EXTERNAL_TONNAGE -> "Тоннаж за тренировку"
    ExercisePrMetric.MAX_REPS -> "Макс. повторения"
    ExercisePrMetric.SESSION_TOTAL_REPS -> "Сумма повторений"
    ExercisePrMetric.MAX_DURATION_SECONDS -> "Макс. время"
    ExercisePrMetric.SESSION_TOTAL_DURATION_SECONDS -> "Общее время"
    ExercisePrMetric.MAX_DISTANCE_METERS -> "Макс. дистанция"
    ExercisePrMetric.SESSION_TOTAL_DISTANCE_METERS -> "Общая дистанция"
}

internal fun formatExercisePrMetricValue(
    metric: ExercisePrMetric,
    value: Double,
    distanceUnit: DistanceUnit,
): String = when (metric) {
    ExercisePrMetric.MAX_ESTIMATED_LOAD_PER_REP,
    ExercisePrMetric.MAX_WEIGHT,
    ExercisePrMetric.SET_TONNAGE,
    ExercisePrMetric.MAX_WEIGHT_FOR_REPS,
    ExercisePrMetric.SESSION_EXTERNAL_TONNAGE,
    -> "${formatDecimal(value)} кг"
    ExercisePrMetric.ESTIMATED_ONE_RM -> "${value.roundToInt()} кг"
    ExercisePrMetric.REPS_AT_WEIGHT,
    ExercisePrMetric.MAX_REPS,
    ExercisePrMetric.SESSION_TOTAL_REPS,
    -> "${value.roundToInt()} повт."
    ExercisePrMetric.MAX_DURATION_SECONDS,
    ExercisePrMetric.SESSION_TOTAL_DURATION_SECONDS,
    -> formatMinSec(value.roundToInt())
    ExercisePrMetric.MAX_DISTANCE_METERS,
    ExercisePrMetric.SESSION_TOTAL_DISTANCE_METERS,
    -> "${formatDistanceValue(value, distanceUnit)} ${distanceUnit.label}"
}

internal fun formatWorkoutPrLabel(metric: WorkoutPrMetric): String = when (metric) {
    WorkoutPrMetric.EXTERNAL_TONNAGE_KG -> "Тоннаж тренировки"
    WorkoutPrMetric.ESTIMATED_TONNAGE_KG -> "Расчётный тоннаж тренировки"
    WorkoutPrMetric.LOGGED_SETS -> "Подходы тренировки"
    WorkoutPrMetric.TOTAL_REPS -> "Повторения тренировки"
    WorkoutPrMetric.TOTAL_DISTANCE_METERS -> "Дистанция тренировки"
    WorkoutPrMetric.TOTAL_DURATION_SECONDS -> "Время тренировки"
}

internal fun formatWorkoutPrValue(metric: WorkoutPrMetric, value: Double): String = when (metric) {
    WorkoutPrMetric.ESTIMATED_TONNAGE_KG,
    WorkoutPrMetric.EXTERNAL_TONNAGE_KG -> "${formatDecimal(value)} кг"
    WorkoutPrMetric.LOGGED_SETS -> "${value.roundToInt()} подх."
    WorkoutPrMetric.TOTAL_REPS -> "${value.roundToInt()} повт."
    WorkoutPrMetric.TOTAL_DISTANCE_METERS -> "${formatDistanceValue(value, DistanceUnit.METERS)} м"
    WorkoutPrMetric.TOTAL_DURATION_SECONDS -> formatMinSec(value.roundToInt())
}

internal fun formatWeekPrLabel(metric: WeekPrMetric): String = when (metric) {
    WeekPrMetric.EXTERNAL_TONNAGE_KG -> "Тоннаж недели"
    WeekPrMetric.ESTIMATED_TONNAGE_KG -> "Расчётный тоннаж недели"
    WeekPrMetric.LOGGED_SETS -> "Подходы недели"
    WeekPrMetric.TOTAL_REPS -> "Повторения недели"
    WeekPrMetric.TOTAL_DISTANCE_METERS -> "Дистанция недели"
    WeekPrMetric.TOTAL_DURATION_SECONDS -> "Время недели"
    WeekPrMetric.COMPLETED_WORKOUTS -> "Тренировки недели"
    WeekPrMetric.TRAINING_DAYS -> "Тренировочные дни недели"
}

internal fun formatWeekPrValue(metric: WeekPrMetric, value: Double): String = when (metric) {
    WeekPrMetric.ESTIMATED_TONNAGE_KG,
    WeekPrMetric.EXTERNAL_TONNAGE_KG -> "${formatDecimal(value)} кг"
    WeekPrMetric.LOGGED_SETS -> "${value.roundToInt()} подх."
    WeekPrMetric.TOTAL_REPS -> "${value.roundToInt()} повт."
    WeekPrMetric.TOTAL_DISTANCE_METERS -> "${formatDistanceValue(value, DistanceUnit.METERS)} м"
    WeekPrMetric.TOTAL_DURATION_SECONDS -> formatMinSec(value.roundToInt())
    WeekPrMetric.COMPLETED_WORKOUTS -> "${value.roundToInt()} трен."
    WeekPrMetric.TRAINING_DAYS -> "${value.roundToInt()} дн."
}

private val METRIC_VALUE_UNIT_REGEX = Regex("^([\\d.,:–\\-+]+)\\s+([^\\d\\s].*)$")

internal fun splitMetricValueAndUnit(text: String): Pair<String, String?> {
    val trimmed = text.trim()
    val match = METRIC_VALUE_UNIT_REGEX.matchEntire(trimmed) ?: return trimmed to null
    return match.groupValues[1] to match.groupValues[2]
}

internal fun streakCategoryLabel(category: WeeklyStreakCategory): String = when (category) {
    WeeklyStreakCategory.ONE_DAY -> "≥1 дн./нед."
    WeeklyStreakCategory.TWO_DAYS -> "≥2 дн./нед."
    WeeklyStreakCategory.THREE_DAYS -> "≥3 дн./нед."
}

private const val TIER_MILESTONE = 1
private const val TIER_SET_PEAK = 2
private const val TIER_ESTIMATED_ONE_RM = 3
private const val TIER_WORKOUT_OR_WEEK_PR = 4
private const val TIER_EXERCISE_VOLUME = 5
private const val TIER_SPECIFIC_WEIGHT_OR_REPS = 6
