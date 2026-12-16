package com.delaynore.fitty

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.documents.LegalDocument
import com.delaynore.fitty.data.documents.LicenseNotice
import com.delaynore.fitty.data.documents.readConsentRequirements
import com.delaynore.fitty.data.documents.readLegalEdition
import com.delaynore.fitty.data.documents.readLicenseNotice
import com.delaynore.fitty.data.documents.readLicensedLibraries
import com.delaynore.fitty.domain.ConsentRevisions
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LegalAssetsTest {
    @Test
    fun mergedAssetsContainCurrentRussianLegalDocumentsAndConsentThresholds() {
        val assets = ApplicationProvider.getApplicationContext<Context>().assets
        val manifest = assets.open("legal/versions.json").bufferedReader().use {
            JSONObject(it.readText())
        }
        val documentIds = setOf("terms", "privacy", "safety")
        assertEquals(documentIds, manifest.keys().asSequence().toSet())
        for (id in documentIds) {
            val document = manifest.getJSONObject(id)
            val path = document.getString("path")
            assertEquals("ru/$id.md", path)
            val revision = document.getInt("revision")
            assertTrue(document.getInt("requiredRevision") in 1..revision)
            val title = assets.open("legal/$path").bufferedReader().use { it.readLine() }
            assertTrue(title.startsWith("# ") && title.any { it in 'А'..'я' || it in "Ёё" })
        }
        fun revisions(field: String) = ConsentRevisions(
            terms = manifest.getJSONObject("terms").getInt(field),
            privacyPolicy = manifest.getJSONObject("privacy").getInt(field),
            safety = manifest.getJSONObject("safety").getInt(field),
        )
        val requirements = assets.readConsentRequirements()
        assertEquals(revisions("revision"), requirements.current)
        assertEquals(revisions("requiredRevision"), requirements.required)
    }

    @Test
    fun offlineReadersLoadThePackagedRevisionsAndLicenseInventory() {
        val assets = ApplicationProvider.getApplicationContext<Context>().assets
        val manifest = assets.open("legal/versions.json").bufferedReader().use { JSONObject(it.readText()) }
        for (document in LegalDocument.entries) {
            val entry = manifest.getJSONObject(document.id)
            val edition = assets.readLegalEdition(document)
            assertEquals(entry.getInt("revision"), edition.revision)
            assertEquals(entry.getString("date"), edition.date)
            assertTrue(edition.blocks.any { it.any { char -> char in 'А'..'я' } })
        }
        val activityCompose = assets.readLicensedLibraries().single { it.coordinates == "androidx.activity:activity-compose" }
        assertTrue(activityCompose.version.isNotBlank())
        assertTrue("Apache-2.0" in activityCompose.licenses)
        for (notice in LicenseNotice.entries) {
            assertTrue(assets.readLicenseNotice(notice).isNotBlank())
        }
    }
}
