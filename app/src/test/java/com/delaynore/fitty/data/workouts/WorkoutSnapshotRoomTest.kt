package com.delaynore.fitty.data.workouts

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.CreateCustomExerciseDraft
import com.delaynore.fitty.data.exercises.CreateCustomVariantDraft
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.RoomExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.exercises.toLegacyCatalogExercise
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.domain.AdditionalEquipment
import com.delaynore.fitty.domain.ChestAccent
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.EquipmentRequirement
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.MachineStartingResistanceMode
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantOverrides
import com.delaynore.fitty.domain.VariantPersonalOverrides
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.WeightRecordingMethod
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class WorkoutSnapshotRoomTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbName = "workout-snapshot-test.db"
    private lateinit var database: FittyDatabase
    private lateinit var catalog: RoomExerciseCatalogRepository
    private lateinit var programs: RoomProgramsRepository
    private lateinit var workouts: RoomWorkoutsRepository

    @Before
    fun setUp() {
        reopen()
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun startWorkoutCapturesFullEffectiveSnapshotIncludingPersonalOverridesAndClearedMuscles() = runBlocking {
        catalog.saveBuiltInExerciseOverrides(
            exerciseId = "barbell-bench-press",
            overrides = ExercisePersonalOverrides(
                muscles = PersonalPropertyOverride.Cleared,
                additionalMovements = PersonalPropertyOverride.Overridden(
                    setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
                ),
                additionalEquipment = PersonalPropertyOverride.Overridden(
                    setOf(
                        AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                        AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.OPTIONAL),
                    ),
                ),
                difficulty = PersonalPropertyOverride.Overridden(TechniqueDifficulty.ADVANCED),
                technique = PersonalPropertyOverride.Overridden("Пауза на груди 1 сек."),
            ),
        )
        val builtIn = requireNotNull(catalog.findExercise("barbell-bench-press"))
        val expectedEffective = builtIn.resolveBaseVariant()
        val dayId = saveSingleDayProgram(
            TrainingExercise(
                id = 0,
                name = builtIn.name,
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(6, 8),
                catalogExerciseId = builtIn.id,
                catalogVariantId = builtIn.baseVariant.id,
                type = builtIn.type,
            ),
        )

        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val started = requireNotNull(workouts.observeWorkout(sessionId).first())
        val snapshot = requireNotNull(started.exercises.single().snapshot)

        assertEquals(expectedEffective.exerciseName, snapshot.exerciseName)
        assertNull(snapshot.variantName)
        assertEquals(ExerciseType.WEIGHT_AND_REPS, snapshot.type)
        assertEquals(expectedEffective.primaryEquipment, snapshot.primaryEquipment)
        assertEquals(
            setOf(
                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.OPTIONAL),
            ),
            snapshot.additionalEquipment,
        )
        assertEquals(expectedEffective.weightRecordingMethod, snapshot.weightRecordingMethod)
        assertEquals(expectedEffective.movementClassification.primary, snapshot.primaryMovement)
        assertEquals(
            setOf(MovementSelection.Specific(Movement.ELBOW_EXTENSION)),
            snapshot.additionalMovements,
        )
        assertEquals(MuscleMarkup.EMPTY, snapshot.muscles)
        assertEquals(TechniqueDifficulty.ADVANCED, snapshot.difficulty)
        assertEquals("Пауза на груди 1 сек.", snapshot.technique)
        assertEquals(expectedEffective.isPerSideSet, snapshot.isPerSideSet)
        assertEquals(MachineStartingResistanceMode.FULL_WEIGHT, snapshot.machineStartingResistanceMode)
    }

    @Test
    fun catalogEditsAndArchivingDoNotAlterInProgressOrCompletedWorkoutSnapshots() = runBlocking {
        val created = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Жим гантелей",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
                weightRecordingMethod = WeightRecordingMethod.WEIGHT_PER_IMPLEMENT,
                primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                properties = ExerciseOverridableProperties(
                    muscles = MuscleMarkup(
                        primary = setOf(MuscleId.PECTORALIS_MAJOR),
                        assisting = setOf(MuscleId.TRICEPS),
                        chestAccents = setOf(ChestAccent.MIDDLE),
                    ),
                    additionalEquipment = setOf(
                        AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                    ),
                    difficulty = TechniqueDifficulty.INTERMEDIATE,
                    technique = "Исходная техника.",
                ),
                namedVariants = listOf(
                    CreateCustomVariantDraft(
                        name = "По одной руке",
                        isPerSideSet = true,
                        overrides = VariantOverrides(
                            technique = VariantPropertyOverride.Overridden("Контроль корпуса."),
                        ),
                    ),
                ),
            ),
        )
        val variant = created.namedVariants.single()
        val dayId = saveSingleDayProgram(
            TrainingExercise(
                id = 0,
                name = "${created.name} — ${variant.name}",
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(8, 10),
                catalogExerciseId = created.id,
                catalogVariantId = variant.id,
                type = created.type,
            ),
        )

        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val initialSnapshot = requireNotNull(
            workouts.observeWorkout(sessionId).first()?.exercises?.single()?.snapshot,
        )
        assertEquals("Жим гантелей", initialSnapshot.exerciseName)
        assertEquals("По одной руке", initialSnapshot.variantName)
        assertTrue(initialSnapshot.isPerSideSet)

        // Mutate catalog and archive during active workout
        catalog.updateCustomExercise(
            created.copy(
                name = "Переименованный жим",
                primaryMovement = MovementSelection.Specific(Movement.INCLINE_PRESS),
                properties = ExerciseOverridableProperties(
                    muscles = MuscleMarkup(primary = setOf(MuscleId.TRICEPS)),
                    additionalEquipment = emptySet(),
                    difficulty = TechniqueDifficulty.BEGINNER,
                    technique = "Новая техника.",
                ),
            ),
        )
        catalog.archiveExercise(created.id)

        // Active workout snapshot remains untouched and survives reopen
        reopen()
        val activeAfterEdit = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertEquals(initialSnapshot, activeAfterEdit.exercises.single().snapshot)

        // Finish workout and verify history preserves the exact snapshot
        assertTrue(
            workouts.logSet(
                sessionId,
                activeAfterEdit.exercises.single(),
                LoggedSet(1, SetResult.WeightAndReps(24.0, 10)),
            ),
        )
        assertTrue(workouts.finishWorkout(sessionId))

        reopen()
        val completed = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertEquals(initialSnapshot, completed.exercises.single().snapshot)
    }

    @Test
    fun replaceUpdatesSnapshotAndRevertRestoresOriginalSnapshotAndTargets() = runBlocking {
        val original = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Жим в тренажёре",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.MACHINE),
                weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
                primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                properties = ExerciseOverridableProperties(
                    muscles = MuscleMarkup(primary = setOf(MuscleId.PECTORALIS_MAJOR)),
                    technique = "Лопатки сведены.",
                ),
            ),
        )
        val replacement = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Отжимания на брусьях с весом",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DIP_BARS),
                weightRecordingMethod = WeightRecordingMethod.ADDED_WEIGHT,
                primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                properties = ExerciseOverridableProperties(
                    muscles = MuscleMarkup(
                        primary = setOf(MuscleId.PECTORALIS_MAJOR, MuscleId.TRICEPS),
                        chestAccents = setOf(ChestAccent.LOWER),
                    ),
                    difficulty = TechniqueDifficulty.ADVANCED,
                    technique = "Наклон вперёд.",
                ),
            ),
        )
        val originalGoal = ExerciseGoal.Repetitions(8, 12)
        val dayId = saveSingleDayProgram(
            TrainingExercise(
                id = 0,
                name = original.name,
                recommendedSets = 4,
                goal = originalGoal,
                catalogExerciseId = original.id,
                catalogVariantId = original.baseVariant.id,
                type = original.type,
            ),
        )

        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val beforeReplace = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
        val originalSnapshot = requireNotNull(beforeReplace.snapshot)

        assertTrue(workouts.replaceExercise(sessionId, beforeReplace.id, replacement.toLegacyCatalogExercise()))

        reopen()
        val afterReplace = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
        val replacedSnapshot = requireNotNull(afterReplace.snapshot)
        assertEquals("Отжимания на брусьях с весом", replacedSnapshot.exerciseName)
        assertEquals(WeightRecordingMethod.ADDED_WEIGHT, replacedSnapshot.weightRecordingMethod)
        assertEquals(PrimaryEquipment.Specific(EquipmentKind.DIP_BARS), replacedSnapshot.primaryEquipment)
        assertEquals(setOf(ChestAccent.LOWER), replacedSnapshot.muscles.chestAccents)
        assertEquals(originalSnapshot, afterReplace.originalExercise?.snapshot)

        assertTrue(workouts.revertWorkoutExercise(sessionId, afterReplace.id))

        reopen()
        val afterRevert = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
        assertEquals(originalSnapshot, afterRevert.snapshot)
        assertEquals(4, afterRevert.recommendedSets)
        assertEquals(originalGoal, afterRevert.goal)
        assertNull(afterRevert.originalExercise)
    }

    @Test
    fun finishWorkoutKeepsOnlyPerformedExercisesWithTheirSnapshots() = runBlocking {
        val first = requireNotNull(catalog.findExercise("barbell-bench-press"))
        val second = requireNotNull(catalog.findExercise("plank"))
        val dayId = saveSingleDayProgram(
            TrainingExercise(
                id = 0,
                name = first.name,
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(8),
                catalogExerciseId = first.id,
                catalogVariantId = first.baseVariant.id,
                type = first.type,
            ),
            TrainingExercise(
                id = 0,
                name = second.name,
                recommendedSets = 2,
                goal = ExerciseGoal.Duration(60),
                catalogExerciseId = second.id,
                catalogVariantId = second.baseVariant.id,
                type = second.type,
            ),
        )

        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val started = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertEquals(2, started.exercises.size)
        val benchExercise = started.exercises[0]
        val benchSnapshot = requireNotNull(benchExercise.snapshot)

        assertTrue(workouts.logSet(sessionId, benchExercise, LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
        assertTrue(workouts.finishWorkout(sessionId))

        val completed = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertEquals(1, completed.exercises.size)
        assertEquals(benchExercise.id, completed.exercises.single().id)
        assertEquals(benchSnapshot, completed.exercises.single().snapshot)
    }

    @Test
    fun loggedSetCalculatorParamsAndVariantLastBasePersistAcrossReopen() = runBlocking {
        val bench = requireNotNull(catalog.findExercise("barbell-bench-press"))
        val dayId = saveSingleDayProgram(
            TrainingExercise(
                id = 0,
                name = bench.name,
                recommendedSets = 3,
                goal = ExerciseGoal.Repetitions(5),
                catalogExerciseId = bench.id,
                catalogVariantId = bench.baseVariant.id,
                type = bench.type,
            ),
        )

        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val exercise = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single()
        val setWithCalc = LoggedSet(
            position = 1,
            result = SetResult.WeightAndReps(60.0, 5),
            calculatorBaseKg = 20.0,
            calculatorPerSideKg = 20.0,
        )
        assertTrue(workouts.logSet(sessionId, exercise, setWithCalc))
        workouts.saveVariantCalculatorBaseKg(bench.baseVariant.id, 20.0)

        reopen()
        val restoredSet = requireNotNull(workouts.observeWorkout(sessionId).first()).exercises.single().sets.single()
        assertEquals(20.0, restoredSet.calculatorBaseKg)
        assertEquals(20.0, restoredSet.calculatorPerSideKg)
        assertEquals(20.0, workouts.variantCalculatorBaseKg(bench.baseVariant.id))
        assertNull(workouts.variantCalculatorBaseKg("unknown:variant"))
        assertNotNull(restoredSet.id)
    }

    private suspend fun saveSingleDayProgram(vararg exercises: TrainingExercise): Long {
        programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Тестовая",
                days = listOf(TrainingDay(id = 0, name = "День 1", exercises = exercises.toList())),
            ),
        )
        return requireNotNull(programs.homeProgram.first()).days.single().id
    }

    private fun reopen() {
        if (::database.isInitialized) database.close()
        database = FittyDatabase.configureBuilder(
            Room.databaseBuilder(context, FittyDatabase::class.java, dbName).allowMainThreadQueries(),
        ).build()
        catalog = RoomExerciseCatalogRepository(database)
        programs = RoomProgramsRepository(database)
        workouts = RoomWorkoutsRepository(database)
    }
}
