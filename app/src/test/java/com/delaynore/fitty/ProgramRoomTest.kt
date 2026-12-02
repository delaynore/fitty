package com.delaynore.fitty

import android.content.Context
import androidx.lifecycle.viewModelScope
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
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.ui.programs.ProgramEditorViewModel
import com.delaynore.fitty.ui.programs.ProgramEditorEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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
@OptIn(ExperimentalCoroutinesApi::class)
class ProgramRoomTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "program-room-test.db"
    private lateinit var database: FittyDatabase
    private lateinit var programs: RoomProgramsRepository
    private lateinit var workouts: RoomWorkoutsRepository
    private lateinit var editor: ProgramEditorViewModel

    @Before
    fun openDatabase() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        reopen()
    }

    @After
    fun deleteDatabase() {
        editor.viewModelScope.cancel()
        Dispatchers.resetMain()
        database.close()
        context.deleteDatabase(name)
    }

    @Test
    fun savesTheEditedGoalAndOrderAndUsesThemInTheWorkout() = withRoom {
        val day = TrainingDay(0, "Upper body", listOf(
            TrainingExercise(0, "Bench press", null, null),
            TrainingExercise(0, "Pulldown", 3, ExerciseGoal.Repetitions(8)),
        ))
        programs.saveProgram(TrainingProgram(0, "Warmup", listOf(day.copy(name = "Warmup"))))
        val warmup = TrainingDay(0, "Warmup", listOf(TrainingExercise(0, "Walk", null, null)))
        programs.saveProgram(TrainingProgram(0, "Strength", listOf(warmup, day)))
        assertEquals("Warmup", programs.homeProgram.first()?.name)
        val strengthId = programs.allPrograms.first().single { it.name == "Strength" }.id
        programs.selectProgram(strengthId)
        val saved = requireNotNull(programs.homeProgram.first())
        assertEquals(strengthId, saved.id)
        val selectedDay = saved.days.single { it.name == "Upper body" }
        val dayId = selectedDay.id
        val pulldownId = selectedDay.exercises.last().id

        editor.openEditor(saved)
        editor.openDay(dayId)
        editor.changeExercise(pulldownId) { it.copy(target = "10") }
        editor.moveExercise(pulldownId, 0)
        save(editor)

        reopen()
        val reloaded = requireNotNull(programs.observeProgram(saved.id).first())
        editor.openEditor(reloaded)
        editor.openDay(dayId)
        val reopenedDay = requireNotNull(editor.uiState.first { it.editingDay != null }.editingDay)
        assertEquals(listOf("Pulldown", "Bench press"), reopenedDay.exercises.map { it.name })
        assertEquals("3", reopenedDay.exercises.first().sets)
        assertEquals(ExerciseGoal.Repetitions(10), reopenedDay.exercises.first().goal)

        val workoutId = requireNotNull(workouts.startWorkout(dayId))
        val workout = requireNotNull(workouts.observeWorkout(workoutId).first())
        assertEquals("Upper body", workout.summary.dayName)
        assertEquals(listOf("Pulldown", "Bench press"), workout.exercises.map { it.name })
        assertEquals(3, workout.exercises.first().recommendedSets)
        assertEquals(ExerciseGoal.Repetitions(10), workout.exercises.first().goal)
    }

    @Test
    fun linkingALegacyExerciseToACatalogCardOnlyChangesFutureSessions() = withRoom {
        val legacy = TrainingExercise(0, "Press", 3, ExerciseGoal.Repetitions(8))
        val fly = TrainingExercise(0, "Fly", null, null)
        val card = CatalogExercise("dumbbell-bench-press", "Dumbbell bench press", ExerciseType.WEIGHT_AND_REPS)
        programs.saveProgram(TrainingProgram(0, "Strength", listOf(TrainingDay(0, "Chest", listOf(legacy, fly)))))
        val program = requireNotNull(programs.homeProgram.first())
        val day = program.days.single()
        val recordedId = requireNotNull(workouts.startWorkout(day.id))
        val recordedExercises = requireNotNull(workouts.observeWorkout(recordedId).first()).exercises
        val press = recordedExercises.first()
        val recordedFly = recordedExercises.last()
        val loggedResult = SetResult.WeightAndReps(60.0, 6)
        assertTrue(workouts.logSet(recordedId, press, LoggedSet(1, loggedResult)))
        assertTrue(workouts.logSet(recordedId, press, LoggedSet(2, loggedResult)))
        assertTrue(workouts.logSet(recordedId, recordedFly, LoggedSet(1, loggedResult)))
        assertTrue(workouts.finishWorkout(recordedId))
        val inProgressId = requireNotNull(workouts.startWorkout(day.id))
        val inProgress = requireNotNull(workouts.observeWorkout(inProgressId).first())

        val exerciseId = day.exercises.first().id
        editor.openEditor(program)
        editor.openDay(day.id)
        editor.selectExercise(card, exerciseId)
        assertEquals(
            ExerciseGoal.Repetitions(8),
            editor.uiState.first { it.editingDay?.exercises?.first()?.catalogExerciseId == card.id }.editingDay?.exercises?.first()?.goal,
        )
        editor.changeExercise(exerciseId) { it.copy(sets = "4", target = "5") }
        editor.deleteExercise(day.exercises.last().id)
        save(editor)

        reopen()
        assertEquals(inProgress, workouts.observeWorkout(inProgressId).first())
        assertTrue(workouts.cancelWorkout(inProgressId))
        val newId = requireNotNull(workouts.startWorkout(day.id))
        assertNotEquals(recordedId, newId)
        val newExercise = requireNotNull(workouts.observeWorkout(newId).first()).exercises.single()
        assertEquals(card.id, newExercise.catalogExerciseId)
        assertEquals(card.name, newExercise.name)
        assertEquals(4, newExercise.recommendedSets)
        assertEquals(ExerciseGoal.Repetitions(5), newExercise.goal)

        val historyId = workouts.history.first().single().id
        assertEquals(recordedId, historyId)
        val history = requireNotNull(workouts.observeWorkout(historyId).first())
        assertEquals(listOf("Press", "Fly"), history.exercises.map { it.name })
        assertEquals(listOf(loggedResult, loggedResult), history.exercises.first().sets.map { it.result })
        assertEquals(ExerciseGoal.Repetitions(8), history.exercises.first().goal)
    }

    @Test
    fun reorderedAndRenamedDaysKeepTheirIdsAndRestoreOrderAfterReopen() = withRoom {
        val dayA = TrainingDay(0, "Push", listOf(TrainingExercise(0, "Bench", 3, ExerciseGoal.Repetitions(8))))
        val dayB = TrainingDay(0, "Pull", listOf(TrainingExercise(0, "Row", 3, ExerciseGoal.Repetitions(10))))
        val dayC = TrainingDay(0, "Legs", listOf(TrainingExercise(0, "Squat", 4, ExerciseGoal.Repetitions(6))))
        programs.saveProgram(TrainingProgram(0, "PPL", listOf(dayA, dayB, dayC)))
        val saved = requireNotNull(programs.homeProgram.first())
        val originalIds = saved.days.associate { it.name to it.id }

        val reordered = listOf(
            saved.days[2].copy(name = "Lower body"),
            saved.days[0],
            saved.days[1],
        )
        programs.saveProgram(saved.copy(days = reordered))

        reopen()
        val reloaded = requireNotNull(programs.observeProgram(saved.id).first())
        assertEquals(listOf("Lower body", "Push", "Pull"), reloaded.days.map { it.name })
        assertEquals(
            listOf(originalIds["Legs"], originalIds["Push"], originalIds["Pull"]),
            reloaded.days.map { it.id },
        )
        val selection = programs.allPrograms.first().single()
        assertEquals(listOf("Lower body", "Push", "Pull"), selection.days.map { it.name })
    }

    @Test
    fun savesAlternatingWeeksLightRuleRepRangeProgressionAndManualLightGoal() = withRoom {
        val exercise = TrainingExercise(
            id = 0,
            name = "Bench press",
            recommendedSets = 4,
            goal = ExerciseGoal.Repetitions(8, 12),
            type = ExerciseType.WEIGHT_AND_REPS,
            progressionEnabled = false,
            lightManualOverride = true,
            lightRecommendedSets = 3,
            lightGoal = ExerciseGoal.Repetitions(6, 10),
        )
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Heavy / Light",
                days = listOf(TrainingDay(0, "Upper", listOf(exercise))),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.FEWER_SETS,
            ),
        )

        reopen()
        val reloaded = requireNotNull(programs.homeProgram.first())
        assertTrue(reloaded.alternatingWeeks)
        assertEquals(LightWeekRule.FEWER_SETS, reloaded.lightWeekRule)
        val savedExercise = reloaded.days.single().exercises.single()
        assertEquals(4, savedExercise.recommendedSets)
        assertEquals(ExerciseGoal.Repetitions(8, 12), savedExercise.goal)
        assertFalse(savedExercise.progressionEnabled)
        assertTrue(savedExercise.lightManualOverride)
        assertEquals(3, savedExercise.lightRecommendedSets)
        assertEquals(ExerciseGoal.Repetitions(6, 10), savedExercise.lightGoal)

        val selection = programs.allPrograms.first().single()
        assertTrue(selection.alternatingWeeks)
        assertEquals(LightWeekRule.FEWER_SETS, selection.lightWeekRule)
        assertEquals(ExerciseGoal.Repetitions(8, 12), selection.days.single().exercises.single().goal)
    }

    @Test
    fun deletingActiveProgramPromotesNextAndPreservesWorkoutHistoryAndActiveSession() = withRoom {
        val day1 = TrainingDay(0, "Day 1", listOf(TrainingExercise(0, "Bench", 3, ExerciseGoal.Repetitions(8))))
        val day2 = TrainingDay(0, "Day 2", listOf(TrainingExercise(0, "Squat", 3, ExerciseGoal.Repetitions(5))))
        programs.saveProgram(TrainingProgram(0, "First", listOf(day1)))
        assertEquals("First", programs.homeProgram.first()?.name)
        programs.saveProgram(TrainingProgram(0, "Second", listOf(day2)))
        assertEquals("First", programs.homeProgram.first()?.name)

        val first = requireNotNull(programs.homeProgram.first())
        val firstDay = first.days.single()
        val completedId = requireNotNull(workouts.startWorkout(firstDay.id))
        val exercise = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertTrue(workouts.logSet(completedId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 8))))
        assertTrue(workouts.finishWorkout(completedId))
        val activeId = requireNotNull(workouts.startWorkout(firstDay.id))

        programs.deleteProgram(first.id)

        reopen()
        assertEquals(listOf("Second"), programs.allPrograms.first().map { it.name })
        assertEquals("Second", programs.homeProgram.first()?.name)
        assertEquals(listOf(completedId), workouts.history.first().map { it.id })
        assertEquals(activeId, workouts.inProgressWorkout.first()?.id)

        val secondId = requireNotNull(programs.homeProgram.first()).id
        programs.deleteProgram(secondId)
        assertNull(programs.homeProgram.first())
        assertTrue(programs.allPrograms.first().isEmpty())
    }

    @Test
    fun workoutSessionLinksToProgramByIdEvenAfterProgramRename() = withRoom {
        val day = TrainingDay(0, "Full body", listOf(TrainingExercise(0, "Squat", 3, ExerciseGoal.Repetitions(8))))
        programs.saveProgram(TrainingProgram(0, "Old Name", listOf(day)))
        val saved = requireNotNull(programs.homeProgram.first())
        val dayId = saved.days.single().id

        val completedId = requireNotNull(workouts.startWorkout(dayId))
        val exercise = requireNotNull(workouts.observeWorkout(completedId).first()).exercises.single()
        assertTrue(workouts.logSet(completedId, exercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(completedId))
        val activeId = requireNotNull(workouts.startWorkout(dayId))

        programs.saveProgram(saved.copy(name = "New Name"))

        reopen()
        val inProgress = requireNotNull(workouts.inProgressWorkout.first())
        assertEquals(activeId, inProgress.id)
        assertEquals(saved.id, inProgress.programId)
        assertEquals("Old Name", inProgress.programName)
        assertTrue(inProgress.matchesProgram(saved.id, "New Name"))
        assertFalse(inProgress.matchesProgram(saved.id + 1, "Old Name"))

        val summary = workouts.history.first().single()
        assertEquals(saved.id, summary.programId)
        assertTrue(summary.matchesProgram(saved.id, "New Name"))
        assertFalse(summary.matchesProgram(saved.id + 1, "Old Name"))
    }

    private fun withRoom(verify: suspend () -> Unit) = runBlocking {
        withTimeout(5_000) { verify() }
    }

    private fun reopen() {
        if (::editor.isInitialized) editor.viewModelScope.cancel()
        if (::database.isInitialized) database.close()
        database = Room.databaseBuilder(context, FittyDatabase::class.java, name)
            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
            .build()
        programs = RoomProgramsRepository(database)
        workouts = RoomWorkoutsRepository(database)
        editor = ProgramEditorViewModel(programs, { 0L }, workouts)
    }

    private suspend fun save(editor: ProgramEditorViewModel) {
        editor.saveProgram()
        withTimeout(5_000) { editor.uiState.first { it.pendingEvent == ProgramEditorEvent.Saved } }
    }
}
