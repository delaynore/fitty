package com.delaynore.fitty.data.workouts

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.domain.SessionLighteningMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InProgressWorkoutRoomTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "in-progress-test.db"
    private lateinit var database: FittyDatabase
    private lateinit var workouts: WorkoutsRepository
    private var dayId = 0L

    @Before
    fun createTrainingDay() = runBlocking {
        reopen()
        val programs = RoomProgramsRepository(database)
        programs.saveProgram(TrainingProgram(0, "Силовая", listOf(
            TrainingDay(0, "День А", listOf(TrainingExercise(0, "Жим штанги лёжа", null, null))),
        )))
        dayId = requireNotNull(programs.homeProgram.first()).days.single().id
    }

    @After
    fun deleteDatabase() {
        database.close()
        context.deleteDatabase(name)
    }

    @Test
    fun recordedAndCorrectedSetSurvivesReopening() = runBlocking {
        val id = requireNotNull(workouts.startWorkout(dayId))
        assertFalse(workouts.finishWorkout(id))
        val recorded = LoggedSet(1, SetResult.WeightAndReps(60.5, 6))
        assertTrue(workouts.logSet(id, exercise(id), recorded))

        reopen()
        val stored = exercise(id).sets.single()
        assertEquals(recorded.position, stored.position)
        assertEquals(recorded.result, stored.result)
        val corrected = stored.copy(result = SetResult.WeightAndReps(62.5, 7))
        assertTrue(workouts.updateInProgressSet(id, exercise(id).id, corrected))

        reopen()
        assertEquals(listOf(corrected), exercise(id).sets)
        assertEquals(id, workouts.inProgressWorkout.first()?.id)
    }

    @Test
    fun removedSetsStayGoneAfterReopeningAndCanBeRestoredIndependently() = runBlocking {
        val id = requireNotNull(workouts.startWorkout(dayId))
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(1, SetResult.WeightAndReps(60.0, 6))))
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(2, SetResult.WeightAndReps(65.0, 5))))
        val original = exercise(id)
        val second = requireNotNull(workouts.removeSetPosition(id, original, 2, isRecorded = true))
        val first = requireNotNull(workouts.removeSetPosition(id, original, 1, isRecorded = true))

        reopen()
        val removed = exercise(id)
        assertEquals(emptyList<LoggedSet>(), removed.sets)
        assertEquals(setOf(1, 2), removed.removedPositions)
        assertFalse(workouts.finishWorkout(id))
        assertTrue(workouts.restoreSetPosition(id, removed.id, 1, first.set))
        assertEquals(listOf(original.sets[0]), exercise(id).sets)
        assertEquals(setOf(2), exercise(id).removedPositions)
        assertTrue(workouts.restoreSetPosition(id, removed.id, 2, second.set))

        reopen()
        assertEquals(original.sets, exercise(id).sets)
        assertEquals(emptySet<Int>(), exercise(id).removedPositions)
    }

    @Test
    fun deletingFirstSetKeepsSecondAndAllowsAnotherSetAfterReopening() = runBlocking {
        val id = requireNotNull(workouts.startWorkout(dayId))
        val first = SetResult.WeightAndReps(60.0, 6)
        val second = SetResult.WeightAndReps(65.0, 5)
        val third = SetResult.WeightAndReps(70.0, 4)
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(1, first)))
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(2, second)))
        requireNotNull(workouts.removeSetPosition(id, exercise(id), 1, isRecorded = true))

        reopen()
        assertEquals(second, exercise(id).sets.single().result)
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(3, third)))
        assertEquals(listOf(2 to second, 3 to third), exercise(id).sets.map { it.position to it.result })
    }

    @Test
    fun cancellingDiscardsWorkoutAndAllowsStartingSameTrainingDay() = runBlocking {
        val id = requireNotNull(workouts.startWorkout(dayId))
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(1, SetResult.WeightAndReps(60.0, 6))))

        reopen()
        assertEquals(InProgressWorkout(id, "День А", 1, 1L, "Силовая", dayId), workouts.inProgressWorkout.first())
        assertTrue(workouts.cancelWorkout(id))

        reopen()
        assertNull(workouts.inProgressWorkout.first())
        assertNull(workouts.observeWorkout(id).first())
        assertEquals(emptyList<WorkoutSummary>(), workouts.history.first())
        val nextId = requireNotNull(workouts.startWorkout(dayId))
        assertNotEquals(id, nextId)
        assertEquals(InProgressWorkout(nextId, "День А", 0, 1L, "Силовая", dayId), workouts.inProgressWorkout.first())
        assertEquals(emptyList<LoggedSet>(), exercise(nextId).sets)
    }

    @Test
    fun replaceAllowedAfterDeletingOnlyLoggedSetAndEnforcesTypeCompatibility() = runBlocking {
        val programs = RoomProgramsRepository(database)
        val rangeGoal = ExerciseGoal.Repetitions(8, 12)
        val durationGoal = ExerciseGoal.Duration(60)
        val distanceGoal = ExerciseGoal.Distance(1000.0)
        programs.saveProgram(
            TrainingProgram(
                0,
                "Микс",
                listOf(
                    TrainingDay(
                        0,
                        "День Б",
                        listOf(
                            TrainingExercise(0, "Жим штанги лёжа", 3, rangeGoal, "barbell-bench-press", ExerciseType.WEIGHT_AND_REPS),
                            TrainingExercise(0, "Планка", 2, durationGoal, "plank", ExerciseType.DURATION),
                            TrainingExercise(0, "Бег", 1, distanceGoal, "run", ExerciseType.DISTANCE),
                        ),
                    ),
                ),
            ),
        )
        val mixDayId = programs.allPrograms.first().last().days.single().id
        val id = requireNotNull(workouts.startWorkout(mixDayId))
        val initial = requireNotNull(workouts.observeWorkout(id).first()).exercises
        assertEquals(rangeGoal, initial[0].goal)

        val pushup = CatalogExercise("push-up", "Отжимания", ExerciseType.REPS)
        val dumbbellBench = CatalogExercise("dumbbell-bench-press", "Жим гантелей лёжа", ExerciseType.WEIGHT_AND_REPS)
        val sidePlank = CatalogExercise("side-plank", "Боковая планка", ExerciseType.DURATION)
        val rowing = CatalogExercise("rowing", "Гребля", ExerciseType.DISTANCE)

        // Log set #1 -> replacement must be rejected while >= 1 logged set exists.
        assertTrue(workouts.logSet(id, initial[0], LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
        assertFalse(workouts.replaceExercise(id, initial[0].id, pushup))

        // Delete set #1 -> 0 current logged sets -> compatible replacements succeed & preserve goals.
        val withSet = requireNotNull(workouts.observeWorkout(id).first()).exercises[0]
        requireNotNull(workouts.removeSetPosition(id, withSet, position = 1, isRecorded = true))

        // Incompatible types are rejected.
        assertFalse(workouts.replaceExercise(id, initial[0].id, sidePlank))
        assertFalse(workouts.replaceExercise(id, initial[0].id, rowing))
        assertFalse(workouts.replaceExercise(id, initial[1].id, pushup))
        assertFalse(workouts.replaceExercise(id, initial[2].id, sidePlank))

        // Compatible types succeed: WEIGHT_AND_REPS -> REPS -> WEIGHT_AND_REPS, DURATION -> DURATION, DISTANCE -> DISTANCE.
        assertTrue(workouts.replaceExercise(id, initial[0].id, pushup))
        reopen()
        val afterPushup = requireNotNull(workouts.observeWorkout(id).first()).exercises[0]
        assertEquals(pushup.id, afterPushup.catalogExerciseId)
        assertEquals(ExerciseType.REPS, afterPushup.type)
        assertEquals(rangeGoal, afterPushup.goal)
        assertEquals(emptySet<Int>(), afterPushup.removedPositions)

        assertTrue(workouts.replaceExercise(id, initial[0].id, dumbbellBench))
        assertTrue(workouts.replaceExercise(id, initial[1].id, sidePlank))
        assertTrue(workouts.replaceExercise(id, initial[2].id, rowing))

        reopen()
        val updated = requireNotNull(workouts.observeWorkout(id).first()).exercises
        assertEquals(dumbbellBench.id, updated[0].catalogExerciseId)
        assertEquals(ExerciseType.WEIGHT_AND_REPS, updated[0].type)
        assertEquals(rangeGoal, updated[0].goal)
        assertEquals(sidePlank.id, updated[1].catalogExerciseId)
        assertEquals(durationGoal, updated[1].goal)
        assertEquals(rowing.id, updated[2].catalogExerciseId)
        assertEquals(distanceGoal, updated[2].goal)
    }

    @Test
    fun doubleReplaceKeepsOriginalAndRevertRestores() = runBlocking {
        val programs = RoomProgramsRepository(database)
        val rangeGoal = ExerciseGoal.Repetitions(6, 10)
        programs.saveProgram(
            TrainingProgram(
                0,
                "Силовая",
                listOf(
                    TrainingDay(
                        0,
                        "День В",
                        listOf(
                            TrainingExercise(0, "Жим штанги лёжа", 4, rangeGoal, "barbell-bench-press", ExerciseType.WEIGHT_AND_REPS),
                        ),
                    ),
                ),
            ),
        )
        val customDayId = programs.allPrograms.first().last().days.single().id
        val id = requireNotNull(workouts.startWorkout(customDayId))
        val original = exercise(id)
        assertNull(original.originalExercise)
        assertFalse(workouts.revertWorkoutExercise(id, original.id))

        val pushup = CatalogExercise("push-up", "Отжимания", ExerciseType.REPS)
        val dumbbellBench = CatalogExercise("dumbbell-bench-press", "Жим гантелей лёжа", ExerciseType.WEIGHT_AND_REPS)

        assertTrue(workouts.replaceExercise(id, original.id, pushup))
        assertTrue(workouts.replaceExercise(id, original.id, dumbbellBench))

        reopen()
        val twiceReplaced = exercise(id)
        assertEquals(dumbbellBench.id, twiceReplaced.catalogExerciseId)
        assertEquals(dumbbellBench.name, twiceReplaced.name)
        assertEquals(
            OriginalWorkoutExercise(
                catalogExerciseId = "barbell-bench-press",
                name = "Жим штанги лёжа",
                type = ExerciseType.WEIGHT_AND_REPS,
                recommendedSets = 4,
                goal = rangeGoal,
                snapshot = original.snapshot,
            ),
            twiceReplaced.originalExercise,
        )

        // With >= 1 logged set, revert must be rejected.
        assertTrue(workouts.logSet(id, twiceReplaced, LoggedSet(1, SetResult.WeightAndReps(25.0, 8))))
        assertFalse(workouts.revertWorkoutExercise(id, twiceReplaced.id))

        // Delete the logged set and also mark an empty position removed, then revert.
        val withSet = exercise(id)
        requireNotNull(workouts.removeSetPosition(id, withSet, position = 1, isRecorded = true))
        assertTrue(workouts.revertWorkoutExercise(id, twiceReplaced.id))

        reopen()
        val reverted = exercise(id)
        assertEquals("barbell-bench-press", reverted.catalogExerciseId)
        assertEquals("Жим штанги лёжа", reverted.name)
        assertEquals(ExerciseType.WEIGHT_AND_REPS, reverted.type)
        assertEquals(4, reverted.recommendedSets)
        assertEquals(rangeGoal, reverted.goal)
        assertNull(reverted.originalExercise)
        assertEquals(emptySet<Int>(), reverted.removedPositions)
    }

    @Test
    fun lighteningModeAndMarkedFlagSurviveReopening() = runBlocking {
        val id = requireNotNull(
            workouts.startWorkout(dayId, activeLighteningMode = SessionLighteningMode.FEWER_SETS),
        )

        reopen()
        val afterStart = requireNotNull(workouts.observeWorkout(id).first())
        assertEquals(SessionLighteningMode.FEWER_SETS, afterStart.summary.activeLighteningMode)
        assertFalse(afterStart.summary.isLightened)
        assertEquals(SessionLighteningMode.FEWER_SETS, workouts.inProgressWorkout.first()?.activeLighteningMode)
        assertFalse(requireNotNull(workouts.inProgressWorkout.first()).isLightened)

        assertTrue(workouts.setSessionLighteningMode(id, SessionLighteningMode.EASIER_SETS))
        reopen()
        assertEquals(SessionLighteningMode.EASIER_SETS, workouts.inProgressWorkout.first()?.activeLighteningMode)
        assertFalse(requireNotNull(workouts.inProgressWorkout.first()).isLightened)

        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(1, SetResult.WeightAndReps(55.0, 6))))
        assertTrue(workouts.setSessionLighteningMode(id, null))
        reopen()
        val afterReset = requireNotNull(workouts.observeWorkout(id).first())
        assertNull(afterReset.summary.activeLighteningMode)
        assertTrue(afterReset.summary.isLightened)
        assertNull(workouts.inProgressWorkout.first()?.activeLighteningMode)
        assertTrue(requireNotNull(workouts.inProgressWorkout.first()).isLightened)
    }

    @Test
    fun clearingInProgressSetPreservesPositionAcrossReopeningAndAllowsRelogging() = runBlocking {
        val id = requireNotNull(workouts.startWorkout(dayId))
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(2, SetResult.WeightAndReps(65.0, 8))))
        assertTrue(workouts.logSet(id, exercise(id), LoggedSet(3, SetResult.WeightAndReps(70.0, 6))))

        assertTrue(workouts.clearInProgressSet(id, exercise(id), position = 2))

        reopen()
        val afterClear = exercise(id)
        assertEquals(listOf(1, 3), afterClear.sets.map { it.position })
        assertEquals(emptySet<Int>(), afterClear.removedPositions)

        val replacement = LoggedSet(2, SetResult.WeightAndReps(62.5, 9))
        assertTrue(workouts.logSet(id, afterClear, replacement))

        reopen()
        val afterRelog = exercise(id)
        assertEquals(listOf(1, 2, 3), afterRelog.sets.map { it.position })
        assertEquals(SetResult.WeightAndReps(62.5, 9), afterRelog.sets.first { it.position == 2 }.result)
    }

    @Test
    fun namedVariantPersistsFromTrainingDayToActiveWorkoutAndCompletedHistory() = runBlocking {
        val programs = RoomProgramsRepository(database)
        val namedVariantId = "barbell-bench-press:close-grip"
        val displayName = "Жим штанги лёжа — Узким хватом"
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Варианты",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "Жимовой день",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0,
                                name = displayName,
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(8),
                                catalogExerciseId = "barbell-bench-press",
                                catalogVariantId = namedVariantId,
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val variantDayId = programs.allPrograms.first().last().days.single().id
        val sessionId = requireNotNull(workouts.startWorkout(variantDayId))

        reopen()
        val activeExercise = exercise(sessionId)
        assertEquals("barbell-bench-press", activeExercise.catalogExerciseId)
        assertEquals(namedVariantId, activeExercise.catalogVariantId)
        assertEquals(displayName, activeExercise.name)

        assertTrue(workouts.logSet(sessionId, activeExercise, LoggedSet(1, SetResult.WeightAndReps(70.0, 8))))
        assertTrue(workouts.finishWorkout(sessionId))

        reopen()
        val completed = requireNotNull(workouts.observeWorkout(sessionId).first())
        val completedExercise = completed.exercises.single()
        assertEquals("barbell-bench-press", completedExercise.catalogExerciseId)
        assertEquals(namedVariantId, completedExercise.catalogVariantId)
        assertEquals(displayName, completedExercise.name)
    }

    private suspend fun exercise(id: Long): WorkoutExercise =
        requireNotNull(workouts.observeWorkout(id).first()).exercises.single()

    private fun reopen() {
        if (::database.isInitialized) database.close()
        database = Room.databaseBuilder(context, FittyDatabase::class.java, name)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
        workouts = RoomWorkoutsRepository(database)
    }
}
