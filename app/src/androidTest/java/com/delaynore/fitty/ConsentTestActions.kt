package com.delaynore.fitty

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider

internal fun ComposeTestRule.acceptConsentIfRequired() {
    val application = ApplicationProvider.getApplicationContext<FittyTestApplication>()
    if (application.consentAccess.canUseFitty.value) return

    awaitText("Требуется согласие с условиями")
    val submit = onNodeWithText("Принять и продолжить").assertIsNotEnabled()
    onNodeWithText("Безопасность тренировок").performScrollTo().performClick()
    awaitNode(hasText("Оценивайте своё самочувствие и возможности перед тренировкой.", substring = true))
    onNodeWithContentDescription("Назад").performClick()

    val checkboxes = listOf(
        "Мне исполнилось 18 лет.",
        "Я принимаю пользовательское соглашение и ознакомился с политикой конфиденциальности.",
        "Я понимаю, что рекомендации приложения носят информационный характер.",
    )
    for (text in checkboxes) {
        onNodeWithText(text).assertIsOff().performScrollTo().performClick()
    }
    submit.performScrollTo().performClick()
}
