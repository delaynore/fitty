package com.delaynore.fitty.ui.settings

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.height
import com.delaynore.fitty.data.updates.FittyUpdate
import com.delaynore.fitty.data.updates.UpdateCheckFailure
import com.delaynore.fitty.data.updates.UpdateCheckResult
import com.delaynore.fitty.ui.theme.FittyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class UpdateCardHeightTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun updateCardKeepsFixedHeightAcrossAllEightStates() {
        val sampleUpdate = FittyUpdate(
            versionName = "1.2",
            versionCode = 12,
            apkUrl = "https://github.com/delaynore/fitty/releases/download/v1.2/fitty-12.apk",
        )
        val states = listOf(
            "idle" to Pair(UpdateCheckState.Idle, UpdateInstallState.Idle),
            "checking" to Pair(UpdateCheckState.Checking, UpdateInstallState.Idle),
            "uptodate" to Pair(UpdateCheckState.Checked(UpdateCheckResult.UpToDate), UpdateInstallState.Idle),
            "available" to Pair(UpdateCheckState.Checked(UpdateCheckResult.Available(sampleUpdate)), UpdateInstallState.Idle),
            "downloading" to Pair(
                UpdateCheckState.Checked(UpdateCheckResult.Available(sampleUpdate)),
                UpdateInstallState.Downloading(percent = 42),
            ),
            "permission" to Pair(
                UpdateCheckState.Checked(UpdateCheckResult.Available(sampleUpdate)),
                UpdateInstallState.RequestingPermission(File("fitty-12.apk"), expectedVersionCode = 12L),
            ),
            "installer_ready" to Pair(
                UpdateCheckState.Checked(UpdateCheckResult.Available(sampleUpdate)),
                UpdateInstallState.Ready(File("fitty-12.apk"), expectedVersionCode = 12L),
            ),
            "error" to Pair(
                UpdateCheckState.Checked(UpdateCheckResult.Failed(UpdateCheckFailure.Network)),
                UpdateInstallState.Idle,
            ),
        )

        var current by mutableStateOf(states.first().second)

        compose.setContent {
            FittyTheme {
                SettingsContent(
                    onExport = {},
                    state = SettingsUiState(
                        installedApp = InstalledApp(versionName = "1.1", versionCode = 11),
                        updateCheck = current.first,
                        updateInstall = current.second,
                    ),
                    scrollState = rememberScrollState(),
                    onSelectRestSeconds = {},
                    onStepRestSeconds = {},
                    onToggleRestAutoStart = {},
                    onSelectOneRmFormula = {},
                    onSelectTimerSound = {},
                    onToggleTimerVibration = {},
                    onOpenTimerSignalSheet = {},
                    onDismissTimerSignalSheet = {},
                    onToggleReadinessCheckIn = {},
                    onToggleLoadPrompts = {},
                    onBrowseExercises = {},
                    onOpenReleaseHistory = {},
                    onOpenUpdateNotes = {},
                    onOpenLegalDocument = {},
                    onOpenLicenses = {},
                    onCheck = {},
                    onUpdate = {},
                    onConfirmDownload = {},
                    onDismissWarning = {},
                    onCancelDownload = {},
                    onContinueInstallation = {},
                )
            }
        }

        compose.onNodeWithTag("update-card").performScrollTo()
        val baselineHeight = compose.onNodeWithTag("update-card").getUnclippedBoundsInRoot().height

        for ((label, pair) in states.drop(1)) {
            current = pair
            compose.waitForIdle()
            val height = compose.onNodeWithTag("update-card").getUnclippedBoundsInRoot().height
            assertEquals("UpdateCard height shifted in state '$label'", baselineHeight, height)
        }
    }
}
