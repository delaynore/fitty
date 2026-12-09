package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HistoryTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val HistoryDetailsDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.forLanguageTag("ru"))

internal enum class HistoryLoadRibbon {
    NONE,
    HEAVY,
    LIGHT,
    LIGHTENED,
    HEAVY_LIGHTENED,
    LIGHT_LIGHTENED,
}

internal data class HistoryCalendarStamp(
    val dayOfMonth: String,
    val shortMonth: String,
    val completionTime: String,
    val duration: String?,
)

internal data class HistoryDetailsStamp(
    val date: String,
    val time: String,
    val duration: String?,
) {
    val timeAndDuration: String
        get() = if (duration != null) "$time · $duration" else time
}

internal fun formatHistoryShortMonth(month: Month): String = when (month) {
    Month.JANUARY -> "ЯНВ"
    Month.FEBRUARY -> "ФЕВ"
    Month.MARCH -> "МАР"
    Month.APRIL -> "АПР"
    Month.MAY -> "МАЙ"
    Month.JUNE -> "ИЮН"
    Month.JULY -> "ИЮЛ"
    Month.AUGUST -> "АВГ"
    Month.SEPTEMBER -> "СЕН"
    Month.OCTOBER -> "ОКТ"
    Month.NOVEMBER -> "НОЯ"
    Month.DECEMBER -> "ДЕК"
}

internal fun formatHistoryCalendarStamp(
    startedAtMillis: Long?,
    finishedAtMillis: Long?,
    zoneId: ZoneId = ZoneId.systemDefault(),
): HistoryCalendarStamp? {
    if (finishedAtMillis == null) return null
    val dateTime = Instant.ofEpochMilli(finishedAtMillis).atZone(zoneId)
    return HistoryCalendarStamp(
        dayOfMonth = dateTime.dayOfMonth.toString(),
        shortMonth = formatHistoryShortMonth(dateTime.month),
        completionTime = dateTime.format(HistoryTimeFormatter),
        duration = formatWorkoutDuration(startedAtMillis, finishedAtMillis),
    )
}

internal fun formatHistoryLoadBadgeLabel(
    weekVariant: WeekVariant,
    isLightened: Boolean,
): String? {
    val weekLabel = when (weekVariant) {
        WeekVariant.HEAVY -> "Тяжёлая"
        WeekVariant.LIGHT -> "Лёгкая"
        WeekVariant.REGULAR -> null
    }
    return when {
        weekLabel != null && isLightened -> "$weekLabel · Облегчена"
        weekLabel != null -> weekLabel
        isLightened -> "Облегчена"
        else -> null
    }
}

internal fun resolveHistoryLoadRibbon(
    weekVariant: WeekVariant,
    isLightened: Boolean,
): HistoryLoadRibbon = when {
    weekVariant == WeekVariant.HEAVY && isLightened -> HistoryLoadRibbon.HEAVY_LIGHTENED
    weekVariant == WeekVariant.LIGHT && isLightened -> HistoryLoadRibbon.LIGHT_LIGHTENED
    weekVariant == WeekVariant.HEAVY -> HistoryLoadRibbon.HEAVY
    weekVariant == WeekVariant.LIGHT -> HistoryLoadRibbon.LIGHT
    isLightened -> HistoryLoadRibbon.LIGHTENED
    else -> HistoryLoadRibbon.NONE
}

internal fun formatHistoryDetailsStamp(
    startedAtMillis: Long?,
    finishedAtMillis: Long?,
    zoneId: ZoneId = ZoneId.systemDefault(),
): HistoryDetailsStamp? {
    if (finishedAtMillis == null) return null
    val dateTime = Instant.ofEpochMilli(finishedAtMillis).atZone(zoneId)
    return HistoryDetailsStamp(
        date = dateTime.format(HistoryDetailsDateFormatter),
        time = dateTime.format(HistoryTimeFormatter),
        duration = formatWorkoutDuration(startedAtMillis, finishedAtMillis),
    )
}

internal fun formatHistoryGroupedNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    val rounded = BigDecimal.valueOf(value)
        .setScale(2, RoundingMode.HALF_UP)
        .stripTrailingZeros()
    val plain = if (rounded.compareTo(BigDecimal.ZERO) == 0) "0" else rounded.toPlainString()
    val negative = plain.startsWith('-')
    val unsigned = if (negative) plain.substring(1) else plain
    val dotIndex = unsigned.indexOf('.')
    val intPart = if (dotIndex >= 0) unsigned.substring(0, dotIndex) else unsigned
    val fracPart = if (dotIndex >= 0) unsigned.substring(dotIndex + 1) else null
    val groupedInt = groupDigitsWithSpace(intPart)
    val prefix = if (negative) "-" else ""
    return if (fracPart != null) "$prefix$groupedInt,$fracPart" else "$prefix$groupedInt"
}

internal fun formatHistorySetResult(result: SetResult): String = when (result) {
    is SetResult.WeightAndReps -> "${formatHistoryGroupedNumber(result.weightKg)} кг × ${result.repetitions}"
    is SetResult.Reps -> "${formatHistoryGroupedNumber(result.repetitions.toDouble())} повт."
    is SetResult.Distance -> formatHistoryDistance(result.meters)
    is SetResult.Duration -> formatMinSec(result.seconds)
}

internal fun formatHistoryExerciseTotal(exercise: WorkoutExercise): String =
    formatHistoryExerciseTotal(exercise.type, exercise.sets.map { it.result })

internal fun formatHistoryExerciseTotal(type: ExerciseType, results: List<SetResult>): String = when (type) {
    ExerciseType.WEIGHT_AND_REPS -> {
        val tonnage = results.sumOf { result ->
            (result as? SetResult.WeightAndReps)?.let { it.weightKg * it.repetitions } ?: 0.0
        }
        "${formatHistoryGroupedNumber(tonnage)} кг"
    }
    ExerciseType.REPS -> {
        val reps = results.sumOf { result -> (result as? SetResult.Reps)?.repetitions ?: 0 }
        "${formatHistoryGroupedNumber(reps.toDouble())} повт."
    }
    ExerciseType.DISTANCE -> {
        val meters = results.sumOf { result -> (result as? SetResult.Distance)?.meters ?: 0.0 }
        formatHistoryDistance(meters)
    }
    ExerciseType.DURATION -> {
        val seconds = results.sumOf { result -> (result as? SetResult.Duration)?.seconds ?: 0 }
        formatMinSec(seconds)
    }
}

internal fun calculateHistoryWorkoutTonnage(exercises: List<WorkoutExercise>): Double? {
    var hasWeightedSet = false
    var total = 0.0
    for (exercise in exercises) {
        if (exercise.type != ExerciseType.WEIGHT_AND_REPS || exercise.sets.isEmpty()) continue
        for (set in exercise.sets) {
            val weighted = set.result as? SetResult.WeightAndReps ?: continue
            hasWeightedSet = true
            total += weighted.weightKg * weighted.repetitions
        }
    }
    return if (hasWeightedSet) total else null
}

private fun formatHistoryDistance(meters: Double): String =
    if (meters >= 1000.0) {
        "${formatHistoryGroupedNumber(meters / 1000.0)} км"
    } else {
        "${formatHistoryGroupedNumber(meters)} м"
    }

private fun groupDigitsWithSpace(digits: String): String {
    if (digits.length <= 3) return digits
    val out = StringBuilder(digits.length + digits.length / 3)
    val firstGroup = digits.length % 3
    var index = 0
    if (firstGroup > 0) {
        out.append(digits, 0, firstGroup)
        index = firstGroup
    }
    while (index < digits.length) {
        if (out.isNotEmpty()) out.append(' ')
        out.append(digits, index, index + 3)
        index += 3
    }
    return out.toString()
}
