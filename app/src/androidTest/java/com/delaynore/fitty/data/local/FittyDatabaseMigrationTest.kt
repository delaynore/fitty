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
