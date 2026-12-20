package com.delaynore.fitty.ui.history

import androidx.lifecycle.ViewModelStore
import com.delaynore.fitty.data.workouts.CompletedSetDeletion
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.ui.UNDO_SNACKBAR_DURATION_MS
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutDetailsUndoTest {
    @Test
    fun deleteClosesTheEditorBeforePersistenceAndUndoRestoresTheSet() = runTest {
        val allowDeletion = CompletableDeferred<Unit>()
        withDetails(
            repository = { workouts ->
                object : WorkoutsRepository by workouts {
                    override suspend fun deleteCompletedSetWithUndo(sessionId: Long, setId: Long): CompletedSetDeletion? {
                        allowDeletion.await()
                        return workouts.deleteCompletedSetWithUndo(sessionId, setId)
                    }
                }
            },
        ) { details, original ->
            val exercise = original.exercises.first()
            val set = exercise.sets.first()
            details.openSetEditor(set.id)
            runCurrent()
            assertEquals(WorkoutDetailsSheet.EditSet(set.id), details.uiState.value.activeSheet)

            details.deleteSet(set.id, exercise.name)
            runCurrent()

            assertNull(details.uiState.value.activeSheet)
            assertNull(details.uiState.value.pendingSetUndo)
            assertEquals(original, details.uiState.value.details?.workout)
            allowDeletion.complete(Unit)
            runCurrent()

            val undo = requireNotNull(details.uiState.value.pendingSetUndo)
            assertEquals(exercise.name, undo.exerciseName)
            assertEquals(listOf(exercise.sets.last()), details.uiState.value.details?.workout?.exercises?.first()?.sets)

            details.restoreSet(undo)
            runCurrent()

            assertNull(details.uiState.value.pendingSetUndo)
            assertEquals(original, details.uiState.value.details?.workout)
        }
    }

    @Test
    fun expiredUndoLeavesTheSetDeleted() = runTest {
        withDetails { details, original ->
            val exercise = original.exercises.first()
            details.deleteSet(exercise.sets.first().id, exercise.name)
            runCurrent()
            val undo = requireNotNull(details.uiState.value.pendingSetUndo)

            advanceTimeBy(UNDO_SNACKBAR_DURATION_MS)
            runCurrent()

            assertNull(details.uiState.value.pendingSetUndo)
            details.restoreSet(undo)
            runCurrent()
            assertEquals(listOf(exercise.sets.last()), details.uiState.value.details?.workout?.exercises?.first()?.sets)
        }
    }

    @Test
    fun openingAnotherEditorDismissesTheOldUndoAndItsCallbackCannotRestoreTheSet() = runTest {
        withDetails { details, original ->
            val exercise = original.exercises.first()
            details.deleteSet(exercise.sets.first().id, exercise.name)
            runCurrent()
            val undo = requireNotNull(details.uiState.value.pendingSetUndo)

            details.openSetEditor(exercise.sets.last().id)
            details.restoreSet(undo)
            runCurrent()

            assertNull(details.uiState.value.pendingSetUndo)
            assertEquals(WorkoutDetailsSheet.EditSet(exercise.sets.last().id), details.uiState.value.activeSheet)
            assertEquals(listOf(exercise.sets.last()), details.uiState.value.details?.workout?.exercises?.first()?.sets)
        }
    }

    private suspend fun TestScope.withDetails(
        repository: (FakeWorkoutsRepository) -> WorkoutsRepository = { it },
        test: suspend (WorkoutDetailsViewModel, WorkoutSession) -> Unit,
    ) {
        val (workouts, id) = completedWorkout(SetResult.WeightAndReps(70.0, 6))
        val original = requireNotNull(workouts.observeWorkout(id).first())

        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val details = WorkoutDetailsViewModel(id, repository(workouts), com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository())
        val store = ViewModelStore().apply { put("details", details) }
        val collection = backgroundScope.launch { details.uiState.collect() }
        try {
            runCurrent()
            test(details, original)
        } finally {
            collection.cancel()
            store.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}
