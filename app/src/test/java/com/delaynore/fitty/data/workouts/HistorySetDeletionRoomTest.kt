package com.delaynore.fitty.data.workouts

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HistorySetDeletionRoomTest {
    private lateinit var database: FittyDatabase
    private lateinit var workouts: WorkoutsRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FittyDatabase::class.java).build()
        workouts = RoomWorkoutsRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun deletingAnExercisesLastSetRemovesItsSnapshotFromHistory() = runBlocking {
        val original = completeWorkout()
        val (first, weighted, last) = original.exercises

        assertTrue(workouts.deleteCompletedSet(original.summary.id, weighted.sets.single().id))

        assertEquals(listOf(first, last), workout(original.summary.id).exercises)
    }

    @Test
    fun undoRestoresTheRemovedExerciseAndSetWithTheirOriginalSnapshotsAndOrder() = runBlocking {
        val original = completeWorkout()
        val id = original.summary.id
        val weighted = original.exercises[1]
        assertEquals(setOf(1), weighted.removedPositions)
        val deletion = requireNotNull(workouts.deleteCompletedSetWithUndo(id, weighted.sets.single().id))
        assertEquals(listOf(original.exercises[0], original.exercises[2]), workout(id).exercises)

        assertTrue(workouts.restoreCompletedSet(deletion))

        assertEquals(original, workout(id))
        assertFalse(workouts.restoreCompletedSet(deletion))
    }

    @Test
    fun undoRestoresAMiddleSetWithItsOriginalIdAndPosition() = runBlocking {
        val original = completeWorkout(firstSetCount = 3)
        val id = original.summary.id
        val first = original.exercises.first()
        val deletion = requireNotNull(workouts.deleteCompletedSetWithUndo(id, first.sets[1].id))
        assertEquals(listOf(first.sets.first(), first.sets.last()), workout(id).exercises.first().sets)

        assertTrue(workouts.restoreCompletedSet(deletion))

        assertEquals(original, workout(id))
    }

    @Test
    fun newerDeletionSupersedesUndoAndTheFinalSetStaysInHistory() = runBlocking {
        val original = completeWorkout()
        val id = original.summary.id
        val (first, weighted, last) = original.exercises
        val older = requireNotNull(workouts.deleteCompletedSetWithUndo(id, weighted.sets.single().id))
        val latest = requireNotNull(workouts.deleteCompletedSetWithUndo(id, first.sets.single().id))
        assertFalse(workouts.restoreCompletedSet(older))
        assertEquals(listOf(last), workout(id).exercises)

        assertEquals(0, database.workouts().deleteCompletedSet(id, last.sets.single().id))
        assertTrue(workouts.restoreCompletedSet(latest))
        assertEquals(listOf(first, last), workout(id).exercises)
        assertTrue(workouts.deleteCompletedSet(id, first.sets.single().id))
        assertFalse(workouts.deleteCompletedSet(id, last.sets.single().id))
        assertEquals(listOf(last), workout(id).exercises)
    }

    @Test
    fun permanentWorkoutDeletionInvalidatesSetUndo() = runBlocking {
        val original = completeWorkout()
        val id = original.summary.id
        val deletion = requireNotNull(workouts.deleteCompletedSetWithUndo(id, original.exercises[1].sets.single().id))

        assertTrue(workouts.deleteCompletedWorkout(id))

        assertFalse(workouts.restoreCompletedSet(deletion))
        assertNull(workouts.observeWorkout(id).first())
        assertTrue(workouts.history.first().isEmpty())
    }

    private suspend fun completeWorkout(firstSetCount: Int = 1): WorkoutSession {
        val programs = RoomProgramsRepository(database)
        val exercises = listOf(
            TrainingExercise(0, "Push-up", 3, ExerciseGoal.Repetitions(8), "push-up", ExerciseType.REPS),
            TrainingExercise(0, "Bench press", 3, ExerciseGoal.Repetitions(8, 12), "bench", ExerciseType.WEIGHT_AND_REPS),
            TrainingExercise(0, "Plank", 3, ExerciseGoal.Duration(30), "plank", ExerciseType.DURATION),
        )
        programs.saveProgram(TrainingProgram(0, "Strength", listOf(TrainingDay(0, "Day", exercises))))
        val day = requireNotNull(programs.homeProgram.first()).days.single()
        val id = requireNotNull(workouts.startWorkout(day.id))
        val (first, weighted, last) = workout(id).exercises
        for (position in 1..firstSetCount) {
            assertTrue(workouts.logSet(id, first, LoggedSet(position, SetResult.Reps(8))))
        }
        assertNotNull(workouts.removeSetPosition(id, weighted, position = 1, isRecorded = false))
        assertTrue(workouts.logSet(id, weighted, LoggedSet(2, SetResult.WeightAndReps(60.0, 8))))
        assertTrue(workouts.logSet(id, last, LoggedSet(1, SetResult.Duration(35))))
        assertTrue(workouts.finishWorkout(id))
        return workout(id)
    }

    private suspend fun workout(id: Long) = requireNotNull(workouts.observeWorkout(id).first())
}
