package com.delaynore.fitty.data.exercises

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantMergeAction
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
@Config(sdk = [34])
class RoomExerciseMergeTest {
    private lateinit var database: FittyDatabase
    private lateinit var catalog: RoomExerciseCatalogRepository
    private lateinit var programs: RoomProgramsRepository
    private lateinit var workouts: RoomWorkoutsRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        catalog = RoomExerciseCatalogRepository(database)
        programs = RoomProgramsRepository(database)
        workouts = RoomWorkoutsRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `merging custom exercise into built-in switches program, preserves history snapshot, transfers per-side variant, and deletes source`() = runBlocking {
        val target = BuiltInExercises.exercises.first {
            it.type == ExerciseType.WEIGHT_AND_REPS &&
                it.primaryEquipment == PrimaryEquipment.Specific(EquipmentKind.BARBELL) &&
                it.weightRecordingMethod == WeightRecordingMethod.TOTAL_WEIGHT &&
                !it.baseVariant.isPerSideSet
        }
        val source = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Мой жим штанги",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                baseIsPerSideSet = false,
                namedVariants = listOf(
                    CreateCustomVariantDraft(name = "Одной рукой", isPerSideSet = true),
                ),
            ),
        )
        val sourcePerSide = source.namedVariants.single()

        programs.saveProgram(
            TrainingProgram(
                id = 0L,
                name = "Силовая",
                days = listOf(
                    TrainingDay(
                        id = 0L,
                        name = "День 1",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0L,
                                name = source.name,
                                recommendedSets = 3,
                                goal = null,
                                catalogExerciseId = source.id,
                                catalogVariantId = source.baseVariant.id,
                                type = source.type,
                            ),
                            TrainingExercise(
                                id = 0L,
                                name = "${source.name} (${sourcePerSide.name})",
                                recommendedSets = 3,
                                goal = null,
                                catalogExerciseId = source.id,
                                catalogVariantId = sourcePerSide.id,
                                type = source.type,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val programId = programs.allPrograms.first().single { it.name == "Силовая" }.id
        val savedDay = requireNotNull(programs.observeProgram(programId).first()).days.single()

        // Complete a workout with the source exercise to create Workout history
        val sessionId = requireNotNull(workouts.startWorkout(savedDay.id))
        val activeWorkout = requireNotNull(workouts.observeWorkout(sessionId).first())
        workouts.logSet(
            sessionId = sessionId,
            expectedExercise = activeWorkout.exercises[0],
            set = LoggedSet(position = 1, result = SetResult.WeightAndReps(weightKg = 80.0, repetitions = 8)),
        )
        workouts.logSet(
            sessionId = sessionId,
            expectedExercise = activeWorkout.exercises[1],
            set = LoggedSet(position = 1, result = SetResult.WeightAndReps(weightKg = 30.0, repetitions = 10)),
        )
        assertTrue(workouts.finishWorkout(sessionId))

        val result = catalog.mergeExercise(
            sourceExerciseId = source.id,
            targetExerciseId = target.id,
            variantMappings = mapOf(
                source.baseVariant.id to VariantMergeAction.MergeInto(target.baseVariant.id),
                sourcePerSide.id to VariantMergeAction.TransferAsNew("Одной рукой"),
            ),
        )

        assertEquals(MergeExerciseResult.Merged(target.id), result)

        // Source is permanently deleted (not in catalog, not in archive)
        assertNull(catalog.findExercise(source.id))
        assertTrue(catalog.archivedExercises.first().none { it.id == source.id })

        // Target has transferred per-side variant
        val updatedTarget = catalog.findExercise(target.id) as Exercise.BuiltIn
        val transferred = updatedTarget.namedVariants.find { it.name == "Одной рукой" }
        assertNotNull(transferred)
        assertTrue(transferred!!.isPerSideSet)

        // Program references switched to target variants and target display names
        val updatedDay = requireNotNull(programs.observeProgram(programId).first()).days.single()
        assertEquals(target.id, updatedDay.exercises[0].catalogExerciseId)
        assertEquals(target.baseVariant.id, updatedDay.exercises[0].catalogVariantId)
        assertEquals(target.name, updatedDay.exercises[0].name)
        assertEquals(target.id, updatedDay.exercises[1].catalogExerciseId)
        assertEquals(transferred.id, updatedDay.exercises[1].catalogVariantId)
        assertEquals("${target.name} (Одной рукой)", updatedDay.exercises[1].name)

        // Workout history rebinds identity but preserves original snapshot name
        val historyWorkout = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertEquals(target.id, historyWorkout.exercises[0].catalogExerciseId)
        assertEquals(target.baseVariant.id, historyWorkout.exercises[0].catalogVariantId)
        assertEquals(source.name, historyWorkout.exercises[0].name)
        assertEquals(target.id, historyWorkout.exercises[1].catalogExerciseId)
        assertEquals(transferred.id, historyWorkout.exercises[1].catalogVariantId)
        assertEquals("${source.name} (${sourcePerSide.name})", historyWorkout.exercises[1].name)
    }

    @Test
    fun `merging exercise with unspecified target updates target primary equipment when confirmed`() = runBlocking {
        val source = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Жим 1",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )
        val target = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Жим 2",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Unspecified,
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )

        val result = catalog.mergeExercise(
            sourceExerciseId = source.id,
            targetExerciseId = target.id,
            variantMappings = mapOf(
                source.baseVariant.id to VariantMergeAction.MergeInto(target.baseVariant.id),
            ),
            confirmedTargetPrimaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
        )

        assertEquals(MergeExerciseResult.Merged(target.id), result)
        val updatedTarget = catalog.findExercise(target.id) as Exercise.Custom
        assertEquals(PrimaryEquipment.Specific(EquipmentKind.BARBELL), updatedTarget.primaryEquipment)
    }

    @Test
    fun `merging exercise is blocked when source is in active workout`() = runBlocking {
        val source = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Дубликат",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )
        val target = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Цель",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
            ),
        )
        programs.saveProgram(
            TrainingProgram(
                id = 0L,
                name = "План",
                days = listOf(
                    TrainingDay(
                        id = 0L,
                        name = "День",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0L,
                                name = source.name,
                                recommendedSets = 3,
                                goal = null,
                                catalogExerciseId = source.id,
                                catalogVariantId = source.baseVariant.id,
                                type = source.type,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val programId = programs.allPrograms.first().single { it.name == "План" }.id
        val dayId = requireNotNull(programs.observeProgram(programId).first()).days.single().id
        workouts.startWorkout(dayId)

        val result = catalog.mergeExercise(
            sourceExerciseId = source.id,
            targetExerciseId = target.id,
            variantMappings = mapOf(
                source.baseVariant.id to VariantMergeAction.MergeInto(target.baseVariant.id),
            ),
        )

        assertEquals(MergeExerciseResult.BlockedByActiveWorkout, result)
        assertNotNull(catalog.findExercise(source.id))
    }

    @Test
    fun `merging named variant into base variant switches program, preserves history name, and deletes variant`() = runBlocking {
        val exercise = catalog.createCustomExercise(
            CreateCustomExerciseDraft(
                name = "Тяга",
                type = ExerciseType.WEIGHT_AND_REPS,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                namedVariants = listOf(
                    CreateCustomVariantDraft(name = "Узким хватом", isPerSideSet = false),
                ),
            ),
        )
        val sourceVariant = exercise.namedVariants.single()
        programs.saveProgram(
            TrainingProgram(
                id = 0L,
                name = "План",
                days = listOf(
                    TrainingDay(
                        id = 0L,
                        name = "День",
                        exercises = listOf(
                            TrainingExercise(
                                id = 0L,
                                name = "${exercise.name} (${sourceVariant.name})",
                                recommendedSets = 3,
                                goal = null,
                                catalogExerciseId = exercise.id,
                                catalogVariantId = sourceVariant.id,
                                type = exercise.type,
                            ),
                        ),
                    ),
                ),
            ),
        )
        val programId = programs.allPrograms.first().single { it.name == "План" }.id
        val dayId = requireNotNull(programs.observeProgram(programId).first()).days.single().id
        val sessionId = requireNotNull(workouts.startWorkout(dayId))
        val active = requireNotNull(workouts.observeWorkout(sessionId).first())
        workouts.logSet(
            sessionId = sessionId,
            expectedExercise = active.exercises.single(),
            set = LoggedSet(position = 1, result = SetResult.WeightAndReps(60.0, 10)),
        )
        assertTrue(workouts.finishWorkout(sessionId))

        val result = catalog.mergeVariant(
            exerciseId = exercise.id,
            sourceVariantId = sourceVariant.id,
            targetVariantId = exercise.baseVariant.id,
        )

        assertTrue(result is MergeVariantResult.Merged)
        val updated = (result as MergeVariantResult.Merged).exercise
        assertTrue(updated.namedVariants.isEmpty())

        val updatedDay = requireNotNull(programs.observeProgram(programId).first()).days.single()
        assertEquals(exercise.baseVariant.id, updatedDay.exercises.single().catalogVariantId)
        assertEquals(exercise.name, updatedDay.exercises.single().name)

        val history = requireNotNull(workouts.observeWorkout(sessionId).first())
        assertEquals(exercise.baseVariant.id, history.exercises.single().catalogVariantId)
        assertEquals("${exercise.name} (${sourceVariant.name})", history.exercises.single().name)
    }
}
