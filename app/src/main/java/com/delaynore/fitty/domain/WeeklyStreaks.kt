package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max

internal enum class StreakCategory(val requiredDaysPerWeek: Int) {
    ONE_DAY(1),
    TWO_DAYS(2),
    THREE_DAYS(3),
}

internal enum class StreakEventKind {
    NEW_RECORD,
    RECORD_MATCHED,
    MILESTONE_REACHED,
}

internal data class StreakEvent(
    val category: StreakCategory,
    val kind: StreakEventKind,
    val lengthWeeks: Int,
    val previousBestWeeks: Int? = null,
    val milestoneWeeks: Int? = null,
    val weekStart: LocalDate,
    val sessionId: Long,
    val achievedAtMillis: Long,
)

internal data class StreakRun(
    val startWeek: LocalDate,
    val endWeek: LocalDate,
    val lengthWeeks: Int,
) {
    val startDate: LocalDate get() = startWeek
    val endDate: LocalDate get() = endWeek.plusDays(6)
}

internal data class WeeklyStreakStatus(
    val category: StreakCategory,
    val currentLengthWeeks: Int,
    val currentRun: StreakRun?,
    val bestRun: StreakRun?,
    val currentWeekTrainingDays: Int,
    val remainingDaysInCurrentWeek: Int,
    val isCurrentWeekSatisfied: Boolean,
    val achievedMilestones: List<Int>,
    val nextMilestoneWeeks: Int,
    val nextUnachievedMilestoneWeeks: Int,
) {
    val bestLengthWeeks: Int get() = bestRun?.lengthWeeks ?: 0
}

internal data class WeeklyStreakHistory(
    val statuses: Map<StreakCategory, WeeklyStreakStatus>,
    val eventsBySessionId: Map<Long, List<StreakEvent>>,
) {
    fun status(category: StreakCategory): WeeklyStreakStatus = statuses.getValue(category)

    fun events(sessionId: Long): List<StreakEvent> = eventsBySessionId[sessionId].orEmpty()
}

private val BASE_STREAK_MILESTONES: List<Int> = listOf(4, 8, 12, 26, 52)

internal fun isStreakMilestone(weeks: Int): Boolean = when {
    weeks <= 0 -> false
    weeks <= 52 -> weeks in BASE_STREAK_MILESTONES
    else -> (weeks - 52) % 26 == 0
}

internal fun nextStreakMilestoneAfter(weeks: Int): Int {
    for (milestone in BASE_STREAK_MILESTONES) {
        if (milestone > weeks) return milestone
    }
    val offsetFrom52 = weeks - 52
    val nextStep = (offsetFrom52 / 26) + 1
    return 52 + nextStep * 26
}

internal fun calculateWeeklyStreaks(
    completedSessions: List<WorkoutSession>,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): WeeklyStreakHistory {
    val currentWeekStart = calendarWeekStart(today)
    val ordered = chronologicalCompletedSessions(completedSessions)

    val daysByWeek = linkedMapOf<LocalDate, LinkedHashSet<LocalDate>>()
    val qualifyingSessions = mutableMapOf<StreakCategory, LinkedHashMap<LocalDate, Pair<Long, Long>>>()
    for (category in StreakCategory.entries) {
        qualifyingSessions[category] = linkedMapOf()
    }

    for (session in ordered) {
        val finishedAt = session.summary.finishedAtMillis ?: continue
        val date = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        val weekStart = calendarWeekStart(date)
        if (weekStart.isAfter(currentWeekStart)) continue

        val weekDates = daysByWeek.getOrPut(weekStart) { linkedSetOf() }
        val wasAdded = weekDates.add(date)
        if (!wasAdded) continue

        for (category in StreakCategory.entries) {
            if (weekDates.size == category.requiredDaysPerWeek) {
                qualifyingSessions.getValue(category)[weekStart] = session.summary.id to finishedAt
            }
        }
    }

    val eventsBySessionId = linkedMapOf<Long, MutableList<StreakEvent>>()
    val statuses = linkedMapOf<StreakCategory, WeeklyStreakStatus>()

    for (category in StreakCategory.entries) {
        val weeksMap = qualifyingSessions.getValue(category)
        val sortedWeeks = weeksMap.keys.sorted()

        val runs = mutableListOf<StreakRun>()
        var currentRunStart: LocalDate? = null
        var currentRunEnd: LocalDate? = null
        var currentRunLength = 0
        var hasClosedPriorRun = false
        var priorBestClosedLength = 0
        var currentRunCelebratedBest = false
        val achievedMilestones = linkedSetOf<Int>()

        fun closeCurrentRun() {
            val start = currentRunStart ?: return
            val end = currentRunEnd ?: return
            runs += StreakRun(startWeek = start, endWeek = end, lengthWeeks = currentRunLength)
            hasClosedPriorRun = true
            priorBestClosedLength = max(priorBestClosedLength, currentRunLength)
            currentRunStart = null
            currentRunEnd = null
            currentRunLength = 0
            currentRunCelebratedBest = false
        }

        for (weekStart in sortedWeeks) {
            val (sessionId, finishedAt) = weeksMap.getValue(weekStart)
            val prevEnd = currentRunEnd
            if (prevEnd == null || weekStart != prevEnd.plusWeeks(1)) {
                if (prevEnd != null) {
                    closeCurrentRun()
                }
                currentRunStart = weekStart
                currentRunLength = 1
                currentRunCelebratedBest = false
            } else {
                currentRunLength += 1
            }
            currentRunEnd = weekStart

            if (hasClosedPriorRun) {
                when {
                    currentRunLength == priorBestClosedLength -> {
                        eventsBySessionId.getOrPut(sessionId) { mutableListOf() } += StreakEvent(
                            category = category,
                            kind = StreakEventKind.RECORD_MATCHED,
                            lengthWeeks = currentRunLength,
                            previousBestWeeks = priorBestClosedLength,
                            weekStart = weekStart,
                            sessionId = sessionId,
                            achievedAtMillis = finishedAt,
                        )
                    }
                    currentRunLength > priorBestClosedLength && !currentRunCelebratedBest -> {
                        currentRunCelebratedBest = true
                        eventsBySessionId.getOrPut(sessionId) { mutableListOf() } += StreakEvent(
                            category = category,
                            kind = StreakEventKind.NEW_RECORD,
                            lengthWeeks = currentRunLength,
                            previousBestWeeks = priorBestClosedLength,
                            weekStart = weekStart,
                            sessionId = sessionId,
                            achievedAtMillis = finishedAt,
                        )
                    }
                }
            }

            if (isStreakMilestone(currentRunLength) && achievedMilestones.add(currentRunLength)) {
                eventsBySessionId.getOrPut(sessionId) { mutableListOf() } += StreakEvent(
                    category = category,
                    kind = StreakEventKind.MILESTONE_REACHED,
                    lengthWeeks = currentRunLength,
                    milestoneWeeks = currentRunLength,
                    weekStart = weekStart,
                    sessionId = sessionId,
                    achievedAtMillis = finishedAt,
                )
            }
        }

        val runStart = currentRunStart
        val runEnd = currentRunEnd
        val lastRun = if (runStart != null && runEnd != null) {
            val run = StreakRun(startWeek = runStart, endWeek = runEnd, lengthWeeks = currentRunLength)
            runs += run
            run
        } else {
            null
        }

        val lastWeek = lastRun?.endWeek
        val isCurrentWeekSatisfied = lastWeek == currentWeekStart
        val activeRun = lastRun?.takeIf {
            it.endWeek == currentWeekStart || it.endWeek == currentWeekStart.minusWeeks(1)
        }
        val currentLengthWeeks = activeRun?.lengthWeeks ?: 0
        val currentWeekTrainingDays = daysByWeek[currentWeekStart]?.size ?: 0
        val remainingDaysInCurrentWeek = if (isCurrentWeekSatisfied) {
            0
        } else {
            (category.requiredDaysPerWeek - currentWeekTrainingDays).coerceAtLeast(0)
        }
        val bestRun = runs.maxByOrNull { it.lengthWeeks }
        val bestLength = bestRun?.lengthWeeks ?: 0

        statuses[category] = WeeklyStreakStatus(
            category = category,
            currentLengthWeeks = currentLengthWeeks,
            currentRun = activeRun,
            bestRun = bestRun,
            currentWeekTrainingDays = currentWeekTrainingDays,
            remainingDaysInCurrentWeek = remainingDaysInCurrentWeek,
            isCurrentWeekSatisfied = isCurrentWeekSatisfied,
            achievedMilestones = achievedMilestones.sorted(),
            nextMilestoneWeeks = nextStreakMilestoneAfter(currentLengthWeeks),
            nextUnachievedMilestoneWeeks = nextStreakMilestoneAfter(bestLength),
        )
    }

    return WeeklyStreakHistory(
        statuses = statuses,
        eventsBySessionId = eventsBySessionId,
    )
}
