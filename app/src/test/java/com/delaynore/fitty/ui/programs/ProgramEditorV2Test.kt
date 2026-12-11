package com.delaynore.fitty.ui.programs

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.DAY_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.trimmedGraphemeCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgramEditorV2Test {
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
    fun activeWorkoutBannerShownOnlyForMatchingExistingProgram() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val workouts = FakeWorkoutsRepository(
            trainingDays = mapOf(
                10L to WorkoutSession(
                    summary = WorkoutSummary(
                        id = 0L,
                        programName = "Силовая",
                        dayName = "День A",
                        finishedAtMillis = null,
                        programId = 1L,
                    ),
                    exercises = emptyList(),
                ),
            ),
        )
        workouts.startWorkout(10L)
        val viewModel = ProgramEditorViewModel(programs, { 0L }, workouts)
        backgroundScope.launch { viewModel.uiState.collect() }

        viewModel.openEditor(TrainingProgram(1L, "Силовая", emptyList()))
        runCurrent()
        assertTrue(viewModel.uiState.value.hasRunningWorkout)

        viewModel.openEditor(TrainingProgram(2L, "Другая", emptyList()))
        runCurrent()
        assertFalse(viewModel.uiState.value.hasRunningWorkout)

        viewModel.openEditor(null)
        runCurrent()
        assertFalse(viewModel.uiState.value.hasRunningWorkout)
    }

    @Test
    fun moveDayReordersDaysWhilePreservingIds() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        viewModel.openEditor(
            TrainingProgram(
                id = 1L,
                name = "Сплит",
                days = listOf(
                    TrainingDay(11L, "День 1", emptyList()),
                    TrainingDay(12L, "День 2", emptyList()),
                    TrainingDay(13L, "День 3", emptyList()),
                ),
            ),
        )

        viewModel.moveDay(13L, 0)
        runCurrent()
        assertEquals(listOf(13L, 11L, 12L), viewModel.uiState.value.days.map { it.id })
        assertTrue(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun duplicateDayTrimsTo40GraphemesDiscardsUneditedAndKeepsEdited() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        val longName = "Д".repeat(40)
        viewModel.openEditor(
            TrainingProgram(
                id = 1L,
                name = "Сплит",
                days = listOf(
                    TrainingDay(
                        id = 11L,
                        name = longName,
                        exercises = listOf(
                            TrainingExercise(
                                id = 101L,
                                name = "Присед",
                                recommendedSets = 4,
                                goal = ExerciseGoal.Repetitions(8, 10),
                                lightManualOverride = true,
                                lightRecommendedSets = 3,
                            ),
                        ),
                    ),
                ),
            ),
        )

        viewModel.duplicateDay(11L)
        runCurrent()
        val copyState = viewModel.uiState.value
        assertTrue(copyState.isCopyDaySession)
        val copied = requireNotNull(copyState.editingDay)
        assertNotEquals(11L, copied.id)
        assertTrue(copied.name.endsWith(" (копия)"))
        assertTrue(copied.name.trimmedGraphemeCount() <= DAY_NAME_MAX_GRAPHEMES)
        assertEquals(1, copied.exercises.size)
        assertNotEquals(101L, copied.exercises.single().id)
        assertTrue(copied.exercises.single().lightManualOverride)

        viewModel.leaveDayEditor()
        runCurrent()
        assertEquals(1, viewModel.uiState.value.days.size)
        assertFalse(viewModel.uiState.value.hasChanges)

        viewModel.duplicateDay(11L)
        viewModel.changeDayName("Ноги 2")
        viewModel.leaveDayEditor()
        runCurrent()
        assertEquals(2, viewModel.uiState.value.days.size)
        assertEquals("Ноги 2", viewModel.uiState.value.days.last().name)
        assertTrue(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun emptyNewDayIsDiscardedOnBackWithoutMarkingChanges() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        viewModel.openEditor(
            TrainingProgram(id = 1L, name = "Сплит", days = listOf(TrainingDay(11L, "День 1", emptyList()))),
        )

        viewModel.addDay()
        runCurrent()
        assertEquals(1, viewModel.uiState.value.programDays.size)
        assertTrue(viewModel.uiState.value.editingDay?.name?.isEmpty() == true)
        assertFalse(viewModel.uiState.value.hasChanges)
        viewModel.leaveDayEditor()
        runCurrent()
        assertEquals(1, viewModel.uiState.value.days.size)
        assertFalse(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun newDayWithExerciseAppearsInProgramDraftOnBack() = runTest(dispatcher) {
        val viewModel = ProgramEditorViewModel(FakeProgramsRepository(), { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        viewModel.openEditor()
        viewModel.addDay()
        viewModel.selectExercise(CatalogExercise("squat", "Squat", ExerciseType.WEIGHT_AND_REPS), replaceId = null)
        runCurrent()
        assertTrue(viewModel.uiState.value.programDays.isEmpty())

        viewModel.leaveDayEditor()
        runCurrent()
        val day = viewModel.uiState.value.programDays.single()
        assertEquals("squat", day.exercises.single().catalogExerciseId)
        assertFalse(day.valid)
        assertTrue(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun removeDayUndoRestoresExactPositionAndClearsHasChanges() = runTest(dispatcher) {
        var now = 1_000L
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { now }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        viewModel.openEditor(
            TrainingProgram(
                id = 1L,
                name = "Сплит",
                days = listOf(
                    TrainingDay(11L, "День 1", emptyList()),
                    TrainingDay(12L, "День 2", emptyList()),
                    TrainingDay(13L, "День 3", emptyList()),
                ),
            ),
        )

        viewModel.removeDay(12L)
        runCurrent()
        assertEquals(listOf(11L, 13L), viewModel.uiState.value.days.map { it.id })
        assertTrue(viewModel.uiState.value.hasChanges)
        assertEquals(12L, viewModel.uiState.value.pendingDayUndo?.day?.id)

        now += 1_000L
        viewModel.restoreDay(12L)
        runCurrent()
        assertEquals(listOf(11L, 12L, 13L), viewModel.uiState.value.days.map { it.id })
        assertNull(viewModel.uiState.value.pendingDayUndo)
        assertFalse(viewModel.uiState.value.hasChanges)

        viewModel.removeDay(12L)
        advanceTimeBy(3_100L)
        runCurrent()
        assertNull(viewModel.uiState.value.pendingDayUndo)
        assertEquals(listOf(11L, 13L), viewModel.uiState.value.days.map { it.id })
    }

    @Test
    fun addReplaceAndUndoDeleteExerciseInDayEditor() = runTest(dispatcher) {
        var now = 1_000L
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { now }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        viewModel.openEditor(
            TrainingProgram(
                id = 1L,
                name = "Сплит",
                days = listOf(
                    TrainingDay(
                        id = 11L,
                        name = "День 1",
                        exercises = listOf(
                            TrainingExercise(
                                id = 101L,
                                name = "Жим лёжа",
                                recommendedSets = 4,
                                goal = ExerciseGoal.Repetitions(8, 10),
                                catalogExerciseId = "bench",
                            ),
                        ),
                    ),
                ),
            ),
        )
        viewModel.openDay(11L)
        runCurrent()
        assertNull(viewModel.uiState.value.expandedExerciseId)

        val squat = CatalogExercise(
            id = "squat",
            name = "Присед",
            type = ExerciseType.WEIGHT_AND_REPS,
        )
        viewModel.selectExercise(squat, replaceId = null)
        runCurrent()
        val addedId = viewModel.uiState.value.editingDay!!.exercises.last().id
        assertEquals(addedId, viewModel.uiState.value.expandedExerciseId)

        val plank = CatalogExercise(
            id = "plank",
            name = "Планка",
            type = ExerciseType.DURATION,
        )
        viewModel.selectExercise(plank, replaceId = 101L)
        runCurrent()
        val replaced = viewModel.uiState.value.editingDay!!.exercises.first()
        assertEquals("Планка", replaced.name)
        assertEquals("", replaced.target)
        assertFalse(replaced.progressionEnabled)

        viewModel.deleteExercise(101L)
        runCurrent()
        assertEquals(1, viewModel.uiState.value.editingDay!!.exercises.size)
        assertEquals(101L, viewModel.uiState.value.pendingExerciseUndo?.exercise?.id)

        now += 1_000L
        viewModel.restoreExercise()
        runCurrent()
        assertEquals(listOf(101L, addedId), viewModel.uiState.value.editingDay!!.exercises.map { it.id })
        assertNull(viewModel.uiState.value.pendingExerciseUndo)
    }

    @Test
    fun pairedHeavyLightTargetsAutoRecalculateManualOverrideAndReset() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        viewModel.openEditor(
            TrainingProgram(
                id = 1L,
                name = "Сплит",
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
                days = listOf(
                    TrainingDay(
                        id = 11L,
                        name = "День 1",
                        exercises = listOf(
                            TrainingExercise(
                                id = 101L,
                                name = "Жим лёжа",
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(8, 12),
                            ),
                        ),
                    ),
                ),
            ),
        )
        viewModel.openDay(11L)
        runCurrent()
        val initial = viewModel.uiState.value.editingDay!!.exercises.single()
        assertEquals(3, initial.effectiveLightSets)
        assertEquals(ExerciseGoal.Repetitions(6, 10), initial.effectiveLightGoal)

        viewModel.changeExercise(101L) {
            it.copy(
                lightManualOverride = true,
                lightSets = "3",
                lightRepsMode = RepsTargetMode.RANGE,
                lightTarget = "7",
                lightTargetMax = "11",
            )
        }
        viewModel.changeLightWeekRule(LightWeekRule.FEWER_SETS)
        runCurrent()
        val overridden = viewModel.uiState.value.editingDay!!.exercises.single()
        assertTrue(overridden.lightManualOverride)
        assertEquals(ExerciseGoal.Repetitions(7, 11), overridden.effectiveLightGoal)

        viewModel.resetExerciseLightToRule(101L)
        runCurrent()
        val reset = viewModel.uiState.value.editingDay!!.exercises.single()
        assertFalse(reset.lightManualOverride)
        assertEquals(2, reset.effectiveLightSets)
        assertEquals(ExerciseGoal.Repetitions(8, 12), reset.effectiveLightGoal)
    }

    @Test
    fun invalidCollapsedExerciseAutoExpandsOnFinishDay() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { 0L }, FakeWorkoutsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        viewModel.openEditor(
            TrainingProgram(
                id = 1L,
                name = "Сплит",
                alternatingWeeks = true,
                days = listOf(
                    TrainingDay(
                        id = 11L,
                        name = "День 1",
                        exercises = listOf(
                            TrainingExercise(id = 101L, name = "Жим", recommendedSets = 3, goal = ExerciseGoal.Repetitions(8, 12)),
                            TrainingExercise(id = 102L, name = "Присед", recommendedSets = 3, goal = ExerciseGoal.Repetitions(8, 12)),
                        ),
                    ),
                ),
            ),
        )
        viewModel.openDay(11L)
        viewModel.changeExercise(102L) {
            it.copy(repsMode = RepsTargetMode.RANGE, target = "12", targetMax = "8")
        }
        viewModel.collapseExercise()
        runCurrent()
        assertNull(viewModel.uiState.value.expandedExerciseId)
        assertTrue(viewModel.uiState.value.editingDay!!.exercises[1].lightAutoPaused)

        viewModel.finishDay()
        runCurrent()
        assertTrue(viewModel.uiState.value.showDayErrors)
        assertEquals(102L, viewModel.uiState.value.expandedExerciseId)
    }
}
