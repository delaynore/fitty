package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.workouts.SetResult

/**
 * Overridable properties that belong to an exercise card and serve as the fallback
 * when a variant property is [VariantPropertyOverride.Inherited].
 */
internal data class ExerciseOverridableProperties(
    val muscles: MuscleMarkup = MuscleMarkup.EMPTY,
    val additionalMovements: Set<MovementSelection> = emptySet(),
    val additionalEquipment: Set<AdditionalEquipment> = emptySet(),
    val difficulty: TechniqueDifficulty? = null,
    val technique: String? = null,
    val bodyWeightParticipation: BodyWeightParticipation = BodyWeightParticipation.UNSPECIFIED,
) {
    init {
        requireNoDuplicateAdditionalEquipment(additionalEquipment)
        require(technique == null || technique.isNotBlank()) {
            "Technique must be null rather than blank"
        }
    }

    companion object {
        val EMPTY = ExerciseOverridableProperties()
    }
}

/**
 * Three-state override value for a single variant property.
 */
internal sealed interface VariantPropertyOverride<out T> {
    data object Inherited : VariantPropertyOverride<Nothing>
    data class Overridden<out T>(val value: T) : VariantPropertyOverride<T>
    data object Cleared : VariantPropertyOverride<Nothing>
}

/**
 * Variant-level overrides for all five overridable exercise properties.
 */
internal data class VariantOverrides(
    val muscles: VariantPropertyOverride<MuscleMarkup> = VariantPropertyOverride.Inherited,
    val additionalMovements: VariantPropertyOverride<Set<MovementSelection>> = VariantPropertyOverride.Inherited,
    val additionalEquipment: VariantPropertyOverride<Set<AdditionalEquipment>> = VariantPropertyOverride.Inherited,
    val difficulty: VariantPropertyOverride<TechniqueDifficulty> = VariantPropertyOverride.Inherited,
    val technique: VariantPropertyOverride<String> = VariantPropertyOverride.Inherited,
    val bodyWeightParticipation: VariantPropertyOverride<BodyWeightParticipation> = VariantPropertyOverride.Inherited,
) {
    init {
        validateVariantOverrideValues(
            muscles = muscles,
            additionalMovements = additionalMovements,
            additionalEquipment = additionalEquipment,
            technique = technique,
        )
    }

    companion object {
        val ALL_INHERITED = VariantOverrides()
    }
}

/**
 * Three-state personal override for a single overridable property on a built-in exercise.
 */
internal sealed interface PersonalPropertyOverride<out T> {
    data object None : PersonalPropertyOverride<Nothing>
    data class Overridden<out T>(val value: T) : PersonalPropertyOverride<T>
    data object Cleared : PersonalPropertyOverride<Nothing>
}

/**
 * Personal overrides layered on top of a built-in exercise's default properties.
 */
internal data class ExercisePersonalOverrides(
    val muscles: PersonalPropertyOverride<MuscleMarkup> = PersonalPropertyOverride.None,
    val additionalMovements: PersonalPropertyOverride<Set<MovementSelection>> = PersonalPropertyOverride.None,
    val additionalEquipment: PersonalPropertyOverride<Set<AdditionalEquipment>> = PersonalPropertyOverride.None,
    val difficulty: PersonalPropertyOverride<TechniqueDifficulty> = PersonalPropertyOverride.None,
    val technique: PersonalPropertyOverride<String> = PersonalPropertyOverride.None,
    val bodyWeightParticipation: PersonalPropertyOverride<BodyWeightParticipation> = PersonalPropertyOverride.None,
) {
    init {
        validateOverriddenValues(
            muscles = (muscles as? PersonalPropertyOverride.Overridden)?.value,
            additionalMovements = (additionalMovements as? PersonalPropertyOverride.Overridden)?.value,
            additionalEquipment = (additionalEquipment as? PersonalPropertyOverride.Overridden)?.value,
            technique = (technique as? PersonalPropertyOverride.Overridden)?.value,
        )
    }

    val isEmpty: Boolean
        get() = muscles == PersonalPropertyOverride.None &&
            additionalMovements == PersonalPropertyOverride.None &&
            additionalEquipment == PersonalPropertyOverride.None &&
            difficulty == PersonalPropertyOverride.None &&
            technique == PersonalPropertyOverride.None &&
            bodyWeightParticipation == PersonalPropertyOverride.None

    fun applyTo(defaults: ExerciseOverridableProperties): ExerciseOverridableProperties =
        ExerciseOverridableProperties(
            muscles = muscles.resolve(defaults.muscles, MuscleMarkup.EMPTY),
            additionalMovements = additionalMovements.resolve(defaults.additionalMovements, emptySet()),
            additionalEquipment = additionalEquipment.resolve(defaults.additionalEquipment, emptySet()),
            difficulty = difficulty.resolve(defaults.difficulty, null),
            technique = technique.resolve(defaults.technique, null),
            bodyWeightParticipation = bodyWeightParticipation.resolve(
                defaults.bodyWeightParticipation,
                BodyWeightParticipation.UNSPECIFIED,
            ),
        )

    companion object {
        val NONE = ExercisePersonalOverrides()
    }
}

/**
 * Personal overrides layered on top of a built-in named variant's default overrides.
 * A `null` field keeps the built-in variant's original setting (preserving inheritance when applicable).
 */
internal data class VariantPersonalOverrides(
    val muscles: VariantPropertyOverride<MuscleMarkup>? = null,
    val additionalMovements: VariantPropertyOverride<Set<MovementSelection>>? = null,
    val additionalEquipment: VariantPropertyOverride<Set<AdditionalEquipment>>? = null,
    val difficulty: VariantPropertyOverride<TechniqueDifficulty>? = null,
    val technique: VariantPropertyOverride<String>? = null,
    val bodyWeightParticipation: VariantPropertyOverride<BodyWeightParticipation>? = null,
) {
    init {
        validateVariantOverrideValues(
            muscles = muscles,
            additionalMovements = additionalMovements,
            additionalEquipment = additionalEquipment,
            technique = technique,
        )
    }

    val isEmpty: Boolean
        get() = muscles == null &&
            additionalMovements == null &&
            additionalEquipment == null &&
            difficulty == null &&
            technique == null &&
            bodyWeightParticipation == null

    fun applyTo(defaults: VariantOverrides): VariantOverrides = VariantOverrides(
        muscles = muscles ?: defaults.muscles,
        additionalMovements = additionalMovements ?: defaults.additionalMovements,
        additionalEquipment = additionalEquipment ?: defaults.additionalEquipment,
        difficulty = difficulty ?: defaults.difficulty,
        technique = technique ?: defaults.technique,
        bodyWeightParticipation = bodyWeightParticipation ?: defaults.bodyWeightParticipation,
    )

    companion object {
        val NONE = VariantPersonalOverrides()
    }
}

/**
 * Execution variant of an [Exercise].
 */
internal sealed interface ExerciseVariant {
    val id: String
    val isBase: Boolean
    val isBuiltIn: Boolean
    val isCustom: Boolean
        get() = !isBuiltIn
    val name: String?
    val isPerSideSet: Boolean
    val isArchived: Boolean
    val effectiveOverrides: VariantOverrides

    data class Base(
        override val id: String,
        override val isBuiltIn: Boolean,
        override val isPerSideSet: Boolean = false,
    ) : ExerciseVariant {
        init {
            require(id.isNotBlank()) { "Variant id must not be blank" }
        }

        override val isBase: Boolean get() = true
        override val name: String? get() = null
        override val isArchived: Boolean get() = false
        override val effectiveOverrides: VariantOverrides get() = VariantOverrides.ALL_INHERITED
    }

    sealed interface Named : ExerciseVariant {
        override val isBase: Boolean get() = false
        override val name: String

        data class BuiltIn(
            override val id: String,
            override val name: String,
            override val isPerSideSet: Boolean = false,
            val defaultOverrides: VariantOverrides = VariantOverrides.ALL_INHERITED,
            val personalOverrides: VariantPersonalOverrides = VariantPersonalOverrides.NONE,
            override val isArchived: Boolean = false,
        ) : Named {
            init {
                require(id.isNotBlank()) { "Variant id must not be blank" }
                require(name.isNotBlank()) { "Named variant name must not be blank" }
            }

            override val isBuiltIn: Boolean get() = true
            override val effectiveOverrides: VariantOverrides
                get() = personalOverrides.applyTo(defaultOverrides)

            fun withPersonalOverrides(overrides: VariantPersonalOverrides): BuiltIn =
                copy(personalOverrides = overrides)

            fun resetPersonalOverrides(): BuiltIn =
                copy(personalOverrides = VariantPersonalOverrides.NONE)
        }

        data class Custom(
            override val id: String,
            override val name: String,
            override val isPerSideSet: Boolean = false,
            val overrides: VariantOverrides = VariantOverrides.ALL_INHERITED,
            override val isArchived: Boolean = false,
        ) : Named {
            init {
                require(id.isNotBlank()) { "Variant id must not be blank" }
                require(name.isNotBlank()) { "Named variant name must not be blank" }
            }

            override val isBuiltIn: Boolean get() = false
            override val effectiveOverrides: VariantOverrides get() = overrides
        }
    }
}

/**
 * Resolved view of an [ExerciseVariant] with all inheritance and overrides applied.
 */
internal data class EffectiveExerciseVariant(
    val exerciseId: String,
    val variantId: String,
    val exerciseName: String,
    val variantName: String?,
    val isBaseVariant: Boolean,
    val isBuiltInExercise: Boolean,
    val isBuiltInVariant: Boolean,
    val type: ExerciseType,
    val primaryEquipment: PrimaryEquipment,
    val additionalEquipment: Set<AdditionalEquipment>,
    val weightRecordingMethod: WeightRecordingMethod?,
    val isPerSideSet: Boolean,
    val muscles: MuscleMarkup,
    val movementClassification: ExerciseMovementClassification,
    val difficulty: TechniqueDifficulty?,
    val technique: String?,
    val bodyWeightParticipation: BodyWeightParticipation = BodyWeightParticipation.UNSPECIFIED,
    val isArchived: Boolean = false,
) {
    val displayName: String
        get() = if (variantName != null) "$exerciseName — $variantName" else exerciseName
    fun isEquipmentAvailable(availableEquipment: Set<EquipmentKind>): Boolean =
        isEquipmentAvailable(
            primary = primaryEquipment,
            additional = additionalEquipment,
            availableEquipment = availableEquipment,
        )

    fun toMuscleSetRecord(): MuscleSetRecord =
        MuscleSetRecord(
            exerciseType = type,
            markup = muscles,
        )

    fun toMovementSetSample(): MovementSetSample =
        MovementSetSample(
            exerciseType = type,
            classification = movementClassification,
        )

    fun calculateSetVolume(result: SetResult): SetVolume {
        require(result.type == type) {
            "Set result type ${result.type} does not match exercise type $type"
        }
        return calculateSetVolume(
            result = result,
            weightRecordingMethod = weightRecordingMethod,
            isPerSideSet = isPerSideSet,
        )
    }

    fun calculateExternalTonnageKg(result: SetResult.WeightAndReps): Double {
        require(type == ExerciseType.WEIGHT_AND_REPS) {
            "External tonnage requires WEIGHT_AND_REPS exercise type, got $type"
        }
        return calculateExternalTonnageKg(
            result = result,
            weightRecordingMethod = requireNotNull(weightRecordingMethod),
            isPerSideSet = isPerSideSet,
        )
    }
}

/**
 * Catalog exercise containing one base variant and zero or more named variants.
 */
internal sealed interface Exercise {
    val id: String
    val name: String
    val type: ExerciseType
    val primaryEquipment: PrimaryEquipment
    val weightRecordingMethod: WeightRecordingMethod?
    val primaryMovement: MovementSelection?
    val isBuiltIn: Boolean
    val isCustom: Boolean
        get() = !isBuiltIn
    val isArchived: Boolean
    val effectiveProperties: ExerciseOverridableProperties
    val baseVariant: ExerciseVariant.Base
    val namedVariants: List<ExerciseVariant.Named>

    val activeNamedVariants: List<ExerciseVariant.Named>
        get() = if (isArchived) emptyList() else namedVariants.filter { !it.isArchived }

    val archivedNamedVariants: List<ExerciseVariant.Named>
        get() = namedVariants.filter { it.isArchived }

    val variants: List<ExerciseVariant>
        get() = listOf(baseVariant) + namedVariants

    fun findVariant(variantId: String): ExerciseVariant? =
        variants.firstOrNull { it.id == variantId }

    fun resolveBaseVariant(): EffectiveExerciseVariant =
        resolveVariant(baseVariant)

    fun resolveVariant(variantId: String): EffectiveExerciseVariant? =
        findVariant(variantId)?.let(::resolveVariant)

    fun resolveAllVariants(): List<EffectiveExerciseVariant> =
        variants.map(::resolveVariant)

    fun resolveActiveVariants(): List<EffectiveExerciseVariant> =
        if (isArchived) emptyList() else (listOf(baseVariant) + activeNamedVariants).map(::resolveVariant)

    fun withPrimaryEquipment(
        primaryEquipment: PrimaryEquipment,
        weightRecordingMethod: WeightRecordingMethod? = this.weightRecordingMethod,
    ): Exercise

    private fun resolveVariant(variant: ExerciseVariant): EffectiveExerciseVariant {
        val parent = effectiveProperties
        val overrides = variant.effectiveOverrides
        val resolvedAdditionalMovements = overrides.additionalMovements.resolve(
            parentValue = parent.additionalMovements,
            clearedValue = emptySet(),
        )
        return EffectiveExerciseVariant(
            exerciseId = id,
            variantId = variant.id,
            exerciseName = name,
            variantName = variant.name,
            isBaseVariant = variant.isBase,
            isBuiltInExercise = isBuiltIn,
            isBuiltInVariant = variant.isBuiltIn,
            type = type,
            primaryEquipment = primaryEquipment,
            additionalEquipment = overrides.additionalEquipment.resolve(
                parentValue = parent.additionalEquipment,
                clearedValue = emptySet(),
            ),
            weightRecordingMethod = weightRecordingMethod,
            isPerSideSet = variant.isPerSideSet,
            muscles = overrides.muscles.resolve(
                parentValue = parent.muscles,
                clearedValue = MuscleMarkup.EMPTY,
            ),
            movementClassification = ExerciseMovementClassification.normalized(
                primary = primaryMovement,
                additional = resolvedAdditionalMovements,
            ),
            difficulty = overrides.difficulty.resolve(
                parentValue = parent.difficulty,
                clearedValue = null,
            ),
            technique = overrides.technique.resolve(
                parentValue = parent.technique,
                clearedValue = null,
            ),
            bodyWeightParticipation = overrides.bodyWeightParticipation.resolve(
                parentValue = parent.bodyWeightParticipation,
                clearedValue = BodyWeightParticipation.UNSPECIFIED,
            ),
            isArchived = isArchived || variant.isArchived,
        )
    }

    data class Custom(
        override val id: String,
        override val name: String,
        override val type: ExerciseType,
        override val primaryEquipment: PrimaryEquipment,
        override val weightRecordingMethod: WeightRecordingMethod? = null,
        override val primaryMovement: MovementSelection? = null,
        val properties: ExerciseOverridableProperties = ExerciseOverridableProperties.EMPTY,
        override val baseVariant: ExerciseVariant.Base = ExerciseVariant.Base(
            id = "$id:base",
            isBuiltIn = false,
        ),
        override val namedVariants: List<ExerciseVariant.Named.Custom> = emptyList(),
        override val isArchived: Boolean = false,
    ) : Exercise {
        init {
            require(!baseVariant.isBuiltIn) { "Custom exercise base variant must not be built-in" }
            validateExerciseInvariants(
                id = id,
                name = name,
                type = type,
                primaryEquipment = primaryEquipment,
                weightRecordingMethod = weightRecordingMethod,
                primaryMovement = primaryMovement,
                properties = properties,
                baseVariant = baseVariant,
                namedVariants = namedVariants,
            )
        }

        override val isBuiltIn: Boolean get() = false
        override val effectiveProperties: ExerciseOverridableProperties get() = properties

        fun withProperties(properties: ExerciseOverridableProperties): Custom =
            copy(properties = properties)

        override fun withPrimaryEquipment(
            primaryEquipment: PrimaryEquipment,
            weightRecordingMethod: WeightRecordingMethod?,
        ): Custom = copy(
            primaryEquipment = primaryEquipment,
            weightRecordingMethod = weightRecordingMethod,
            properties = properties.excludingPrimary(primaryEquipment),
            namedVariants = namedVariants.map { it.excludingPrimary(primaryEquipment) },
        )
    }

    data class BuiltIn(
        override val id: String,
        override val name: String,
        override val type: ExerciseType,
        override val primaryEquipment: PrimaryEquipment,
        override val weightRecordingMethod: WeightRecordingMethod? = null,
        override val primaryMovement: MovementSelection? = null,
        val defaultProperties: ExerciseOverridableProperties = ExerciseOverridableProperties.EMPTY,
        val personalOverrides: ExercisePersonalOverrides = ExercisePersonalOverrides.NONE,
        override val baseVariant: ExerciseVariant.Base = ExerciseVariant.Base(
            id = "$id:base",
            isBuiltIn = true,
        ),
        override val namedVariants: List<ExerciseVariant.Named> = emptyList(),
        override val isArchived: Boolean = false,
    ) : Exercise {
        override val isBuiltIn: Boolean get() = true
        override val effectiveProperties: ExerciseOverridableProperties =
            personalOverrides.applyTo(defaultProperties)

        init {
            require(baseVariant.isBuiltIn) { "Built-in exercise base variant must be built-in" }
            validateExerciseInvariants(
                id = id,
                name = name,
                type = type,
                primaryEquipment = primaryEquipment,
                weightRecordingMethod = weightRecordingMethod,
                primaryMovement = primaryMovement,
                properties = defaultProperties,
                baseVariant = baseVariant,
                namedVariants = namedVariants,
            )
            validateExerciseProperties(
                primaryEquipment = primaryEquipment,
                primaryMovement = primaryMovement,
                properties = effectiveProperties,
            )
            for (variant in namedVariants) {
                if (variant is ExerciseVariant.Named.BuiltIn) {
                    validateVariantOverrideSet(
                        variantId = variant.id,
                        overrides = variant.defaultOverrides,
                        primaryEquipment = primaryEquipment,
                        primaryMovement = primaryMovement,
                    )
                }
            }
        }

        fun withExercisePersonalOverrides(overrides: ExercisePersonalOverrides): BuiltIn =
            copy(personalOverrides = overrides)

        fun resetExercisePersonalOverrides(): BuiltIn =
            copy(personalOverrides = ExercisePersonalOverrides.NONE)

        fun withVariantPersonalOverrides(
            variantId: String,
            overrides: VariantPersonalOverrides,
        ): BuiltIn {
            val index = namedVariants.indexOfFirst { it.id == variantId }
            require(index >= 0) { "Variant $variantId not found in exercise $id" }
            val target = namedVariants[index]
            require(target is ExerciseVariant.Named.BuiltIn) {
                "Personal overrides are only supported for built-in variants ($variantId)"
            }
            val updated = namedVariants.toMutableList().apply {
                this[index] = target.withPersonalOverrides(overrides)
            }
            return copy(namedVariants = updated)
        }

        fun resetVariantPersonalOverrides(variantId: String): BuiltIn =
            withVariantPersonalOverrides(variantId, VariantPersonalOverrides.NONE)

        fun resetAllPersonalOverrides(): BuiltIn = copy(
            personalOverrides = ExercisePersonalOverrides.NONE,
            namedVariants = namedVariants.map { variant ->
                when (variant) {
                    is ExerciseVariant.Named.BuiltIn -> variant.resetPersonalOverrides()
                    is ExerciseVariant.Named.Custom -> variant
                }
            },
        )

        override fun withPrimaryEquipment(
            primaryEquipment: PrimaryEquipment,
            weightRecordingMethod: WeightRecordingMethod?,
        ): BuiltIn = copy(
            primaryEquipment = primaryEquipment,
            weightRecordingMethod = weightRecordingMethod,
            defaultProperties = defaultProperties.excludingPrimary(primaryEquipment),
            personalOverrides = personalOverrides.excludingPrimary(primaryEquipment),
            namedVariants = namedVariants.map { variant ->
                when (variant) {
                    is ExerciseVariant.Named.BuiltIn -> variant.excludingPrimary(primaryEquipment)
                    is ExerciseVariant.Named.Custom -> variant.excludingPrimary(primaryEquipment)
                }
            },
        )
    }
}

private fun ExerciseOverridableProperties.excludingPrimary(
    primaryEquipment: PrimaryEquipment,
): ExerciseOverridableProperties = copy(
    additionalEquipment = excludePrimaryFromAdditional(primaryEquipment, additionalEquipment),
)

private fun ExercisePersonalOverrides.excludingPrimary(
    primaryEquipment: PrimaryEquipment,
): ExercisePersonalOverrides = when (val current = additionalEquipment) {
    PersonalPropertyOverride.None,
    PersonalPropertyOverride.Cleared,
    -> this
    is PersonalPropertyOverride.Overridden -> {
        val filtered = excludePrimaryFromAdditional(primaryEquipment, current.value)
        copy(
            additionalEquipment = if (filtered.isEmpty()) {
                PersonalPropertyOverride.Cleared
            } else {
                PersonalPropertyOverride.Overridden(filtered)
            },
        )
    }
}

private fun VariantPropertyOverride<Set<AdditionalEquipment>>.excludingPrimary(
    primaryEquipment: PrimaryEquipment,
): VariantPropertyOverride<Set<AdditionalEquipment>> = when (this) {
    VariantPropertyOverride.Inherited,
    VariantPropertyOverride.Cleared,
    -> this
    is VariantPropertyOverride.Overridden -> {
        val filtered = excludePrimaryFromAdditional(primaryEquipment, value)
        if (filtered.isEmpty()) {
            VariantPropertyOverride.Cleared
        } else {
            VariantPropertyOverride.Overridden(filtered)
        }
    }
}

private fun VariantOverrides.excludingPrimary(
    primaryEquipment: PrimaryEquipment,
): VariantOverrides = copy(
    additionalEquipment = additionalEquipment.excludingPrimary(primaryEquipment),
)

private fun VariantPersonalOverrides.excludingPrimary(
    primaryEquipment: PrimaryEquipment,
): VariantPersonalOverrides = copy(
    additionalEquipment = additionalEquipment?.excludingPrimary(primaryEquipment),
)

private fun ExerciseVariant.Named.Custom.excludingPrimary(
    primaryEquipment: PrimaryEquipment,
): ExerciseVariant.Named.Custom = copy(
    overrides = overrides.excludingPrimary(primaryEquipment),
)

private fun ExerciseVariant.Named.BuiltIn.excludingPrimary(
    primaryEquipment: PrimaryEquipment,
): ExerciseVariant.Named.BuiltIn = copy(
    defaultOverrides = defaultOverrides.excludingPrimary(primaryEquipment),
    personalOverrides = personalOverrides.excludingPrimary(primaryEquipment),
)

private fun <T> VariantPropertyOverride<T>.resolve(
    parentValue: T,
    clearedValue: T,
): T = when (this) {
    VariantPropertyOverride.Inherited -> parentValue
    is VariantPropertyOverride.Overridden -> value
    VariantPropertyOverride.Cleared -> clearedValue
}

private fun <T> PersonalPropertyOverride<T>.resolve(
    defaultValue: T,
    clearedValue: T,
): T = when (this) {
    PersonalPropertyOverride.None -> defaultValue
    is PersonalPropertyOverride.Overridden -> value
    PersonalPropertyOverride.Cleared -> clearedValue
}

private fun validateVariantOverrideValues(
    muscles: VariantPropertyOverride<MuscleMarkup>?,
    additionalMovements: VariantPropertyOverride<Set<MovementSelection>>?,
    additionalEquipment: VariantPropertyOverride<Set<AdditionalEquipment>>?,
    technique: VariantPropertyOverride<String>?,
) {
    validateOverriddenValues(
        muscles = (muscles as? VariantPropertyOverride.Overridden)?.value,
        additionalMovements = (additionalMovements as? VariantPropertyOverride.Overridden)?.value,
        additionalEquipment = (additionalEquipment as? VariantPropertyOverride.Overridden)?.value,
        technique = (technique as? VariantPropertyOverride.Overridden)?.value,
    )
}

private fun validateOverriddenValues(
    muscles: MuscleMarkup?,
    additionalMovements: Set<MovementSelection>?,
    additionalEquipment: Set<AdditionalEquipment>?,
    technique: String?,
) {
    if (muscles != null) {
        require(!muscles.isEmpty) {
            "Overridden muscles cannot be empty; use Cleared instead"
        }
    }
    if (additionalMovements != null) {
        require(additionalMovements.isNotEmpty()) {
            "Overridden additional movements cannot be empty; use Cleared instead"
        }
    }
    if (additionalEquipment != null) {
        require(additionalEquipment.isNotEmpty()) {
            "Overridden additional equipment cannot be empty; use Cleared instead"
        }
        requireNoDuplicateAdditionalEquipment(additionalEquipment)
    }
    if (technique != null) {
        require(technique.isNotBlank()) {
            "Overridden technique cannot be blank; use Cleared instead"
        }
    }
}

private fun requireNoDuplicateAdditionalEquipment(additional: Set<AdditionalEquipment>) {
    require(additional.map { it.equipment }.distinct().size == additional.size) {
        "Duplicate equipment kind in additional equipment: $additional"
    }
}

private fun validateExerciseProperties(
    primaryEquipment: PrimaryEquipment,
    primaryMovement: MovementSelection?,
    properties: ExerciseOverridableProperties,
) {
    require(primaryMovement != null || properties.additionalMovements.isEmpty()) {
        "Additional movements require a primary movement"
    }
    require(excludePrimaryFromAdditional(primaryEquipment, properties.additionalEquipment) == properties.additionalEquipment) {
        "Additional equipment cannot contain primary equipment ($primaryEquipment)"
    }
}

private fun validateVariantOverrideSet(
    variantId: String,
    overrides: VariantOverrides,
    primaryEquipment: PrimaryEquipment,
    primaryMovement: MovementSelection?,
) {
    if (overrides.additionalMovements is VariantPropertyOverride.Overridden) {
        require(primaryMovement != null) {
            "Variant $variantId cannot override additional movements without primary movement"
        }
    }
    if (overrides.additionalEquipment is VariantPropertyOverride.Overridden) {
        val overriddenEquipment = overrides.additionalEquipment.value
        require(excludePrimaryFromAdditional(primaryEquipment, overriddenEquipment) == overriddenEquipment) {
            "Variant $variantId additional equipment cannot contain primary equipment ($primaryEquipment)"
        }
    }
}

private fun validateExerciseInvariants(
    id: String,
    name: String,
    type: ExerciseType,
    primaryEquipment: PrimaryEquipment,
    weightRecordingMethod: WeightRecordingMethod?,
    primaryMovement: MovementSelection?,
    properties: ExerciseOverridableProperties,
    baseVariant: ExerciseVariant.Base,
    namedVariants: List<ExerciseVariant.Named>,
) {
    require(id.isNotBlank()) { "Exercise id must not be blank" }
    require(name.isNotBlank()) { "Exercise name must not be blank" }
    require(isPrimaryEquipmentAllowed(type, primaryEquipment)) {
        "Primary equipment $primaryEquipment is not allowed for $type"
    }
    require(isWeightRecordingMethodValid(type, weightRecordingMethod)) {
        "Weight recording method $weightRecordingMethod is not valid for $type"
    }
    validateExerciseProperties(
        primaryEquipment = primaryEquipment,
        primaryMovement = primaryMovement,
        properties = properties,
    )

    val allVariants = listOf(baseVariant) + namedVariants
    require(allVariants.map { it.id }.distinct().size == allVariants.size) {
        "Variant ids must be unique within exercise $id"
    }

    for (variant in allVariants) {
        require(!variant.isPerSideSet || isPerSideSetAllowed(type)) {
            "Per-side set is not allowed for $type (variant ${variant.id})"
        }
        validateVariantOverrideSet(
            variantId = variant.id,
            overrides = variant.effectiveOverrides,
            primaryEquipment = primaryEquipment,
            primaryMovement = primaryMovement,
        )
    }
}

internal fun resolveEffectiveVariantId(
    catalogExerciseId: String?,
    catalogVariantId: String?,
): String? = catalogVariantId ?: catalogExerciseId?.let { "$it:base" }
