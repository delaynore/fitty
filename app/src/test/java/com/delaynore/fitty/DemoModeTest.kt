package com.delaynore.fitty

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.exercises.ExerciseGoal
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp", application = DemoModeTestApplication::class)
class DemoModeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application: DemoModeTestApplication
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        application.deleteDatabase()
    }

    @Test
    fun tenTapsOnSettingsHeaderOpensDeveloperMenu() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.awaitText("Приложение и обновления")

            val header = compose.onNodeWithTag("settings-header")
            repeat(9) { header.performClick() }
            compose.onNodeWithTag("developer-menu-sheet").assertDoesNotExist()

            header.performClick()
            compose.onNodeWithTag("developer-menu-sheet").assertIsDisplayed()
            compose.onNodeWithText("Меню разработчика").assertIsDisplayed()
            compose.onNodeWithText("Демо-режим").assertIsDisplayed()
        }
    }

    @Test
    fun demoModeSeedsIsolatedDatabaseAndPreservesRealUserData() = runBlocking {
        // Seed real user program
        val realContainer = application.appContainer(null)
        realContainer.programs.saveProgram(
            TrainingProgram(
                id = 0,
                name = "Моя личная программа",
                days = listOf(TrainingDay(0, "Личный день", listOf(TrainingExercise(0, "Жим", 3, ExerciseGoal.Repetitions(8))))),
            ),
        )
        assertEquals(listOf("Моя личная программа"), realContainer.programs.allPrograms.first().map { it.name })
        assertTrue(realContainer.workouts.history.first().isEmpty())

        // Enable Demo Mode -> switches to isolated seeded demo database
        application.setDemoModeEnabled(true)
        assertTrue(application.isDemoModeEnabled)
        val demoContainer = application.appContainer(null)
        val demoPrograms = demoContainer.programs.allPrograms.first().map { it.name }
        assertTrue("Верх / Низ 4 дня" in demoPrograms)
        assertFalse("Моя личная программа" in demoPrograms)
        val demoHistory = demoContainer.workouts.history.first()
        assertTrue("Demo history should contain multiple workouts across months", demoHistory.size >= 8)
        assertTrue("Demo history should contain weighted workouts", demoHistory.any { it.tonnageKg != null })
        assertTrue("Demo history should contain non-weighted workouts", demoHistory.any { it.tonnageKg == null })
        val demoCatalog = demoContainer.catalog.allExercises.first()
        assertTrue("Demo custom exercise should deserialize cleanly", demoCatalog.any { it.isCustom && it.name == "Тяга резины к лицу (демо)" })

        // Disable Demo Mode -> real user data is completely untouched
        application.setDemoModeEnabled(false)
        assertFalse(application.isDemoModeEnabled)
        val restoredContainer = application.appContainer(null)
        assertEquals(listOf("Моя личная программа"), restoredContainer.programs.allPrograms.first().map { it.name })
        assertTrue(restoredContainer.workouts.history.first().isEmpty())
    }
}

class DemoModeTestApplication : FittyApplication() {
    override val databaseName = "demo-mode-test.db"
}
