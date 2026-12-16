package com.delaynore.fitty.data.documents

import android.content.res.AssetManager
import com.delaynore.fitty.domain.ConsentRequirements
import com.delaynore.fitty.domain.ConsentRevisions
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal enum class LegalDocument(val id: String, val label: String) {
    Terms("terms", "Условия использования"),
    Privacy("privacy", "Политика конфиденциальности"),
    Safety("safety", "Безопасность тренировок"),
}

internal data class LegalEdition(
    val title: String,
    val revision: Int,
    val date: String,
    val blocks: List<String>,
)

internal enum class LicenseNotice(val fileName: String, val label: String) {
    Apache("apache-2.0.txt", "Apache License 2.0"),
    Inter("inter-ofl.txt", "Inter · SIL Open Font License 1.1"),
    BarlowCondensed("barlow-condensed-ofl.txt", "Barlow Condensed · SIL Open Font License 1.1"),
}

internal data class LicensedLibrary(
    val coordinates: String,
    val version: String,
    val licenses: List<String>,
)

private val blankLines = Regex("""\r?\n[ \t]*\r?\n(?:[ \t]*\r?\n)*""")

internal fun AssetManager.readLegalEdition(document: LegalDocument): LegalEdition {
    val entry = readLegalManifest().getJSONObject(document.id)
    return readLegalEdition(document, entry)
}

internal fun AssetManager.readConsentRequirements(): ConsentRequirements {
    val manifest = readLegalManifest()
    val editions = LegalDocument.entries.associateWith { document ->
        val entry = manifest.getJSONObject(document.id)
        val edition = readLegalEdition(document, entry)
        val required = entry.readRevision("requiredRevision")
        if (required !in 1..edition.revision) throw JSONException("Invalid required legal revision")
        edition.revision to required
    }
    return ConsentRequirements(
        current = ConsentRevisions(
            terms = editions.getValue(LegalDocument.Terms).first,
            privacyPolicy = editions.getValue(LegalDocument.Privacy).first,
            safety = editions.getValue(LegalDocument.Safety).first,
        ),
        required = ConsentRevisions(
            terms = editions.getValue(LegalDocument.Terms).second,
            privacyPolicy = editions.getValue(LegalDocument.Privacy).second,
            safety = editions.getValue(LegalDocument.Safety).second,
        ),
    )
}

private fun AssetManager.readLegalManifest(): JSONObject = JSONObject(readBundledText("legal/versions.json"))

private fun AssetManager.readLegalEdition(document: LegalDocument, entry: JSONObject): LegalEdition {
    val path = "ru/${document.id}.md"
    if (entry.getString("path") != path) throw JSONException("Invalid legal document path")
    val blocks = readBundledText("legal/$path").trim().split(blankLines)
    val heading = blocks.first()
    if (!heading.startsWith("# ") || blocks.size < 2 || heading.removePrefix("# ").isBlank()) {
        throw JSONException("Invalid legal document heading or body")
    }
    return LegalEdition(
        title = heading.removePrefix("# "),
        revision = entry.readRevision("revision"),
        date = entry.getString("date"),
        blocks = blocks.drop(1),
    )
}

private fun JSONObject.readRevision(key: String): Int =
    (opt(key) as? Int)?.takeIf { it > 0 } ?: throw JSONException("Invalid legal revision: $key")

internal fun AssetManager.readLicensedLibraries(): List<LicensedLibrary> {
    val entries = JSONArray(readBundledText("licenses/libraries.json"))
    return List(entries.length()) { index ->
        val entry = entries.getJSONObject(index)
        val licenses = entry.getJSONArray("spdxLicenses")
        LicensedLibrary(
            coordinates = entry.getString("groupId") + ":" + entry.getString("artifactId"),
            version = entry.getString("version"),
            licenses = List(licenses.length()) { licenses.getJSONObject(it).getString("identifier") },
        )
    }.sortedBy { it.coordinates }
}

internal fun AssetManager.readLicenseNotice(notice: LicenseNotice): String =
    readBundledText("licenses/${notice.fileName}")

private fun AssetManager.readBundledText(path: String): String =
    open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
