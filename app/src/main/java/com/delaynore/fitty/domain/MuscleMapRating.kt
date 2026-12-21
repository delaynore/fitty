package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal enum class MuscleMapRatingFilter {
    ALL,
    PRIMARY,
    ASSISTING,
}

internal enum class MuscleExerciseRole {
    PRIMARY,
    ASSISTING,
}

internal data class MuscleMapExerciseEntry(
    val exerciseId: String?,
    val exerciseName: String,
    val weekdays: List<DayOfWeek>,
    val role: MuscleExerciseRole,
    val setsCount: Int,
)

internal data class MuscleMapRatingEntry(
    val zone: MuscleMapZone,
    val loadLevel: MuscleLoadLevel,
    val primarySets: Int,
    val assistingSets: Int,
    val exercises: List<MuscleMapExerciseEntry>,
    val weekdays: List<DayOfWeek>,
)

internal data class MuscleMapRatingSummary(
    val entries: List<MuscleMapRatingEntry>,
    val hasUnmarkedStrengthExercises: Boolean,
    val hasDistanceExercises: Boolean,
)

private data class ExerciseRoleKey(
    val exerciseKey: String,
    val role: MuscleExerciseRole,
)

private class MutableExerciseAccumulator(
    val exerciseId: String?,
    var exerciseName: String,
    val role: MuscleExerciseRole,
) {
    val weekdays = linkedSetOf<DayOfWeek>()
    var setsCount = 0
}

private class MutableZoneAccumulator {
    var primarySets = 0
    var assistingSets = 0
    val weekdays = linkedSetOf<DayOfWeek>()
    val exercises = linkedMapOf<ExerciseRoleKey, MutableExerciseAccumulator>()
}

internal fun calculateMuscleMapRating(
    completedWorkouts: Iterable<WorkoutSession>,
    weekStart: LocalDate,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): MuscleMapRatingSummary {
    val normalizedStart = calendarWeekStart(weekStart)
    val weekEnd = normalizedStart.plusDays(6)
    val currentWeekStart = calendarWeekStart(today)
    val effectiveEnd = if (normalizedStart == currentWeekStart && today.isBefore(weekEnd)) {
        today
    } else {
        weekEnd
    }

    val zoneAccumulators = MuscleMapZone.entries.associateWith { MutableZoneAccumulator() }
    var hasUnmarkedStrengthExercises = false
    var hasDistanceExercises = false

    for (session in completedWorkouts) {
        val finishedAt = session.summary.finishedAtMillis ?: continue
        val localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate()
        if (localDate.isBefore(normalizedStart) || localDate.isAfter(effectiveEnd)) continue
        val dayOfWeek = localDate.dayOfWeek

        for (exercise in session.exercises) {
            val validSetsCount = exercise.sets.count { it.result.isValid() }
            if (validSetsCount == 0) continue

            if (exercise.type == ExerciseType.DISTANCE) {
                hasDistanceExercises = true
                continue
            }

            val markup = exercise.snapshot?.muscles ?: MuscleMarkup.EMPTY
            if (markup.primary.isEmpty() && markup.assisting.isEmpty()) {
                hasUnmarkedStrengthExercises = true
                continue
            }

            val participation = calculateMuscleParticipation(
                List(validSetsCount) {
                    MuscleSetRecord(
                        exerciseType = exercise.type,
                        markup = markup,
                    )
                },
            )
            val exerciseKey = exercise.catalogExerciseId ?: exercise.name

            for (zone in MuscleMapZone.entries) {
                val counts = countsForZone(participation, zone)
                if (counts.primarySets == 0 && counts.assistingSets == 0) continue

                val acc = zoneAccumulators.getValue(zone)
                acc.primarySets += counts.primarySets
                acc.assistingSets += counts.assistingSets
                acc.weekdays.add(dayOfWeek)

                if (counts.primarySets > 0) {
                    val key = ExerciseRoleKey(exerciseKey, MuscleExerciseRole.PRIMARY)
                    val exAcc = acc.exercises.getOrPut(key) {
                        MutableExerciseAccumulator(
                            exerciseId = exercise.catalogExerciseId,
                            exerciseName = exercise.name,
                            role = MuscleExerciseRole.PRIMARY,
                        )
                    }
                    exAcc.weekdays.add(dayOfWeek)
                    exAcc.setsCount += counts.primarySets
                }
                if (counts.assistingSets > 0) {
                    val key = ExerciseRoleKey(exerciseKey, MuscleExerciseRole.ASSISTING)
                    val exAcc = acc.exercises.getOrPut(key) {
                        MutableExerciseAccumulator(
                            exerciseId = exercise.catalogExerciseId,
                            exerciseName = exercise.name,
                            role = MuscleExerciseRole.ASSISTING,
                        )
                    }
                    exAcc.weekdays.add(dayOfWeek)
                    exAcc.setsCount += counts.assistingSets
                }
            }
        }
    }

    val entries = MuscleMapZone.entries
        .mapNotNull { zone ->
            val acc = zoneAccumulators.getValue(zone)
            if (acc.primarySets == 0 && acc.assistingSets == 0) return@mapNotNull null
            val counts = MuscleParticipationCounts(
                primarySets = acc.primarySets,
                assistingSets = acc.assistingSets,
            )
            MuscleMapRatingEntry(
                zone = zone,
                loadLevel = classifyMuscleLoadLevel(counts),
                primarySets = acc.primarySets,
                assistingSets = acc.assistingSets,
                exercises = acc.exercises.values.map { ex ->
                    MuscleMapExerciseEntry(
                        exerciseId = ex.exerciseId,
                        exerciseName = ex.exerciseName,
                        weekdays = ex.weekdays.sortedBy { it.value },
                        role = ex.role,
                        setsCount = ex.setsCount,
                    )
                },
                weekdays = acc.weekdays.sortedBy { it.value },
            )
        }
        .sortedWith(
            compareByDescending<MuscleMapRatingEntry> { it.primarySets }
                .thenByDescending { it.assistingSets }
                .thenBy { it.zone.ordinal },
        )

    return MuscleMapRatingSummary(
        entries = entries,
        hasUnmarkedStrengthExercises = hasUnmarkedStrengthExercises,
        hasDistanceExercises = hasDistanceExercises,
    )
}

internal fun filterMuscleMapRating(
    summary: MuscleMapRatingSummary,
    filter: MuscleMapRatingFilter,
): List<MuscleMapRatingEntry> = when (filter) {
    MuscleMapRatingFilter.ALL -> summary.entries
    MuscleMapRatingFilter.PRIMARY -> summary.entries
        .filter { it.primarySets > 0 }
        .map { entry ->
            val filteredExercises = entry.exercises.filter { it.role == MuscleExerciseRole.PRIMARY }
            entry.copy(
                exercises = filteredExercises,
                weekdays = filteredExercises.flatMap { it.weekdays }.distinct().sortedBy { it.value },
            )
        }
        .sortedWith(
            compareByDescending<MuscleMapRatingEntry> { it.primarySets }
                .thenByDescending { it.assistingSets }
                .thenBy { it.zone.ordinal },
        )

    MuscleMapRatingFilter.ASSISTING -> summary.entries
        .filter { it.assistingSets > 0 }
        .map { entry ->
            val filteredExercises = entry.exercises.filter { it.role == MuscleExerciseRole.ASSISTING }
            entry.copy(
                exercises = filteredExercises,
                weekdays = filteredExercises.flatMap { it.weekdays }.distinct().sortedBy { it.value },
            )
        }
        .sortedWith(
            compareByDescending<MuscleMapRatingEntry> { it.assistingSets }
                .thenByDescending { it.primarySets }
                .thenBy { it.zone.ordinal },
        )
}

private fun countsForZone(
    summary: MuscleParticipationSummary,
    zone: MuscleMapZone,
): MuscleParticipationCounts = when (zone) {
    MuscleMapZone.ABS -> summary.countForAnatomical(MuscleId.ABS)
    MuscleMapZone.BACK -> summary.countForAnatomical(MuscleId.BACK)
    MuscleMapZone.BICEPS -> summary.countForAnatomical(MuscleId.BICEPS)
    MuscleMapZone.CALVES -> summary.countForAnatomical(MuscleId.CALVES)
    MuscleMapZone.CHEST -> summary.countForAnatomical(MuscleId.CHEST)
    MuscleMapZone.FOREARMS -> summary.countForAnatomical(MuscleId.FOREARMS)
    MuscleMapZone.GLUTES -> summary.countForAnatomical(MuscleId.GLUTES)
    MuscleMapZone.HAMSTRINGS -> summary.countForAnatomical(MuscleId.HAMSTRINGS)
    MuscleMapZone.HIP_FLEXORS -> summary.countForFunctionalGroup(MuscleId.HIP_FLEXORS)
    MuscleMapZone.LOWER_BACK -> summary.countForAnatomical(MuscleId.LOWER_BACK)
    MuscleMapZone.QUADRICEPS -> summary.countForAnatomical(MuscleId.QUADRICEPS)
    MuscleMapZone.SHOULDERS -> summary.countForAnatomical(MuscleId.SHOULDERS)
    MuscleMapZone.TRICEPS -> summary.countForAnatomical(MuscleId.TRICEPS)
    MuscleMapZone.UPPER_TRAPS -> summary.countForAnatomical(MuscleId.TRAPEZIUS_UPPER)
}
