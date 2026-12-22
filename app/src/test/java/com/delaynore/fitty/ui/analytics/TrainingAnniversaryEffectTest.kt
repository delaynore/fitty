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
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.delaynore.fitty.domain.AchievementCelebrationMarkers
import com.delaynore.fitty.domain.InMemoryAchievementCelebrationStore
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.domain.initializeAchievementCelebrationCutoff
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w480dp-h960dp")
class TrainingAnniversaryEffectTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneId.of("UTC")
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    @After
    fun tearDown() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    private fun epochAt(date: String, hour: Int = 12): Long =
        LocalDate.parse(date).atTime(hour, 0).atZone(utc).toInstant().toEpochMilli()

    private fun benchSession(id: Long, date: String, weight: Double, reps: Int): WorkoutSession =
        WorkoutSession(
            summary = WorkoutSummary(
                id = id,
                programName = "Силовая",
                dayName = "День А",
                startedAtMillis = epochAt(date) - 3_600_000L,
                finishedAtMillis = epochAt(date),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = id * 10L,
                    name = "Жим штанги лёжа",
                    catalogExerciseId = "barbell-bench-press",
                    catalogVariantId = "barbell-bench-press:base",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(weight, reps), id = id * 100L + 1)),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Жим штанги лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                    ),
                ),
            ),
        )

    private fun workoutsWith(
        completed: List<WorkoutSession>,
        inProgress: MutableStateFlow<InProgressWorkout?> = MutableStateFlow(null),
    ): WorkoutsRepository {
        val completedFlow = MutableStateFlow(completed)
        return object : WorkoutsRepository by FakeWorkoutsRepository() {
            override val completedWorkouts = completedFlow
            override val inProgressWorkout = inProgress
        }
    }

    @Test
    fun showsAnniversarySummaryOnceWithYearStatsAndDoesNotRepeatAfterDismiss() {
        val s1 = benchSession(1L, "2024-03-10", 60.0, 10) // 600 kg, baseline
        val s2 = benchSession(2L, "2024-09-01", 80.0, 10) // 800 kg, 7 PRs (5 bench + 1 session + 1 week)
        val workouts = workoutsWith(listOf(s1, s2))
        val celebrationStore = InMemoryAchievementCelebrationStore(
            AchievementCelebrationMarkers(historyCutoffMillis = 0L),
        )
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(celebrateAchievements = true))
        val today = LocalDate.parse("2025-03-10")

        var showFirst by mutableStateOf(true)
        compose.setContent {
            FittyTheme {
                if (showFirst) {
                    val vm = viewModel(key = "launch-1") {
                        TrainingAnniversaryViewModel(
                            workouts = workouts,
                            celebrationStore = celebrationStore,
                            preferencesStore = prefs,
                            today = { today },
                            zoneId = { utc },
                        )
                    }
                    TrainingAnniversaryEffect(viewModel = vm, workouts = workouts, homeVisible = true)
                } else {
                    val vm = viewModel(key = "launch-2") {
                        TrainingAnniversaryViewModel(
                            workouts = workouts,
                            celebrationStore = celebrationStore,
                            preferencesStore = prefs,
                            today = { today },
                            zoneId = { utc },
                        )
                    }
                    TrainingAnniversaryEffect(viewModel = vm, workouts = workouts, homeVisible = true)
                }
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertIsDisplayed()
        compose.onNodeWithText("1 год тренировок").assertIsDisplayed()
        compose.onNodeWithTag("anniversary-celebration-festive").assertIsDisplayed()
        compose.onNodeWithTag("anniversary-stat-workouts").assertIsDisplayed()
        compose.onNodeWithTag("anniversary-stat-tonnage").assertIsDisplayed()
        compose.onNodeWithTag("anniversary-stat-prs").assertIsDisplayed()
        compose.onNodeWithText("2").assertIsDisplayed()
        compose.onNodeWithText("1 400 кг").assertIsDisplayed()
        compose.onNodeWithText("7").assertIsDisplayed()

        // Close sheet and confirm persisted marker
        compose.onNodeWithTag("anniversary-dismiss-button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertDoesNotExist()
        assertTrue(celebrationStore.markers.value.isAnniversaryShown(1, LocalDate.parse("2025-03-10")))

        // Simulate app reopen -> must not show again
        compose.runOnIdle { showFirst = false }
        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertDoesNotExist()
    }

    @Test
    fun waitsUntilActiveWorkoutEndsAndHomeIsVisible() {
        val s1 = benchSession(1L, "2024-03-10", 60.0, 10)
        val activeWorkout = MutableStateFlow<InProgressWorkout?>(InProgressWorkout(99L, "День А", 1))
        val workouts = workoutsWith(listOf(s1), activeWorkout)
        val celebrationStore = InMemoryAchievementCelebrationStore(
            AchievementCelebrationMarkers(historyCutoffMillis = 0L),
        )
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(celebrateAchievements = true))
        var homeVisible by mutableStateOf(true)
        val today = LocalDate.parse("2025-03-10")

        compose.setContent {
            FittyTheme {
                val vm = viewModel {
                    TrainingAnniversaryViewModel(
                        workouts = workouts,
                        celebrationStore = celebrationStore,
                        preferencesStore = prefs,
                        today = { today },
                        zoneId = { utc },
                    )
                }
                TrainingAnniversaryEffect(viewModel = vm, workouts = workouts, homeVisible = homeVisible)
            }
        }

        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertDoesNotExist()
        assertFalse(celebrationStore.markers.value.isAnniversaryShown(1, LocalDate.parse("2025-03-10")))

        // Workout ends while user is on Summary (homeVisible = false) -> still waits
        compose.runOnIdle { homeVisible = false }
        compose.runOnIdle { activeWorkout.value = null }
        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertDoesNotExist()

        // Return to Home -> now shows
        compose.runOnIdle { homeVisible = true }
        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertIsDisplayed()
        compose.onNodeWithText("1 год тренировок").assertIsDisplayed()
        assertTrue(celebrationStore.markers.value.isAnniversaryShown(1, LocalDate.parse("2025-03-10")))
    }

    @Test
    fun suppressesRetroactiveAnniversaryBeforeCutoffAndShowsFutureOne() {
        val s1 = benchSession(1L, "2023-01-10", 60.0, 10)
        val s2 = benchSession(2L, "2023-06-01", 70.0, 10)
        val workouts = workoutsWith(listOf(s1, s2))
        val celebrationStore = InMemoryAchievementCelebrationStore(
            AchievementCelebrationMarkers(historyCutoffMillis = null),
        )
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(celebrateAchievements = true))
        var currentDay by mutableStateOf(LocalDate.parse("2025-03-15"))

        initializeAchievementCelebrationCutoff(
            completedSessions = listOf(s1, s2),
            celebrationStore = celebrationStore,
            today = currentDay,
            zoneId = utc,
        )

        compose.setContent {
            FittyTheme {
                val vm = viewModel(key = currentDay.toString()) {
                    TrainingAnniversaryViewModel(
                        workouts = workouts,
                        celebrationStore = celebrationStore,
                        preferencesStore = prefs,
                        today = { currentDay },
                        zoneId = { utc },
                    )
                }
                TrainingAnniversaryEffect(viewModel = vm, workouts = workouts, homeVisible = true)
            }
        }

        // Years 1 and 2 already passed before first update -> suppressed
        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertDoesNotExist()

        // Future Year 3 arrives -> shows once
        compose.runOnIdle { currentDay = LocalDate.parse("2026-01-10") }
        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertIsDisplayed()
        compose.onNodeWithText("3 года тренировок").assertIsDisplayed()
    }

    @Test
    fun respectsCelebrateAchievementsPreferenceAndSystemAnimatorScale() {
        val s1 = benchSession(1L, "2024-03-10", 60.0, 10)
        val workouts = workoutsWith(listOf(s1))
        val prefs = InMemoryWorkoutPreferencesStore(WorkoutPreferences(celebrateAchievements = false))
        val store1 = InMemoryAchievementCelebrationStore(
            AchievementCelebrationMarkers(historyCutoffMillis = 0L),
        )
        val store2 = InMemoryAchievementCelebrationStore(
            AchievementCelebrationMarkers(historyCutoffMillis = 0L),
        )
        val today = LocalDate.parse("2025-03-10")
        var useSystemZero by mutableStateOf(false)

        compose.setContent {
            FittyTheme {
                if (!useSystemZero) {
                    val vm = viewModel(key = "pref-off") {
                        TrainingAnniversaryViewModel(
                            workouts = workouts,
                            celebrationStore = store1,
                            preferencesStore = prefs,
                            today = { today },
                            zoneId = { utc },
                        )
                    }
                    TrainingAnniversaryEffect(viewModel = vm, workouts = workouts, homeVisible = true)
                } else {
                    val vm = viewModel(key = "sys-zero") {
                        TrainingAnniversaryViewModel(
                            workouts = workouts,
                            celebrationStore = store2,
                            preferencesStore = prefs,
                            today = { today },
                            zoneId = { utc },
                        )
                    }
                    TrainingAnniversaryEffect(viewModel = vm, workouts = workouts, homeVisible = true)
                }
            }
        }

        // Setting off -> summary shown, festive animation absent
        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertIsDisplayed()
        compose.onNodeWithTag("anniversary-celebration-festive").assertDoesNotExist()
        compose.onNodeWithTag("anniversary-dismiss-button").performClick()

        // Setting on + system animatorDurationScale = 0 -> summary shown, festive animation absent
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        prefs.update { it.copy(celebrateAchievements = true) }
        compose.runOnIdle { useSystemZero = true }
        compose.waitForIdle()
        compose.onNodeWithTag("anniversary-sheet").assertIsDisplayed()
        compose.onNodeWithTag("anniversary-celebration-festive").assertDoesNotExist()
    }
}
