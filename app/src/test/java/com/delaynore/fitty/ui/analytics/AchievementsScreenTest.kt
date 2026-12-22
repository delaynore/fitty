package com.delaynore.fitty.ui.analytics

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.data.workouts.WorkoutExercise
import com.delaynore.fitty.data.workouts.WorkoutExerciseSnapshot
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.buildAchievementsOverview
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AchievementsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneId.of("UTC")
    private val today: LocalDate = LocalDate.of(1970, 1, 2)

    private fun benchDay() = WorkoutSession(
        summary = WorkoutSummary(
            id = 0L,
            programName = "Силовая",
            dayName = "День А",
            finishedAtMillis = null,
            programId = 1L,
            trainingDayId = 1L,
        ),
        exercises = listOf(
            WorkoutExercise(
                id = 1L,
                name = "Жим штанги лёжа",
                catalogExerciseId = "barbell-bench-press",
                catalogVariantId = "barbell-bench-press:base",
                type = ExerciseType.WEIGHT_AND_REPS,
                sets = emptyList(),
                snapshot = WorkoutExerciseSnapshot(
                    exerciseName = "Жим штанги лёжа",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                ),
            ),
        ),
    )

    @Test
    fun emptyHistoryShowsCalmEmptyState() {
        val state = AnalyticsUiState(
            isLoading = false,
            achievementsOverview = buildAchievementsOverview(
                completedSessions = emptyList(),
                today = today,
                zoneId = utc,
            ),
        )
        compose.setContent {
            FittyTheme {
                AchievementsContent(
                    state = state,
                    onBack = {},
                    onOpenWorkout = {},
                    onOpenExercise = {},
                )
            }
        }

        compose.onNodeWithTag("achievements-empty-state").assertIsDisplayed()
        compose.onNodeWithText("Пока нет достижений").assertIsDisplayed()
    }

    @Test
    fun rendersAllFourSectionsExpandsMilestonesAndDispatchesNavigationTargets() {
        val s1 = benchDay().copy(
            summary = benchDay().summary.copy(id = 1L, finishedAtMillis = 86_400_000L),
            exercises = benchDay().exercises.map {
                it.copy(sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 10))))
            },
        )
        val s2 = benchDay().copy(
            summary = benchDay().summary.copy(id = 2L, finishedAtMillis = 172_800_000L),
            exercises = benchDay().exercises.map {
                it.copy(sets = listOf(LoggedSet(1, SetResult.WeightAndReps(80.0, 8))))
            },
        )
        val state = AnalyticsUiState(
            isLoading = false,
            achievementsOverview = buildAchievementsOverview(
                completedSessions = listOf(s1, s2),
                today = today,
                zoneId = utc,
            ),
        )
        var openedWorkoutId: Long? = null
        var openedExerciseId: String? = null
        compose.setContent {
            FittyTheme {
                AchievementsContent(
                    state = state,
                    onBack = {},
                    onOpenWorkout = { openedWorkoutId = it },
                    onOpenExercise = { openedExerciseId = it },
                )
            }
        }

        // 1. All 3 streak cards
        compose.onNodeWithTag("achievements-streaks-section").assertIsDisplayed()
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-streak-card-1"))
        compose.onNodeWithTag("achievements-streak-card-1").assertIsDisplayed()
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-streak-card-2"))
        compose.onNodeWithTag("achievements-streak-card-2").assertIsDisplayed()
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-streak-card-3"))
        compose.onNodeWithTag("achievements-streak-card-3").assertIsDisplayed()

        // 2. Milestones with expand toggle
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-milestone-nearest-0"))
        compose.onNodeWithTag("achievements-milestone-nearest-0").assertIsDisplayed()
        compose.onNodeWithTag("achievements-milestone-extra-0").assertDoesNotExist()
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-milestones-toggle"))
        compose.onNodeWithTag("achievements-milestones-toggle").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-milestone-extra-0"))
        compose.onNodeWithTag("achievements-milestone-extra-0").assertIsDisplayed()

        // 3. Current bests: tap exercise -> ExerciseCardRoute, tap session -> WorkoutDetailsRoute
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-best-exercise-0"))
        compose.onNodeWithTag("achievements-best-exercise-0").performClick()
        assertEquals("barbell-bench-press", openedExerciseId)

        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-best-session-0"))
        compose.onNodeWithTag("achievements-best-session-0").performClick()
        assertEquals(2L, openedWorkoutId)

        // 4. Chronological feed is present
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-feed-item-0"))
        compose.onNodeWithTag("achievements-feed-item-0").assertIsDisplayed()
    }

    @Test
    fun roundsMilestoneDecimalHoursCleanly() {
        val formatted = com.delaynore.fitty.ui.formatMilestoneProgressValue(
            com.delaynore.fitty.domain.MilestoneMetric.DURATION_HOURS,
            42.0 / 3600.0,
        )
        assertEquals("0,01", formatted)
        assertEquals(
            "1,5",
            com.delaynore.fitty.ui.formatMilestoneProgressValue(
                com.delaynore.fitty.domain.MilestoneMetric.EXTERNAL_TONNAGE_TONNES,
                1.5000001,
            ),
        )
    }

    @Test
    fun deletingRecordWorkoutOrChangingFormulaUpdatesScreenDynamically() {
        val repo = FakeWorkoutsRepository(trainingDays = mapOf(1L to benchDay()))
        val secondId = runBlocking {
            val s1 = checkNotNull(repo.startWorkout(1L))
            val session1 = checkNotNull(repo.observeWorkout(s1).first())
            repo.logSet(s1, session1.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(60.0, 8)))
            repo.finishWorkout(s1)

            val s2 = checkNotNull(repo.startWorkout(1L))
            val session2 = checkNotNull(repo.observeWorkout(s2).first())
            repo.logSet(s2, session2.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(100.0, 8)))
            repo.finishWorkout(s2)
            s2
        }

        val formulaFlow = MutableStateFlow(OneRmFormula.EPLEY)
        val viewModel = AnalyticsViewModel(
            workouts = repo,
            oneRmFormula = formulaFlow,
            today = { today },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                AchievementsScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onOpenWorkout = {},
                    onOpenExercise = {},
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        val epleyOneRm = checkNotNull(
            viewModel.uiState.value.achievementsOverview?.exerciseHighlights?.single()?.estimatedOneRmKg,
        )
        formulaFlow.value = OneRmFormula.BRZYCKI
        compose.waitUntil(2_000) {
            viewModel.uiState.value.achievementsOverview?.exerciseHighlights?.single()?.estimatedOneRmKg != epleyOneRm
        }
        val brzyckiOneRm = viewModel.uiState.value.achievementsOverview?.exerciseHighlights?.single()?.estimatedOneRmKg
        assertNotNull(brzyckiOneRm)

        runBlocking { assertTrue(repo.deleteCompletedWorkout(secondId)) }
        compose.waitUntil(2_000) {
            viewModel.uiState.value.achievementsOverview?.feed?.isEmpty() == true
        }
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-feed-empty"))
        compose.onNodeWithTag("achievements-feed-empty").assertIsDisplayed()
    }

    @Test
    fun anniversaryAppearsInChronologicalFeedAndDisappearsWhenEarliestWorkoutDeleted() {
        val early = WorkoutSession(
            summary = WorkoutSummary(
                id = 1L,
                programName = "Силовая",
                dayName = "День А",
                startedAtMillis = LocalDate.of(2024, 3, 10).atTime(11, 0).atZone(utc).toInstant().toEpochMilli(),
                finishedAtMillis = LocalDate.of(2024, 3, 10).atTime(12, 0).atZone(utc).toInstant().toEpochMilli(),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 10L,
                    name = "Жим штанги лёжа",
                    catalogExerciseId = "barbell-bench-press",
                    catalogVariantId = "barbell-bench-press:base",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(60.0, 10), id = 101L)),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Жим штанги лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                    ),
                ),
            ),
        )
        val recent = WorkoutSession(
            summary = WorkoutSummary(
                id = 2L,
                programName = "Силовая",
                dayName = "День А",
                startedAtMillis = LocalDate.of(2025, 1, 15).atTime(11, 0).atZone(utc).toInstant().toEpochMilli(),
                finishedAtMillis = LocalDate.of(2025, 1, 15).atTime(12, 0).atZone(utc).toInstant().toEpochMilli(),
            ),
            exercises = listOf(
                WorkoutExercise(
                    id = 20L,
                    name = "Жим штанги лёжа",
                    catalogExerciseId = "barbell-bench-press",
                    catalogVariantId = "barbell-bench-press:base",
                    type = ExerciseType.WEIGHT_AND_REPS,
                    sets = listOf(LoggedSet(1, SetResult.WeightAndReps(70.0, 10), id = 201L)),
                    snapshot = WorkoutExerciseSnapshot(
                        exerciseName = "Жим штанги лёжа",
                        type = ExerciseType.WEIGHT_AND_REPS,
                        weightRecordingMethod = WeightRecordingMethod.TOTAL_WEIGHT,
                    ),
                ),
            ),
        )
        val completedFlow = MutableStateFlow(listOf(early, recent))
        val repo = object : com.delaynore.fitty.data.workouts.WorkoutsRepository by FakeWorkoutsRepository() {
            override val completedWorkouts = completedFlow
        }
        val viewModel = AnalyticsViewModel(
            workouts = repo,
            today = { LocalDate.of(2025, 3, 15) },
            zoneId = { utc },
        )

        compose.setContent {
            FittyTheme {
                AchievementsScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onOpenWorkout = {},
                    onOpenExercise = {},
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-feed-item-0"))
        compose.onNodeWithText("ГОДОВЩИНА").assertIsDisplayed()
        compose.onNodeWithText("1 год тренировок").assertIsDisplayed()

        // Delete earliest workout -> tenure < 1 year -> anniversary disappears dynamically
        completedFlow.value = listOf(recent)
        compose.waitUntil(2_000) {
            viewModel.uiState.value.achievementsOverview?.feed?.isEmpty() == true
        }
        compose.onNodeWithText("1 год тренировок").assertDoesNotExist()
        compose.onNodeWithTag("achievements-screen").performScrollToNode(hasTestTag("achievements-feed-empty"))
        compose.onNodeWithTag("achievements-feed-empty").assertIsDisplayed()
    }
}
