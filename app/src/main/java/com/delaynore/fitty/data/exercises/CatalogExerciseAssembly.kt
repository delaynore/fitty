package com.delaynore.fitty.data.exercises

import com.delaynore.fitty.data.local.BuiltInExerciseOverrideEntity
import com.delaynore.fitty.data.local.BuiltInVariantOverrideEntity
import com.delaynore.fitty.data.local.CustomExerciseDao
import com.delaynore.fitty.data.local.CustomExerciseVariantEntity
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseVariant

internal suspend fun loadCatalogExercise(
    builtInById: Map<String, Exercise.BuiltIn>,
    customExercises: CustomExerciseDao,
    exerciseId: String,
): Exercise? {
    val template = builtInById[exerciseId]
    if (template != null) {
        return assembleBuiltInExercise(
            template = template,
            exerciseOverride = customExercises.findBuiltInExerciseOverride(exerciseId),
            variantOverrides = customExercises.builtInVariantOverridesForExercise(exerciseId),
            customVariants = customExercises.variantsForExercise(exerciseId),
        )
    }
    return customExercises.findCustomExercise(exerciseId)?.toDomain()
}

internal fun assembleBuiltInExercise(
    template: Exercise.BuiltIn,
    exerciseOverride: BuiltInExerciseOverrideEntity?,
    variantOverrides: List<BuiltInVariantOverrideEntity>,
    customVariants: List<CustomExerciseVariantEntity>,
): Exercise.BuiltIn {
    val variantOverridesById = variantOverrides.associateBy { it.variantId }
    val builtInNamed = template.namedVariants.map { variant ->
        when (variant) {
            is ExerciseVariant.Named.BuiltIn -> {
                val overrideEntity = variantOverridesById[variant.id]
                if (overrideEntity != null) {
                    variant.copy(
                        personalOverrides = overrideEntity.toDomain(),
                        isArchived = overrideEntity.isArchived,
                    )
                } else {
                    variant
                }
            }
            is ExerciseVariant.Named.Custom -> variant
        }
    }
    return template.copy(
        personalOverrides = exerciseOverride?.toDomain() ?: template.personalOverrides,
        namedVariants = builtInNamed + customVariants.map(CustomExerciseVariantEntity::toDomain),
        isArchived = exerciseOverride?.isArchived == true,
    )
}
