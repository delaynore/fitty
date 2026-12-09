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
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekVariant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HistoryDeletionPreservesTrainingWeekRoomTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var database: FittyDatabase
    private lateinit var programs: RoomProgramsRepository
    private lateinit var workouts: RoomWorkoutsRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        programs = RoomProgramsRepository(database)
        workouts = RoomWorkoutsRepository(database, nowMillis = { now += 1_000L; now })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun deletingCompletedWorkoutsFromCurrentAndPastPassesPreservesTrainingWeekState() = runBlocking {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Верх / Низ",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "Верх",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0,
                                name = "Жим штанги",
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(8, 12),
                                catalogExerciseId = "barbell-bench",
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                        ),
                    ),
                    TrainingDay(
                        id = 0,
                        name = "Низ",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0,
                                name = "Приседания",
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(8, 12),
                                catalogExerciseId = "barbell-squat",
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                        ),
                    ),
                ),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val program = requireNotNull(programs.homeProgram.first())
        val (day1, day2) = program.days

        // Pass 1 (HEAVY): complete both days so pass 1 closes and pass 2 (LIGHT) opens.
        val pass1Day1 = completeOneSet(day1.id, TrainingWeekVariant.HEAVY)
        val pass1Day2 = completeOneSet(day2.id, TrainingWeekVariant.HEAVY)

        // Pass 2 (LIGHT): complete day 1 and leave day 2 to do.
        val pass2Day1 = completeOneSet(day1.id, TrainingWeekVariant.LIGHT)

        val weekBeforeDeletion = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.LIGHT, weekBeforeDeletion.variant)
        assertEquals(
            mapOf(day1.id to TrainingWeekDayStatus.COMPLETED),
            weekBeforeDeletion.dayStatuses,
        )
        val persistedPassBeforeDeletion = requireNotNull(database.trainingWeeks().pass(program.id))
        val remainingHistoryEntry = workouts.history.first().single { it.id == pass1Day2 }

        // Delete a completed workout from the closed pass 1 and from the active pass 2.
        assertTrue(workouts.deleteCompletedWorkout(pass1Day1))
        assertTrue(workouts.deleteCompletedWorkout(pass2Day1))

        assertEquals(listOf(remainingHistoryEntry), workouts.history.first())

        val weekAfterDeletion = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(weekBeforeDeletion, weekAfterDeletion)
        assertEquals(persistedPassBeforeDeletion, database.trainingWeeks().pass(program.id))
    }

    private suspend fun completeOneSet(dayId: Long, variant: TrainingWeekVariant): Long {
        val id = requireNotNull(workouts.startWorkout(dayId, weekVariant = variant))
        val exercise = requireNotNull(workouts.observeWorkout(id).first()).exercises.single()
        assertTrue(workouts.logSet(id, exercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(id))
        return id
    }
}
