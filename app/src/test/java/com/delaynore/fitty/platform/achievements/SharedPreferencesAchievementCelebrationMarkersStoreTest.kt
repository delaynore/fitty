package com.delaynore.fitty.platform.achievements

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.AchievementCutoff
import org.junit.After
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
class SharedPreferencesAchievementCelebrationMarkersStoreTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dbName = "achievements-markers-test.db"

    @After
    fun tearDown() {
        SharedPreferencesAchievementCelebrationMarkersStore.clear(context, dbName)
        SharedPreferencesAchievementCelebrationMarkersStore.clear(context, "$dbName.demo")
    }

    @Test
    fun capturesExistingHistoryAsCutoffOnFirstInitializationAndPersists() {
        val existing = listOf(
            completedSession(id = 1L, finishedAtMillis = 1_000L),
            completedSession(id = 2L, finishedAtMillis = 2_000L),
            completedSession(id = 5L, finishedAtMillis = 2_000L),
        )
        val store = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName, nowMillis = { 5_000L })

        store.ensureHistoryCutoffInitialized(existing)

        assertEquals(
            AchievementCutoff(finishedAtMillis = 2_000L, sessionId = 5L, initializedAtMillis = 5_000L),
            store.historyCutoff.value,
        )
        assertFalse(store.isSessionAfterCutoff(completedSession(id = 2L, finishedAtMillis = 2_000L)))
        assertFalse(store.isSessionAfterCutoff(completedSession(id = 5L, finishedAtMillis = 2_000L)))
        assertTrue(store.isSessionAfterCutoff(completedSession(id = 6L, finishedAtMillis = 2_000L)))
        assertTrue(store.isSessionAfterCutoff(completedSession(id = 1L, finishedAtMillis = 2_001L)))

        // Recreate store to confirm persistence and immutability of cutoff
        val reloaded = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName, nowMillis = { 99_000L })
        val laterSessions = existing + completedSession(id = 10L, finishedAtMillis = 9_000L)
        reloaded.ensureHistoryCutoffInitialized(laterSessions)
        assertEquals(
            AchievementCutoff(finishedAtMillis = 2_000L, sessionId = 5L, initializedAtMillis = 5_000L),
            reloaded.historyCutoff.value,
        )
        assertTrue(reloaded.isSessionAfterCutoff(completedSession(id = 10L, finishedAtMillis = 9_000L)))
    }

    @Test
    fun freshInstallWithEmptyHistoryCelebratesFirstFutureWorkout() {
        val store = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName)

        store.ensureHistoryCutoffInitialized(emptyList())

        assertNull(store.historyCutoff.value)
        val firstWorkout = completedSession(id = 1L, finishedAtMillis = 1_000L)
        assertTrue(store.isSessionAfterCutoff(firstWorkout))

        // Subsequent launch with that workout already present must NOT freeze it as pre-upgrade cutoff
        val reloaded = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName)
        reloaded.ensureHistoryCutoffInitialized(listOf(firstWorkout))
        assertNull(reloaded.historyCutoff.value)
        assertTrue(reloaded.isSessionAfterCutoff(firstWorkout))
    }

    @Test
    fun isolatesMarkersByDatabaseNameAndClearWipesOnlyTargetDatabase() {
        val mainStore = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName, nowMillis = { 10_000L })
        val demoStore = SharedPreferencesAchievementCelebrationMarkersStore(context, "$dbName.demo", nowMillis = { 20_000L })

        mainStore.ensureHistoryCutoffInitialized(listOf(completedSession(id = 1L, finishedAtMillis = 1_000L)))
        mainStore.markAnniversaryShown(1)
        demoStore.ensureHistoryCutoffInitialized(listOf(completedSession(id = 9L, finishedAtMillis = 9_000L)))
        demoStore.markAnniversaryShown(2)

        assertEquals(setOf(1), mainStore.shownAnniversaryYears.value)
        assertEquals(setOf(2), demoStore.shownAnniversaryYears.value)

        SharedPreferencesAchievementCelebrationMarkersStore.clear(context, "$dbName.demo")
        val reloadedMain = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName)
        val reloadedDemo = SharedPreferencesAchievementCelebrationMarkersStore(context, "$dbName.demo")

        assertEquals(AchievementCutoff(1_000L, 1L, initializedAtMillis = 10_000L), reloadedMain.historyCutoff.value)
        assertEquals(setOf(1), reloadedMain.shownAnniversaryYears.value)
        assertNull(reloadedDemo.historyCutoff.value)
        assertTrue(reloadedDemo.shownAnniversaryYears.value.isEmpty())
    }

    private fun completedSession(id: Long, finishedAtMillis: Long) = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День А",
            finishedAtMillis = finishedAtMillis,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = id * 10,
                name = "Жим штанги лёжа",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 10))),
            ),
        ),
    )
}
