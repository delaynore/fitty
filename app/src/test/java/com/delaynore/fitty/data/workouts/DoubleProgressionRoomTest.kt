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
import com.delaynore.fitty.domain.ProgressionDirection
import com.delaynore.fitty.domain.SessionLighteningMode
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
class DoubleProgressionRoomTest {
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
    fun recentComparableNormalWorkoutsSkipsLightenedAndOtherVariantSessionsAndDrivesProgressionPrompts() = runBlocking {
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
                            TrainingExercise(
                                id = 0,
                                name = "Тяга штанги",
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(8, 12),
                                catalogExerciseId = "barbell-row",
                                type = ExerciseType.WEIGHT_AND_REPS,
                            ),
                        ),
                    ),
                ),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val day = programs.allPrograms.first().single().toProgram().days.single()

        // 1. Normal HEAVY session #1: bench hits 3x10, row below range (3x6)
        val heavy1 = requireNotNull(workouts.startWorkout(day.id, TrainingWeekVariant.HEAVY))
        val h1Ex = workouts.observeWorkout(heavy1).first()!!.exercises
        logWeightRepsSets(heavy1, h1Ex[0], 60.0, listOf(10, 10, 10))
        logWeightRepsSets(heavy1, h1Ex[1], 70.0, listOf(6, 6, 6))
        assertTrue(workouts.finishWorkout(heavy1))

        // 2. Normal LIGHT session (pass auto-rolls to LIGHT): must be ignored by HEAVY queries
        val light1 = requireNotNull(workouts.startWorkout(day.id))
        val l1Ex = workouts.observeWorkout(light1).first()!!.exercises
        logWeightRepsSets(light1, l1Ex[0], 50.0, listOf(10, 10, 10))
        logWeightRepsSets(light1, l1Ex[1], 55.0, listOf(10, 10, 10))
        assertTrue(workouts.finishWorkout(light1))

        // 3. Normal HEAVY session #2: bench closes upper bound (3x12), row still below range without rep growth (3x6)
        val heavy2 = requireNotNull(workouts.startWorkout(day.id))
        val h2Ex = workouts.observeWorkout(heavy2).first()!!.exercises
        logWeightRepsSets(heavy2, h2Ex[0], 60.0, listOf(12, 12, 12))
        logWeightRepsSets(heavy2, h2Ex[1], 70.0, listOf(6, 6, 6))
        assertTrue(workouts.finishWorkout(heavy2))

        // 4. Normal LIGHT session #2 -> pass rolls to HEAVY
        val light2 = requireNotNull(workouts.startWorkout(day.id))
        val l2Ex = workouts.observeWorkout(light2).first()!!.exercises
        logWeightRepsSets(light2, l2Ex[0], 50.0, listOf(10, 10, 10))
        assertTrue(workouts.finishWorkout(light2))

        // 5. Lightened HEAVY session (isLightened = true): must be skipped by comparable normal queries!
        val lightenedHeavy = requireNotNull(
            workouts.startWorkout(day.id, activeLighteningMode = SessionLighteningMode.EASIER_SETS),
        )
        val lhEx = workouts.observeWorkout(lightenedHeavy).first()!!.exercises
        logWeightRepsSets(lightenedHeavy, lhEx[0], 55.0, listOf(8, 8, 8))
        logWeightRepsSets(lightenedHeavy, lhEx[1], 60.0, listOf(10, 10, 10))
        assertTrue(workouts.finishWorkout(lightenedHeavy))

        // 6. Normal LIGHT session #3 -> pass rolls back to HEAVY
        val light3 = requireNotNull(workouts.startWorkout(day.id))
        val l3Ex = workouts.observeWorkout(light3).first()!!.exercises
        logWeightRepsSets(light3, l3Ex[0], 50.0, listOf(10, 10, 10))
        assertTrue(workouts.finishWorkout(light3))

        // 7. Current normal HEAVY session: comparable normal sessions are strictly [heavy2, heavy1]
        val currentHeavy = requireNotNull(workouts.startWorkout(day.id))
        val comparable = workouts.recentComparableNormalWorkouts(currentHeavy, limit = 2)
        assertEquals(listOf(heavy2, heavy1), comparable.map { it.summary.id })

        val currentEx = workouts.observeWorkout(currentHeavy).first()!!.exercises
        val prompts = workouts.progressionPrompts(currentHeavy)
        assertEquals(ProgressionDirection.INCREASE, prompts[currentEx[0].id]?.direction)
        assertEquals(ProgressionDirection.DECREASE, prompts[currentEx[1].id]?.direction)

        // Replacing bench hides its prompt; reverting before logging restores it.
        assertTrue(
            workouts.replaceExercise(
                currentHeavy,
                currentEx[0].id,
                CatalogExercise("dumbbell-bench", "Жим гантелей", ExerciseType.WEIGHT_AND_REPS),
            ),
        )
        assertEquals(setOf(currentEx[1].id), workouts.progressionPrompts(currentHeavy).keys)

        assertTrue(workouts.revertWorkoutExercise(currentHeavy, currentEx[0].id))
        assertEquals(ProgressionDirection.INCREASE, workouts.progressionPrompts(currentHeavy)[currentEx[0].id]?.direction)

        // Finished session queries must respect upper time bound (never compare against newer sessions)
        assertEquals(emptyList<Long>(), workouts.recentComparableNormalWorkouts(heavy1, limit = 2).map { it.summary.id })
        assertEquals(listOf(heavy1), workouts.recentComparableNormalWorkouts(heavy2, limit = 2).map { it.summary.id })
    }

    private suspend fun logWeightRepsSets(
        sessionId: Long,
        exercise: WorkoutExercise,
        weightKg: Double,
        reps: List<Int>,
    ) {
        reps.forEachIndexed { idx, rep ->
            assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(idx + 1, SetResult.WeightAndReps(weightKg, rep))))
        }
    }
}
