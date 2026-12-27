package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.LocalDate

internal fun calculateDynamicsTonnage(
    sessions: List<WorkoutSession>,
    measurements: List<BodyMeasurementEntry>,
): TonnageTotals {
    val total = calculateTonnageTotals(sessions, measurements)
    return if (total.externalKg == null && total.estimated.totalApplicableSets > 0) {
        total.copy(externalKg = 0.0)
    } else {
        total
    }
}

internal fun dynamicsWeekTonnage(
    today: LocalDate,
    firstWeek: LocalDate?,
    firstWeekIncomplete: Boolean,
    baseline: DynamicsComparisonBaseline,
    measurements: List<BodyMeasurementEntry>,
    sessionsByWeek: Map<LocalDate, List<Pair<LocalDate, WorkoutSession>>>,
): (LocalDate) -> TonnageComparison {
    val totals = mutableMapOf<Pair<LocalDate, Int>, TonnageTotals>()
    fun total(week: LocalDate, lastDay: Int): TonnageTotals =
        totals.getOrPut(week to lastDay) {
            val sessions = sessionsByWeek[week].orEmpty()
                .filter { (date, _) -> date.dayOfWeek.value <= lastDay }
                .map { (_, session) -> session }
            calculateDynamicsTonnage(sessions, measurements)
        }

    return { week ->
        val lastDay = if (week == calendarWeekStart(today)) today.dayOfWeek.value else 7
        val previous = when (baseline) {
            DynamicsComparisonBaseline.PreviousWeek -> week.minusWeeks(1)
                .takeIf { firstWeek != null && !it.isBefore(firstWeek) }
                ?.let { total(it, lastDay) }
            is DynamicsComparisonBaseline.ManualWeek -> total(calendarWeekStart(baseline.weekStart), lastDay)
            DynamicsComparisonBaseline.FourWeekAverage -> (1L..4L).map(week::minusWeeks)
                .filter { firstWeek != null && !it.isBefore(firstWeek) && !(firstWeekIncomplete && it == firstWeek) }
                .map { total(it, lastDay) }
                .let(::averageTonnage)
        }
        TonnageComparison(current = total(week, 7), previous = previous)
    }
}

private fun averageTonnage(weeks: List<TonnageTotals>): TonnageTotals? {
    if (weeks.isEmpty()) return null
    val knownExternal = weeks.mapNotNull { it.externalKg }
    val estimates = weeks.map { it.estimated }
    val knownEstimates = estimates.mapNotNull { it.tonnageKg }
    val estimate = knownEstimates.takeIf { it.isNotEmpty() }?.let { it.sum() / weeks.size }
    val complete = estimates.all { it.isComplete }
    return TonnageTotals(
        externalKg = knownExternal.takeIf { it.isNotEmpty() }?.let { it.sum() / weeks.size },
        estimated = WorkoutEstimatedTonnage(
            tonnageKg = estimate,
            isComplete = complete,
            isLowerBound = !complete && estimate != null,
            completeSets = estimates.sumOf { it.completeSets },
            totalApplicableSets = estimates.sumOf { it.totalApplicableSets },
            incompleteExercises = estimates.flatMap { it.incompleteExercises },
        ),
        includesBodyWeight = weeks.any { it.includesBodyWeight },
    )
}
