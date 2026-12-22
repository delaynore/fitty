package com.delaynore.fitty.ui.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.ExercisePrEvent
import com.delaynore.fitty.domain.PreliminarySetPr
import com.delaynore.fitty.domain.RecordStatus
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.formatExercisePrMetricLabel
import com.delaynore.fitty.domain.formatExercisePrMetricValue
import com.delaynore.fitty.domain.splitMetricValueAndUnit
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.theme.FittyTheme

@Composable
internal fun PreliminaryPrBadge(
    number: Int,
    pr: PreliminarySetPr,
    animatePulse: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRecord = pr.status == RecordStatus.PERSONAL_RECORD
    val scale = remember { Animatable(1f) }
    LaunchedEffect(animatePulse, isRecord) {
        if (animatePulse && isRecord) {
            scale.snapTo(1f)
            scale.animateTo(1.25f, animationSpec = tween(160, easing = FastOutSlowInEasing))
            scale.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        } else {
            scale.snapTo(1f)
        }
    }
    if (isRecord) {
        Surface(
            onClick = onClick,
            color = FittyTheme.colors.prGoldContainer,
            contentColor = FittyTheme.colors.prGold,
            border = BorderStroke(1.dp, FittyTheme.colors.prGoldBorder),
            shape = CircleShape,
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .testTag("workout-pr-badge-$number")
                .semantics { contentDescription = "Предварительный рекорд, подход $number" },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.prGold) {
                    FittyGlyph(FittyIcon.Trophy, size = 14.dp)
                }
                Text(
                    text = "PR",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = FittyTheme.colors.prOnGoldContainer,
                    maxLines = 1,
                )
            }
        }
    } else {
        Surface(
            onClick = onClick,
            color = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = CircleShape,
            modifier = modifier
                .testTag("workout-pr-repeat-badge-$number")
                .semantics { contentDescription = "Повтор рекорда, подход $number" },
        ) {
            Text(
                text = "Повтор рекорда",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
internal fun PreliminaryPrDetailsSheet(
    pr: PreliminarySetPr,
    distanceUnit: DistanceUnit,
    onDismiss: () -> Unit,
) {
    val isRecord = pr.status == RecordStatus.PERSONAL_RECORD
    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("workout-pr-details-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isRecord) {
                    Surface(
                        color = FittyTheme.colors.prGoldContainer,
                        border = BorderStroke(1.dp, FittyTheme.colors.prGoldBorder),
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.prGold) {
                                FittyGlyph(FittyIcon.Trophy, size = 18.dp)
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isRecord) "Предварительный рекорд" else "Повтор рекорда",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (isRecord) {
                            "Засчитается после завершения тренировки"
                        } else {
                            "Повторение лучшего результата из истории"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    pr.metrics.forEachIndexed { index, event ->
                        if (index > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                        }
                        PreliminaryPrMetricRow(
                            event = event,
                            weightRecordingMethod = pr.weightRecordingMethod,
                            distanceUnit = distanceUnit,
                            isRecord = isRecord,
                        )
                    }
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Понятно")
            }
        }
    }
}

@Composable
private fun PreliminaryPrMetricRow(
    event: ExercisePrEvent,
    weightRecordingMethod: WeightRecordingMethod?,
    distanceUnit: DistanceUnit,
    isRecord: Boolean,
) {
    val (valuePart, unitPart) = splitMetricValueAndUnit(
        formatExercisePrMetricValue(event.metric, event.value, distanceUnit),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = formatExercisePrMetricLabel(event, weightRecordingMethod),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            event.previousBestValue?.let { prev ->
                Text(
                    text = "Прежний рекорд: ${formatExercisePrMetricValue(event.metric, prev, distanceUnit)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        FittyMetricText(
            value = valuePart,
            unit = unitPart,
            color = if (isRecord) FittyTheme.colors.prGold else MaterialTheme.colorScheme.onSurface,
        )
    }
}
