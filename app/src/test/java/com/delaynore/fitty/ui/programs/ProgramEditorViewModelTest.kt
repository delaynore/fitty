package com.delaynore.fitty.ui.programs

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.domain.DistanceDisplayUnit
import com.delaynore.fitty.domain.LightWeekRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgramEditorViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `enabling alternating weeks on existing program auto calculates light targets and toggling back clears hasChanges`() = runTest(dispatcher) {
        val repo = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(repo, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        val program = TrainingProgram(
            id = 1L,
            name = "Силовая",
            alternatingWeeks = false,
            lightWeekRule = LightWeekRule.EASIER_SETS,
            days = listOf(
                TrainingDay(
                    id = 10L,
                    name = "День А",
                    exercises = listOf(
                        TrainingExercise(
                            id = 100L,
                            name = "Жим лёжа",
                            recommendedSets = 4,
                            goal = ExerciseGoal.Repetitions(8, 12),
                            type = ExerciseType.WEIGHT_AND_REPS,
                            progressionEnabled = true,
                        ),
                        TrainingExercise(
                            id = 101L,
                            name = "Планка",
                            recommendedSets = 3,
                            goal = ExerciseGoal.Duration(60),
                            type = ExerciseType.DURATION,
                            progressionEnabled = false,
                        ),
                        TrainingExercise(
                            id = 102L,
                            name = "Бег",
                            recommendedSets = 1,
                            goal = ExerciseGoal.Distance(2000.0),
                            type = ExerciseType.DISTANCE,
                            progressionEnabled = true,
                        ),
                    ),
                ),
            ),
        )

        viewModel.openEditor(program)
        runCurrent()
        assertFalse(viewModel.uiState.value.alternatingWeeks)
        assertFalse(viewModel.uiState.value.hasChanges)

        viewModel.setAlternatingWeeks(true)
        runCurrent()
        val enabledState = viewModel.uiState.value
        assertTrue(enabledState.alternatingWeeks)
        assertEquals(LightWeekRule.EASIER_SETS, enabledState.lightWeekRule)
        assertTrue(enabledState.hasChanges)

        val bench = enabledState.days.single().exercises[0]
        assertEquals(4, bench.lightRecommendedSets)
        assertEquals(ExerciseGoal.Repetitions(6, 10), bench.lightGoal)
        assertEquals(RepsTargetMode.RANGE, bench.lightRepsMode)

        val plank = enabledState.days.single().exercises[1]
        assertEquals(3, plank.lightRecommendedSets)
        assertEquals(ExerciseGoal.Duration(60), plank.lightGoal)

        val run = enabledState.days.single().exercises[2]
        assertEquals(ExerciseGoal.Distance(1600.0), run.lightGoal)
        assertEquals(DistanceDisplayUnit.KILOMETERS, run.lightDistanceUnit)

        viewModel.setAlternatingWeeks(false)
        runCurrent()
        assertFalse(viewModel.uiState.value.alternatingWeeks)
        assertFalse(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun `changing light week rule recalculates auto exercises, preserves manual overrides, and saves to repository`() = runTest(dispatcher) {
        val repo = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(repo, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        val program = TrainingProgram(
            id = 2L,
            name = "Фулбоди",
            alternatingWeeks = true,
            lightWeekRule = LightWeekRule.EASIER_SETS,
            days = listOf(
                TrainingDay(
                    id = 20L,
                    name = "День 1",
                    exercises = listOf(
                        TrainingExercise(
                            id = 200L,
                            name = "Присед",
                            recommendedSets = 4,
                            goal = ExerciseGoal.Repetitions(8),
                            type = ExerciseType.WEIGHT_AND_REPS,
                            progressionEnabled = true,
                            lightManualOverride = false,
                            lightRecommendedSets = 4,
                            lightGoal = ExerciseGoal.Repetitions(6),
                        ),
                        TrainingExercise(
                            id = 201L,
                            name = "Тяга",
                            recommendedSets = 3,
                            goal = ExerciseGoal.Repetitions(10),
                            type = ExerciseType.WEIGHT_AND_REPS,
                            progressionEnabled = true,
                            lightManualOverride = true,
                            lightRecommendedSets = 2,
                            lightGoal = ExerciseGoal.Repetitions(5),
                        ),
                    ),
                ),
            ),
        )

        viewModel.openEditor(program)
        runCurrent()
        assertEquals(1, viewModel.uiState.value.manualLightOverridesCount)

        viewModel.changeLightWeekRule(LightWeekRule.FEWER_SETS)
        runCurrent()
        val updated = viewModel.uiState.value
        assertEquals(LightWeekRule.FEWER_SETS, updated.lightWeekRule)
        assertTrue(updated.hasChanges)

        val squat = updated.days.single().exercises[0]
        assertEquals(3, squat.lightRecommendedSets)
        assertEquals(ExerciseGoal.Repetitions(8), squat.lightGoal)

        val row = updated.days.single().exercises[1]
        assertEquals(2, row.lightRecommendedSets)
        assertEquals(ExerciseGoal.Repetitions(5), row.lightGoal)

        viewModel.saveProgram()
        advanceUntilIdle()

        val saved = repo.observeProgram(2L).first()!!
        assertTrue(saved.alternatingWeeks)
        assertEquals(LightWeekRule.FEWER_SETS, saved.lightWeekRule)
        assertEquals(3, saved.days.single().exercises[0].lightRecommendedSets)
        assertEquals(2, saved.days.single().exercises[1].lightRecommendedSets)
    }

    @Test
    fun `changing light distance display unit updates display without setting manual override`() = runTest(dispatcher) {
        val repo = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(repo, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        val program = TrainingProgram(
            id = 3L,
            name = "Кардио",
            alternatingWeeks = true,
            lightWeekRule = LightWeekRule.EASIER_SETS,
            days = listOf(
                TrainingDay(
                    id = 30L,
                    name = "Бег",
                    exercises = listOf(
                        TrainingExercise(
                            id = 300L,
                            name = "Бег на дорожке",
                            recommendedSets = 1,
                            goal = ExerciseGoal.Distance(1000.0),
                            type = ExerciseType.DISTANCE,
                            progressionEnabled = true,
                        ),
                    ),
                ),
            ),
        )

        viewModel.openEditor(program)
        viewModel.openDay(30L)
        runCurrent()

        val initial = viewModel.uiState.value.editingDay!!.exercises.single()
        assertFalse(initial.lightManualOverride)
        assertEquals(DistanceDisplayUnit.METERS, initial.lightDistanceUnit)
        assertEquals("800", initial.lightTarget)

        viewModel.changeLightDistanceUnit(300L, DistanceDisplayUnit.KILOMETERS)
        runCurrent()

        val toggled = viewModel.uiState.value.editingDay!!.exercises.single()
        assertFalse(toggled.lightManualOverride)
        assertEquals(DistanceDisplayUnit.KILOMETERS, toggled.lightDistanceUnit)
        assertEquals("0,8", toggled.lightTarget)
        assertEquals(ExerciseGoal.Distance(800.0), toggled.effectiveLightGoal)
    }
}
