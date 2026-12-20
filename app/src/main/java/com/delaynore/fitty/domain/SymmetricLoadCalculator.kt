package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType

internal val BARBELL_BASE_PRESETS_KG: List<Double> = listOf(10.0, 15.0, 20.0)

internal data class SymmetricLoadCalculation(
    val totalWeightKg: Double,
    val baseKg: Double,
    val perSideKg: Double,
)

internal fun calculateSymmetricLoadKg(
    baseKg: Double,
    perSideKg: Double,
    mode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
): Double {
    require(baseKg.isFinite() && baseKg >= 0.0) { "Base weight must be non-negative: $baseKg" }
    require(perSideKg.isFinite() && perSideKg >= 0.0) { "Per-side weight must be non-negative: $perSideKg" }
    val effectiveBase = when (mode) {
        MachineStartingResistanceMode.FULL_WEIGHT -> baseKg
        MachineStartingResistanceMode.PLATES_ONLY -> 0.0
    }
    return effectiveBase + 2.0 * perSideKg
}

internal fun parseSymmetricLoadDraft(
    baseText: String,
    perSideText: String,
    mode: MachineStartingResistanceMode = MachineStartingResistanceMode.FULL_WEIGHT,
): SymmetricLoadCalculation? {
    val perSide = perSideText.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() && it >= 0.0 }
        ?: return null
    val base = when (mode) {
        MachineStartingResistanceMode.PLATES_ONLY -> 0.0
        MachineStartingResistanceMode.FULL_WEIGHT -> {
            val trimmed = baseText.trim().replace(',', '.')
            if (trimmed.isEmpty()) 0.0 else trimmed.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
        }
    }
    val total = calculateSymmetricLoadKg(baseKg = base, perSideKg = perSide, mode = mode)
    if (total <= 0.0) return null
    return SymmetricLoadCalculation(
        totalWeightKg = total,
        baseKg = base,
        perSideKg = perSide,
    )
}

internal fun supportsPlatesOnlyMode(
    exerciseType: ExerciseType,
    weightRecordingMethod: WeightRecordingMethod?,
    primaryEquipment: PrimaryEquipment,
): Boolean {
    if (exerciseType != ExerciseType.WEIGHT_AND_REPS) return false
    if (weightRecordingMethod == WeightRecordingMethod.MACHINE_LOAD) return true
    return primaryEquipment is PrimaryEquipment.Specific && primaryEquipment.equipment in setOf(
        EquipmentKind.MACHINE,
        EquipmentKind.CABLE,
        EquipmentKind.SMITH_MACHINE,
    )
}
