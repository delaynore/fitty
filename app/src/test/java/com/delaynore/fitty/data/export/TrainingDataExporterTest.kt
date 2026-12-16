package com.delaynore.fitty.data.export

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.delaynore.fitty.data.local.FittyDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class TrainingDataExporterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, FittyDatabase::class.java).allowMainThreadQueries().build()
    private val exporter = TrainingDataExporter(db, context.contentResolver)

    @After fun close() = db.close()

    @Test fun emptyDatabaseExportsVersionedEmptyArrays() = runBlocking {
        val file = File.createTempFile("fitty-export", ".json", context.cacheDir)
        assertEquals(ExportResult.Saved, exporter.export(Uri.fromFile(file)))
        val json = JSONObject(file.readText())
        assertEquals(1, json.getInt("version"))
        assertEquals(0, json.getJSONArray("training_programs").length())
        assertEquals(0, json.getJSONArray("workout_sessions").length())
        assertEquals(0, json.getJSONArray("custom_exercises").length())
    }

    @Test fun exportsSessionsSetsAndPrograms() = runBlocking {
        val sql = db.openHelper.writableDatabase
        sql.execSQL(
            "INSERT INTO custom_exercises (id, name, type, primaryEquipment, primaryMuscles, assistingMuscles, chestAccents, additionalMovements, additionalEquipment, baseVariantId, baseVariantIsPerSideSet, isArchived) " +
                "VALUES ('x', 'Жим', 'WEIGHT_AND_REPS', 'SPECIFIC:BARBELL', '', '', '', '', '', 'x:base', 0, 0)",
        )
        sql.execSQL("INSERT INTO workout_sessions (id, programName, dayName, startedAtMillis, finishedAtMillis) VALUES (2, 'План', 'День', 10, 20)")
        sql.execSQL("INSERT INTO workout_exercises (id, sessionId, position, name) VALUES (2, 2, 0, 'Жим')")
        sql.execSQL("INSERT INTO logged_sets (exerciseId, position, repetitions, weightKg, id) VALUES (2, 0, 3, 42.5, 2)")
        sql.execSQL("INSERT INTO training_programs (id, name) VALUES (1, 'Программа')")
        sql.execSQL("INSERT INTO workout_sessions (id, programName, dayName, startedAtMillis) VALUES (1, 'Программа', 'День', 123)")
        sql.execSQL("INSERT INTO workout_exercises (id, sessionId, position, name) VALUES (1, 1, 0, 'Присед')")
        sql.execSQL("INSERT INTO logged_sets (id, exerciseId, position, repetitions) VALUES (1, 1, 0, 5)")
        val file = File.createTempFile("fitty-export", ".json", context.cacheDir)
        assertEquals(ExportResult.Saved, exporter.export(Uri.fromFile(file)))
        val json = JSONObject(file.readText())
        assertEquals("Программа", json.getJSONArray("training_programs").getJSONObject(0).getString("name"))
        assertEquals("Жим", json.getJSONArray("custom_exercises").getJSONObject(0).getString("name"))
        assertEquals(20L, json.getJSONArray("workout_sessions").getJSONObject(1).getLong("finishedAtMillis"))
        assertEquals(42.5, json.getJSONArray("logged_sets").getJSONObject(1).getDouble("weightKg"), 0.0)
        assertTrue(json.getJSONArray("workout_sessions").getJSONObject(0).isNull("finishedAtMillis"))
        assertEquals(5, json.getJSONArray("logged_sets").getJSONObject(0).getInt("repetitions"))
    }

    @Test fun cancelledPickerSkipsExport() = runBlocking {
        assertEquals(ExportResult.Cancelled, exporter.export(null))
    }

    @Test fun failedWriteIsReported() = runBlocking {
        assertEquals(ExportResult.Failed, exporter.export(Uri.parse("content://missing.provider/export")))
    }
}
