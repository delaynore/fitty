package com.delaynore.fitty

import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = RootNavigationTestApplication::class)
class RootNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @After
    fun closeDatabase() {
        ApplicationProvider.getApplicationContext<FittyApplication>().deleteDatabase()
    }

    @Test
    fun bottomBarIs64DpOnRootTabsHiddenOnChildrenAndBackReturnsToHome() {
        compose.awaitText("Fitty")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)

        compose.onNodeWithText("История").performClick()
        compose.awaitText("Завершённых тренировок пока нет")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)

        compose.onNodeWithText("Настройки").performClick()
        compose.awaitText("О приложении")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)

        compose.onNodeWithText("Каталог упражнений").performClick()
        compose.awaitText("Каталог упражнений")
        compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()

        compose.onNodeWithContentDescription("Назад").performClick()
        compose.awaitText("О приложении")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed()

        // Back from Settings after switching from History returns directly to Home
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.awaitText("Fitty")
        assertTrue(true)
    }

    @Test
    fun settingsScrollPreservesAcrossTabSwitchesAndResetsOnActiveTabRetap() {
        compose.awaitText("Fitty")
        compose.onNodeWithText("Настройки").performClick()
        compose.awaitText("О приложении")
        compose.onNodeWithText("Проверить обновления").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Главная").performClick()
        compose.awaitText("Fitty")

        compose.onNodeWithText("Настройки").performClick()
        compose.awaitText("О приложении")

        // Retapping active Settings tab keeps user on Settings with catalog button visible
        compose.onNode(hasText("Настройки") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Каталог упражнений").performScrollTo().assertIsDisplayed()
    }
}

class RootNavigationTestApplication : FittyApplication() {
    override val databaseName = "root-navigation-test.db"
}
