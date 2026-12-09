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
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LightenedSessionRoomTest {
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
    fun turningOffLighteningBeforeLoggingAnySetKeepsSessionNormal() = runBlocking {
        val dayId = saveSimpleProgram().days.single().id

        val sessionId = requireNotNull(
            workouts.startWorkout(dayId, activeLighteningMode = SessionLighteningMode.FEWER_SETS),
        )
        val started = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertEquals(SessionLighteningMode.FEWER_SETS, started.summary.activeLighteningMode)
        assertFalse(started.summary.isLightened)
        val inProgressStarted = requireNotNull(workouts.inProgressWorkout.first())
        assertEquals(SessionLighteningMode.FEWER_SETS, inProgressStarted.activeLighteningMode)
        assertFalse(inProgressStarted.isLightened)

        // Switch mode, then return to normal plan before logging any set.
        assertTrue(workouts.setSessionLighteningMode(sessionId, SessionLighteningMode.EASIER_SETS))
        assertEquals(
            SessionLighteningMode.EASIER_SETS,
            requireNotNull(workouts.inProgressWorkout.first()).activeLighteningMode,
        )
        assertTrue(workouts.setSessionLighteningMode(sessionId, null))

        // Invalid set attempt while lightened does not taint session either; now log normally.
        val exercise = started.exercises.single()
        assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))

        val afterLog = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertNull(afterLog.summary.activeLighteningMode)
        assertFalse(afterLog.summary.isLightened)
        assertFalse(requireNotNull(workouts.inProgressWorkout.first()).isLightened)

        assertTrue(workouts.finishWorkout(sessionId))
        val historyEntry = workouts.history.first().single()
        assertFalse(historyEntry.isLightened)
        assertFalse(workouts.setSessionLighteningMode(sessionId, SessionLighteningMode.FEWER_SETS))
    }

    @Test
    fun loggingOneSetWhileLightenedPermanentlyMarksSessionEvenAfterReturningToNormalPlan() = runBlocking {
        val dayId = saveSimpleProgram().days.single().id

        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val exercise = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
        assertNull(requireNotNull(workouts.inProgressWorkout.first()).activeLighteningMode)
        assertFalse(requireNotNull(workouts.inProgressWorkout.first()).isLightened)

        // Turn on lightening mid-workout -> still not marked until a valid set is logged.
        assertTrue(workouts.setSessionLighteningMode(sessionId, SessionLighteningMode.EASIER_SETS))
        assertFalse(requireNotNull(workouts.observeWorkout(sessionId).first()).summary.isLightened)

        // Invalid set fails and leaves isLightened = false.
        assertFalse(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(-5.0, 8))))
        assertFalse(requireNotNull(workouts.observeWorkout(sessionId).first()).summary.isLightened)

        // First valid logged set while lightened atomically marks session isLightened = true.
        assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(75.0, 6))))
        assertTrue(requireNotNull(workouts.observeWorkout(sessionId).first()).summary.isLightened)
        assertTrue(requireNotNull(workouts.inProgressWorkout.first()).isLightened)

        // Turning lightening off later keeps isLightened = true permanently.
        assertTrue(workouts.setSessionLighteningMode(sessionId, null))
        assertTrue(workouts.logSet(sessionId, exercise, LoggedSet(2, SetResult.WeightAndReps(80.0, 8))))
        val beforeFinish = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertNull(beforeFinish.summary.activeLighteningMode)
        assertTrue(beforeFinish.summary.isLightened)

        assertTrue(workouts.finishWorkout(sessionId))
        val historyEntry = workouts.history.first().single()
        assertEquals(sessionId, historyEntry.id)
        assertTrue(historyEntry.isLightened)
    }

    @Test
    fun finishingLightenedSessionCreditsTrainingDayWithoutSwitchingWeekVariant() = runBlocking {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Сплит",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "День А",
                        exercises = listOf(
                            TrainingExercise(0, "Жим штанги", 3, ExerciseGoal.Repetitions(8, 12), "barbell-bench"),
                        ),
                    ),
                    TrainingDay(
                        id = 0,
                        name = "День Б",
                        exercises = listOf(
                            TrainingExercise(0, "Присед", 3, ExerciseGoal.Repetitions(8, 12), "barbell-squat"),
                        ),
                    ),
                ),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val program = programs.allPrograms.first().single().toProgram()
        val (dayA, dayB) = program.days

        val lightenedHeavyId = requireNotNull(
            workouts.startWorkout(
                dayId = dayA.id,
                weekVariant = TrainingWeekVariant.HEAVY,
                activeLighteningMode = SessionLighteningMode.FEWER_SETS,
            ),
        )
        val exercise = requireNotNull(workouts.observeWorkout(lightenedHeavyId).first()).exercises.single()
        assertTrue(workouts.logSet(lightenedHeavyId, exercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(lightenedHeavyId))

        val completed = workouts.history.first().single()
        assertEquals(WeekVariant.HEAVY, completed.weekVariant)
        assertTrue(completed.isLightened)

        val pass = programs.observeTrainingWeekPass(program.id).first()
        assertEquals(TrainingWeekVariant.HEAVY, pass.variant)
        assertEquals(TrainingWeekDayStatus.COMPLETED, pass.statusOf(dayA.id))
        assertEquals(TrainingWeekDayStatus.TODO, pass.statusOf(dayB.id))
    }

    @Test
    fun sqlIsolationExcludesLightenedSessionsFromSuggestionsAndCalibrationHistoryWhileKeepingHistoryVisible() = runBlocking {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Верх / Низ",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "День А",
                        exercises = listOf(
                            TrainingExercise(0, "Жим штанги", 3, ExerciseGoal.Repetitions(8, 12), "barbell-bench"),
                            TrainingExercise(0, "Тяга в наклоне", 3, ExerciseGoal.Repetitions(8, 12), "barbell-row"),
                        ),
                    ),
                ),
                alternatingWeeks = true,
                lightWeekRule = LightWeekRule.EASIER_SETS,
            ),
        )
        val dayId = programs.allPrograms.first().single().toProgram().days.single().id

        // 1. Complete a NORMAL HEAVY session logging only bench (80x8).
        val normalHeavyId = requireNotNull(workouts.startWorkout(dayId, TrainingWeekVariant.HEAVY))
        val normalExercises = requireNotNull(workouts.observeWorkout(normalHeavyId).first()).exercises
        assertTrue(workouts.logSet(normalHeavyId, normalExercises[0], LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(normalHeavyId))

        // Pass rolled over to LIGHT (single day). Complete a LIGHTENED LIGHT session logging both bench & row.
        val lightenedLightId = requireNotNull(
            workouts.startWorkout(
                dayId = dayId,
                weekVariant = TrainingWeekVariant.LIGHT,
                activeLighteningMode = SessionLighteningMode.EASIER_SETS,
            ),
        )
        val lightenedExercises = requireNotNull(workouts.observeWorkout(lightenedLightId).first()).exercises
        assertTrue(workouts.logSet(lightenedLightId, lightenedExercises[0], LoggedSet(1, SetResult.WeightAndReps(60.0, 6))))
        assertTrue(workouts.logSet(lightenedLightId, lightenedExercises[1], LoggedSet(1, SetResult.WeightAndReps(50.0, 6))))
        assertTrue(workouts.finishWorkout(lightenedLightId))

        // Pass rolled over back to HEAVY. Complete a LIGHTENED HEAVY session logging both bench (70x6) & row (55x6).
        val lightenedHeavyId = requireNotNull(
            workouts.startWorkout(
                dayId = dayId,
                weekVariant = TrainingWeekVariant.HEAVY,
                activeLighteningMode = SessionLighteningMode.FEWER_SETS,
            ),
        )
        val lightenedHeavyExercises = requireNotNull(workouts.observeWorkout(lightenedHeavyId).first()).exercises
        assertTrue(workouts.logSet(lightenedHeavyId, lightenedHeavyExercises[0], LoggedSet(1, SetResult.WeightAndReps(70.0, 6))))
        assertTrue(workouts.logSet(lightenedHeavyId, lightenedHeavyExercises[1], LoggedSet(1, SetResult.WeightAndReps(55.0, 6))))
        assertTrue(workouts.finishWorkout(lightenedHeavyId))

        // History still contains all 3 completed sessions (including both lightened sessions).
        val history = workouts.history.first()
        assertEquals(3, history.size)
        assertEquals(listOf(true, true, false), history.map { it.isLightened })

        // SQL completedNormalWorkouts strictly returns only the 1 normal session.
        assertEquals(listOf(normalHeavyId), database.workouts().completedNormalWorkouts().map { it.session.id })
        assertEquals(3, database.workouts().completedWorkouts().size)

        // Next session is first normal LIGHT run:
        // - firstSetSuggestions is empty (the only LIGHT session was lightened -> isolated!)
        // - exercisesWithNormalHistory includes bench (normal HEAVY history counts on first planned LIGHT week!)
        // - exercisesWithNormalHistory excludes row (row only ever had lightened completed sessions!)
        val nextLightId = requireNotNull(workouts.startWorkout(dayId))
        val nextLightSession = requireNotNull(workouts.observeWorkout(nextLightId).first())
        assertEquals(WeekVariant.LIGHT, nextLightSession.summary.weekVariant)
        assertTrue(workouts.firstSetSuggestions(nextLightId).isEmpty())
        assertEquals(
            setOf(nextLightSession.exercises[0].id),
            workouts.exercisesWithNormalHistory(nextLightId),
        )
        assertTrue(workouts.cancelWorkout(nextLightId))

        // Switch pass to HEAVY and check suggestions: bench falls back to normal HEAVY 80x8 (ignoring lightened 70x6); row has none.
        val programId = programs.allPrograms.first().single().id
        assertTrue(programs.selectWeekVariant(programId, TrainingWeekVariant.HEAVY))
        val nextHeavyId = requireNotNull(workouts.startWorkout(dayId))
        val nextHeavyExercises = requireNotNull(workouts.observeWorkout(nextHeavyId).first()).exercises
        assertEquals(
            mapOf(nextHeavyExercises[0].id to SetResult.WeightAndReps(80.0, 8)),
            workouts.firstSetSuggestions(nextHeavyId),
        )
        assertEquals(
            setOf(nextHeavyExercises[0].id),
            workouts.exercisesWithNormalHistory(nextHeavyId),
        )
    }

    private suspend fun saveSimpleProgram(): TrainingProgram {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "База",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "День А",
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
                ),
            ),
        )
        return programs.allPrograms.first().single().toProgram()
    }
}
