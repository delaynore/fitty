package com.delaynore.fitty.domain

import java.text.BreakIterator
import java.util.Locale

internal const val PROGRAM_NAME_MAX_GRAPHEMES = 60
internal const val DAY_NAME_MAX_GRAPHEMES = 40
internal const val EXERCISE_NAME_MAX_GRAPHEMES = 60
internal const val TECHNIQUE_MAX_GRAPHEMES = 500
internal const val CATALOG_SEARCH_MAX_GRAPHEMES = 100
internal const val COUNTER_REVEAL_PERCENT = 80

internal fun String.graphemeCount(): Int {
    if (isEmpty()) return 0
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(this)
    var count = 0
    while (iterator.next() != BreakIterator.DONE) {
        count++
    }
    return count
}

internal fun String.trimmedGraphemeCount(): Int = trim().graphemeCount()

internal fun String.normalizeSingleLineInput(): String =
    replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')

internal fun String.capGraphemes(maxGraphemes: Int): String {
    if (maxGraphemes <= 0 || isEmpty()) return ""
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(this)
    var count = 0
    var endIndex = 0
    while (count < maxGraphemes) {
        val next = iterator.next()
        if (next == BreakIterator.DONE) return this
        endIndex = next
        count++
    }
    return substring(0, endIndex)
}

internal data class TextLimitStatus(
    val count: Int,
    val limit: Int,
    val showCounter: Boolean,
    val isOverLimit: Boolean,
) {
    val counterText: String get() = "$count / $limit"
}

internal fun evaluateTextLimit(
    text: String,
    limit: Int,
    alwaysShowCounter: Boolean = false,
): TextLimitStatus {
    val count = text.trimmedGraphemeCount()
    val isOverLimit = count > limit
    val showCounter = alwaysShowCounter || isOverLimit || count * 100 >= limit * COUNTER_REVEAL_PERCENT
    return TextLimitStatus(
        count = count,
        limit = limit,
        showCounter = showCounter,
        isOverLimit = isOverLimit,
    )
}

internal fun validateProgramName(name: String): String? = when {
    name.isBlank() -> "Введи название программы"
    name.trimmedGraphemeCount() > PROGRAM_NAME_MAX_GRAPHEMES ->
        "Название не длиннее $PROGRAM_NAME_MAX_GRAPHEMES символов"
    else -> null
}

internal fun validateDayName(name: String): String? = when {
    name.isBlank() -> "Введи название дня"
    name.trimmedGraphemeCount() > DAY_NAME_MAX_GRAPHEMES ->
        "Название не длиннее $DAY_NAME_MAX_GRAPHEMES символов"
    else -> null
}

internal fun validateExerciseName(name: String): String? = when {
    name.isBlank() -> "Введи название упражнения"
    name.trimmedGraphemeCount() > EXERCISE_NAME_MAX_GRAPHEMES ->
        "Название не длиннее $EXERCISE_NAME_MAX_GRAPHEMES символов"
    else -> null
}

internal fun validateTechnique(technique: String?): String? =
    if (technique.orEmpty().trimmedGraphemeCount() > TECHNIQUE_MAX_GRAPHEMES) {
        "Техника не длиннее $TECHNIQUE_MAX_GRAPHEMES символов"
    } else {
        null
    }

internal fun formatCopyDayName(sourceName: String): String {
    val suffix = " (копия)"
    val trimmed = sourceName.trim()
    if (trimmed.isEmpty()) return "Копия дня"
    val maxBaseGraphemes = (DAY_NAME_MAX_GRAPHEMES - suffix.graphemeCount()).coerceAtLeast(1)
    val base = trimmed.capGraphemes(maxBaseGraphemes).trimEnd()
    return "$base$suffix"
}
