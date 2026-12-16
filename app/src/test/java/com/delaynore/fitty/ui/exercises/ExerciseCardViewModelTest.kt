package com.delaynore.fitty.ui.exercises

import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseProgramUsage
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.ExerciseUsage
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import kotlinx.coroutines.Dispatchers
import com.delaynore.fitty.domain.ExerciseRemovalAction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseCardViewModelTest {
    private val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setMain() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun resetMain() {
        Dispatchers.resetMain()
    }

    @Test
    fun requestDeleteShowsBlockedSheetWhenUsedInPrograms() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Своя тяга", ExerciseType.WEIGHT_AND_REPS)
        val usages = listOf(ExerciseProgramUsage(1, "Силовая", 10, "Спина"))
        repo.usageByExerciseId[custom.id] = ExerciseUsage(programDays = usages)

        val viewModel = ExerciseCardViewModel(custom.id, repo)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()

        assertEquals(ExerciseDeleteSheet.Blocked(usages), viewModel.uiState.value.deleteSheet)
        assertNull(viewModel.uiState.value.pendingEvent)

        viewModel.dismissDeleteSheet()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.deleteSheet)
        collector.cancel()
    }

    @Test
    fun requestDeleteAndConfirmDeletesUnusedExerciseAndEmitsDeletedEvent() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Своя тяга", ExerciseType.WEIGHT_AND_REPS)
        repo.usageByExerciseId[custom.id] = ExerciseUsage(
            programDays = emptyList(),
            usedInActiveWorkout = true,
            usedInHistory = false,
        )

        val viewModel = ExerciseCardViewModel(custom.id, repo)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()
        assertEquals(ExerciseDeleteSheet.Confirm(), viewModel.uiState.value.deleteSheet)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.deleteSheet)
        assertEquals(ExerciseCardEvent.Deleted, viewModel.uiState.value.pendingEvent)
        assertFalse(repo.allExercises.value.any { it.id == custom.id })

        viewModel.consumeEvent(ExerciseCardEvent.Deleted)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.pendingEvent)
        collector.cancel()
    }

    @Test
    fun builtInExerciseOffersArchiveInsteadOfPermanentDelete() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val builtIn = CatalogExercise("bench-press", "Жим штанги лёжа", ExerciseType.WEIGHT_AND_REPS)
        repo.allExercises.value = listOf(builtIn)

        val viewModel = ExerciseCardViewModel(builtIn.id, repo)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()

        assertEquals(
            ExerciseDeleteSheet.Confirm(action = ExerciseRemovalAction.ARCHIVE),
            viewModel.uiState.value.deleteSheet,
        )
        assertTrue(repo.allExercises.value.any { it.id == builtIn.id })
        collector.cancel()
    }

    @Test
    fun confirmDeleteSwitchesToBlockedIfExerciseWasAddedToProgramConcurrently() = runTest(mainDispatcher) {
        val repo = FakeExerciseCatalogRepository()
        val custom = repo.create("Своя тяга", ExerciseType.WEIGHT_AND_REPS)
        val viewModel = ExerciseCardViewModel(custom.id, repo)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.requestDelete()
        advanceUntilIdle()
        assertEquals(ExerciseDeleteSheet.Confirm(), viewModel.uiState.value.deleteSheet)

        val usages = listOf(ExerciseProgramUsage(2, "Новая", 20, "День 1"))
        repo.usageByExerciseId[custom.id] = ExerciseUsage(programDays = usages)

        viewModel.confirmDelete()
        advanceUntilIdle()

        assertEquals(ExerciseDeleteSheet.Blocked(usages), viewModel.uiState.value.deleteSheet)
        assertNull(viewModel.uiState.value.pendingEvent)
        collector.cancel()
    }
}
