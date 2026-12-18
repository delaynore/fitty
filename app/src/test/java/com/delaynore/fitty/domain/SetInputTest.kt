package com.delaynore.fitty.domain

import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.SetResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SetInputTest {

    @Test
    fun `added weight and assistance accept only positive unsigned numbers`() {
        for (method in listOf(WeightRecordingMethod.ADDED_WEIGHT, WeightRecordingMethod.ASSISTANCE)) {
            val valid = SetInput(
                type = ExerciseType.WEIGHT_AND_REPS,
                weight = "12,5",
                measure = "8",
                weightRecordingMethod = method,
            ).validate()
            assertNull(valid.errors?.weight)
            assertEquals(SetResult.WeightAndReps(12.5, 8), valid.toLoggedSet(1)?.result)

            for (rejected in listOf("0", "0,0", "-5", "+10", "")) {
                val invalid = SetInput(
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weight = rejected,
                    measure = "8",
                    weightRecordingMethod = method,
                ).validate()
                assertNotNull("Expected error for '$rejected' with $method", invalid.errors?.weight)
                assertNull("Expected null set for '$rejected' with $method", invalid.toLoggedSet(1))
            }
        }
    }

    @Test
    fun `total weight continues to accept zero weight`() {
        val input = SetInput(
            type = ExerciseType.WEIGHT_AND_REPS,
            weight = "0",
            measure = "10",
            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
        ).validate()
        assertNull(input.errors?.weight)
        assertEquals(SetResult.WeightAndReps(0.0, 10), input.toLoggedSet(1)?.result)
    }
}
