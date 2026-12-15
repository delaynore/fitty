package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.CatalogExercise
import java.util.Locale

internal fun normalizeExerciseName(name: String): String =
    name.trim().lowercase(Locale.ROOT).replace('ё', 'е')

private val WHITESPACE_REGEX = Regex("\\s+")

internal fun normalizedQueryWords(query: String): List<String> =
    normalizeExerciseName(query)
        .takeIf { it.isNotEmpty() }
        ?.split(WHITESPACE_REGEX)
        ?: emptyList()

internal fun matchesNormalizedWordQuery(text: String, query: String): Boolean {
    val words = normalizedQueryWords(query)
    if (words.isEmpty()) return true
    val normalized = normalizeExerciseName(text)
    return words.all { it in normalized }
}

internal val catalogExerciseComparator: Comparator<CatalogExercise> =
    compareBy<CatalogExercise>(
        { normalizeExerciseName(it.name) },
        CatalogExercise::isCustom,
        CatalogExercise::name,
        CatalogExercise::id,
    )

internal val exerciseComparator: Comparator<Exercise> =
    compareBy<Exercise>(
        { normalizeExerciseName(it.name) },
        Exercise::isCustom,
        Exercise::name,
        Exercise::id,
    )
