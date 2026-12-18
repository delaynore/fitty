package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult

internal enum class WeightRecordingMethod(val label: String) {
    TOTAL_WEIGHT("Общий вес"),
    WEIGHT_PER_IMPLEMENT("Вес одного снаряда из пары"),
    ADDED_WEIGHT("Дополнительный вес"),
    MACHINE_LOAD("Вес тренажёра"),
    ASSISTANCE("Вес помощи"),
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
    val perRepExternalWeightKg = when (weightRecordingMethod) {
        WeightRecordingMethod.TOTAL_WEIGHT,
        WeightRecordingMethod.ADDED_WEIGHT,
        WeightRecordingMethod.MACHINE_LOAD,
        -> result.weightKg
        WeightRecordingMethod.WEIGHT_PER_IMPLEMENT -> result.weightKg * 2.0
        WeightRecordingMethod.ASSISTANCE -> 0.0
    }
    val sideMultiplier = if (isPerSideSet) 2 else 1
    return perRepExternalWeightKg * result.repetitions * sideMultiplier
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
