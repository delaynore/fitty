package com.delaynore.fitty.ui.programs

import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.DAY_NAME_MAX_GRAPHEMES
import com.delaynore.fitty.domain.trimmedGraphemeCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        runCurrent()

        viewModel.openEditor(TrainingProgram(1L, "Силовая", emptyList()))
        assertTrue(viewModel.uiState.value.hasRunningWorkout)

        viewModel.openEditor(TrainingProgram(2L, "Другая", emptyList()))
        assertFalse(viewModel.uiState.value.hasRunningWorkout)

        viewModel.openEditor(null)
        assertFalse(viewModel.uiState.value.hasRunningWorkout)
    }

    @Test
    fun moveDayReordersDaysWhilePreservingIds() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { 0L })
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
        assertEquals(listOf(13L, 11L, 12L), viewModel.uiState.value.days.map { it.id })
        assertTrue(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun duplicateDayTrimsTo40GraphemesDiscardsUneditedAndKeepsEdited() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { 0L })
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
        val copyState = viewModel.uiState.value
        assertTrue(copyState.isCopyDaySession)
        val copied = requireNotNull(copyState.editingDay)
        assertNotEquals(11L, copied.id)
        assertTrue(copied.name.endsWith(" (копия)"))
        assertTrue(copied.name.trimmedGraphemeCount() <= DAY_NAME_MAX_GRAPHEMES)
        assertEquals(1, copied.exercises.size)
        assertNotEquals(101L, copied.exercises.single().id)
        assertTrue(copied.exercises.single().lightManualOverride)

        // Leave without edits -> silently discarded, hasChanges remains false
        viewModel.leaveDayEditor()
        assertEquals(1, viewModel.uiState.value.days.size)
        assertFalse(viewModel.uiState.value.hasChanges)

        // Duplicate again, edit name, leave -> kept at end of list
        viewModel.duplicateDay(11L)
        viewModel.changeDayName("Ноги 2")
        viewModel.leaveDayEditor()
        assertEquals(2, viewModel.uiState.value.days.size)
        assertEquals("Ноги 2", viewModel.uiState.value.days.last().name)
        assertTrue(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun emptyNewDayIsDiscardedOnBackWithoutMarkingChanges() = runTest(dispatcher) {
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { 0L })
        viewModel.openEditor(
            TrainingProgram(id = 1L, name = "Сплит", days = listOf(TrainingDay(11L, "День 1", emptyList()))),
        )

        viewModel.addDay()
        assertEquals(2, viewModel.uiState.value.days.size)
        viewModel.leaveDayEditor()
        assertEquals(1, viewModel.uiState.value.days.size)
        assertFalse(viewModel.uiState.value.hasChanges)
    }

    @Test
    fun removeDayUndoRestoresExactPositionAndClearsHasChanges() = runTest(dispatcher) {
        var now = 1_000L
        val programs = FakeProgramsRepository()
        val viewModel = ProgramEditorViewModel(programs, { now })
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
        assertEquals(listOf(11L, 13L), viewModel.uiState.value.days.map { it.id })
        assertTrue(viewModel.uiState.value.hasChanges)
        assertEquals(12L, viewModel.uiState.value.pendingDayUndo?.day?.id)

        now += 1_000L
        viewModel.restoreDay(12L)
        assertEquals(listOf(11L, 12L, 13L), viewModel.uiState.value.days.map { it.id })
        assertNull(viewModel.uiState.value.pendingDayUndo)
        assertFalse(viewModel.uiState.value.hasChanges)

        // Removing again and letting 3s elapse finalizes deletion
        viewModel.removeDay(12L)
        advanceTimeBy(3_100L)
        runCurrent()
        assertNull(viewModel.uiState.value.pendingDayUndo)
        assertEquals(listOf(11L, 13L), viewModel.uiState.value.days.map { it.id })
    }
}
