package com.delaynore.fitty.ui.programs

import com.delaynore.fitty.data.exercises.CatalogExercise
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

    @Test
    fun `compatible day replace between WEIGHT_AND_REPS and REPS preserves target, manual light, progression, position and expansion`() = runTest(dispatcher) {
        val repo = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(repo, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        val program = TrainingProgram(
            id = 4L,
            name = "Силовая",
            alternatingWeeks = true,
            lightWeekRule = LightWeekRule.EASIER_SETS,
            days = listOf(
                TrainingDay(
                    id = 40L,
                    name = "День А",
                    exercises = listOf(
                        TrainingExercise(
                            id = 400L,
                            name = "Жим штанги лёжа",
                            recommendedSets = 3,
                            goal = ExerciseGoal.Repetitions(8, 12),
                            catalogExerciseId = "barbell-bench-press",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            progressionEnabled = false,
                            lightManualOverride = true,
                            lightRecommendedSets = 2,
                            lightGoal = ExerciseGoal.Repetitions(6, 10),
                        ),
                        TrainingExercise(
                            id = 401L,
                            name = "Планка на предплечьях",
                            recommendedSets = 3,
                            goal = ExerciseGoal.Duration(60),
                            catalogExerciseId = "plank",
                            type = ExerciseType.DURATION,
                            progressionEnabled = false,
                        ),
                    ),
                ),
            ),
        )

        viewModel.openEditor(program)
        viewModel.openDay(40L)
        viewModel.toggleExerciseExpanded(400L)
        runCurrent()

        viewModel.selectExercise(
            CatalogExercise("push-ups", "Отжимания", ExerciseType.REPS),
            replaceId = 400L,
        )
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(400L, state.expandedExerciseId)
        val exercises = state.editingDay!!.exercises
        assertEquals(listOf(400L, 401L), exercises.map { it.id })
        val replaced = exercises[0]
        assertEquals("Отжимания", replaced.name)
        assertEquals("push-ups", replaced.catalogExerciseId)
        assertEquals(ExerciseType.REPS, replaced.type)
        assertEquals("3", replaced.sets)
        assertEquals(RepsTargetMode.RANGE, replaced.repsMode)
        assertEquals(ExerciseGoal.Repetitions(8, 12), replaced.goal)
        assertFalse(replaced.progressionEnabled)
        assertTrue(replaced.lightManualOverride)
        assertEquals(2, replaced.effectiveLightSets)
        assertEquals(ExerciseGoal.Repetitions(6, 10), replaced.effectiveLightGoal)
    }

    @Test
    fun `incompatible day replace resets goal and manual light to auto and resets progression to new type default`() = runTest(dispatcher) {
        val repo = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(repo, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        val program = TrainingProgram(
            id = 5L,
            name = "Силовая",
            alternatingWeeks = true,
            lightWeekRule = LightWeekRule.FEWER_SETS,
            days = listOf(
                TrainingDay(
                    id = 50L,
                    name = "День А",
                    exercises = listOf(
                        TrainingExercise(
                            id = 500L,
                            name = "Жим штанги лёжа",
                            recommendedSets = 4,
                            goal = ExerciseGoal.Repetitions(8, 12),
                            catalogExerciseId = "barbell-bench-press",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            progressionEnabled = true,
                            lightManualOverride = true,
                            lightRecommendedSets = 2,
                            lightGoal = ExerciseGoal.Repetitions(6, 10),
                        ),
                    ),
                ),
            ),
        )

        viewModel.openEditor(program)
        viewModel.openDay(50L)
        viewModel.toggleExerciseExpanded(500L)
        runCurrent()

        // WEIGHT_AND_REPS -> DURATION: sets kept, goal cleared, progression=false, auto light=4 sets (progression off)
        viewModel.selectExercise(
            CatalogExercise("plank", "Планка на предплечьях", ExerciseType.DURATION),
            replaceId = 500L,
        )
        runCurrent()

        val afterDuration = viewModel.uiState.value.editingDay!!.exercises.single()
        assertEquals(500L, viewModel.uiState.value.expandedExerciseId)
        assertEquals(ExerciseType.DURATION, afterDuration.type)
        assertEquals("4", afterDuration.sets)
        assertEquals("", afterDuration.target)
        assertEquals(null, afterDuration.goal)
        assertFalse(afterDuration.progressionEnabled)
        assertFalse(afterDuration.lightManualOverride)
        assertEquals(4, afterDuration.effectiveLightSets)
        assertEquals(null, afterDuration.effectiveLightGoal)

        // DURATION -> WEIGHT_AND_REPS under FEWER_SETS: sets kept, repsMode=NONE, progression=true, auto light=3 sets
        viewModel.selectExercise(
            CatalogExercise("barbell-squat", "Приседания со штангой", ExerciseType.WEIGHT_AND_REPS),
            replaceId = 500L,
        )
        runCurrent()

        val afterSquat = viewModel.uiState.value.editingDay!!.exercises.single()
        assertEquals(ExerciseType.WEIGHT_AND_REPS, afterSquat.type)
        assertEquals("4", afterSquat.sets)
        assertEquals(RepsTargetMode.NONE, afterSquat.repsMode)
        assertEquals(null, afterSquat.goal)
        assertTrue(afterSquat.progressionEnabled)
        assertFalse(afterSquat.lightManualOverride)
        assertEquals(3, afterSquat.effectiveLightSets)
        assertEquals(null, afterSquat.effectiveLightGoal)
    }

    @Test
    fun `incompatible day replace under MANUAL light rule preserves manual light sets and clears light goal`() = runTest(dispatcher) {
        val repo = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(repo, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        val program = TrainingProgram(
            id = 6L,
            name = "Ручная",
            alternatingWeeks = true,
            lightWeekRule = LightWeekRule.MANUAL,
            days = listOf(
                TrainingDay(
                    id = 60L,
                    name = "День А",
                    exercises = listOf(
                        TrainingExercise(
                            id = 600L,
                            name = "Жим штанги лёжа",
                            recommendedSets = 4,
                            goal = ExerciseGoal.Repetitions(8, 12),
                            catalogExerciseId = "barbell-bench-press",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            progressionEnabled = true,
                            lightManualOverride = true,
                            lightRecommendedSets = 2,
                            lightGoal = ExerciseGoal.Repetitions(6, 10),
                        ),
                    ),
                ),
            ),
        )

        viewModel.openEditor(program)
        viewModel.openDay(60L)
        viewModel.toggleExerciseExpanded(600L)
        runCurrent()

        viewModel.selectExercise(
            CatalogExercise("running", "Бег", ExerciseType.DISTANCE),
            replaceId = 600L,
        )
        runCurrent()

        val replaced = viewModel.uiState.value.editingDay!!.exercises.single()
        assertEquals(ExerciseType.DISTANCE, replaced.type)
        assertEquals("4", replaced.sets)
        assertEquals(null, replaced.goal)
        assertFalse(replaced.progressionEnabled)
        assertTrue(replaced.lightManualOverride)
        assertEquals(2, replaced.effectiveLightSets)
        assertEquals("2", replaced.lightSets)
        assertEquals(null, replaced.effectiveLightGoal)
        assertEquals("", replaced.lightTarget)

        // Subsequent heavy-goal edits must not overwrite the preserved manual light sets.
        viewModel.changeExercise(600L) { it.copy(target = "500") }
        runCurrent()

        val afterGoalEdit = viewModel.uiState.value.editingDay!!.exercises.single()
        assertEquals(ExerciseGoal.Distance(500.0), afterGoalEdit.goal)
        assertTrue(afterGoalEdit.lightManualOverride)
        assertEquals(2, afterGoalEdit.effectiveLightSets)
        assertEquals("2", afterGoalEdit.lightSets)
        assertEquals(null, afterGoalEdit.effectiveLightGoal)
        assertEquals("", afterGoalEdit.lightTarget)
    }
}
