package com.delaynore.fitty.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

internal val FittyDarkColorScheme: ColorScheme = darkColorScheme(
    primary = BrandPrimary,
    onPrimary = BrandOnPrimary,
    primaryContainer = BrandPrimaryContainer,
    onPrimaryContainer = BrandOnPrimaryContainer,
    inversePrimary = BrandPrimaryBorder,
    secondary = BrandTextMuted,
    onSecondary = BrandBackground,
    secondaryContainer = BrandSurfaceControl,
    onSecondaryContainer = BrandText,
    tertiary = SemanticLoadLight,
    onTertiary = BrandBackground,
    tertiaryContainer = SemanticLoadLightContainer,
    onTertiaryContainer = SemanticOnLoadLightContainer,
    background = BrandBackground,
    onBackground = BrandText,
    surface = BrandSurface,
    onSurface = BrandText,
    surfaceVariant = BrandSurfaceControl,
    onSurfaceVariant = BrandTextMuted,
    surfaceTint = BrandPrimary,
    inverseSurface = BrandInverseSurface,
    inverseOnSurface = BrandInverseOnSurface,
    error = SemanticError,
    onError = SemanticOnError,
    errorContainer = SemanticErrorContainer,
    onErrorContainer = SemanticOnErrorContainer,
    outline = BrandOutlineDim,
    outlineVariant = BrandOutline,
    scrim = BrandScrim,
    surfaceBright = BrandSurfaceControl,
    surfaceDim = BrandBackground,
    surfaceContainerLowest = BrandBackground,
    surfaceContainerLow = BrandSurfaceElevated,
    surfaceContainer = BrandSurfaceElevated,
    surfaceContainerHigh = BrandSurfaceElevated,
    surfaceContainerHighest = BrandSurfaceControl,
)

@Immutable
internal data class FittyExtendedColors(
    val primaryBorder: Color,
    val badgeDone: Color,
    val outlineStrong: Color,
    val textDim: Color,
    val textPlaceholder: Color,
    val textDisabled: Color,
    val errorBorder: Color,
    val loadHeavy: Color,
    val loadLight: Color,
    val onLoadLight: Color,
    val loadLightContainer: Color,
    val loadLightBorder: Color,
    val onLoadLightContainer: Color,
    val loadEase: Color,
    val loadEaseContainer: Color,
    val loadEaseBorder: Color,
    val onLoadEaseContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val amberBorder: Color,
    val onAmberContainer: Color,
    val warn: Color,
    val onWarn: Color,
    val warnContainer: Color,
    val warnBorder: Color,
    val onWarnContainer: Color,
    val downContainer: Color,
    val onDownContainer: Color,
    val exerciseTypeWeightBg: Color,
    val exerciseTypeWeightFg: Color,
    val exerciseTypeRepsBg: Color,
    val exerciseTypeRepsFg: Color,
    val exerciseTypeDurationBg: Color,
    val exerciseTypeDurationFg: Color,
    val exerciseTypeDistanceBg: Color,
    val exerciseTypeDistanceFg: Color,
    val bodyweight: Color,
    val surfaceHairline: Color,
    val surfaceDivider: Color,
    val surfaceSlider: Color,
    val surfaceSliderBorder: Color,
    val lockChipBg: Color,
    val lockChipBorder: Color,
    val revertBarBg: Color,
    val guardSurface: Color,
    val guardBorder: Color,
    val guardIcon: Color,
    val guardEditedSurface: Color,
    val guardEditedBorder: Color,
    val guardEditedIcon: Color,
    val guardArmedRowBg: Color,
    val suggestionInputBg: Color,
    val quickChipBorder: Color,
    val overtimeDialBg: Color,
    val doneCheckTint: Color,
    val homeLockedHeavyText: Color,
    val homeChipDoneBg: Color,
    val homeChipDoneBorder: Color,
    val homeChipDoneText: Color,
    val homeChipSkippedBg: Color,
    val homeChipSkippedBorder: Color,
    val homeChipSkippedText: Color,
    val homeChipSkippedBadgeBg: Color,
    val homeChipSkippedBadgeText: Color,
    val homeHeroDefaultGradientStart: Color,
    val homeChipRunningBg: Color,
    val calibrationJustRightBg: Color,
    val calibrationEstimateBoxBg: Color,
    val calibrationErrorCalloutText: Color,
)

internal val FittyDarkExtendedColors: FittyExtendedColors = FittyExtendedColors(
    primaryBorder = BrandPrimaryBorder,
    badgeDone = BrandBadgeDone,
    outlineStrong = BrandOutlineStrong,
    textDim = SemanticTextDim,
    textPlaceholder = SemanticTextPlaceholder,
    textDisabled = SemanticTextDisabled,
    errorBorder = SemanticErrorBorder,
    loadHeavy = SemanticLoadHeavy,
    loadLight = SemanticLoadLight,
    onLoadLight = SemanticOnLoadLight,
    loadLightContainer = SemanticLoadLightContainer,
    loadLightBorder = SemanticLoadLightBorder,
    onLoadLightContainer = SemanticOnLoadLightContainer,
    loadEase = SemanticLoadEase,
    loadEaseContainer = SemanticLoadEaseContainer,
    loadEaseBorder = SemanticLoadEaseBorder,
    onLoadEaseContainer = SemanticOnLoadEaseContainer,
    amber = SemanticAmber,
    amberContainer = SemanticAmberContainer,
    amberBorder = SemanticAmberBorder,
    onAmberContainer = SemanticOnAmberContainer,
    warn = SemanticWarn,
    onWarn = SemanticOnWarn,
    warnContainer = SemanticWarnContainer,
    warnBorder = SemanticWarnBorder,
    onWarnContainer = SemanticOnWarnContainer,
    downContainer = SemanticDownContainer,
    onDownContainer = SemanticOnDownContainer,
    exerciseTypeWeightBg = ExerciseTypeWeightBg,
    exerciseTypeWeightFg = ExerciseTypeWeightFg,
    exerciseTypeRepsBg = ExerciseTypeRepsBg,
    exerciseTypeRepsFg = ExerciseTypeRepsFg,
    exerciseTypeDurationBg = ExerciseTypeDurationBg,
    exerciseTypeDurationFg = ExerciseTypeDurationFg,
    exerciseTypeDistanceBg = ExerciseTypeDistanceBg,
    exerciseTypeDistanceFg = ExerciseTypeDistanceFg,
    bodyweight = SemanticBodyweight,
    surfaceHairline = BrandSurfaceHairline,
    surfaceDivider = BrandSurfaceDivider,
    surfaceSlider = BrandSurfaceSlider,
    surfaceSliderBorder = BrandSurfaceSliderBorder,
    lockChipBg = BrandLockChipBg,
    lockChipBorder = BrandLockChipBorder,
    revertBarBg = BrandRevertBarBg,
    guardSurface = GuardSurface,
    guardBorder = GuardBorder,
    guardIcon = GuardIcon,
    guardEditedSurface = GuardEditedSurface,
    guardEditedBorder = GuardEditedBorder,
    guardEditedIcon = GuardEditedIcon,
    guardArmedRowBg = GuardArmedRowBg,
    suggestionInputBg = SuggestionInputBg,
    quickChipBorder = QuickChipBorder,
    overtimeDialBg = OvertimeDialBg,
    doneCheckTint = DoneCheckTint,
    homeLockedHeavyText = HomeLockedHeavyText,
    homeChipDoneBg = HomeChipDoneBg,
    homeChipDoneBorder = HomeChipDoneBorder,
    homeChipDoneText = HomeChipDoneText,
    homeChipSkippedBg = HomeChipSkippedBg,
    homeChipSkippedBorder = HomeChipSkippedBorder,
    homeChipSkippedText = HomeChipSkippedText,
    homeChipSkippedBadgeBg = HomeChipSkippedBadgeBg,
    homeChipSkippedBadgeText = HomeChipSkippedBadgeText,
    homeHeroDefaultGradientStart = HomeHeroDefaultGradientStart,
    homeChipRunningBg = HomeChipRunningBg,
    calibrationJustRightBg = CalibrationJustRightBg,
    calibrationEstimateBoxBg = CalibrationEstimateBoxBg,
    calibrationErrorCalloutText = CalibrationErrorCalloutText,
)

private val LocalFittyExtendedColors = staticCompositionLocalOf { FittyDarkExtendedColors }
private val LocalFittyExtendedTypography = staticCompositionLocalOf { FittyDefaultExtendedTypography }

internal object FittyTheme {
    val colors: FittyExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalFittyExtendedColors.current

    val typography: FittyExtendedTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalFittyExtendedTypography.current
}

@Composable
internal fun FittyTheme(
    colorScheme: ColorScheme = FittyDarkColorScheme,
    extendedColors: FittyExtendedColors = FittyDarkExtendedColors,
    extendedTypography: FittyExtendedTypography = FittyDefaultExtendedTypography,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalFittyExtendedColors provides extendedColors,
        LocalFittyExtendedTypography provides extendedTypography,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FittyMaterialTypography,
            shapes = FittyShapes,
            content = content,
        )
    }
}
