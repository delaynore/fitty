package com.delaynore.fitty.platform.workout

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.domain.AchievementCelebrationMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedPreferencesAchievementCelebrationStoreTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun freshStoreIsUninitializedAndBlocksCelebrationUntilCutoffInitialized() {
        val store = SharedPreferencesAchievementCelebrationStore(context, "cutoff-fresh.db")

        assertEquals(AchievementCelebrationMarkers(), store.markers.value)
        assertNull(store.markers.value.historyCutoffMillis)
        assertFalse(store.markers.value.isEligibleForCelebration(1000L))
    }

    @Test
    fun initializesCutoffOnceForExistingHistoryAndPersistsAcrossInstances() {
        val store = SharedPreferencesAchievementCelebrationStore(context, "cutoff-existing.db")
        store.ensureHistoryCutoffInitialized(existingLatestFinishedAtMillis = 50_000L)

        // Re-initializing later with a newer or older timestamp must NOT move the cutoff.
        store.ensureHistoryCutoffInitialized(existingLatestFinishedAtMillis = 90_000L)
        store.ensureHistoryCutoffInitialized(existingLatestFinishedAtMillis = null)

        val reloaded = SharedPreferencesAchievementCelebrationStore(context, "cutoff-existing.db")
        assertEquals(50_000L, reloaded.markers.value.historyCutoffMillis)
        assertFalse(reloaded.markers.value.isEligibleForCelebration(49_999L))
        assertFalse(reloaded.markers.value.isEligibleForCelebration(50_000L))
        assertTrue(reloaded.markers.value.isEligibleForCelebration(50_001L))
        assertFalse(reloaded.markers.value.isEligibleForCelebration(null))
    }

    @Test
    fun freshInstallInitializesCutoffToZeroSoFutureWorkoutsCelebrate() {
        val store = SharedPreferencesAchievementCelebrationStore(context, "cutoff-empty.db")
        store.ensureHistoryCutoffInitialized(existingLatestFinishedAtMillis = null)

        assertEquals(0L, store.markers.value.historyCutoffMillis)
        assertFalse(store.markers.value.isEligibleForCelebration(0L))
        assertTrue(store.markers.value.isEligibleForCelebration(1L))
    }

    @Test
    fun persistsShownAnniversaryYearsAndIsolatesByDatabaseName() {
        val primary = SharedPreferencesAchievementCelebrationStore(context, "cutoff-db-a.db")
        val date1 = java.time.LocalDate.parse("2025-03-10")
        val date3 = java.time.LocalDate.parse("2027-03-10")
        primary.ensureHistoryCutoffInitialized(10_000L)
        primary.markAnniversaryShown(1, date1)
        primary.markAnniversaryShown(3, date3)

        val primaryReloaded = SharedPreferencesAchievementCelebrationStore(context, "cutoff-db-a.db")
        assertEquals(10_000L, primaryReloaded.markers.value.historyCutoffMillis)
        assertTrue(primaryReloaded.markers.value.isAnniversaryShown(1, date1))
        assertTrue(primaryReloaded.markers.value.isAnniversaryShown(3, date3))

        val otherDb = SharedPreferencesAchievementCelebrationStore(context, "cutoff-db-b.db")
        assertNull(otherDb.markers.value.historyCutoffMillis)
        assertTrue(otherDb.markers.value.shownAnniversaryKeys.isEmpty())
    }

    @Test
    fun malformedValuesFallBackSafelyAndClearResetsStore() {
        context.getSharedPreferences("cutoff-broken.db.achievements", Context.MODE_PRIVATE).edit()
            .putString("history.cutoffMillis", "bad-value")
            .putStringSet("anniversary.shownKeys", setOf("1:2025-03-10", "oops", "-2:2025-01-01", "0:2025-01-01", "4:2028-03-10"))
            .apply()

        val broken = SharedPreferencesAchievementCelebrationStore(context, "cutoff-broken.db")
        assertNull(broken.markers.value.historyCutoffMillis)
        assertEquals(
            setOf("1:2025-03-10", "4:2028-03-10"),
            broken.markers.value.shownAnniversaryKeys,
        )

        broken.ensureHistoryCutoffInitialized(20_000L)
        broken.markAnniversaryShown(2, java.time.LocalDate.parse("2026-03-10"))
        SharedPreferencesAchievementCelebrationStore.clear(context, "cutoff-broken.db")

        val cleared = SharedPreferencesAchievementCelebrationStore(context, "cutoff-broken.db")
        assertNull(cleared.markers.value.historyCutoffMillis)
        assertTrue(cleared.markers.value.shownAnniversaryKeys.isEmpty())
    }
}
