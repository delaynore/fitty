package com.delaynore.fitty.data.exercises

import com.delaynore.fitty.domain.AdditionalEquipment
import com.delaynore.fitty.domain.EffectiveExerciseVariant
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.PrimaryEquipment

/**
 * Projects a domain [Exercise] (via its base variant) into the legacy [CatalogExercise]
 * representation used by existing catalog, program, and workout screens until the UI spec lands.
 */
internal fun Exercise.toLegacyCatalogExercise(): CatalogExercise =
    resolveBaseVariant().toLegacyCatalogExercise()

internal fun EffectiveExerciseVariant.toLegacyCatalogExercise(): CatalogExercise {
    val primaryLegacyMuscles = muscles.primary.mapNotNull(MuscleId::toLegacyMuscleGroup)
    val primaryMuscle = primaryLegacyMuscles.firstOrNull()
    val assistingMuscles = buildSet {
        addAll(primaryLegacyMuscles.drop(1))
        muscles.assisting.mapNotNullTo(this, MuscleId::toLegacyMuscleGroup)
        if (primaryMuscle != null) {
            remove(primaryMuscle)
        }
    }
    return CatalogExercise(
        id = exerciseId,
        name = displayName,
        type = type,
        equipment = toLegacyEquipmentSet(primaryEquipment, additionalEquipment),
        primaryMuscle = primaryMuscle,
        assistingMuscles = assistingMuscles,
        difficulty = difficulty,
        technique = technique,
        variantId = variantId,
        variantName = variantName,
    )
}

private fun toLegacyEquipmentSet(
    primary: PrimaryEquipment,
    additional: Set<AdditionalEquipment>,
): Set<Equipment> = when (primary) {
    PrimaryEquipment.EquipmentFree -> setOf(Equipment.NONE)
    PrimaryEquipment.Unspecified -> additional
        .filter(AdditionalEquipment::isRequired)
        .mapNotNull { it.equipment.toLegacyEquipment() }
        .toSet()
    is PrimaryEquipment.Specific -> buildSet {
        primary.equipment.toLegacyEquipment()?.let(::add)
        additional
            .filter(AdditionalEquipment::isRequired)
            .mapNotNullTo(this) { it.equipment.toLegacyEquipment() }
    }
}

private fun EquipmentKind.toLegacyEquipment(): Equipment? = when (this) {
    EquipmentKind.BARBELL -> Equipment.BARBELL
    EquipmentKind.DUMBBELLS -> Equipment.DUMBBELLS
    EquipmentKind.PLATES -> Equipment.PLATES
    EquipmentKind.MACHINE -> Equipment.MACHINE
    EquipmentKind.CABLE -> Equipment.CABLE
    EquipmentKind.BENCH -> Equipment.BENCH
    EquipmentKind.RACK -> Equipment.RACK
    EquipmentKind.PULL_UP_BAR -> Equipment.PULL_UP_BAR
    EquipmentKind.BAND -> Equipment.BAND
    EquipmentKind.WEIGHT_BELT -> Equipment.WEIGHT_BELT
    EquipmentKind.KETTLEBELL,
    EquipmentKind.SMITH_MACHINE,
    EquipmentKind.GRAVITRON,
    EquipmentKind.DIP_BARS,
    EquipmentKind.LIFTING_BELT,
    EquipmentKind.STRAPS,
    -> null
}

private fun MuscleId.toLegacyMuscleGroup(): MuscleGroup? = when (this) {
    MuscleId.CHEST,
    MuscleId.PECTORALIS_MAJOR,
    MuscleId.PECTORALIS_MAJOR_CLAVICULAR,
    MuscleId.PECTORALIS_MAJOR_STERNOCOSTAL,
    MuscleId.PECTORALIS_MINOR,
    -> MuscleGroup.CHEST

    MuscleId.SHOULDERS,
    MuscleId.DELTOID,
    MuscleId.DELTOID_ANTERIOR,
    MuscleId.DELTOID_LATERAL,
    MuscleId.DELTOID_POSTERIOR,
    MuscleId.ROTATOR_CUFF,
    -> MuscleGroup.SHOULDERS

    MuscleId.TRAPEZIUS_UPPER -> MuscleGroup.UPPER_TRAPS

    MuscleId.LOWER_BACK,
    MuscleId.ERECTOR_SPINAE,
    -> MuscleGroup.LOWER_BACK

    MuscleId.BACK,
    MuscleId.LATISSIMUS_DORSI,
    MuscleId.TRAPEZIUS,
    MuscleId.TRAPEZIUS_MIDDLE,
    MuscleId.TRAPEZIUS_LOWER,
    MuscleId.RHOMBOIDS,
    MuscleId.TERES_MAJOR,
    -> MuscleGroup.BACK

    MuscleId.BICEPS,
    MuscleId.BICEPS_LONG_HEAD,
    MuscleId.BICEPS_SHORT_HEAD,
    MuscleId.BRACHIALIS,
    -> MuscleGroup.BICEPS

    MuscleId.TRICEPS,
    MuscleId.TRICEPS_LONG_HEAD,
    MuscleId.TRICEPS_LATERAL_HEAD,
    MuscleId.TRICEPS_MEDIAL_HEAD,
    -> MuscleGroup.TRICEPS

    MuscleId.FOREARMS,
    MuscleId.WRIST_FLEXORS,
    MuscleId.WRIST_EXTENSORS,
    MuscleId.BRACHIORADIALIS,
    -> MuscleGroup.FOREARMS

    MuscleId.ABS,
    MuscleId.RECTUS_ABDOMINIS,
    MuscleId.OBLIQUES,
    MuscleId.EXTERNAL_OBLIQUES,
    MuscleId.INTERNAL_OBLIQUES,
    MuscleId.TRANSVERSUS_ABDOMINIS,
    -> MuscleGroup.ABS

    MuscleId.GLUTES,
    MuscleId.GLUTEUS_MAXIMUS,
    MuscleId.GLUTEUS_MEDIUS,
    MuscleId.GLUTEUS_MINIMUS,
    -> MuscleGroup.GLUTES

    MuscleId.QUADRICEPS,
    MuscleId.RECTUS_FEMORIS,
    MuscleId.VASTUS_LATERALIS,
    MuscleId.VASTUS_MEDIALIS,
    MuscleId.VASTUS_INTERMEDIUS,
    -> MuscleGroup.QUADRICEPS

    MuscleId.HAMSTRINGS,
    MuscleId.BICEPS_FEMORIS,
    MuscleId.SEMITENDINOSUS,
    MuscleId.SEMIMEMBRANOSUS,
    -> MuscleGroup.HAMSTRINGS

    MuscleId.HIP_FLEXORS,
    MuscleId.ILIOPSOAS,
    -> MuscleGroup.HIP_FLEXORS

    MuscleId.CALVES,
    MuscleId.GASTROCNEMIUS,
    MuscleId.SOLEUS,
    -> MuscleGroup.CALVES

    MuscleId.ARMS,
    MuscleId.THIGH,
    MuscleId.HIP_ADDUCTORS,
    MuscleId.LOWER_LEG,
    MuscleId.TIBIALIS_ANTERIOR,
    MuscleId.NECK,
    MuscleId.NECK_FLEXORS,
    MuscleId.NECK_EXTENSORS,
    MuscleId.NECK_LATERAL_FLEXORS,
    MuscleId.CORE,
    MuscleId.HIP_EXTENSORS,
    MuscleId.HIP_ABDUCTORS,
    MuscleId.ELBOW_FLEXORS,
    MuscleId.ELBOW_EXTENSORS,
    -> null
}
