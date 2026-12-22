package com.delaynore.fitty.ui.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.domain.DistanceUnit
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.PersonalRecordMetric
import com.delaynore.fitty.domain.PreliminarySetRecordEvent
import com.delaynore.fitty.domain.PreliminarySetRecordSummary
import com.delaynore.fitty.domain.RecordEventStatus
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.formatDistanceValue
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.FittyModalSheet
import com.delaynore.fitty.ui.consumeSheetVerticalNestedScroll
import com.delaynore.fitty.ui.displayName
import com.delaynore.fitty.ui.theme.FittyTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val RECORD_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("ru"))

@Composable
internal fun PreliminaryRecordBadgeButton(
    number: Int,
    celebrationToken: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(celebrationToken) {
        if (celebrationToken == null) {
            scale.snapTo(1f)
            return@LaunchedEffect
        }
        scale.snapTo(0.62f)
        scale.animateTo(
            targetValue = 1.18f,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        )
        scale.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        )
    }

    Surface(
        color = FittyTheme.colors.amberContainer,
        contentColor = FittyTheme.colors.amber,
        shape = CircleShape,
        border = BorderStroke(1.5.dp, FittyTheme.colors.amberBorder),
        modifier = modifier
            .size(36.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("workout-set-pr-badge-$number")
            .semantics { contentDescription = "Предварительный рекорд, подход $number" },
    ) {
        Box(contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.amber) {
                FittyGlyph(icon = FittyIcon.Trophy, size = 18.dp)
            }
        }
    }
}

@Composable
internal fun MatchedRecordChip(
    number: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.35f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
        shape = CircleShape,
        border = BorderStroke(1.dp, FittyTheme.colors.primaryBorder),
        modifier = modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("workout-set-pr-matched-$number")
            .semantics { contentDescription = "Повтор рекорда, подход $number" },
    ) {
        Text(
            text = "Повтор рекорда",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun PreliminaryRecordDetailSheet(
    exerciseName: String,
    setNumber: Int,
    setResultText: String,
    summary: PreliminarySetRecordSummary,
    oneRmFormula: OneRmFormula,
    distanceUnit: DistanceUnit,
    onDismiss: () -> Unit,
) {
    val isNew = summary.hasNewRecord
    val title = if (isNew) "Предварительный рекорд" else "Повтор рекорда"
    val accentColor = if (isNew) FittyTheme.colors.amber else MaterialTheme.colorScheme.onSurfaceVariant
    val containerColor = if (isNew) FittyTheme.colors.amberContainer else MaterialTheme.colorScheme.surfaceVariant
    val borderColor = if (isNew) FittyTheme.colors.amberBorder else MaterialTheme.colorScheme.outlineVariant

    FittyModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .consumeSheetVerticalNestedScroll()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("workout-pr-detail-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = containerColor,
                    contentColor = accentColor,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalContentColor provides accentColor) {
                            FittyGlyph(FittyIcon.Trophy, size = 18.dp)
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("workout-pr-detail-title"),
                    )
                    Text(
                        text = "$exerciseName · Подход $setNumber ($setResultText)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isNew) {
                Text(
                    text = "Предварительная отметка — окончательно засчитается после завершения тренировки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                summary.events.forEach { event ->
                    PreliminaryRecordMetricCard(
                        event = event,
                        oneRmFormula = oneRmFormula,
                        distanceUnit = distanceUnit,
                    )
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("workout-pr-detail-close"),
            ) {
                Text("Понятно")
            }
        }
    }
}

@Composable
private fun PreliminaryRecordMetricCard(
    event: PreliminarySetRecordEvent,
    oneRmFormula: OneRmFormula,
    distanceUnit: DistanceUnit,
) {
    val isNew = event.status == RecordEventStatus.NEW_RECORD
    val currentFormatted = formatMetricValue(event.metric, event.value, distanceUnit)
    val previousFormatted = formatMetricValue(event.metric, event.previousValue, distanceUnit)
    val previousDate = if (event.previousAchievedAtMillis > 0L) {
        Instant.ofEpochMilli(event.previousAchievedAtMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(RECORD_DATE_FORMATTER)
    } else {
        null
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (isNew) FittyTheme.colors.amberBorder else FittyTheme.colors.surfaceHairline,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatPreliminaryMetricTitle(event, oneRmFormula),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isNew) FittyTheme.colors.amberContainer else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (isNew) "NEW PR" else "Повтор",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isNew) FittyTheme.colors.amber else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = if (isNew) "Сейчас" else "Результат",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FittyMetricText(
                        value = currentFormatted.first,
                        unit = currentFormatted.second,
                        valueStyle = FittyTheme.typography.metric.copy(fontSize = 22.sp, lineHeight = 24.sp),
                        unitStyle = MaterialTheme.typography.labelMedium,
                        color = if (isNew) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = if (previousDate != null) "Прежний ($previousDate)" else "Прежний рекорд",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FittyMetricText(
                        value = previousFormatted.first,
                        unit = previousFormatted.second,
                        valueStyle = FittyTheme.typography.metric.copy(fontSize = 18.sp, lineHeight = 20.sp),
                        unitStyle = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun formatPreliminaryMetricTitle(
    event: PreliminarySetRecordEvent,
    oneRmFormula: OneRmFormula,
): String = when (event.metric) {
    PersonalRecordMetric.MAX_WEIGHT -> "Макс. вес"
    PersonalRecordMetric.MIN_ASSISTANCE -> "Мин. помощь"
    PersonalRecordMetric.ESTIMATED_ONE_RM -> "e1RM · ${oneRmFormula.displayName}"
    PersonalRecordMetric.MAX_SET_TONNAGE -> "Тоннаж подхода"
    PersonalRecordMetric.MAX_WEIGHT_AT_REPS -> {
        val reps = event.qualifierReps ?: 0
        "Макс. вес на $reps повт."
    }
    PersonalRecordMetric.MAX_REPS_AT_WEIGHT -> {
        val weight = event.qualifierWeightKg?.let(::formatDecimal).orEmpty()
        if (event.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
            "Повторы с помощью $weight кг"
        } else {
            "Повторы с весом $weight кг"
        }
    }
    PersonalRecordMetric.MAX_SET_REPS -> "Макс. повторений"
    PersonalRecordMetric.MAX_SET_DURATION -> "Макс. время"
    PersonalRecordMetric.MAX_SET_DISTANCE -> "Макс. дистанция"
    PersonalRecordMetric.SESSION_VOLUME -> "Объём за тренировку"
}

private fun formatMetricValue(
    metric: PersonalRecordMetric,
    value: Double,
    distanceUnit: DistanceUnit,
): Pair<String, String?> = when (metric) {
    PersonalRecordMetric.MAX_WEIGHT,
    PersonalRecordMetric.MIN_ASSISTANCE,
    PersonalRecordMetric.MAX_WEIGHT_AT_REPS,
    PersonalRecordMetric.MAX_SET_TONNAGE,
    PersonalRecordMetric.SESSION_VOLUME,
    -> formatDecimal(value) to "кг"
    PersonalRecordMetric.ESTIMATED_ONE_RM -> value.roundToInt().toString() to "кг"
    PersonalRecordMetric.MAX_REPS_AT_WEIGHT,
    PersonalRecordMetric.MAX_SET_REPS,
    -> value.roundToInt().toString() to "повт."
    PersonalRecordMetric.MAX_SET_DURATION -> formatMinSec(value.roundToInt()) to null
    PersonalRecordMetric.MAX_SET_DISTANCE -> formatDistanceValue(value, distanceUnit) to distanceUnit.label
}
