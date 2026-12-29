package com.delaynore.fitty

import android.app.Service
import android.content.Intent
import android.net.ConnectivityManager
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.LinkAnnotation
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.delaynore.fitty.data.documents.readConsentRequirements
import com.delaynore.fitty.data.local.FittyDatabase
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.ConsentRequirements
import com.delaynore.fitty.domain.ConsentRevisions
import com.delaynore.fitty.domain.SavedRestTimer
import com.delaynore.fitty.domain.SavedSessionState
import com.delaynore.fitty.domain.WorkoutTimersSnapshot
import com.delaynore.fitty.platform.ConsentAccess
import com.delaynore.fitty.platform.workout.ACTION_REST_PLUS_30
import com.delaynore.fitty.platform.workout.ACTION_REST_RESET
import com.delaynore.fitty.platform.workout.ACTION_STOP_EXERCISE_TIMER
import com.delaynore.fitty.platform.workout.EXTRA_EXERCISE_ID
import com.delaynore.fitty.platform.workout.EXTRA_TIMER_TOKEN
import com.delaynore.fitty.platform.workout.EXTRA_WORKOUT_ID
import com.delaynore.fitty.platform.workout.SetTimerSignalService
import com.delaynore.fitty.platform.workout.SharedPreferencesWorkoutTimerStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = ConsentAccessTestApplication::class)
class ConsentAccessTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<ConsentAccessTestApplication>()
    private val requirements get() = app.assets.readConsentRequirements()

    @After
    fun cleanUp() {
        app.deleteDatabase()
    }

    @Test
    fun exitingWithoutConsentKeepsFittyLockedOnOfflineRelaunchAndRecreation() {
        goOffline()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertLocked()
            compose.onNodeWithText("Условия использования").performScrollTo().performClick()
            compose.awaitText("Условия использования Fitty")
            val safetyParagraph = hasText("памятке по безопасности", substring = true)
            compose.awaitNode(safetyParagraph)
            val safetyLink = compose.onNode(safetyParagraph).fetchSemanticsNode().config[SemanticsProperties.Text]
                .flatMap { it.getLinkAnnotations(0, it.length) }.single().item as LinkAnnotation.Clickable
            compose.runOnIdle { requireNotNull(safetyLink.linkInteractionListener).onClick(safetyLink) }
            compose.awaitNode(hasText("Оценивайте своё самочувствие", substring = true))
            compose.onNodeWithContentDescription("Назад").performClick()
            compose.awaitText("Условия использования Fitty")
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            assertLocked()
            compose.onNodeWithText("Выйти").performScrollTo().performClick()
            if (scenario.state != Lifecycle.State.DESTROYED) scenario.onActivity { assertTrue(it.isFinishing) }
        }
        ActivityScenario.launch<MainActivity>(workoutIntent(12L, 3L)).use { scenario ->
            assertLocked()
            scenario.recreate()
            assertLocked()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            if (scenario.state != Lifecycle.State.DESTROYED) scenario.onActivity { assertTrue(it.isFinishing) }
        }
        assertEquals(0, app.databaseOpens)
        assertFalse(ConsentAccess(app, requirements).canUseFitty.value)
    }

    @Test
    fun upgradeFromBeforeConsentBlocksWorkoutAndTimerActionsUntilAcceptedOffline() {
        goOffline()
        val bootCount = 1
        Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, bootCount)
        val set = LoggedSet(1, SetResult.WeightAndReps(60.0, 8))
        val (workoutId, exerciseId) = runBlocking {
            val container = app.appContainer(null)
            container.programs.saveProgram(
                TrainingProgram(
                    id = 0,
                    name = "Силовая",
                    days = listOf(
                        TrainingDay(
                            id = 0,
                            name = "День А",
                            exercises = listOf(
                                TrainingExercise(0, "Жим штанги лёжа", null, null),
                                TrainingExercise(0, "Приседание", null, null),
                            ),
                        ),
                    ),
                ),
            )
            val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
            val id = requireNotNull(container.workouts.startWorkout(dayId))
            val exercises = requireNotNull(container.workouts.observeWorkout(id).first()).exercises
            assertTrue(container.workouts.logSet(id, exercises.last(), set))
            id to exercises.last().id
        }
        app.closeDatabase()
        val timerStore = SharedPreferencesWorkoutTimerStore(app, app.activeDatabaseName)
        val snapshot = WorkoutTimersSnapshot(
            restTimer = SavedRestTimer(
                workoutId = workoutId,
                deadlineMillis = app.workoutTimerElapsedRealtime() + 120_000L,
                bootCount = bootCount,
                totalDurationMillis = 120_000L,
                ownerExerciseId = exerciseId,
            ),
            sessionState = SavedSessionState(workoutId, activeExerciseIndex = 1),
        )
        timerStore.save(snapshot)

        ActivityScenario.launch<MainActivity>(workoutIntent(workoutId, exerciseId)).use { scenario ->
            assertLocked()
            scenario.onActivity { activity ->
                InstrumentationRegistry.getInstrumentation()
                    .callActivityOnNewIntent(activity, workoutIntent(workoutId, exerciseId))
            }
            val controller = Robolectric.buildService(SetTimerSignalService::class.java).create()
            try {
                for (action in listOf(ACTION_STOP_EXERCISE_TIMER, ACTION_REST_PLUS_30, ACTION_REST_RESET)) {
                    val intent = Intent(action).putExtra(EXTRA_TIMER_TOKEN, "timer")
                    assertEquals(Service.START_NOT_STICKY, controller.get().onStartCommand(intent, 0, 1))
                }
            } finally {
                controller.destroy()
            }
            assertEquals(1, app.databaseOpens)
            assertEquals(snapshot, timerStore.read())

            val submit = compose.onNodeWithText("Принять и продолжить").assertIsNotEnabled()
            val adult = compose.onNodeWithText("Мне исполнилось 18 лет.").assertIsOff()
            val terms = compose.onNodeWithText(
                "Я принимаю пользовательское соглашение и ознакомился с политикой конфиденциальности.",
            ).assertIsOff()
            val safety = compose.onNodeWithText(
                "Я понимаю, что рекомендации приложения носят информационный характер.",
            ).assertIsOff()
            adult.performScrollTo().performClick().assertIsOn()
            compose.onNodeWithText("Политика конфиденциальности").performScrollTo().performClick()
            val privacyText = "Политика конфиденциальности GitHub"
            val paragraph = compose.onNodeWithText(privacyText, substring = true)
            compose.awaitNode(hasText(privacyText, substring = true))
            val text = paragraph.fetchSemanticsNode().config[SemanticsProperties.Text]
            assertTrue(text.all { it.getLinkAnnotations(0, it.length).isEmpty() })
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            adult.assertIsOn()
            terms.performScrollTo().performClick()
            submit.assertIsNotEnabled()
            safety.performScrollTo().performClick()
            submit.performScrollTo().assertIsEnabled().performClick()
            compose.awaitText("Продолжить тренировку")
            compose.onNodeWithText("Что нового").assertDoesNotExist()
            compose.onNodeWithTag("workout-finish-button").assertDoesNotExist()
            compose.onNodeWithText("Продолжить тренировку").performClick()
            compose.awaitText("Приседание")
            compose.awaitNode(hasTestTag("workout-finish-button"))
            val container = app.appContainer(null)
            assertEquals(1, container.activeWorkout.uiState.value.exerciseIndex)
            assertEquals(snapshot.restTimer?.deadlineMillis, container.activeWorkout.uiState.value.restDeadlineMillis)
            runBlocking {
                val workout = requireNotNull(container.workouts.observeWorkout(workoutId).first())
                val saved = workout.exercises.last().sets.single()
                assertTrue(saved.id > 0)
                assertEquals(set.copy(id = saved.id), saved)
            }
        }
        assertTrue(ConsentAccess(app, requirements).canUseFitty.value)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.awaitText("Продолжить тренировку")
            compose.onNodeWithContentDescription("История").performClick()
            compose.awaitNode(hasTestTag("history-calendar-zone"))
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.awaitNode(hasTestTag("settings-data-card"))
            compose.onNodeWithTag("settings-about-card").assertExists()
        }
    }

    @Test
    fun onlyAChangedRequiredRevisionPromptsAgainAndAcceptanceSavesCurrentRevisions() {
        runBlocking {
            val first = ConsentRevisions(1, 1, 1)
            val second = ConsentRevisions(2, 2, 2)
            val firstAccess = ConsentAccess(app, ConsentRequirements(first, first))
            assertFalse(firstAccess.canUseFitty.value)
            assertTrue(firstAccess.acceptCurrent())

            val typoFix = ConsentRequirements(second, first)
            assertTrue(ConsentAccess(app, typoFix).canUseFitty.value)
            for (required in listOf(first.copy(terms = 2), first.copy(privacyPolicy = 2), first.copy(safety = 2))) {
                assertFalse(ConsentAccess(app, ConsentRequirements(second, required)).canUseFitty.value)
            }

            val safetyUpdate = ConsentAccess(app, ConsentRequirements(second, first.copy(safety = 2)))
            assertTrue(safetyUpdate.acceptCurrent())
            assertTrue(ConsentAccess(app, ConsentRequirements(second, second)).canUseFitty.value)

            val missingMetadata = ConsentAccess(app, requirements = null)
            assertFalse(missingMetadata.canUseFitty.value)
            assertFalse(missingMetadata.acceptCurrent())
        }
    }

    private fun assertLocked() {
        compose.onNodeWithText("Требуется согласие с условиями").assertIsDisplayed()
        compose.onNodeWithTag("bottom-nav-bar").assertDoesNotExist()
        compose.onNodeWithText("Продолжить тренировку").assertDoesNotExist()
        compose.onNodeWithText("Экспортировать данные в JSON").assertDoesNotExist()
        compose.onNodeWithText("Удалить все данные").assertDoesNotExist()
    }

    private fun workoutIntent(workoutId: Long, exerciseId: Long) =
        Intent(app, MainActivity::class.java)
            .putExtra(EXTRA_WORKOUT_ID, workoutId)
            .putExtra(EXTRA_EXERCISE_ID, exerciseId)

    private fun goOffline() {
        Settings.Global.putInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        shadowOf(app.getSystemService(ConnectivityManager::class.java)).setActiveNetworkInfo(null)
    }
}

class ConsentAccessTestApplication : FittyApplication() {
    override val databaseName = "consent-test.db"
    internal var databaseOpens = 0
        private set

    override fun buildDatabase(): FittyDatabase {
        databaseOpens++
        return super.buildDatabase()
    }
}
