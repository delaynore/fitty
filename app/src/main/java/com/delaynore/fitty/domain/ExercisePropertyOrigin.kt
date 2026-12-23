package com.delaynore.fitty.domain

internal enum class OverridableProperty {
    MUSCLES,
    ADDITIONAL_MOVEMENTS,
    ADDITIONAL_EQUIPMENT,
    DIFFICULTY,
    TECHNIQUE,
    BODY_WEIGHT_PARTICIPATION,
}

internal enum class PropertyOrigin {
    DEFAULT,
    INHERITED,
    PERSONAL,
}

internal fun Exercise.propertyOrigin(
    variantId: String,
    property: OverridableProperty,
): PropertyOrigin = when (this) {
    is Exercise.BuiltIn -> builtInPropertyOrigin(variantId, property)
    is Exercise.Custom -> customPropertyOrigin(variantId, property)
}

internal fun Exercise.BuiltIn.propertyOrigin(
    variantId: String,
    property: OverridableProperty,
): PropertyOrigin = builtInPropertyOrigin(variantId, property)

private fun Exercise.BuiltIn.builtInPropertyOrigin(
    variantId: String,
    property: OverridableProperty,
): PropertyOrigin {
    if (variantId == baseVariant.id) {
        val overridden = when (property) {
            OverridableProperty.MUSCLES -> personalOverrides.muscles != PersonalPropertyOverride.None
            OverridableProperty.ADDITIONAL_MOVEMENTS -> personalOverrides.additionalMovements != PersonalPropertyOverride.None
            OverridableProperty.ADDITIONAL_EQUIPMENT -> personalOverrides.additionalEquipment != PersonalPropertyOverride.None
            OverridableProperty.DIFFICULTY -> personalOverrides.difficulty != PersonalPropertyOverride.None
            OverridableProperty.TECHNIQUE -> personalOverrides.technique != PersonalPropertyOverride.None
            OverridableProperty.BODY_WEIGHT_PARTICIPATION ->
                personalOverrides.bodyWeightParticipation != PersonalPropertyOverride.None
        }
        return if (overridden) PropertyOrigin.PERSONAL else PropertyOrigin.DEFAULT
    }
    return when (val variant = namedVariants.find { it.id == variantId }) {
        is ExerciseVariant.Named.BuiltIn -> {
            val personal = when (property) {
                OverridableProperty.MUSCLES -> variant.personalOverrides.muscles != null
                OverridableProperty.ADDITIONAL_MOVEMENTS -> variant.personalOverrides.additionalMovements != null
                OverridableProperty.ADDITIONAL_EQUIPMENT -> variant.personalOverrides.additionalEquipment != null
                OverridableProperty.DIFFICULTY -> variant.personalOverrides.difficulty != null
                OverridableProperty.TECHNIQUE -> variant.personalOverrides.technique != null
                OverridableProperty.BODY_WEIGHT_PARTICIPATION ->
                    variant.personalOverrides.bodyWeightParticipation != null
            }
            if (personal) {
                PropertyOrigin.PERSONAL
            } else {
                val inherited = variant.effectiveOverrides.isInherited(property)
                if (inherited) PropertyOrigin.INHERITED else PropertyOrigin.DEFAULT
            }
        }
        is ExerciseVariant.Named.Custom -> {
            if (variant.overrides.isInherited(property)) PropertyOrigin.INHERITED else PropertyOrigin.PERSONAL
        }
        null -> PropertyOrigin.DEFAULT
    }
}

private fun Exercise.Custom.customPropertyOrigin(
    variantId: String,
    property: OverridableProperty,
): PropertyOrigin {
    if (variantId == baseVariant.id) return PropertyOrigin.DEFAULT
    val variant = namedVariants.find { it.id == variantId } ?: return PropertyOrigin.DEFAULT
    return if (variant.overrides.isInherited(property)) PropertyOrigin.INHERITED else PropertyOrigin.PERSONAL
}

private fun VariantOverrides.isInherited(property: OverridableProperty): Boolean = when (property) {
    OverridableProperty.MUSCLES -> muscles == VariantPropertyOverride.Inherited
    OverridableProperty.ADDITIONAL_MOVEMENTS -> additionalMovements == VariantPropertyOverride.Inherited
    OverridableProperty.ADDITIONAL_EQUIPMENT -> additionalEquipment == VariantPropertyOverride.Inherited
    OverridableProperty.DIFFICULTY -> difficulty == VariantPropertyOverride.Inherited
    OverridableProperty.TECHNIQUE -> technique == VariantPropertyOverride.Inherited
    OverridableProperty.BODY_WEIGHT_PARTICIPATION ->
        bodyWeightParticipation == VariantPropertyOverride.Inherited
}

internal fun Exercise.BuiltIn.hasAnyPersonalOverrides(): Boolean =
    !personalOverrides.isEmpty ||
        namedVariants.filterIsInstance<ExerciseVariant.Named.BuiltIn>().any { !it.personalOverrides.isEmpty }
