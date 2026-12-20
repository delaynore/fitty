package com.delaynore.fitty.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.delaynore.fitty.MigrationTest
import com.delaynore.fitty.data.exercises.CreateCustomExerciseDraft
import com.delaynore.fitty.data.exercises.CreateCustomVariantDraft
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.RoomExerciseCatalogRepository
import com.delaynore.fitty.data.exercises.TechniqueDifficulty
import com.delaynore.fitty.data.exercises.UpdateExerciseResult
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
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.PersonalPropertyOverride
import com.delaynore.fitty.domain.PrimaryEquipment
import com.delaynore.fitty.domain.VariantOverrides
import com.delaynore.fitty.domain.VariantPropertyOverride
import com.delaynore.fitty.domain.WeightRecordingMethod
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FittyDatabaseMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        FittyDatabase::class.java,
    )

    @After
    fun deleteDatabase() {
        context.deleteDatabase(databaseName)
    }

    @Test
    @MigrationTest
    fun legacyVersionsOneThroughTwelveValidateAndUpgradeToThirteenWithOneTimeReset() = runBlocking {
        helper.createDatabase(databaseName, 1).let { database ->
            try { insertVersionOneRecords(database) } finally { database.close() }
        }

        for (targetVersion in 2..12) {
            helper.runMigrationsAndValidate(databaseName, targetVersion, true, *migrations)
        }

        withOpenDatabase { database ->
            assertEquals(0, database.rowCount("training_programs"))
            assertEquals(0, database.rowCount("training_days"))
            assertEquals(0, database.rowCount("training_exercises"))
            assertEquals(0, database.rowCount("home_program"))
            assertEquals(0, database.rowCount("workout_sessions"))
            assertEquals(0, database.rowCount("workout_exercises"))
            assertEquals(0, database.rowCount("logged_sets"))
            assertEquals(0, database.rowCount("custom_exercises"))
            assertEquals(0, database.rowCount("custom_exercise_variants"))
            assertEquals(0, database.rowCount("built_in_exercise_overrides"))
            assertEquals(0, database.rowCount("built_in_variant_overrides"))
            assertNull(RoomProgramsRepository(database).homeProgram.first())
            assertTrue(RoomWorkoutsRepository(database).history.first().isEmpty())
            assertTrue(RoomExerciseCatalogRepository(database).exercises.first().none { it.isCustom })
        }
    }

    @Test
    @MigrationTest
    fun migrationTwelveToThirteenResetsLocalDataOnceAndSupportsNewModelOperations() = runBlocking {
        helper.createDatabase(databaseName, 12).let { database ->
            try {
                database.execSQL("INSERT INTO training_programs (name, id) VALUES ('Legacy Strength', 1)")
                database.execSQL("INSERT INTO training_days (programId, name, id, position) VALUES (1, 'Day A', 10, 0)")
                database.execSQL(
                    "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedRepetitions, catalogExerciseId, type, id) " +
                        "VALUES (10, 'Bench', 3, 8, 'barbell-bench-press', 'WEIGHT_AND_REPS', 100)",
                )
                database.execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
                database.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId) " +
                        "VALUES ('Legacy Strength', 'Day A', 1000, 2000, 200, 1)",
                )
                database.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, catalogExerciseId, type, hasEverLoggedSet, id) " +
                        "VALUES (200, 0, 'Bench', 3, 8, 'barbell-bench-press', 'WEIGHT_AND_REPS', 1, 300)",
                )
                database.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (300, 1, 80, 5, 400)")
                database.execSQL(
                    "INSERT INTO custom_exercises (id, name, type, equipment, primaryMuscle, assistingMuscles, difficulty, technique) " +
                        "VALUES ('custom:legacy', 'Legacy Press', 'WEIGHT_AND_REPS', 'BARBELL', 'CHEST', 'TRICEPS', 'INTERMEDIATE', 'Legacy note')",
                )
            } finally {
                database.close()
            }
        }

        val createdExerciseId = withOpenDatabase { database ->
            assertEquals(0, database.rowCount("training_programs"))
            assertEquals(0, database.rowCount("workout_sessions"))
            assertEquals(0, database.rowCount("custom_exercises"))

            val catalog = RoomExerciseCatalogRepository(database)
            assertFalse(catalog.exercises.first().any { it.id == "custom:legacy" })

            val created = catalog.createCustomExercise(
                CreateCustomExerciseDraft(
                    name = "Новый жим",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    primaryEquipment = PrimaryEquipment.Unspecified,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                    primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                    properties = ExerciseOverridableProperties(
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.PECTORALIS_MAJOR),
                            chestAccents = setOf(ChestAccent.MIDDLE),
                        ),
                        additionalEquipment = setOf(
                            AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED),
                            AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED),
                        ),
                        difficulty = TechniqueDifficulty.INTERMEDIATE,
                        technique = "Контролируй опускание.",
                    ),
                    namedVariants = listOf(
                        CreateCustomVariantDraft(
                            name = "С паузой",
                            overrides = VariantOverrides(
                                additionalEquipment = VariantPropertyOverride.Overridden(
                                    setOf(AdditionalEquipment(EquipmentKind.BARBELL, EquipmentRequirement.REQUIRED)),
                                ),
                            ),
                        ),
                    ),
                ),
            )
            val updated = catalog.updateCustomPrimaryEquipment(
                exerciseId = created.id,
                primaryEquipment = PrimaryEquipment.Specific(EquipmentKind.BARBELL),
            )
            assertTrue(updated is UpdateExerciseResult.Updated)

            catalog.saveBuiltInExerciseOverrides(
                exerciseId = "barbell-bench-press",
                overrides = ExercisePersonalOverrides(
                    technique = PersonalPropertyOverride.Overridden("Личная заметка"),
                ),
            )

            val programs = RoomProgramsRepository(database)
            programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Новая программа",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "День 1",
                            exercises = listOf(
                                TrainingExercise(
                                    id = 0,
                                    name = created.name,
                                    recommendedSets = 3,
                                    goal = null,
                                    catalogExerciseId = created.id,
                                    type = created.type,
                                ),
                            ),
                        ),
                    ),
                ),
            )
            val savedProgram = requireNotNull(programs.homeProgram.first())
            val workouts = RoomWorkoutsRepository(database)
            val workoutId = requireNotNull(workouts.startWorkout(savedProgram.days.single().id))
            val workout = requireNotNull(workouts.observeWorkout(workoutId).first())
            assertTrue(workouts.logSet(workoutId, workout.exercises.single(), LoggedSet(1, SetResult.WeightAndReps(60.0, 8))))
            assertTrue(workouts.finishWorkout(workoutId))

            created.id
        }

        // Reopening v13 database preserves all newly created data (one-time reset only).
        withOpenDatabase { database ->
            val catalog = RoomExerciseCatalogRepository(database)
            val reopened = catalog.findExercise(createdExerciseId) as Exercise.Custom
            assertEquals(PrimaryEquipment.Specific(EquipmentKind.BARBELL), reopened.primaryEquipment)
            assertEquals(
                setOf(AdditionalEquipment(EquipmentKind.BENCH, EquipmentRequirement.REQUIRED)),
                reopened.properties.additionalEquipment,
            )
            assertEquals(
                VariantPropertyOverride.Cleared,
                reopened.namedVariants.single().overrides.additionalEquipment,
            )
            val builtIn = catalog.findExercise("barbell-bench-press") as Exercise.BuiltIn
            assertEquals("Личная заметка", builtIn.resolveBaseVariant().technique)
            assertEquals(1, RoomProgramsRepository(database).allPrograms.first().size)
            assertEquals(1, RoomWorkoutsRepository(database).history.first().size)
        }
    }

    @Test
    @MigrationTest
    fun versionThirteenSchemaValidatesAndMigratesToFourteenBackfillingBaseVariants() = runBlocking {
        helper.createDatabase(databaseName, 13).let { db ->
            try {
                db.execSQL("INSERT INTO training_programs (name, id) VALUES ('Силовая', 1)")
                db.execSQL("INSERT INTO training_days (programId, name, id, position) VALUES (1, 'День А', 10, 0)")
                db.execSQL(
                    "INSERT INTO custom_exercises " +
                        "(id, name, type, primaryEquipment, weightRecordingMethod, primaryMovement, " +
                        "primaryMuscles, assistingMuscles, chestAccents, additionalMovements, additionalEquipment, " +
                        "difficulty, technique, baseVariantId, baseVariantIsPerSideSet) " +
                        "VALUES ('custom:my-press', 'Мой жим', 'WEIGHT_AND_REPS', 'SPECIFIC:BARBELL', 'TOTAL_WEIGHT', " +
                        "'HORIZONTAL_PRESS', 'PECTORALIS_MAJOR', '', '', '', '', NULL, NULL, 'custom:my-press:v0', 0)",
                )
                db.execSQL(
                    "INSERT INTO training_exercises (dayId, name, catalogExerciseId, type, id, position) " +
                        "VALUES (10, 'Жим штанги лёжа', 'barbell-bench-press', 'WEIGHT_AND_REPS', 100, 0)",
                )
                db.execSQL(
                    "INSERT INTO training_exercises (dayId, name, catalogExerciseId, type, id, position) " +
                        "VALUES (10, 'Мой жим', 'custom:my-press', 'WEIGHT_AND_REPS', 101, 1)",
                )
                db.execSQL(
                    "INSERT INTO training_exercises (dayId, name, catalogExerciseId, type, id, position) " +
                        "VALUES (10, 'Без привязки', NULL, 'WEIGHT_AND_REPS', 102, 2)",
                )
                db.execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
                db.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId, trainingDayId) " +
                        "VALUES ('Силовая', 'День А', 1000, 2000, 200, 1, 10)",
                )
                db.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId, trainingDayId) " +
                        "VALUES ('Силовая', 'День А', 3000, NULL, 201, 1, 10)",
                )
                db.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, catalogExerciseId, type, hasEverLoggedSet, id) " +
                        "VALUES (200, 0, 'Жим штанги лёжа', 'barbell-bench-press', 'WEIGHT_AND_REPS', 1, 300)",
                )
                db.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, catalogExerciseId, type, hasEverLoggedSet, id, originalCatalogExerciseId, originalName, originalType) " +
                        "VALUES (201, 0, 'Мой жим', 'custom:my-press', 'WEIGHT_AND_REPS', 0, 301, 'barbell-bench-press', 'Жим штанги лёжа', 'WEIGHT_AND_REPS')",
                )
                db.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (300, 1, 80, 5, 400)")
            } finally {
                db.close()
            }
        }

        helper.runMigrationsAndValidate(databaseName, 14, true, *migrations).close()

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val workouts = RoomWorkoutsRepository(database)

            val homeProgram = requireNotNull(programs.homeProgram.first())
            val exercises = homeProgram.days.single().exercises
            assertEquals(3, exercises.size)
            assertEquals("barbell-bench-press:base", exercises[0].catalogVariantId)
            assertEquals("custom:my-press:v0", exercises[1].catalogVariantId)
            assertNull(exercises[2].catalogVariantId)

            val completed = requireNotNull(workouts.observeWorkout(200).first())
            assertEquals("barbell-bench-press:base", completed.exercises.single().catalogVariantId)
            assertEquals(1, completed.exercises.single().sets.size)

            val inProgress = requireNotNull(workouts.observeWorkout(201).first())
            assertEquals("custom:my-press:v0", inProgress.exercises.single().catalogVariantId)
            assertEquals("barbell-bench-press:base", inProgress.exercises.single().originalExercise?.catalogVariantId)
        }
    }

    @MigrationTest
    @Test
    fun migrate14To15AddsArchiveFlagsDefaultingToFalse() = runBlocking {
        helper.createDatabase(databaseName, 14).apply {
            execSQL(
                """
                INSERT INTO custom_exercises (
                    id, name, type, primaryEquipment, weightRecordingMethod, primaryMovement,
                    primaryMuscles, assistingMuscles, chestAccents, additionalMovements,
                    additionalEquipment, difficulty, technique, baseVariantId, baseVariantIsPerSideSet
                ) VALUES (
                    'custom:my-press', 'My Press', 'WEIGHT_AND_REPS', 'UNSPECIFIED', 'TOTAL_WEIGHT', NULL,
                    '', '', '', '', '', NULL, NULL, 'custom:my-press:base', 0
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO custom_exercise_variants (
                    id, exerciseId, position, name, isPerSideSet,
                    musclesState, primaryMuscles, assistingMuscles, chestAccents,
                    additionalMovementsState, additionalMovements,
                    additionalEquipmentState, additionalEquipment,
                    difficultyState, difficulty, techniqueState, technique
                ) VALUES (
                    'custom:my-press:v1', 'custom:my-press', 0, 'Pause', 0,
                    'INHERITED', NULL, NULL, NULL,
                    'INHERITED', NULL, 'INHERITED', NULL,
                    'INHERITED', NULL, 'INHERITED', NULL
                )
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(databaseName, 15, true, FittyDatabase.MIGRATION_14_15).close()

        withOpenDatabase { database ->
            val stored = requireNotNull(database.customExercises().findCustomExercise("custom:my-press"))
            assertEquals(false, stored.exercise.isArchived)
            assertEquals(false, stored.namedVariants.single().isArchived)
        }
    }

    @MigrationTest
    @Test
    fun migrate15To16PreservesProgramsInProgressAndHistoryAndSupportsCalculatorStorage() = runBlocking {
        helper.createDatabase(databaseName, 15).apply {
            execSQL("INSERT INTO training_programs (name, id) VALUES ('Силовая', 1)")
            execSQL("INSERT INTO training_days (programId, name, id, position) VALUES (1, 'День А', 10, 0)")
            execSQL(
                "INSERT INTO training_exercises (dayId, name, catalogExerciseId, catalogVariantId, type, id, position) " +
                    "VALUES (10, 'Жим штанги лёжа', 'barbell-bench-press', 'barbell-bench-press:base', 'WEIGHT_AND_REPS', 100, 0)",
            )
            execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
            execSQL(
                "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId, trainingDayId) " +
                    "VALUES ('Силовая', 'День А', 1000, 2000, 200, 1, 10)",
            )
            execSQL(
                "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId, trainingDayId) " +
                    "VALUES ('Силовая', 'День А', 3000, NULL, 201, 1, 10)",
            )
            execSQL(
                "INSERT INTO workout_exercises (sessionId, position, name, catalogExerciseId, catalogVariantId, type, hasEverLoggedSet, id) " +
                    "VALUES (200, 0, 'Жим штанги лёжа', 'barbell-bench-press', 'barbell-bench-press:base', 'WEIGHT_AND_REPS', 1, 300)",
            )
            execSQL(
                "INSERT INTO workout_exercises (sessionId, position, name, catalogExerciseId, catalogVariantId, type, hasEverLoggedSet, id) " +
                    "VALUES (201, 0, 'Жим штанги лёжа', 'barbell-bench-press', 'barbell-bench-press:base', 'WEIGHT_AND_REPS', 0, 301)",
            )
            execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (300, 1, 80, 5, 400)")
            close()
        }

        helper.runMigrationsAndValidate(databaseName, 16, true, FittyDatabase.MIGRATION_15_16).close()

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val workouts = RoomWorkoutsRepository(database)

            val homeProgram = requireNotNull(programs.homeProgram.first())
            assertEquals("Силовая", homeProgram.name)
            assertEquals(1, homeProgram.days.single().exercises.size)

            val completed = requireNotNull(workouts.observeWorkout(200).first())
            assertEquals(1, completed.exercises.single().sets.size)
            assertNull(completed.exercises.single().snapshot)
            assertNull(completed.exercises.single().sets.single().calculatorBaseKg)
            assertNull(completed.exercises.single().sets.single().calculatorPerSideKg)

            val inProgress = requireNotNull(workouts.observeWorkout(201).first())
            assertEquals("Жим штанги лёжа", inProgress.exercises.single().name)
            assertNull(inProgress.exercises.single().snapshot)

            workouts.saveVariantCalculatorBaseKg("barbell-bench-press:base", 20.0)
            assertEquals(20.0, workouts.variantCalculatorBaseKg("barbell-bench-press:base"))
        }
    }

    @Test
    @MigrationTest
    fun migrationSixteenToSeventeenCreatesBodyMeasurementsTablesAndSeedsFifteenMetrics() = runBlocking {
        helper.createDatabase(databaseName, 16).let { database ->
            try {
                insertSession(database, id = 900, finishedAtMillis = 5_000L)
            } finally {
                database.close()
            }
        }

        helper.runMigrationsAndValidate(databaseName, 17, true, FittyDatabase.MIGRATION_16_17).close()

        withOpenDatabase { database ->
            assertEquals(1, database.rowCount("workout_sessions"))
            assertEquals(15, database.rowCount("body_metrics"))
            assertEquals(0, database.rowCount("body_measurement_entries"))
            assertEquals(0, database.rowCount("body_measurements"))
            assertEquals(0, database.rowCount("body_metric_presets"))
            assertEquals(0, database.rowCount("body_metric_preset_items"))
        }
    }

    private val migrations: Array<Migration>
        get() = (
            FittyDatabase_Impl().createAutoMigrations(
                mapOf(
                    PreserveLegacySetTypes::class to PreserveLegacySetTypes(),
                    PreserveWorkoutReplacementLocks::class to PreserveWorkoutReplacementLocks(),
                    SetDefaultProgressionByExerciseType::class to SetDefaultProgressionByExerciseType(),
                ),
            ) + FittyDatabase.MIGRATION_13_14 + FittyDatabase.MIGRATION_14_15 + FittyDatabase.MIGRATION_15_16 + FittyDatabase.MIGRATION_16_17
            ).toTypedArray()

    private fun openDatabase(): FittyDatabase = FittyDatabase.configureBuilder(
        Room.databaseBuilder(context, FittyDatabase::class.java, databaseName),
    ).build()

    private fun FittyDatabase.rowCount(table: String): Int =
        openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { cursor ->
            check(cursor.moveToFirst())
            cursor.getInt(0)
        }

    private suspend fun <T> withOpenDatabase(block: suspend (FittyDatabase) -> T): T {
        val database = openDatabase()
        return try { block(database) } finally { database.close() }
    }

    private fun insertVersionOneRecords(database: SupportSQLiteDatabase) {
        database.execSQL("INSERT INTO training_programs (name, id) VALUES ('Strength', 1)")
        database.execSQL("INSERT INTO training_days (programId, name, id) VALUES (1, 'Day A', 10)")
        database.execSQL("INSERT INTO training_exercises (dayId, name, id) VALUES (10, 'Bench', 100)")
        database.execSQL("INSERT INTO training_exercises (dayId, name, id) VALUES (10, 'Plank', 101)")
        database.execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
        insertSession(database, id = 200, finishedAtMillis = 2_000)
        insertSession(database, id = 201)
        database.execSQL("INSERT INTO workout_exercises (sessionId, position, name, id) VALUES (200, 0, 'Bench', 300)")
        database.execSQL("INSERT INTO workout_exercises (sessionId, position, name, id) VALUES (201, 0, 'Bench', 301)")
        database.execSQL("INSERT INTO workout_exercises (sessionId, position, name, id) VALUES (201, 1, 'Plank', 302)")
        database.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (300, 1, 80, 5, 400)")
        database.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (301, 1, 60, 8, 401)")
    }

    private fun insertSession(database: SupportSQLiteDatabase, id: Long, finishedAtMillis: Long? = null) {
        database.execSQL(
            "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>("Strength", "Day A", 1_000L, finishedAtMillis, id),
        )
    }
}
