package com.delaynore.fitty.ui.history

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.workouts.WorkoutSession
import com.delaynore.fitty.data.workouts.WorkoutSummary
import com.delaynore.fitty.data.workouts.WorkoutsRepository
import com.delaynore.fitty.domain.HistoryViewMode
import com.delaynore.fitty.domain.InMemoryWorkoutPreferencesStore
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.domain.WorkoutPreferences
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class HistoryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun emptyStateShowsModeSwitchAndCalmPlaceholderInBothModes() {
        val viewModel = HistoryViewModel(
            workouts = StaticHistoryRepository(emptyList()),
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { LocalDate.of(2026, 12, 14) },
        )

        compose.setContent {
            FittyTheme {
                HistoryScreen(viewModel = viewModel, onOpen = {})
            }
        }

        // Default is calendar mode with unmarked current month + calm empty state below
        compose.onNodeWithText("История").assertIsDisplayed()
        compose.onNodeWithTag("history-mode-calendar").assertIsSelected()
        compose.onNodeWithTag("history-mode-list").assertIsNotSelected()
        compose.onNodeWithText("ДЕКАБРЬ").assertIsDisplayed()
        compose.onNodeWithTag("history-calendar-prev-month").assertIsNotEnabled()
        compose.onNodeWithTag("history-calendar-next-month").assertIsNotEnabled()
        compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-empty-icon"))
        compose.onNodeWithTag("history-empty-icon").assertIsDisplayed()
        compose.onNodeWithText("Завершённых тренировок пока нет").assertIsDisplayed()
        compose.onNodeWithText("Когда вы завершите тренировку, запись и её результаты появятся здесь.").assertIsDisplayed()

        // Switch to list mode: calm empty state without CTA
        compose.onNodeWithTag("history-mode-list").performClick()
        compose.onNodeWithTag("history-mode-list").assertIsSelected()
        compose.onNodeWithTag("history-empty-icon").assertIsDisplayed()
        compose.onNodeWithText("Завершённых тренировок пока нет").assertIsDisplayed()
    }

    @Test
    fun calendarModeShowsMonthTotalsDaySelectionNavigationAndPicker() {
        val zone = ZoneId.systemDefault()
        val dec14 = ZonedDateTime.of(2026, 12, 14, 19, 20, 0, 0, zone).toInstant().toEpochMilli()
        val dec10 = ZonedDateTime.of(2026, 12, 10, 0, 45, 0, 0, zone).toInstant().toEpochMilli()
        val sep26 = ZonedDateTime.of(2026, 9, 26, 17, 48, 0, 0, zone).toInstant().toEpochMilli()
        val workouts = listOf(
            WorkoutSummary(
                id = 1L,
                programName = "Верх / Низ",
                dayName = "Верх тела",
                startedAtMillis = dec14 - 58 * 60_000L,
                finishedAtMillis = dec14,
                weekVariant = WeekVariant.HEAVY,
                tonnageKg = 1500.0,
            ),
            WorkoutSummary(
                id = 2L,
                programName = "База",
                dayName = "Поздняя сессия",
                startedAtMillis = dec10 - 75 * 60_000L,
                finishedAtMillis = dec10,
                weekVariant = WeekVariant.REGULAR,
                tonnageKg = 500.0,
            ),
            WorkoutSummary(
                id = 3L,
                programName = "Свой вес",
                dayName = "Турник и брусья",
                startedAtMillis = sep26 - 38 * 60_000L,
                finishedAtMillis = sep26,
                weekVariant = WeekVariant.LIGHT,
                tonnageKg = null,
            ),
        )

        var openedId: Long? = null
        val viewModel = HistoryViewModel(
            workouts = StaticHistoryRepository(workouts),
            preferencesStore = InMemoryWorkoutPreferencesStore(),
            today = { LocalDate.of(2026, 12, 14) },
            zoneId = { zone },
        )

        compose.setContent {
            FittyTheme {
                HistoryScreen(viewModel = viewModel, onOpen = { openedId = it })
            }
        }

        // Starts on December 2026 with latest workout date (Dec 14) selected
        compose.onNodeWithText("ДЕКАБРЬ").assertIsDisplayed()
        compose.onNodeWithText("2 т").assertIsDisplayed()
        // Monthly totals items sit vertically aligned on one line
        val countBounds = compose.onNodeWithTag("history-monthly-count").getUnclippedBoundsInRoot()
        val durationBounds = compose.onNodeWithTag("history-monthly-duration").getUnclippedBoundsInRoot()
        val tonnageBounds = compose.onNodeWithTag("history-monthly-tonnage").getUnclippedBoundsInRoot()
        assertEquals(countBounds.top, durationBounds.top)
        assertEquals(countBounds.bottom, durationBounds.bottom)
        assertEquals(countBounds.top, tonnageBounds.top)
        assertEquals(countBounds.bottom, tonnageBounds.bottom)
        compose.onNodeWithText("Сегодня, 14 декабря, пн").assertIsDisplayed()
        compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-card-1"))
        compose.onNodeWithText("Верх тела").assertIsDisplayed()
        compose.onNodeWithTag("history-card-1").performClick()
        assertEquals(1L, openedId)

        // Tap Dec 10 to replace the cards below the grid
        compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-calendar-zone"))
        compose.onNodeWithTag("history-calendar-day-2026-12-10").performClick()
        compose.onNodeWithText("10 декабря, чт").assertIsDisplayed()
        compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-card-2"))
        compose.onNodeWithText("Поздняя сессия").assertIsDisplayed()

        // Step to November (empty month) via previous arrow -> shows empty month message and Today pill
        compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-calendar-zone"))
        compose.onNodeWithTag("history-calendar-prev-month").performClick()
        compose.onNodeWithText("НОЯБРЬ").assertIsDisplayed()
        compose.onNodeWithTag("history-calendar-today-button").assertIsDisplayed()
        compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-empty-month"))
        compose.onNodeWithText("В этом месяце тренировок не было").assertIsDisplayed()

        // Open month picker and jump to September (no weighted sets -> tonnage hidden)
        compose.onNodeWithTag("history-calendar-list").performScrollToNode(hasTestTag("history-calendar-zone"))
        compose.onNodeWithTag("history-calendar-month-picker-button").performClick()
        compose.onNodeWithTag("history-picker-month-2026-09").performClick()
        compose.onNodeWithText("СЕНТЯБРЬ").assertIsDisplayed()
        compose.onNodeWithText("26 сентября, сб").assertIsDisplayed()
        compose.onNodeWithTag("history-calendar-prev-month").assertIsNotEnabled()

        // Tap Today pill to return to December 14
        compose.onNodeWithTag("history-calendar-today-button").performClick()
        compose.onNodeWithText("ДЕКАБРЬ").assertIsDisplayed()
        compose.onNodeWithText("Сегодня, 14 декабря, пн").assertIsDisplayed()
    }

    @Test
    fun calendarOneFeedRendersSixLoadCombinationsDurationOmissionAndOpensDetails() {
        val zone = ZoneId.systemDefault()
        val nov26 = ZonedDateTime.of(2026, 11, 26, 19, 42, 0, 0, zone).toInstant().toEpochMilli()
        val nov24 = ZonedDateTime.of(2026, 11, 24, 8, 5, 0, 0, zone).toInstant().toEpochMilli()
        val nov20 = ZonedDateTime.of(2026, 11, 20, 18, 0, 0, 0, zone).toInstant().toEpochMilli()
        val nov18 = ZonedDateTime.of(2026, 11, 18, 17, 30, 0, 0, zone).toInstant().toEpochMilli()
        val nov15 = ZonedDateTime.of(2026, 11, 15, 16, 15, 0, 0, zone).toInstant().toEpochMilli()
        val nov12 = ZonedDateTime.of(2026, 11, 12, 12, 0, 0, 0, zone).toInstant().toEpochMilli()

        val workouts = listOf(
            WorkoutSummary(
                id = 1L,
                programName = "Базовая программа",
                dayName = "Обычный день",
                startedAtMillis = nov26 - 44 * 60_000L,
                finishedAtMillis = nov26,
                weekVariant = WeekVariant.REGULAR,
                isLightened = false,
            ),
            WorkoutSummary(
                id = 2L,
                programName = "Силовая",
                dayName = "Тяжёлый день",
                startedAtMillis = nov24 - 75 * 60_000L,
                finishedAtMillis = nov24,
                weekVariant = WeekVariant.HEAVY,
                isLightened = false,
            ),
            WorkoutSummary(
                id = 3L,
                programName = "Силовая",
                dayName = "Лёгкий день",
                startedAtMillis = nov20 - 30_000L,
                finishedAtMillis = nov20,
                weekVariant = WeekVariant.LIGHT,
                isLightened = false,
            ),
            WorkoutSummary(
                id = 4L,
                programName = "Базовая программа",
                dayName = "Облегчённый обычный",
                startedAtMillis = nov18 - (8 * 60 + 1) * 60_000L,
                finishedAtMillis = nov18,
                weekVariant = WeekVariant.REGULAR,
                isLightened = true,
            ),
            WorkoutSummary(
                id = 5L,
                programName = "Силовая",
                dayName = "Тяжёлый облегчённый",
                startedAtMillis = nov15 - 60 * 60_000L,
                finishedAtMillis = nov15,
                weekVariant = WeekVariant.HEAVY,
                isLightened = true,
            ),
            WorkoutSummary(
                id = 6L,
                programName = "Силовая",
                dayName = "Лёгкий облегчённый",
                startedAtMillis = nov12 - 8 * 60 * 60_000L,
                finishedAtMillis = nov12,
                weekVariant = WeekVariant.LIGHT,
                isLightened = true,
            ),
        )

        var openedId: Long? = null
        val viewModel = HistoryViewModel(
            workouts = StaticHistoryRepository(workouts),
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(historyViewMode = HistoryViewMode.LIST)),
        )
        compose.setContent {
            FittyTheme {
                HistoryScreen(viewModel = viewModel, onOpen = { openedId = it })
            }
        }

        // Card 1: Regular, no ribbon, no badge, 26 НОЯ, 19:42, 44 мин, 76 dp calendar column
        compose.onNodeWithText("26 НОЯ").assertIsDisplayed()
        compose.onNodeWithText("19:42").assertIsDisplayed()
        compose.onNodeWithText("44 мин").assertIsDisplayed()
        compose.onNodeWithText("Обычный день").assertIsDisplayed()
        compose.onNodeWithTag("history-card-calendar-1", useUnmergedTree = true).assertWidthIsEqualTo(76.dp)
        compose.onNodeWithTag("history-card-ribbon-1", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("history-card-badge-1", useUnmergedTree = true).assertDoesNotExist()

        // Card 2: Heavy
        compose.onNodeWithTag("history-feed-list").performScrollToNode(hasTestTag("history-card-2"))
        compose.onNodeWithTag("history-card-ribbon-2", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertWidthIsEqualTo(4.dp)
        compose.onNodeWithText("Тяжёлая").assertIsDisplayed()
        compose.onNodeWithText("1 ч 15 мин").assertIsDisplayed()

        // Card 3: Light
        compose.onNodeWithTag("history-feed-list").performScrollToNode(hasTestTag("history-card-3"))
        compose.onNodeWithTag("history-card-ribbon-3", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertWidthIsEqualTo(4.dp)
        compose.onNodeWithText("Лёгкая").assertIsDisplayed()
        compose.onNodeWithText("< 1 мин").assertIsDisplayed()

        // Card 4: Regular + Lightened, > 8 h omits duration while keeping date & time
        compose.onNodeWithTag("history-feed-list").performScrollToNode(hasTestTag("history-card-4"))
        compose.onNodeWithTag("history-card-ribbon-4", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertWidthIsEqualTo(4.dp)
        compose.onNodeWithText("Облегчена").assertIsDisplayed()
        compose.onNodeWithText("18 НОЯ").assertIsDisplayed()
        compose.onNodeWithText("17:30").assertIsDisplayed()
        compose.onNodeWithText("8 ч 1 мин").assertDoesNotExist()

        // Card 5: Heavy + Lightened (50/50 split ribbon)
        compose.onNodeWithTag("history-feed-list").performScrollToNode(hasTestTag("history-card-5"))
        compose.onNodeWithTag("history-card-ribbon-5", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertWidthIsEqualTo(4.dp)
        compose.onNodeWithText("Тяжёлая · Облегчена").assertIsDisplayed()
        compose.onNodeWithText("1 ч").assertIsDisplayed()

        // Card 6: Light + Lightened (50/50 split ribbon), exact 8 h shown
        compose.onNodeWithTag("history-feed-list").performScrollToNode(hasTestTag("history-card-6"))
        compose.onNodeWithTag("history-card-ribbon-6", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertWidthIsEqualTo(4.dp)
        compose.onNodeWithText("Лёгкая · Облегчена").assertIsDisplayed()
        compose.onNodeWithText("8 ч").assertIsDisplayed()

        compose.onNodeWithTag("history-card-6").performClick()
        assertEquals(6L, openedId)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp")
    fun narrowScreenUses72DpCalendarColumn() {
        val zone = ZoneId.systemDefault()
        val finishedAt = ZonedDateTime.of(2026, 11, 26, 19, 42, 0, 0, zone).toInstant().toEpochMilli()
        val workouts = listOf(
            WorkoutSummary(
                id = 10L,
                programName = "Длинная программа тренировок для проверки усечения",
                dayName = "Очень длинное название тренировочного дня которое занимает две строки",
                startedAtMillis = finishedAt - 44 * 60_000L,
                finishedAtMillis = finishedAt,
                weekVariant = WeekVariant.HEAVY,
                isLightened = true,
            ),
            WorkoutSummary(
                id = 11L,
                programName = "Короткая программа",
                dayName = "День Б",
                startedAtMillis = finishedAt - 9 * 60 * 60_000L,
                finishedAtMillis = finishedAt,
            ),
        )
        val viewModel = HistoryViewModel(
            workouts = StaticHistoryRepository(workouts),
            preferencesStore = InMemoryWorkoutPreferencesStore(WorkoutPreferences(historyViewMode = HistoryViewMode.LIST)),
        )
        compose.setContent {
            FittyTheme {
                HistoryScreen(viewModel = viewModel, onOpen = {})
            }
        }

        compose.onNodeWithTag("history-card-calendar-10", useUnmergedTree = true).assertWidthIsEqualTo(72.dp)
        compose.onNodeWithText("Тяжёлая · Облегчена").assertIsDisplayed()
        val longProgramTop = compose.onNodeWithText("Длинная программа тренировок для проверки усечения")
            .getUnclippedBoundsInRoot().top - compose.onNodeWithTag("history-card-10").getUnclippedBoundsInRoot().top
        val shortProgramTop = compose.onNodeWithText("Короткая программа")
            .getUnclippedBoundsInRoot().top - compose.onNodeWithTag("history-card-11").getUnclippedBoundsInRoot().top
        assertEquals(longProgramTop, shortProgramTop)
    }
}

private class StaticHistoryRepository(
    items: List<WorkoutSummary>,
    private val delegate: FakeWorkoutsRepository = FakeWorkoutsRepository(),
) : WorkoutsRepository by delegate {
    override val history: Flow<List<WorkoutSummary>> = MutableStateFlow(items)
    override fun observeWorkout(id: Long): Flow<WorkoutSession?> = MutableStateFlow(null)
}
