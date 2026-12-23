package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise

internal const val BAND_LOAD_WARNING =
    "Сопротивление резинки зависит от растяжения — сравнение со свободным весом условно."

internal enum class WeightRecordingMethod(val label: String) {
    TOTAL_WEIGHT("Общий вес"),
    WEIGHT_PER_IMPLEMENT("Вес одного снаряда из пары"),
    ADDED_WEIGHT("Дополнительный вес"),
    MACHINE_LOAD("Вес тренажёра"),
    ASSISTANCE("Вес помощи"),
}

internal enum class BodyWeightParticipation(val label: String) {
    NONE("Нет участия"),
    FULL("Полное"),
    PARTIAL("Частичное"),
    UNSPECIFIED("Не указано"),
}

internal enum class MachineStartingResistanceMode {
    FULL_WEIGHT,
    PLATES_ONLY,
}

internal fun recommendedWeightRecordingMethod(
    exerciseType: ExerciseType,
    primary: PrimaryEquipment,
): WeightRecordingMethod? {
    if (exerciseType != ExerciseType.WEIGHT_AND_REPS) return null
    return when (primary) {
        PrimaryEquipment.EquipmentFree -> null
        PrimaryEquipment.Unspecified -> WeightRecordingMethod.TOTAL_WEIGHT
        is PrimaryEquipment.Specific -> when (primary.equipment) {
            EquipmentKind.DUMBBELLS -> WeightRecordingMethod.WEIGHT_PER_IMPLEMENT
            EquipmentKind.PULL_UP_BAR, EquipmentKind.DIP_BARS -> WeightRecordingMethod.ADDED_WEIGHT
            EquipmentKind.MACHINE, EquipmentKind.CABLE, EquipmentKind.SMITH_MACHINE -> WeightRecordingMethod.MACHINE_LOAD
            EquipmentKind.GRAVITRON -> WeightRecordingMethod.ASSISTANCE
            EquipmentKind.BARBELL,
            EquipmentKind.KETTLEBELL,
            EquipmentKind.PLATES,
            EquipmentKind.BENCH,
            EquipmentKind.RACK,
            EquipmentKind.BAND,
            EquipmentKind.WEIGHT_BELT,
            EquipmentKind.LIFTING_BELT,
            EquipmentKind.STRAPS,
            -> WeightRecordingMethod.TOTAL_WEIGHT
        }
    }
}

internal fun isWeightRecordingMethodValid(
    exerciseType: ExerciseType,
    method: WeightRecordingMethod?,
): Boolean = when (exerciseType) {
    ExerciseType.WEIGHT_AND_REPS -> method != null
    ExerciseType.REPS, ExerciseType.DURATION, ExerciseType.DISTANCE -> method == null
}

internal fun isPerSideSetAllowed(exerciseType: ExerciseType): Boolean = when (exerciseType) {
    ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS, ExerciseType.DURATION -> true
    ExerciseType.DISTANCE -> false
}

internal fun calculateExternalTonnageKg(
    result: SetResult.WeightAndReps,
    weightRecordingMethod: WeightRecordingMethod,
    isPerSideSet: Boolean = false,
): Double {
    require(result.isValid()) { "Invalid set result: $result" }
    val sideMultiplier = if (isPerSideSet) 2 else 1
    return externalWeightPerRepKg(result.weightKg, weightRecordingMethod) * result.repetitions * sideMultiplier
}

internal fun externalWeightPerRepKg(rawWeightKg: Double, method: WeightRecordingMethod?): Double = when (method) {
    WeightRecordingMethod.TOTAL_WEIGHT,
    WeightRecordingMethod.ADDED_WEIGHT,
    WeightRecordingMethod.MACHINE_LOAD,
    -> rawWeightKg
    WeightRecordingMethod.WEIGHT_PER_IMPLEMENT -> rawWeightKg * 2.0
    WeightRecordingMethod.ASSISTANCE, null -> 0.0
}

internal data class SetVolume(
    val setCount: Int = 1,
    val externalTonnageKg: Double = 0.0,
    val repetitions: Int = 0,
    val durationSeconds: Int = 0,
    val distanceMeters: Double = 0.0,
)

internal fun calculateSetVolume(
    result: SetResult,
    weightRecordingMethod: WeightRecordingMethod? = null,
    isPerSideSet: Boolean = false,
): SetVolume {
    require(result.isValid()) { "Invalid set result: $result" }
    require(!isPerSideSet || isPerSideSetAllowed(result.type)) {
        "Per-side set is not allowed for ${result.type}"
    }
    require(isWeightRecordingMethodValid(result.type, weightRecordingMethod)) {
        "Weight recording method $weightRecordingMethod is not valid for ${result.type}"
    }
    val sideMultiplier = if (isPerSideSet) 2 else 1
    return when (result) {
        is SetResult.WeightAndReps -> SetVolume(
            setCount = 1,
            externalTonnageKg = calculateExternalTonnageKg(
                result = result,
                weightRecordingMethod = requireNotNull(weightRecordingMethod),
                isPerSideSet = isPerSideSet,
            ),
            repetitions = result.repetitions * sideMultiplier,
        )
        is SetResult.Reps -> SetVolume(
            setCount = 1,
            repetitions = result.repetitions * sideMultiplier,
        )
        is SetResult.Duration -> SetVolume(
            setCount = 1,
            durationSeconds = result.seconds * sideMultiplier,
        )
        is SetResult.Distance -> SetVolume(
            setCount = 1,
            distanceMeters = result.meters,
        )
    }
}

internal fun weightMeaningLabel(
    method: WeightRecordingMethod,
    isPerSideSet: Boolean = false,
): String {
    val base = when (method) {
        WeightRecordingMethod.TOTAL_WEIGHT -> "Общий вес с грифом"
        WeightRecordingMethod.WEIGHT_PER_IMPLEMENT -> "Вес одного снаряда из пары"
        WeightRecordingMethod.ADDED_WEIGHT -> "Дополнительный вес"
        WeightRecordingMethod.MACHINE_LOAD -> "Вес тренажёра"
        WeightRecordingMethod.ASSISTANCE -> "Вес помощи"
    }
    return if (isPerSideSet) "$base · на сторону" else base
}

internal fun weightColumnLabel(method: WeightRecordingMethod?): String = when (method) {
    WeightRecordingMethod.TOTAL_WEIGHT, null -> "Вес, кг"
    WeightRecordingMethod.WEIGHT_PER_IMPLEMENT -> "1 снаряд, кг"
    WeightRecordingMethod.ADDED_WEIGHT -> "Доп. вес, кг"
    WeightRecordingMethod.MACHINE_LOAD -> "Тренажёр, кг"
    WeightRecordingMethod.ASSISTANCE -> "Помощь, кг"
}

internal fun isBandPrimaryEquipment(primaryEquipment: PrimaryEquipment?): Boolean =
    (primaryEquipment as? PrimaryEquipment.Specific)?.equipment == EquipmentKind.BAND

internal fun calculateWorkoutExternalTonnageKg(exercises: List<WorkoutExercise>): Double? {
    var hasExternalTonnage = false
    var total = 0.0
    for (exercise in exercises) {
        if (exercise.type != ExerciseType.WEIGHT_AND_REPS || exercise.sets.isEmpty()) continue
        val method = exercise.snapshot?.weightRecordingMethod ?: WeightRecordingMethod.TOTAL_WEIGHT
        if (method == WeightRecordingMethod.ASSISTANCE) continue
        val isPerSideSet = exercise.snapshot?.isPerSideSet == true
        for (set in exercise.sets) {
            val weighted = set.result as? SetResult.WeightAndReps ?: continue
            if (!weighted.isValid()) continue
            hasExternalTonnage = true
            total += calculateExternalTonnageKg(
                result = weighted,
                weightRecordingMethod = method,
                isPerSideSet = isPerSideSet,
            )
        }
    }
    return if (hasExternalTonnage) total else null
}

internal fun convertPlatesOnlySetToFullWeight(
    set: LoggedSet,
    startingResistanceKg: Double,
): LoggedSet {
    require(startingResistanceKg.isFinite() && startingResistanceKg > 0.0) {
        "Starting resistance must be positive: $startingResistanceKg"
    }
    val weighted = set.result as? SetResult.WeightAndReps ?: return set
    return set.copy(
        result = weighted.copy(weightKg = weighted.weightKg + startingResistanceKg),
        calculatorBaseKg = set.calculatorBaseKg?.let { it + startingResistanceKg },
    )
}
