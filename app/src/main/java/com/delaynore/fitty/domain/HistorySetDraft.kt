package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import java.math.BigDecimal
import java.math.RoundingMode

private val historyDecimalPattern = Regex("[0-9]+([.,][0-9]+)?")

internal data class HistorySetDraft(
    private val initial: SetInput,
    val weight: String = initial.weight,
    val measure: String = initial.measure,
    val minutes: String = "",
    val distanceUnit: DistanceUnit = DistanceUnit.METERS,
) {
    val type: ExerciseType get() = initial.type

    private val strengthInput: SetInput get() = initial.copy(weight = weight, measure = measure)
    private val durationTotal: Long?
        get() {
            val minutesValue = parseWholeNumber(minutes.ifBlank { "0" }) ?: return null
            val secondsValue = parseWholeNumber(measure.ifBlank { "0" }) ?: return null
            if (secondsValue > 59) return null
            return minutesValue * 60L + secondsValue
        }

    fun result(): SetResult? = when (type) {
        ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> strengthInput.toLoggedSet(1)?.result
        ExerciseType.DURATION -> durationTotal?.takeIf { it in 1..Int.MAX_VALUE.toLong() }
            ?.let { SetResult.Duration(it.toInt()) }
        ExerciseType.DISTANCE -> parseHistoryDecimal(measure)?.let { amount ->
            val meters = if (distanceUnit == DistanceUnit.METERS) amount else amount.movePointRight(3)
            meters.toDouble().takeIf { it.isFinite() && it > 0 }?.let { SetResult.Distance(it) }
        }
    }

    fun errors(): SetInputErrors = when (type) {
        ExerciseType.WEIGHT_AND_REPS, ExerciseType.REPS -> requireNotNull(strengthInput.validate().errors)
        ExerciseType.DURATION -> SetInputErrors(measure = when (val total = durationTotal) {
            null -> "Введи целое число минут и секунды от 0 до 59"
            0L -> "Минимальная длительность — 0:01"
            else -> if (total > Int.MAX_VALUE) "Слишком большая длительность" else null
        })
        ExerciseType.DISTANCE -> SetInputErrors(measure = if (result() == null) "Введи расстояние больше 0" else null)
    }

    fun changeDistanceUnit(unit: DistanceUnit): HistorySetDraft {
        if (distanceUnit == unit) return this
        val amount = parseHistoryDecimal(measure)
        val converted = when (unit) {
            DistanceUnit.METERS -> amount?.movePointRight(3)
            DistanceUnit.KILOMETERS -> amount?.movePointLeft(3)
        }
        return copy(distanceUnit = unit, measure = converted?.displayText() ?: measure)
    }

    fun adjustWeight(delta: Double): HistorySetDraft {
        val start = parseHistoryDecimal(weight) ?: BigDecimal.ZERO
        val next = (start + BigDecimal.valueOf(delta)).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP)
        return copy(weight = next.displayText())
    }

    fun adjustRepetitions(delta: Int): HistorySetDraft {
        val start = parseWholeNumber(measure) ?: 1
        return copy(measure = (start.toLong() + delta).coerceIn(1, Int.MAX_VALUE.toLong()).toString())
    }

    fun adjustDistance(delta: Double): HistorySetDraft {
        val start = parseHistoryDecimal(measure) ?: BigDecimal.ZERO
        val next = start + BigDecimal.valueOf(delta)
        if (next.signum() > 0) return copy(measure = next.displayText())
        val minimum = if (distanceUnit == DistanceUnit.METERS) BigDecimal.ONE else BigDecimal("0.1")
        return copy(measure = if (start.signum() > 0) start.min(minimum).displayText() else minimum.displayText())
    }

    fun adjustDuration(deltaSeconds: Int): HistorySetDraft {
        val seconds = ((durationTotal ?: 0L) + deltaSeconds).coerceIn(1, Int.MAX_VALUE.toLong())
        return copy(minutes = (seconds / 60).toString(), measure = durationSecondsText(seconds))
    }

    companion object {
        fun from(result: SetResult): HistorySetDraft = when (result) {
            is SetResult.Distance -> {
                val kilometers = result.meters >= 1_000.0
                val unit = if (kilometers) DistanceUnit.KILOMETERS else DistanceUnit.METERS
                val meters = BigDecimal.valueOf(result.meters)
                val displayValue = if (kilometers) meters.movePointLeft(3) else meters
                HistorySetDraft(SetInput(result.type), measure = displayValue.displayText(), distanceUnit = unit)
            }
            is SetResult.Duration -> {
                val seconds = result.seconds.toLong().coerceAtLeast(1)
                HistorySetDraft(SetInput(result.type), measure = durationSecondsText(seconds), minutes = (seconds / 60).toString())
            }
            else -> HistorySetDraft(result.toInput())
        }
    }
}

private fun parseHistoryDecimal(value: String): BigDecimal? = value.trim()
    .takeIf(historyDecimalPattern::matches)?.replace(',', '.')?.toBigDecimalOrNull()

private fun BigDecimal.displayText(): String = stripTrailingZeros().toPlainString().replace('.', ',')

private fun durationSecondsText(seconds: Long): String = (seconds % 60).toString().padStart(2, '0')
