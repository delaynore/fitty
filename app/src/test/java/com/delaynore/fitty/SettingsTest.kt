package com.delaynore.fitty

import android.content.Intent
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.unit.height
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.delaynore.fitty.data.programs.TrainingDay
import com.delaynore.fitty.data.programs.TrainingExercise
import com.delaynore.fitty.data.programs.TrainingProgram
import com.delaynore.fitty.data.updates.FittyUpdate
import com.delaynore.fitty.data.updates.ReleaseHistoryCache
import com.delaynore.fitty.data.updates.ReleaseHistoryRepository
import com.delaynore.fitty.data.updates.UpdateChannel
import com.delaynore.fitty.data.updates.UpdateCheckResult
import com.delaynore.fitty.data.updates.UpdateDownloadFailure
import com.delaynore.fitty.data.updates.UpdateDownloadResult
import com.delaynore.fitty.data.updates.UpdateService
import com.delaynore.fitty.data.updates.InstallSession
import com.delaynore.fitty.platform.updates.UpdateInstaller
import com.delaynore.fitty.platform.updates.getPackageInfoCompat
import com.delaynore.fitty.data.workouts.LoggedSet
import com.delaynore.fitty.data.workouts.SetResult
import com.delaynore.fitty.domain.FakeTimerSignalPlayer
import com.delaynore.fitty.domain.SystemSoundMode
import com.delaynore.fitty.domain.TimerSignalPlayer
import com.delaynore.fitty.domain.TimerSound
import com.delaynore.fitty.ui.settings.UpdateInstallState
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
@Config(sdk = [36], qualifiers = "w480dp-h960dp", application = SettingsTestApplication::class)
class SettingsTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val application: SettingsTestApplication
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun deleteDatabase() {
        application.deleteDatabase()
    }

    @Test
    fun tonnageDisplayModePersistsAcrossActivityRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.onNodeWithContentDescription("Настройки").performClick()
            val estimated = compose.onNodeWithTag("settings-tonnage-mode-estimated")
            compose.scrollAboveBottomBar(estimated).performClick()
            estimated.assertIsSelected()

            scenario.recreate()
            compose.scrollAboveBottomBar(estimated).assertIsSelected()
        }
    }

    @Test
    fun eraseRequiresBothConfirmationsAndCanBeCancelledAtEitherStep() {
        val manager = requireNotNull(application.getSystemService(android.app.ActivityManager::class.java))
        val shadow = org.robolectric.Shadows.shadowOf(manager)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.scrollAboveBottomBar(compose.onNodeWithTag("settings-data-card")).performClick()
            compose.awaitText("Опасная зона")
            fun openWarning() {
                compose.onNodeWithTag("data-delete-button").performScrollTo().performClick()
                compose.awaitText("Продолжить")
                compose.waitForIdle()
                compose.onNodeWithText("Ранее экспортированные файлы сохранятся.", substring = true).assertIsDisplayed()
            }
            openWarning()
            compose.onNodeWithText("Отмена").performClick()
            assertFalse(shadow.isApplicationUserDataCleared())
            openWarning()
            compose.onNodeWithText("Продолжить").performClick()
            compose.onNodeWithText("Удалить навсегда").assertIsDisplayed().assertIsNotEnabled()
            compose.onNodeWithText("Отмена").performClick()
            assertFalse(shadow.isApplicationUserDataCleared())
            openWarning()
            compose.onNodeWithText("Продолжить").performClick()
            compose.onNodeWithTag("erase-confirmation-input").performTextInput("УДАЛИТЬ")
            compose.onNodeWithText("Удалить навсегда").assertIsEnabled().performClick()
            assertEquals(true, shadow.isApplicationUserDataCleared())
        }
    }

    @Test
    fun settingsShowsSectionsAndPersistsWorkoutTogglesAcrossAppRestart() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("Тренировка").assertIsDisplayed()
            compose.onNodeWithText("База упражнений").assertIsDisplayed()
            compose.onNodeWithText("Каталог упражнений").assertIsDisplayed()
            compose.onNodeWithText("Поиск, фильтры и техника выполнения").assertIsDisplayed()
            compose.onNodeWithText("Опрос о самочувствии").assertIsDisplayed().assertIsOn()
            compose.onNodeWithText("Подсказки по нагрузке").assertIsDisplayed().assertIsOn()
            compose.onNodeWithText("Праздновать достижения").assertIsDisplayed().assertIsOn()
            compose.onNodeWithTag("settings-about-card").performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Опрос о самочувствии").performClick()
            compose.onNodeWithText("Подсказки по нагрузке").performClick()
            compose.onNodeWithText("Праздновать достижения").performClick()
            compose.onNodeWithText("Опрос о самочувствии").assertIsOff()
            compose.onNodeWithText("Подсказки по нагрузке").assertIsOff()
            compose.onNodeWithText("Праздновать достижения").assertIsOff()
        }

        application.clearAppContainer()

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("Опрос о самочувствии").assertIsOff()
            compose.onNodeWithText("Подсказки по нагрузке").assertIsOff()
            compose.onNodeWithText("Праздновать достижения").assertIsOff()
        }
    }

    @Test
    fun restTimerTileAndSheetUpdateDurationRespectBoundsAndPersistAutoStart() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("Таймер отдыха").assertIsDisplayed()
            compose.onNodeWithText("2:00").assertIsDisplayed()
            compose.onNodeWithText("Автостарт вкл.").assertIsDisplayed()

            compose.onNodeWithText("Таймер отдыха").performClick()
            compose.onNodeWithText("Настройка синхронизируется с экраном тренировки.").assertIsDisplayed()
            compose.onNode(isSelectable() and hasText("2:00")).assertIsSelected()

            // Select preset 1:00 and step down to lower bound 0:15
            compose.onNode(isSelectable() and hasText("1:00")).performClick()
            compose.onNode(isSelectable() and hasText("1:00")).assertIsSelected()
            repeat(3) {
                compose.onNodeWithContentDescription("Уменьшить на 15 секунд").performClick()
            }
            compose.onNodeWithContentDescription("Уменьшить на 15 секунд").assertIsNotEnabled()
            compose.onNodeWithContentDescription("Увеличить на 15 секунд").assertIsEnabled()

            // Select preset 1:30, then 3:00, then step +15s to 3:15
            compose.onNode(isSelectable() and hasText("1:30")).performClick()
            compose.onNode(isSelectable() and hasText("1:30")).assertIsSelected()
            compose.onNode(isSelectable() and hasText("3:00")).performClick()
            compose.onNode(isSelectable() and hasText("3:00")).assertIsSelected()
            compose.onNodeWithContentDescription("Увеличить на 15 секунд").performClick()

            // Disable auto-start and close sheet
            compose.onNodeWithText("Автозапуск после подхода").assertIsOn().performClick()
            compose.onNodeWithText("Автозапуск после подхода").assertIsOff()
            compose.onNodeWithText("Готово").performClick()

            compose.onNodeWithText("3:15").assertIsDisplayed()
            compose.onNodeWithText("Старт вручную").assertIsDisplayed()
        }

        application.clearAppContainer()

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("3:15").assertIsDisplayed()
            compose.onNodeWithText("Старт вручную").assertIsDisplayed()
        }
    }

    @Test
    fun oneRmFormulaTileAndSheetShowAllSevenFormulasWithLiveEstimatesAndPersistSelection() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("Формула 1RM").assertIsDisplayed()
            compose.onNodeWithText("Эпли").assertIsDisplayed()
            compose.onNodeWithText("По умолчанию").assertIsDisplayed()

            compose.onNodeWithText("Формула 1RM").performClick()
            compose.onNodeWithText("Формула расчёта 1RM").assertIsDisplayed()
            compose.onNode(isSelectable() and hasText("Эпли · по умолчанию")).assertIsSelected()

            // Verify live working-weight estimates for 60 kg x 8 reps -> target 10 reps (inv at 12)
            compose.onNodeWithText("≈ 54,29 кг").assertIsDisplayed()
            compose.onNodeWithText("≈ 51,72 кг").assertIsDisplayed()
            compose.onNodeWithText("≈ 55,38 кг").assertIsDisplayed()
            compose.onNodeWithText("≈ 57,62 кг").assertIsDisplayed()
            compose.onNodeWithText("≈ 51,98 кг").assertIsDisplayed()
            compose.onNodeWithText("≈ 55,96 кг").assertIsDisplayed()
            compose.onNodeWithText("≈ 54,14 кг").assertIsDisplayed()

            compose.onNode(isSelectable() and hasText("Уотан")).performClick()
            compose.onNode(isSelectable() and hasText("Уотан")).assertIsSelected()
            compose.onNodeWithText("Готово").performClick()

            compose.onNodeWithText("Уотан").assertIsDisplayed()
            compose.onNodeWithText("Из 7 формул").assertIsDisplayed()
        }

        application.clearAppContainer()

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("Уотан").assertIsDisplayed()
            compose.onNodeWithText("Из 7 формул").assertIsDisplayed()
        }
    }

    @Test
    fun timerSignalRowAndSheetPreviewSoundsToggleVibrationAndPersistSelection() {
        val player = FakeTimerSignalPlayer()
        application.timerSignalPlayerOverride = player

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("Сигнал таймеров").assertIsDisplayed()
            compose.onNodeWithText("Мягкий звон · вибро").assertIsDisplayed()

            compose.onNodeWithText("Сигнал таймеров").performClick()
            compose.onNodeWithText("Общий сигнал для таймера отдыха и упражнений на время.").assertIsDisplayed()
            compose.onNode(isSelectable() and hasText("Мягкий звон · по умолчанию")).assertIsSelected()

            // Select Gong: triggers preview, shows playing indicator, updates summary
            compose.onNode(isSelectable() and hasText("Гонг")).performClick()
            compose.onNode(isSelectable() and hasText("Гонг")).assertIsSelected()
            compose.runOnIdle { assertEquals(listOf(TimerSound.GONG), player.previewedSounds) }

            // Toggle vibration off: no test vibration
            compose.onNodeWithText("Вибрация").assertIsOn().performClick()
            compose.onNodeWithText("Вибрация").assertIsOff()
            compose.onNodeWithText("Отключена для обоих таймеров").assertIsDisplayed()
            compose.runOnIdle { assertEquals(0, player.testVibrationCount) }
            compose.onNodeWithText("Готово").performClick()
            compose.onNodeWithText("Гонг").assertIsDisplayed()

            // Re-open, toggle vibration back on: runs test vibration
            compose.onNodeWithText("Сигнал таймеров").performClick()
            compose.onNodeWithText("Вибрация").assertIsOff().performClick()
            compose.onNodeWithText("Вибрация").assertIsOn()
            compose.onNodeWithText("Короткий виброотклик в 0:00").assertIsDisplayed()
            compose.runOnIdle { assertEquals(1, player.testVibrationCount) }
            compose.onNodeWithText("Готово").performClick()
            compose.onNodeWithText("Гонг · вибро").assertIsDisplayed()
        }

        application.clearAppContainer()

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("Гонг · вибро").assertIsDisplayed()

            // Select NONE with vibration enabled -> "Только вибрация", then disable vibration -> "Без сигнала"
            compose.onNodeWithText("Сигнал таймеров").performClick()
            compose.onNode(isSelectable() and hasText("Без звука")).performScrollTo().performClick()
            compose.onNode(isSelectable() and hasText("Без звука")).assertIsSelected()
            compose.onNodeWithText("Готово").performScrollTo().performClick()
            compose.onNodeWithText("Только вибрация").assertIsDisplayed()

            compose.onNodeWithText("Сигнал таймеров").performClick()
            compose.onNodeWithText("Вибрация").assertIsOn().performClick()
            compose.onNodeWithText("Готово").performScrollTo().performClick()
            compose.onNodeWithText("Без сигнала").assertIsDisplayed()
        }
    }

    @Test
    fun timerSignalSheetShowsSystemSoundModeHintsAndStillPreviewsSound() {
        val player = FakeTimerSignalPlayer(SystemSoundMode.VIBRATE)
        application.timerSignalPlayerOverride = player

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.onNodeWithText("Сигнал таймеров").performClick()
            compose.onNodeWithText(
                "Телефон в режиме вибрации: предпрослушка играет сразу, но на тренировке звук не сработает.",
            ).assertIsDisplayed()

            compose.onNode(isSelectable() and hasText("Щелчок")).performClick()
            compose.runOnIdle { assertEquals(listOf(TimerSound.CLICK), player.previewedSounds) }
            compose.onNodeWithText("Готово").performScrollTo().performClick()

            player.systemSoundMode = SystemSoundMode.SILENT_OR_DND
            compose.onNodeWithText("Сигнал таймеров").performClick()
            compose.onNodeWithText(
                "Включён беззвучный режим или «Не беспокоить»: на тренировке таймеры будут без звука и вибрации.",
            ).assertIsDisplayed()
        }
    }

    @Test
    fun checkingOnlyStartsOnRequestAndShowsTheNewBuildEvenWhenTheVersionNameMatches() {
        val checkStarted = CompletableDeferred<Long>()
        val result = CompletableDeferred<UpdateCheckResult>()
        application.updateServiceOverride = FakeUpdates { installedVersionCode ->
            checkStarted.complete(installedVersionCode)
            result.await()
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            val installed = application.packageManager.getPackageInfoCompat(application.packageName)
            val installedBuild = PackageInfoCompat.getLongVersionCode(installed)
            openAbout()
            compose.onNodeWithText("О приложении").assertIsDisplayed()
            compose.onNodeWithTag("kinetic-brand-badge").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Fitty").assertIsDisplayed()
            compose.onNodeWithText("Версия ${installed.versionName} · сборка $installedBuild").assertIsDisplayed()
            compose.onNodeWithText("Проверка обновлений вручную").assertIsDisplayed()
            compose.runOnIdle { assertFalse(checkStarted.isCompleted) }

            compose.onNodeWithText("Проверить обновления").performScrollTo().performClick()
            compose.onNodeWithText("Проверяем обновления…").assertIsDisplayed()
            compose.onNodeWithText("Проверяем…").assertIsNotEnabled()

            assertEquals(installedBuild, runBlocking { withTimeout(5_000) { checkStarted.await() } })
            val nextBuild = installedBuild + 1
            result.complete(
                UpdateCheckResult.Available(
                    FittyUpdate(installed.versionName.orEmpty(), nextBuild, "https://github.com/delaynore/fitty/releases/download/test/fitty-$nextBuild.apk"),
                ),
            )
            compose.awaitText("Доступно обновление")
            compose.onNodeWithText("Доступно обновление").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Версия ${installed.versionName} · сборка $nextBuild").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("v${installed.versionName}").assertIsDisplayed()
            compose.onNodeWithText("Обновить до v${installed.versionName}").assertIsEnabled()
        }
    }

    @Test
    fun aboutOpensBundledDocumentsAndLinksToDeveloperAndIssues() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Настройки").performClick()
            compose.scrollAboveBottomBar(compose.onNodeWithTag("settings-data-card")).assertIsDisplayed()
            compose.scrollAboveBottomBar(compose.onNodeWithTag("settings-about-card")).performClick()
            compose.onNodeWithText("GitHub Issues").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Разработчик · delaynore").performScrollTo().assertIsDisplayed()

            compose.onNodeWithText("Условия использования").performScrollTo().performClick()
            compose.awaitText("Условия использования Fitty")
            compose.onNodeWithContentDescription("Настройки").assertDoesNotExist()
            val paragraph = compose.onNodeWithText("памятке по безопасности", substring = true)
                .fetchSemanticsNode()
            val links = paragraph.config[SemanticsProperties.Text].flatMap { it.getLinkAnnotations(0, it.length) }
            val safetyLink = links.single().item as LinkAnnotation.Clickable
            compose.runOnIdle {
                requireNotNull(safetyLink.linkInteractionListener).onClick(safetyLink)
            }
            compose.awaitText("Безопасность тренировок")
            compose.onNodeWithContentDescription("Назад").performClick()
            compose.awaitText("Условия использования Fitty")

            compose.onNodeWithContentDescription("Назад").performClick()
            compose.onNodeWithText("Лицензии").performScrollTo().performClick()
            compose.onNodeWithText("Apache License 2.0").performClick()
            compose.awaitNode(hasText("TERMS AND CONDITIONS", substring = true))
        }
    }

    @Test
    fun opensVersionHistoryFromSettingsAndShowsLocalChangesWhenUpdateNotesAreOffline() {
        val updates = offerUpdate()
        val fetches = AtomicInteger()
        val published = LocalDate.of(2026, 12, 15).atStartOfDay(ZoneId.systemDefault()).toInstant()
        application.releaseHistoryOverride = ReleaseHistoryRepository(
            readBundled = { channel ->
                when (channel) {
                    UpdateChannel.Stable -> """
                        [{"versionCode":11,"versionName":"1.1","publishedAt":null,"notes":[]},
                         {"versionCode":12,"versionName":"1.1","publishedAt":"$published","notes":[
                          {"type":"removed","description":"Убрали лишний шаг."},
                          {"type":"fixed","description":"Исправили таймер.","issue":274},
                          {"type":"added","description":"Добавили историю."},
                          {"type":"changed","description":"Упростили настройки."}]}]
                    """.trimIndent()
                    UpdateChannel.Prerelease -> error("The stable screen must load only stable history")
                }
            },
            cache = ReleaseHistoryCache(application.cacheDir.resolve("offline-version-history-test")),
        ) { channel ->
            assertEquals(UpdateChannel.Stable, channel)
            fetches.incrementAndGet()
            throw IOException("Offline")
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            openAbout()
            compose.onNodeWithText("История версий").performScrollTo().performClick()
            val newest = compose.onNodeWithText("Версия 1.1 · сборка 12")
            val older = compose.onNodeWithText("Версия 1.1 · сборка 11")
            compose.awaitText("Версия 1.1 · сборка 12")
            assertTrue(newest.getUnclippedBoundsInRoot().top < older.getUnclippedBoundsInRoot().top)
            compose.onNodeWithText("15 декабря 2026").assertIsDisplayed()
            for (heading in listOf("Добавлено", "Улучшено", "Исправлено", "Удалено")) {
                compose.onNodeWithText(heading).assertIsDisplayed()
            }
            val note = compose.onNodeWithText("Исправили таймер. #274").fetchSemanticsNode()
            val links = note.config[SemanticsProperties.Text].flatMap { it.getLinkAnnotations(0, it.length) }
            assertEquals("https://github.com/delaynore/fitty/issues/274", (links.single().item as LinkAnnotation.Url).url)
            assertEquals(0, fetches.get())
            compose.onNodeWithContentDescription("Настройки").assertDoesNotExist()

            compose.onNodeWithContentDescription("Назад").performClick()
            compose.onNodeWithText("Проверить обновления").performScrollTo().performClick()
            compose.awaitText("Что нового")
            compose.onNodeWithText("Что нового").performScrollTo().performClick()
            compose.awaitText("Не удалось обновить историю.")
            newest.assertIsDisplayed()
            assertEquals(1, fetches.get())
            assertFalse(updates.downloadStarted.isCompleted)
        }
    }

    @Test
    fun updateCardKeepsFixedHeightAcrossAllStatesWithoutLayoutShift() {
        val checkResult = CompletableDeferred<UpdateCheckResult>()
        val downloadResult = CompletableDeferred<UpdateDownloadResult>()
        val updates = FakeUpdates(downloadResult = { downloadResult.await() }) {
            checkResult.await()
        }
        application.updateServiceOverride = updates

        ActivityScenario.launch(MainActivity::class.java).use {
            openAbout()
            compose.onNodeWithTag("update-card").performScrollTo()
            val idleHeight = compose.onNodeWithTag("update-card").getUnclippedBoundsInRoot().height

            // idle -> checking
            compose.onNodeWithText("Проверить обновления").performClick()
            compose.onNodeWithText("Проверяем обновления…").assertIsDisplayed()
            assertEquals(idleHeight, compose.onNodeWithTag("update-card").getUnclippedBoundsInRoot().height)

            // checking -> available
            checkResult.complete(
                UpdateCheckResult.Available(
                    FittyUpdate("1.1", 999, "https://github.com/delaynore/fitty/releases/download/test/fitty-999.apk"),
                ),
            )
            compose.awaitText("Доступно обновление")
            assertEquals(idleHeight, compose.onNodeWithTag("update-card").getUnclippedBoundsInRoot().height)

            // available -> downloading
            compose.onNodeWithText("Обновить до v1.1").performClick()
            compose.awaitText("Скачиваем обновление…")
            assertEquals(idleHeight, compose.onNodeWithTag("update-card").getUnclippedBoundsInRoot().height)

            // downloading -> error (DownloadFailed)
            downloadResult.complete(UpdateDownloadResult.Failed(UpdateDownloadFailure.Network))
            compose.awaitText("Повторить загрузку")
            assertEquals(idleHeight, compose.onNodeWithTag("update-card").getUnclippedBoundsInRoot().height)
        }
    }

    @Test
    fun aCompletedWorkoutDoesNotRequireAnUpdateWarning() {
        val updates = offerUpdate()
        createWorkout()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            awaitLoggedSet()
            compose.onNodeWithText("Продолжить тренировку").performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("workout-finish-button")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("workout-finish-button").performSemanticsAction(SemanticsActions.OnLongClick)
            compose.awaitText("Тренировка завершена")
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            findUpdate()
            compose.onNodeWithText("Обновить до v1.1").performScrollTo().performClick()
            compose.onNodeWithText("Идёт тренировка").assertDoesNotExist()
            assertInstallerOpened(updates)
        }
    }

    @Test
    fun anInProgressWorkoutWarnsBeforeDownloadAndLetsTheLifterGoBackOrContinue() {
        val updates = offerUpdate()
        createWorkout()
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitLoggedSet()
            compose.onNodeWithText("Продолжить тренировку").performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("workout-finish-button")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription("Назад").performClick()

            findUpdate()
            compose.onNodeWithText("Обновить до v1.1").performScrollTo().performClick()
            compose.awaitText("Идёт тренировка")
            compose.onNodeWithText("Идёт тренировка").assertIsDisplayed()
            compose.onNodeWithText("Записанные подходы сохранятся в базе, но установка перезапустит Fitty и остановит активные таймеры.")
                .assertIsDisplayed()
            compose.onNodeWithText("Обновить позже").performClick()
            compose.runOnIdle { assertFalse(updates.downloadStarted.isCompleted) }

            compose.onNodeWithText("Обновить до v1.1").performScrollTo().performClick()
            compose.awaitText("Идёт тренировка")
            compose.onNodeWithText("Скачать обновление").performClick()
            compose.onNodeWithText("Идёт тренировка").assertDoesNotExist()
            assertInstallerOpened(updates)
        }
    }

    @Test
    fun programAndDayEditorsDoNotExposeSettingsShortcutAndProgramsOpenDirectlyInEditor() {
        runBlocking {
            application.appContainer(null).programs.saveProgram(
                TrainingProgram(
                    0,
                    "Силовая",
                    listOf(TrainingDay(0, "День А", listOf(TrainingExercise(0, "Жим штанги лёжа", null, null)))),
                )
            )
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.awaitText("Силовая")
            compose.onNodeWithText("Мои программы").performClick()
            compose.awaitText("Силовая")
            compose.onNodeWithContentDescription("Меню программы «Силовая»").performClick()
            compose.onNodeWithText("Редактировать").performClick()

            compose.awaitText("Редактирование программы")
            compose.onNodeWithText("Редактировать программу").assertDoesNotExist()
            compose.onNodeWithContentDescription("Настройки").assertDoesNotExist()

            compose.onNodeWithTag("program-name").performTextInput(" v2")
            compose.onNodeWithContentDescription("Настройки").assertDoesNotExist()

            compose.onNodeWithText("День А").performClick()
            compose.awaitText("Тренировочный день")
            compose.onNodeWithContentDescription("Настройки").assertDoesNotExist()
        }
    }

    @Test
    fun aDownloadThatFinishesOnAnotherTabOnlyOpensTheInstallerOnceBackInSettings() {
        val download = CompletableDeferred<UpdateDownloadResult>()
        val updates = offerUpdate { download.await() }
        ActivityScenario.launch(MainActivity::class.java).use {
            findUpdate()
            compose.onNodeWithText("Обновить до v1.1").performScrollTo().performClick()
            compose.awaitText("Скачиваем обновление…")
            compose.onNodeWithText("Скачиваем обновление…").assertIsDisplayed()
            compose.onNodeWithContentDescription("Назад").performClick()
            compose.onNodeWithContentDescription("История").performClick()
            compose.runOnIdle { download.complete(UpdateDownloadResult.Downloaded(updates.apk)) }
            awaitReadyToInstall(updates)
            compose.runOnIdle { assertEquals(0, updates.installAttempts.get()) }

            openAbout()
            assertInstallerOpened(updates)
            compose.onNodeWithContentDescription("Назад").performClick()
            compose.onNodeWithContentDescription("Главная").performClick()
            openAbout()
            compose.runOnIdle { assertEquals(1, updates.installAttempts.get()) }
        }
    }

    @Test
    fun aDownloadThatFinishesInExerciseCatalogOnlyOpensTheInstallerOnceBackInSettings() {
        val download = CompletableDeferred<UpdateDownloadResult>()
        val updates = offerUpdate { download.await() }
        ActivityScenario.launch(MainActivity::class.java).use {
            findUpdate()
            compose.onNodeWithText("Обновить до v1.1").performScrollTo().performClick()
            compose.awaitText("Скачиваем обновление…")
            compose.onNodeWithContentDescription("Назад").performClick()
            compose.scrollAboveBottomBar("Каталог упражнений").performClick()
            compose.runOnIdle { download.complete(UpdateDownloadResult.Downloaded(updates.apk)) }
            awaitReadyToInstall(updates)
            compose.runOnIdle { assertEquals(0, updates.installAttempts.get()) }

            compose.onNodeWithContentDescription("Назад").performClick()
            compose.scrollAboveBottomBar(compose.onNodeWithTag("settings-about-card")).performClick()
            assertInstallerOpened(updates)
            compose.runOnIdle { assertEquals(1, updates.installAttempts.get()) }
        }
    }

    @Test
    fun aDownloadOnSettingsWaitsForTheAppToResumeBeforeOpeningTheInstaller() {
        val download = CompletableDeferred<UpdateDownloadResult>()
        val updates = offerUpdate { download.await() }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            findUpdate()
            compose.onNodeWithText("Обновить до v1.1").performScrollTo().performClick()
            compose.awaitText("Скачиваем обновление…")
            compose.onNodeWithText("Скачиваем обновление…").assertIsDisplayed()

            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.onActivity { download.complete(UpdateDownloadResult.Downloaded(updates.apk)) }
            awaitReadyToInstall(updates)
            compose.runOnIdle { assertEquals(0, updates.installAttempts.get()) }

            scenario.moveToState(Lifecycle.State.RESUMED)
            assertInstallerOpened(updates)
            compose.runOnIdle { assertEquals(1, updates.installAttempts.get()) }
        }
    }

    @Test
    fun downloadShowsProgressAsItBecomesAvailableAndWhenReturningToSettings() {
        val progress = CompletableDeferred<(Int) -> Unit>()
        offerUpdate { reportProgress ->
            progress.complete(reportProgress)
            awaitCancellation()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            findUpdate()
            compose.onNodeWithText("Обновить до v1.1").performScrollTo().performClick()
            assertProgress(ProgressBarRangeInfo.Indeterminate)
            val reportProgress = runBlocking { withTimeout(5_000) { progress.await() } }
            compose.runOnIdle { reportProgress(25) }
            assertProgress(ProgressBarRangeInfo(0.25f, 0f..1f))
            compose.onNodeWithText("25%").assertIsDisplayed()

            compose.onNodeWithContentDescription("Назад").performClick()
            compose.onNodeWithContentDescription("История").performClick()
            compose.awaitText("Завершённых тренировок пока нет")
            compose.runOnIdle { reportProgress(70) }
            openAbout()
            assertProgress(ProgressBarRangeInfo(0.7f, 0f..1f))
            compose.onNodeWithText("70%").assertIsDisplayed()
            compose.onNodeWithText("Отменить загрузку").performScrollTo().performClick()
            compose.onNodeWithText("Скачиваем обновление…").assertDoesNotExist()
            compose.onNodeWithText("Обновить до v1.1").assertIsEnabled()
        }
    }

    private fun createWorkout() = runBlocking {
        val container = application.appContainer(null)
        container.programs.saveProgram(TrainingProgram(0, "Силовая", listOf(
            TrainingDay(0, "День А", listOf(TrainingExercise(0, "Жим штанги лёжа", null, null))),
        )))
        val dayId = requireNotNull(container.programs.homeProgram.first()).days.single().id
        val workoutId = requireNotNull(container.workouts.startWorkout(dayId))
        val exercise = requireNotNull(container.workouts.observeWorkout(workoutId).first()).exercises.single()
        check(container.workouts.logSet(workoutId, exercise, LoggedSet(1, SetResult.WeightAndReps(60.0, 6))))
    }

    private fun awaitLoggedSet() {
        compose.awaitText("1 подход")
    }

    private fun assertProgress(progress: ProgressBarRangeInfo) {
        val matcher = SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, progress)
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(matcher).assertIsDisplayed()
    }

    private fun offerUpdate(download: (suspend ((Int) -> Unit) -> UpdateDownloadResult)? = null) = FakeUpdates(download) { installedCode ->
        val nextCode = installedCode + 1
        UpdateCheckResult.Available(
            FittyUpdate("1.1", nextCode, "https://github.com/delaynore/fitty/releases/download/test/fitty-$nextCode.apk"),
        )
    }.also { application.updateServiceOverride = it }

    private fun openAbout() {
        compose.onNodeWithContentDescription("Настройки").performClick()
        compose.scrollAboveBottomBar(compose.onNodeWithTag("settings-about-card")).performClick()
    }

    private fun findUpdate() {
        openAbout()
        compose.onNodeWithText("Проверить обновления").performScrollTo().performClick()
    }

    private fun awaitReadyToInstall(updates: FakeUpdates) {
        compose.waitUntil(timeoutMillis = 5_000) {
            application.appContainer(null).updates.uiState.value.updateInstall is UpdateInstallState.Ready
        }
    }

    private fun assertInstallerOpened(updates: FakeUpdates) {
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 5_000) { updates.installerOpened.isCompleted }
        assertEquals(updates.apk, runBlocking { updates.installerOpened.await() })
    }
}

private class FakeUpdates(
    private val downloadResult: (suspend ((Int) -> Unit) -> UpdateDownloadResult)? = null,
    private val check: suspend (Long) -> UpdateCheckResult,
) : UpdateService {
    val apk = File("downloaded-update.apk")
    val downloadStarted = CompletableDeferred<FittyUpdate>()
    val installerOpened = CompletableDeferred<File>()
    val installAttempts = AtomicInteger()

    override suspend fun checkForUpdate(installedVersionCode: Long) = check(installedVersionCode)
    override suspend fun pruneAbandonedDownloads(pendingPermissionApk: File?) = Unit

    override suspend fun download(update: FittyUpdate, installedVersionCode: Long, onProgress: (Int) -> Unit): UpdateDownloadResult {
        downloadStarted.complete(update)
        return downloadResult?.invoke(onProgress) ?: UpdateDownloadResult.Downloaded(apk)
    }

}

class SettingsTestApplication : ConsentedTestApplication() {
    override val databaseName = "settings-test.db"

    internal var updateServiceOverride: UpdateService? = null
    internal var releaseHistoryOverride: ReleaseHistoryRepository? = null
    internal var timerSignalPlayerOverride: TimerSignalPlayer? = null

    override val updateService: UpdateService
        get() = updateServiceOverride ?: super.updateService

    override val releaseHistoryRepository: ReleaseHistoryRepository
        get() = releaseHistoryOverride ?: super.releaseHistoryRepository

    override fun createTimerSignalPlayer(scope: CoroutineScope): TimerSignalPlayer =
        timerSignalPlayerOverride ?: super.createTimerSignalPlayer(scope)

    override val updateInstaller: UpdateInstaller by lazy {
        object : UpdateInstaller {
            override fun canRequestInstall() = true
            override suspend fun commitInstall(apk: File, expectedVersionCode: Long): InstallSession {
                val updates = requireNotNull(updateServiceOverride as? FakeUpdates)
                updates.installerOpened.complete(apk)
                updates.installAttempts.incrementAndGet()
                return InstallSession(42, updates.installAttempts.get().toLong())
            }
            override suspend fun abandonSession(sessionId: Int) = Unit
            override fun hasSession(sessionId: Int) = false
            override fun hasConfirmation(sessionId: Int, requestId: Long) = false
            override fun permissionIntent() = Intent()
            override fun takeConfirmation(sessionId: Int, requestId: Long): Intent = Intent()
        }
    }
}
