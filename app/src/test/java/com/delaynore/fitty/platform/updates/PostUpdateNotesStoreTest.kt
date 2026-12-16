package com.delaynore.fitty.platform.updates

import android.content.Context
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PostUpdateNotesStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun cleanFirstLaunchRecordsBaselineWithoutShowingNotes() {
        assertNull(store(4).pending())
        assertEquals(PendingUpdateNotes(4), store(7, updated = true).pending())
    }

    @Test
    fun upgradeWithoutBaselineStaysPendingAcrossRestartUntilShown() {
        assertEquals(PendingUpdateNotes(null), store(6, updated = true).pending())

        val reopened = store(6, updated = true)
        assertEquals(PendingUpdateNotes(null), reopened.pending())
        reopened.markShown()

        assertNull(store(6, updated = true).pending())
        assertEquals(PendingUpdateNotes(6), store(8, updated = true).pending())
    }

    @Test
    fun anotherUpgradeWhileNotesAreDeferredKeepsTheOriginalBaseline() {
        assertNull(store(4).pending())
        assertEquals(PendingUpdateNotes(4), store(6, updated = true).pending())
        assertEquals(PendingUpdateNotes(4), store(8, updated = true).pending())
    }

    @Test
    fun reinstallAndDowngradeDoNotTriggerNotesOrResetBaseline() {
        assertNull(store(7).pending())
        assertNull(store(7, updated = true).pending())
        assertNull(store(6, updated = true).pending())
        assertEquals(PendingUpdateNotes(7), store(8, updated = true).pending())
    }

    private fun store(code: Long, updated: Boolean = false): PostUpdateNotesStore =
        PostUpdateNotesStore(
            context,
            PackageInfo().apply {
                setLongVersionCode(code)
                versionName = "2.$code"
                firstInstallTime = 100
                lastUpdateTime = if (updated) 200 else firstInstallTime
            },
        )
}
