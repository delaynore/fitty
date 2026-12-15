package com.delaynore.fitty.domain

internal sealed interface MovementSelection {
    val family: MovementFamily

    data class FamilyOnly(
        override val family: MovementFamily,
    ) : MovementSelection

    data class Specific(
        val movement: Movement,
    ) : MovementSelection {
        override val family: MovementFamily
            get() = movement.family
    }
}

internal data class ExerciseMovementClassification(
    val primary: MovementSelection? = null,
    val additional: Set<MovementSelection> = emptySet(),
) {
    init {
        require(primary != null || additional.isEmpty()) {
            "Additional movements require a primary movement"
        }
    }

    val isUnclassified: Boolean
        get() = primary == null

    companion object {
        val UNCLASSIFIED = ExerciseMovementClassification()

        fun normalized(
            primary: MovementSelection?,
            additional: Set<MovementSelection> = emptySet(),
        ): ExerciseMovementClassification =
            if (primary == null) {
                UNCLASSIFIED
            } else {
                ExerciseMovementClassification(
                    primary = primary,
                    additional = additional - primary,
                )
            }
    }
}
