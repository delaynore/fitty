package com.delaynore.fitty.ui.settings

import android.content.Context
import android.content.pm.PackageInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.updates.ReleaseHistoryCache
import com.delaynore.fitty.data.updates.ReleaseHistoryRepository
import com.delaynore.fitty.data.updates.UpdateChannel
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.InProgressWorkout
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.platform.updates.PostUpdateNotesStore
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w480dp-h960dp")
class PostUpdateNotesEffectTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun postUpdateNotesWaitForTheWorkoutAndReturnToHome() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = PostUpdateNotesStore(
            context,
            PackageInfo().apply {
                setLongVersionCode(9)
                versionName = "2.9"
                firstInstallTime = 100
                lastUpdateTime = 200
            },
        )
        val history = ReleaseHistoryRepository(
            readBundled = { null },
            cache = ReleaseHistoryCache(context.cacheDir),
            fetchHistory = { error("Post-update notes must not fetch history") },
        )
        val activeWorkout = MutableStateFlow<InProgressWorkout?>(InProgressWorkout(1, "День", 1))
        val workouts = object : WorkoutsRepository by FakeWorkoutsRepository() {
            override val inProgressWorkout = activeWorkout
        }
        var homeVisible by mutableStateOf(true)
        var openedHistory = false
        lateinit var notes: PostUpdateNotesViewModel

        compose.setContent {
            FittyTheme {
                notes = viewModel { PostUpdateNotesViewModel(store, history, UpdateChannel.Stable) }
                PostUpdateNotesEffect(notes, workouts, homeVisible) { openedHistory = true }
            }
        }

        compose.waitUntil(5_000) { notes.entries.value != null }
        compose.onNodeWithText("Что нового").assertDoesNotExist()

        compose.runOnIdle { homeVisible = false }
        compose.runOnIdle { activeWorkout.value = null }
        compose.onNodeWithText("Что нового").assertDoesNotExist()

        compose.runOnIdle { homeVisible = true }
        compose.onNodeWithText("Версия 2.9 · сборка 9").assertIsDisplayed()
        compose.runOnIdle { assertNull(store.pending()) }
        compose.onNodeWithText("История версий").performClick()
        compose.runOnIdle { assertTrue(openedHistory) }
        compose.onNodeWithText("Что нового").assertDoesNotExist()
    }
}
