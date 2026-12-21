package com.delaynore.fitty.data.updates

import android.content.Context
import android.os.Build
import com.delaynore.fitty.BuildConfig
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.ProtocolException
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal const val GITHUB_RELEASES_URL = "https://api.github.com/repos/delaynore/fitty/releases"
private const val LATEST_RELEASE_URL = "$GITHUB_RELEASES_URL/latest"
private const val RELEASES_LIST_URL = "$GITHUB_RELEASES_URL?per_page=20"
private const val RELEASE_DOWNLOAD_PATH = "/delaynore/fitty/releases/download/"
private const val REQUEST_TIMEOUT_MILLIS = 10_000
internal const val MAX_DOWNLOAD_REDIRECTS = 5

internal enum class UpdateChannel(val releaseUrl: String, val apkRegex: Regex, val historyFileStem: String) {
    Stable(
        LATEST_RELEASE_URL,
        Regex("""fitty-([1-9][0-9]*)(?:-(arm64-v8a|armeabi-v7a|x86_64|x86))?\.apk"""),
        "stable",
    ),
    Prerelease(
        RELEASES_LIST_URL,
        Regex("""fitty-prerelease-([1-9][0-9]*)(?:-(arm64-v8a|armeabi-v7a|x86_64|x86))?\.apk"""),
        "prerelease",
    ),
}

internal val currentUpdateChannel: UpdateChannel =
    if (BuildConfig.PRERELEASE_UPDATES) UpdateChannel.Prerelease else UpdateChannel.Stable

internal data class GitHubReleaseResponse(val status: Int, val body: String = "", val hasNextPage: Boolean = false)

internal class GitHubUpdateService(
    context: Context,
    private val channel: UpdateChannel = currentUpdateChannel,
    private val supportedAbis: () -> List<String> = { Build.SUPPORTED_ABIS.toList() },
    private val fetchApk: suspend (FittyUpdate, File, (Int) -> Unit) -> Unit = { update, file, progress ->
        downloadReleaseApk(update, file, progress)
    },
) : UpdateService {
    private val cache = UpdateApkCache(context)

    override suspend fun checkForUpdate(installedVersionCode: Long): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            checkLatestRelease(installedVersionCode, channel, supportedAbis()) {
                requestRelease(channel.releaseUrl)
            }
        }

    override suspend fun pruneAbandonedDownloads(pendingPermissionApk: File?) =
        cache.pruneAbandonedDownloads(pendingPermissionApk)

    override suspend fun download(
        update: FittyUpdate,
        installedVersionCode: Long,
        onProgress: (Int) -> Unit,
    ): UpdateDownloadResult =
        cache.download(update, installedVersionCode) { apk -> fetchApk(update, apk, onProgress) }

    override suspend fun deleteApk(apk: File) = cache.deleteApk(apk)

}

internal fun checkLatestRelease(
    installedVersionCode: Long,
    fetchLatestRelease: () -> GitHubReleaseResponse,
): UpdateCheckResult = checkLatestRelease(installedVersionCode, UpdateChannel.Stable, emptyList(), fetchLatestRelease)

internal fun checkLatestRelease(
    installedVersionCode: Long,
    channel: UpdateChannel,
    supportedAbis: List<String> = emptyList(),
    fetchLatestRelease: () -> GitHubReleaseResponse,
): UpdateCheckResult {
    val response = try {
        fetchLatestRelease()
    } catch (_: IOException) {
        return UpdateCheckResult.Failed(UpdateCheckFailure.Network)
    }
    return when (response.status) {
        HttpURLConnection.HTTP_OK -> when (channel) {
            UpdateChannel.Stable -> parseRelease(response.body, installedVersionCode, channel, supportedAbis)
            UpdateChannel.Prerelease -> parsePrereleaseList(response.body, installedVersionCode, channel, supportedAbis)
        }
        HttpURLConnection.HTTP_NOT_FOUND -> UpdateCheckResult.NoStableRelease
        else -> UpdateCheckResult.Failed(UpdateCheckFailure.GitHub)
    }
}

private fun parsePrereleaseList(
    body: String,
    installedVersionCode: Long,
    channel: UpdateChannel,
    supportedAbis: List<String>,
): UpdateCheckResult {
    return try {
        val releases = JSONArray(body)
        for (i in 0 until releases.length()) {
            val release = releases.getJSONObject(i)
            if (!release.getBoolean("draft") && release.getBoolean("prerelease")) {
                return parseReleaseObject(release, installedVersionCode, channel, supportedAbis)
            }
        }
        UpdateCheckResult.NoStableRelease
    } catch (_: JSONException) {
        UpdateCheckResult.Failed(UpdateCheckFailure.GitHub)
    }
}

private fun parseRelease(
    body: String,
    installedVersionCode: Long,
    channel: UpdateChannel,
    supportedAbis: List<String>,
): UpdateCheckResult {
    return try {
        val release = JSONObject(body)
        if (release.getBoolean("draft") || release.getBoolean("prerelease")) {
            return UpdateCheckResult.NoStableRelease
        }
        parseReleaseObject(release, installedVersionCode, channel, supportedAbis)
    } catch (_: JSONException) {
        UpdateCheckResult.Failed(UpdateCheckFailure.GitHub)
    }
}

private fun parseReleaseObject(
    release: JSONObject,
    installedVersionCode: Long,
    channel: UpdateChannel,
    supportedAbis: List<String>,
): UpdateCheckResult {
    val assets = release.getJSONArray("assets")
    val candidates = (0 until assets.length()).mapNotNull { parseApk(assets.getJSONObject(it), channel.apkRegex) }
    val apk = selectApkForDevice(candidates, supportedAbis)
        ?: return UpdateCheckResult.Failed(UpdateCheckFailure.MissingApk)
    if (apk.versionCode <= installedVersionCode) return UpdateCheckResult.UpToDate

    val versionName = (release.opt("name") as? String)?.takeIf { it.isNotBlank() }
        ?: return UpdateCheckResult.Failed(UpdateCheckFailure.GitHub)
    return UpdateCheckResult.Available(FittyUpdate(versionName, apk.versionCode, apk.url, apk.sizeBytes))
}

private fun selectApkForDevice(candidates: List<ReleaseApk>, supportedAbis: List<String>): ReleaseApk? {
    if (candidates.isEmpty()) return null
    if (candidates.mapTo(mutableSetOf()) { it.versionCode }.size != 1) return null
    val byAbi = LinkedHashMap<String?, ReleaseApk>(candidates.size)
    for (candidate in candidates) {
        if (byAbi.put(candidate.abi, candidate) != null) return null
    }
    for (abi in supportedAbis) {
        byAbi[abi]?.let { return it }
    }
    return byAbi[null]
}

internal suspend fun downloadReleaseApk(
    update: FittyUpdate,
    destination: File,
    onProgress: (Int) -> Unit,
    // UpdateApkCache invokes the production fetcher on Dispatchers.IO.
    @Suppress("BlockingMethodInNonBlockingContext")
    openConnection: (URL) -> HttpsURLConnection = { it.openConnection() as HttpsURLConnection },
) = coroutineScope {
    var url = URL(update.apkUrl)
    repeat(MAX_DOWNLOAD_REDIRECTS + 1) {
        if (url.protocol != "https" || url.host.isBlank() || url.userInfo != null) {
            throw ApkDownloadException(UpdateDownloadFailure.Delivery)
        }
        currentCoroutineContext().ensureActive()
        val connection = openConnection(url)
        val transfer = this
        val disconnectOnCancel = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                if (!transfer.isActive) connection.disconnect()
            }
        }
        try {
            connection.configureReleaseRequest()
            currentCoroutineContext().ensureActive()
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val expectedBytes = connection.contentLengthLong.takeIf { it >= 0 } ?: update.apkSizeBytes
                    var receivedBytes = 0L
                    var lastPercent = 0
                    if (expectedBytes != null && expectedBytes > 0) onProgress(lastPercent)
                    connection.inputStream.use { input ->
                        writeToCache {
                            destination.outputStream().buffered().use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val count = try {
                                        input.read(buffer)
                                    } catch (failure: IOException) {
                                        throw ApkDownloadException(transferFailure(failure))
                                    }
                                    currentCoroutineContext().ensureActive()
                                    if (count == -1) break
                                    output.write(buffer, 0, count)
                                    receivedBytes += count
                                    if (expectedBytes != null && expectedBytes > 0) {
                                        val percent = (receivedBytes * 100.0 / expectedBytes).toInt().coerceAtMost(100)
                                        if (percent != lastPercent) {
                                            lastPercent = percent
                                            onProgress(percent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (expectedBytes != null && receivedBytes != expectedBytes) {
                        throw ApkDownloadException(UpdateDownloadFailure.Delivery)
                    }
                    return@coroutineScope
                }
                301, 302, 303, 307, 308 -> {
                    val location = connection.getHeaderField("Location")
                        ?: throw ApkDownloadException(UpdateDownloadFailure.Delivery)
                    url = URL(url, location)
                }
                else -> throw ApkDownloadException(UpdateDownloadFailure.Delivery)
            }
        } finally {
            disconnectOnCancel.cancel()
            connection.disconnect()
        }
    }
    throw ApkDownloadException(UpdateDownloadFailure.Delivery)
}

internal class ApkDownloadException(val reason: UpdateDownloadFailure) : Exception()

internal fun transferFailure(failure: IOException): UpdateDownloadFailure = when (failure) {
    is EOFException, is MalformedURLException, is ProtocolException -> UpdateDownloadFailure.Delivery
    else -> UpdateDownloadFailure.Network
}

private data class ReleaseApk(val versionCode: Long, val abi: String?, val url: String, val sizeBytes: Long?)

private fun parseApk(asset: JSONObject, apkName: Regex): ReleaseApk? {
    val name = asset.optString("name")
    val match = apkName.matchEntire(name) ?: return null
    val versionCode = match.groupValues[1].toLongOrNull() ?: return null
    val abi = match.groupValues[2].ifEmpty { null }
    if (asset.optString("state") != "uploaded") return null

    val apkUrl = releaseDownloadUrl(asset, name) ?: return null
    val sizeBytes = (asset.opt("size") as? Number)?.toLong()?.takeIf { it > 0 }
    return ReleaseApk(versionCode, abi, apkUrl, sizeBytes)
}

internal fun releaseDownloadUrl(asset: JSONObject, name: String): String? {
    val url = asset.optString("browser_download_url")
    val uri = try {
        URI(url)
    } catch (_: URISyntaxException) {
        return null
    }
    val path = uri.rawPath.orEmpty()
    if (uri.scheme != "https" || uri.host != "github.com" || uri.userInfo != null || uri.port != -1 ||
        uri.rawQuery != null || uri.rawFragment != null ||
        !path.startsWith(RELEASE_DOWNLOAD_PATH) || !path.endsWith("/$name")
    ) {
        return null
    }
    return url
}

internal fun requestRelease(url: String): GitHubReleaseResponse {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.configureReleaseRequest()
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("X-GitHub-Api-Version", "2026-03-10")
        val status = connection.responseCode
        val body = if (status == HttpURLConnection.HTTP_OK) {
            connection.inputStream.bufferedReader().use { it.readText() }
        } else {
            ""
        }
        val hasNextPage = connection.getHeaderField("Link").orEmpty().contains("rel=\"next\"")
        return GitHubReleaseResponse(status, body, hasNextPage)
    } finally {
        connection.disconnect()
    }
}

internal fun HttpURLConnection.configureReleaseRequest() {
    connectTimeout = REQUEST_TIMEOUT_MILLIS
    readTimeout = REQUEST_TIMEOUT_MILLIS
    instanceFollowRedirects = false
    setRequestProperty("User-Agent", "Fitty")
}
