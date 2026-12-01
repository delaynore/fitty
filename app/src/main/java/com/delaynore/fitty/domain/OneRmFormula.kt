package com.delaynore.fitty.domain

import kotlin.math.exp
import kotlin.math.pow

internal enum class OneRmFormula {
    EPLEY,
    BRZYCKI,
    OCONNER,
    LOMBARDI,
    LANDER,
    MAYHEW,
    WATHAN,
    ;

    fun calculateOneRm(weightKg: Double, reps: Int): Double? {
        if (!weightKg.isFinite() || weightKg <= 0.0 || reps < 1) return null
        if (reps == 1) return weightKg

        val multiplier = oneRmMultiplier(reps) ?: return null
        return (weightKg * multiplier).takeIf { it.isFinite() && it > 0.0 }
    }

    fun estimateWeightForReps(oneRmKg: Double, reps: Int): Double? {
        if (!oneRmKg.isFinite() || oneRmKg <= 0.0 || reps < 1) return null

        val multiplier = oneRmMultiplier(reps) ?: return null
        return (oneRmKg / multiplier).takeIf { it.isFinite() && it > 0.0 }
    }

    fun estimateWorkingWeight(weightKg: Double, reps: Int, targetReps: Int): Double? {
        if (targetReps < 1) return null
        val oneRm = calculateOneRm(weightKg = weightKg, reps = reps) ?: return null
        return estimateWeightForReps(oneRmKg = oneRm, reps = targetReps + WORKING_WEIGHT_REP_BUFFER)
    }

    private fun oneRmMultiplier(reps: Int): Double? {
        val r = reps.toDouble()
        val multiplier = when (this) {
            EPLEY -> 1.0 + r / 30.0
            BRZYCKI -> {
                val denominator = 37.0 - r
                if (denominator <= 0.0) return null
                36.0 / denominator
            }
            OCONNER -> 1.0 + 0.025 * r
            LOMBARDI -> r.pow(0.10)
            LANDER -> {
                val denominator = 101.3 - 2.67123 * r
                if (denominator <= 0.0) return null
                100.0 / denominator
            }
            MAYHEW -> {
                val denominator = 52.2 + 41.9 * exp(-0.055 * r)
                if (denominator <= 0.0) return null
                100.0 / denominator
            }
            WATHAN -> {
                val denominator = 48.8 + 53.8 * exp(-0.075 * r)
                if (denominator <= 0.0) return null
                100.0 / denominator
            }
        }
        return multiplier.takeIf { it.isFinite() && it > 0.0 }
    }

    companion object {
        const val WORKING_WEIGHT_REP_BUFFER = 2
        val DEFAULT: OneRmFormula = EPLEY
    }
}
