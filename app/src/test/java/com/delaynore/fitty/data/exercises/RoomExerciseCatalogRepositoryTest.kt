package com.delaynore.fitty.data.exercises

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.AdditionalEquipment
import com.delaynore.fitty.domain.ChestAccent
import com.delaynore.fitty.domain.EquipmentKind
import com.delaynore.fitty.domain.EquipmentRequirement
import com.delaynore.fitty.domain.Exercise
import com.delaynore.fitty.domain.ExerciseOverridableProperties
import com.delaynore.fitty.domain.ExercisePersonalOverrides
import com.delaynore.fitty.domain.ExerciseVariant
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementFamily
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantOverrides
import com.delaynore.fitty.domain.VariantPersonalOverrides
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.catalogExerciseComparator
import com.delaynore.fitty.domain.exerciseComparator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomExerciseCatalogRepositoryTest {
    @Test
    fun customExerciseIsMergedIntoTheCanonicalCatalogOrder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-order-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val custom = catalog.create("мертвый жук", ExerciseType.REPS)
                        val exercises = catalog.allExercises.first()
                        val builtInIndex = exercises.indexOfFirst { it.id == "dead-bug" }

                        assertEquals(exercises.sortedWith(catalogExerciseComparator), exercises)
                        assertEquals(builtInIndex + 1, exercises.indexOf(custom))
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun editedCustomExerciseReopensInTheCatalogAndCanBeUsedInAnotherDay() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-persistence-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    val created = withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val exercise = catalog.create("Боковое удержание", ExerciseType.DURATION)
                        val shortCard = catalog.allExercises.first().single { it.name == "Боковое удержание" }
                        assertNull(shortCard.difficulty)
                        assertNull(shortCard.technique)
                        RoomProgramsRepository(database).saveProgram(TrainingProgram(
                            id = 0,
                            name = "Силовая",
                            days = listOf(TrainingDay(0, "День А", listOf(trainingExercise(shortCard)))),
                        ))
                        val updateResult = catalog.updateCustom(exercise.copy(
                            difficulty = TechniqueDifficulty.INTERMEDIATE,
                            technique = "Удерживай корпус на одной линии.",
                        ))
                        assertTrue(updateResult is UpdateCustomExerciseResult.Updated)
                        exercise
                    }
                    withDatabase(context, databaseName) { database ->
                        val reopened = RoomExerciseCatalogRepository(database)
                            .allExercises.first().single { it.name == "Боковое удержание" }
                        assertEquals(created.id, reopened.id)
                        assertEquals(ExerciseType.DURATION, reopened.type)
                        assertEquals(TechniqueDifficulty.INTERMEDIATE, reopened.difficulty)
                        assertEquals("Удерживай корпус на одной линии.", reopened.technique)

                        val programs = RoomProgramsRepository(database)
                        val program = requireNotNull(programs.homeProgram.first())
                        val secondDay = TrainingDay(0, "День Б", listOf(trainingExercise(reopened)))
                        programs.saveProgram(program.copy(days = program.days + secondDay))
                        val saved = requireNotNull(programs.observeProgram(program.id).first())
                        assertEquals(listOf("День А", "День Б"), saved.days.map { it.name })
                        assertEquals(listOf(created.id, created.id), saved.days.map { it.exercises.single().catalogExerciseId })

                        val workouts = RoomWorkoutsRepository(database)
                        val workoutId = requireNotNull(workouts.startWorkout(saved.days.last().id))
                        val workout = requireNotNull(workouts.observeWorkout(workoutId).first())
                        assertEquals("День Б", workout.summary.dayName)
                        assertEquals(ExerciseType.DURATION, workout.exercises.single().type)
                        assertEquals(created.id, workout.exercises.single().catalogExerciseId)
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun usageReportsProgramDaysActiveWorkoutAndHistory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-usage-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val programs = RoomProgramsRepository(database)
                        val workouts = RoomWorkoutsRepository(database)

                        val custom = catalog.create("Тяга Т-грифа", ExerciseType.WEIGHT_AND_REPS)
                        val initialUsage = catalog.usage(custom.id)
                        assertTrue(initialUsage.programDays.isEmpty())
                        assertFalse(initialUsage.usedInActiveWorkout)
                        assertFalse(initialUsage.usedInHistory)
                        assertFalse(initialUsage.isTypeLocked)

                        programs.saveProgram(
                            TrainingProgram(
                                id = 0,
                                name = "Силовая",
                                days = listOf(
                                    TrainingDay(
                                        id = 0,
                                        name = "День А",
                                        exercises = listOf(trainingExercise(custom), trainingExercise(custom)),
                                    ),
                                    TrainingDay(
                                        id = 0,
                                        name = "День Б",
                                        exercises = listOf(trainingExercise(custom)),
                                    ),
                                ),
                            ),
                        )
                        programs.saveProgram(
                            TrainingProgram(
                                id = 0,
                                name = "Фулбоди",
                                days = listOf(
                                    TrainingDay(
                                        id = 0,
                                        name = "День 1",
                                        exercises = listOf(trainingExercise(custom)),
                                    ),
                                ),
                            ),
                        )

                        val programUsage = catalog.usage(custom.id)
                        assertEquals(
                            listOf("Силовая" to "День А", "Силовая" to "День Б", "Фулбоди" to "День 1"),
                            programUsage.programDays.map { it.programName to it.dayName },
                        )
                        assertFalse(programUsage.usedInActiveWorkout)
                        assertFalse(programUsage.usedInHistory)
                        assertTrue(programUsage.isTypeLocked)

                        val savedPrograms = programs.allPrograms.first().map { it.toProgram() }
                        val program1 = savedPrograms.single { it.name == "Силовая" }
                        val program2 = savedPrograms.single { it.name == "Фулбоди" }
                        val workout1Id = requireNotNull(workouts.startWorkout(program1.days.first().id))
                        val activeUsage = catalog.usage(custom.id)
                        assertTrue(activeUsage.usedInActiveWorkout)
                        assertFalse(activeUsage.usedInHistory)

                        val workout1 = requireNotNull(workouts.observeWorkout(workout1Id).first())
                        assertTrue(
                            workouts.logSet(
                                workout1Id,
                                workout1.exercises.first(),
                                LoggedSet(1, SetResult.WeightAndReps(60.0, 8)),
                            ),
                        )
                        assertTrue(workouts.finishWorkout(workout1Id))

                        val historyUsage = catalog.usage(custom.id)
                        assertFalse(historyUsage.usedInActiveWorkout)
                        assertTrue(historyUsage.usedInHistory)

                        requireNotNull(workouts.startWorkout(program2.days.single().id))
                        val bothUsage = catalog.usage(custom.id)
                        assertTrue(bothUsage.usedInActiveWorkout)
                        assertTrue(bothUsage.usedInHistory)
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun deleteCustomBlocksWhileInProgramsAndDeletesUnusedPreservingWorkouts() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-delete-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val programs = RoomProgramsRepository(database)
                        val workouts = RoomWorkoutsRepository(database)

                        val custom = catalog.create("Своя тяга", ExerciseType.WEIGHT_AND_REPS)
                        programs.saveProgram(
                            TrainingProgram(
                                id = 0,
                                name = "База",
                                days = listOf(
                                    TrainingDay(0, "Спина", listOf(trainingExercise(custom))),
                                ),
                            ),
                        )
                        val savedProgram = requireNotNull(programs.homeProgram.first())
                        val dayId = savedProgram.days.single().id

                        val historyWorkoutId = requireNotNull(workouts.startWorkout(dayId))
                        val historyWorkout = requireNotNull(workouts.observeWorkout(historyWorkoutId).first())
                        assertTrue(
                            workouts.logSet(
                                historyWorkoutId,
                                historyWorkout.exercises.single(),
                                LoggedSet(1, SetResult.WeightAndReps(50.0, 10)),
                            ),
                        )
                        assertTrue(workouts.finishWorkout(historyWorkoutId))

                        val activeWorkoutId = requireNotNull(workouts.startWorkout(dayId))

                        val blocked = catalog.deleteCustom(custom.id)
                        assertTrue(blocked is DeleteCustomExerciseResult.BlockedByPrograms)
                        assertEquals(
                            listOf("База" to "Спина"),
                            (blocked as DeleteCustomExerciseResult.BlockedByPrograms).usages.map {
                                it.programName to it.dayName
                            },
                        )
                        assertTrue(catalog.allExercises.first().any { it.id == custom.id })

                        val replacement = BuiltInExercises.all.first()
                        programs.saveProgram(
                            savedProgram.copy(
                                days = listOf(
                                    savedProgram.days.single().copy(
                                        exercises = listOf(trainingExercise(replacement)),
                                    ),
                                ),
                            ),
                        )

                        val blockedByHistory = catalog.deleteCustom(custom.id)
                        assertEquals(DeleteCustomExerciseResult.BlockedByHistory, blockedByHistory)
                        assertTrue(catalog.allExercises.first().any { it.id == custom.id })

                        val archived = catalog.archiveExercise(custom.id)
                        assertEquals(ArchiveExerciseResult.Archived, archived)
                        assertFalse(catalog.allExercises.first().any { it.id == custom.id })

                        val storedHistory = requireNotNull(workouts.observeWorkout(historyWorkoutId).first())
                        assertEquals("Своя тяга", storedHistory.exercises.single().name)
                        assertEquals(custom.id, storedHistory.exercises.single().catalogExerciseId)
                        assertEquals(1, storedHistory.exercises.single().sets.size)

                        val storedActive = requireNotNull(workouts.observeWorkout(activeWorkoutId).first())
                        assertEquals("Своя тяга", storedActive.exercises.single().name)
                        assertEquals(custom.id, storedActive.exercises.single().catalogExerciseId)

                        val unusedCustom = catalog.create("Неиспользованная тяга", ExerciseType.WEIGHT_AND_REPS)
                        val deleted = catalog.deleteCustom(unusedCustom.id)
                        assertEquals(DeleteCustomExerciseResult.Deleted, deleted)
                        assertFalse(catalog.allExercises.first().any { it.id == unusedCustom.id })
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun createPersistsAllOptionalFieldsAndNormalizesInvariants() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-create-full-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    val created = withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        catalog.create(
                            name = "  Тяга Т-грифа  ",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            equipment = setOf(Equipment.BARBELL, Equipment.BENCH),
                            primaryMuscle = MuscleGroup.BACK,
                            assistingMuscles = setOf(MuscleGroup.BACK, MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
                            difficulty = TechniqueDifficulty.ADVANCED,
                            technique = "  Держи спину ровно  ",
                        )
                    }
                    withDatabase(context, databaseName) { database ->
                        val reopened = RoomExerciseCatalogRepository(database)
                            .allExercises.first().single { it.id == created.id }
                        assertEquals("Тяга Т-грифа", reopened.name)
                        assertEquals(ExerciseType.WEIGHT_AND_REPS, reopened.type)
                        assertEquals(setOf(Equipment.BARBELL, Equipment.BENCH), reopened.equipment)
                        assertEquals(MuscleGroup.BACK, reopened.primaryMuscle)
                        assertEquals(setOf(MuscleGroup.BICEPS, MuscleGroup.FOREARMS), reopened.assistingMuscles)
                        assertEquals(TechniqueDifficulty.ADVANCED, reopened.difficulty)
                        assertEquals("Держи спину ровно", reopened.technique)
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun renamingCustomExerciseUpdatesProgramsWithoutChangingHistoryOrActiveWorkout() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-rename-cascade-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val programs = RoomProgramsRepository(database)
                        val workouts = RoomWorkoutsRepository(database)

                        val custom = catalog.create("Старая тяга", ExerciseType.WEIGHT_AND_REPS)
                        programs.saveProgram(
                            TrainingProgram(
                                id = 0,
                                name = "Силовая",
                                days = listOf(
                                    TrainingDay(0, "День А", listOf(trainingExercise(custom))),
                                    TrainingDay(0, "День Б", listOf(trainingExercise(custom))),
                                ),
                            ),
                        )
                        val savedProgram = requireNotNull(programs.homeProgram.first())
                        val dayA = savedProgram.days.first()
                        val dayB = savedProgram.days.last()

                        val historyWorkoutId = requireNotNull(workouts.startWorkout(dayA.id))
                        val historyWorkout = requireNotNull(workouts.observeWorkout(historyWorkoutId).first())
                        assertTrue(
                            workouts.logSet(
                                historyWorkoutId,
                                historyWorkout.exercises.single(),
                                LoggedSet(1, SetResult.WeightAndReps(50.0, 10)),
                            ),
                        )
                        assertTrue(workouts.finishWorkout(historyWorkoutId))

                        val activeWorkoutId = requireNotNull(workouts.startWorkout(dayB.id))

                        val result = catalog.updateCustom(custom.copy(name = "Новая тяга"))
                        assertTrue(result is UpdateCustomExerciseResult.Updated)
                        assertEquals(
                            "Новая тяга",
                            catalog.allExercises.first().single { it.id == custom.id }.name,
                        )

                        val updatedProgram = requireNotNull(programs.observeProgram(savedProgram.id).first())
                        assertEquals(
                            listOf("Новая тяга", "Новая тяга"),
                            updatedProgram.days.map { it.exercises.single().name },
                        )

                        val storedHistory = requireNotNull(workouts.observeWorkout(historyWorkoutId).first())
                        assertEquals("Старая тяга", storedHistory.exercises.single().name)

                        val storedActive = requireNotNull(workouts.observeWorkout(activeWorkoutId).first())
                        assertEquals("Старая тяга", storedActive.exercises.single().name)
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun typeChangeIsAllowedWhileUnusedAndRejectedOnceUsedInProgramActiveWorkoutOrHistory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-type-lock-test.db"
        context.deleteDatabase(databaseName)
        try {
            runBlocking {
                withTimeout(10_000) {
                    withDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        val programs = RoomProgramsRepository(database)
                        val workouts = RoomWorkoutsRepository(database)

                        val custom = catalog.create("Свободное упражнение", ExerciseType.WEIGHT_AND_REPS)

                        // Unused: type change succeeds
                        val allowed = catalog.updateCustom(custom.copy(type = ExerciseType.REPS))
                        assertTrue(allowed is UpdateCustomExerciseResult.Updated)
                        assertEquals(
                            ExerciseType.REPS,
                            catalog.allExercises.first().single { it.id == custom.id }.type,
                        )

                        // Used in program: type change rejected
                        programs.saveProgram(
                            TrainingProgram(
                                id = 0,
                                name = "База",
                                days = listOf(
                                    TrainingDay(0, "День 1", listOf(trainingExercise(custom.copy(type = ExerciseType.REPS)))),
                                ),
                            ),
                        )
                        val savedProgram = requireNotNull(programs.homeProgram.first())
                        assertEquals(
                            UpdateCustomExerciseResult.TypeLocked,
                            catalog.updateCustom(custom.copy(type = ExerciseType.DURATION)),
                        )

                        // Start workout and remove from program -> still locked by active workout
                        val activeId = requireNotNull(workouts.startWorkout(savedProgram.days.single().id))
                        val builtIn = BuiltInExercises.all.first()
                        programs.saveProgram(
                            savedProgram.copy(
                                days = listOf(
                                    savedProgram.days.single().copy(exercises = listOf(trainingExercise(builtIn))),
                                ),
                            ),
                        )
                        assertEquals(
                            UpdateCustomExerciseResult.TypeLocked,
                            catalog.updateCustom(custom.copy(type = ExerciseType.DURATION)),
                        )

                        // Finish workout -> still locked by history
                        val active = requireNotNull(workouts.observeWorkout(activeId).first())
                        assertTrue(
                            workouts.logSet(activeId, active.exercises.single(), LoggedSet(1, SetResult.Reps(12))),
                        )
                        assertTrue(workouts.finishWorkout(activeId))
                        assertEquals(
                            UpdateCustomExerciseResult.TypeLocked,
                            catalog.updateCustom(custom.copy(type = ExerciseType.DURATION)),
                        )
                        assertEquals(
                            ExerciseType.REPS,
                            catalog.allExercises.first().single { it.id == custom.id }.type,
                        )
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun legacyVersionTwelveDatabaseUpgradingToThirteenResetsLocalDataOnceAndPreservesSubsequentWrites() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "catalog-v12-reset-test.db"
        context.deleteDatabase(databaseName)
        try {
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(databaseName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS `training_programs` (`name` TEXT NOT NULL, `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `alternatingWeeks` INTEGER NOT NULL DEFAULT 0, `lightWeekRule` TEXT NOT NULL DEFAULT 'EASIER_SETS')")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `custom_exercises` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `equipment` TEXT NOT NULL, `primaryMuscle` TEXT, `assistingMuscles` TEXT NOT NULL, `difficulty` TEXT, `technique` TEXT, PRIMARY KEY(`id`))")
                            db.execSQL("INSERT INTO training_programs (id, name) VALUES (1, 'Legacy Program')")
                            db.execSQL("INSERT INTO custom_exercises (id, name, type, equipment, assistingMuscles) VALUES ('custom:legacy', 'Старое упражнение', 'REPS', 'NONE', '')")
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    })
                    .build(),
            )
            helper.writableDatabase.close()
            helper.close()

            runBlocking {
                withTimeout(10_000) {
                    val createdId = withConfiguredDatabase(context, databaseName) { database ->
                        assertTrue(RoomProgramsRepository(database).allPrograms.first().isEmpty())
                        val catalog = RoomExerciseCatalogRepository(database)
                        assertFalse(catalog.allExercises.first().any { it.id == "custom:legacy" })
                        catalog.create("Новое упражнение", ExerciseType.REPS).id
                    }

                    withConfiguredDatabase(context, databaseName) { database ->
                        val catalog = RoomExerciseCatalogRepository(database)
                        assertTrue(catalog.allExercises.first().any { it.id == createdId })
                    }
                }
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun createUpdateAndDeleteCustomExercisePreservesAllDomainFieldsAndThreeStateVariantsInMemory() {
        runBlocking {
            withTimeout(10_000) {
                withInMemoryDatabase { database ->
                    val catalog = RoomExerciseCatalogRepository(database)
                    val initialProperties = ExerciseOverridableProperties(
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.PECTORALIS_MAJOR_CLAVICULAR),
                            assisting = setOf(MuscleId.DELTOID_ANTERIOR, MuscleId.TRICEPS),
                            chestAccents = setOf(ChestAccent.UPPER),
                        ),
                        additionalMovements = setOf(
                            MovementSelection.Specific(Movement.SHOULDER_HORIZONTAL_ADDUCTION),
                            MovementSelection.FamilyOnly(MovementFamily.ISOLATION),
                        ),
                        additionalEquipment = setOf(
                            AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                            AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
                        ),
                        difficulty = TechniqueDifficulty.INTERMEDIATE,
                        technique = "  Жми под углом 30 градусов.  ",
                    )

                    val created = catalog.createCustomExercise(
                        CreateCustomExerciseDraft(
                            name = "  Свой наклонный жим  ",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            primaryMovement = MovementSelection.Specific(Movement.INCLINE_PRESS),
                            properties = initialProperties,
                            baseIsPerSideSet = false,
                            namedVariants = listOf(
                                CreateCustomVariantDraft(
                                    name = "  С паузой  ",
                                    isPerSideSet = false,
                                    overrides = VariantOverrides.ALL_INHERITED,
                                ),
                                CreateCustomVariantDraft(
                                    name = "Одной рукой",
                                    isPerSideSet = true,
                                    overrides = VariantOverrides(
                                        muscles = VariantPropertyOverride.Overridden(
                                            MuscleMarkup(
                                                primary = setOf(MuscleId.PECTORALIS_MAJOR),
                                                assisting = setOf(MuscleId.CORE),
                                                chestAccents = setOf(ChestAccent.MIDDLE),
                                            ),
                                        ),
                                        additionalMovements = VariantPropertyOverride.Cleared,
                                        additionalEquipment = VariantPropertyOverride.Overridden(
                                            setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.OPTIONAL)),
                                        ),
                                        difficulty = VariantPropertyOverride.Overridden(TechniqueDifficulty.ADVANCED),
                                        technique = VariantPropertyOverride.Cleared,
                                    ),
                                ),
                            ),
                        ),
                    )

                    assertEquals("Свой наклонный жим", created.name)
                    assertEquals("Жми под углом 30 градусов.", created.properties.technique)

                    val allObserved = catalog.exercises.first()
                    assertEquals(allObserved.sortedWith(exerciseComparator), allObserved)
                    val loaded = catalog.findExercise(created.id) as Exercise.Custom
                    assertEquals(created, loaded)
                    assertEquals(created, catalog.observeExercise(created.id).first())

                    assertEquals(2, loaded.namedVariants.size)
                    val pause = loaded.resolveVariant(loaded.namedVariants[0].id)!!
                    assertEquals("С паузой", pause.variantName)
                    assertEquals(initialProperties.muscles, pause.muscles)
                    assertEquals(initialProperties.additionalMovements, pause.movementClassification.additional)
                    assertEquals(initialProperties.additionalEquipment, pause.additionalEquipment)
                    assertEquals(TechniqueDifficulty.INTERMEDIATE, pause.difficulty)
                    assertEquals("Жми под углом 30 градусов.", pause.technique)

                    val unilateral = loaded.resolveVariant(loaded.namedVariants[1].id)!!
                    assertTrue(unilateral.isPerSideSet)
                    assertEquals(setOf(ChestAccent.MIDDLE), unilateral.muscles.chestAccents)
                    assertEquals(emptySet<MovementSelection>(), unilateral.movementClassification.additional)
                    assertEquals(
                        setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.OPTIONAL)),
                        unilateral.additionalEquipment,
                    )
                    assertEquals(TechniqueDifficulty.ADVANCED, unilateral.difficulty)
                    assertNull(unilateral.technique)

                    // Individual variant CRUD + duplicate name rejection
                    val duplicateResult = catalog.createCustomVariant(
                        exerciseId = created.id,
                        draft = CreateCustomVariantDraft(name = " с паузой "),
                    )
                    assertEquals(SaveCustomVariantResult.DuplicateName, duplicateResult)

                    val addedVariantResult = catalog.createCustomVariant(
                        exerciseId = created.id,
                        draft = CreateCustomVariantDraft(
                            name = "Без разметки",
                            overrides = VariantOverrides(
                                muscles = VariantPropertyOverride.Cleared,
                                difficulty = VariantPropertyOverride.Cleared,
                            ),
                        ),
                    )
                    assertTrue(addedVariantResult is SaveCustomVariantResult.Saved)
                    val addedVariant = (addedVariantResult as SaveCustomVariantResult.Saved).variant

                    val updatedVariantResult = catalog.updateCustomVariant(
                        exerciseId = created.id,
                        variant = addedVariant.copy(
                            name = "Обновлённый вариант",
                            isPerSideSet = true,
                        ),
                    )
                    assertTrue(updatedVariantResult is SaveCustomVariantResult.Saved)

                    val afterVariantOps = catalog.findExercise(created.id) as Exercise.Custom
                    assertEquals(
                        listOf("С паузой", "Одной рукой", "Обновлённый вариант"),
                        afterVariantOps.namedVariants.map { it.name },
                    )
                    assertTrue(afterVariantOps.resolveVariant(addedVariant.id)!!.isPerSideSet)
                    assertEquals(MuscleMarkup.EMPTY, afterVariantOps.resolveVariant(addedVariant.id)!!.muscles)
                    assertNull(afterVariantOps.resolveVariant(addedVariant.id)!!.difficulty)

                    // Update custom exercise directly (changing movement to FamilyOnly and weight method)
                    val modified = afterVariantOps.copy(
                        name = "Наклонный жим в Смите",
                        primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.SMITH_MACHINE),
                        weightRecordingMethod = WeightRecordingMethod.MACHINE_LOAD,
                        primaryMovement = MovementSelection.FamilyOnly(MovementFamily.PRESS),
                        baseVariant = afterVariantOps.baseVariant.copy(isPerSideSet = true),
                    )
                    val updateResult = catalog.updateCustomExercise(modified)
                    assertTrue(updateResult is UpdateExerciseResult.Updated)
                    val reloadedAfterUpdate = catalog.findExercise(created.id) as Exercise.Custom
                    assertEquals("Наклонный жим в Смите", reloadedAfterUpdate.name)
                    assertEquals(PrimaryEquipment.Specific(EquipmentKind.SMITH_MACHINE), reloadedAfterUpdate.primaryEquipment)
                    assertEquals(WeightRecordingMethod.MACHINE_LOAD, reloadedAfterUpdate.weightRecordingMethod)
                    assertEquals(MovementSelection.FamilyOnly(MovementFamily.PRESS), reloadedAfterUpdate.primaryMovement)
                    assertTrue(reloadedAfterUpdate.baseVariant.isPerSideSet)

                    // Delete variant then delete custom exercise
                    val deletedVariant = catalog.deleteCustomVariant(created.id, addedVariant.id)
                    assertTrue(deletedVariant is DeleteCustomVariantResult.Deleted)
                    assertEquals(2, (catalog.findExercise(created.id) as Exercise.Custom).namedVariants.size)

                    assertEquals(DeleteCustomExerciseResult.Deleted, catalog.deleteCustom(created.id))
                    assertNull(catalog.findExercise(created.id))
                    assertEquals(0, database.customExercises().variantsForExercise(created.id).size)
                }
            }
        }
    }

    @Test
    fun updateCustomExerciseEnforcesTypeLockAndRenamesProgramsWithoutAlteringWorkouts() {
        runBlocking {
            withTimeout(10_000) {
                withInMemoryDatabase { database ->
                    val catalog = RoomExerciseCatalogRepository(database)
                    val programs = RoomProgramsRepository(database)
                    val workouts = RoomWorkoutsRepository(database)

                    val created = catalog.createCustomExercise(
                        CreateCustomExerciseDraft(
                            name = "Тяга одной гантелью",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
                            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            baseIsPerSideSet = true,
                        ),
                    )

                    val legacy = catalog.allExercises.first().single { it.id == created.id }
                    programs.saveProgram(
                        TrainingProgram(
                            id = 0,
                            name = "Спина",
                            days = listOf(TrainingDay(0, "День 1", listOf(trainingExercise(legacy)))),
                        ),
                    )
                    val savedProgram = requireNotNull(programs.homeProgram.first())
                    val sessionId = requireNotNull(workouts.startWorkout(savedProgram.days.single().id))

                    // Type locked when used in program/workout
                    assertEquals(
                        UpdateExerciseResult.TypeLocked,
                        catalog.updateCustomExercise(
                            created.copy(
                                type = ExerciseType.REPS,
                                weightRecordingMethod = null,
                            ),
                        ),
                    )

                    // Renaming updates program day, preserves active workout snapshot
                    val renamed = catalog.updateCustomExercise(created.copy(name = "Тяга гантели к поясу (новая)"))
                    assertTrue(renamed is UpdateExerciseResult.Updated)
                    assertEquals(
                        "Тяга гантели к поясу (новая)",
                        programs.observeProgram(savedProgram.id).first()!!.days.single().exercises.single().name,
                    )
                    assertEquals(
                        "Тяга одной гантелью",
                        workouts.observeWorkout(sessionId).first()!!.exercises.single().name,
                    )
                }
            }
        }
    }

    @Test
    fun saveAndResetPersonalOverridesOnBuiltInExercisesAndVariantsReturnsEffectiveStateInMemory() {
        runBlocking {
            withTimeout(10_000) {
                withInMemoryDatabase { database ->
                    val closeGripId = "barbell-bench-press:close-grip"
                    val builtInTemplate = Exercise.BuiltIn(
                        id = "barbell-bench-press",
                        name = "Жим штанги лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                        primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                        defaultProperties = ExerciseOverridableProperties(
                            muscles = MuscleMarkup(
                                primary = setOf(MuscleId.PECTORALIS_MAJOR),
                                assisting = setOf(MuscleId.TRICEPS, MuscleId.DELTOID_ANTERIOR),
                                chestAccents = setOf(ChestAccent.MIDDLE),
                            ),
                            additionalMovements = setOf(MovementSelection.Specific(Movement.SHOULDER_HORIZONTAL_ADDUCTION)),
                            additionalEquipment = setOf(
                                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                                AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.REQUIRED),
                            ),
                            difficulty = TechniqueDifficulty.INTERMEDIATE,
                            technique = "Базовая техника жима.",
                        ),
                        namedVariants = listOf(
                            ExerciseVariant.Named.BuiltIn(
                                id = closeGripId,
                                name = "Узкий хват",
                                defaultOverrides = VariantOverrides(
                                    muscles = VariantPropertyOverride.Overridden(
                                        MuscleMarkup(
                                            primary = setOf(MuscleId.TRICEPS),
                                            assisting = setOf(MuscleId.PECTORALIS_MAJOR),
                                        ),
                                    ),
                                    technique = VariantPropertyOverride.Overridden("Хват на ширине плеч."),
                                ),
                            ),
                        ),
                    )
                    val catalog = RoomExerciseCatalogRepository(
                        database = database,
                        builtInTemplates = listOf(builtInTemplate),
                    )

                    // Save exercise-level personal overrides
                    val exerciseOverrides = ExercisePersonalOverrides(
                        muscles = PersonalPropertyOverride.Overridden(
                            MuscleMarkup(
                                primary = setOf(MuscleId.PECTORALIS_MAJOR_CLAVICULAR),
                                assisting = setOf(MuscleId.TRICEPS),
                                chestAccents = setOf(ChestAccent.UPPER),
                            ),
                        ),
                        additionalMovements = PersonalPropertyOverride.Cleared,
                        additionalEquipment = PersonalPropertyOverride.Overridden(
                            setOf(
                                AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                                AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
                            ),
                        ),
                        difficulty = PersonalPropertyOverride.Cleared,
                        technique = PersonalPropertyOverride.Overridden("  Моя личная техника жима  "),
                    )
                    val savedExResult = catalog.saveBuiltInExerciseOverrides(builtInTemplate.id, exerciseOverrides)
                    assertTrue(savedExResult is BuiltInOverrideResult.Updated)
                    val updatedEx = (savedExResult as BuiltInOverrideResult.Updated).exercise

                    val effectiveBase = updatedEx.resolveBaseVariant()
                    assertEquals(setOf(ChestAccent.UPPER), effectiveBase.muscles.chestAccents)
                    assertEquals(emptySet<MovementSelection>(), effectiveBase.movementClassification.additional)
                    assertEquals(
                        setOf(
                            AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                            AdditionalEquipment(EquipmentKind.LIFTING_BELT, EquipmentRequirement.OPTIONAL),
                        ),
                        effectiveBase.additionalEquipment,
                    )
                    assertNull(effectiveBase.difficulty)
                    assertEquals("Моя личная техника жима", effectiveBase.technique)
                    assertEquals(
                        "Моя личная техника жима",
                        catalog.allExercises.first().single { it.id == builtInTemplate.id }.technique,
                    )

                    // Also attach a custom named variant to the built-in exercise
                    val customVariantResult = catalog.createCustomVariant(
                        builtInTemplate.id,
                        CreateCustomVariantDraft(
                            name = "С паузой на груди",
                            overrides = VariantOverrides(
                                difficulty = VariantPropertyOverride.Overridden(TechniqueDifficulty.ADVANCED),
                            ),
                        ),
                    )
                    assertTrue(customVariantResult is SaveCustomVariantResult.Saved)

                    // Save variant-level personal overrides on the built-in named variant
                    val savedVarResult = catalog.saveBuiltInVariantOverrides(
                        exerciseId = builtInTemplate.id,
                        variantId = closeGripId,
                        overrides = VariantPersonalOverrides(
                            muscles = VariantPropertyOverride.Inherited,
                            additionalEquipment = VariantPropertyOverride.Overridden(
                                setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                            ),
                            technique = VariantPropertyOverride.Cleared,
                        ),
                    )
                    assertTrue(savedVarResult is BuiltInOverrideResult.Updated)
                    val updatedWithVariant = (savedVarResult as BuiltInOverrideResult.Updated).exercise
                    val closeGripEffective = updatedWithVariant.resolveVariant(closeGripId)!!
                    // Inherits exercise-level personal muscles (UPPER chest accent) instead of built-in variant's TRICEPS
                    assertEquals(setOf(ChestAccent.UPPER), closeGripEffective.muscles.chestAccents)
                    assertEquals(
                        setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                        closeGripEffective.additionalEquipment,
                    )
                    assertNull(closeGripEffective.technique)

                    // Reload from Room to verify persistence
                    val reloaded = catalog.findExercise(builtInTemplate.id) as Exercise.BuiltIn
                    assertEquals(updatedWithVariant, reloaded)
                    assertEquals(updatedWithVariant, catalog.observeExercise(builtInTemplate.id).first())

                    // Reset only built-in variant personal overrides -> restores built-in variant defaults while keeping exercise overrides
                    val afterVariantReset = (catalog.resetBuiltInVariantOverrides(builtInTemplate.id, closeGripId) as BuiltInOverrideResult.Updated).exercise
                    val resetCloseGrip = afterVariantReset.resolveVariant(closeGripId)!!
                    assertEquals(setOf(MuscleId.TRICEPS), resetCloseGrip.muscles.primary)
                    assertEquals("Хват на ширине плеч.", resetCloseGrip.technique)
                    assertEquals("Моя личная техника жима", afterVariantReset.resolveBaseVariant().technique)
                    assertEquals(0, database.customExercises().builtInVariantOverridesForExercise(builtInTemplate.id).size)

                    // Reset only exercise-level overrides
                    val afterExReset = (catalog.resetBuiltInExerciseOverrides(builtInTemplate.id) as BuiltInOverrideResult.Updated).exercise
                    assertEquals("Базовая техника жима.", afterExReset.resolveBaseVariant().technique)
                    assertEquals(TechniqueDifficulty.INTERMEDIATE, afterExReset.resolveBaseVariant().difficulty)
                    assertNull(database.customExercises().findBuiltInExerciseOverride(builtInTemplate.id))

                    // Re-apply both, then resetAllBuiltInOverrides -> clears both while preserving custom named variant
                    catalog.saveBuiltInExerciseOverrides(builtInTemplate.id, exerciseOverrides)
                    catalog.saveBuiltInVariantOverrides(
                        builtInTemplate.id,
                        closeGripId,
                        VariantPersonalOverrides(technique = VariantPropertyOverride.Cleared),
                    )
                    val afterResetAll = (catalog.resetAllBuiltInOverrides(builtInTemplate.id) as BuiltInOverrideResult.Updated).exercise
                    assertEquals(ExercisePersonalOverrides.NONE, afterResetAll.personalOverrides)
                    assertEquals("Хват на ширине плеч.", afterResetAll.resolveVariant(closeGripId)!!.technique)
                    assertEquals(2, afterResetAll.namedVariants.size)
                    assertNull(database.customExercises().findBuiltInExerciseOverride(builtInTemplate.id))
                    assertEquals(0, database.customExercises().builtInVariantOverridesForExercise(builtInTemplate.id).size)

                    // Missing IDs return NotFound
                    assertEquals(
                        BuiltInOverrideResult.NotFound,
                        catalog.saveBuiltInExerciseOverrides("unknown", exerciseOverrides),
                    )
                    assertEquals(
                        BuiltInOverrideResult.NotFound,
                        catalog.saveBuiltInVariantOverrides(builtInTemplate.id, "unknown-var", VariantPersonalOverrides.NONE),
                    )
                }
            }
        }
    }

    @Test
    fun fillingUnspecifiedPrimaryEquipmentExcludesItFromExerciseAndAllVariantsInOneTransaction() {
        runBlocking {
            withTimeout(10_000) {
                withInMemoryDatabase { database ->
                    val catalog = RoomExerciseCatalogRepository(database)
                    val weighted = catalog.createCustomExercise(
                        CreateCustomExerciseDraft(
                            name = "Свободный жим",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            primaryEquipment = PrimaryEquipment.Unspecified,
                            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            properties = ExerciseOverridableProperties(
                                additionalEquipment = setOf(
                                    AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED),
                                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                                ),
                            ),
                            namedVariants = listOf(
                                CreateCustomVariantDraft(
                                    name = "Наследуемый",
                                    overrides = VariantOverrides(additionalEquipment = VariantPropertyOverride.Inherited),
                                ),
                                CreateCustomVariantDraft(
                                    name = "Со стойкой",
                                    overrides = VariantOverrides(
                                        additionalEquipment = VariantPropertyOverride.Overridden(
                                            setOf(
                                                AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED),
                                                AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.OPTIONAL),
                                            ),
                                        ),
                                    ),
                                ),
                                CreateCustomVariantDraft(
                                    name = "Только штанга",
                                    overrides = VariantOverrides(
                                        additionalEquipment = VariantPropertyOverride.Overridden(
                                            setOf(AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED)),
                                        ),
                                    ),
                                ),
                                CreateCustomVariantDraft(
                                    name = "Очищенный",
                                    overrides = VariantOverrides(additionalEquipment = VariantPropertyOverride.Cleared),
                                ),
                            ),
                        ),
                    )

                    // Invalid primary equipment for WEIGHT_AND_REPS rejects without partial mutation
                    var rejected = false
                    try {
                        catalog.updateCustomPrimaryEquipment(
                            exerciseId = weighted.id,
                            primaryEquipment = PrimaryEquipment.EquipmentFree,
                        )
                    } catch (_: IllegalArgumentException) {
                        rejected = true
                    }
                    assertTrue(rejected)
                    assertEquals(PrimaryEquipment.Unspecified, (catalog.findExercise(weighted.id) as Exercise.Custom).primaryEquipment)

                    val updatedResult = catalog.updateCustomPrimaryEquipment(
                        exerciseId = weighted.id,
                        primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
                    )
                    assertTrue(updatedResult is UpdateExerciseResult.Updated)

                    val reloaded = catalog.findExercise(weighted.id) as Exercise.Custom
                    assertEquals(PrimaryEquipment.Specific(EquipmentKind.BARBELL), reloaded.primaryEquipment)
                    assertEquals(
                        setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                        reloaded.properties.additionalEquipment,
                    )

                    val vInherit = reloaded.namedVariants[0]
                    assertEquals(VariantPropertyOverride.Inherited, vInherit.overrides.additionalEquipment)
                    assertEquals(
                        setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                        reloaded.resolveVariant(vInherit.id)!!.additionalEquipment,
                    )

                    val vMixed = reloaded.namedVariants[1]
                    assertEquals(
                        VariantPropertyOverride.Overridden(
                            setOf(AdditionalEquipment(EquipmentKind.RACK, EquipmentRequirement.OPTIONAL)),
                        ),
                        vMixed.overrides.additionalEquipment,
                    )

                    val vOnlyBarbell = reloaded.namedVariants[2]
                    assertEquals(VariantPropertyOverride.Cleared, vOnlyBarbell.overrides.additionalEquipment)
                    assertEquals(emptySet<AdditionalEquipment>(), reloaded.resolveVariant(vOnlyBarbell.id)!!.additionalEquipment)

                    val vCleared = reloaded.namedVariants[3]
                    assertEquals(VariantPropertyOverride.Cleared, vCleared.overrides.additionalEquipment)

                    // REPS exercise filled with EquipmentFree clears additionalEquipment on exercise and overridden variants
                    val reps = catalog.createCustomExercise(
                        CreateCustomExerciseDraft(
                            name = "Свои отжимания",
                            type = ExerciseType.REPS,
                            primaryEquipment = PrimaryEquipment.Unspecified,
                            properties = ExerciseOverridableProperties(
                                additionalEquipment = setOf(
                                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.OPTIONAL),
                                ),
                            ),
                            namedVariants = listOf(
                                CreateCustomVariantDraft(
                                    name = "От скамьи",
                                    overrides = VariantOverrides(
                                        additionalEquipment = VariantPropertyOverride.Overridden(
                                            setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )
                    val freeUpdated = catalog.updateCustomPrimaryEquipment(reps.id, PrimaryEquipment.EquipmentFree)
                    assertTrue(freeUpdated is UpdateExerciseResult.Updated)
                    val reloadedReps = catalog.findExercise(reps.id) as Exercise.Custom
                    assertEquals(emptySet<AdditionalEquipment>(), reloadedReps.properties.additionalEquipment)
                    assertEquals(
                        VariantPropertyOverride.Cleared,
                        reloadedReps.namedVariants.single().overrides.additionalEquipment,
                    )

                    assertEquals(
                        UpdateExerciseResult.NotFound,
                        catalog.updateCustomPrimaryEquipment("custom:missing", PrimaryEquipment.EquipmentFree),
                    )
                }
            }
        }
    }

    @Test
    fun legacyUpdateCustomPreservesSpecificPrimaryEquipmentWhenStillSelected() {
        runBlocking {
            withTimeout(10_000) {
                withInMemoryDatabase { database ->
                    val catalog = RoomExerciseCatalogRepository(database)
                    val created = catalog.createCustomExercise(
                        CreateCustomExerciseDraft(
                            name = "Гоблет присед свой",
                            type = ExerciseType.WEIGHT_AND_REPS,
                            primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
                            weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                            properties = ExerciseOverridableProperties(
                                additionalEquipment = setOf(
                                    AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                                ),
                            ),
                        ),
                    )

                    val legacy = created.toLegacyCatalogExercise()
                    val preservedResult = catalog.updateCustom(
                        legacy.copy(
                            name = "Гоблет присед обновлённый",
                            equipment = setOf(Equipment.DUMBBELLS, Equipment.BENCH),
                        ),
                    )
                    assertTrue(preservedResult is UpdateCustomExerciseResult.Updated)

                    val reloadedPreserved = catalog.findExercise(created.id) as Exercise.Custom
                    assertEquals("Гоблет присед обновлённый", reloadedPreserved.name)
                    assertEquals(
                        PrimaryEquipment.Specific(EquipmentKind.DUMBBELLS),
                        reloadedPreserved.primaryEquipment,
                    )
                    assertEquals(WeightRecordingMethod.TOTAL_WEIGHT, reloadedPreserved.weightRecordingMethod)
                    assertEquals(
                        setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                        reloadedPreserved.properties.additionalEquipment,
                    )

                    val replacedEquipmentResult = catalog.updateCustom(
                        legacy.copy(
                            name = "Гоблет присед обновлённый",
                            equipment = setOf(Equipment.BARBELL, Equipment.BENCH),
                        ),
                    )
                    assertTrue(replacedEquipmentResult is UpdateCustomExerciseResult.Updated)

                    val reloadedDropped = catalog.findExercise(created.id) as Exercise.Custom
                    assertEquals(PrimaryEquipment.Unspecified, reloadedDropped.primaryEquipment)
                    assertEquals(
                        setOf(
                            AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED),
                            AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                        ),
                        reloadedDropped.properties.additionalEquipment,
                    )
                }
            }
        }
    }

    @Test
    fun renamingCustomVariantUpdatesProgramsButNotHistoryOrActiveWorkout() {
        withInMemoryDatabase { database ->
            runBlocking {
                withTimeout(10_000) {
                    val catalog = RoomExerciseCatalogRepository(database)
                    val programs = RoomProgramsRepository(database)
                    val workouts = RoomWorkoutsRepository(database)

                    val created = catalog.createCustomExercise(
                        CreateCustomExerciseDraft(
                            name = "Жим гантелей",
                            type = ExerciseType.WEIGHT_AND_REPS,
                        ),
                    )
                    val variant = (catalog.createCustomVariant(
                        created.id,
                        CreateCustomVariantDraft(name = "Нейтральный хват"),
                    ) as SaveCustomVariantResult.Saved).variant

                    programs.saveProgram(
                        TrainingProgram(
                            id = 0,
                            name = "Верх",
                            days = listOf(
                                TrainingDay(
                                    id = 0,
                                    name = "День 1",
                                    exercises = listOf(
                                        TrainingExercise(
                                            id = 0,
                                            name = "Жим гантелей — Нейтральный хват",
                                            recommendedSets = 3,
                                            goal = null,
                                            catalogExerciseId = created.id,
                                            catalogVariantId = variant.id,
                                            type = ExerciseType.WEIGHT_AND_REPS,
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )
                    val savedProgram = requireNotNull(programs.homeProgram.first())
                    val dayId = savedProgram.days.single().id

                    // Create a finished workout in history
                    val historyWorkoutId = requireNotNull(workouts.startWorkout(dayId))
                    val historyExercise = requireNotNull(workouts.observeWorkout(historyWorkoutId).first())
                        .exercises.single()
                    workouts.logSet(historyWorkoutId, historyExercise, LoggedSet(id = 0, position = 1, result = SetResult.WeightAndReps(20.0, 10)))
                    workouts.finishWorkout(historyWorkoutId)

                    // Create an in-progress workout
                    val activeWorkoutId = requireNotNull(workouts.startWorkout(dayId))

                    // Rename the custom variant
                    val renamedResult = catalog.updateCustomVariant(
                        created.id,
                        variant.copy(name = "Молотковый хват"),
                    )
                    assertTrue(renamedResult is SaveCustomVariantResult.Saved)

                    // Program reference is updated
                    val updatedProgram = requireNotNull(programs.observeProgram(savedProgram.id).first())
                    assertEquals(
                        "Жим гантелей — Молотковый хват",
                        updatedProgram.days.single().exercises.single().name,
                    )

                    // History snapshot is unchanged
                    val historySession = requireNotNull(workouts.observeWorkout(historyWorkoutId).first())
                    assertEquals(
                        "Жим гантелей — Нейтральный хват",
                        historySession.exercises.single().name,
                    )

                    // In-progress workout snapshot is unchanged
                    val activeSession = requireNotNull(workouts.observeWorkout(activeWorkoutId).first())
                    assertEquals(
                        "Жим гантелей — Нейтральный хват",
                        activeSession.exercises.single().name,
                    )
                }
            }
        }
    }

    @Test
    fun variantPerSideIsEditableUntilUsedInProgramOrHistory() {
        withInMemoryDatabase { database ->
            runBlocking {
                withTimeout(10_000) {
                    val catalog = RoomExerciseCatalogRepository(database)
                    val programs = RoomProgramsRepository(database)
                    val workouts = RoomWorkoutsRepository(database)

                    val created = catalog.createCustomExercise(
                        CreateCustomExerciseDraft(
                            name = "Тяга гантели",
                            type = ExerciseType.WEIGHT_AND_REPS,
                        ),
                    )
                    val variant = (catalog.createCustomVariant(
                        created.id,
                        CreateCustomVariantDraft(name = "Одной рукой", isPerSideSet = false),
                    ) as SaveCustomVariantResult.Saved).variant

                    // Unused variant: freely editable
                    assertFalse(catalog.variantUsage(variant.id).isPerSideLocked)
                    val toggled = catalog.updateCustomVariant(created.id, variant.copy(isPerSideSet = true))
                    assertTrue(toggled is SaveCustomVariantResult.Saved)
                    val updatedVariant = (toggled as SaveCustomVariantResult.Saved).variant
                    assertTrue(updatedVariant.isPerSideSet)

                    // Add to program -> locked
                    programs.saveProgram(
                        TrainingProgram(
                            id = 0,
                            name = "Спина",
                            days = listOf(
                                TrainingDay(
                                    id = 0,
                                    name = "День 1",
                                    exercises = listOf(
                                        TrainingExercise(
                                            id = 0,
                                            name = "Тяга гантели — Одной рукой",
                                            recommendedSets = 3,
                                            goal = null,
                                            catalogExerciseId = created.id,
                                            catalogVariantId = updatedVariant.id,
                                            type = ExerciseType.WEIGHT_AND_REPS,
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )
                    val savedProgram = requireNotNull(programs.homeProgram.first())
                    assertTrue(catalog.variantUsage(updatedVariant.id).isPerSideLocked)
                    assertEquals(
                        SaveCustomVariantResult.PerSideLocked,
                        catalog.updateCustomVariant(created.id, updatedVariant.copy(isPerSideSet = false)),
                    )

                    // Log in history, then delete program -> still locked by history
                    val dayId = savedProgram.days.single().id
                    val workoutId = requireNotNull(workouts.startWorkout(dayId))
                    val workoutExercise = requireNotNull(workouts.observeWorkout(workoutId).first())
                        .exercises.single()
                    workouts.logSet(workoutId, workoutExercise, LoggedSet(id = 0, position = 1, result = SetResult.WeightAndReps(24.0, 8)))
                    workouts.finishWorkout(workoutId)
                    programs.saveProgram(
                        savedProgram.copy(
                            days = listOf(
                                savedProgram.days.single().copy(
                                    exercises = listOf(
                                        TrainingExercise(
                                            id = 0,
                                            name = "Планка",
                                            recommendedSets = 3,
                                            goal = null,
                                            catalogExerciseId = null,
                                            catalogVariantId = null,
                                            type = ExerciseType.DURATION,
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    )

                    val usageAfterDelete = catalog.variantUsage(updatedVariant.id)
                    assertFalse(usageAfterDelete.usedInPrograms)
                    assertTrue(usageAfterDelete.usedInHistory)
                    assertTrue(usageAfterDelete.isPerSideLocked)
                    assertEquals(
                        SaveCustomVariantResult.PerSideLocked,
                        catalog.updateCustomVariant(created.id, updatedVariant.copy(isPerSideSet = false)),
                    )
                }
            }
        }
    }

    private inline fun <T> withInMemoryDatabase(test: (FittyDatabase) -> T): T {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, FittyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            return test(database)
        } finally {
            database.close()
        }
    }

    private inline fun <T> withConfiguredDatabase(context: Context, name: String, test: (FittyDatabase) -> T): T {
        val database = FittyDatabase.configureBuilder(
            Room.databaseBuilder(context, FittyDatabase::class.java, name),
        ).build()
        try {
            return test(database)
        } finally {
            database.close()
        }
    }

    private inline fun <T> withDatabase(context: Context, name: String, test: (FittyDatabase) -> T): T {
        val database = Room.databaseBuilder(context, FittyDatabase::class.java, name).build()
        try {
            return test(database)
        } finally {
            database.close()
        }
    }

    private fun trainingExercise(exercise: CatalogExercise) = TrainingExercise(
        id = 0,
        name = exercise.name,
        recommendedSets = null,
        goal = null,
        catalogExerciseId = exercise.id,
        type = exercise.type,
    )
}
