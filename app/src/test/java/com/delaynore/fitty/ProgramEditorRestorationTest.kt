package com.delaynore.fitty

import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = ConsentedTestApplication::class)
class ProgramEditorRestorationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @After
    fun closeDatabase() {
        ApplicationProvider.getApplicationContext<FittyApplication>().deleteDatabase()
    }

    @Test
    fun restoredDayRouteReturnsHomeWhenTheProgramDraftIsGone() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.awaitText("Создать программу")
            tap("Создать программу")
            compose.awaitText("Добавить день")
            compose.onNodeWithText("Добавить день").performScrollTo().performClick()
            compose.awaitText("Тренировочный день")
            scenario.onActivity { it.viewModelStore.clear() }
            scenario.recreate()
            compose.awaitText("Создать программу")
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()
}
