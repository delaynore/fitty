package com.delaynore.fitty.domain

internal enum class ExerciseRemovalAction {
    DELETE,
    ARCHIVE,
}

internal fun resolveExerciseRemovalAction(
    isBuiltIn: Boolean,
    usedInHistory: Boolean,
): ExerciseRemovalAction = if (isBuiltIn || usedInHistory) {
    ExerciseRemovalAction.ARCHIVE
} else {
    ExerciseRemovalAction.DELETE
}

internal fun isRemovalBlockedByUsage(
    usedInPrograms: Boolean,
): Boolean = usedInPrograms
