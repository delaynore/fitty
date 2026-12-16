package com.delaynore.fitty.data.updates

import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal class GitHubReleaseHistorySource(
    private val fetchReleases: (String) -> GitHubReleaseResponse = ::requestRelease,
    private val fetchAsset: (String) -> String = ::requestHistoryAsset,
) {
    suspend fun fetch(channel: UpdateChannel): List<ReleaseHistoryEntry> {
        var page = 1
        var latest: PublishedHistoryAsset? = null
        do {
            currentCoroutineContext().ensureActive()
            val url = when (channel) {
                UpdateChannel.Stable -> channel.releaseUrl
                UpdateChannel.Prerelease -> "$GITHUB_RELEASES_URL?per_page=100&page=$page"
            }
            val response = fetchReleases(url)
            if (response.status == HttpURLConnection.HTTP_NOT_FOUND && channel == UpdateChannel.Stable) {
                return emptyList()
            }
            if (response.status != HttpURLConnection.HTTP_OK) throw HistoryGitHubException()

            val releases = when (channel) {
                UpdateChannel.Stable -> listOf(JSONObject(response.body))
                UpdateChannel.Prerelease -> JSONArray(response.body).let { array ->
                    List(array.length()) { array.getJSONObject(it) }
                }
            }
            val pageLatest = releases.mapNotNull { findHistoryAsset(it, channel) }.maxByOrNull { it.versionCode }
            if (pageLatest != null && pageLatest.versionCode > (latest?.versionCode ?: 0)) latest = pageLatest
            page++
        } while (channel == UpdateChannel.Prerelease && response.hasNextPage)

        val release = latest ?: return emptyList()
        currentCoroutineContext().ensureActive()
        val history = parseReleaseHistory(fetchAsset(release.url), channel)
        val current = history.firstOrNull()?.takeIf { it.versionCode == release.versionCode }
            ?: throw JSONException("History does not match the published build")
        return listOf(current.copy(publishedAt = release.publishedAt)) + history.drop(1)
    }
}

internal class HistoryGitHubException : Exception()

private data class PublishedHistoryAsset(val url: String, val versionCode: Long, val publishedAt: Instant)

private fun findHistoryAsset(release: JSONObject, channel: UpdateChannel): PublishedHistoryAsset? {
    if (release.getBoolean("draft") || release.getBoolean("prerelease") != (channel == UpdateChannel.Prerelease)) {
        return null
    }
    val assets = release.getJSONArray("assets")
    val uploaded = List(assets.length()) { assets.getJSONObject(it) }.filter { it.optString("state") == "uploaded" }
    val name = "${channel.historyFileStem}-history.json"
    val historyAssets = uploaded.filter { it.optString("name") == name }
    if (historyAssets.isEmpty()) return null
    val asset = historyAssets.singleOrNull() ?: throw JSONException("Duplicate history assets")
    val url = releaseDownloadUrl(asset, name) ?: throw JSONException("Invalid history URL")
    val versionCode = uploaded.mapNotNull { apk ->
        channel.apkRegex.matchEntire(apk.optString("name"))?.groupValues?.get(1)?.toLongOrNull()
    }.singleOrNull() ?: throw JSONException("Expected one APK alongside history")
    return PublishedHistoryAsset(url, versionCode, parseHistoryDate(release.getString("published_at")))
}

private fun requestHistoryAsset(downloadUrl: String): String {
    var url = URL(downloadUrl)
    repeat(MAX_DOWNLOAD_REDIRECTS + 1) {
        if (url.protocol != "https" || url.host.isBlank() || url.userInfo != null) throw HistoryGitHubException()
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.configureReleaseRequest()
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> return connection.inputStream.bufferedReader().use { it.readText() }
                301, 302, 303, 307, 308 -> {
                    val location = connection.getHeaderField("Location") ?: throw HistoryGitHubException()
                    url = URL(url, location)
                }
                else -> throw HistoryGitHubException()
            }
        } finally {
            connection.disconnect()
        }
    }
    throw HistoryGitHubException()
}
