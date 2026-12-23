package com.delaynore.fitty.ui.analytics

import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMapFacing
import com.delaynore.fitty.domain.MuscleMapRatingSummary
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.MuscleParticipationSummary
import com.delaynore.fitty.domain.WeeklyLoadSummary
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.calendarWeekStart
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MuscleMapScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val zoneId = ZoneId.systemDefault()
    private val today = LocalDate.now(zoneId)

    private fun sampleSession(): WorkoutSession {
        return WorkoutSession(
            summary = WorkoutSummary(
                id = 0L,
                programName = "Силовая",
                dayName = "Грудь",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 1L,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим лёжа",
                    catalogExerciseId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = emptyList(),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Жим лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                    ),
                ),
            ),
        )
    }

    private fun repoWithCompletedWorkout(): Pair<FakeWorkoutsRepository, LocalDate> {
        val repo = FakeWorkoutsRepository(trainingDays = mapOf(1L to sampleSession()))
        val workoutDate = runBlocking {
            val sessionId = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(sessionId).first())
            val exercise = session.exercises.first()
            repo.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
            repo.finishWorkout(sessionId)
            val completed = repo.completedWorkouts.first().first()
            Instant.ofEpochMilli(completed.summary.finishedAtMillis ?: 0L).atZone(zoneId).toLocalDate()
        }
        return repo to workoutDate
    }

    @Test
    fun muscleMapScreen_emptyWeek_showsEmptyStateWithoutViewportOrLegend() {
        val repo = FakeWorkoutsRepository()
        val weekSelection = AnalyticsWeekSelection()
        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = weekSelection,
            today = { today },
            zoneId = { zoneId },
        )

        composeRule.setContent {
            FittyTheme {
                MuscleMapScreen(
                    viewModel = viewModel,
                    onBack = {},
                    muscleMapViewport = { _, _, _, _, _, modifier ->
                        Box(modifier = modifier.testTag("fake-muscle-viewport"))
                    },
                )
            }
        }

        composeRule.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Нет тренировок за период").assertIsDisplayed()
        composeRule.onNodeWithTag("fake-muscle-viewport").assertDoesNotExist()
        composeRule.onNodeWithTag("muscle-map-legend").assertDoesNotExist()
    }

    @Test
    fun muscleMapScreen_weekWithWorkouts_showsLegendAndFixedHeightWeekSwitcher() {
        val (repo, workoutDate) = repoWithCompletedWorkout()
        val weekSelection = AnalyticsWeekSelection()
        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = weekSelection,
            today = { workoutDate },
            zoneId = { zoneId },
        )

        composeRule.setContent {
            FittyTheme {
                MuscleMapScreen(
                    viewModel = viewModel,
                    onBack = {},
                    muscleMapViewport = { _, _, _, _, _, modifier ->
                        Box(modifier = modifier.testTag("fake-muscle-viewport"))
                    },
                )
            }
        }

        composeRule.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fake-muscle-viewport").assertIsDisplayed()
        composeRule.onNodeWithTag("muscle-map-legend").assertIsDisplayed()
        composeRule.onNodeWithText("0").assertIsDisplayed()
        composeRule.onNodeWithText("1–3").assertIsDisplayed()
        composeRule.onNodeWithText("4–7").assertIsDisplayed()
        composeRule.onNodeWithText("8+").assertIsDisplayed()
        composeRule.onNodeWithText("вспомогательные").assertIsDisplayed()

        val currentWeekHeight = composeRule.onNodeWithTag("muscle-map-week-bar")
            .getUnclippedBoundsInRoot()
            .let { it.bottom - it.top }

        composeRule.onNodeWithContentDescription("Предыдущая неделя").performClick()
        composeRule.waitForIdle()

        val pastWeekHeight = composeRule.onNodeWithTag("muscle-map-week-bar")
            .getUnclippedBoundsInRoot()
            .let { it.bottom - it.top }

        assertEquals(currentWeekHeight, pastWeekHeight)
        assertEquals(calendarWeekStart(workoutDate).minusWeeks(1), weekSelection.selectedWeekStart.value)
    }

    @Test
    fun muscleMapScreen_controlsUpdateViewportStateAndFullscreen() {
        val (repo, workoutDate) = repoWithCompletedWorkout()
        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = AnalyticsWeekSelection(),
            today = { workoutDate },
            zoneId = { zoneId },
        )

        var lastFacing: MuscleMapFacing? = null
        var lastCamera: MuscleMapCameraState? = null

        composeRule.setContent {
            FittyTheme {
                MuscleMapScreen(
                    viewModel = viewModel,
                    onBack = {},
                    muscleMapViewport = { _, facing, camera, _, _, modifier ->
                        lastFacing = facing
                        lastCamera = camera
                        Box(modifier = modifier.testTag("fake-muscle-viewport")) {
                            Text("facing=${facing.name},zoom=${camera.zoom}")
                        }
                    },
                )
            }
        }

        composeRule.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        composeRule.waitForIdle()
        assertEquals(MuscleMapFacing.FRONT, lastFacing)
        assertEquals(1f, lastCamera?.zoom ?: 0f, 0.01f)

        composeRule.onNodeWithTag("muscle-map-facing-back").performClick()
        composeRule.waitForIdle()
        assertEquals(MuscleMapFacing.BACK, lastFacing)
        assertEquals(180f, lastCamera?.yawDegrees ?: -1f, 0.01f)

        composeRule.onNodeWithTag("muscle-map-zoom-in").performClick()
        composeRule.waitForIdle()
        assertTrue((lastCamera?.zoom ?: 0f) > 1f)

        composeRule.onNodeWithTag("muscle-map-reset").performClick()
        composeRule.waitForIdle()
        assertEquals(MuscleMapFacing.FRONT, lastFacing)
        assertEquals(1f, lastCamera?.zoom ?: 0f, 0.01f)
        assertEquals(0f, lastCamera?.verticalPan ?: -1f, 0.01f)

        composeRule.onNodeWithTag("muscle-map-fullscreen-open").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("muscle-map-fullscreen-close").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("fake-muscle-viewport")).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("muscle-map-fullscreen-close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("muscle-map-fullscreen-open").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("fake-muscle-viewport")).fetchSemanticsNodes().size)
    }

    @Test
    fun muscleMapScreen_ratingCard_filtersExpandsAndNavigatesToExerciseDetails() {
        val session = WorkoutSession(
            summary = WorkoutSummary(
                id = 0L,
                programName = "Силовая",
                dayName = "Грудь и руки",
                finishedAtMillis = null,
                programId = 1L,
                trainingDayId = 1L,
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 1L,
                    name = "Жим лёжа",
                    catalogExerciseId = "bench",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = emptyList(),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Жим лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                        muscles = MuscleMarkup(
                            primary = setOf(MuscleId.CHEST),
                            assisting = setOf(MuscleId.TRICEPS),
                        ),
                    ),
                ),
            ),
        )
        val repo = FakeWorkoutsRepository(trainingDays = mapOf(1L to session))
        val workoutDate = runBlocking {
            val sessionId = checkNotNull(repo.startWorkout(1L))
            val started = checkNotNull(repo.observeWorkout(sessionId).first())
            val exercise = started.exercises.first()
            repo.logSet(sessionId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
            repo.logSet(sessionId, exercise, LoggedSet(2, SetResult.WeightAndReps(60.0, 10)))
            repo.finishWorkout(sessionId)
            val completed = repo.completedWorkouts.first().first()
            Instant.ofEpochMilli(completed.summary.finishedAtMillis ?: 0L).atZone(zoneId).toLocalDate()
        }
        val weekSelection = AnalyticsWeekSelection().apply {
            select(calendarWeekStart(workoutDate))
        }
        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = weekSelection,
            today = { workoutDate },
            zoneId = { zoneId },
        )
        var openedExerciseId: String? = null

        composeRule.setContent {
            FittyTheme {
                MuscleMapScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onOpenExerciseDetails = { openedExerciseId = it },
                    muscleMapViewport = { _, _, _, _, _, modifier ->
                        Box(modifier = modifier.testTag("fake-viewport"))
                    },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("muscle-map-rating-card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("rating-row-CHEST").assertIsDisplayed()
        composeRule.onNodeWithTag("rating-row-TRICEPS").assertIsDisplayed()
        composeRule.onNodeWithTag("rating-row-ABS").assertDoesNotExist()
        composeRule.onNodeWithTag("muscle-map-unmarked-row").assertDoesNotExist()
        composeRule.onNodeWithTag("muscle-map-distance-footnote").assertDoesNotExist()

        // Filter: Прямые hides assisting-only TRICEPS
        composeRule.onNodeWithTag("rating-filter-primary").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rating-row-CHEST").assertIsDisplayed()
        composeRule.onNodeWithTag("rating-row-TRICEPS").assertDoesNotExist()

        // Filter: Вспом. shows TRICEPS and hides CHEST
        composeRule.onNodeWithTag("rating-filter-assisting").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rating-row-TRICEPS").assertIsDisplayed()
        composeRule.onNodeWithTag("rating-row-CHEST").assertDoesNotExist()

        // Back to Все, expand CHEST, click exercise
        composeRule.onNodeWithTag("rating-filter-all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rating-row-CHEST").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rating-exercises-CHEST").assertIsDisplayed()
        composeRule.onNodeWithTag("rating-exercise-bench-PRIMARY").performClick()
        composeRule.waitForIdle()
        assertEquals("bench", openedExerciseId)

        // Collapse CHEST
        composeRule.onNodeWithTag("rating-row-CHEST").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rating-exercises-CHEST").assertDoesNotExist()
    }

    @Test
    fun muscleMapScreen_showsUnmarkedAndDistanceFootnotesWhenPresent() {
        val weekStart = calendarWeekStart(today)
        val state = AnalyticsUiState(
            isLoading = false,
            hasCompletedWorkouts = true,
            selectedWeekStart = weekStart,
            currentWeekStart = weekStart,
            weeklySummary = WeeklyLoadSummary(
                weekStart = weekStart,
                weekEnd = weekStart.plusDays(6),
                isCurrentWeek = true,
                completedWorkoutsCount = 1,
                totalWorkoutDurationMillis = 0L,
                workoutsWithDurationCount = 0,
                totalLoggedSets = 2,
                weightedReps = 10,
                externalTonnageKg = 200.0,
                bodyweightReps = null,
                durationExerciseSeconds = null,
                distanceMeters = 1000.0,
                uniqueExercisesCount = 2,
                muscleParticipation = MuscleParticipationSummary(
                    totalStrengthSets = 1,
                    unmarkedSets = 1,
                    excludedDistanceSets = 1,
                    anatomical = emptyMap(),
                    functionalGroups = emptyMap(),
                    chestAccents = emptyMap(),
                ),
                workouts = emptyList(),
            ),
            muscleMapRating = MuscleMapRatingSummary(
                entries = emptyList(),
                hasUnmarkedStrengthExercises = true,
                hasDistanceExercises = true,
            ),
        )

        composeRule.setContent {
            FittyTheme {
                MuscleMapContent(
                    state = state,
                    onBack = {},
                    onPreviousWeek = {},
                    onNextWeek = {},
                    muscleMapViewport = { _, _, _, _, _, modifier ->
                        Box(modifier = modifier.testTag("fake-viewport"))
                    },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Без группы мышц").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Упражнения типа Distance учтены в итогах недели вне карты мышц.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    private fun ratingStateForSyncTests(): AnalyticsUiState {
        val weekStart = calendarWeekStart(today)
        return AnalyticsUiState(
            isLoading = false,
            hasCompletedWorkouts = true,
            selectedWeekStart = weekStart,
            currentWeekStart = weekStart,
            weeklySummary = WeeklyLoadSummary(
                weekStart = weekStart,
                weekEnd = weekStart.plusDays(6),
                isCurrentWeek = true,
                completedWorkoutsCount = 1,
                totalWorkoutDurationMillis = 0L,
                workoutsWithDurationCount = 0,
                totalLoggedSets = 3,
                weightedReps = 30,
                externalTonnageKg = 1800.0,
                bodyweightReps = null,
                durationExerciseSeconds = null,
                distanceMeters = 0.0,
                uniqueExercisesCount = 1,
                muscleParticipation = MuscleParticipationSummary(
                    totalStrengthSets = 3,
                    unmarkedSets = 0,
                    excludedDistanceSets = 0,
                    anatomical = emptyMap(),
                    functionalGroups = emptyMap(),
                    chestAccents = emptyMap(),
                ),
                workouts = emptyList(),
            ),
            muscleMapRating = MuscleMapRatingSummary(
                entries = listOf(
                    com.delaynore.fitty.domain.MuscleMapRatingEntry(
                        zone = com.delaynore.fitty.domain.MuscleMapZone.CHEST,
                        loadLevel = com.delaynore.fitty.domain.MuscleLoadLevel.LOW,
                        primarySets = 3,
                        assistingSets = 0,
                        exercises = listOf(
                            com.delaynore.fitty.domain.MuscleMapExerciseEntry(
                                exerciseId = "bench",
                                exerciseName = "Жим лёжа",
                                role = com.delaynore.fitty.domain.MuscleExerciseRole.PRIMARY,
                                weekdays = listOf(java.time.DayOfWeek.MONDAY),
                            ),
                        ),
                        weekdays = listOf(java.time.DayOfWeek.MONDAY),
                    ),
                ),
                hasUnmarkedStrengthExercises = false,
                hasDistanceExercises = false,
            ),
        )
    }

    @Test
    fun muscleMapScreen_3dPickSyncsRatingAndFacing_andIgnoresBodyBase() {
        val state = ratingStateForSyncTests()

        var lastFacing: MuscleMapFacing? = null
        var lastSelectedZone: com.delaynore.fitty.domain.MuscleMapZone? = null
        var triggerPick: ((String) -> Unit)? = null

        composeRule.setContent {
            FittyTheme {
                MuscleMapContent(
                    state = state,
                    onBack = {},
                    onPreviousWeek = {},
                    onNextWeek = {},
                    muscleMapViewport = { _, facing, _, selectedZone, onNodePicked, modifier ->
                        lastFacing = facing
                        lastSelectedZone = selectedZone
                        triggerPick = onNodePicked
                        Box(modifier = modifier.testTag("fake-viewport"))
                    },
                )
            }
        }
        composeRule.waitForIdle()

        // Pick TRICEPS on 3D model -> selects TRICEPS, rotates to BACK
        composeRule.runOnIdle { triggerPick?.invoke("TRICEPS") }
        composeRule.waitForIdle()
        assertEquals(com.delaynore.fitty.domain.MuscleMapZone.TRICEPS, lastSelectedZone)
        assertEquals(MuscleMapFacing.BACK, lastFacing)

        // Pick BODY_BASE -> ignored completely, keeps TRICEPS selected & BACK facing
        composeRule.runOnIdle { triggerPick?.invoke("BODY_BASE") }
        composeRule.waitForIdle()
        assertEquals(com.delaynore.fitty.domain.MuscleMapZone.TRICEPS, lastSelectedZone)
        assertEquals(MuscleMapFacing.BACK, lastFacing)

        // Tap CHEST row in rating -> highlights CHEST on 3D model, rotates to FRONT, expands CHEST row
        composeRule.onNodeWithTag("rating-row-CHEST").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(com.delaynore.fitty.domain.MuscleMapZone.CHEST, lastSelectedZone)
        assertEquals(MuscleMapFacing.FRONT, lastFacing)
        composeRule.onNodeWithTag("rating-exercises-CHEST").assertExists()

        // Tap CHEST row again -> collapses row AND clears selectedZone
        composeRule.onNodeWithTag("rating-row-CHEST").performClick()
        composeRule.waitForIdle()
        assertEquals(null, lastSelectedZone)
        composeRule.onNodeWithTag("rating-exercises-CHEST").assertDoesNotExist()

        // Switch filter to ASSISTING (hides CHEST), then pick CHEST on 3D -> switches filter back to ALL & expands CHEST
        composeRule.onNodeWithTag("rating-filter-assisting").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rating-row-CHEST").assertDoesNotExist()
        composeRule.runOnIdle { triggerPick?.invoke("CHEST") }
        composeRule.waitForIdle()
        assertEquals(com.delaynore.fitty.domain.MuscleMapZone.CHEST, lastSelectedZone)
        composeRule.onNodeWithTag("rating-row-CHEST").assertExists()
        composeRule.onNodeWithTag("rating-exercises-CHEST").assertExists()
    }

    @Test
    fun muscleMapScreen_preselectedZone_opensSelectedRotatedAndExpanded() {
        val state = ratingStateForSyncTests()

        var lastFacing: MuscleMapFacing? = null
        var lastSelectedZone: com.delaynore.fitty.domain.MuscleMapZone? = null

        composeRule.setContent {
            FittyTheme {
                MuscleMapContent(
                    state = state,
                    onBack = {},
                    onPreviousWeek = {},
                    onNextWeek = {},
                    initialSelectedZone = com.delaynore.fitty.domain.MuscleMapZone.CHEST,
                    muscleMapViewport = { _, facing, _, selectedZone, _, modifier ->
                        lastFacing = facing
                        lastSelectedZone = selectedZone
                        Box(modifier = modifier.testTag("fake-viewport"))
                    },
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(com.delaynore.fitty.domain.MuscleMapZone.CHEST, lastSelectedZone)
        assertEquals(MuscleMapFacing.FRONT, lastFacing)
        composeRule.onNodeWithTag("rating-exercises-CHEST").assertExists()
    }
}
