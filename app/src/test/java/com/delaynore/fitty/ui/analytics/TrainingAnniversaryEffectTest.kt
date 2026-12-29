package com.delaynore.fitty.ui.analytics

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.InProgressWorkout
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.WorkoutPreferencesStore
import com.delaynore.fitty.platform.achievements.SharedPreferencesAchievementCelebrationMarkersStore
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w480dp-h960dp")
class TrainingAnniversaryEffectTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dbName = "training-anniversary-effect-test.db"
    private val utc: ZoneId = ZoneId.of("UTC")

    @After
    fun tearDown() {
        SharedPreferencesAchievementCelebrationMarkersStore.clear(context, dbName)
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    private fun millis(date: LocalDate): Long =
        ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, 12, 0, 0, 0, utc)
            .toInstant()
            .toEpochMilli()

    private fun completedSession(id: Long, date: LocalDate, weightKg: Double): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = id,
            programName = "Силовая",
            dayName = "День $id",
            startedAtMillis = millis(date) - 45 * 60_000L,
            finishedAtMillis = millis(date),
        ),
        exercises = listOf(
            WorkoutExercise(
                id = id * 10,
                name = "Жим штанги лёжа",
                catalogExerciseId = "barbell-bench-press",
                catalogVariantId = "barbell-bench-press:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
                sets = listOf(LoggedSet(1, SetResult.WeightAndReps(weightKg, 10), id = id * 100 + 1)),
            ),
        ),
    )

    private class FakePreferencesStore(
        initial: WorkoutPreferences = WorkoutPreferences(),
    ) : WorkoutPreferencesStore {
        private val state = MutableStateFlow(initial)
        override val preferences: StateFlow<WorkoutPreferences> = state.asStateFlow()
        override fun update(transform: (WorkoutPreferences) -> WorkoutPreferences) {
            state.value = transform(state.value)
        }
    }

    @Test
    fun showsOnceOnRootAfterWorkoutFinishesAndDoesNotReappearAfterDismiss() {
        val d1 = LocalDate.of(2025, 1, 10)
        val d2 = LocalDate.of(2025, 6, 10)
        val today = LocalDate.of(2026, 1, 10)
        val sessions = MutableStateFlow(
            listOf(
                completedSession(1L, d1, 60.0),
                completedSession(2L, d2, 80.0),
            ),
        )
        val activeWorkout = MutableStateFlow<InProgressWorkout?>(InProgressWorkout(99L, "День", 1))
        val workouts = object : WorkoutsRepository by FakeWorkoutsRepository() {
            override val completedWorkouts = sessions
            override val inProgressWorkout = activeWorkout
        }
        val markers = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName)
        // Fresh install: empty cutoff initialized before historic workouts arrived
        markers.ensureHistoryCutoffInitialized(emptyList())
        val prefs = FakePreferencesStore(WorkoutPreferences(celebrateAchievementsEnabled = true))

        var homeVisible by mutableStateOf(true)
        var suppressed by mutableStateOf(false)
        val viewModel = TrainingAnniversaryViewModel(
            workouts = workouts,
            markersStore = markers,
            preferencesStore = prefs,
            today = { today },
            zoneId = { utc },
        )

        compose.setContent {
            FittyTheme {
                TrainingAnniversaryEffect(
                    viewModel = viewModel,
                    workouts = workouts,
                    homeVisible = homeVisible,
                    suppressed = suppressed,
                )
            }
        }

        // Deferred while workout is active
        compose.waitUntil(3_000) { viewModel.pendingAnniversary.value != null }
        compose.onNodeWithTag("training-anniversary-sheet").assertDoesNotExist()

        // Deferred while away from Home tab
        compose.runOnIdle { homeVisible = false }
        compose.runOnIdle { activeWorkout.value = null }
        compose.onNodeWithTag("training-anniversary-sheet").assertDoesNotExist()

        // Deferred while suppressed (e.g. PostUpdateNotesEffect visible)
        compose.runOnIdle {
            suppressed = true
            homeVisible = true
        }
        compose.onNodeWithTag("training-anniversary-sheet").assertDoesNotExist()

        // Shown once safe at root
        compose.runOnIdle { suppressed = false }
        compose.onNodeWithTag("training-anniversary-sheet").assertIsDisplayed()
        compose.onNodeWithText("1 год тренировок").assertIsDisplayed()
        compose.onNodeWithText("1,4 т").assertIsDisplayed()
        compose.runOnIdle { assertTrue(1 in markers.shownAnniversaryYears.value) }

        // Dismiss -> closes sheet and does not reappear on new ViewModel
        compose.onNodeWithTag("training-anniversary-dismiss").performClick()
        compose.onNodeWithTag("training-anniversary-sheet").assertDoesNotExist()
    }

    @Test
    fun suppressesRetrospectiveAnniversaryAlreadyPassedBeforeUpgradeCutoff() {
        val d1 = LocalDate.of(2024, 1, 10)
        val d2 = LocalDate.of(2025, 2, 10)
        val today = LocalDate.of(2025, 3, 1)
        val existing = listOf(
            completedSession(1L, d1, 60.0),
            completedSession(2L, d2, 80.0),
        )
        val sessions = MutableStateFlow(existing)
        val activeWorkout = MutableStateFlow<InProgressWorkout?>(null)
        val workouts = object : WorkoutsRepository by FakeWorkoutsRepository() {
            override val completedWorkouts = sessions
            override val inProgressWorkout = activeWorkout
        }
        val markers = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName)
        markers.ensureHistoryCutoffInitialized(existing)
        val prefs = FakePreferencesStore()
        val viewModel = TrainingAnniversaryViewModel(
            workouts = workouts,
            markersStore = markers,
            preferencesStore = prefs,
            today = { today },
            zoneId = { utc },
        )

        compose.setContent {
            FittyTheme {
                TrainingAnniversaryEffect(
                    viewModel = viewModel,
                    workouts = workouts,
                    homeVisible = true,
                )
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag("training-anniversary-sheet").assertDoesNotExist()
    }

    @Test
    fun stillShowsSummarySheetWithoutFestiveAnimationWhenSettingOffOrSystemScaleZero() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val d1 = LocalDate.of(2025, 1, 10)
        val today = LocalDate.of(2026, 1, 10)
        val sessions = MutableStateFlow(listOf(completedSession(1L, d1, 60.0)))
        val activeWorkout = MutableStateFlow<InProgressWorkout?>(null)
        val workouts = object : WorkoutsRepository by FakeWorkoutsRepository() {
            override val completedWorkouts = sessions
            override val inProgressWorkout = activeWorkout
        }
        val markers = SharedPreferencesAchievementCelebrationMarkersStore(context, dbName)
        markers.ensureHistoryCutoffInitialized(emptyList())
        val prefs = FakePreferencesStore(WorkoutPreferences(celebrateAchievementsEnabled = false))
        val viewModel = TrainingAnniversaryViewModel(
            workouts = workouts,
            markersStore = markers,
            preferencesStore = prefs,
            today = { today },
            zoneId = { utc },
        )

        compose.setContent {
            FittyTheme {
                TrainingAnniversaryEffect(
                    viewModel = viewModel,
                    workouts = workouts,
                    homeVisible = true,
                )
            }
        }

        compose.waitUntil(3_000) { viewModel.pendingAnniversary.value != null }
        compose.onNodeWithTag("training-anniversary-sheet").assertIsDisplayed()
        compose.onNodeWithText("1 год тренировок").assertIsDisplayed()
    }
}
