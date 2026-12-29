package com.delaynore.fitty

import android.Manifest
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.junit.Test

@RunWith(AndroidJUnit4::class)
class WorkoutSmokeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val application get() = ApplicationProvider.getApplicationContext<FittyTestApplication>()

    @Before
    fun resetDatabase() {
        application.resetDatabase()
    }

    @SmokeTest
    @Test
    fun launchesWithCleanData() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.acceptConsentIfRequired()
            compose.awaitText("Создать программу")
            compose.onNodeWithText("Создать программу").assertIsDisplayed()
            compose.onNodeWithContentDescription("История").performClick()
            compose.awaitText("Завершённых тренировок пока нет")
        }
    }

    @SmokeTest
    @Test
    fun completesLightenedWorkoutAndEditsHistoryAfterReopeningOffline() {
        val wasInAirplaneMode = airplaneModeEnabled()
        val wifiWasEnabled = wifiEnabled()
        try {
            shell("cmd connectivity airplane-mode enable")
            shell("svc wifi disable")
            compose.waitUntil(timeoutMillis = 5_000) { !wifiEnabled() }
            assertEquals(true, airplaneModeEnabled())

            if (Build.VERSION.SDK_INT >= 33) {
                instrumentation.uiAutomation.grantRuntimePermission(
                    application.packageName,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
            }
            val workoutDate = LocalDate.now()
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.acceptConsentIfRequired()
                createAndStartLightenedWorkout()
                compose.onNodeWithTag("workout-finish-button").performClick()
                compose.awaitText("Нет записанных подходов")
                compose.onNodeWithText("Вернуться к тренировке").performClick()

                replaceExerciseForToday()
                compose.onNodeWithContentDescription("Запустить таймер отдыха").performClick()
                compose.awaitNode(hasContentDescription("Сбросить таймер отдыха"))
                compose.onNodeWithContentDescription("Сбросить таймер отдыха").performClick()
                compose.logSet(1, "60,5", "8")
                closeSoftKeyboard()
                holdToFinish()
                compose.awaitText("Тренировка завершена")
                compose.onNodeWithText("60,5 кг").assertIsDisplayed()
                compose.onNodeWithContentDescription("История").assertDoesNotExist()
                compose.onNodeWithTag("summary-done-button").performClick()
                compose.awaitText("Силовая")
            }

            // Closing the Activity discards its ViewModels. Keep the Room file and reopen it.
            instrumentation.runOnMainSync { application.closeDatabase() }

            ActivityScenario.launch(MainActivity::class.java).use {
                compose.awaitText("Силовая")
                compose.onNodeWithContentDescription("История").performClick()
                openHistoryWorkout(workoutDate)
                verifyAndEditHistory()
            }
        } finally {
            val airplaneMode = if (wasInAirplaneMode) "enable" else "disable"
            shell("cmd connectivity airplane-mode $airplaneMode")
            val wifi = if (wifiWasEnabled) "enable" else "disable"
            shell("svc wifi $wifi")
            compose.waitUntil(timeoutMillis = 5_000) { wifiEnabled() == wifiWasEnabled }
            assertEquals(wasInAirplaneMode, airplaneModeEnabled())
        }
    }

    private fun createAndStartLightenedWorkout() {
        compose.awaitText("Создать программу")
        compose.onNodeWithText("Создать программу").performClick()
        compose.onNodeWithTag("program-name").performTextInput("Силовая")
        closeSoftKeyboard()
        val alternatingWeeks = compose.onNodeWithTag("alternating-weeks-switch")
        alternatingWeeks.performScrollTo().performClick().assertIsOn()
        compose.onNodeWithText("Добавить день").performScrollTo().performClick()
        compose.onNodeWithTag("day-name").performTextInput("День А")
        compose.addCatalogExercise("Жим штанги лёжа")
        compose.onNodeWithText("Сохранить день").performClick()
        compose.onNodeWithText("Сохранить программу").performClick()

        val lightWeek = hasTestTag("home-week-toggle-light")
        compose.awaitNode(lightWeek)
        compose.onNode(lightWeek).performScrollTo().performClick()
        compose.awaitNode(lightWeek and isSelected())
        compose.onNodeWithTag("home-readiness-tired-button").performScrollTo().performClick()
        compose.onNodeWithTag("home-day-exercises").performScrollTo()
        compose.onNodeWithTag("home-preview-lightened-label").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("home-start-workout-button").performClick()
        compose.awaitNode(hasTestTag("workout-finish-button"))
    }

    private fun replaceExerciseForToday() {
        compose.onNodeWithTag("workout-exercise-title").performClick()
        compose.onNodeWithTag("workout-replace-action").performScrollTo().performClick()
        compose.awaitText("Замена · на сегодня")
        compose.searchExerciseCatalog("Жим гантелей лёжа")
        compose.awaitNode(hasContentDescription("Заменить на Жим гантелей лёжа"))
        compose.onNodeWithContentDescription("Заменить на Жим гантелей лёжа").performClick()
        compose.awaitNode(hasContentDescription("Карточка техники: Жим гантелей лёжа"))
    }

    private fun holdToFinish() {
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithTag("workout-finish-button").performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(1_400)
            compose.onRoot().performTouchInput { up() }
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    private fun openHistoryWorkout(workoutDate: LocalDate) {
        val historyList = hasTestTag("history-calendar-list")
        val workoutCard = hasText("День А") and hasClickAction()
        compose.awaitNode(historyList)
        compose.onNode(historyList).performScrollToNode(workoutCard)

        val card = compose.onNode(workoutCard).performScrollTo()
        val bottomBar = compose.onNodeWithTag("bottom-nav-bar")
        val overlap = card.fetchSemanticsNode().boundsInRoot.bottom -
            bottomBar.fetchSemanticsNode().boundsInRoot.top
        if (overlap > 0) {
            compose.onNode(historyList).performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
                val _ = scrollBy(0f, overlap)
            }
        }

        compose.onNode(
            hasText(calendarStamp(workoutDate)) or hasText(calendarStamp(LocalDate.now())),
        ).assertIsDisplayed()
        compose.onNodeWithText("Лёгкая · Облегчена").assertIsDisplayed()
        card.performClick()
    }

    private fun verifyAndEditHistory() {
        compose.awaitText("60,5 кг × 8")
        compose.onNodeWithTag("workout-details-hero").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Жим гантелей лёжа").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("968 кг") and hasAnyAncestor(hasTestTag("workout-details-tonnage")))
            .performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("60,5 кг × 8").performScrollTo().performClick()
        compose.awaitNode(hasTestTag("history-set-weight"))
        compose.onNodeWithTag("history-set-weight").performTextReplacement("65,5")
        closeSoftKeyboard()
        compose.onNodeWithTag("history-set-exercise-total").assertTextEquals("1 048 кг")
        compose.onNodeWithText("Сохранить").performScrollTo().performClick()
        compose.awaitText("65,5 кг × 8")
        compose.onNode(hasText("1 048 кг") and hasAnyAncestor(hasTestTag("workout-details-tonnage")))
            .performScrollTo().assertIsDisplayed()
        compose.onAllNodes(hasText("1 048 кг")).assertCountEquals(2)
    }

    private fun calendarStamp(date: LocalDate): String {
        val shortMonth = when (requireNotNull(date.month)) {
            Month.JANUARY -> "ЯНВ"
            Month.FEBRUARY -> "ФЕВ"
            Month.MARCH -> "МАР"
            Month.APRIL -> "АПР"
            Month.MAY -> "МАЙ"
            Month.JUNE -> "ИЮН"
            Month.JULY -> "ИЮЛ"
            Month.AUGUST -> "АВГ"
            Month.SEPTEMBER -> "СЕН"
            Month.OCTOBER -> "ОКТ"
            Month.NOVEMBER -> "НОЯ"
            Month.DECEMBER -> "ДЕК"
        }
        return "${date.dayOfMonth} $shortMonth"
    }

    private fun airplaneModeEnabled() = shell("settings get global airplane_mode_on") == "1"

    private fun wifiEnabled() = shell("cmd wifi status").startsWith("Wifi is enabled")

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText().trim() }
}
