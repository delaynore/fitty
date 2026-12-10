package com.delaynore.fitty

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.ui.FittyConfirmationSheet
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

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
        compose.onNodeWithContentDescription("Главная").assertIsSelected()

        compose.onNodeWithContentDescription("История").assertIsNotSelected().performClick()
        compose.awaitText("Завершённых тренировок пока нет")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)
        compose.onNodeWithContentDescription("История").assertIsSelected()

        compose.onNodeWithContentDescription("Настройки").assertIsNotSelected().performClick()
        compose.awaitText("Приложение и обновления")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed().assertHeightIsEqualTo(64.dp)
        compose.onNodeWithContentDescription("Настройки").assertIsSelected()

        compose.scrollAboveBottomBar("Каталог упражнений").performClick()
        compose.awaitText("Каталог упражнений")
        compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()

        compose.onNodeWithContentDescription("Назад").performClick()
        compose.awaitText("Приложение и обновления")
        compose.onNodeWithTag("bottom-nav-bar").assertIsDisplayed()

        // Back from Settings after switching from History returns directly to Home
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.awaitText("Fitty")
        compose.onNodeWithText("Приложение и обновления").assertDoesNotExist()
    }

    @Test
    fun floatingBarHandlesHorizontalAndVerticalSwipesAndTapsAboveTheIcon() {
        compose.awaitText("Fitty")
        val bar = compose.onNodeWithTag("bottom-nav-bar")
        bar.performTouchInput { swipeLeft() }
        compose.awaitText("Завершённых тренировок пока нет")
        compose.onNodeWithContentDescription("История").assertIsSelected()

        compose.onNodeWithContentDescription("Настройки").performTouchInput {
            click(center.copy(y = height * 0.06f))
        }
        compose.onNodeWithContentDescription("Настройки").assertIsSelected()
        val settingsHeader = compose.onNodeWithText("Настройки").assertIsDisplayed()

        bar.performTouchInput { swipe(center, center.copy(y = -height * 4f)) }
        settingsHeader.assertIsNotDisplayed()
        compose.onNodeWithContentDescription("Настройки").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "w360dp-h230dp")
    fun floatingBarScrollsEmptyHistoryAndRetapReturnsToTop() {
        compose.awaitText("Fitty")
        val historyTab = compose.onNodeWithContentDescription("История")
        historyTab.performClick()

        val emptyIconTag = "history-empty-icon"
        compose.awaitNode(hasTestTag(emptyIconTag))
        val emptyIcon = compose.onNodeWithTag(emptyIconTag).assertIsDisplayed()
        val initialTop = emptyIcon.getUnclippedBoundsInRoot().top
        val bar = compose.onNodeWithTag("bottom-nav-bar")
        bar.performTouchInput { swipe(center, center.copy(y = -height.toFloat())) }
        val scrolledTop = emptyIcon.getUnclippedBoundsInRoot().top
        assertTrue("The bar should scroll the empty History state", scrolledTop < initialTop)

        compose.onNodeWithContentDescription("Главная").performClick()
        historyTab.performClick()
        compose.awaitNode(hasTestTag(emptyIconTag))
        assertEquals(scrolledTop, emptyIcon.getUnclippedBoundsInRoot().top)

        historyTab.performClick()
        assertEquals(initialTop, emptyIcon.getUnclippedBoundsInRoot().top)
    }

    @Test
    @Config(qualifiers = "w360dp-h230dp")
    fun leavingHistoryStopsItsRetapScrollAtTheCurrentPosition() {
        compose.awaitText("Fitty")
        val history = compose.onNodeWithContentDescription("История")
        history.performClick()
        compose.awaitNode(hasTestTag("history-empty-icon"))
        val icon = compose.onNodeWithTag("history-empty-icon")
        val initialTop = icon.getUnclippedBoundsInRoot().top
        compose.onNodeWithTag("bottom-nav-bar").performTouchInput {
            swipe(center, center.copy(y = -height.toFloat()))
        }
        val scrolledTop = icon.getUnclippedBoundsInRoot().top
        assertTrue(scrolledTop < initialTop)

        compose.mainClock.autoAdvance = false
        history.performClick()
        repeat(4) { compose.mainClock.advanceTimeByFrame() }
        assertTrue(icon.getUnclippedBoundsInRoot().top > scrolledTop)

        val home = compose.onNodeWithContentDescription("Главная")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeUntil(192) { home.fetchSemanticsNode().config[SemanticsProperties.Selected] }
        val topAfterLeaving = icon.getUnclippedBoundsInRoot().top
        assertTrue(topAfterLeaving < initialTop)
        compose.mainClock.advanceTimeBy(600)
        compose.mainClock.autoAdvance = true
        history.performClick()
        compose.awaitNode(hasTestTag("history-empty-icon"))

        assertEquals(topAfterLeaving, icon.getUnclippedBoundsInRoot().top)
    }
}

internal fun ComposeTestRule.scrollAboveBottomBar(text: String): SemanticsNodeInteraction =
    scrollAboveBottomBar(onNodeWithText(text))

internal fun ComposeTestRule.scrollAboveBottomBar(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
    node.performScrollTo()
    val bar = onNodeWithTag("bottom-nav-bar")
    val overlap = node.fetchSemanticsNode().boundsInRoot.bottom - bar.fetchSemanticsNode().boundsInRoot.top
    if (overlap > 0) {
        bar.performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy -> scrollBy(0f, overlap) }
    }
    return node
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TabScrollAndBackPriorityTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun tabScrollStatePreservesAcrossSwitchAndResetsToZeroOnActiveRetap() {
        var activeTab by mutableStateOf(0)
        lateinit var scrollA: androidx.compose.foundation.ScrollState
        lateinit var scope: kotlinx.coroutines.CoroutineScope

        rule.setContent {
            scrollA = rememberScrollState()
            val scrollB = rememberScrollState()
            scope = rememberCoroutineScope()
            FittyTheme {
                Box(Modifier.height(200.dp)) {
                    if (activeTab == 0) {
                        Column(Modifier.fillMaxWidth().verticalScroll(scrollA)) {
                            repeat(30) { Text("Item A $it") }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().verticalScroll(scrollB)) {
                            repeat(30) { Text("Item B $it") }
                        }
                    }
                }
            }
        }

        rule.runOnIdle {
            scope.launch { scrollA.scrollTo(300) }
        }
        rule.waitForIdle()
        val savedScroll = scrollA.value
        assertTrue(savedScroll > 0)

        activeTab = 1
        rule.waitForIdle()
        activeTab = 0
        rule.waitForIdle()
        assertEquals(savedScroll, scrollA.value)

        // Simulate active-tab retap scrolling smoothly to 0
        rule.runOnIdle {
            scope.launch { scrollA.animateScrollTo(0) }
        }
        rule.waitForIdle()
        assertEquals(0, scrollA.value)
    }

    @Test
    fun backClosesModalSheetBeforeScreenAndIsIgnoredWhileSaving() {
        var showSheet by mutableStateOf(true)
        var saving by mutableStateOf(false)
        var screenBackCount = 0
        lateinit var dispatcher: androidx.activity.OnBackPressedDispatcher

        rule.setContent {
            dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            FittyTheme {
                BackHandler(enabled = !saving) { screenBackCount++ }
                if (showSheet) {
                    FittyConfirmationSheet(
                        title = "Подтверждение",
                        confirmLabel = "Ок",
                        dismissLabel = "Отмена",
                        onConfirm = {},
                        onDismiss = { showSheet = false },
                        busy = saving,
                    )
                }
            }
        }

        // With sheet open and not saving, Back closes the sheet without triggering screen Back
        rule.runOnIdle {
            (checkNotNull(ShadowDialog.getLatestDialog()) as androidx.activity.ComponentDialog)
                .onBackPressedDispatcher
                .onBackPressed()
        }
        rule.waitUntil(2_000) { !showSheet }
        assertEquals(0, screenBackCount)

        // While saving = true, screen Back is ignored
        saving = true
        rule.waitForIdle()
        rule.runOnIdle { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(0, screenBackCount)

        // Once saving finishes, Back navigates back on the screen
        saving = false
        rule.waitForIdle()
        rule.runOnIdle { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(1, screenBackCount)
    }
}

class RootNavigationTestApplication : FittyApplication() {
    override val databaseName = "root-navigation-test.db"
}
