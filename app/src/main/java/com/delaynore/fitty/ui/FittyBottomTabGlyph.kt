package com.delaynore.fitty.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser

private const val GearPath =
    "M9.8 2.5h4.4l.5 2.9 1.3.8 2.8-1L21 9l-2.2 1.9v2.2L21 15l-2.2 3.8-2.8-1-1.3.8-.5 2.9H9.8" +
        "l-.5-2.9-1.3-.8-2.8 1L3 15l2.2-1.9v-2.2L3 9l2.2-3.8 2.8 1 1.3-.8z"
private const val GearHole = "M14.8 12a2.8 2.8 0 1 0-5.6 0 2.8 2.8 0 1 0 5.6 0z"

internal enum class BottomTabIcon(val outline: String, val filled: String) {
    Home(
        outline = "M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z",
        filled = "M2.4 10.3l9-8a.9.9 0 0 1 1.2 0l9 8c.2.18.3.43.3.7v9a1.9 1.9 0 0 1-1.9 1.9h-5.8" +
            "v-6H9.8v6H4A1.9 1.9 0 0 1 2.1 20v-9c0-.27.1-.52.3-.7z",
    ),
    History(
        outline = "M21 12a9 9 0 1 0-18 0 9 9 0 1 0 18 0z M12 7v5l3 2",
        filled = "M12 2.1a9.9 9.9 0 1 0 0 19.8 9.9 9.9 0 0 0 0-19.8z" +
            "m.9 4.9a.9.9 0 0 0-1.8 0v5c0 .3.15.58.4.75l3 2a.9.9 0 0 0 1-1.5l-2.6-1.73z",
    ),
    Analytics(
        outline = "M5 20v-7 M12 20V5 M19 20v-10",
        filled = "M3.2 13a1.8 1.8 0 0 1 3.6 0v7a1.8 1.8 0 0 1-3.6 0z" +
            " M10.2 5a1.8 1.8 0 0 1 3.6 0v15a1.8 1.8 0 0 1-3.6 0z" +
            " M17.2 10a1.8 1.8 0 0 1 3.6 0v10a1.8 1.8 0 0 1-3.6 0z",
    ),
    Settings(outline = GearPath + GearHole, filled = GearPath + GearHole),
}

@Composable
internal fun FittyBottomTabGlyph(
    icon: BottomTabIcon,
    selected: Boolean,
    tint: State<Color>,
    modifier: Modifier = Modifier,
) {
    val filled = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(160, delayMillis = 90),
        label = "Tab icon fill",
    )
    val outlinePath = remember(icon) { PathParser().parsePathString(icon.outline).toPath() }
    val filledPath = remember(icon) {
        PathParser().parsePathString(icon.filled).toPath().apply { fillType = PathFillType.EvenOdd }
    }
    Canvas(modifier) {
        val fraction = filled.value
        val color = tint.value
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            if (fraction < 1f) {
                drawPath(
                    path = outlinePath,
                    color = color,
                    alpha = 1f - fraction,
                    style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            if (fraction > 0f) {
                drawPath(path = filledPath, color = color, alpha = fraction)
            }
        }
    }
}
