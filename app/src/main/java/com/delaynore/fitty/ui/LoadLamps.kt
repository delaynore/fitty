package com.delaynore.fitty.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.TrainingWeekVariant
import com.delaynore.fitty.domain.WeekVariant
import com.delaynore.fitty.ui.theme.FittyTheme

internal enum class LoadLampKind(val label: String) {
    Heavy("Тяжёлая неделя"),
    PlannedLight("Лёгкая неделя"),
    Lightened("Разовое облегчение"),
}

internal fun WeekVariant.toLoadLampKind(): LoadLampKind? = when (this) {
    WeekVariant.REGULAR -> null
    WeekVariant.HEAVY -> LoadLampKind.Heavy
    WeekVariant.LIGHT -> LoadLampKind.PlannedLight
}

internal fun TrainingWeekVariant.toLoadLampKind(): LoadLampKind = when (this) {
    TrainingWeekVariant.HEAVY -> LoadLampKind.Heavy
    TrainingWeekVariant.LIGHT -> LoadLampKind.PlannedLight
}

internal fun buildSessionLoadLamps(
    weekVariant: WeekVariant,
    isLightened: Boolean,
): List<LoadLampKind> = buildList {
    weekVariant.toLoadLampKind()?.let(::add)
    if (isLightened) add(LoadLampKind.Lightened)
}

@Composable
internal fun LoadLamp(
    kind: LoadLampKind,
    modifier: Modifier = Modifier,
) {
    val color = when (kind) {
        LoadLampKind.Heavy -> FittyTheme.colors.loadHeavy
        LoadLampKind.PlannedLight -> FittyTheme.colors.loadLight
        LoadLampKind.Lightened -> FittyTheme.colors.loadEase
    }
    Box(
        modifier = modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
            .semantics { contentDescription = kind.label },
    )
}

@Composable
internal fun LoadLamps(
    lamps: List<LoadLampKind>,
    modifier: Modifier = Modifier,
) {
    if (lamps.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lamps.forEach { kind ->
            LoadLamp(kind = kind)
        }
    }
}

@Composable
internal fun PulsingStatusDot(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "pulsing-status-dot")
    val dotAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulsing-status-dot-alpha",
    )
    Text(
        text = "●",
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier.alpha(dotAlpha),
    )
}

@Composable
internal fun PulsingLiveDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 7.dp,
) {
    val transition = rememberInfiniteTransition(label = "pulsing-live-dot")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_800),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulsing-live-dot-progress",
    )
    Canvas(modifier = modifier.size(size)) {
        val coreRadius = this.size.minDimension / 2f
        val haloProgress = (pulse / 0.7f).coerceIn(0f, 1f)
        val haloAlpha = (1f - haloProgress) * 0.55f
        if (haloAlpha > 0.01f) {
            drawCircle(
                color = color.copy(alpha = haloAlpha),
                radius = coreRadius + 4.dp.toPx() * haloProgress,
            )
        }
        drawCircle(color = color, radius = coreRadius)
    }
}
