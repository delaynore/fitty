package com.delaynore.fitty.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.ui.theme.FittyTheme

internal enum class LoadLampKind(val label: String) {
    Heavy("Тяжёлая неделя"),
    PlannedLight("Лёгкая неделя"),
    Lightened("Разовое облегчение"),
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
