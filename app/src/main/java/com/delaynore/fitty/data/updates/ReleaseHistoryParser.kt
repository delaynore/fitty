package com.delaynore.fitty.data.updates

import java.time.Instant
import java.time.format.DateTimeParseException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

internal data class ReleaseHistoryEntry(
    val channel: UpdateChannel,
    val versionCode: Long,
    val versionName: String,
    val publishedAt: Instant?,
    val notes: List<ReleaseHistoryNote>,
    val branch: String? = null,
    val commit: String? = null,
)

internal data class ReleaseHistoryNote(val type: ReleaseHistoryNoteType, val description: String, val issue: Long?)

internal enum class ReleaseHistoryNoteType(val wireName: String) {
    Added("added"),
    Changed("changed"),
    Fixed("fixed"),
    Removed("removed"),
}

private val commitPattern = Regex("[0-9a-f]{40}")

internal fun parseReleaseHistory(source: String, channel: UpdateChannel): List<ReleaseHistoryEntry> {
    val tokens = JSONTokener(source)
    val history = tokens.nextValue() as? JSONArray ?: throw JSONException("Expected a history array")
    if (tokens.nextClean() != '\u0000') throw JSONException("Unexpected data after history")
    val seen = mutableSetOf<Long>()
    return List(history.length()) { index ->
        val entry = history.getJSONObject(index)
        val code = entry.historyPositiveInteger("versionCode")
        if (!seen.add(code)) throw JSONException("Duplicate versionCode")
        val notes = entry.getJSONArray("notes")
        ReleaseHistoryEntry(
            channel = channel,
            versionCode = code,
            versionName = entry.historyText("versionName"),
            publishedAt = if (entry.isNull("publishedAt")) null else parseHistoryDate(entry.historyText("publishedAt")),
            notes = List(notes.length()) { parseHistoryNote(notes.getJSONObject(it)) },
            branch = if (channel == UpdateChannel.Prerelease) entry.historyText("branch") else null,
            commit = if (channel == UpdateChannel.Prerelease) {
                entry.historyText("commit").takeIf(commitPattern::matches) ?: throw JSONException("Invalid commit")
            } else {
                null
            },
        )
    }
}

private fun parseHistoryNote(note: JSONObject): ReleaseHistoryNote {
    val type = note.historyText("type")
    return ReleaseHistoryNote(
        type = ReleaseHistoryNoteType.entries.firstOrNull { it.wireName == type }
            ?: throw JSONException("Invalid note type"),
        description = note.historyText("description"),
        issue = if (note.has("issue")) note.historyPositiveInteger("issue") else null,
    )
}

internal fun parseHistoryDate(value: String): Instant = try {
    Instant.parse(value)
} catch (_: DateTimeParseException) {
    throw JSONException("Invalid publication date")
}

private fun JSONObject.historyText(key: String): String =
    (opt(key) as? String)?.takeIf { it.isNotBlank() } ?: throw JSONException("Invalid $key")

private fun JSONObject.historyPositiveInteger(key: String): Long {
    val number = opt(key)
    return when (number) {
        is Int -> number.toLong()
        is Long -> number
        else -> throw JSONException("Invalid $key")
    }.takeIf { it > 0 } ?: throw JSONException("Invalid $key")
}

internal fun encodeReleaseHistory(entries: List<ReleaseHistoryEntry>): String = JSONArray().apply {
    entries.forEach { entry ->
        put(JSONObject().apply {
            put("versionCode", entry.versionCode)
            put("versionName", entry.versionName)
            put("publishedAt", entry.publishedAt?.toString() ?: JSONObject.NULL)
            put("branch", entry.branch)
            put("commit", entry.commit)
            put("notes", JSONArray().apply {
                entry.notes.forEach { note ->
                    put(JSONObject().apply {
                        put("type", note.type.wireName)
                        put("description", note.description)
                        put("issue", note.issue)
                    })
                }
            })
        })
    }
}.toString()
