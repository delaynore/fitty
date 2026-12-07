package com.delaynore.fitty.data.workouts

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.SessionLighteningMode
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

class LightenedSessionFakeTest {

    @Test
    fun fakeWorkoutsRepositoryMirrorsDeferredMarkingModeSwitchingAndIsolation() = runBlocking {
        val programs = FakeProgramsRepository()
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Верх / Низ",
                days = listOf(
                    TrainingDay(
                        id = 10,
                        name = "День А",
                        exercises = listOf(
                            TrainingExercise(101, "Жим штанги", 3, ExerciseGoal.Repetitions(8, 12), "barbell-bench"),
                            TrainingExercise(102, "Тяга в наклоне", 3, ExerciseGoal.Repetitions(8, 12), "barbell-row"),
                        ),
                    ),
                    TrainingDay(
                        id = 20,
                        name = "День Б",
                        exercises = listOf(
                            TrainingExercise(201, "Присед", 3, ExerciseGoal.Repetitions(8, 12), "barbell-squat"),
                        ),
                    ),
                ),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val program = programs.allPrograms.first().single()
        val (dayA, dayB) = program.days
        val workouts = FakeWorkoutsRepository(programs = programs)

        // 1. Start lightened, reset before logging -> remains normal session (isLightened = false).
        val normalId = requireNotNull(
            workouts.startWorkout(
                dayId = dayA.id,
                weekVariant = TrainingWeekVariant.HEAVY,
                activeLighteningMode = SessionLighteningMode.FEWER_SETS,
            ),
        )
        assertEquals(SessionLighteningMode.FEWER_SETS, workouts.inProgressWorkout.first()?.activeLighteningMode)
        assertFalse(requireNotNull(workouts.inProgressWorkout.first()).isLightened)
        assertTrue(workouts.setSessionLighteningMode(normalId, null))

        val normalBench = requireNotNull(workouts.observeWorkout(normalId).first()).exercises[0]
        assertTrue(workouts.logSet(normalId, normalBench, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertFalse(requireNotNull(workouts.inProgressWorkout.first()).isLightened)
        assertTrue(workouts.finishWorkout(normalId))
        assertFalse(workouts.history.first().single().isLightened)

        // 2. Start Day B lightened, log 1 set, then turn off lightening -> stays isLightened = true and completes Day B without flipping variant early.
        val lightenedId = requireNotNull(
            workouts.startWorkout(
                dayId = dayB.id,
                activeLighteningMode = SessionLighteningMode.EASIER_SETS,
            ),
        )
        val lightenedSquat = requireNotNull(workouts.observeWorkout(lightenedId).first()).exercises.single()
        assertTrue(workouts.logSet(lightenedId, lightenedSquat, LoggedSet(1, SetResult.WeightAndReps(90.0, 6))))
        assertTrue(requireNotNull(workouts.inProgressWorkout.first()).isLightened)
        assertTrue(workouts.setSessionLighteningMode(lightenedId, null))
        assertNull(requireNotNull(workouts.inProgressWorkout.first()).activeLighteningMode)
        assertTrue(requireNotNull(workouts.inProgressWorkout.first()).isLightened)
        assertTrue(workouts.finishWorkout(lightenedId))

        // Pass closed after Day A + Day B -> rolled over to LIGHT; both sessions present in history.
        assertEquals(TrainingWeekVariant.LIGHT, programs.observeTrainingWeekPass(program.id).first().variant)
        assertEquals(listOf(false, true), workouts.history.first().map { it.isLightened })

        // 3. First LIGHT run of Day A: no LIGHT suggestions, but normal HEAVY history for bench counts for calibration; row has none.
        val lightDayA = requireNotNull(workouts.startWorkout(dayA.id))
        val lightDayASession = requireNotNull(workouts.observeWorkout(lightDayA).first())
        assertEquals(WeekVariant.LIGHT, lightDayASession.summary.weekVariant)
        assertTrue(workouts.firstSetSuggestions(lightDayA).isEmpty())
        assertEquals(
            setOf(lightDayASession.exercises[0].id),
            workouts.exercisesWithNormalHistory(lightDayA),
        )
        assertTrue(workouts.cancelWorkout(lightDayA))

        // 4. First LIGHT run of Day B: squat only had a lightened HEAVY session -> NOT in exercisesWithNormalHistory.
        val lightDayB = requireNotNull(workouts.startWorkout(dayB.id))
        assertTrue(workouts.exercisesWithNormalHistory(lightDayB).isEmpty())
        val squatExercise = requireNotNull(workouts.observeWorkout(lightDayB).first()).exercises.single()
        assertTrue(workouts.setSessionLighteningMode(lightDayB, SessionLighteningMode.FEWER_SETS))
        assertTrue(workouts.logSet(lightDayB, squatExercise, LoggedSet(1, SetResult.WeightAndReps(70.0, 8))))
        assertTrue(workouts.finishWorkout(lightDayB))

        // Day B completed in LIGHT pass without changing variant to HEAVY (Day A still TODO).
        val pass = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.LIGHT, pass.variant)
        assertEquals(TrainingWeekDayStatus.COMPLETED, pass.statusOf(dayB.id))
        assertEquals(TrainingWeekDayStatus.TODO, pass.statusOf(dayA.id))
    }
}
