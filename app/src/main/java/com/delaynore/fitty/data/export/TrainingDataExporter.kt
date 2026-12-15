package com.delaynore.fitty.data.export

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import androidx.room.withTransaction
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.local.runStorageOperation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal enum class ExportResult { Saved, Cancelled, Failed }

/** Version 1 stores database rows by table, including their IDs and relationships. */
internal class TrainingDataExporter(
    private val database: FittyDatabase,
    private val resolver: ContentResolver,
) {
    suspend fun export(uri: Uri?): ExportResult = withContext(Dispatchers.IO) {
        if (uri == null) return@withContext ExportResult.Cancelled
        try {
            val document = runStorageOperation { snapshot() }.toString(2)
            val stream = resolver.openOutputStream(uri, "wt") ?: error("Cannot open export destination")
            stream.bufferedWriter(Charsets.UTF_8).use { it.write(document) }
            ExportResult.Saved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ExportResult.Failed
        }
    }

    private suspend fun snapshot() = database.withTransaction {
        val result = JSONObject().put("version", 1)
        for (table in TABLES) {
            val rows = JSONArray()
            database.openHelper.readableDatabase.query("SELECT * FROM $table ORDER BY rowid").use { cursor ->
                while (cursor.moveToNext()) {
                    val row = JSONObject()
                    for (index in 0 until cursor.columnCount) {
                        val value: Any = when (cursor.getType(index)) {
                            Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                            Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
                            Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
                            Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
                            else -> error("Unsupported database value")
                        }
                        row.put(cursor.getColumnName(index), value)
                    }
                    rows.put(row)
                }
            }
            result.put(table, rows)
        }
        result
    }

    companion object {
        private val TABLES = listOf(
            "training_programs", "training_days", "training_exercises", "home_program",
            "custom_exercises", "custom_exercise_variants",
            "built_in_exercise_overrides", "built_in_variant_overrides",
            "training_week_passes", "training_week_pass_days",
            "workout_sessions", "workout_exercises", "logged_sets", "removed_set_positions",
        )
    }
}
