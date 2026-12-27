package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.WorkoutSession

internal data class TonnageTotals(
    val externalKg: Double?,
    val estimated: WorkoutEstimatedTonnage,
    val includesBodyWeight: Boolean,
)

internal data class TonnageComparison(
    val current: TonnageTotals,
    val previous: TonnageTotals?,
)

internal fun calculateTonnageTotals(
    sessions: List<WorkoutSession>,
    measurements: List<BodyMeasurementEntry>,
): TonnageTotals {
    val externalKg = sessions.mapNotNull { calculateWorkoutExternalTonnageKg(it.exercises) }
    val estimates = sessions.map { session ->
        calculateWorkoutEstimatedTonnage(session.exercises, session.bodyWeightKg(measurements))
    }
    val known = estimates.mapNotNull { it.tonnageKg }
    val isComplete = estimates.all { it.isComplete }
    val includesBodyWeight = sessions.any { session ->
        session.exercises.any { exercise ->
            exercise.snapshot?.bodyWeightParticipation != BodyWeightParticipation.NONE &&
                exercise.sets.any { it.result.type == ExerciseType.WEIGHT_AND_REPS || it.result.type == ExerciseType.REPS }
        }
    }
    val applicableSets = estimates.sumOf { it.totalApplicableSets }
    return TonnageTotals(
        externalKg = externalKg.takeIf { it.isNotEmpty() }?.sum()
            ?: 0.0.takeIf { includesBodyWeight && applicableSets > 0 },
        estimated = WorkoutEstimatedTonnage(
            tonnageKg = known.takeIf { it.isNotEmpty() }?.sum(),
            isComplete = isComplete,
            isLowerBound = !isComplete && known.isNotEmpty(),
            completeSets = estimates.sumOf { it.completeSets },
            totalApplicableSets = applicableSets,
            incompleteExercises = estimates.flatMap { it.incompleteExercises },
        ),
        includesBodyWeight = includesBodyWeight,
    )
}

internal fun WorkoutSession.bodyWeightKg(measurements: List<BodyMeasurementEntry>): Double? =
    summary.startedAtMillis?.let { resolveBodyWeightAtOrBefore(it, measurements)?.weightKg }

internal data class BodyWeightLoadIncrease(
    val previousPerRepKg: Double,
    val currentPerRepKg: Double,
    val previousTonnageKg: Double,
    val currentTonnageKg: Double,
)

internal fun compareBodyWeightLoad(
    current: WorkoutSession,
    previous: WorkoutSession?,
    measurements: List<BodyMeasurementEntry>,
): Map<Long, BodyWeightLoadIncrease> {
    if (previous == null) return emptyMap()
    val currentWeight = current.bodyWeightKg(measurements) ?: return emptyMap()
    val previousWeight = previous.bodyWeightKg(measurements) ?: return emptyMap()
    if (currentWeight <= previousWeight) return emptyMap()

    return buildMap {
        for (exercise in current.exercises) {
            val snapshot = exercise.snapshot ?: continue
            if (snapshot.bodyWeightParticipation != BodyWeightParticipation.FULL) continue
            val prior = previous.exercises.lastOrNull {
                it.matchesExerciseHistoryFor(exercise, exercise.normalizedNameForMatch())
            } ?: continue
            if (prior.snapshot?.bodyWeightParticipation != BodyWeightParticipation.FULL) continue
            val results = exercise.sets.map { it.result }
            if (results.isEmpty() || results != prior.sets.map { it.result }) continue
            val currentLoads = results.map {
                calculateEstimatedSetLoad(it, snapshot.bodyWeightParticipation, snapshot.weightRecordingMethod,
                    currentWeight, snapshot.isPerSideSet)
            }
            val previousLoads = results.map {
                calculateEstimatedSetLoad(it, snapshot.bodyWeightParticipation, snapshot.weightRecordingMethod,
                    previousWeight, snapshot.isPerSideSet)
            }
            if ((currentLoads + previousLoads).any { !it.isComplete || it.perRepLoadKg == null }) continue
            put(exercise.id, BodyWeightLoadIncrease(
                previousPerRepKg = previousLoads.maxOf { requireNotNull(it.perRepLoadKg) },
                currentPerRepKg = currentLoads.maxOf { requireNotNull(it.perRepLoadKg) },
                previousTonnageKg = previousLoads.sumOf { requireNotNull(it.tonnageKg) },
                currentTonnageKg = currentLoads.sumOf { requireNotNull(it.tonnageKg) },
            ))
        }
    }
}
