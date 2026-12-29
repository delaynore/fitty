package com.delaynore.fitty

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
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
import com.delaynore.fitty.domain.BuiltInBodyMetrics
import com.delaynore.fitty.domain.MeasurementSide
import com.delaynore.fitty.domain.WeeklyFactCategory
import com.delaynore.fitty.domain.calculateWeeklyFacts
import com.delaynore.fitty.domain.calculateWeeklyLoadSummary
import com.delaynore.fitty.domain.calendarWeekStart
import java.time.LocalDate
import java.time.ZoneId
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
    fun tenTapsOnSettingsTabOpensDeveloperMenuScreen() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val settingsTab = compose.onNodeWithContentDescription("Настройки")
            settingsTab.performClick()
            compose.awaitText("О приложении")

            repeat(9) { settingsTab.performClick() }
            compose.onNodeWithTag("developer-menu-screen").assertDoesNotExist()

            settingsTab.performClick()
            compose.onNodeWithTag("developer-menu-screen").assertIsDisplayed()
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
        assertTrue("Demo gravitron exercise should deserialize cleanly", demoCatalog.any { it.isCustom && it.name == "Подтягивания в гравитроне (демо)" })

        // Analytics weekly load coverage: current week has all 4 ExerciseTypes + snapshots, prev week hides duration/distance, 2 weeks ago is empty
        val completedWorkouts = demoContainer.workouts.completedWorkouts.first()
        assertTrue("Demo workouts should carry catalog snapshots", completedWorkouts.any { session ->
            session.exercises.any { it.catalogExerciseId == "barbell-bench-press" && it.snapshot != null }
        })
        val today = LocalDate.now()
        val zoneId = ZoneId.systemDefault()
        val currentWeekStart = calendarWeekStart(today)
        val currentWeekSummary = calculateWeeklyLoadSummary(completedWorkouts, currentWeekStart, today, zoneId)
        assertTrue("Current week should have weighted reps", (currentWeekSummary.weightedReps ?: 0) > 0)
        assertTrue("Current week should have external tonnage", (currentWeekSummary.externalTonnageKg ?: 0.0) > 0.0)
        assertTrue("Current week should have bodyweight reps", (currentWeekSummary.bodyweightReps ?: 0) > 0)
        assertTrue("Current week should have duration exercise seconds", (currentWeekSummary.durationExerciseSeconds ?: 0) > 0)
        assertTrue("Current week should have distance meters", (currentWeekSummary.distanceMeters ?: 0.0) > 0.0)
        assertTrue("Current week should have muscle breakdown", currentWeekSummary.muscleParticipation.anatomical.isNotEmpty())

        val prevWeekSummary = calculateWeeklyLoadSummary(completedWorkouts, currentWeekStart.minusWeeks(1), today, zoneId)
        assertTrue("Previous week should have workouts", prevWeekSummary.completedWorkoutsCount >= 2)
        assertEquals("Previous week should hide distance KPI", null, prevWeekSummary.distanceMeters)
        assertEquals("Previous week should hide duration KPI", null, prevWeekSummary.durationExerciseSeconds)

        val emptyWeekSummary = calculateWeeklyLoadSummary(completedWorkouts, currentWeekStart.minusWeeks(2), today, zoneId)
        assertEquals("Two weeks ago should be an empty week for Analytics testing", 0, emptyWeekSummary.completedWorkoutsCount)

        // Weekly facts coverage in Demo mode: all 4 families present deterministically on current week
        val currentWeekFacts = calculateWeeklyFacts(completedWorkouts, currentWeekStart, today, zoneId)
        assertEquals(
            "Current week should show 3 summary facts, got: ${currentWeekFacts.allFacts.map { it.kind }}",
            3,
            currentWeekFacts.summaryFacts.size,
        )
        assertTrue("Current week should have more than 3 facts for 'Все факты'", currentWeekFacts.hasMoreFacts)
        val factCategories = currentWeekFacts.allFacts.map { it.category }.toSet()
        assertTrue(
            "Demo current week should include an unusual event fact, got: $factCategories",
            WeeklyFactCategory.UNUSUAL_EVENT in factCategories,
        )
        assertTrue(
            "Demo current week should include a trend fact, got: $factCategories",
            WeeklyFactCategory.TREND in factCategories,
        )
        assertTrue(
            "Demo current week should include a within-week fact, got: $factCategories",
            factCategories.any {
                it == WeeklyFactCategory.EXERCISE_FREQUENCY ||
                    it == WeeklyFactCategory.MUSCLES ||
                    it == WeeklyFactCategory.TIME ||
                    it == WeeklyFactCategory.VARIETY
            },
        )
        assertTrue(
            "Demo current week should include a fun comparison fact, got: $factCategories",
            WeeklyFactCategory.FUN_COMPARISON in factCategories,
        )

        // Body Measurements coverage: pinned, paired, custom, archived, and presets
        val summaries = demoContainer.bodyMeasurements.summaries.first()
        val weightSummary = summaries.firstOrNull { it.metric.id == BuiltInBodyMetrics.BODY_WEIGHT_ID }
        assertTrue("Body weight should have latest and previous values", weightSummary?.latest != null && weightSummary.previousValue != null)
        assertTrue("Paired bicep metric should have LEFT and RIGHT summaries", summaries.any { it.metric.id == BuiltInBodyMetrics.BICEP_ID && it.side == MeasurementSide.LEFT && it.latest != null } &&
            summaries.any { it.metric.id == BuiltInBodyMetrics.BICEP_ID && it.side == MeasurementSide.RIGHT && it.latest != null })
        assertTrue("Custom active metric should be seeded", summaries.any { it.metric.name == "Сила хвата" && it.latest != null })
        val archivedMetrics = demoContainer.bodyMeasurements.archivedMetrics.first()
        val archivedHr = archivedMetrics.firstOrNull { it.name == "Пульс покоя" }
        assertTrue("Archived custom metric should be seeded", archivedHr != null)
        assertTrue("Archived custom metric should have history", demoContainer.bodyMeasurements.countMeasurementsForMetric(archivedHr!!.id) >= 2)
        val presets = demoContainer.bodyMeasurements.presets.first()
        assertTrue("Body measurement presets should be seeded", presets.size >= 2)

        // Disable Demo Mode -> real user data is completely untouched
        application.setDemoModeEnabled(false)
        assertFalse(application.isDemoModeEnabled)
        val restoredContainer = application.appContainer(null)
        assertEquals(listOf("Моя личная программа"), restoredContainer.programs.allPrograms.first().map { it.name })
        assertTrue(restoredContainer.workouts.history.first().isEmpty())
    }
}

class DemoModeTestApplication : ConsentedTestApplication() {
    override val databaseName = "demo-mode-test.db"
}
