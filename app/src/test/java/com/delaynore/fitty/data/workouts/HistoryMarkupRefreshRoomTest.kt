package com.delaynore.fitty.data.workouts

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.RoomExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.ChestAccent
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PersonalPropertyOverride
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HistoryMarkupRefreshRoomTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "history-markup-refresh-test.db"
    private lateinit var database: FittyDatabase
    private lateinit var catalog: RoomExerciseCatalogRepository
    private lateinit var programs: RoomProgramsRepository
    private lateinit var workouts: RoomWorkoutsRepository
    private var currentTime = 1_700_000_000_000L

    @Before
    fun setUp() {
        database = Room.databaseBuilder(context, FittyDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        catalog = RoomExerciseCatalogRepository(database)
        programs = RoomProgramsRepository(database)
        workouts = RoomWorkoutsRepository(database, nowMillis = { currentTime })
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun catalogMarkupEditAloneDoesNotChangePastCompletedWorkoutSnapshots() = runBlocking {
        val builtIn = requireNotNull(catalog.findExercise("barbell-bench-press"))
        val originalEffective = builtIn.resolveBaseVariant()
        val dayId = saveSingleDayProgram(builtIn.id, builtIn.baseVariant.id, builtIn.name)

        val sessionId = completeWorkoutWithOneSet(dayId, weightKg = 80.0, reps = 8)

        // Edit markup in catalog without triggering history refresh
        catalog.saveBuiltInExerciseOverrides(
            exerciseId = builtIn.id,
            overrides = ExercisePersonalOverrides(
                muscles = PersonalPropertyOverride.Overridden(
                    MuscleMarkup(
                        primary = setOf(MuscleId.TRICEPS),
                        assisting = setOf(MuscleId.CHEST),
                        chestAccents = setOf(ChestAccent.UPPER),
                    ),
                ),
                additionalMovements = PersonalPropertyOverride.Overridden(
                    setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
                ),
            ),
        )

        val stored = requireNotNull(workouts.observeWorkout(sessionId).first())
        val snapshot = requireNotNull(stored.exercises.single().snapshot)
        assertEquals(originalEffective.muscles, snapshot.muscles)
        assertEquals(originalEffective.movementClassification.primary, snapshot.primaryMovement)
        assertEquals(originalEffective.movementClassification.additional, snapshot.additionalMovements)
    }

    @Test
    fun completedWorkoutsForVariantExcludesInProgressAndOtherVariants() = runBlocking {
        val builtIn = requireNotNull(catalog.findExercise("barbell-bench-press"))
        val dayId = saveSingleDayProgram(builtIn.id, builtIn.baseVariant.id, builtIn.name)

        val completed1 = completeWorkoutWithOneSet(dayId, weightKg = 80.0, reps = 8)
        currentTime += 86_400_000L
        val completed2 = completeWorkoutWithOneSet(dayId, weightKg = 82.5, reps = 8)
        currentTime += 86_400_000L
        // Start an in-progress workout (not finished)
        val inProgress = requireNotNull(workouts.startWorkout(dayId))
        assertNotNull(inProgress)

        val affected = workouts.completedWorkoutsForVariant(
            catalogExerciseId = builtIn.id,
            catalogVariantId = builtIn.baseVariant.id,
            includeLegacyBaseWithoutVariantId = true,
        )

        assertEquals(listOf(completed2, completed1), affected.map { it.id })
    }

    @Test
    fun refreshHistoryMarkupUpdatesOnlySelectedWorkoutsAndPreservesOtherSnapshotFields() = runBlocking {
        val builtIn = requireNotNull(catalog.findExercise("barbell-bench-press"))
        catalog.saveBuiltInExerciseOverrides(
            exerciseId = builtIn.id,
            overrides = ExercisePersonalOverrides(
                difficulty = PersonalPropertyOverride.Overridden(TechniqueDifficulty.ADVANCED),
                technique = PersonalPropertyOverride.Overridden("Пауза 1 сек"),
            ),
        )
        val dayId = saveSingleDayProgram(builtIn.id, builtIn.baseVariant.id, builtIn.name)

        val session1 = completeWorkoutWithOneSet(dayId, weightKg = 80.0, reps = 8)
        currentTime += 86_400_000L
        val session2 = completeWorkoutWithOneSet(dayId, weightKg = 85.0, reps = 6)

        val originalSnapshot1 = requireNotNull(workouts.observeWorkout(session1).first()?.exercises?.single()?.snapshot)
        val originalSnapshot2 = requireNotNull(workouts.observeWorkout(session2).first()?.exercises?.single()?.snapshot)

        val newMarkup = VariantMarkupUpdate(
            primaryMovement = MovementSelection.Specific(Movement.ELBOW_EXTENSION),
            additionalMovements = setOf(MovementSelection.Specific(Movement.ELBOW_FLEXION)),
            muscles = MuscleMarkup(
                primary = setOf(MuscleId.TRICEPS),
                assisting = setOf(MuscleId.CHEST),
                chestAccents = setOf(ChestAccent.LOWER),
            ),
        )

        val updatedCount = workouts.refreshHistoryMarkupForVariant(
            catalogExerciseId = builtIn.id,
            catalogVariantId = builtIn.baseVariant.id,
            includeLegacyBaseWithoutVariantId = true,
            markup = newMarkup,
            sessionIds = setOf(session1),
        )

        assertEquals(1, updatedCount)

        val refreshedSnapshot1 = requireNotNull(workouts.observeWorkout(session1).first()?.exercises?.single()?.snapshot)
        assertEquals(newMarkup.primaryMovement, refreshedSnapshot1.primaryMovement)
        assertEquals(newMarkup.additionalMovements, refreshedSnapshot1.additionalMovements)
        assertEquals(newMarkup.muscles, refreshedSnapshot1.muscles)
        // Other snapshot fields must remain untouched
        assertEquals(originalSnapshot1.exerciseName, refreshedSnapshot1.exerciseName)
        assertEquals(originalSnapshot1.variantName, refreshedSnapshot1.variantName)
        assertEquals(originalSnapshot1.primaryEquipment, refreshedSnapshot1.primaryEquipment)
        assertEquals(originalSnapshot1.additionalEquipment, refreshedSnapshot1.additionalEquipment)
        assertEquals(originalSnapshot1.weightRecordingMethod, refreshedSnapshot1.weightRecordingMethod)
        assertEquals(originalSnapshot1.difficulty, refreshedSnapshot1.difficulty)
        assertEquals(originalSnapshot1.technique, refreshedSnapshot1.technique)
        assertEquals(originalSnapshot1.isPerSideSet, refreshedSnapshot1.isPerSideSet)
        assertEquals(originalSnapshot1.machineStartingResistanceMode, refreshedSnapshot1.machineStartingResistanceMode)

        // Unselected session2 must remain completely unchanged
        val untouchedSnapshot2 = requireNotNull(workouts.observeWorkout(session2).first()?.exercises?.single()?.snapshot)
        assertEquals(originalSnapshot2, untouchedSnapshot2)
    }

    @Test
    fun refreshHistoryMarkupForAllHistoryUpdatesEveryCompletedWorkoutForVariant() = runBlocking {
        val builtIn = requireNotNull(catalog.findExercise("barbell-bench-press"))
        val dayId = saveSingleDayProgram(builtIn.id, builtIn.baseVariant.id, builtIn.name)

        val session1 = completeWorkoutWithOneSet(dayId, weightKg = 80.0, reps = 8)
        currentTime += 86_400_000L
        val session2 = completeWorkoutWithOneSet(dayId, weightKg = 85.0, reps = 6)

        val newMarkup = VariantMarkupUpdate(
            primaryMovement = MovementSelection.Specific(Movement.ELBOW_EXTENSION),
            additionalMovements = emptySet(),
            muscles = MuscleMarkup(
                primary = setOf(MuscleId.CHEST),
                assisting = emptySet(),
                chestAccents = setOf(ChestAccent.MIDDLE),
            ),
        )

        val updatedCount = workouts.refreshHistoryMarkupForVariant(
            catalogExerciseId = builtIn.id,
            catalogVariantId = builtIn.baseVariant.id,
            includeLegacyBaseWithoutVariantId = true,
            markup = newMarkup,
            sessionIds = null,
        )

        assertEquals(2, updatedCount)
        assertEquals(newMarkup.muscles, workouts.observeWorkout(session1).first()?.exercises?.single()?.snapshot?.muscles)
        assertEquals(newMarkup.muscles, workouts.observeWorkout(session2).first()?.exercises?.single()?.snapshot?.muscles)
    }

    @Test
    fun refreshHistoryBodyWeightParticipationUpdatesCompletedSnapshotsTransactionally() = runBlocking {
        val builtIn = requireNotNull(catalog.findExercise("weighted-pull-up"))
        val dayId = saveSingleDayProgram(builtIn.id, builtIn.baseVariant.id, builtIn.name)

        val session1 = completeWorkoutWithOneSet(dayId, weightKg = 10.0, reps = 10)
        currentTime += 86_400_000L
        val session2 = completeWorkoutWithOneSet(dayId, weightKg = 12.5, reps = 8)

        assertEquals(
            BodyWeightParticipation.FULL,
            workouts.observeWorkout(session1).first()?.exercises?.single()?.snapshot?.bodyWeightParticipation,
        )

        val updatedCount = workouts.refreshHistoryBodyWeightParticipationForVariant(
            catalogExerciseId = builtIn.id,
            catalogVariantId = builtIn.baseVariant.id,
            includeLegacyBaseWithoutVariantId = true,
            bodyWeightParticipation = BodyWeightParticipation.PARTIAL,
            sessionIds = null,
        )

        assertEquals(2, updatedCount)
        assertEquals(
            BodyWeightParticipation.PARTIAL,
            workouts.observeWorkout(session1).first()?.exercises?.single()?.snapshot?.bodyWeightParticipation,
        )
        assertEquals(
            BodyWeightParticipation.PARTIAL,
            workouts.observeWorkout(session2).first()?.exercises?.single()?.snapshot?.bodyWeightParticipation,
        )
        assertEquals(
            emptyList<WorkoutSummary>(),
            workouts.completedWorkoutsForVariant(
                catalogExerciseId = builtIn.id,
                catalogVariantId = builtIn.baseVariant.id,
                includeLegacyBaseWithoutVariantId = true,
                newParticipation = BodyWeightParticipation.PARTIAL,
            ),
        )
        assertEquals(
            0,
            workouts.refreshHistoryBodyWeightParticipationForVariant(
                catalogExerciseId = builtIn.id,
                catalogVariantId = builtIn.baseVariant.id,
                includeLegacyBaseWithoutVariantId = true,
                bodyWeightParticipation = BodyWeightParticipation.PARTIAL,
            ),
        )
    }

    private suspend fun saveSingleDayProgram(
        catalogExerciseId: String,
        catalogVariantId: String,
        name: String,
    ): Long {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Жим",
                days = listOf(
                    TrainingDay(
                        id = 0,
                        name = "День А",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0,
                                name = name,
                                recommendedSets = 3,
                                goal = ExerciseGoal.Repetitions(6, 8),
                                catalogExerciseId = catalogExerciseId,
                                catalogVariantId = catalogVariantId,
                            ),
                        ),
                    ),
                ),
            ),
        )
        return requireNotNull(programs.homeProgram.first()).days.single().id
    }

    private suspend fun completeWorkoutWithOneSet(dayId: Long, weightKg: Double, reps: Int): Long {
        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val session = requireNotNull(workouts.observeWorkout(sessionId).first())
        val exercise = session.exercises.single()
        workouts.logSet(
            sessionId = sessionId,
            expectedExercise = exercise,
            set = LoggedSet(position = 1, result = SetResult.WeightAndReps(weightKg, reps)),
        )
        workouts.finishWorkout(sessionId)
        return sessionId
    }
}
