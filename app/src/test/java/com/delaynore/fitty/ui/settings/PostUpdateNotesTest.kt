package com.delaynore.fitty.ui.settings

import com.delaynore.fitty.data.updates.ReleaseHistoryCache
import com.delaynore.fitty.data.updates.ReleaseHistoryEntry
import com.delaynore.fitty.data.updates.ReleaseHistoryRepository
import com.delaynore.fitty.data.updates.UpdateChannel
import com.delaynore.fitty.data.updates.encodeReleaseHistory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PostUpdateNotesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun stableUpgradeShowsOnlyNewlyInstalledAndSkippedStableBuildsNewestFirst() {
        val installed = entry(9)
        val history = listOf(entry(6), entry(10), installed, entry(7), entry(8), testEntry(8))

        assertEquals(listOf(9L, 8L, 7L), selectPostUpdateNotes(history, installed, 6).map { it.versionCode })
    }

    @Test
    fun unknownPreviousBuildShowsOnlyTheInstalledEntry() {
        val installed = entry(9)
        val history = listOf(entry(8), installed, entry(10))

        assertEquals(listOf(installed), selectPostUpdateNotes(history, installed, null))
    }

    @Test
    fun prereleaseUsesInstalledBuildAndBranchFromBundledHistoryOffline() = runTest {
        val current = testEntry(9)
        val repository = ReleaseHistoryRepository(
            readBundled = { encodeReleaseHistory(listOf(testEntry(8), current, testEntry(10))) },
            cache = ReleaseHistoryCache(folder.root),
            fetchHistory = { error("Post-update notes must not fetch history") },
        )

        val history = repository.load(UpdateChannel.Prerelease)
        val installed = entry(9).copy(channel = UpdateChannel.Prerelease)

        assertEquals(listOf(current), selectPostUpdateNotes(history, installed, 7))
    }

    @Test
    fun manualApkWithoutInstalledHistoryEntryStillIdentifiesTheInstalledBuild() {
        val installed = entry(9)
        val history = listOf(entry(8), entry(10))

        assertEquals(listOf(installed, entry(8)), selectPostUpdateNotes(history, installed, 7))
    }

    private fun entry(code: Long) = ReleaseHistoryEntry(
        channel = UpdateChannel.Stable,
        versionCode = code,
        versionName = "2.$code",
        publishedAt = null,
        notes = emptyList(),
    )

    private fun testEntry(code: Long) = entry(code).copy(
        channel = UpdateChannel.Prerelease,
        branch = "feature/version-history",
        commit = "a".repeat(40),
    )
}
