package com.delaynore.fitty.data

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingWeekFakesTest {
    @Test
    fun fakeProgramsAndWorkoutsSupportFullTrainingWeekLifecycle() = runBlocking {
        lateinit var workouts: FakeWorkoutsRepository
        val programs = FakeProgramsRepository(hasActiveWorkout = { workouts.hasActiveWorkoutNow() })
        workouts = FakeWorkoutsRepository(programs = programs)

        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Heavy / Light",
                days = listOf(
                    TrainingDay(
                        id = 10,
                        name = "Upper",
                        exercises = listOf(
                            TrainingExercise(
                                id = 100,
                                name = "Bench",
                                recommendedSets = 4,
                                goal = ExerciseGoal.Repetitions(8, 12),
                                type = ExerciseType.WEIGHT_AND_REPS,
                                progressionEnabled = true,
                            ),
                        ),
                    ),
                    TrainingDay(
                        id = 20,
                        name = "Lower",
                        exercises = listOf(
                            TrainingExercise(
                                id = 200,
                                name = "Squat",
                                recommendedSets = 4,
                                goal = ExerciseGoal.Repetitions(6, 10),
                                type = ExerciseType.WEIGHT_AND_REPS,
                                progressionEnabled = true,
                            ),
                        ),
                    ),
                ),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val program = requireNotNull(programs.homeProgram.first())
        val (upperId, lowerId) = program.days.map { it.id }

        assertTrue(programs.selectWeekVariant(program.id, TrainingWeekVariant.LIGHT))
        val s1 = requireNotNull(workouts.startWorkout(upperId))
        val session1 = requireNotNull(workouts.observeWorkout(s1).first())
        assertEquals(upperId, session1.summary.trainingDayId)
        assertEquals(WeekVariant.LIGHT, session1.summary.weekVariant)
        assertEquals(ExerciseGoal.Repetitions(6, 10), session1.exercises.single().goal)

        // Blocked while active.
        assertFalse(programs.selectWeekVariant(program.id, TrainingWeekVariant.HEAVY))
        assertNull(programs.skipTrainingDay(program.id, lowerId))

        // Finish advances pass.
        assertTrue(workouts.logSet(s1, session1.exercises.single(), LoggedSet(1, SetResult.WeightAndReps(50.0, 8))))
        assertTrue(workouts.finishWorkout(s1))
        assertEquals(TrainingWeekDayStatus.COMPLETED, programs.observeTrainingWeekPass(program.id).first().statusOf(upperId))

        // Skip remaining day -> rolls over to HEAVY, undo restores LIGHT.
        val undoSnapshot = requireNotNull(programs.skipTrainingDay(program.id, lowerId))
        assertEquals(TrainingWeekVariant.HEAVY, programs.observeTrainingWeekPass(program.id).first().variant)
        assertTrue(programs.restoreTrainingWeekPass(program.id, undoSnapshot))
        assertEquals(TrainingWeekVariant.LIGHT, programs.observeTrainingWeekPass(program.id).first().variant)
        assertEquals(TrainingWeekDayStatus.COMPLETED, programs.observeTrainingWeekPass(program.id).first().statusOf(upperId))
    }
}
