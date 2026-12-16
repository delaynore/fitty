package com.delaynore.fitty.data.updates

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException

internal enum class ReleaseHistoryFailure { Network, GitHub, InvalidHistory, LocalWrite }

internal data class ReleaseHistoryRefreshResult(
    val entries: List<ReleaseHistoryEntry>,
    val failures: Map<UpdateChannel, ReleaseHistoryFailure>,
)

internal class ReleaseHistoryRepository(
    private val readBundled: (UpdateChannel) -> String?,
    private val cache: ReleaseHistoryCache,
    private val fetchHistory: suspend (UpdateChannel) -> List<ReleaseHistoryEntry> = GitHubReleaseHistorySource()::fetch,
) {
    private val refreshMutex = Mutex()

    suspend fun load(channel: UpdateChannel? = null): List<ReleaseHistoryEntry> = withContext(Dispatchers.IO) {
        historyChannels(channel).flatMap(::loadChannel)
    }

    suspend fun refresh(channel: UpdateChannel? = null): ReleaseHistoryRefreshResult = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val failures = mutableMapOf<UpdateChannel, ReleaseHistoryFailure>()
            val entries = historyChannels(channel).flatMap { channel ->
                val local = loadChannel(channel)
                val remote = try {
                    fetchHistory(channel)
                } catch (_: IOException) {
                    failures[channel] = ReleaseHistoryFailure.Network
                    return@flatMap local
                } catch (_: HistoryGitHubException) {
                    failures[channel] = ReleaseHistoryFailure.GitHub
                    return@flatMap local
                } catch (_: JSONException) {
                    failures[channel] = ReleaseHistoryFailure.InvalidHistory
                    return@flatMap local
                }
                currentCoroutineContext().ensureActive()
                if (remote.isEmpty()) return@flatMap local
                val updated = mergeHistory(local, remote)
                try {
                    cache.write(channel, updated)
                    updated
                } catch (_: IOException) {
                    failures[channel] = ReleaseHistoryFailure.LocalWrite
                    local
                }
            }
            ReleaseHistoryRefreshResult(entries, failures)
        }
    }

    private fun loadChannel(channel: UpdateChannel): List<ReleaseHistoryEntry> {
        val bundled = readLocalHistory {
            readBundled(channel)?.let { parseReleaseHistory(it, channel) }.orEmpty()
        }
        val cached = readLocalHistory { cache.read(channel) }
        return mergeHistory(bundled, cached)
    }
}

private fun historyChannels(channel: UpdateChannel?): List<UpdateChannel> =
    if (channel == null) UpdateChannel.entries else listOf(channel)

private fun readLocalHistory(read: () -> List<ReleaseHistoryEntry>): List<ReleaseHistoryEntry> = try {
    read()
} catch (_: IOException) {
    emptyList()
} catch (_: JSONException) {
    emptyList()
}

// Each merge operates on one channel, whose version codes form an independent sequence.
private fun mergeHistory(
    older: List<ReleaseHistoryEntry>,
    newer: List<ReleaseHistoryEntry>,
): List<ReleaseHistoryEntry> {
    val entries = older.associateByTo(mutableMapOf()) { it.versionCode }
    for (entry in newer) {
        val previousDate = entries[entry.versionCode]?.publishedAt
        entries[entry.versionCode] = entry.copy(publishedAt = entry.publishedAt ?: previousDate)
    }
    return entries.values.sortedByDescending { it.versionCode }
}
