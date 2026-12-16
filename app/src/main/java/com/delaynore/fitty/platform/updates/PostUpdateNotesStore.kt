package com.delaynore.fitty.platform.updates

import android.content.Context
import android.content.pm.PackageInfo
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat

internal class PostUpdateNotesStore(context: Context, packageInfo: PackageInfo) {
    val versionCode = PackageInfoCompat.getLongVersionCode(packageInfo)
    val versionName = packageInfo.versionName.orEmpty()
    private val packageWasUpdated = packageInfo.lastUpdateTime > packageInfo.firstInstallTime
    private val preferences = context.getSharedPreferences("post-update-notes", Context.MODE_PRIVATE)

    fun pending(): PendingUpdateNotes? {
        val previous = preferences.getLong(LAST_SEEN_VERSION, 0).takeIf { it > 0 }
        return when {
            previous != null && previous < versionCode -> PendingUpdateNotes(previous)
            previous == null && packageWasUpdated -> PendingUpdateNotes(previousVersionCode = null)
            else -> {
                if (previous == null) markShown()
                null
            }
        }
    }

    fun markShown() {
        // Keep the high-water mark if an older APK is installed on a development device.
        if (versionCode > preferences.getLong(LAST_SEEN_VERSION, 0)) {
            preferences.edit { putLong(LAST_SEEN_VERSION, versionCode) }
        }
    }

    private companion object {
        const val LAST_SEEN_VERSION = "lastSeenVersion"
    }
}

internal data class PendingUpdateNotes(val previousVersionCode: Long?)
