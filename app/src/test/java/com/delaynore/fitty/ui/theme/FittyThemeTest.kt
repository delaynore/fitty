package com.delaynore.fitty.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.R
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.LoadLampKind
import com.delaynore.fitty.ui.LoadLamps
import com.delaynore.fitty.ui.buildSessionLoadLamps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FittyThemeTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun darkThemePopulatesAllColorSchemeAndExtendedTokens() {
        lateinit var scheme: ColorScheme
        lateinit var extended: FittyExtendedColors
        lateinit var shapes: Shapes
        lateinit var materialTypography: Typography
        lateinit var extendedTypography: FittyExtendedTypography

        rule.setContent {
            FittyTheme {
                scheme = MaterialTheme.colorScheme
                extended = FittyTheme.colors
                shapes = MaterialTheme.shapes
                materialTypography = MaterialTheme.typography
                extendedTypography = FittyTheme.typography
            }
        }
        rule.waitForIdle()

        assertEquals(Color(0xFF0B0E0B), scheme.background)
        assertEquals(Color(0xFF0B0E0B), scheme.surfaceContainerLowest)
        assertEquals(Color(0xFF141914), scheme.surface)
        assertEquals(Color(0xFF1C231C), scheme.surfaceContainerLow)
        assertEquals(Color(0xFF1C231C), scheme.surfaceContainer)
        assertEquals(Color(0xFF1C231C), scheme.surfaceContainerHigh)
        assertEquals(Color(0xFF252D24), scheme.surfaceContainerHighest)
        assertEquals(Color(0xFF252D24), scheme.surfaceVariant)
        assertEquals(Color(0xFFC5FA55), scheme.primary)
        assertEquals(Color(0xFF303E1B), scheme.primaryContainer)
        assertEquals(Color(0xFFDDFF98), scheme.onPrimaryContainer)
        assertEquals(Color(0xFFFFB4AB), scheme.error)
        assertEquals(Color(0xFF361C1A), scheme.errorContainer)

        // Ensure no default Material 3 baseline purple leaked into secondary/tertiary slots
        assertNotEquals(Color(0xFFCCC2DC), scheme.secondary)
        assertNotEquals(Color(0xFFEFB8C8), scheme.tertiary)

        assertEquals(Color(0xFFF59E42), extended.loadHeavy)
        assertEquals(Color(0xFF5CC8FA), extended.loadLight)
        assertEquals(Color(0xFFC09BFF), extended.loadEase)
        assertEquals(Color(0xFFF5C469), extended.amber)
        assertEquals(Color(0xFF2B2416), extended.amberContainer)
        assertEquals(Color(0xFF6E3631), extended.errorBorder)
        assertEquals(Color(0xFFF7D16B), extended.warn)
        assertEquals(Color(0xFF231B04), extended.onWarn)
        assertEquals(Color(0xFF2C2514), extended.warnContainer)
        assertEquals(Color(0xFF594A22), extended.warnBorder)
        assertEquals(Color(0xFFFBE4A4), extended.onWarnContainer)

        assertEquals(RoundedCornerShape(8.dp), shapes.extraSmall)
        assertEquals(RoundedCornerShape(12.dp), shapes.small)
        assertEquals(RoundedCornerShape(16.dp), shapes.medium)
        assertEquals(RoundedCornerShape(20.dp), shapes.large)
        assertEquals(RoundedCornerShape(26.dp), shapes.extraLarge)

        assertEquals(InterFontFamily, materialTypography.bodyLarge.fontFamily)
        assertEquals(InterFontFamily, materialTypography.headlineLarge.fontFamily)
        assertEquals(BarlowCondensedFontFamily, extendedTypography.timer.fontFamily)
        assertEquals("tnum", extendedTypography.timer.fontFeatureSettings)
        assertEquals(BarlowCondensedFontFamily, extendedTypography.brandMark.fontFamily)
    }

    @Test
    fun offlineFontsAndOflLicensesExistInResources() {
        val context = RuntimeEnvironment.getApplication()
        val fontIds = listOf(
            R.font.inter_regular,
            R.font.inter_medium,
            R.font.inter_semibold,
            R.font.inter_bold,
            R.font.barlow_condensed_semibold,
            R.font.barlow_condensed_bold,
        )
        fontIds.forEach { id ->
            context.resources.openRawResource(id).use { stream ->
                assertTrue(stream.readBytes().isNotEmpty())
            }
        }
        listOf(R.raw.inter_ofl, R.raw.barlow_condensed_ofl).forEach { id ->
            val license = context.resources.openRawResource(id).bufferedReader().use { it.readText() }
            assertTrue(license.contains("SIL OPEN FONT LICENSE"))
        }
    }

    @Test
    fun loadLampsExposeIndividualAndPairedContentDescriptions() {
        rule.setContent {
            FittyTheme {
                LoadLamps(
                    lamps = buildSessionLoadLamps(WeekVariant.HEAVY, isLightened = true),
                )
            }
        }
        rule.onNodeWithContentDescription("Тяжёлая неделя").assertIsDisplayed()
        rule.onNodeWithContentDescription("Разовое облегчение").assertIsDisplayed()
        assertEquals(emptyList<LoadLampKind>(), buildSessionLoadLamps(WeekVariant.REGULAR, isLightened = false))
        assertEquals(listOf(LoadLampKind.Lightened), buildSessionLoadLamps(WeekVariant.REGULAR, isLightened = true))
        assertEquals(
            listOf(LoadLampKind.PlannedLight, LoadLampKind.Lightened),
            buildSessionLoadLamps(WeekVariant.LIGHT, isLightened = true),
        )
    }
}
