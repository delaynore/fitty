package com.delaynore.fitty.data.updates

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReleaseHistoryRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun firstOfflineLoadUsesTheBundledHistoryWithoutFetching() = runTest {
        val repository = ReleaseHistoryRepository(
            readBundled = { channel -> if (channel == UpdateChannel.Prerelease) prerelease else null },
            cache = ReleaseHistoryCache(folder.root),
            fetchHistory = { error("Offline load must not fetch") },
        )

        val entry = repository.load().single()

        assertEquals(UpdateChannel.Prerelease, entry.channel)
        assertEquals(9L, entry.versionCode)
        assertEquals("feature/test", entry.branch)
        assertEquals("a".repeat(40), entry.commit)
        assertNull(entry.publishedAt)
        assertEquals(emptyList<ReleaseHistoryNote>(), entry.notes)
    }

    @Test
    fun channelScopedRefreshDoesNotReadOrFetchTheOtherChannel() = runTest {
        val cache = ReleaseHistoryCache(folder.root)
        val repository = ReleaseHistoryRepository(
            readBundled = { channel ->
                assertEquals(UpdateChannel.Prerelease, channel)
                prerelease
            },
            cache = cache,
        ) { channel ->
            assertEquals(UpdateChannel.Prerelease, channel)
            parseReleaseHistory(prerelease, channel).map { it.copy(versionCode = 10) }
        }

        assertEquals(listOf(9L), repository.load(UpdateChannel.Prerelease).map { it.versionCode })
        val result = repository.refresh(UpdateChannel.Prerelease)

        assertEquals(emptyMap<UpdateChannel, ReleaseHistoryFailure>(), result.failures)
        assertEquals(listOf(10L, 9L), result.entries.map { it.versionCode })
        assertEquals(result.entries, cache.read(UpdateChannel.Prerelease))
    }

    @Test
    fun refreshMergesByChannelAndCodeAndPersistsDatesAndEntries() = runTest {
        val cache = ReleaseHistoryCache(folder.root)
        val bundled = { channel: UpdateChannel -> if (channel == UpdateChannel.Stable) stable else prerelease }
        val published = Instant.parse("2026-12-15T00:00:00Z")
        val repository = ReleaseHistoryRepository(bundled, cache) { channel ->
            when (channel) {
                UpdateChannel.Stable -> parseReleaseHistory(stable, channel).map { it.copy(publishedAt = published) }
                UpdateChannel.Prerelease -> parseReleaseHistory(prerelease, channel).map { it.copy(versionCode = 10) }
            }
        }

        val result = repository.refresh()
        val reopened = ReleaseHistoryRepository({ null }, ReleaseHistoryCache(folder.root))

        assertEquals(emptyMap<UpdateChannel, ReleaseHistoryFailure>(), result.failures)
        assertEquals(
            listOf(UpdateChannel.Stable to 9L, UpdateChannel.Prerelease to 10L, UpdateChannel.Prerelease to 9L),
            result.entries.map { it.channel to it.versionCode },
        )
        assertEquals(published, result.entries.first().publishedAt)
        assertEquals(result.entries, reopened.load())
    }

    @Test
    fun networkAndMalformedNoteKeepTheCacheAndAllowRetry() = runTest {
        val cache = ReleaseHistoryCache(folder.root)
        val stableEntries = parseReleaseHistory(stable, UpdateChannel.Stable)
        val testEntries = parseReleaseHistory(prerelease, UpdateChannel.Prerelease)
        cache.write(UpdateChannel.Stable, stableEntries)
        cache.write(UpdateChannel.Prerelease, testEntries)
        var online = false
        val repository = ReleaseHistoryRepository({ null }, cache) { channel ->
            when {
                online -> parseReleaseHistory(if (channel == UpdateChannel.Stable) stable else prerelease, channel)
                    .map { it.copy(versionCode = 10) }
                channel == UpdateChannel.Stable -> throw IOException("Offline")
                else -> parseReleaseHistory(
                    prerelease.replace("\"notes\":[]", """"notes":[{"type":"added","description":42}]"""),
                    channel,
                )
            }
        }

        val failed = repository.refresh()

        assertEquals(
            mapOf(
                UpdateChannel.Stable to ReleaseHistoryFailure.Network,
                UpdateChannel.Prerelease to ReleaseHistoryFailure.InvalidHistory,
            ),
            failed.failures,
        )
        assertEquals(stableEntries + testEntries, failed.entries)
        assertEquals(failed.entries, repository.load())

        online = true
        val retried = repository.refresh()

        assertEquals(emptyMap<UpdateChannel, ReleaseHistoryFailure>(), retried.failures)
        assertEquals(listOf(10L, 9L, 10L, 9L), retried.entries.map { it.versionCode })
        assertEquals(retried.entries, repository.load())
    }

    @Test
    fun corruptCacheFallsBackToBundledHistoryAndCanBeReplaced() = runTest {
        val cache = ReleaseHistoryCache(folder.root)
        folder.root.resolve("stable.json").writeText("[")
        val repository = ReleaseHistoryRepository(
            readBundled = { channel -> if (channel == UpdateChannel.Stable) stable else null },
            cache = cache,
        ) { channel ->
            if (channel == UpdateChannel.Stable) parseReleaseHistory(stable, channel) else emptyList()
        }

        val bundled = repository.load()
        assertEquals(listOf(9L), bundled.map { it.versionCode })
        assertEquals(bundled, repository.refresh().entries)
        assertEquals(bundled, cache.read(UpdateChannel.Stable))
    }

    private val stable = """
        [{"versionCode":9,"versionName":"2.0","publishedAt":null,
          "notes":[{"type":"fixed","description":"Исправили таймер.","issue":273}]}]
    """.trimIndent()

    private val prerelease = """
        [{"versionCode":9,"versionName":"2.0-test.9","branch":"feature/test","commit":"${"a".repeat(40)}",
          "publishedAt":null,"notes":[]}]
    """.trimIndent()
}
