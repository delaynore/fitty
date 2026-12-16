package com.delaynore.fitty.data.updates

import java.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class GitHubReleaseHistorySourceTest {
    @Test
    fun readsTheStableAssetAndUsesItsGitHubPublicationDate() = runTest {
        val source = GitHubReleaseHistorySource(
            fetchReleases = { url ->
                assertEquals(UpdateChannel.Stable.releaseUrl, url)
                GitHubReleaseResponse(200, release("stable", "fitty-9.apk", prerelease = false))
            },
            fetchAsset = { url ->
                assertEquals("$download/stable-history.json", url)
                """
                    [{"versionCode":9,"versionName":"2.0","publishedAt":null,
                      "notes":[{"type":"added","description":"Добавили историю.","issue":273}]},
                     {"versionCode":8,"versionName":"1.2","publishedAt":null,"notes":[]}]
                """.trimIndent()
            },
        )

        val history = source.fetch(UpdateChannel.Stable)

        assertEquals(listOf(9L, 8L), history.map { it.versionCode })
        assertEquals(Instant.parse("2026-12-15T00:00:00Z"), history.first().publishedAt)
        assertEquals(273L, history.first().notes.single().issue)
        assertNull(history.last().publishedAt)
    }

    @Test
    fun findsTheHighestRecordedPrereleaseAcrossPages() = runTest {
        val draft = release("prerelease", "fitty-prerelease-10.apk", prerelease = true, draft = true)
        val legacy = release(null, "fitty-prerelease-9.apk", prerelease = true)
        val published = release("prerelease", "fitty-prerelease-8.apk", prerelease = true)
        val lower = release("prerelease", "fitty-prerelease-7.apk", prerelease = true)
        val source = GitHubReleaseHistorySource(
            fetchReleases = { url ->
                when (url.substringAfter("&page=")) {
                    "1" -> GitHubReleaseResponse(200, "[$draft,$legacy,$lower]", hasNextPage = true)
                    "2" -> GitHubReleaseResponse(200, "[$published]")
                    else -> error("Unexpected release page $url")
                }
            },
            fetchAsset = { url ->
                assertEquals("$download/prerelease-history.json", url)
                """
                    [{"versionCode":8,"versionName":"2.0-test.8","branch":"test",
                      "commit":"${"a".repeat(40)}","publishedAt":null,"notes":[]}]
                """.trimIndent()
            },
        )

        assertEquals("test", source.fetch(UpdateChannel.Prerelease).single().branch)
    }

    @Test
    fun rejectsAnAssetThatDescribesADifferentBuild() {
        val source = GitHubReleaseHistorySource(
            fetchReleases = { GitHubReleaseResponse(200, release("stable", "fitty-9.apk", prerelease = false)) },
            fetchAsset = { """[{"versionCode":8,"versionName":"2.0","publishedAt":null,"notes":[]}]""" },
        )

        assertThrows(JSONException::class.java) { runBlocking { source.fetch(UpdateChannel.Stable) } }
    }

    private fun release(stem: String?, apk: String, prerelease: Boolean, draft: Boolean = false): String {
        val history = if (stem == null) "" else {
            """,{"name":"$stem-history.json","state":"uploaded","browser_download_url":"$download/$stem-history.json"}"""
        }
        return """
            {"draft":$draft,"prerelease":$prerelease,"published_at":"2026-12-15T00:00:00Z","body":"{",
             "assets":[{"name":"$apk","state":"uploaded"}$history]}
        """.trimIndent()
    }

    private val download = "https://github.com/delaynore/fitty/releases/download/build"
}
