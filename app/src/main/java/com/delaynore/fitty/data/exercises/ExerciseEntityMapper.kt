package com.delaynore.fitty.data.exercises

import com.delaynore.fitty.data.local.BuiltInExerciseOverrideEntity
import com.delaynore.fitty.data.local.BuiltInVariantOverrideEntity
import com.delaynore.fitty.data.local.CustomExerciseEntity
import com.delaynore.fitty.data.local.CustomExerciseVariantEntity
import com.delaynore.fitty.data.local.OverrideState
import com.delaynore.fitty.data.local.PersonalOverrideState
import com.delaynore.fitty.data.local.StoredCustomExercise
import com.delaynore.fitty.data.local.VariantPersonalOverrideState
import com.delaynore.fitty.data.local.orderedVariants
import com.delaynore.fitty.domain.AdditionalEquipment
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.ChestAccent
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.EquipmentRequirement
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementFamily
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleCatalog
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantOverrides
import com.delaynore.fitty.domain.VariantPersonalOverrides
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.excludePrimaryFromAdditional
import com.delaynore.fitty.domain.isPrimaryEquipmentAllowed
import com.delaynore.fitty.domain.isWeightRecordingMethodValid
import com.delaynore.fitty.domain.normalizeEquipmentSelection
import com.delaynore.fitty.domain.recommendedWeightRecordingMethod

internal fun Exercise.Custom.toEntity(): CustomExerciseEntity = CustomExerciseEntity(
    id = id,
    name = name,
    type = type,
    primaryEquipment = primaryEquipment.encode(),
    weightRecordingMethod = weightRecordingMethod,
    primaryMovement = primaryMovement?.encode(),
    primaryMuscles = properties.muscles.primary.encodeEnumSet(),
    assistingMuscles = properties.muscles.assisting.encodeEnumSet(),
    chestAccents = properties.muscles.chestAccents.encodeEnumSet(),
    additionalMovements = properties.additionalMovements.encodeMovementSet(),
    additionalEquipment = properties.additionalEquipment.encodeEquipmentSet(),
    difficulty = properties.difficulty,
    technique = properties.technique,
    baseVariantId = baseVariant.id,
    baseVariantIsPerSideSet = baseVariant.isPerSideSet,
    isArchived = isArchived,
    bodyWeightParticipation = properties.bodyWeightParticipation,
)

internal fun StoredCustomExercise.toDomain(): Exercise.Custom = Exercise.Custom(
    id = exercise.id,
    name = exercise.name,
    type = exercise.type,
    primaryEquipment = exercise.primaryEquipment.decodePrimaryEquipment(),
    weightRecordingMethod = exercise.weightRecordingMethod,
    primaryMovement = exercise.primaryMovement?.decodeMovementSelection(),
    properties = ExerciseOverridableProperties(
        muscles = decodeMuscleMarkup(
            primary = exercise.primaryMuscles,
            assisting = exercise.assistingMuscles,
            chestAccents = exercise.chestAccents,
        ),
        additionalMovements = exercise.additionalMovements.decodeMovementSet(),
        additionalEquipment = exercise.additionalEquipment.decodeAdditionalEquipmentSet(),
        difficulty = exercise.difficulty,
        technique = exercise.technique,
        bodyWeightParticipation = exercise.bodyWeightParticipation,
    ),
    baseVariant = ExerciseVariant.Base(
        id = exercise.baseVariantId,
        isBuiltIn = false,
        isPerSideSet = exercise.baseVariantIsPerSideSet,
    ),
    namedVariants = orderedVariants().map(CustomExerciseVariantEntity::toDomain),
    isArchived = exercise.isArchived,
)

internal fun ExerciseVariant.Named.Custom.toEntity(
    exerciseId: String,
    position: Int,
): CustomExerciseVariantEntity {
    val muscles = overrides.muscles.encodeMuscles()
    val additionalMovements = overrides.additionalMovements.encodeOverride { it.encodeMovementSet() }
    val additionalEquipment = overrides.additionalEquipment.encodeOverride { it.encodeEquipmentSet() }
    val difficulty = overrides.difficulty.encodeOverride { it }
    val technique = overrides.technique.encodeOverride { it }
    val bodyWeightParticipation = overrides.bodyWeightParticipation.encodeOverride { it }

    return CustomExerciseVariantEntity(
        id = id,
        exerciseId = exerciseId,
        position = position,
        name = name,
        isPerSideSet = isPerSideSet,
        musclesState = muscles.state,
        primaryMuscles = muscles.primary,
        assistingMuscles = muscles.assisting,
        chestAccents = muscles.chestAccents,
        additionalMovementsState = additionalMovements.first,
        additionalMovements = additionalMovements.second,
        additionalEquipmentState = additionalEquipment.first,
        additionalEquipment = additionalEquipment.second,
        difficultyState = difficulty.first,
        difficulty = difficulty.second,
        techniqueState = technique.first,
        technique = technique.second,
        isArchived = isArchived,
        bodyWeightParticipationState = bodyWeightParticipation.first,
        bodyWeightParticipation = bodyWeightParticipation.second,
    )
}

internal fun CustomExerciseVariantEntity.toDomain(): ExerciseVariant.Named.Custom = ExerciseVariant.Named.Custom(
    id = id,
    name = name,
    isPerSideSet = isPerSideSet,
    overrides = VariantOverrides(
        muscles = decodeVariantMuscles(musclesState, primaryMuscles, assistingMuscles, chestAccents),
        additionalMovements = additionalMovementsState.decodeOverride(additionalMovements) { it.decodeMovementSet() },
        additionalEquipment = additionalEquipmentState.decodeOverride(additionalEquipment) {
            it.decodeAdditionalEquipmentSet()
        },
        difficulty = difficultyState.decodeOverride(difficulty) { it },
        technique = techniqueState.decodeOverride(technique) { it },
        bodyWeightParticipation = bodyWeightParticipationState.decodeOverride(bodyWeightParticipation) { it },
    ),
    isArchived = isArchived,
)

internal fun ExercisePersonalOverrides.toEntity(
    exerciseId: String,
    isArchived: Boolean = false,
): BuiltInExerciseOverrideEntity {
    val musclesParts = when (muscles) {
        PersonalPropertyOverride.None -> EncodedMuscles(PersonalOverrideState.NONE)
        PersonalPropertyOverride.Cleared -> EncodedMuscles(PersonalOverrideState.CLEARED)
        is PersonalPropertyOverride.Overridden -> muscles.value.encodeWithState(PersonalOverrideState.OVERRIDDEN)
    }
    val movementsParts = additionalMovements.encodePersonal { it.encodeMovementSet() }
    val equipmentParts = additionalEquipment.encodePersonal { it.encodeEquipmentSet() }
    val difficultyParts = difficulty.encodePersonal { it }
    val techniqueParts = technique.encodePersonal { it }
    val bodyWeightParts = bodyWeightParticipation.encodePersonal { it }

    return BuiltInExerciseOverrideEntity(
        exerciseId = exerciseId,
        musclesState = musclesParts.state,
        primaryMuscles = musclesParts.primary,
        assistingMuscles = musclesParts.assisting,
        chestAccents = musclesParts.chestAccents,
        additionalMovementsState = movementsParts.first,
        additionalMovements = movementsParts.second,
        additionalEquipmentState = equipmentParts.first,
        additionalEquipment = equipmentParts.second,
        difficultyState = difficultyParts.first,
        difficulty = difficultyParts.second,
        techniqueState = techniqueParts.first,
        technique = techniqueParts.second,
        isArchived = isArchived,
        bodyWeightParticipationState = bodyWeightParts.first,
        bodyWeightParticipation = bodyWeightParts.second,
    )
}

internal fun BuiltInExerciseOverrideEntity.toDomain(): ExercisePersonalOverrides = ExercisePersonalOverrides(
    muscles = when (musclesState) {
        PersonalOverrideState.NONE -> PersonalPropertyOverride.None
        PersonalOverrideState.CLEARED -> PersonalPropertyOverride.Cleared
        PersonalOverrideState.OVERRIDDEN -> PersonalPropertyOverride.Overridden(
            decodeMuscleMarkup(
                primary = primaryMuscles.orEmpty(),
                assisting = assistingMuscles.orEmpty(),
                chestAccents = chestAccents.orEmpty(),
            ),
        )
    },
    additionalMovements = additionalMovementsState.decodePersonal(additionalMovements) { it.decodeMovementSet() },
    additionalEquipment = additionalEquipmentState.decodePersonal(additionalEquipment) {
        it.decodeAdditionalEquipmentSet()
    },
    difficulty = difficultyState.decodePersonal(difficulty) { it },
    technique = techniqueState.decodePersonal(technique) { it },
    bodyWeightParticipation = bodyWeightParticipationState.decodePersonal(bodyWeightParticipation) { it },
)

internal fun VariantPersonalOverrides.toEntity(
    exerciseId: String,
    variantId: String,
    isArchived: Boolean = false,
): BuiltInVariantOverrideEntity {
    val musclesParts = when (muscles) {
        null -> EncodedMuscles(VariantPersonalOverrideState.NONE)
        VariantPropertyOverride.Inherited -> EncodedMuscles(VariantPersonalOverrideState.INHERITED)
        VariantPropertyOverride.Cleared -> EncodedMuscles(VariantPersonalOverrideState.CLEARED)
        is VariantPropertyOverride.Overridden -> muscles.value.encodeWithState(VariantPersonalOverrideState.OVERRIDDEN)
    }
    val movementsParts = additionalMovements.encodeVariantPersonal { it.encodeMovementSet() }
    val equipmentParts = additionalEquipment.encodeVariantPersonal { it.encodeEquipmentSet() }
    val difficultyParts = difficulty.encodeVariantPersonal { it }
    val techniqueParts = technique.encodeVariantPersonal { it }
    val bodyWeightParts = bodyWeightParticipation.encodeVariantPersonal { it }

    return BuiltInVariantOverrideEntity(
        variantId = variantId,
        exerciseId = exerciseId,
        musclesState = musclesParts.state,
        primaryMuscles = musclesParts.primary,
        assistingMuscles = musclesParts.assisting,
        chestAccents = musclesParts.chestAccents,
        additionalMovementsState = movementsParts.first,
        additionalMovements = movementsParts.second,
        additionalEquipmentState = equipmentParts.first,
        additionalEquipment = equipmentParts.second,
        difficultyState = difficultyParts.first,
        difficulty = difficultyParts.second,
        techniqueState = techniqueParts.first,
        technique = techniqueParts.second,
        isArchived = isArchived,
        bodyWeightParticipationState = bodyWeightParts.first,
        bodyWeightParticipation = bodyWeightParts.second,
    )
}

internal fun BuiltInVariantOverrideEntity.toDomain(): VariantPersonalOverrides = VariantPersonalOverrides(
    muscles = when (musclesState) {
        VariantPersonalOverrideState.NONE -> null
        VariantPersonalOverrideState.INHERITED -> VariantPropertyOverride.Inherited
        VariantPersonalOverrideState.CLEARED -> VariantPropertyOverride.Cleared
        VariantPersonalOverrideState.OVERRIDDEN -> VariantPropertyOverride.Overridden(
            decodeMuscleMarkup(
                primary = primaryMuscles.orEmpty(),
                assisting = assistingMuscles.orEmpty(),
                chestAccents = chestAccents.orEmpty(),
            ),
        )
    },
    additionalMovements = additionalMovementsState.decodeVariantPersonal(additionalMovements) {
        it.decodeMovementSet()
    },
    additionalEquipment = additionalEquipmentState.decodeVariantPersonal(additionalEquipment) {
        it.decodeAdditionalEquipmentSet()
    },
    difficulty = difficultyState.decodeVariantPersonal(difficulty) { it },
    technique = techniqueState.decodeVariantPersonal(technique) { it },
    bodyWeightParticipation = bodyWeightParticipationState.decodeVariantPersonal(bodyWeightParticipation) { it },
)

internal fun CatalogExercise.toDomainCustomExercise(
    existing: Exercise.Custom? = null,
): Exercise.Custom {
    val trimmedName = name.trim()
    require(trimmedName.isNotEmpty())
    val normalizedEquipment = normalizeEquipmentSelection(equipment)
    val mappedEquipmentKinds = if (normalizedEquipment == setOf(Equipment.NONE)) {
        emptySet()
    } else {
        normalizedEquipment.mapNotNullTo(LinkedHashSet(), Equipment::toEquipmentKind)
    }
    val preservedPrimary = (existing?.primaryEquipment as? PrimaryEquipment.Specific)
        ?.takeIf { it.equipment in mappedEquipmentKinds && isPrimaryEquipmentAllowed(type, it) }
    val primaryEquipment = when {
        preservedPrimary != null -> preservedPrimary
        normalizedEquipment == setOf(Equipment.NONE) && type != ExerciseType.WEIGHT_AND_REPS ->
            PrimaryEquipment.EquipmentFree
        else -> PrimaryEquipment.Unspecified
    }
    val additionalEquipment = excludePrimaryFromAdditional(
        primary = primaryEquipment,
        additional = mappedEquipmentKinds.mapTo(LinkedHashSet()) { kind ->
            AdditionalEquipment(kind, EquipmentRequirement.REQUIRED)
        },
    )
    val weightRecordingMethod = if (
        existing != null &&
        existing.primaryEquipment == primaryEquipment &&
        isWeightRecordingMethodValid(type, existing.weightRecordingMethod)
    ) {
        existing.weightRecordingMethod
    } else {
        recommendedWeightRecordingMethod(type, primaryEquipment)
    }
    val primaryMuscleId = primaryMuscle?.let(MuscleCatalog::fromLegacy)
    val cleanedAssisting = primaryMuscle?.let { assistingMuscles - it } ?: assistingMuscles
    val assistingMuscleIds = cleanedAssisting.mapTo(LinkedHashSet(), MuscleCatalog::fromLegacy)
    val preservedBaseVariant = existing?.baseVariant?.let { base ->
        if (type == ExerciseType.DISTANCE) base.copy(isPerSideSet = false) else base
    } ?: ExerciseVariant.Base(id = "$id:base", isBuiltIn = false)

    return Exercise.Custom(
        id = id,
        name = trimmedName,
        type = type,
        primaryEquipment = primaryEquipment,
        weightRecordingMethod = weightRecordingMethod,
        primaryMovement = existing?.primaryMovement,
        properties = ExerciseOverridableProperties(
            muscles = MuscleMarkup(
                primary = primaryMuscleId?.let(::setOf) ?: emptySet(),
                assisting = assistingMuscleIds,
            ),
            additionalMovements = if (existing?.primaryMovement != null) {
                existing.properties.additionalMovements
            } else {
                emptySet()
            },
            additionalEquipment = additionalEquipment,
            difficulty = difficulty,
            technique = technique?.trim()?.takeIf(String::isNotEmpty),
            bodyWeightParticipation = existing?.properties?.bodyWeightParticipation
                ?: BodyWeightParticipation.UNSPECIFIED,
        ),
        baseVariant = preservedBaseVariant,
        namedVariants = existing?.namedVariants
            ?.map { variant ->
                val adjustedVariant = if (type == ExerciseType.DISTANCE) {
                    variant.copy(isPerSideSet = false)
                } else {
                    variant
                }
                if (primaryEquipment == PrimaryEquipment.EquipmentFree) {
                    adjustedVariant.copy(
                        overrides = adjustedVariant.overrides.copy(
                            additionalEquipment = if (adjustedVariant.overrides.additionalEquipment is VariantPropertyOverride.Overridden) {
                                VariantPropertyOverride.Cleared
                            } else {
                                adjustedVariant.overrides.additionalEquipment
                            },
                        ),
                    )
                } else {
                    adjustedVariant
                }
            }
            .orEmpty(),
    )
}

internal fun Equipment.toEquipmentKind(): EquipmentKind? = when (this) {
    Equipment.NONE -> null
    Equipment.BAND -> EquipmentKind.BAND
    Equipment.BARBELL -> EquipmentKind.BARBELL
    Equipment.BENCH -> EquipmentKind.BENCH
    Equipment.CABLE -> EquipmentKind.CABLE
    Equipment.DUMBBELLS -> EquipmentKind.DUMBBELLS
    Equipment.MACHINE -> EquipmentKind.MACHINE
    Equipment.PLATES -> EquipmentKind.PLATES
    Equipment.PULL_UP_BAR -> EquipmentKind.PULL_UP_BAR
    Equipment.RACK -> EquipmentKind.RACK
    Equipment.WEIGHT_BELT -> EquipmentKind.WEIGHT_BELT
}

internal fun PrimaryEquipment.encode(): String = when (this) {
    PrimaryEquipment.EquipmentFree -> "EQUIPMENT_FREE"
    PrimaryEquipment.Unspecified -> "UNSPECIFIED"
    is PrimaryEquipment.Specific -> "SPECIFIC:${equipment.name}"
}

internal fun String.decodePrimaryEquipment(): PrimaryEquipment = when {
    this == "EQUIPMENT_FREE" -> PrimaryEquipment.EquipmentFree
    this == "UNSPECIFIED" -> PrimaryEquipment.Unspecified
    startsWith("SPECIFIC:") -> PrimaryEquipment.Specific(
        EquipmentKind.valueOf(removePrefix("SPECIFIC:")),
    )
    else -> error("Unknown primaryEquipment encoding: $this")
}

internal fun MovementSelection.encode(): String = when (this) {
    is MovementSelection.FamilyOnly -> "FAMILY:${family.name}"
    is MovementSelection.Specific -> "MOVEMENT:${movement.name}"
}

internal fun String.decodeMovementSelection(): MovementSelection = when {
    startsWith("FAMILY:") -> MovementSelection.FamilyOnly(MovementFamily.valueOf(removePrefix("FAMILY:")))
    startsWith("MOVEMENT:") -> MovementSelection.Specific(Movement.valueOf(removePrefix("MOVEMENT:")))
    else -> error("Unknown movementSelection encoding: $this")
}

internal fun Set<MovementSelection>.encodeMovementSet(): String =
    joinToString(",") { it.encode() }

internal fun String.decodeMovementSet(): Set<MovementSelection> =
    if (isEmpty()) emptySet() else split(',').mapTo(LinkedHashSet()) { it.decodeMovementSelection() }

internal fun Set<AdditionalEquipment>.encodeEquipmentSet(): String =
    joinToString(",") { "${it.equipment.name}:${it.requirement.name}" }

internal fun String.decodeAdditionalEquipmentSet(): Set<AdditionalEquipment> =
    if (isEmpty()) {
        emptySet()
    } else {
        split(',').mapTo(LinkedHashSet()) { token ->
            val parts = token.split(':')
            require(parts.size == 2) { "Invalid additionalEquipment token: $token" }
            AdditionalEquipment(
                equipment = EquipmentKind.valueOf(parts[0]),
                requirement = EquipmentRequirement.valueOf(parts[1]),
            )
        }
    }

internal fun <E : Enum<E>> Set<E>.encodeEnumSet(): String =
    joinToString(",") { it.name }

internal inline fun <reified E : Enum<E>> String.decodeEnumSet(): Set<E> =
    if (isEmpty()) emptySet() else split(',').mapTo(LinkedHashSet()) { enumValueOf<E>(it) }

internal fun decodeMuscleMarkup(
    primary: String,
    assisting: String,
    chestAccents: String,
): MuscleMarkup = MuscleMarkup(
    primary = primary.decodeEnumSet(),
    assisting = assisting.decodeEnumSet(),
    chestAccents = chestAccents.decodeEnumSet(),
)

private data class EncodedMuscles<S>(
    val state: S,
    val primary: String? = null,
    val assisting: String? = null,
    val chestAccents: String? = null,
)

private fun <S> MuscleMarkup.encodeWithState(state: S): EncodedMuscles<S> = EncodedMuscles(
    state = state,
    primary = primary.encodeEnumSet(),
    assisting = assisting.encodeEnumSet(),
    chestAccents = chestAccents.encodeEnumSet(),
)

private fun VariantPropertyOverride<MuscleMarkup>.encodeMuscles(): EncodedMuscles<OverrideState> = when (this) {
    VariantPropertyOverride.Inherited -> EncodedMuscles(OverrideState.INHERITED)
    VariantPropertyOverride.Cleared -> EncodedMuscles(OverrideState.CLEARED)
    is VariantPropertyOverride.Overridden -> value.encodeWithState(OverrideState.OVERRIDDEN)
}

private fun decodeVariantMuscles(
    state: OverrideState,
    primary: String?,
    assisting: String?,
    chestAccents: String?,
): VariantPropertyOverride<MuscleMarkup> = when (state) {
    OverrideState.INHERITED -> VariantPropertyOverride.Inherited
    OverrideState.CLEARED -> VariantPropertyOverride.Cleared
    OverrideState.OVERRIDDEN -> VariantPropertyOverride.Overridden(
        decodeMuscleMarkup(
            primary = primary.orEmpty(),
            assisting = assisting.orEmpty(),
            chestAccents = chestAccents.orEmpty(),
        ),
    )
}

private inline fun <T, R> VariantPropertyOverride<T>.encodeOverride(
    encode: (T) -> R,
): Pair<OverrideState, R?> = when (this) {
    VariantPropertyOverride.Inherited -> OverrideState.INHERITED to null
    VariantPropertyOverride.Cleared -> OverrideState.CLEARED to null
    is VariantPropertyOverride.Overridden -> OverrideState.OVERRIDDEN to encode(value)
}

private inline fun <T, R> OverrideState.decodeOverride(
    raw: R?,
    decode: (R) -> T,
): VariantPropertyOverride<T> = when (this) {
    OverrideState.INHERITED -> VariantPropertyOverride.Inherited
    OverrideState.CLEARED -> VariantPropertyOverride.Cleared
    OverrideState.OVERRIDDEN -> VariantPropertyOverride.Overridden(
        decode(requireNotNull(raw) { "Missing overridden payload for OVERRIDDEN state" }),
    )
}

private inline fun <T, R> PersonalPropertyOverride<T>.encodePersonal(
    encode: (T) -> R,
): Pair<PersonalOverrideState, R?> = when (this) {
    PersonalPropertyOverride.None -> PersonalOverrideState.NONE to null
    PersonalPropertyOverride.Cleared -> PersonalOverrideState.CLEARED to null
    is PersonalPropertyOverride.Overridden -> PersonalOverrideState.OVERRIDDEN to encode(value)
}

private inline fun <T, R> PersonalOverrideState.decodePersonal(
    raw: R?,
    decode: (R) -> T,
): PersonalPropertyOverride<T> = when (this) {
    PersonalOverrideState.NONE -> PersonalPropertyOverride.None
    PersonalOverrideState.CLEARED -> PersonalPropertyOverride.Cleared
    PersonalOverrideState.OVERRIDDEN -> PersonalPropertyOverride.Overridden(
        decode(requireNotNull(raw) { "Missing overridden payload for OVERRIDDEN state" }),
    )
}

private inline fun <T, R> VariantPropertyOverride<T>?.encodeVariantPersonal(
    encode: (T) -> R,
): Pair<VariantPersonalOverrideState, R?> = when (this) {
    null -> VariantPersonalOverrideState.NONE to null
    VariantPropertyOverride.Inherited -> VariantPersonalOverrideState.INHERITED to null
    VariantPropertyOverride.Cleared -> VariantPersonalOverrideState.CLEARED to null
    is VariantPropertyOverride.Overridden -> VariantPersonalOverrideState.OVERRIDDEN to encode(value)
}

private inline fun <T, R> VariantPersonalOverrideState.decodeVariantPersonal(
    raw: R?,
    decode: (R) -> T,
): VariantPropertyOverride<T>? = when (this) {
    VariantPersonalOverrideState.NONE -> null
    VariantPersonalOverrideState.INHERITED -> VariantPropertyOverride.Inherited
    VariantPersonalOverrideState.CLEARED -> VariantPropertyOverride.Cleared
    VariantPersonalOverrideState.OVERRIDDEN -> VariantPropertyOverride.Overridden(
        decode(requireNotNull(raw) { "Missing overridden payload for OVERRIDDEN state" }),
    )
}
