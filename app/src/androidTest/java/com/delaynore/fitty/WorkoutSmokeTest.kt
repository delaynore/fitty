package com.delaynore.fitty

import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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
import org.junit.Test
import org.junit.runner.RunWith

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
            compose.awaitText("Создать программу")
            compose.onNodeWithText("Создать программу").assertIsDisplayed()
            compose.onNodeWithText("История").performClick()
            compose.awaitText("Завершённых тренировок пока нет")
        }
    }

    @SmokeTest
    @Test
    fun completesWorkoutOfflineAndFindsItsLoggedSetAfterReopening() {
        val wasInAirplaneMode = airplaneModeEnabled()
        val wifiWasEnabled = wifiEnabled()
        try {
            shell("cmd connectivity airplane-mode enable")
            shell("svc wifi disable")
            compose.waitUntil(timeoutMillis = 5_000) { !wifiEnabled() }
            assertEquals(true, airplaneModeEnabled())

            ActivityScenario.launch(MainActivity::class.java).use {
                compose.createAndStartWorkout()
                compose.onNodeWithTag("workout-finish-button").performClick()
                compose.awaitText("Нет записанных подходов")
                compose.onNodeWithText("Вернуться к тренировке").performClick()
                compose.logSet(1, "60,5", "8")
                closeSoftKeyboard()
                compose.onNodeWithTag("workout-finish-button").performSemanticsAction(SemanticsActions.OnLongClick)
                compose.awaitText("Тренировка завершена")
                compose.onNodeWithText("60,5 кг").assertIsDisplayed()
                compose.onNodeWithTag("summary-done-button").performClick()
                compose.awaitText("Силовая")
            }

            // Closing the Activity discards its ViewModels. Keep the Room file and reopen it.
            instrumentation.runOnMainSync { application.closeDatabase() }

            ActivityScenario.launch(MainActivity::class.java).use {
                compose.awaitText("Силовая")
                compose.onNodeWithText("История").performClick()
                compose.awaitText("День А")
                val today = LocalDate.now()
                val shortMonth = when (today.month) {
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
                compose.onNodeWithText("${today.dayOfMonth} $shortMonth").assertIsDisplayed()
                compose.onNodeWithText("День А").performClick()
                compose.awaitText("60,5 кг × 8")
                compose.onNodeWithText("Жим штанги лёжа").assertIsDisplayed()
                compose.onNodeWithText("60,5 кг × 8").assertIsDisplayed()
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

    private fun airplaneModeEnabled() = shell("settings get global airplane_mode_on") == "1"

    private fun wifiEnabled() = shell("cmd wifi status").startsWith("Wifi is enabled")

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command),
    ).bufferedReader().use { it.readText().trim() }
}
