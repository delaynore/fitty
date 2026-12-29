package com.delaynore.fitty.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.data.exercises.FakeExerciseCatalogRepository
import com.delaynore.fitty.data.programs.FakeProgramsRepository
import com.delaynore.fitty.data.workouts.FakeWorkoutsRepository
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.ui.programs.ProgramsScreen
import com.delaynore.fitty.ui.programs.ProgramsViewModel
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LongTextDisplayTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun unspacedSixtyCharProgramNameKeepsSelectButtonVisibleAndClickableAtNarrowWidthAndLargeFont() {
        val longName = "Ж".repeat(60)
        val programs = FakeProgramsRepository()
        runBlocking {
            programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = longName,
                    days = listOf(TrainingDay(0, "Д".repeat(40), listOf(TrainingExercise(0, "У".repeat(60), 3, null)))),
                )
            )
        }
        val viewModel = ProgramsViewModel(programs, FakeWorkoutsRepository(), FakeExerciseCatalogRepository())
        var selectedCalled = false

        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.4f)) {
                FittyTheme {
                    Box(Modifier.width(360.dp)) {
                        ProgramsScreen(
                            viewModel = viewModel,
                            onBack = {},
                            onCreate = {},
                            onOpenProgram = {},
                            onSelected = { selectedCalled = true },
                        )
                    }
                }
            }
        }

        rule.onNodeWithText(longName).assertIsDisplayed()
        rule.onNodeWithContentDescription("Выбрать программу «$longName»")
            .assertIsDisplayed()
            .performClick()
        rule.runOnIdle { assertEquals(true, selectedCalled) }
    }
}
