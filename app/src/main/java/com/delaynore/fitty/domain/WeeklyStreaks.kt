package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.LocalDate
import java.time.ZoneId

internal enum class WeeklyStreakCategory(val requiredDaysPerWeek: Int) {
    ONE_DAY(1),
    TWO_DAYS(2),
    THREE_DAYS(3),
}

internal enum class WeeklyStreakEventKind {
    MILESTONE,
    RECORD,
    RECORD_REPEAT,
}

internal data class WeeklyStreakEvent(
    val category: WeeklyStreakCategory,
    val sessionId: Long,
    val finishedAtMillis: Long,
    val weekStart: LocalDate,
    val kind: WeeklyStreakEventKind,
    val lengthWeeks: Int,
    val previousBestWeeks: Int? = null,
    val milestoneWeeks: Int? = null,
)

internal data class WeeklyStreakCategorySummary(
    val category: WeeklyStreakCategory,
    val currentLengthWeeks: Int,
    val bestLengthWeeks: Int,
    val bestStartWeek: LocalDate?,
    val bestEndWeek: LocalDate?,
    val remainingDaysInCurrentWeek: Int,
    val events: List<WeeklyStreakEvent>,
)

internal data class WeeklyStreaksSummary(
    val categories: List<WeeklyStreakCategorySummary>,
    val eventsBySession: Map<Long, List<WeeklyStreakEvent>>,
) {
    fun forCategory(category: WeeklyStreakCategory): WeeklyStreakCategorySummary =
        categories.first { it.category == category }
}

internal fun isWeeklyStreakMilestone(weeks: Int): Boolean =
    weeks in BASE_STREAK_MILESTONES || (weeks > 52 && (weeks - 52) % 26 == 0)

internal fun calculateWeeklyStreaks(
    completed: List<WorkoutSession>,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): WeeklyStreaksSummary {
    val sessions = aggregateCompletedSessions(completed, zoneId)
    val currentWeekStart = calendarWeekStart(today)
    val eventsBySession = linkedMapOf<Long, MutableList<WeeklyStreakEvent>>()

    val categorySummaries = WeeklyStreakCategory.entries.map { category ->
        evaluateCategory(
            category = category,
            sessions = sessions,
            currentWeekStart = currentWeekStart,
            eventsBySession = eventsBySession,
        )
    }

    return WeeklyStreaksSummary(
        categories = categorySummaries,
        eventsBySession = eventsBySession.mapValues { it.value.toList() },
    )
}

private fun evaluateCategory(
    category: WeeklyStreakCategory,
    sessions: List<AggregatedWorkoutSession>,
    currentWeekStart: LocalDate,
    eventsBySession: MutableMap<Long, MutableList<WeeklyStreakEvent>>,
): WeeklyStreakCategorySummary {
    val daysByWeek = linkedMapOf<LocalDate, MutableSet<LocalDate>>()
    val qualifyingTriggerByWeek = linkedMapOf<LocalDate, AggregatedWorkoutSession>()

    for (agg in sessions) {
        val days = daysByWeek.getOrPut(agg.weekStart) { mutableSetOf() }
        days.add(agg.localDate)
        if (agg.weekStart !in qualifyingTriggerByWeek && days.size >= category.requiredDaysPerWeek) {
            qualifyingTriggerByWeek[agg.weekStart] = agg
        }
    }

    val qualifyingWeeks = qualifyingTriggerByWeek.keys.sorted()
    val categoryEvents = mutableListOf<WeeklyStreakEvent>()
    val celebratedMilestones = mutableSetOf<Int>()

    var historicalBest: Int? = null
    var prevQualifyingWeek: LocalDate? = null
    var runStartWeek: LocalDate? = null
    var runLength = 0
    var recordCelebratedInRun = false
    var repeatCelebratedInRun = false

    var bestLength = 0
    var bestStartWeek: LocalDate? = null
    var bestEndWeek: LocalDate? = null

    fun recordEvent(event: WeeklyStreakEvent) {
        categoryEvents.add(event)
        eventsBySession.getOrPut(event.sessionId) { mutableListOf() }.add(event)
    }

    for (week in qualifyingWeeks) {
        val trigger = qualifyingTriggerByWeek.getValue(week)
        if (prevQualifyingWeek == null || week != prevQualifyingWeek.plusWeeks(1)) {
            if (runLength > 0) {
                historicalBest = maxOf(historicalBest ?: 0, runLength)
            }
            runStartWeek = week
            runLength = 1
            recordCelebratedInRun = false
            repeatCelebratedInRun = false
        } else {
            runLength++
        }
        prevQualifyingWeek = week

        if (runLength > bestLength) {
            bestLength = runLength
            bestStartWeek = runStartWeek
            bestEndWeek = week
        }

        if (isWeeklyStreakMilestone(runLength) && celebratedMilestones.add(runLength)) {
            recordEvent(
                WeeklyStreakEvent(
                    category = category,
                    sessionId = trigger.sessionId,
                    finishedAtMillis = trigger.finishedAtMillis,
                    weekStart = week,
                    kind = WeeklyStreakEventKind.MILESTONE,
                    lengthWeeks = runLength,
                    milestoneWeeks = runLength,
                ),
            )
        }

        val prevBest = historicalBest
        if (prevBest != null) {
            if (runLength == prevBest && !repeatCelebratedInRun) {
                repeatCelebratedInRun = true
                recordEvent(
                    WeeklyStreakEvent(
                        category = category,
                        sessionId = trigger.sessionId,
                        finishedAtMillis = trigger.finishedAtMillis,
                        weekStart = week,
                        kind = WeeklyStreakEventKind.RECORD_REPEAT,
                        lengthWeeks = runLength,
                        previousBestWeeks = prevBest,
                    ),
                )
            } else if (runLength > prevBest && !recordCelebratedInRun) {
                recordCelebratedInRun = true
                recordEvent(
                    WeeklyStreakEvent(
                        category = category,
                        sessionId = trigger.sessionId,
                        finishedAtMillis = trigger.finishedAtMillis,
                        weekStart = week,
                        kind = WeeklyStreakEventKind.RECORD,
                        lengthWeeks = runLength,
                        previousBestWeeks = prevBest,
                    ),
                )
            }
        }
    }

    val daysInCurrentWeek = daysByWeek[currentWeekStart]?.size ?: 0
    val remainingDays = maxOf(0, category.requiredDaysPerWeek - daysInCurrentWeek)

    val activeEndWeek = if (daysInCurrentWeek >= category.requiredDaysPerWeek) {
        currentWeekStart
    } else {
        currentWeekStart.minusWeeks(1)
    }

    var currentStreakLength = 0
    var cursor = activeEndWeek
    while (cursor in qualifyingTriggerByWeek) {
        currentStreakLength++
        cursor = cursor.minusWeeks(1)
    }

    return WeeklyStreakCategorySummary(
        category = category,
        currentLengthWeeks = currentStreakLength,
        bestLengthWeeks = bestLength,
        bestStartWeek = bestStartWeek,
        bestEndWeek = bestEndWeek,
        remainingDaysInCurrentWeek = remainingDays,
        events = categoryEvents.toList(),
    )
}

private val BASE_STREAK_MILESTONES = setOf(4, 8, 12, 26, 52)
