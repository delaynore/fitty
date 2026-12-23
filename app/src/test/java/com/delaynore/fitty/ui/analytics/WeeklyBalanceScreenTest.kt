package com.delaynore.fitty.ui.analytics

import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import com.delaynore.fitty.domain.Movement
import com.delaynore.fitty.domain.MovementSelection
import com.delaynore.fitty.domain.MuscleId
import com.delaynore.fitty.domain.MuscleMarkup
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeeklyBalanceScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val utc: ZoneId = ZoneId.of("UTC")
    private val epochWeekToday: LocalDate = LocalDate.of(1970, 1, 2)

    private fun trainingDayTemplate(
        exercises: List<WorkoutExercise>,
    ): WorkoutSession = WorkoutSession(
        summary = WorkoutSummary(
            id = 0L,
            programName = "Силовая",
            dayName = "Тренировка",
            finishedAtMillis = null,
            programId = 1L,
            trainingDayId = 1L,
        ),
        exercises = exercises,
    )

    private fun exerciseTemplate(
        id: Long,
        name: String,
        type: ExerciseType = ExerciseType.WEIGHT_AND_REPS,
        muscles: MuscleMarkup = MuscleMarkup.EMPTY,
        primaryMovement: MovementSelection? = null,
        additionalMovements: Set<MovementSelection> = emptySet(),
    ): WorkoutExercise = WorkoutExercise(
        id = id,
        name = name,
        type = type,
        sets = emptyList(),
        snapshot = WorkoutExerciseSnapshot(
            exerciseName = name,
            type = type,
            weightRecordingMethod = if (type == ExerciseType.WEIGHT_AND_REPS) WeightRecordingMethod.TOTAL_WEIGHT else null,
            muscles = muscles,
            primaryMovement = primaryMovement,
            additionalMovements = additionalMovements,
        ),
    )

    @Test
    fun analyticsWeekShowsCompactBalanceBentoTileAndOpensBalanceScreen() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим лёжа",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val sessionId = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(sessionId).first())
            repo.logSet(sessionId, session.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
            repo.finishWorkout(sessionId)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        var opened = false
        compose.setContent {
            FittyTheme {
                AnalyticsScreen(
                    viewModel = viewModel,
                    onOpenWeeklyBalance = { opened = true },
                    muscleMapViewport = { _, _, modifier -> Box(modifier) },
                )
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("analytics-balance-card")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(opened)
    }

    @Test
    fun weeklyBalanceScreenDisplaysZonesUnmarkedRowAndPressPull() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим лёжа",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                        ),
                        exerciseTemplate(
                            id = 2L,
                            name = "Подтягивания",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.BACK)),
                            primaryMovement = MovementSelection.Specific(Movement.VERTICAL_PULL),
                        ),
                        exerciseTemplate(
                            id = 3L,
                            name = "Приседания",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                            primaryMovement = MovementSelection.Specific(Movement.SQUAT),
                        ),
                        exerciseTemplate(
                            id = 4L,
                            name = "Скручивания",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.ABS)),
                        ),
                        exerciseTemplate(
                            id = 5L,
                            name = "Без группы",
                            muscles = MuscleMarkup.EMPTY,
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val sessionId = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(sessionId).first())
            session.exercises.forEach { ex ->
                repo.logSet(sessionId, ex, LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
            }
            repo.finishWorkout(sessionId)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-zones-card").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-zone-upper").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-zone-lower").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-zone-core").assertIsDisplayed()
        compose.onNodeWithText("Без основной группы · 1 подход").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-press-pull-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-press-row").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-pull-row").assertIsDisplayed()
    }

    @Test
    fun emptyWeekShowsEmptyMessage() {
        val repo = FakeWorkoutsRepository()
        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-empty").assertIsDisplayed()
        compose.onNodeWithText("За неделю пока нет тренировок").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-zones-card").assertDoesNotExist()
    }

    @Test
    fun distanceOnlyWeekShowsNeutralExplanationWithoutZonePercentages() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Бег",
                            type = ExerciseType.DISTANCE,
                            muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val sessionId = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(sessionId).first())
            repo.logSet(sessionId, session.exercises.first(), LoggedSet(1, SetResult.Distance(3000.0)))
            repo.finishWorkout(sessionId)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-distance-only").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-zones-card").assertDoesNotExist()
        compose.onNodeWithTag("weekly-balance-press-pull-card").assertDoesNotExist()
    }

    @Test
    fun unmarkedPrimaryWithPressPullShowsUnmarkedCountWithoutZonePercentagesAndKeepsPressPull() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим без мышц",
                            muscles = MuscleMarkup.EMPTY,
                            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                        ),
                        exerciseTemplate(
                            id = 2L,
                            name = "Тяга без мышц",
                            muscles = MuscleMarkup.EMPTY,
                            primaryMovement = MovementSelection.Specific(Movement.VERTICAL_PULL),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val sessionId = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(sessionId).first())
            session.exercises.forEach { ex ->
                repo.logSet(sessionId, ex, LoggedSet(1, SetResult.WeightAndReps(40.0, 8)))
            }
            repo.finishWorkout(sessionId)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithText("Без основной группы · 2 подхода").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-zone-upper").assertDoesNotExist()
        compose.onNodeWithTag("weekly-balance-press-pull-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-press-row").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-pull-row").assertIsDisplayed()
    }

    @Test
    fun deletingWorkoutImmediatelyRecalculatesWeeklyBalance() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим лёжа",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                            primaryMovement = MovementSelection.Specific(Movement.HORIZONTAL_PRESS),
                        ),
                    ),
                ),
            ),
        )
        val sessionId = runBlocking {
            val id = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(id).first())
            repo.logSet(id, session.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
            repo.finishWorkout(id)
            id
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-zones-card").assertIsDisplayed()

        runBlocking { repo.deleteCompletedWorkout(sessionId) }
        compose.waitUntil(2_000) { viewModel.uiState.value.weeklyBalance?.isEmpty == true }
        compose.onNodeWithTag("weekly-balance-empty").assertIsDisplayed()
    }

    @Test
    fun muscleFrequencyCardShowsDirectAssistingTotalAndOmitsRecencyWhenNeverDirectlyLoaded() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим лёжа",
                            muscles = MuscleMarkup(
                                primary = setOf(MuscleId.CHEST),
                                assisting = setOf(MuscleId.TRICEPS),
                            ),
                        ),
                        exerciseTemplate(
                            id = 2L,
                            name = "Пуловер",
                            muscles = MuscleMarkup(
                                primary = setOf(MuscleId.BACK),
                                assisting = setOf(MuscleId.CHEST),
                            ),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val id = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(id).first())
            session.exercises.forEach { ex ->
                repo.logSet(id, ex, LoggedSet(1, SetResult.WeightAndReps(50.0, 10)))
            }
            repo.finishWorkout(id)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-muscle-frequency-card")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-muscle-freq-chest")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-muscle-recency-chest")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-muscle-freq-triceps")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-muscle-recency-triceps")
            .assertDoesNotExist()
    }

    @Test
    fun assistingOnlyWithoutPrimaryShowsMuscleFrequencyWithoutZonePercentages() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Без основной группы",
                            muscles = MuscleMarkup(assisting = setOf(MuscleId.TRICEPS)),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val id = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(id).first())
            repo.logSet(id, session.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(30.0, 12)))
            repo.finishWorkout(id)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-zone-upper").assertDoesNotExist()
        compose.onNodeWithTag("weekly-balance-muscle-frequency-card")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-muscle-freq-triceps")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-muscle-recency-triceps")
            .assertDoesNotExist()
    }

    @Test
    fun dailyActivityCardSumsSameDayWorkoutsIncludingDistanceAndShowsDayCounters() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим лёжа",
                            muscles = MuscleMarkup(
                                primary = setOf(MuscleId.CHEST, MuscleId.TRICEPS),
                                assisting = setOf(MuscleId.SHOULDERS),
                            ),
                        ),
                    ),
                ),
                2L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 2L,
                            name = "Бег",
                            type = ExerciseType.DISTANCE,
                            muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val firstId = checkNotNull(repo.startWorkout(1L))
            val first = checkNotNull(repo.observeWorkout(firstId).first())
            repeat(3) { idx ->
                repo.logSet(firstId, first.exercises.first(), LoggedSet(idx + 1, SetResult.WeightAndReps(60.0, 10)))
            }
            repo.finishWorkout(firstId)

            val secondId = checkNotNull(repo.startWorkout(2L))
            val second = checkNotNull(repo.observeWorkout(secondId).first())
            repeat(2) { idx ->
                repo.logSet(secondId, second.exercises.first(), LoggedSet(idx + 1, SetResult.Distance(1000.0)))
            }
            repo.finishWorkout(secondId)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            weekSelection = AnalyticsWeekSelection(LocalDate.of(1969, 12, 29)),
            today = { LocalDate.of(1970, 1, 8) },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-daily-activity-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Активность по дням").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-day-monday").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-day-thursday").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-day-sunday").assertIsDisplayed()
        compose.onNodeWithText("5").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-training-days")
            .assertIsDisplayed()
            .assertTextContains("1 день", substring = true)
        compose.onNodeWithTag("weekly-balance-rest-days")
            .assertIsDisplayed()
            .assertTextContains("Без тренировок", substring = true)
            .assertTextContains("6 дней", substring = true)
    }

    @Test
    fun dailyActivityCardExcludesFutureDaysInCurrentWeek() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим лёжа",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val sessionId = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(sessionId).first())
            repo.logSet(sessionId, session.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
            repo.finishWorkout(sessionId)
        }

        // 1970-01-01 is Thursday: Mon-Wed are past rest days (3), Thu is training day (1), Fri-Sun are future
        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { LocalDate.of(1970, 1, 1) },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-daily-activity-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-training-days")
            .assertIsDisplayed()
            .assertTextContains("1 день", substring = true)
        compose.onNodeWithTag("weekly-balance-rest-days")
            .assertIsDisplayed()
            .assertTextContains("3 дня", substring = true)
    }

    @Test
    fun distanceOnlyWeekShowsDailyActivityAlongsideMuscleBalanceExplanation() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Бег",
                            type = ExerciseType.DISTANCE,
                            muscles = MuscleMarkup(primary = setOf(MuscleId.QUADRICEPS)),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val sessionId = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(sessionId).first())
            repeat(2) { idx ->
                repo.logSet(sessionId, session.exercises.first(), LoggedSet(idx + 1, SetResult.Distance(2000.0)))
            }
            repo.finishWorkout(sessionId)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { LocalDate.of(1970, 1, 1) },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-distance-only").assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-daily-activity-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("2").assertIsDisplayed()
        compose.onNodeWithText("1 день").assertIsDisplayed()
        compose.onNodeWithText("3 дня").assertIsDisplayed()
    }

    @Test
    fun deletingWorkoutImmediatelyRecalculatesDailyActivitySets() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим лёжа",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                        ),
                    ),
                ),
                2L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 2L,
                            name = "Бег",
                            type = ExerciseType.DISTANCE,
                        ),
                    ),
                ),
            ),
        )
        val secondSessionId = runBlocking {
            val firstId = checkNotNull(repo.startWorkout(1L))
            val first = checkNotNull(repo.observeWorkout(firstId).first())
            repeat(3) { idx ->
                repo.logSet(firstId, first.exercises.first(), LoggedSet(idx + 1, SetResult.WeightAndReps(60.0, 10)))
            }
            repo.finishWorkout(firstId)

            val secondId = checkNotNull(repo.startWorkout(2L))
            val second = checkNotNull(repo.observeWorkout(secondId).first())
            repeat(2) { idx ->
                repo.logSet(secondId, second.exercises.first(), LoggedSet(idx + 1, SetResult.Distance(1000.0)))
            }
            repo.finishWorkout(secondId)
            secondId
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { LocalDate.of(1970, 1, 1) },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-daily-activity-card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("5").assertIsDisplayed()

        runBlocking { repo.deleteCompletedWorkout(secondSessionId) }
        compose.waitUntil(2_000) {
            viewModel.uiState.value.weeklyBalance?.dailyActivity?.maxSets == 3
        }
        compose.onNodeWithText("3").assertIsDisplayed()
    }

    @Test
    fun muscleFrequencyCardShowsZeroWeeklyDaysForUntrainedGroupsAndOmitsRecency() {
        val repo = FakeWorkoutsRepository(
            trainingDays = mapOf(
                1L to trainingDayTemplate(
                    listOf(
                        exerciseTemplate(
                            id = 1L,
                            name = "Жим лёжа",
                            muscles = MuscleMarkup(primary = setOf(MuscleId.CHEST)),
                        ),
                    ),
                ),
            ),
        )
        runBlocking {
            val id = checkNotNull(repo.startWorkout(1L))
            val session = checkNotNull(repo.observeWorkout(id).first())
            repo.logSet(id, session.exercises.first(), LoggedSet(1, SetResult.WeightAndReps(60.0, 10)))
            repo.finishWorkout(id)
        }

        val viewModel = AnalyticsViewModel(
            workouts = repo,
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { epochWeekToday },
            zoneId = { utc },
        )
        compose.setContent {
            FittyTheme {
                WeeklyBalanceScreen(viewModel = viewModel, onBack = {})
            }
        }

        compose.waitUntil(2_000) { !viewModel.uiState.value.isLoading }
        compose.onNodeWithTag("weekly-balance-muscle-freq-chest")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-muscle-recency-chest")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithTag("weekly-balance-muscle-freq-calves")
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasText("0 дн. за неделю")))
        compose.onNodeWithTag("weekly-balance-muscle-recency-calves")
            .assertDoesNotExist()
    }
}
