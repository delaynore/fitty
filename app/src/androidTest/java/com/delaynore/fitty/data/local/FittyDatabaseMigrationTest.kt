package com.delaynore.fitty.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.delaynore.fitty.MigrationTest
import com.delaynore.fitty.data.exercises.CatalogExercise
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.exercises.RoomExerciseCatalogRepository
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.LightWeekRule
import com.delaynore.fitty.domain.SessionLighteningMode
import com.delaynore.fitty.domain.TrainingWeekDayStatus
import com.delaynore.fitty.domain.TrainingWeekPass
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    fun migratesEveryVersionFromOneToTwelveAndPreservesWorkoutData() = runBlocking {
        helper.createDatabase(databaseName, 1).let { database ->
            try { insertVersionOneRecords(database) } finally { database.close() }
        }

        for (targetVersion in 2..12) {
            helper.runMigrationsAndValidate(databaseName, targetVersion, true, *migrations)
        }

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val selected = requireNotNull(programs.homeProgram.first())
            assertEquals(1L, selected.id)
            assertEquals("Strength", selected.name)
            assertEquals(listOf("Day A"), selected.days.map { it.name })
            assertEquals(listOf("Bench", "Plank"), selected.days.single().exercises.map { it.name })
            assertEquals(listOf(null, null), selected.days.single().exercises.map { it.recommendedSets })
            assertEquals(listOf(null, null), selected.days.single().exercises.map { it.goal })
            assertEquals(listOf(null, null), selected.days.single().exercises.map { it.catalogExerciseId })
            assertEquals(
                listOf(ExerciseType.WEIGHT_AND_REPS, ExerciseType.WEIGHT_AND_REPS),
                selected.days.single().exercises.map { it.type },
            )

            val workouts = RoomWorkoutsRepository(database)
            assertEquals(listOf(200L), workouts.history.first().map { it.id })
            assertEquals(201L, workouts.inProgressWorkout.first()?.id)
            val completed = requireNotNull(workouts.observeWorkout(200).first())
            assertEquals(SetResult.WeightAndReps(80.0, 5), completed.exercises.single().sets.single().result)
            assertEquals(ExerciseType.WEIGHT_AND_REPS, completed.exercises.single().type)
            assertTrue(completed.exercises.single().hasEverLoggedSet)
            val active = requireNotNull(workouts.observeWorkout(201).first())
            assertEquals(2, active.exercises.size)
            assertEquals(SetResult.WeightAndReps(60.0, 8), active.exercises.first().sets.single().result)
            assertTrue(active.exercises.last().sets.isEmpty())
            assertEquals(listOf(ExerciseType.WEIGHT_AND_REPS, ExerciseType.WEIGHT_AND_REPS), active.exercises.map { it.type })
            assertEquals(listOf(true, false), active.exercises.map { it.hasEverLoggedSet })
            assertEquals(listOf(null, null), active.exercises.map { it.originalExercise })
            assertNull(completed.exercises.single().originalExercise)
            assertFalse(completed.summary.isLightened)
            assertNull(completed.summary.activeLighteningMode)
            assertFalse(active.summary.isLightened)
            assertNull(active.summary.activeLighteningMode)
            assertEquals(1, database.rowCount("training_programs"))
            assertEquals(1, database.rowCount("training_days"))
            assertEquals(2, database.rowCount("training_exercises"))
            assertEquals(1, database.rowCount("home_program"))
            assertEquals(2, database.rowCount("workout_sessions"))
            assertEquals(3, database.rowCount("workout_exercises"))
            assertEquals(2, database.rowCount("logged_sets"))
        }
    }

    @Test
    @MigrationTest
    fun migrationFiveToSixPreservesLegacySetTypes() = runBlocking {
        helper.createDatabase(databaseName, 5).let { database ->
            try {
                insertSession(database, id = 1)
                insertVersionFiveExercise(database, id = 10, position = 0, name = "Plank", type = "DURATION")
                insertVersionFiveExercise(database, id = 11, position = 1, name = "Run", type = "DISTANCE")
                database.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (10, 1, 0, 45, 100)")
            } finally { database.close() }
        }

        helper.runMigrationsAndValidate(databaseName, 6, true, *migrations)

        withOpenDatabase { database ->
            val workout = requireNotNull(RoomWorkoutsRepository(database).observeWorkout(1).first())
            assertEquals(ExerciseType.WEIGHT_AND_REPS, workout.exercises[0].type)
            assertEquals(SetResult.WeightAndReps(0.0, 45), workout.exercises[0].sets.single().result)
            assertEquals(ExerciseType.DISTANCE, workout.exercises[1].type)
            assertTrue(workout.exercises[1].sets.isEmpty())
        }
    }

    @Test
    @MigrationTest
    fun migrationSevenToEightPreservesWorkoutReplacementLocks() = runBlocking {
        helper.createDatabase(databaseName, 7).let { database ->
            try {
                insertSession(database, id = 1)
                insertVersionSevenExercise(database, id = 10, position = 0, name = "Bench", catalogId = "bench")
                insertVersionSevenExercise(database, id = 11, position = 1, name = "Press", catalogId = "press")
                database.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (10, 1, 50, 8, 100)")
                database.execSQL(
                    "INSERT INTO custom_exercises (id, name, type, equipment, primaryMuscle, assistingMuscles, difficulty, technique) " +
                        "VALUES ('custom:mypress', 'My press', 'WEIGHT_AND_REPS', '', NULL, '', NULL, NULL)",
                )
            } finally { database.close() }
        }

        helper.runMigrationsAndValidate(databaseName, 8, true, *migrations)

        withOpenDatabase { database ->
            val workouts = RoomWorkoutsRepository(database)
            val workout = requireNotNull(workouts.observeWorkout(1).first())
            assertTrue(workout.exercises[0].hasEverLoggedSet)
            assertFalse(workout.exercises[1].hasEverLoggedSet)
            val replacement = CatalogExercise("replacement", "Replacement", ExerciseType.WEIGHT_AND_REPS)
            assertFalse(workouts.replaceExercise(1, 10, replacement))
            assertTrue(workouts.replaceExercise(1, 11, replacement))
            assertNotNull(RoomExerciseCatalogRepository(database).allExercises.first().find { it.id == "custom:mypress" })
        }
    }

    @Test
    @MigrationTest
    fun migrationEightToNinePreservesDataAndSetsProgressionDefaultsByType() = runBlocking {
        helper.createDatabase(databaseName, 8).let { database ->
            try {
                database.execSQL("INSERT INTO training_programs (name, id) VALUES ('Strength', 1)")
                database.execSQL("INSERT INTO training_days (programId, name, id) VALUES (1, 'Day A', 10)")
                database.execSQL("INSERT INTO training_days (programId, name, id) VALUES (1, 'Day B', 11)")
                database.execSQL(
                    "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedRepetitions, id, position, type) " +
                        "VALUES (10, 'Bench', 3, 8, 100, 0, 'WEIGHT_AND_REPS')",
                )
                database.execSQL(
                    "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedRepetitions, id, position, type) " +
                        "VALUES (10, 'Pull-up', 3, 10, 101, 1, 'REPS')",
                )
                database.execSQL(
                    "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedDurationSeconds, id, position, type) " +
                        "VALUES (11, 'Plank', 2, 45, 102, 0, 'DURATION')",
                )
                database.execSQL(
                    "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedDistanceMeters, id, position, type) " +
                        "VALUES (11, 'Run', 1, 1000.0, 103, 1, 'DISTANCE')",
                )
                database.execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
                insertSession(database, id = 200, finishedAtMillis = 2_000)
                insertSession(database, id = 201)
            } finally { database.close() }
        }

        helper.runMigrationsAndValidate(databaseName, 9, true, *migrations)

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val program = requireNotNull(programs.homeProgram.first())
            assertEquals("Strength", program.name)
            assertFalse(program.alternatingWeeks)
            assertEquals(LightWeekRule.EASIER_SETS, program.lightWeekRule)
            assertEquals(listOf("Day A", "Day B"), program.days.map { it.name })
            val allExercises = program.days.flatMap { it.exercises }
            assertEquals(listOf(true, true, false, false), allExercises.map { it.progressionEnabled })
            assertEquals(listOf(false, false, false, false), allExercises.map { it.lightManualOverride })

            val workouts = RoomWorkoutsRepository(database)
            val completed = workouts.history.first().single()
            assertEquals(200L, completed.id)
            assertNull(completed.programId)
            assertTrue(completed.matchesProgram(1L, "Strength"))

            val active = requireNotNull(workouts.inProgressWorkout.first())
            assertEquals(201L, active.id)
            assertNull(active.programId)
            assertEquals("Strength", active.programName)
            assertTrue(active.matchesProgram(1L, "Strength"))
        }
    }

    @Test
    @MigrationTest
    fun migrationNineToTenPreservesDataAndInitializesReplacementColumns() = runBlocking {
        helper.createDatabase(databaseName, 9).let { database ->
            try {
                database.execSQL("INSERT INTO training_programs (name, id) VALUES ('Strength', 1)")
                database.execSQL("INSERT INTO training_days (programId, name, id) VALUES (1, 'Day A', 10)")
                database.execSQL(
                    "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedRepetitions, recommendedRepetitionsMax, catalogExerciseId, type, id) " +
                        "VALUES (10, 'Bench', 3, 8, 12, 'barbell-bench-press', 'WEIGHT_AND_REPS', 100)",
                )
                database.execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
                database.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId) " +
                        "VALUES ('Strength', 'Day A', 1000, 2000, 200, 1)",
                )
                database.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId) " +
                        "VALUES ('Strength', 'Day A', 3000, NULL, 201, 1)",
                )
                database.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, catalogExerciseId, type, hasEverLoggedSet, id) " +
                        "VALUES (200, 0, 'Bench', 3, 8, 'barbell-bench-press', 'WEIGHT_AND_REPS', 1, 300)",
                )
                database.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, catalogExerciseId, type, hasEverLoggedSet, id) " +
                        "VALUES (201, 0, 'Bench', 3, 8, 'barbell-bench-press', 'WEIGHT_AND_REPS', 0, 301)",
                )
                database.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (300, 1, 80, 5, 400)")
            } finally { database.close() }
        }

        helper.runMigrationsAndValidate(databaseName, 10, true, *migrations)

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val program = requireNotNull(programs.homeProgram.first())
            assertEquals("Strength", program.name)
            assertEquals("Bench", program.days.single().exercises.single().name)

            val workouts = RoomWorkoutsRepository(database)
            val completed = requireNotNull(workouts.observeWorkout(200).first())
            assertEquals(SetResult.WeightAndReps(80.0, 5), completed.exercises.single().sets.single().result)
            assertNull(completed.exercises.single().originalExercise)

            val active = requireNotNull(workouts.observeWorkout(201).first())
            assertEquals("Bench", active.exercises.single().name)
            assertNull(active.exercises.single().originalExercise)

            database.openHelper.readableDatabase.query(
                """
                SELECT recommendedRepetitionsMax, originalCatalogExerciseId, originalName, originalType,
                       originalRecommendedSets, originalRecommendedRepetitions, originalRecommendedRepetitionsMax,
                       originalRecommendedDurationSeconds, originalRecommendedDistanceMeters
                FROM workout_exercises
                """.trimIndent(),
            ).use { cursor ->
                assertEquals(2, cursor.count)
                while (cursor.moveToNext()) {
                    for (column in 0 until cursor.columnCount) {
                        assertTrue("Expected column $column to be NULL", cursor.isNull(column))
                    }
                }
            }
        }
    }

    @Test
    @MigrationTest
    fun migrationTenToElevenPreservesDataAndInitializesTrainingWeekSchema() = runBlocking {
        helper.createDatabase(databaseName, 10).let { database ->
            try {
                database.execSQL("INSERT INTO training_programs (name, id, alternatingWeeks, lightWeekRule) VALUES ('Strength', 1, 1, 'EASIER_SETS')")
                database.execSQL("INSERT INTO training_days (programId, name, id, position) VALUES (1, 'Day A', 10, 0)")
                database.execSQL("INSERT INTO training_days (programId, name, id, position) VALUES (1, 'Day B', 11, 1)")
                database.execSQL(
                    "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedRepetitions, recommendedRepetitionsMax, catalogExerciseId, type, progressionEnabled, id) " +
                        "VALUES (10, 'Bench', 3, 8, 12, 'barbell-bench-press', 'WEIGHT_AND_REPS', 1, 100)",
                )
                database.execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
                database.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId) " +
                        "VALUES ('Strength', 'Day A', 1000, 2000, 200, 1)",
                )
                database.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId) " +
                        "VALUES ('Strength', 'Day A', 3000, NULL, 201, 1)",
                )
                database.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, catalogExerciseId, type, hasEverLoggedSet, id) " +
                        "VALUES (200, 0, 'Bench', 3, 8, 'barbell-bench-press', 'WEIGHT_AND_REPS', 1, 300)",
                )
                database.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, catalogExerciseId, type, hasEverLoggedSet, id) " +
                        "VALUES (201, 0, 'Bench', 3, 8, 'barbell-bench-press', 'WEIGHT_AND_REPS', 0, 301)",
                )
                database.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (300, 1, 80, 5, 400)")
            } finally { database.close() }
        }

        helper.runMigrationsAndValidate(databaseName, 11, true, *migrations)

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val program = requireNotNull(programs.homeProgram.first())
            assertEquals("Strength", program.name)
            assertTrue(program.alternatingWeeks)
            assertEquals(TrainingWeekPass.initial(), programs.observeTrainingWeekPass(1L).first())

            val workouts = RoomWorkoutsRepository(database)
            val completed = requireNotNull(workouts.observeWorkout(200).first())
            assertNull(completed.summary.trainingDayId)
            assertEquals(WeekVariant.REGULAR, completed.summary.weekVariant)
            assertTrue(completed.exercises.single().progressionEnabled)
            assertEquals(SetResult.WeightAndReps(80.0, 5), completed.exercises.single().sets.single().result)

            val active = requireNotNull(workouts.inProgressWorkout.first())
            assertEquals(201L, active.id)
            assertNull(active.trainingDayId)
            assertEquals(WeekVariant.REGULAR, active.weekVariant)
            val activeSession = requireNotNull(workouts.observeWorkout(201).first())
            assertTrue(activeSession.exercises.single().progressionEnabled)

            // Verify new training_week_passes & training_week_pass_days tables work cleanly.
            assertTrue(workouts.cancelWorkout(201L))
            assertTrue(programs.selectWeekVariant(1L, TrainingWeekVariant.LIGHT))
            assertNotNull(programs.skipTrainingDay(1L, 10L))
            val pass = programs.observeTrainingWeekPass(1L).first()
            assertEquals(TrainingWeekVariant.LIGHT, pass.variant)
            assertEquals(TrainingWeekDayStatus.SKIPPED, pass.statusOf(10L))
            assertEquals(1, database.rowCount("training_week_passes"))
            assertEquals(1, database.rowCount("training_week_pass_days"))
        }
    }

    @Test
    @MigrationTest
    fun migrationElevenToTwelvePreservesDataAndInitializesLighteningColumns() = runBlocking {
        helper.createDatabase(databaseName, 11).let { database ->
            try {
                database.execSQL("INSERT INTO training_programs (name, id, alternatingWeeks, lightWeekRule) VALUES ('Strength', 1, 1, 'EASIER_SETS')")
                database.execSQL("INSERT INTO training_days (programId, name, id, position) VALUES (1, 'Day A', 10, 0)")
                database.execSQL(
                    "INSERT INTO training_exercises (dayId, name, recommendedSets, recommendedRepetitions, recommendedRepetitionsMax, catalogExerciseId, type, progressionEnabled, id) " +
                        "VALUES (10, 'Bench', 3, 8, 12, 'barbell-bench-press', 'WEIGHT_AND_REPS', 1, 100)",
                )
                database.execSQL("INSERT INTO home_program (programId, id) VALUES (1, 0)")
                database.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId, trainingDayId, weekVariant) " +
                        "VALUES ('Strength', 'Day A', 1000, 2000, 200, 1, 10, 'HEAVY')",
                )
                database.execSQL(
                    "INSERT INTO workout_sessions (programName, dayName, startedAtMillis, finishedAtMillis, id, programId, trainingDayId, weekVariant) " +
                        "VALUES ('Strength', 'Day A', 3000, NULL, 201, 1, 10, 'LIGHT')",
                )
                database.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, recommendedRepetitionsMax, catalogExerciseId, type, hasEverLoggedSet, progressionEnabled, id) " +
                        "VALUES (200, 0, 'Bench', 3, 8, 12, 'barbell-bench-press', 'WEIGHT_AND_REPS', 1, 1, 300)",
                )
                database.execSQL(
                    "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, recommendedRepetitionsMax, catalogExerciseId, type, hasEverLoggedSet, progressionEnabled, id) " +
                        "VALUES (201, 0, 'Bench', 3, 6, 10, 'barbell-bench-press', 'WEIGHT_AND_REPS', 0, 1, 301)",
                )
                database.execSQL("INSERT INTO logged_sets (exerciseId, position, weightKg, repetitions, id) VALUES (300, 1, 80, 8, 400)")
            } finally { database.close() }
        }

        helper.runMigrationsAndValidate(databaseName, 12, true, *migrations)

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val program = requireNotNull(programs.homeProgram.first())
            assertEquals("Strength", program.name)
            assertEquals("Day A", program.days.single().name)

            val workouts = RoomWorkoutsRepository(database)
            val completed = requireNotNull(workouts.observeWorkout(200).first())
            assertEquals(WeekVariant.HEAVY, completed.summary.weekVariant)
            assertFalse(completed.summary.isLightened)
            assertNull(completed.summary.activeLighteningMode)
            assertEquals(SetResult.WeightAndReps(80.0, 8), completed.exercises.single().sets.single().result)

            val active = requireNotNull(workouts.inProgressWorkout.first())
            assertEquals(201L, active.id)
            assertEquals(WeekVariant.LIGHT, active.weekVariant)
            assertFalse(active.isLightened)
            assertNull(active.activeLighteningMode)

            // Normal heavy history counts for calibration on the migrated in-progress light session.
            assertEquals(setOf(301L), workouts.exercisesWithNormalHistory(201L))

            // New lightening writes work cleanly after v11 -> v12 auto-migration.
            assertTrue(workouts.setSessionLighteningMode(201L, SessionLighteningMode.FEWER_SETS))
            val lightenedActive = requireNotNull(workouts.observeWorkout(201L).first())
            assertEquals(SessionLighteningMode.FEWER_SETS, lightenedActive.summary.activeLighteningMode)
            assertFalse(lightenedActive.summary.isLightened)
            assertTrue(
                workouts.logSet(
                    201L,
                    lightenedActive.exercises.single(),
                    LoggedSet(1, SetResult.WeightAndReps(60.0, 8)),
                ),
            )
            assertTrue(requireNotNull(workouts.inProgressWorkout.first()).isLightened)
            assertTrue(workouts.finishWorkout(201L))
            val history = workouts.history.first()
            assertEquals(listOf(201L, 200L), history.map { it.id })
            assertEquals(listOf(true, false), history.map { it.isLightened })
        }
    }

    private val migrations: Array<Migration>
        get() = FittyDatabase_Impl().createAutoMigrations(
            mapOf(
                PreserveLegacySetTypes::class to PreserveLegacySetTypes(),
                PreserveWorkoutReplacementLocks::class to PreserveWorkoutReplacementLocks(),
                SetDefaultProgressionByExerciseType::class to SetDefaultProgressionByExerciseType(),
            ),
        ).toTypedArray()

    private fun openDatabase(): FittyDatabase = Room.databaseBuilder(context, FittyDatabase::class.java, databaseName).build()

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

    private fun insertVersionFiveExercise(
        database: SupportSQLiteDatabase,
        id: Long,
        position: Int,
        name: String,
        type: String,
    ) {
        database.execSQL(
            "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, catalogExerciseId, type, id) " +
                "VALUES (1, ?, ?, NULL, NULL, ?, ?, ?)",
            arrayOf<Any>(position, name, name.lowercase(), type, id),
        )
    }

    private fun insertVersionSevenExercise(
        database: SupportSQLiteDatabase,
        id: Long,
        position: Int,
        name: String,
        catalogId: String,
    ) {
        database.execSQL(
            "INSERT INTO workout_exercises (sessionId, position, name, recommendedSets, recommendedRepetitions, catalogExerciseId, type, " +
                "recommendedDurationSeconds, recommendedDistanceMeters, id) VALUES (1, ?, ?, NULL, NULL, ?, 'WEIGHT_AND_REPS', NULL, NULL, ?)",
            arrayOf<Any>(position, name, catalogId, id),
        )
    }
}
