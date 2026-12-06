package com.delaynore.fitty.data.workouts

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.domain.LightWeekRule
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
class WorkoutSuggestionsRoomTest {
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
    fun roomFirstSetSuggestionsIsolateHeavyLightAndScopeTemporaryReplacementsToSameVariant() = runBlocking {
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
                        name = "Плечи и руки",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0,
                                name = "Жим гантелей",
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(8, 12),
                                catalogExerciseId = "dumbbell-bench",
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                        ),
                    ),
                ),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val saved = programs.allPrograms.first().single().toProgram()
        val (day1, day2) = saved.days

        // Pass 1 (HEAVY): complete Day 1 (bench 80x8) and Day 2 (dumbbell 32x8) -> pass rolls over to LIGHT.
        val heavyDay1 = requireNotNull(workouts.startWorkout(day1.id, TrainingWeekVariant.HEAVY))
        val heavyBench = requireNotNull(workouts.observeWorkout(heavyDay1).first()).exercises.single()
        assertTrue(workouts.firstSetSuggestions(heavyDay1).isEmpty())
        assertTrue(workouts.logSet(heavyDay1, heavyBench, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(heavyDay1))

        val heavyDay2 = requireNotNull(workouts.startWorkout(day2.id))
        val heavyDumbbell = requireNotNull(workouts.observeWorkout(heavyDay2).first()).exercises.single()
        assertTrue(workouts.logSet(heavyDay2, heavyDumbbell, LoggedSet(1, SetResult.WeightAndReps(32.0, 8))))
        assertTrue(workouts.finishWorkout(heavyDay2))

        // Pass 2 (LIGHT): first run of Day 1 LIGHT has NO suggestion (does not pull HEAVY 80x8); uses light target 6-10.
        val lightDay1 = requireNotNull(workouts.startWorkout(day1.id))
        val lightDay1Session = requireNotNull(workouts.observeWorkout(lightDay1).first())
        val lightBench = lightDay1Session.exercises.single()
        assertEquals(ExerciseGoal.Repetitions(6, 10), lightBench.goal)
        assertTrue(workouts.firstSetSuggestions(lightDay1).isEmpty())
        assertTrue(workouts.logSet(lightDay1, lightBench, LoggedSet(1, SetResult.WeightAndReps(62.5, 10))))
        assertTrue(workouts.finishWorkout(lightDay1))

        val lightDay2 = requireNotNull(workouts.startWorkout(day2.id))
        val lightDumbbell = requireNotNull(workouts.observeWorkout(lightDay2).first()).exercises.single()
        assertTrue(workouts.logSet(lightDay2, lightDumbbell, LoggedSet(1, SetResult.WeightAndReps(24.0, 10))))
        assertTrue(workouts.finishWorkout(lightDay2))

        // Pass 3 (HEAVY): Day 1 HEAVY pulls previous Day 1 HEAVY (80x8), NOT LIGHT (62.5x10).
        val heavyDay1Pass3 = requireNotNull(workouts.startWorkout(day1.id))
        val heavyBenchPass3 = requireNotNull(workouts.observeWorkout(heavyDay1Pass3).first()).exercises.single()
        assertEquals(
            mapOf(heavyBenchPass3.id to SetResult.WeightAndReps(80.0, 8)),
            workouts.firstSetSuggestions(heavyDay1Pass3),
        )

        // Temporarily replacing bench with dumbbell-bench in HEAVY pulls Day 2 HEAVY (32x8), ignoring Day 2 LIGHT (24x10).
        assertTrue(
            workouts.replaceExercise(
                heavyDay1Pass3,
                heavyBenchPass3.id,
                CatalogExercise("dumbbell-bench", "Жим гантелей", ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        assertEquals(
            mapOf(heavyBenchPass3.id to SetResult.WeightAndReps(32.0, 8)),
            workouts.firstSetSuggestions(heavyDay1Pass3),
        )

        // Reverting restores Day 1 HEAVY (80x8).
        assertTrue(workouts.revertWorkoutExercise(heavyDay1Pass3, heavyBenchPass3.id))
        assertEquals(
            mapOf(heavyBenchPass3.id to SetResult.WeightAndReps(80.0, 8)),
            workouts.firstSetSuggestions(heavyDay1Pass3),
        )
    }
}
