package com.delaynore.fitty.ui.workout

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.delaynore.fitty.data.exercises.ExerciseType
import com.delaynore.fitty.domain.AchievementCelebrationStyle
import com.delaynore.fitty.domain.ExerciseRecordEvent
import com.delaynore.fitty.domain.MilestoneMetric
import com.delaynore.fitty.domain.MilestoneScope
import com.delaynore.fitty.domain.OneRmFormula
import com.delaynore.fitty.domain.PersonalRecordMetric
import com.delaynore.fitty.domain.SessionRecordMetric
import com.delaynore.fitty.domain.StreakCategory
import com.delaynore.fitty.domain.StreakEventKind
import com.delaynore.fitty.domain.WeekRecordMetric
import com.delaynore.fitty.domain.WeightRecordingMethod
import com.delaynore.fitty.domain.WorkoutAchievementCard
import com.delaynore.fitty.domain.WorkoutSummaryAchievements
import com.delaynore.fitty.domain.formatAutoDistance
import com.delaynore.fitty.domain.formatDecimal
import com.delaynore.fitty.domain.formatHistoryGroupedNumber
import com.delaynore.fitty.domain.formatMinSec
import com.delaynore.fitty.platform.workout.isSystemAnimationEnabled
import com.delaynore.fitty.platform.workout.triggerAchievementVibration
import com.delaynore.fitty.ui.FittyGlyph
import com.delaynore.fitty.ui.FittyIcon
import com.delaynore.fitty.ui.FittyMetricText
import com.delaynore.fitty.ui.displayName
import com.delaynore.fitty.ui.theme.FittyTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun WorkoutSummaryAchievementsSection(
    achievements: WorkoutSummaryAchievements,
    celebrateAchievements: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val systemAnimationsEnabled = remember(context) { isSystemAnimationEnabled(context) }
    val activeStyle = if (celebrateAchievements && systemAnimationsEnabled) {
        achievements.celebrationStyle
    } else {
        AchievementCelebrationStyle.NONE
    }
    var expanded by rememberSaveable(achievements.workoutId) { mutableStateOf(false) }
    var celebrationConsumed by rememberSaveable(achievements.workoutId) { mutableStateOf(false) }
    var playingStyle by remember(achievements.workoutId) { mutableStateOf(AchievementCelebrationStyle.NONE) }
    val trophyScale = remember(achievements.workoutId) { Animatable(1f) }
    val festiveProgress = remember(achievements.workoutId) { Animatable(0f) }

    LaunchedEffect(achievements.workoutId, activeStyle) {
        if (activeStyle == AchievementCelebrationStyle.NONE || celebrationConsumed) {
            trophyScale.snapTo(1f)
            festiveProgress.snapTo(0f)
            return@LaunchedEffect
        }
        celebrationConsumed = true
        playingStyle = activeStyle
        triggerAchievementVibration(context)
        if (activeStyle == AchievementCelebrationStyle.FESTIVE) {
            festiveProgress.snapTo(0f)
            trophyScale.snapTo(0.65f)
            trophyScale.animateTo(
                targetValue = 1.2f,
                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
            )
            trophyScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing),
            )
            festiveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1_100, easing = LinearEasing),
            )
        } else {
            trophyScale.snapTo(0.68f)
            trophyScale.animateTo(
                targetValue = 1.16f,
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            )
            trophyScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            )
        }
    }

    val visibleCards = if (expanded) achievements.cards else achievements.topCards
    val headerStartColor = if (achievements.hasMajorMilestone) {
        FittyTheme.colors.amberContainer
    } else {
        FittyTheme.colors.summaryProgressCardBg
    }
    val borderColor = if (achievements.hasMajorMilestone) {
        FittyTheme.colors.amberBorder
    } else {
        FittyTheme.colors.summaryProgressCardBorder
    }

    val confettiColors = listOf(
        FittyTheme.colors.amber,
        MaterialTheme.colorScheme.primary,
        FittyTheme.colors.loadLight,
        FittyTheme.colors.loadEase,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(headerStartColor, MaterialTheme.colorScheme.surface)))
            .border(1.dp, borderColor, MaterialTheme.shapes.large)
            .animateContentSize()
            .testTag("summary-achievements-section"),
    ) {
        if (playingStyle == AchievementCelebrationStyle.FESTIVE) {
            FestiveCelebrationOverlay(
                progress = festiveProgress.value,
                colors = confettiColors,
                modifier = Modifier
                    .matchParentSize()
                    .testTag("summary-achievements-celebration-festive"),
            )
        } else if (playingStyle == AchievementCelebrationStyle.TROPHY) {
            Box(
                modifier = Modifier
                    .size(1.dp)
                    .testTag("summary-achievements-celebration-trophy"),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = FittyTheme.colors.amberContainer,
                    contentColor = FittyTheme.colors.amber,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                    modifier = Modifier
                        .size(38.dp)
                        .graphicsLayer {
                            scaleX = trophyScale.value
                            scaleY = trophyScale.value
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalContentColor provides FittyTheme.colors.amber) {
                            FittyGlyph(icon = FittyIcon.Trophy, size = 19.dp)
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Достижения",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = formatAchievementsCountLabel(achievements.totalCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("summary-achievements-count"),
                    )
                }
                Surface(
                    color = FittyTheme.colors.amberContainer,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, FittyTheme.colors.amberBorder),
                ) {
                    Text(
                        text = achievements.totalCount.toString(),
                        style = FittyTheme.typography.metric.copy(
                            fontSize = 16.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = FittyTheme.colors.amber,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("summary-achievements-count-badge"),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleCards.forEachIndexed { index, card ->
                    SummaryAchievementItemCard(
                        card = card,
                        oneRmFormula = achievements.oneRmFormula,
                        index = index,
                    )
                }
            }

            if (achievements.hasOverflow) {
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("summary-achievements-toggle"),
                ) {
                    Text(
                        text = if (expanded) {
                            "Скрыть"
                        } else {
                            "Показать все (ещё ${achievements.overflowCards.size})"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun FestiveCelebrationOverlay(
    progress: Float,
    colors: List<Color>,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val alpha = (1f - progress * 0.85f).coerceIn(0f, 1f)
        val center = Offset(x = size.width * 0.14f, y = 40.dp.toPx())
        val maxRadius = size.width * 0.52f
        val particleCount = 18
        for (i in 0 until particleCount) {
            val angle = (2.0 * PI * i) / particleCount - PI / 4.0
            val ringFactor = 0.35f + (i % 3) * 0.25f
            val distance = maxRadius * progress * ringFactor
            val px = center.x + (cos(angle) * distance).toFloat()
            val py = center.y + (sin(angle) * distance * 0.65f).toFloat() + (progress * progress * 24.dp.toPx())
            val radius = (2.5f + (i % 3) * 1.4f).dp.toPx() * (1f - progress * 0.35f)
            drawCircle(
                color = colors[i % colors.size].copy(alpha = alpha * 0.72f),
                radius = radius,
                center = Offset(px, py),
            )
        }
    }
}

@Composable
internal fun SummaryNewPrBadge(
    modifier: Modifier = Modifier,
    text: String = "NEW PR",
    isMilestone: Boolean = false,
) {
    val bgColor = if (isMilestone) MaterialTheme.colorScheme.primaryContainer else FittyTheme.colors.amberContainer
    val borderColor = if (isMilestone) FittyTheme.colors.primaryBorder else FittyTheme.colors.amberBorder
    val fgColor = if (isMilestone) MaterialTheme.colorScheme.primary else FittyTheme.colors.amber

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bgColor)
            .border(1.dp, borderColor, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
            ),
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SummaryAchievementItemCard(
    card: WorkoutAchievementCard,
    oneRmFormula: OneRmFormula,
    index: Int,
) {
    val isMilestoneStyle = card is WorkoutAchievementCard.Milestone ||
        (card is WorkoutAchievementCard.Streak && card.event.kind == StreakEventKind.MILESTONE_REACHED)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (isMilestoneStyle) FittyTheme.colors.primaryBorder else FittyTheme.colors.surfaceHairline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("summary-achievement-card-$index"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            when (card) {
                is WorkoutAchievementCard.Milestone -> MilestoneCardContent(card)
                is WorkoutAchievementCard.Streak -> StreakCardContent(card)
                is WorkoutAchievementCard.SetPersonalRecord -> SetPrCardContent(card, oneRmFormula)
                is WorkoutAchievementCard.SessionRecord -> SessionRecordCardContent(card)
                is WorkoutAchievementCard.WeekRecord -> WeekRecordCardContent(card)
                is WorkoutAchievementCard.ExerciseVolume -> ExerciseVolumeCardContent(card)
            }
        }
    }
}

@Composable
private fun MilestoneCardContent(card: WorkoutAchievementCard.Milestone) {
    val event = card.event
    val scopeTitle = when (val scope = event.scope) {
        MilestoneScope.Global -> "Новый рубеж"
        is MilestoneScope.Variant -> "Рубеж · ${scope.exerciseName}"
    }
    val unit = event.metric.summaryUnit()
    val thresholdText = formatHistoryGroupedNumber(event.threshold.toDouble())
    val totalText = formatHistoryGroupedNumber(event.newTotal)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = scopeTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        SummaryNewPrBadge(text = "РУБЕЖ", isMilestone = true)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = event.metric.summaryLabel(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FittyMetricText(
            value = thresholdText,
            unit = unit.ifEmpty { null },
            valueStyle = FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 22.sp),
            unitStyle = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Text(
        text = "Всего: $totalText${if (unit.isEmpty()) "" else " $unit"}",
        style = MaterialTheme.typography.bodySmall,
        color = FittyTheme.colors.textDim,
    )
}

@Composable
private fun StreakCardContent(card: WorkoutAchievementCard.Streak) {
    val event = card.event
    val isMilestone = event.kind == StreakEventKind.MILESTONE_REACHED
    val badgeText = if (isMilestone) "РУБЕЖ СЕРИИ" else "РЕКОРД СЕРИИ"
    val categoryTitle = when (event.category) {
        StreakCategory.ONE_DAY -> "Серия: 1+ день в неделю"
        StreakCategory.TWO_DAYS -> "Серия: 2+ дня в неделю"
        StreakCategory.THREE_DAYS -> "Серия: 3+ дня в неделю"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = categoryTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        SummaryNewPrBadge(text = badgeText, isMilestone = isMilestone)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (isMilestone) "Непрерывная серия" else "Новая лучшая серия",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FittyMetricText(
            value = event.lengthWeeks.toString(),
            unit = formatWeeksUnit(event.lengthWeeks),
            valueStyle = FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 22.sp),
            unitStyle = MaterialTheme.typography.labelMedium,
            color = if (isMilestone) MaterialTheme.colorScheme.primary else FittyTheme.colors.amber,
        )
    }
    event.previousBestWeeks?.let { prev ->
        Text(
            text = "Прежний рекорд: $prev нед.",
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
        )
    }
}

@Composable
private fun SetPrCardContent(
    card: WorkoutAchievementCard.SetPersonalRecord,
    oneRmFormula: OneRmFormula,
) {
    val primary = card.primaryEvent
    val primaryValue = formatExerciseRecordValue(primary, primary.value)
    val primaryPrev = primary.previousValue?.let { formatExerciseRecordValue(primary, it) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.exerciseName,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            val subtitle = if (card.events.size > 1) {
                "Подход ${card.setPosition} · ${formatRecordsCountLabel(card.events.size)}"
            } else {
                "Подход ${card.setPosition}"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SummaryNewPrBadge()
    }

    if (card.events.size == 1) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatExerciseMetricLabel(primary, oneRmFormula),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FittyMetricText(
                value = primaryValue.first,
                unit = primaryValue.second,
                valueStyle = FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 22.sp),
                unitStyle = MaterialTheme.typography.labelMedium,
                color = FittyTheme.colors.amber,
            )
        }
        primaryPrev?.let { (v, u) ->
            Text(
                text = "Было: ${formatPairText(v, u)}",
                style = MaterialTheme.typography.bodySmall,
                color = FittyTheme.colors.textDim,
            )
        }
    } else {
        Spacer(modifier = Modifier.height(2.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            card.events.forEach { event ->
                val cur = formatExerciseRecordValue(event, event.value)
                val prev = event.previousValue?.let { formatExerciseRecordValue(event, it) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatExerciseMetricLabel(event, oneRmFormula),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        prev?.let { (pv, pu) ->
                            Text(
                                text = "${formatPairText(pv, pu)} →",
                                style = MaterialTheme.typography.labelSmall,
                                color = FittyTheme.colors.textDim,
                            )
                        }
                        FittyMetricText(
                            value = cur.first,
                            unit = cur.second,
                            valueStyle = FittyTheme.typography.metric.copy(fontSize = 17.sp, lineHeight = 19.sp),
                            unitStyle = MaterialTheme.typography.labelSmall,
                            color = FittyTheme.colors.amber,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionRecordCardContent(card: WorkoutAchievementCard.SessionRecord) {
    val event = card.event
    val cur = formatSessionMetricValue(event.metric, event.value)
    val prev = formatSessionMetricValue(event.metric, event.previousValue)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Рекорд тренировки",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        SummaryNewPrBadge()
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = event.metric.summaryLabel(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FittyMetricText(
            value = cur.first,
            unit = cur.second,
            valueStyle = FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 22.sp),
            unitStyle = MaterialTheme.typography.labelMedium,
            color = FittyTheme.colors.amber,
        )
    }
    Text(
        text = "Было: ${formatPairText(prev.first, prev.second)}",
        style = MaterialTheme.typography.bodySmall,
        color = FittyTheme.colors.textDim,
    )
}

@Composable
private fun WeekRecordCardContent(card: WorkoutAchievementCard.WeekRecord) {
    val event = card.event
    val cur = formatWeekMetricValue(event.metric, event.value)
    val prev = formatWeekMetricValue(event.metric, event.previousValue)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Рекорд недели",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        SummaryNewPrBadge()
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = event.metric.summaryLabel(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FittyMetricText(
            value = cur.first,
            unit = cur.second,
            valueStyle = FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 22.sp),
            unitStyle = MaterialTheme.typography.labelMedium,
            color = FittyTheme.colors.amber,
        )
    }
    Text(
        text = "Было: ${formatPairText(prev.first, prev.second)}",
        style = MaterialTheme.typography.bodySmall,
        color = FittyTheme.colors.textDim,
    )
}

@Composable
private fun ExerciseVolumeCardContent(card: WorkoutAchievementCard.ExerciseVolume) {
    val event = card.event
    val cur = formatExerciseRecordValue(event, event.value)
    val prev = event.previousValue?.let { formatExerciseRecordValue(event, it) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = card.exerciseName,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        SummaryNewPrBadge()
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Объём за тренировку",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FittyMetricText(
            value = cur.first,
            unit = cur.second,
            valueStyle = FittyTheme.typography.metric.copy(fontSize = 20.sp, lineHeight = 22.sp),
            unitStyle = MaterialTheme.typography.labelMedium,
            color = FittyTheme.colors.amber,
        )
    }
    prev?.let { (v, u) ->
        Text(
            text = "Было: ${formatPairText(v, u)}",
            style = MaterialTheme.typography.bodySmall,
            color = FittyTheme.colors.textDim,
        )
    }
}

private fun formatExerciseMetricLabel(
    event: ExerciseRecordEvent,
    oneRmFormula: OneRmFormula,
): String = when (event.metric) {
    PersonalRecordMetric.MAX_WEIGHT -> "Макс. вес"
    PersonalRecordMetric.MIN_ASSISTANCE -> "Мин. помощь"
    PersonalRecordMetric.ESTIMATED_ONE_RM -> "e1RM · ${oneRmFormula.displayName}"
    PersonalRecordMetric.MAX_SET_TONNAGE -> "Тоннаж подхода"
    PersonalRecordMetric.MAX_WEIGHT_AT_REPS -> "Макс. вес на ${event.qualifierReps ?: 0} повт."
    PersonalRecordMetric.MAX_REPS_AT_WEIGHT -> {
        val weight = event.qualifierWeightKg?.let(::formatDecimal).orEmpty()
        if (event.key.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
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

private fun formatExerciseRecordValue(
    event: ExerciseRecordEvent,
    value: Double,
): Pair<String, String?> = when (event.metric) {
    PersonalRecordMetric.MAX_WEIGHT,
    PersonalRecordMetric.MIN_ASSISTANCE,
    PersonalRecordMetric.MAX_WEIGHT_AT_REPS,
    PersonalRecordMetric.MAX_SET_TONNAGE,
    -> formatDecimal(value) to "кг"
    PersonalRecordMetric.ESTIMATED_ONE_RM -> value.roundToInt().toString() to "кг"
    PersonalRecordMetric.MAX_REPS_AT_WEIGHT,
    PersonalRecordMetric.MAX_SET_REPS,
    -> value.roundToInt().toString() to "повт."
    PersonalRecordMetric.MAX_SET_DURATION -> formatMinSec(value.roundToInt()) to null
    PersonalRecordMetric.MAX_SET_DISTANCE -> formatAutoDistanceParts(value)
    PersonalRecordMetric.SESSION_VOLUME -> when (event.key.type) {
        ExerciseType.WEIGHT_AND_REPS -> {
            if (event.key.weightRecordingMethod == WeightRecordingMethod.ASSISTANCE) {
                value.roundToInt().toString() to "повт."
            } else {
                formatHistoryGroupedNumber(value) to "кг"
            }
        }
        ExerciseType.REPS -> value.roundToInt().toString() to "повт."
        ExerciseType.DURATION -> formatMinSec(value.roundToInt()) to null
        ExerciseType.DISTANCE -> formatAutoDistanceParts(value)
    }
}

private fun formatSessionMetricValue(
    metric: SessionRecordMetric,
    value: Double,
): Pair<String, String?> = when (metric) {
    SessionRecordMetric.EXTERNAL_TONNAGE_KG -> formatHistoryGroupedNumber(value) to "кг"
    SessionRecordMetric.LOGGED_SETS -> value.roundToInt().toString() to "подх."
    SessionRecordMetric.TOTAL_REPS -> value.roundToInt().toString() to "повт."
    SessionRecordMetric.TOTAL_DISTANCE_METERS -> formatAutoDistanceParts(value)
    SessionRecordMetric.TOTAL_DURATION_SECONDS -> formatMinSec(value.roundToInt()) to null
}

private fun formatWeekMetricValue(
    metric: WeekRecordMetric,
    value: Double,
): Pair<String, String?> = when (metric) {
    WeekRecordMetric.EXTERNAL_TONNAGE_KG -> formatHistoryGroupedNumber(value) to "кг"
    WeekRecordMetric.LOGGED_SETS -> value.roundToInt().toString() to "подх."
    WeekRecordMetric.TOTAL_REPS -> value.roundToInt().toString() to "повт."
    WeekRecordMetric.TOTAL_DISTANCE_METERS -> formatAutoDistanceParts(value)
    WeekRecordMetric.TOTAL_DURATION_SECONDS -> formatMinSec(value.roundToInt()) to null
    WeekRecordMetric.WORKOUT_COUNT -> value.roundToInt().toString() to "тр."
    WeekRecordMetric.TRAINING_DAYS -> value.roundToInt().toString() to "дн."
}

private fun formatAutoDistanceParts(meters: Double): Pair<String, String?> {
    val formatted = formatAutoDistance(meters)
    val parts = formatted.split(' ')
    return if (parts.size == 2) parts[0] to parts[1] else formatted to null
}

private fun formatPairText(value: String, unit: String?): String =
    if (unit.isNullOrEmpty()) value else "$value $unit"

private fun MilestoneMetric.summaryLabel(): String = when (this) {
    MilestoneMetric.WORKOUTS -> "Тренировки"
    MilestoneMetric.TRAINING_DAYS -> "Тренировочные дни"
    MilestoneMetric.LOGGED_SETS -> "Подходы"
    MilestoneMetric.REPS -> "Повторения"
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES -> "Внешний тоннаж"
    MilestoneMetric.DISTANCE_KM -> "Дистанция"
    MilestoneMetric.DURATION_HOURS -> "Время"
}

private fun MilestoneMetric.summaryUnit(): String = when (this) {
    MilestoneMetric.WORKOUTS,
    MilestoneMetric.TRAINING_DAYS,
    MilestoneMetric.LOGGED_SETS,
    MilestoneMetric.REPS,
    -> ""
    MilestoneMetric.EXTERNAL_TONNAGE_TONNES -> "т"
    MilestoneMetric.DISTANCE_KM -> "км"
    MilestoneMetric.DURATION_HOURS -> "ч"
}

private fun SessionRecordMetric.summaryLabel(): String = when (this) {
    SessionRecordMetric.EXTERNAL_TONNAGE_KG -> "Внешний тоннаж"
    SessionRecordMetric.LOGGED_SETS -> "Число подходов"
    SessionRecordMetric.TOTAL_REPS -> "Сумма повторений"
    SessionRecordMetric.TOTAL_DISTANCE_METERS -> "Дистанция"
    SessionRecordMetric.TOTAL_DURATION_SECONDS -> "Время упражнений"
}

private fun WeekRecordMetric.summaryLabel(): String = when (this) {
    WeekRecordMetric.EXTERNAL_TONNAGE_KG -> "Внешний тоннаж"
    WeekRecordMetric.LOGGED_SETS -> "Число подходов"
    WeekRecordMetric.TOTAL_REPS -> "Сумма повторений"
    WeekRecordMetric.TOTAL_DISTANCE_METERS -> "Дистанция"
    WeekRecordMetric.TOTAL_DURATION_SECONDS -> "Время упражнений"
    WeekRecordMetric.WORKOUT_COUNT -> "Число тренировок"
    WeekRecordMetric.TRAINING_DAYS -> "Тренировочные дни"
}

private fun formatAchievementsCountLabel(count: Int): String = when (ruPluralForm(count)) {
    1 -> "$count достижение в этой тренировке"
    2 -> "$count достижения в этой тренировке"
    else -> "$count достижений в этой тренировке"
}

private fun formatRecordsCountLabel(count: Int): String = when (ruPluralForm(count)) {
    1 -> "$count рекорд"
    2 -> "$count рекорда"
    else -> "$count рекордов"
}

private fun formatWeeksUnit(count: Int): String = when (ruPluralForm(count)) {
    1 -> "неделя"
    2 -> "недели"
    else -> "недель"
}

private fun ruPluralForm(count: Int): Int {
    val mod100 = count % 100
    val mod10 = count % 10
    return when {
        mod100 in 11..14 -> 5
        mod10 == 1 -> 1
        mod10 in 2..4 -> 2
        else -> 5
    }
}
