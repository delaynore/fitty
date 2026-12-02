package com.delaynore.fitty.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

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
    val warnContainer: Color,
    val warnBorder: Color,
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
    warnContainer = SemanticWarnContainer,
    warnBorder = SemanticWarnBorder,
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
    val pressIndication = remember(colorScheme.onSurface) {
        FittyPressIndication(colorScheme.onSurface)
    }
    CompositionLocalProvider(
        LocalFittyExtendedColors provides extendedColors,
        LocalFittyExtendedTypography provides extendedTypography,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FittyMaterialTypography,
            shapes = FittyShapes,
        ) {
            CompositionLocalProvider(
                LocalIndication provides pressIndication,
                content = content,
            )
        }
    }
}

private data class FittyPressIndication(
    private val tint: Color,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        FittyPressIndicationNode(interactionSource, tint)
}

private class FittyPressIndicationNode(
    private val interactionSource: InteractionSource,
    private val tint: Color,
) : Modifier.Node(), DrawModifierNode {
    private val overlayAlpha = Animatable(0f)

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        launch {
                            overlayAlpha.animateTo(PRESSED_ALPHA, tween(durationMillis = 80))
                        }
                    }
                    is PressInteraction.Release,
                    is PressInteraction.Cancel,
                    -> {
                        launch {
                            overlayAlpha.animateTo(0f, tween(durationMillis = 150))
                        }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val alpha = overlayAlpha.value
        if (alpha > 0f) {
            drawRect(color = tint.copy(alpha = alpha))
            invalidateDraw()
        }
    }

    private companion object {
        const val PRESSED_ALPHA = 0.10f
    }
}
