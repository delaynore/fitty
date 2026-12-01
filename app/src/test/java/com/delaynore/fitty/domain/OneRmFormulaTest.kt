package com.delaynore.fitty.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OneRmFormulaTest {
    @Test
    fun enumContainsAllSevenFormulasInPrototypeOrder() {
        assertEquals(
            listOf(
                OneRmFormula.EPLEY,
                OneRmFormula.BRZYCKI,
                OneRmFormula.OCONNER,
                OneRmFormula.LOMBARDI,
                OneRmFormula.LANDER,
                OneRmFormula.MAYHEW,
                OneRmFormula.WATHAN,
            ),
            OneRmFormula.entries,
        )
    }

    @Test
    fun singleRepReturnsExactWeightForAllFormulas() {
        OneRmFormula.entries.forEach { formula ->
            assertEquals(
                "Expected 1RM == weight for ${formula.name}",
                80.0,
                formula.calculateOneRm(weightKg = 80.0, reps = 1)!!,
                1e-9,
            )
        }
    }

    @Test
    fun forwardOneRmMatchesPrototypeConstantsFor60KgBy8Reps() {
        val expectedOneRm = mapOf(
            OneRmFormula.EPLEY to 76.0,
            OneRmFormula.BRZYCKI to 74.48275862,
            OneRmFormula.OCONNER to 72.0,
            OneRmFormula.LOMBARDI to 73.86866480,
            OneRmFormula.LANDER to 75.06553221,
            OneRmFormula.MAYHEW to 75.77180589,
            OneRmFormula.WATHAN to 76.60285145,
        )

        expectedOneRm.forEach { (formula, expected) ->
            assertEquals(
                "1RM mismatch for ${formula.name}",
                expected,
                formula.calculateOneRm(weightKg = 60.0, reps = 8)!!,
                1e-4,
            )
        }
    }

    @Test
    fun workingWeightFor60KgBy8RepsUnder10RepGoalMatchesPrototypeConstants() {
        val expectedWorkingWeight = mapOf(
            OneRmFormula.EPLEY to 54.28571429,
            OneRmFormula.BRZYCKI to 51.72413793,
            OneRmFormula.OCONNER to 55.38461538,
            OneRmFormula.LOMBARDI to 57.61587005,
            OneRmFormula.LANDER to 51.97930794,
            OneRmFormula.MAYHEW to 55.96207869,
            OneRmFormula.WATHAN to 54.13787615,
        )

        expectedWorkingWeight.forEach { (formula, expected) ->
            assertEquals(
                "Working weight mismatch for ${formula.name}",
                expected,
                formula.estimateWorkingWeight(weightKg = 60.0, reps = 8, targetReps = 10)!!,
                1e-4,
            )
        }
    }

    @Test
    fun invalidArgumentsAndSingularitiesReturnNull() {
        OneRmFormula.entries.forEach { formula ->
            assertNull(formula.calculateOneRm(weightKg = 0.0, reps = 8))
            assertNull(formula.calculateOneRm(weightKg = -10.0, reps = 8))
            assertNull(formula.calculateOneRm(weightKg = Double.NaN, reps = 8))
            assertNull(formula.calculateOneRm(weightKg = Double.POSITIVE_INFINITY, reps = 8))
            assertNull(formula.calculateOneRm(weightKg = 60.0, reps = 0))
            assertNull(formula.calculateOneRm(weightKg = 60.0, reps = -3))

            assertNull(formula.estimateWeightForReps(oneRmKg = 0.0, reps = 10))
            assertNull(formula.estimateWeightForReps(oneRmKg = -50.0, reps = 10))
            assertNull(formula.estimateWeightForReps(oneRmKg = Double.NaN, reps = 10))
            assertNull(formula.estimateWeightForReps(oneRmKg = Double.POSITIVE_INFINITY, reps = 10))
            assertNull(formula.estimateWeightForReps(oneRmKg = 80.0, reps = 0))
            assertNull(formula.estimateWeightForReps(oneRmKg = 80.0, reps = -1))

            assertNull(formula.estimateWorkingWeight(weightKg = 60.0, reps = 8, targetReps = 0))
            assertNull(formula.estimateWorkingWeight(weightKg = 0.0, reps = 8, targetReps = 10))
        }

        // Brzycki division by zero at reps = 37 and negative denominator above 37
        assertNull(OneRmFormula.BRZYCKI.calculateOneRm(weightKg = 60.0, reps = 37))
        assertNull(OneRmFormula.BRZYCKI.calculateOneRm(weightKg = 60.0, reps = 40))
        assertNull(OneRmFormula.BRZYCKI.estimateWeightForReps(oneRmKg = 80.0, reps = 37))
        assertNull(OneRmFormula.BRZYCKI.estimateWeightForReps(oneRmKg = 80.0, reps = 40))

        // Lander negative denominator at reps >= 38
        assertNull(OneRmFormula.LANDER.calculateOneRm(weightKg = 60.0, reps = 38))
        assertNull(OneRmFormula.LANDER.estimateWeightForReps(oneRmKg = 80.0, reps = 38))
    }
}
