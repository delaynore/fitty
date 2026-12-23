package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

internal data class IndexedWeekSession(
    val session: WorkoutSession,
    val finishedAtMillis: Long,
    val localDate: LocalDate,
)

internal fun WorkoutSession.hasLoggedSets(): Boolean =
    exercises.any { exercise -> exercise.sets.any { it.result.isValid() } }

/**
 * Indexes finished workouts that logged at least one valid set, ordered by finish time then id.
 * Zero-set sessions never count as active workouts, matching the Dynamics series.
 */
internal fun indexWeeklyFactSessions(
    completedWorkouts: Iterable<WorkoutSession>,
    zoneId: ZoneId,
): List<IndexedWeekSession> = completedWorkouts
    .mapNotNull { session ->
        val finishedAt = session.summary.finishedAtMillis ?: return@mapNotNull null
        if (!session.hasLoggedSets()) return@mapNotNull null
        IndexedWeekSession(
            session = session,
            finishedAtMillis = finishedAt,
            localDate = Instant.ofEpochMilli(finishedAt).atZone(zoneId).toLocalDate(),
        )
    }
    .sortedWith(
        compareBy<IndexedWeekSession> { it.finishedAtMillis }
            .thenBy { it.session.summary.id },
    )

/** Workout duration for metrics. Excludes missing, non-positive, and forgotten-timer durations. */
internal fun IndexedWeekSession.validDurationMillis(): Long? {
    val startedAt = session.summary.startedAtMillis ?: return null
    val elapsed = finishedAtMillis - startedAt
    return elapsed.takeIf { it > 0L && it <= MAX_WORKOUT_DURATION_MILLIS }
}

internal class SetVolumeTotals {
    var weightedReps = 0
        private set
    var bodyweightReps = 0
        private set
    var externalTonnageKg = 0.0
        private set
    var distanceMeters = 0.0
        private set
    var durationExerciseSeconds = 0
        private set

    val totalReps: Int
        get() = weightedReps + bodyweightReps

    fun add(exercise: WorkoutExercise, validSets: List<LoggedSet>) {
        val weightMethod = exercise.effectiveWeightRecordingMethod()
        val isPerSideSet = exercise.snapshot?.isPerSideSet == true && isPerSideSetAllowed(exercise.type)
        for (set in validSets) {
            val volume = calculateSetVolume(
                result = set.result,
                weightRecordingMethod = weightMethod,
                isPerSideSet = isPerSideSet,
            )
            when (set.result) {
                is SetResult.WeightAndReps -> {
                    weightedReps += volume.repetitions
                    externalTonnageKg += volume.externalTonnageKg
                }
                is SetResult.Reps -> bodyweightReps += volume.repetitions
                is SetResult.Duration -> durationExerciseSeconds += volume.durationSeconds
                is SetResult.Distance -> distanceMeters += volume.distanceMeters
            }
        }
    }
}

internal fun pluralRussian(count: Int, one: String, few: String, many: String): String {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

internal fun formatWholeGroupedNumber(value: Double): String =
    formatHistoryGroupedNumber(value.roundToInt().toDouble())

internal fun formatWeeklyDistanceText(meters: Double): String =
    formatWeeklyDistance(meters).let { (value, unit) -> "$value $unit" }
