package com.delaynore.fitty.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.delaynore.fitty.MigrationTest
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.exercises.RoomExerciseCatalogRepository
import com.delaynore.fitty.data.measurements.RoomBodyMeasurementsRepository
import com.delaynore.fitty.data.programs.RoomProgramsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.RoomWorkoutsRepository
import com.delaynore.fitty.domain.BodyMeasurementInput
import com.delaynore.fitty.domain.BodyWeightParticipation
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.SaveEntryResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
    fun versionOneSchemaValidatesSeedsBuiltInBodyMetricsAndSupportsRepositories() = runBlocking {
        helper.createDatabase(databaseName, FittyDatabase.VERSION).close()

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val workouts = RoomWorkoutsRepository(database)
            val catalog = RoomExerciseCatalogRepository(database)
            val measurements = RoomBodyMeasurementsRepository(database)

            val builtInMetrics = measurements.metrics.first()
            assertEquals(BuiltInBodyMetrics.ALL.size, builtInMetrics.size)
            assertTrue(builtInMetrics.first { it.id == BuiltInBodyMetrics.BODY_WEIGHT_ID }.isPinned)

            val saveResult = measurements.saveEntry(
                recordedAtMinuteMillis = 1_765_000_000_000L,
                inputs = listOf(BodyMeasurementInput(BuiltInBodyMetrics.BODY_WEIGHT_ID, value = 80.5)),
            )
            assertTrue(saveResult is SaveEntryResult.Saved)

            programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Strength",
                    days = listOf(TrainingDay(0, "Day A", listOf(TrainingExercise(0, "Bench", 3, ExerciseGoal.Repetitions(8, 12))))),
                ),
            )
            assertEquals(1, programs.allPrograms.first().size)
            assertTrue(workouts.history.first().isEmpty())
            assertTrue(catalog.exercises.first().isNotEmpty())
        }
    }

    @Test
    @MigrationTest
    fun migrate1To2PreservesDataAndSetsDefaultBodyWeightParticipation() = runBlocking {
        helper.createDatabase(databaseName, 1).apply {
            execSQL(
                """
                INSERT INTO training_programs (id, name, alternatingWeeks, lightWeekRule)
                VALUES (1, 'Legacy Program', 0, 'EASIER_SETS')
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO custom_exercises (
                    id, name, type, primaryEquipment, weightRecordingMethod, primaryMovement,
                    primaryMuscles, assistingMuscles, chestAccents, additionalMovements, additionalEquipment,
                    difficulty, technique, baseVariantId, baseVariantIsPerSideSet, isArchived
                ) VALUES (
                    'custom:legacy', 'Legacy Exercise', 'REPS', 'EQUIPMENT_FREE', NULL, NULL,
                    '', '', '', '', '', NULL, NULL, 'custom:legacy:base', 0, 0
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO workout_sessions (
                    id, programName, dayName, startedAtMillis, finishedAtMillis, programId, trainingDayId,
                    weekVariant, isLightened, activeLighteningMode
                ) VALUES (
                    1, 'Legacy Program', 'Day 1', 1765000000000, 1765003600000, 1, NULL,
                    'REGULAR', 0, NULL
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO workout_exercises (
                    id, sessionId, position, name, catalogExerciseId, catalogVariantId, type,
                    hasEverLoggedSet, progressionEnabled,
                    snapshot_exerciseName, snapshot_primaryEquipment, snapshot_additionalEquipment,
                    snapshot_additionalMovements, snapshot_primaryMuscles, snapshot_assistingMuscles,
                    snapshot_chestAccents, snapshot_isPerSideSet, snapshot_machineStartingResistanceMode
                ) VALUES (
                    1, 1, 0, 'Legacy Exercise', 'custom:legacy', 'custom:legacy:base', 'REPS',
                    1, 1,
                    'Legacy Exercise', 'EQUIPMENT_FREE', '', '', '', '', '', 0, 'FULL_WEIGHT'
                )
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO workout_exercises (
                    id, sessionId, position, name, type, hasEverLoggedSet, progressionEnabled
                ) VALUES (2, 1, 1, 'Without snapshot', 'REPS', 0, 0)
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT OR IGNORE INTO body_metrics (
                    id, name, unit, kind, supportsSide, isBuiltIn, isPinned,
                    defaultOrder, isArchived, createdAtMillis
                ) VALUES ('body_weight', 'Body weight', 'kg', 'BODY_WEIGHT', 0, 1, 1, 0, 0, 0)
                """.trimIndent(),
            )
            execSQL("INSERT INTO body_measurement_entries VALUES (1, 1764999960000)")
            execSQL("INSERT INTO body_measurements VALUES (1, 1, 'body_weight', 'UNSPECIFIED', 80.5)")
            close()
        }

        helper.runMigrationsAndValidate(
            databaseName,
            2,
            true,
            FittyDatabase.MIGRATION_1_2,
        ).close()

        withOpenDatabase { database ->
            val programs = RoomProgramsRepository(database)
            val catalog = RoomExerciseCatalogRepository(database)
            val workouts = RoomWorkoutsRepository(database)

            assertEquals(1, programs.allPrograms.first().size)
            val custom = catalog.findExercise("custom:legacy")
            assertEquals(
                BodyWeightParticipation.UNSPECIFIED,
                custom?.effectiveProperties?.bodyWeightParticipation,
            )
            val session = workouts.observeWorkout(1L).first()
            assertEquals(
                BodyWeightParticipation.UNSPECIFIED,
                session?.exercises?.first()?.snapshot?.bodyWeightParticipation,
            )
            assertEquals(null, requireNotNull(session).exercises[1].snapshot)
            val measurements = RoomBodyMeasurementsRepository(database)
            assertEquals(80.5, measurements.getLatestBodyWeightAtOrBefore(1765000000000)?.value)
        }
    }

    private suspend fun withOpenDatabase(block: suspend (FittyDatabase) -> Unit) {
        val database = FittyDatabase.configureBuilder(
            Room.databaseBuilder(context, FittyDatabase::class.java, databaseName),
        ).build()
        try {
            block(database)
        } finally {
            database.close()
        }
    }
}
